package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"path/filepath"
	"strconv"
	"sync"
	"testing"
)

func TestRemoteEndpointsAndLibrary(t *testing.T) {
	var mu sync.Mutex
	var commands []string

	mockVLC := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/requests/status.json":
			cmd := r.URL.Query().Get("command")
			val := r.URL.Query().Get("val")
			id := r.URL.Query().Get("id")
			if cmd != "" {
				mu.Lock()
				commands = append(commands, cmd+"|"+val+"|"+id)
				mu.Unlock()
			}
			_ = json.NewEncoder(w).Encode(map[string]any{
				"state":    "playing",
				"time":     42.0,
				"length":   180.0,
				"position": 42.0 / 180.0,
				"volume":   192,
				"random":   false,
				"loop":     false,
				"repeat":   false,
			})
		case "/requests/playlist.json":
			_ = json.NewEncoder(w).Encode(map[string]any{
				"type": "node",
				"children": []map[string]any{
					{
						"type": "node",
						"id":   "2",
						"name": "Playlist",
						"children": []map[string]any{
							{"type": "leaf", "id": "10", "name": "Track A", "uri": "file:///E:/A%20+%20M%C3%BAsicas/Rock/A.mp4", "current": "current"},
							{"type": "leaf", "id": "11", "name": "Track B", "uri": "file:///E:/A%20+%20M%C3%BAsicas/Pop/B.mp3"},
						},
					},
				},
			})
		default:
			http.NotFound(w, r)
		}
	}))
	defer mockVLC.Close()

	parsedURL, err := url.Parse(mockVLC.URL)
	if err != nil {
		t.Fatal(err)
	}
	port, err := strconv.Atoi(parsedURL.Port())
	if err != nil {
		t.Fatal(err)
	}

	musicRoot := t.TempDir()
	_ = os.MkdirAll(filepath.Join(musicRoot, "Rock"), 0755)
	_ = os.WriteFile(filepath.Join(musicRoot, "Rock", "Song1.mp4"), []byte("x"), 0644)
	_ = os.WriteFile(filepath.Join(musicRoot, "ignore.txt"), []byte("x"), 0644)

	st := &AppState{
		cfg: Config{
			MusicRoot:       musicRoot,
			VLCHTTPPort:     port,
			VLCHTTPPassword: "test",
			StopMode:        "pause",
		},
	}
	srv := httptest.NewServer(st.buildMux())
	defer srv.Close()

	// Check /api/state exposes volume, shuffle, repeatMode
	resp, err := http.Get(srv.URL + "/api/state")
	if err != nil {
		t.Fatal(err)
	}
	var pb PlaybackState
	_ = json.NewDecoder(resp.Body).Decode(&pb)
	_ = resp.Body.Close()
	if pb.Volume != 75 || pb.RepeatMode != "off" || pb.Shuffle {
		t.Fatalf("unexpected playback state: vol=%d repeat=%s shuffle=%v", pb.Volume, pb.RepeatMode, pb.Shuffle)
	}

	// Check /api/library lists only media files
	resp, err = http.Get(srv.URL + "/api/library")
	if err != nil {
		t.Fatal(err)
	}
	var lib struct {
		OK    bool `json:"ok"`
		Count int  `json:"count"`
	}
	_ = json.NewDecoder(resp.Body).Decode(&lib)
	_ = resp.Body.Close()
	if !lib.OK || lib.Count != 1 {
		t.Fatalf("expected 1 media file in /api/library, got ok=%v count=%d", lib.OK, lib.Count)
	}

	// Exercise remote commands
	postJSON := func(path string, body string) {
		r, err := http.Post(srv.URL+path, "application/json", bytes.NewBufferString(body))
		if err != nil {
			t.Fatal(err)
		}
		_ = r.Body.Close()
	}
	postJSON("/api/remote/playpause", `{}`)
	postJSON("/api/remote/next", `{}`)
	postJSON("/api/remote/prev", `{}`)
	postJSON("/api/remote/seek", `{"positionMs": 30000}`)
	postJSON("/api/remote/volume", `{"volume": 50}`)
	postJSON("/api/remote/jump", `{"index": 1}`)
	postJSON("/api/remote/mode", `{"shuffle": true, "repeat": "all"}`)

	mu.Lock()
	defer mu.Unlock()
	if len(commands) < 7 {
		t.Fatalf("expected at least 7 VLC commands, got %d: %v", len(commands), commands)
	}
}

func TestSecurityCSRFAndUNCValidation(t *testing.T) {
	st := &AppState{
		cfg: Config{
			MusicRoot: t.TempDir(),
			SyncToken: "secret123456",
			StopMode:  "pause",
		},
	}
	srv := httptest.NewServer(st.buildMux())
	defer srv.Close()

	// Cross-origin POST /api/config must be blocked (403)
	req, _ := http.NewRequest(http.MethodPost, srv.URL+"/api/config", bytes.NewBufferString(`{"musicRoot":"C:\\evil"}`))
	req.Header.Set("Origin", "https://evil.example")
	req.Header.Set("Content-Type", "application/json")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	_ = resp.Body.Close()
	if resp.StatusCode != http.StatusForbidden {
		t.Fatalf("expected 403 for cross-origin /api/config, got %d", resp.StatusCode)
	}

	// UNC path must be rejected by isValidLocalVLCPath
	if isValidLocalVLCPath(`\\evil-server\share\vlc.exe`) {
		t.Fatalf("expected UNC path to be rejected")
	}
	if isValidLocalVLCPath(`//evil-server/share/vlc.exe`) {
		t.Fatalf("expected forward-slash UNC path to be rejected")
	}
	// Fake remote request without X-Sync-Token must be rejected (401)
	r2 := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	r2.RemoteAddr = "192.168.1.50:55555"
	w2 := httptest.NewRecorder()
	if st.requirePeerAuth(w2, r2) || w2.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401 for unauthenticated LAN /api/state, got %d", w2.Code)
	}
	// Valid X-Sync-Token must pass
	r3 := httptest.NewRequest(http.MethodGet, "/api/state", nil)
	r3.RemoteAddr = "192.168.1.50:55555"
	r3.Header.Set("X-Sync-Token", "secret123456")
	w3 := httptest.NewRecorder()
	if !st.requirePeerAuth(w3, r3) {
		t.Fatalf("expected valid X-Sync-Token to pass, got %d", w3.Code)
	}
}

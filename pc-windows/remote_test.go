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

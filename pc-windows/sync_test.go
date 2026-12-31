package main

import (
	"bytes"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"path/filepath"
	"testing"
)

func TestSyncSecurityAndRoundTrip(t *testing.T) {
	root := t.TempDir()
	_ = os.MkdirAll(filepath.Join(root, "Rock"), 0755)
	_ = os.WriteFile(filepath.Join(root, "Rock", "Song+1.mp3"), []byte("hello-audio-data"), 0644)
	_ = os.WriteFile(filepath.Join(root, "secret.txt"), []byte("not-media"), 0644)

	st := &AppState{
		cfg: Config{
			MusicRoot: root,
			SyncToken: "super-secret-token",
		},
	}
	srv := httptest.NewServer(st.buildMux())
	defer srv.Close()

	// 1. Missing token must return 401 even from localhost
	rUnauth, err := http.Get(srv.URL + "/api/sync/manifest")
	if err != nil {
		t.Fatal(err)
	}
	_ = rUnauth.Body.Close()
	if rUnauth.StatusCode != http.StatusUnauthorized {
		t.Fatalf("expected 401 without X-Sync-Token, got %d", rUnauth.StatusCode)
	}

	// 2. Valid token returns only media files (excludes secret.txt)
	req, _ := http.NewRequest(http.MethodGet, srv.URL+"/api/sync/manifest", nil)
	req.Header.Set("X-Sync-Token", "super-secret-token")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	var manifest struct {
		OK    bool            `json:"ok"`
		Count int             `json:"count"`
		Files []SyncFileEntry `json:"files"`
	}
	_ = json.NewDecoder(resp.Body).Decode(&manifest)
	_ = resp.Body.Close()
	if !manifest.OK || manifest.Count != 1 || manifest.Files[0].RelPath != "Rock/Song+1.mp3" {
		t.Fatalf("unexpected manifest: %+v", manifest)
	}

	// 3. Path traversal & non-media extensions must be rejected (400)
	badPaths := []string{
		"../outside.mp3",
		"Rock/../../evil.mp3",
		"C:/Windows/System32/cmd.exe",
		"Rock/malware.exe",
		"Rock/script.bat",
		".hidden/track.mp3",
		"CON.mp3",
	}
	for _, bp := range badPaths {
		u := srv.URL + "/api/sync/upload?relPath=" + url.QueryEscape(bp)
		upReq, _ := http.NewRequest(http.MethodPost, u, bytes.NewBufferString("payload"))
		upReq.Header.Set("X-Sync-Token", "super-secret-token")
		upResp, err := http.DefaultClient.Do(upReq)
		if err != nil {
			t.Fatal(err)
		}
		_ = upResp.Body.Close()
		if upResp.StatusCode != http.StatusBadRequest {
			t.Fatalf("expected 400 for dangerous path %q, got %d", bp, upResp.StatusCode)
		}
	}

	// 4. Download existing file preserves '+' literal and exact bytes
	dlReq, _ := http.NewRequest(http.MethodGet, srv.URL+"/api/sync/file?relPath="+url.QueryEscape("Rock/Song+1.mp3"), nil)
	dlReq.Header.Set("X-Sync-Token", "super-secret-token")
	dlResp, err := http.DefaultClient.Do(dlReq)
	if err != nil {
		t.Fatal(err)
	}
	dlBytes, _ := io.ReadAll(dlResp.Body)
	_ = dlResp.Body.Close()
	if dlResp.StatusCode != http.StatusOK || string(dlBytes) != "hello-audio-data" {
		t.Fatalf("unexpected download: status=%d body=%q", dlResp.StatusCode, string(dlBytes))
	}

	// 5. Upload new media file succeeds atomically
	upURL := srv.URL + "/api/sync/upload?relPath=" + url.QueryEscape("Pop/New+Track.mp4")
	upReq, _ := http.NewRequest(http.MethodPost, upURL, bytes.NewBufferString("mp4-bytes-here"))
	upReq.Header.Set("X-Sync-Token", "super-secret-token")
	upResp, err := http.DefaultClient.Do(upReq)
	if err != nil {
		t.Fatal(err)
	}
	_ = upResp.Body.Close()
	if upResp.StatusCode != http.StatusOK {
		t.Fatalf("expected 200 on valid upload, got %d", upResp.StatusCode)
	}
	saved, err := os.ReadFile(filepath.Join(root, "Pop", "New+Track.mp4"))
	if err != nil || string(saved) != "mp4-bytes-here" {
		t.Fatalf("uploaded file mismatch: err=%v content=%q", err, string(saved))
	}

	// 6. Re-uploading existing file does NOT overwrite it
	upReq2, _ := http.NewRequest(http.MethodPost, upURL, bytes.NewBufferString("OVERWRITE-ATTEMPT"))
	upReq2.Header.Set("X-Sync-Token", "super-secret-token")
	upResp2, err := http.DefaultClient.Do(upReq2)
	if err != nil {
		t.Fatal(err)
	}
	_ = upResp2.Body.Close()
	saved2, _ := os.ReadFile(filepath.Join(root, "Pop", "New+Track.mp4"))
	if string(saved2) != "mp4-bytes-here" {
		t.Fatalf("existing file was overwritten! got %q", string(saved2))
	}
}

package main

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"runtime"
	"strconv"
	"strings"
	"time"
)

type vlcStatusResp struct {
	State    string  `json:"state"` // "playing", "paused", "stopped"
	Time     float64 `json:"time"`  // seconds
	Length   float64 `json:"length"`
	Position float64 `json:"position"` // 0.0 .. 1.0
	Volume   int     `json:"volume"`   // 0..256 (100% = 256)
	Random   bool    `json:"random"`
	Loop     bool    `json:"loop"`
	Repeat   bool    `json:"repeat"`
}

type vlcPlaylistNode struct {
	Type     string            `json:"type"` // "node" or "leaf"
	Name     string            `json:"name"`
	ID       string            `json:"id"`
	URI      string            `json:"uri"`
	Duration float64           `json:"duration"`
	Current  string            `json:"current"` // "current" if active
	Children []vlcPlaylistNode `json:"children"`
}

func (s *AppState) vlcRequest(pathAndQuery string, timeout time.Duration) ([]byte, error) {
	s.mu.RLock()
	port := s.cfg.VLCHTTPPort
	pass := s.cfg.VLCHTTPPassword
	s.mu.RUnlock()

	client := &http.Client{Timeout: timeout}
	reqURL := fmt.Sprintf("http://127.0.0.1:%d%s", port, pathAndQuery)
	req, err := http.NewRequest(http.MethodGet, reqURL, nil)
	if err != nil {
		return nil, err
	}
	req.SetBasicAuth("", pass)
	resp, err := client.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusUnauthorized {
		return nil, fmt.Errorf("senha HTTP do VLC incorreta (porta %d)", port)
	}
	if resp.StatusCode >= 400 {
		return nil, fmt.Errorf("VLC HTTP retornou status %d", resp.StatusCode)
	}
	return io.ReadAll(resp.Body)
}

func collectPlaylistLeaves(root vlcPlaylistNode) []vlcPlaylistNode {
	// VLC root has children: [0] = Playlist (id "2"), [1] = Media Library (id "3")
	if len(root.Children) > 0 {
		// Prefer child node that contains "current" leaf; otherwise child id "2" or first child
		for _, child := range root.Children {
			var leaves []vlcPlaylistNode
			flattenLeaves(child, &leaves)
			for _, lf := range leaves {
				if lf.Current == "current" {
					return leaves
				}
			}
		}
		for _, child := range root.Children {
			if child.ID == "2" || strings.EqualFold(child.Name, "Playlist") || strings.EqualFold(child.Name, "Lista de reprodução") {
				var leaves []vlcPlaylistNode
				flattenLeaves(child, &leaves)
				if len(leaves) > 0 {
					return leaves
				}
			}
		}
		var firstLeaves []vlcPlaylistNode
		flattenLeaves(root.Children[0], &firstLeaves)
		return firstLeaves
	}
	var all []vlcPlaylistNode
	flattenLeaves(root, &all)
	return all
}

func flattenLeaves(n vlcPlaylistNode, out *[]vlcPlaylistNode) {
	if n.Type == "leaf" {
		*out = append(*out, n)
		return
	}
	for _, c := range n.Children {
		flattenLeaves(c, out)
	}
}

func (s *AppState) getLocalVLCState() PlaybackState {
	hostname, _ := os.Hostname()
	s.mu.RLock()
	musicRoot := s.cfg.MusicRoot
	s.mu.RUnlock()

	stRaw, err := s.vlcRequest("/requests/status.json", 900*time.Millisecond)
	if err != nil {
		return PlaybackState{
			OK:         true,
			Role:       "pc",
			DeviceName: hostname,
			VLCRunning: false,
			Playing:    false,
			HasMedia:   false,
		}
	}

	var st vlcStatusResp
	_ = json.Unmarshal(stRaw, &st)

	plRaw, err := s.vlcRequest("/requests/playlist.json", 1200*time.Millisecond)
	if err != nil {
		return PlaybackState{
			OK:         false,
			Error:      err.Error(),
			Role:       "pc",
			DeviceName: hostname,
			VLCRunning: true,
		}
	}

	var plRoot vlcPlaylistNode
	_ = json.Unmarshal(plRaw, &plRoot)
	leaves := collectPlaylistLeaves(plRoot)

	items := make([]MediaItem, 0, len(leaves))
	currentIndex := 0
	currentTitle := ""
	for i, lf := range leaves {
		mi := extractMediaItemFromURI(lf.URI, lf.Name, musicRoot)
		items = append(items, mi)
		if lf.Current == "current" {
			currentIndex = i
			currentTitle = mi.Title
		}
	}
	if currentTitle == "" && len(items) > 0 {
		currentTitle = items[currentIndex].Title
	}

	posMs := int64(st.Time * 1000)
	if st.Length > 0 && st.Position > 0 {
		exactMs := int64(st.Position * st.Length * 1000)
		// Use float position if within 2 seconds of integer time for sub-second precision
		diff := exactMs - posMs
		if diff > -2000 && diff < 2000 {
			posMs = exactMs
		}
	}
	durMs := int64(st.Length * 1000)

	repeatMode := "off"
	if st.Repeat {
		repeatMode = "one"
	} else if st.Loop {
		repeatMode = "all"
	}
	volPercent := (st.Volume * 100) / 256
	if volPercent < 0 {
		volPercent = 0
	} else if volPercent > 125 {
		volPercent = 125
	}

	return PlaybackState{
		OK:           true,
		Role:         "pc",
		DeviceName:   hostname,
		VLCRunning:   true,
		Playing:      st.State == "playing",
		HasMedia:     len(items) > 0,
		CurrentIndex: currentIndex,
		PositionMs:   posMs,
		DurationMs:   durMs,
		CurrentTitle: currentTitle,
		Volume:       volPercent,
		Shuffle:      st.Random,
		RepeatMode:   repeatMode,
		Items:        items,
	}
}

func (s *AppState) ensureVLCRunning() error {
	if _, err := s.vlcRequest("/requests/status.json", 600*time.Millisecond); err == nil {
		return nil
	}

	s.mu.RLock()
	exe := s.cfg.VLCExePath
	port := s.cfg.VLCHTTPPort
	pass := s.cfg.VLCHTTPPassword
	s.mu.RUnlock()

	baseExe := strings.ToLower(strings.TrimSpace(exe))
	if runtime.GOOS == "windows" {
		if strings.HasPrefix(baseExe, `\\`) || strings.HasPrefix(baseExe, `//`) {
			return fmt.Errorf("caminho de rede UNC bloqueado por segurança: %s", exe)
		}
		if !strings.HasSuffix(baseExe, `\vlc.exe`) && !strings.HasSuffix(baseExe, `/vlc.exe`) && baseExe != "vlc.exe" {
			return fmt.Errorf("executável bloqueado por segurança: apenas vlc.exe é permitido (%s)", exe)
		}
	}

	args := []string{
		"--extraintf=http",
		"--http-host=127.0.0.1",
		fmt.Sprintf("--http-port=%d", port),
		fmt.Sprintf("--http-password=%s", pass),
	}
	cmd := exec.Command(exe, args...)
	if err := cmd.Start(); err != nil {
		return fmt.Errorf("não foi possível iniciar o VLC (%s): %w", exe, err)
	}

	deadline := time.Now().Add(6 * time.Second)
	for time.Now().Before(deadline) {
		time.Sleep(150 * time.Millisecond)
		if _, err := s.vlcRequest("/requests/status.json", 500*time.Millisecond); err == nil {
			return nil
		}
	}
	return fmt.Errorf("VLC iniciou, mas a interface HTTP na porta %d não respondeu (verifique o firewall ou senha HTTP do VLC)", port)
}

func (s *AppState) playOnLocalVLC(req PlayRequest) (matchedCount int, startedFile string, err error) {
	s.mu.RLock()
	musicRoot := s.cfg.MusicRoot
	s.mu.RUnlock()

	resolved, targetIdx := resolveItemsToLocalFiles(musicRoot, req.Items, req.CurrentIndex)
	if len(resolved) == 0 {
		return 0, "", fmt.Errorf("nenhum arquivo correspondente foi encontrado na pasta A+Musicas (%s)", musicRoot)
	}

	if err := s.ensureVLCRunning(); err != nil {
		return 0, "", err
	}

	// 1. Clear current playlist
	_, _ = s.vlcRequest("/requests/status.json?command=pl_empty", 1500*time.Millisecond)

	// 2. Enqueue all resolved local files
	for _, absPath := range resolved {
		mrl := localPathToFileURI(absPath)
		q := "/requests/status.json?command=in_enqueue&input=" + url.QueryEscape(mrl)
		if _, err := s.vlcRequest(q, 1500*time.Millisecond); err != nil {
			return 0, "", fmt.Errorf("falha ao enfileirar %s: %w", absPath, err)
		}
	}

	// 3. Read playlist.json to get the leaf ID of targetIdx
	plRaw, err := s.vlcRequest("/requests/playlist.json", 1500*time.Millisecond)
	if err != nil {
		return 0, "", err
	}
	var plRoot vlcPlaylistNode
	_ = json.Unmarshal(plRaw, &plRoot)
	leaves := collectPlaylistLeaves(plRoot)
	if len(leaves) == 0 {
		return 0, "", fmt.Errorf("a fila do VLC continuou vazia após adicionar os arquivos")
	}
	if targetIdx >= len(leaves) {
		targetIdx = 0
	}
	targetLeafID := leaves[targetIdx].ID

	// 4. Start playing targetLeafID
	_, err = s.vlcRequest("/requests/status.json?command=pl_play&id="+url.QueryEscape(targetLeafID), 1500*time.Millisecond)
	if err != nil {
		return 0, "", err
	}

	// 5. Seek to exact second once VLC begins playing
	sec := int(req.PositionMs / 1000)
	if sec > 0 {
		go func(targetSec int) {
			deadline := time.Now().Add(3500 * time.Millisecond)
			for time.Now().Before(deadline) {
				time.Sleep(100 * time.Millisecond)
				stRaw, err := s.vlcRequest("/requests/status.json", 600*time.Millisecond)
				if err != nil {
					continue
				}
				var st vlcStatusResp
				if json.Unmarshal(stRaw, &st) == nil && (st.State == "playing" || st.Length > 0) {
					_, _ = s.vlcRequest("/requests/status.json?command=seek&val="+strconv.Itoa(targetSec), 1000*time.Millisecond)
					// Second seek confirmation 200ms later for containers (MKV/MP4) that reset pts on initial vout open
					time.Sleep(220 * time.Millisecond)
					_, _ = s.vlcRequest("/requests/status.json?command=seek&val="+strconv.Itoa(targetSec), 1000*time.Millisecond)
					return
				}
			}
		}(sec)
	}

	return len(resolved), resolved[targetIdx], nil
}

func (s *AppState) stopOrPauseLocalVLC(mode string) error {
	if mode == "" {
		s.mu.RLock()
		mode = s.cfg.StopMode
		s.mu.RUnlock()
	}

	if mode == "close" {
		_, _ = s.vlcRequest("/requests/status.json?command=pl_stop", 700*time.Millisecond)
		if runtime.GOOS == "windows" {
			// Graceful WM_CLOSE first
			_ = exec.Command("taskkill", "/IM", "vlc.exe").Run()
			go func() {
				time.Sleep(1200 * time.Millisecond)
				if _, err := s.vlcRequest("/requests/status.json", 400*time.Millisecond); err == nil {
					_ = exec.Command("taskkill", "/F", "/IM", "vlc.exe").Run()
				}
			}()
		} else {
			_ = exec.Command("pkill", "vlc").Run()
		}
		return nil
	}

	// Default: pause
	_, err := s.vlcRequest("/requests/status.json?command=pl_forcepause", 900*time.Millisecond)
	return err
}

func (s *AppState) remotePlayPause() error {
	_, err := s.vlcRequest("/requests/status.json?command=pl_pause", 900*time.Millisecond)
	return err
}

func (s *AppState) remoteNext() error {
	_, err := s.vlcRequest("/requests/status.json?command=pl_next", 900*time.Millisecond)
	return err
}

func (s *AppState) remotePrev() error {
	_, err := s.vlcRequest("/requests/status.json?command=pl_previous", 900*time.Millisecond)
	return err
}

func (s *AppState) remoteClearQueue() error {
	_, _ = s.vlcRequest("/requests/status.json?command=pl_stop", 900*time.Millisecond)
	_, err := s.vlcRequest("/requests/status.json?command=pl_empty", 900*time.Millisecond)
	return err
}

func (s *AppState) remoteRemoveIndex(idx int) error {
	plRaw, err := s.vlcRequest("/requests/playlist.json", 1200*time.Millisecond)
	if err != nil {
		return err
	}
	var plRoot vlcPlaylistNode
	if err := json.Unmarshal(plRaw, &plRoot); err != nil {
		return err
	}
	leaves := collectPlaylistLeaves(plRoot)
	if idx < 0 || idx >= len(leaves) {
		return fmt.Errorf("índice inválido: %d (fila tem %d itens)", idx, len(leaves))
	}
	_, err = s.vlcRequest("/requests/status.json?command=pl_delete&id="+url.QueryEscape(leaves[idx].ID), 1200*time.Millisecond)
	return err
}

func (s *AppState) remoteSeek(posMs int64) error {
	if posMs < 0 {
		posMs = 0
	}
	sec := int(posMs / 1000)
	_, err := s.vlcRequest("/requests/status.json?command=seek&val="+strconv.Itoa(sec), 900*time.Millisecond)
	return err
}

func (s *AppState) remoteSetVolume(percent int) error {
	if percent < 0 {
		percent = 0
	} else if percent > 125 {
		percent = 125
	}
	val := (percent * 256) / 100
	_, err := s.vlcRequest("/requests/status.json?command=volume&val="+strconv.Itoa(val), 900*time.Millisecond)
	return err
}

func (s *AppState) remoteJumpToIndex(idx int) error {
	plRaw, err := s.vlcRequest("/requests/playlist.json", 1200*time.Millisecond)
	if err != nil {
		return err
	}
	var plRoot vlcPlaylistNode
	if err := json.Unmarshal(plRaw, &plRoot); err != nil {
		return err
	}
	leaves := collectPlaylistLeaves(plRoot)
	if len(leaves) == 0 {
		return fmt.Errorf("a fila do VLC está vazia")
	}
	if idx < 0 || idx >= len(leaves) {
		return fmt.Errorf("índice inválido: %d (fila tem %d itens)", idx, len(leaves))
	}
	_, err = s.vlcRequest("/requests/status.json?command=pl_play&id="+url.QueryEscape(leaves[idx].ID), 1200*time.Millisecond)
	return err
}

func (s *AppState) remoteSetMode(shuffle *bool, repeatMode string) error {
	stRaw, err := s.vlcRequest("/requests/status.json", 900*time.Millisecond)
	if err != nil {
		return err
	}
	var st vlcStatusResp
	if err := json.Unmarshal(stRaw, &st); err != nil {
		return err
	}
	if shuffle != nil && *shuffle != st.Random {
		if _, err := s.vlcRequest("/requests/status.json?command=pl_random", 900*time.Millisecond); err != nil {
			return err
		}
	}
	switch strings.ToLower(strings.TrimSpace(repeatMode)) {
	case "one":
		if !st.Repeat {
			if _, err := s.vlcRequest("/requests/status.json?command=pl_repeat", 900*time.Millisecond); err != nil {
				return err
			}
		}
		if st.Loop {
			if _, err := s.vlcRequest("/requests/status.json?command=pl_loop", 900*time.Millisecond); err != nil {
				return err
			}
		}
	case "all":
		if !st.Loop {
			if _, err := s.vlcRequest("/requests/status.json?command=pl_loop", 900*time.Millisecond); err != nil {
				return err
			}
		}
		if st.Repeat {
			if _, err := s.vlcRequest("/requests/status.json?command=pl_repeat", 900*time.Millisecond); err != nil {
				return err
			}
		}
	case "off":
		if st.Repeat {
			if _, err := s.vlcRequest("/requests/status.json?command=pl_repeat", 900*time.Millisecond); err != nil {
				return err
			}
		}
		if st.Loop {
			if _, err := s.vlcRequest("/requests/status.json?command=pl_loop", 900*time.Millisecond); err != nil {
				return err
			}
		}
	}
	return nil
}

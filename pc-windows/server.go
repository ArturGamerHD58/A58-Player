package main

import (
	"bytes"
	"crypto/subtle"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"net"
	"net/http"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"time"
)

const maxJSONBodyBytes = 2 << 20 // 2 MiB

func isLocalhost(r *http.Request) bool {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		host = r.RemoteAddr
	}
	return host == "127.0.0.1" || host == "::1"
}

func isSameOriginLocal(r *http.Request) bool {
	if sfs := strings.ToLower(strings.TrimSpace(r.Header.Get("Sec-Fetch-Site"))); sfs == "cross-site" {
		return false
	}
	origin := strings.TrimSpace(r.Header.Get("Origin"))
	if origin == "" {
		return true
	}
	u, err := url.Parse(origin)
	if err != nil {
		return false
	}
	if u.Scheme != "http" && u.Scheme != "https" {
		return false
	}
	h := u.Hostname()
	return h == "127.0.0.1" || h == "localhost" || h == "::1"
}

func requireLocalhost(w http.ResponseWriter, r *http.Request) bool {
	if !isLocalhost(r) || !isSameOriginLocal(r) {
		writeJSON(w, http.StatusForbidden, map[string]any{"ok": false, "error": "acesso permitido apenas localmente (127.0.0.1, mesma origem)"})
		return false
	}
	return true
}

func (s *AppState) requirePeerAuth(w http.ResponseWriter, r *http.Request) bool {
	if isLocalhost(r) {
		if !isSameOriginLocal(r) {
			writeJSON(w, http.StatusForbidden, map[string]any{"ok": false, "error": "origem externa bloqueada (CSRF)"})
			return false
		}
		return true
	}
	s.mu.RLock()
	expected := strings.TrimSpace(s.cfg.SyncToken)
	s.mu.RUnlock()
	if expected == "" {
		writeJSON(w, http.StatusUnauthorized, map[string]any{"ok": false, "error": "token de sincronização não configurado no PC"})
		return false
	}
	provided := strings.TrimSpace(r.Header.Get("X-Sync-Token"))
	if subtle.ConstantTimeCompare([]byte(provided), []byte(expected)) != 1 {
		writeJSON(w, http.StatusUnauthorized, map[string]any{"ok": false, "error": "token inválido ou ausente (X-Sync-Token)"})
		return false
	}
	return true
}

func isValidLocalVLCPath(p string) bool {
	lower := strings.ToLower(strings.TrimSpace(p))
	if lower == "" {
		return false
	}
	if runtime.GOOS == "windows" {
		if strings.HasPrefix(lower, `\\`) || strings.HasPrefix(lower, `//`) {
			return false
		}
		if len(lower) < 3 || lower[0] < 'a' || lower[0] > 'z' || lower[1] != ':' || (lower[2] != '\\' && lower[2] != '/') {
			return false
		}
		return strings.HasSuffix(lower, `\vlc.exe`) || strings.HasSuffix(lower, `/vlc.exe`)
	}
	return true
}

func writeJSON(w http.ResponseWriter, status int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(v)
}

func (s *AppState) buildMux() *http.ServeMux {
	mux := http.NewServeMux()

	mux.HandleFunc("/api/ping", func(w http.ResponseWriter, r *http.Request) {
		hostname, _ := os.Hostname()
		phoneIP, phonePort := s.getAndroidTarget()
		s.mu.RLock()
		musicRoot := s.cfg.MusicRoot
		stopMode := s.cfg.StopMode
		phoneName := s.discoveredName
		lastSeen := s.lastSeenUnix
		s.mu.RUnlock()

		_, rootErr := os.Stat(musicRoot)
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":             true,
			"role":           "pc",
			"name":           hostname,
			"lanIps":         listLocalLANIPs(),
			"musicRoot":      musicRoot,
			"musicRootValid": rootErr == nil,
			"stopMode":       stopMode,
			"phoneIp":        phoneIP,
			"phonePort":      phonePort,
			"phoneName":      phoneName,
			"phoneLastSeen":  lastSeen,
		})
	})

	mux.HandleFunc("/api/state", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		st := s.getLocalVLCState()
		writeJSON(w, http.StatusOK, st)
	})

	mux.HandleFunc("/api/play", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		r.Body = http.MaxBytesReader(w, r.Body, maxJSONBodyBytes)
		var req PlayRequest
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		matched, started, err := s.playOnLocalVLC(req)
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":           true,
			"matchedCount": matched,
			"totalCount":   len(req.Items),
			"startedFile":  filepath.Base(started),
		})
	})

	mux.HandleFunc("/api/stop", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		mode := r.URL.Query().Get("mode")
		if r.Body != nil {
			r.Body = http.MaxBytesReader(w, r.Body, 4096)
			var sr StopRequest
			if json.NewDecoder(r.Body).Decode(&sr) == nil && sr.Mode != "" {
				mode = sr.Mode
			}
		}
		err := s.stopOrPauseLocalVLC(mode)
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "mode": mode})
	})

	// Pull from Android phone -> play on PC -> pause/close Android VLC
	mux.HandleFunc("/api/pull", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		msg, err := s.pullFromPhone()
		if r.URL.Query().Get("format") == "text" {
			w.Header().Set("Content-Type", "text/plain; charset=utf-8")
			if err != nil {
				_, _ = w.Write([]byte("ERRO: " + err.Error()))
			} else {
				_, _ = w.Write([]byte("OK: " + msg))
			}
			return
		}
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "message": msg})
	})

	// Push from PC -> play on Android phone -> pause/close PC VLC
	mux.HandleFunc("/api/push", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		msg, err := s.pushToPhone()
		if r.URL.Query().Get("format") == "text" {
			w.Header().Set("Content-Type", "text/plain; charset=utf-8")
			if err != nil {
				_, _ = w.Write([]byte("ERRO: " + err.Error()))
			} else {
				_, _ = w.Write([]byte("OK: " + msg))
			}
			return
		}
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "message": msg})
	})

	// Direct in-process Lua extension helper: resolves local files & stops phone so Lua can also load playlist directly
	mux.HandleFunc("/api/lua/pull", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		w.Header().Set("Content-Type", "text/plain; charset=utf-8")
		phoneState, phoneIP, phonePort, err := s.fetchPhoneState()
		if err != nil {
			_, _ = fmt.Fprintf(w, "OK=0\nERROR=%s\n", strings.ReplaceAll(err.Error(), "\n", " "))
			return
		}
		s.mu.RLock()
		musicRoot := s.cfg.MusicRoot
		stopMode := s.cfg.StopMode
		s.mu.RUnlock()

		resolved, targetIdx := resolveItemsToLocalFiles(musicRoot, phoneState.Items, phoneState.CurrentIndex)
		if len(resolved) == 0 {
			_, _ = fmt.Fprintf(w, "OK=0\nERROR=Nenhum clipe correspondente encontrado em %s\n", musicRoot)
			return
		}
		// Pause/Close VLC on Android phone
		_ = s.sendPhoneStop(phoneIP, phonePort, stopMode)

		posSec := phoneState.PositionMs / 1000
		_, _ = fmt.Fprintf(w, "OK=1\nINDEX=%d\nPOS_SEC=%d\nTITLE=%s\n", targetIdx, posSec, strings.ReplaceAll(phoneState.CurrentTitle, "\n", " "))
		for _, abs := range resolved {
			_, _ = fmt.Fprintf(w, "MRL=%s\n", localPathToFileURI(abs))
		}
	})

	// Lua push endpoint receiving direct playlist state from VLC Lua memory (works even if VLC HTTP interface wasn't restarted yet!)
	mux.HandleFunc("/api/lua/push", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		w.Header().Set("Content-Type", "text/plain; charset=utf-8")
		if r.Method == http.MethodPost {
			r.Body = http.MaxBytesReader(w, r.Body, maxJSONBodyBytes)
			body, _ := io.ReadAll(r.Body)
			msg, err := s.pushLuaLinesToPhone(string(body))
			if err != nil {
				_, _ = fmt.Fprintf(w, "OK=0\nERROR=%s\n", strings.ReplaceAll(err.Error(), "\n", " "))
				return
			}
			s.mu.RLock()
			stopMode := s.cfg.StopMode
			s.mu.RUnlock()
			_, _ = fmt.Fprintf(w, "OK=1\nSTOP_MODE=%s\nMESSAGE=%s\n", stopMode, msg)
			return
		}
		msg, err := s.pushToPhone()
		if err != nil {
			_, _ = fmt.Fprintf(w, "OK=0\nERROR=%s\n", strings.ReplaceAll(err.Error(), "\n", " "))
			return
		}
		_, _ = fmt.Fprintf(w, "OK=1\nMESSAGE=%s\n", msg)
	})

	mux.HandleFunc("/api/lua/status", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		w.Header().Set("Content-Type", "text/plain; charset=utf-8")
		phoneState, phoneIP, _, err := s.fetchPhoneState()
		if err != nil {
			_, _ = fmt.Fprintf(w, "Celular: %s\n", err.Error())
			return
		}
		if !phoneState.HasMedia {
			_, _ = fmt.Fprintf(w, "Celular conectado (%s) — Nada tocando no VLC do celular agora.\n", phoneIP)
			return
		}
		sec := phoneState.PositionMs / 1000
		statusWord := "Pausado"
		if phoneState.Playing {
			statusWord = "Tocando"
		}
		_, _ = fmt.Fprintf(w, "Celular (%s) [%s]: %s (%02d:%02d) — Fila com %d item(ns)\n",
			phoneIP, statusWord, phoneState.CurrentTitle, sec/60, sec%60, len(phoneState.Items))
	})

	mux.HandleFunc("/api/peer-state", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		st, ip, port, err := s.fetchPhoneState()
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error(), "phoneIp": ip, "phonePort": port})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "phoneIp": ip, "phonePort": port, "state": st})
	})

	mux.HandleFunc("/api/discover", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		s.broadcastPresence("discover")
		time.Sleep(350 * time.Millisecond)
		ip, port := s.getAndroidTarget()
		s.mu.RLock()
		name := s.discoveredName
		s.mu.RUnlock()
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "phoneIp": ip, "phonePort": port, "phoneName": name})
	})

	mux.HandleFunc("/api/config", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		if r.Method == http.MethodGet {
			s.mu.RLock()
			cfg := s.cfg
			discIP := s.discoveredPhoneIP
			discName := s.discoveredName
			s.mu.RUnlock()
			writeJSON(w, http.StatusOK, map[string]any{
				"ok":                true,
				"config":            cfg,
				"discoveredPhoneIp": discIP,
				"discoveredName":    discName,
				"lanIps":            listLocalLANIPs(),
			})
			return
		}
		if r.Method == http.MethodPost {
			r.Body = http.MaxBytesReader(w, r.Body, 16384)
			var incoming Config
			if err := json.NewDecoder(r.Body).Decode(&incoming); err != nil {
				writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
				return
			}
			if strings.TrimSpace(incoming.VLCExePath) != "" {
				candidate := strings.TrimSpace(incoming.VLCExePath)
				if info, err := os.Stat(candidate); err == nil && info.IsDir() {
					candidate = filepath.Join(candidate, "vlc.exe")
				}
				if !isValidLocalVLCPath(candidate) {
					writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "selecione uma pasta local do VLC (caminhos de rede UNC são bloqueados)"})
					return
				}
				if info, err := os.Stat(candidate); err != nil || info.IsDir() {
					writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "vlc.exe não encontrado em: " + candidate})
					return
				}
				s.mu.Lock()
				s.cfg.VLCExePath = candidate
				s.mu.Unlock()
			}
			s.mu.Lock()
			if strings.TrimSpace(incoming.MusicRoot) != "" {
				s.cfg.MusicRoot = strings.TrimSpace(incoming.MusicRoot)
			}
			if tok := strings.TrimSpace(incoming.SyncToken); tok != "" {
				if len(tok) < 4 {
					s.mu.Unlock()
					writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "o Token/PIN precisa ter pelo menos 4 caracteres"})
					return
				}
				s.cfg.SyncToken = tok
			}
			if incoming.StopMode == "pause" || incoming.StopMode == "close" {
				s.cfg.StopMode = incoming.StopMode
			}
			s.cfg.AndroidIP = strings.TrimSpace(incoming.AndroidIP)
			if incoming.AndroidPort > 0 {
				s.cfg.AndroidPort = incoming.AndroidPort
			}
			s.mu.Unlock()
			_ = s.saveConfig()
			writeJSON(w, http.StatusOK, map[string]any{"ok": true})
			return
		}
	})

	mux.HandleFunc("/api/pick-folder", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		if runtime.GOOS != "windows" {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": "Seletor visual disponível apenas no Windows"})
			return
		}
		psScript := `Add-Type -AssemblyName System.Windows.Forms; $f = New-Object System.Windows.Forms.FolderBrowserDialog; $f.Description = 'Selecione a pasta espelhada A+Musicas'; if ($f.ShowDialog() -eq 'OK') { Write-Output $f.SelectedPath }`
		out, err := exec.Command("powershell", "-NoProfile", "-STA", "-Command", psScript).Output()
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		chosen := strings.TrimSpace(string(out))
		if chosen == "" {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "cancelled": true})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "path": chosen})
	})

	mux.HandleFunc("/api/remote/playpause", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		if err := s.remotePlayPause(); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/remote/next", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		if err := s.remoteNext(); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/remote/prev", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		if err := s.remotePrev(); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/remote/seek", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		var req struct {
			PositionMs int64 `json:"positionMs"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := s.remoteSeek(req.PositionMs); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "positionMs": req.PositionMs})
	})

	mux.HandleFunc("/api/remote/volume", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		var req struct {
			Volume int `json:"volume"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := s.remoteSetVolume(req.Volume); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "volume": req.Volume})
	})

	mux.HandleFunc("/api/remote/jump", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		var req struct {
			Index int `json:"index"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := s.remoteJumpToIndex(req.Index); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "index": req.Index})
	})

	mux.HandleFunc("/api/remote/mode", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		var req struct {
			Shuffle *bool  `json:"shuffle"`
			Repeat  string `json:"repeat"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := s.remoteSetMode(req.Shuffle, req.Repeat); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/remote/clear", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		if err := s.remoteClearQueue(); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/remote/remove", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		var req struct {
			Index int `json:"index"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if err := s.remoteRemoveIndex(req.Index); err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "index": req.Index})
	})

	mux.HandleFunc("/api/library", func(w http.ResponseWriter, r *http.Request) {
		if !s.requirePeerAuth(w, r) {
			return
		}
		s.mu.RLock()
		musicRoot := s.cfg.MusicRoot
		s.mu.RUnlock()

		type libItem struct {
			RelPath  string `json:"relPath"`
			FileName string `json:"fileName"`
			Title    string `json:"title"`
			Folder   string `json:"folder"`
		}
		var items []libItem
		info, err := os.Stat(musicRoot)
		if err == nil && info.IsDir() {
			_ = filepath.WalkDir(musicRoot, func(path string, d fs.DirEntry, walkErr error) error {
				if walkErr != nil || d.IsDir() {
					return nil
				}
				name := d.Name()
				if strings.HasPrefix(name, ".") || !isMediaFile(name) {
					return nil
				}
				rel, relErr := filepath.Rel(musicRoot, path)
				if relErr != nil {
					return nil
				}
				relSlash := filepath.ToSlash(rel)
				folder := ""
				if dir := filepath.ToSlash(filepath.Dir(rel)); dir != "." {
					folder = dir
				}
				ext := filepath.Ext(name)
				items = append(items, libItem{
					RelPath:  relSlash,
					FileName: name,
					Title:    strings.TrimSuffix(name, ext),
					Folder:   folder,
				})
				return nil
			})
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":        true,
			"musicRoot": musicRoot,
			"count":     len(items),
			"items":     items,
		})
	})

	s.registerSyncRoutes(mux)

	mux.HandleFunc("/api/show-window", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		s.mu.RLock()
		port := s.cfg.ListenPort
		s.mu.RUnlock()
		openDashboardWindow(fmt.Sprintf("http://127.0.0.1:%d", port))
		writeJSON(w, http.StatusOK, map[string]any{"ok": true})
	})

	mux.HandleFunc("/api/shutdown", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{"ok": true, "message": "Serviço encerrado. Tráfego de rede bloqueado."})
		if s.shutdownFn != nil {
			s.shutdownFn()
		}
	})

	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		if exePath, err := os.Executable(); err == nil {
			extUI := filepath.Join(filepath.Dir(exePath), "ui.html")
			if raw, err := os.ReadFile(extUI); err == nil {
				_, _ = w.Write(raw)
				return
			}
		}
		_, _ = w.Write([]byte(dashboardHTML))
	})

	return mux
}

func (s *AppState) addSyncTokenHeader(req *http.Request) {
	s.mu.RLock()
	tok := strings.TrimSpace(s.cfg.SyncToken)
	s.mu.RUnlock()
	if tok != "" {
		req.Header.Set("X-Sync-Token", tok)
	}
}

func (s *AppState) fetchPhoneState() (*PlaybackState, string, int, error) {
	ip, port := s.getAndroidTarget()
	if ip == "" {
		s.broadcastPresence("discover")
		time.Sleep(400 * time.Millisecond)
		ip, port = s.getAndroidTarget()
	}
	if ip == "" {
		return nil, "", port, fmt.Errorf("celular não encontrado na rede Wi-Fi (abra o app A+Musicas Sync no celular ou informe o IP dele)")
	}
	client := &http.Client{Timeout: 3 * time.Second}
	httpReq, err := http.NewRequest(http.MethodGet, fmt.Sprintf("http://%s:%d/api/state", ip, port), nil)
	if err != nil {
		return nil, ip, port, err
	}
	s.addSyncTokenHeader(httpReq)
	resp, err := client.Do(httpReq)
	if err != nil {
		return nil, ip, port, fmt.Errorf("não foi possível conectar ao celular em %s:%d (%v)", ip, port, err)
	}
	defer resp.Body.Close()
	if resp.StatusCode == http.StatusUnauthorized {
		return nil, ip, port, fmt.Errorf("token de pareamento incorreto no celular")
	}
	var st PlaybackState
	if err := json.NewDecoder(resp.Body).Decode(&st); err != nil {
		return nil, ip, port, err
	}
	if !st.OK && st.Error != "" {
		return nil, ip, port, fmt.Errorf("%s", st.Error)
	}
	return &st, ip, port, nil
}

func (s *AppState) sendPhoneStop(ip string, port int, mode string) error {
	payload, _ := json.Marshal(StopRequest{Mode: mode})
	client := &http.Client{Timeout: 2500 * time.Millisecond}
	httpReq, err := http.NewRequest(http.MethodPost, fmt.Sprintf("http://%s:%d/api/stop", ip, port), bytes.NewReader(payload))
	if err != nil {
		return err
	}
	httpReq.Header.Set("Content-Type", "application/json")
	s.addSyncTokenHeader(httpReq)
	resp, err := client.Do(httpReq)
	if err != nil {
		return err
	}
	_ = resp.Body.Close()
	return nil
}

func (s *AppState) pullFromPhone() (string, error) {
	phoneState, ip, port, err := s.fetchPhoneState()
	if err != nil {
		return "", err
	}
	if !phoneState.HasMedia || len(phoneState.Items) == 0 {
		return "", fmt.Errorf("o VLC do celular não está com nenhuma música/clipe aberto no momento")
	}

	s.mu.RLock()
	stopMode := s.cfg.StopMode
	s.mu.RUnlock()

	// Start PC VLC FIRST so we don't pause the phone if the PC fails to resolve/start
	matched, started, err := s.playOnLocalVLC(PlayRequest{
		CurrentIndex: phoneState.CurrentIndex,
		PositionMs:   phoneState.PositionMs,
		Items:        phoneState.Items,
	})
	if err != nil {
		return "", err
	}
	_ = s.sendPhoneStop(ip, port, stopMode)
	sec := phoneState.PositionMs / 1000
	return fmt.Sprintf("Tocando %s (%02d:%02d) — %d clipe(s) na fila", filepath.Base(started), sec/60, sec%60, matched), nil
}

func (s *AppState) pushToPhone() (string, error) {
	localState := s.getLocalVLCState()
	if !localState.VLCRunning {
		return "", fmt.Errorf("o VLC do PC não está aberto")
	}
	if !localState.HasMedia || len(localState.Items) == 0 {
		return "", fmt.Errorf("a fila do VLC do PC está vazia")
	}
	return s.sendPlayRequestToPhone(PlayRequest{
		CurrentIndex: localState.CurrentIndex,
		PositionMs:   localState.PositionMs,
		Items:        localState.Items,
	}, true)
}

func (s *AppState) pushLuaLinesToPhone(raw string) (string, error) {
	s.mu.RLock()
	musicRoot := s.cfg.MusicRoot
	s.mu.RUnlock()

	var currentIndex int
	var posMs int64
	var items []MediaItem

	for _, line := range strings.Split(raw, "\n") {
		line = strings.TrimSpace(line)
		if strings.HasPrefix(line, "INDEX=") {
			_, _ = fmt.Sscanf(strings.TrimPrefix(line, "INDEX="), "%d", &currentIndex)
		} else if strings.HasPrefix(line, "POS_MS=") {
			_, _ = fmt.Sscanf(strings.TrimPrefix(line, "POS_MS="), "%d", &posMs)
		} else if strings.HasPrefix(line, "ITEM=") {
			parts := strings.SplitN(strings.TrimPrefix(line, "ITEM="), "\t", 2)
			uri := parts[0]
			title := ""
			if len(parts) > 1 {
				title = parts[1]
			}
			items = append(items, extractMediaItemFromURI(uri, title, musicRoot))
		}
	}
	if len(items) == 0 {
		return "", fmt.Errorf("a fila do VLC do PC está vazia")
	}
	// Lua handles pausing/stopping in-process or we also trigger if close mode
	msg, err := s.sendPlayRequestToPhone(PlayRequest{
		CurrentIndex: currentIndex,
		PositionMs:   posMs,
		Items:        items,
	}, false)
	if err != nil {
		return "", err
	}
	s.mu.RLock()
	stopMode := s.cfg.StopMode
	s.mu.RUnlock()
	if stopMode == "close" {
		go func() {
			time.Sleep(250 * time.Millisecond)
			_ = s.stopOrPauseLocalVLC("close")
		}()
	}
	return msg, nil
}

func (s *AppState) sendPlayRequestToPhone(req PlayRequest, alsoStopLocal bool) (string, error) {
	ip, port := s.getAndroidTarget()
	if ip == "" {
		s.broadcastPresence("discover")
		time.Sleep(400 * time.Millisecond)
		ip, port = s.getAndroidTarget()
	}
	if ip == "" {
		return "", fmt.Errorf("celular não encontrado na rede Wi-Fi (abra o app A+Musicas Sync no celular ou configure o IP)")
	}

	payload, _ := json.Marshal(req)
	client := &http.Client{Timeout: 8 * time.Second}
	httpReq, err := http.NewRequest(http.MethodPost, fmt.Sprintf("http://%s:%d/api/play", ip, port), bytes.NewReader(payload))
	if err != nil {
		return "", err
	}
	httpReq.Header.Set("Content-Type", "application/json")
	s.addSyncTokenHeader(httpReq)
	resp, err := client.Do(httpReq)
	if err != nil {
		return "", fmt.Errorf("falha ao enviar para o celular (%s:%d): %v", ip, port, err)
	}
	defer resp.Body.Close()

	var res struct {
		OK           bool   `json:"ok"`
		Error        string `json:"error"`
		MatchedCount int    `json:"matchedCount"`
		StartedFile  string `json:"startedFile"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&res); err != nil {
		return "", err
	}
	if !res.OK {
		return "", fmt.Errorf("celular respondeu: %s", res.Error)
	}

	if alsoStopLocal {
		s.mu.RLock()
		stopMode := s.cfg.StopMode
		s.mu.RUnlock()
		_ = s.stopOrPauseLocalVLC(stopMode)
	}

	sec := req.PositionMs / 1000
	return fmt.Sprintf("Enviado p/ celular: %s (%02d:%02d) — %d clipe(s)", res.StartedFile, sec/60, sec%60, res.MatchedCount), nil
}

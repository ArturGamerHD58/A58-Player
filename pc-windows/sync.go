package main

import (
	"crypto/subtle"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
)

const maxSyncFileBytes = 512 << 20 // 512 MiB per media file

type SyncFileEntry struct {
	RelPath     string `json:"relPath"`
	Size        int64  `json:"size"`
	ModTimeUnix int64  `json:"modTimeUnix"`
}

var windowsReservedNames = map[string]bool{
	"con": true, "prn": true, "aux": true, "nul": true,
	"com1": true, "com2": true, "com3": true, "com4": true, "com5": true, "com6": true, "com7": true, "com8": true, "com9": true,
	"lpt1": true, "lpt2": true, "lpt3": true, "lpt4": true, "lpt5": true, "lpt6": true, "lpt7": true, "lpt8": true, "lpt9": true,
}

// requireSyncTokenStrict enforces X-Sync-Token on all /api/sync/* endpoints,
// including requests arriving over USB (adb reverse -> 127.0.0.1).
func (s *AppState) requireSyncTokenStrict(w http.ResponseWriter, r *http.Request) bool {
	if !isSameOriginLocal(r) {
		writeJSON(w, http.StatusForbidden, map[string]any{"ok": false, "error": "origem externa bloqueada (CSRF)"})
		return false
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

// sanitizeSyncRelPath validates a relative path for bidirectional media sync.
// Blocks path traversal, absolute paths, drive letters, dotfiles, Windows reserved names,
// and any non-media file extension (prevents uploading .exe/.bat/.ps1/etc).
func sanitizeSyncRelPath(raw string) (string, error) {
	if strings.ContainsRune(raw, 0) {
		return "", fmt.Errorf("caminho inválido (null byte)")
	}
	norm := strings.ReplaceAll(strings.TrimSpace(raw), "\\", "/")
	if norm == "" || strings.HasPrefix(norm, "/") || strings.Contains(norm, ":") {
		return "", fmt.Errorf("caminho relativo inválido: %q", raw)
	}
	parts := strings.Split(norm, "/")
	cleanParts := make([]string, 0, len(parts))
	for _, p := range parts {
		if p == "" || p == "." || p == ".." {
			return "", fmt.Errorf("segmento de caminho proibido em %q", raw)
		}
		if strings.HasPrefix(p, ".") {
			return "", fmt.Errorf("arquivos/pastas ocultas não são permitidos: %q", p)
		}
		baseNoExt := strings.ToLower(strings.TrimSuffix(p, filepath.Ext(p)))
		if windowsReservedNames[baseNoExt] {
			return "", fmt.Errorf("nome reservado do Windows bloqueado: %q", p)
		}
		cleanParts = append(cleanParts, p)
	}
	fileName := cleanParts[len(cleanParts)-1]
	if !isMediaFile(fileName) {
		return "", fmt.Errorf("extensão não permitida para sincronização: %s", filepath.Ext(fileName))
	}
	return strings.Join(cleanParts, "/"), nil
}

func resolveSafeSyncTarget(musicRoot, rawRel string) (absTarget string, cleanRel string, err error) {
	cleanRel, err = sanitizeSyncRelPath(rawRel)
	if err != nil {
		return "", "", err
	}
	absRoot, err := filepath.Abs(musicRoot)
	if err != nil {
		return "", "", err
	}
	if realRoot, err := filepath.EvalSymlinks(absRoot); err == nil {
		absRoot = realRoot
	}
	candidate := filepath.Join(absRoot, filepath.FromSlash(cleanRel))
	if !isWithinRoot(absRoot, candidate) {
		return "", "", fmt.Errorf("acesso fora da pasta de músicas bloqueado")
	}
	// If target exists, ensure it is not a symlink escaping musicRoot
	if info, statErr := os.Lstat(candidate); statErr == nil {
		if info.Mode()&os.ModeSymlink != 0 {
			return "", "", fmt.Errorf("symlinks não são permitidos na sincronização")
		}
	}
	return candidate, cleanRel, nil
}

func (s *AppState) buildSyncManifest() ([]SyncFileEntry, error) {
	s.mu.RLock()
	musicRoot := s.cfg.MusicRoot
	s.mu.RUnlock()

	info, err := os.Stat(musicRoot)
	if err != nil || !info.IsDir() {
		return nil, fmt.Errorf("pasta de músicas não encontrada: %s", musicRoot)
	}
	entries := make([]SyncFileEntry, 0)
	err = filepath.WalkDir(musicRoot, func(path string, d fs.DirEntry, walkErr error) error {
		if walkErr != nil {
			return nil
		}
		name := d.Name()
		if d.IsDir() {
			if path != musicRoot && strings.HasPrefix(name, ".") {
				return filepath.SkipDir
			}
			return nil
		}
		if d.Type()&os.ModeSymlink != 0 || strings.HasPrefix(name, ".") || !isMediaFile(name) {
			return nil
		}
		rel, relErr := filepath.Rel(musicRoot, path)
		if relErr != nil {
			return nil
		}
		fi, infoErr := d.Info()
		if infoErr != nil {
			return nil
		}
		entries = append(entries, SyncFileEntry{
			RelPath:     filepath.ToSlash(rel),
			Size:        fi.Size(),
			ModTimeUnix: fi.ModTime().Unix(),
		})
		return nil
	})
	return entries, err
}

func findADBPath() string {
	if p, err := exec.LookPath("adb"); err == nil {
		return p
	}
	if runtime.GOOS == "windows" {
		localApp := os.Getenv("LOCALAPPDATA")
		if localApp != "" {
			cand := filepath.Join(localApp, "Android", "Sdk", "platform-tools", "adb.exe")
			if _, err := os.Stat(cand); err == nil {
				return cand
			}
		}
	}
	return ""
}

// setupADBUSBBridge runs `adb reverse tcp:<port> tcp:<port>` so the Android app
// can sync directly with the PC over USB at http://127.0.0.1:<port> without Wi-Fi.
func (s *AppState) setupADBUSBBridge() (connected bool, detail string) {
	adb := findADBPath()
	if adb == "" {
		return false, "adb não encontrado neste PC"
	}
	s.mu.RLock()
	port := s.cfg.ListenPort
	s.mu.RUnlock()
	if port <= 0 {
		port = DefaultPCPort
	}
	spec := fmt.Sprintf("tcp:%d", port)
	out, err := exec.Command(adb, "reverse", spec, spec).CombinedOutput()
	if err != nil {
		return false, strings.TrimSpace(string(out))
	}
	return true, fmt.Sprintf("USB ativo via adb reverse (%s)", spec)
}

func (s *AppState) registerSyncRoutes(mux *http.ServeMux) {
	// Lists all media files inside musicRoot so Android can diff missing files in both directions.
	mux.HandleFunc("/api/sync/manifest", func(w http.ResponseWriter, r *http.Request) {
		if !s.requireSyncTokenStrict(w, r) {
			return
		}
		entries, err := s.buildSyncManifest()
		if err != nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":    true,
			"count": len(entries),
			"files": entries,
		})
	})

	// Streams a single media file from PC -> Android.
	mux.HandleFunc("/api/sync/file", func(w http.ResponseWriter, r *http.Request) {
		if !s.requireSyncTokenStrict(w, r) {
			return
		}
		if r.Method != http.MethodGet {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use GET"})
			return
		}
		s.mu.RLock()
		musicRoot := s.cfg.MusicRoot
		s.mu.RUnlock()

		absTarget, _, err := resolveSafeSyncTarget(musicRoot, r.URL.Query().Get("relPath"))
		if err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		f, err := os.Open(absTarget)
		if err != nil {
			writeJSON(w, http.StatusNotFound, map[string]any{"ok": false, "error": "arquivo não encontrado"})
			return
		}
		defer f.Close()
		fi, err := f.Stat()
		if err != nil || fi.IsDir() {
			writeJSON(w, http.StatusNotFound, map[string]any{"ok": false, "error": "arquivo inválido"})
			return
		}
		w.Header().Set("X-Content-Type-Options", "nosniff")
		http.ServeContent(w, r, fi.Name(), fi.ModTime(), f)
	})

	// Receives a single missing media file from Android -> PC (atomic write, never overwrites).
	mux.HandleFunc("/api/sync/upload", func(w http.ResponseWriter, r *http.Request) {
		if !s.requireSyncTokenStrict(w, r) {
			return
		}
		if r.Method != http.MethodPost {
			writeJSON(w, http.StatusMethodNotAllowed, map[string]any{"ok": false, "error": "use POST"})
			return
		}
		s.mu.RLock()
		musicRoot := s.cfg.MusicRoot
		s.mu.RUnlock()

		absTarget, cleanRel, err := resolveSafeSyncTarget(musicRoot, r.URL.Query().Get("relPath"))
		if err != nil {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		if _, err := os.Stat(absTarget); err == nil {
			writeJSON(w, http.StatusOK, map[string]any{"ok": true, "skipped": true, "relPath": cleanRel})
			return
		}

		parentDir := filepath.Dir(absTarget)
		if err := os.MkdirAll(parentDir, 0755); err != nil {
			writeJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		// Verify resolved parent directory stays inside musicRoot (blocks symlinked parent dir)
		absRoot, _ := filepath.Abs(musicRoot)
		if realRoot, err := filepath.EvalSymlinks(absRoot); err == nil {
			absRoot = realRoot
		}
		if realParent, err := filepath.EvalSymlinks(parentDir); err == nil && !isWithinRoot(absRoot, realParent) {
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "pasta de destino fora da raiz bloqueada"})
			return
		}

		r.Body = http.MaxBytesReader(w, r.Body, maxSyncFileBytes)
		tmpFile, err := os.CreateTemp(parentDir, ".vlcsync-*.tmp")
		if err != nil {
			writeJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		tmpPath := tmpFile.Name()
		written, copyErr := io.Copy(tmpFile, r.Body)
		closeErr := tmpFile.Close()
		if copyErr != nil || closeErr != nil {
			_ = os.Remove(tmpPath)
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": fmt.Sprintf("falha ao salvar arquivo: %v", copyErr)})
			return
		}
		if written == 0 {
			_ = os.Remove(tmpPath)
			writeJSON(w, http.StatusBadRequest, map[string]any{"ok": false, "error": "arquivo vazio rejeitado"})
			return
		}
		if err := os.Rename(tmpPath, absTarget); err != nil {
			_ = os.Remove(tmpPath)
			writeJSON(w, http.StatusInternalServerError, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":      true,
			"relPath": cleanRel,
			"bytes":   written,
		})
	})

	// Localhost-only helper to activate USB adb reverse tunnel from PC dashboard.
	mux.HandleFunc("/api/sync/usb-bridge", func(w http.ResponseWriter, r *http.Request) {
		if !requireLocalhost(w, r) {
			return
		}
		ok, detail := s.setupADBUSBBridge()
		writeJSON(w, http.StatusOK, map[string]any{
			"ok":     ok,
			"detail": detail,
		})
	})
}

var _ = json.Marshal // keep json import available if extended

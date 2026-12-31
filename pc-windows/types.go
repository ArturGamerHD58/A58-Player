package main

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
)

const (
	DefaultPCPort      = 47820
	DefaultAndroidPort = 47822
	DiscoveryUDPPort   = 47821
	FolderMarkerName   = "A+Musicas"
)

type MediaItem struct {
	RelPath  string `json:"relPath"`
	FileName string `json:"fileName"`
	Title    string `json:"title"`
}

type PlaybackState struct {
	OK           bool        `json:"ok"`
	Error        string      `json:"error,omitempty"`
	Role         string      `json:"role"`
	DeviceName   string      `json:"deviceName"`
	VLCRunning   bool        `json:"vlcRunning"`
	Playing      bool        `json:"playing"`
	HasMedia     bool        `json:"hasMedia"`
	CurrentIndex int         `json:"currentIndex"`
	PositionMs   int64       `json:"positionMs"`
	DurationMs   int64       `json:"durationMs"`
	CurrentTitle string      `json:"currentTitle"`
	Volume       int         `json:"volume"`
	Shuffle      bool        `json:"shuffle"`
	RepeatMode   string      `json:"repeatMode"` // "off", "all", "one"
	Items        []MediaItem `json:"items"`
}

type PlayRequest struct {
	CurrentIndex int         `json:"currentIndex"`
	PositionMs   int64       `json:"positionMs"`
	Items        []MediaItem `json:"items"`
}

type StopRequest struct {
	Mode string `json:"mode"` // "pause" or "close"
}

type DiscoveryPacket struct {
	Type string `json:"type"` // "discover" or "announce"
	Role string `json:"role"` // "pc" or "android"
	Name string `json:"name"`
	Port int    `json:"port"`
}

type Config struct {
	MusicRoot       string `json:"musicRoot"`
	VLCExePath      string `json:"vlcExePath"`
	VLCHTTPPort     int    `json:"vlcHttpPort"`
	VLCHTTPPassword string `json:"vlcHttpPassword"`
	SyncToken       string `json:"syncToken"`
	StopMode        string `json:"stopMode"` // "pause" or "close"
	AndroidIP       string `json:"androidIp"`
	AndroidPort     int    `json:"androidPort"`
	ListenPort      int    `json:"listenPort"`
}

func generateRandomToken(numBytes int) string {
	b := make([]byte, numBytes)
	if _, err := rand.Read(b); err != nil {
		return "change-me-sync-token"
	}
	return hex.EncodeToString(b)
}

type AppState struct {
	mu                sync.RWMutex
	cfg               Config
	cfgPath           string
	discoveredPhoneIP string
	discoveredName    string
	discoveredPort    int
	lastSeenUnix      int64
	shutdownFn        func()
}

func getConfigDir() string {
	if runtime.GOOS == "windows" {
		if appData := os.Getenv("APPDATA"); appData != "" {
			return filepath.Join(appData, "VlcAMusicasSync")
		}
	}
	home, _ := os.UserHomeDir()
	return filepath.Join(home, ".vlc-amusicas-sync")
}

var folderMarkerVariants = []string{
	"A + Músicas",
	"A + Musicas",
	"A+Músicas",
	"A+Musicas",
}

func detectDefaultMusicRoot() string {
	home, _ := os.UserHomeDir()
	var candidates []string
	for _, folderName := range folderMarkerVariants {
		candidates = append(candidates,
			filepath.Join(home, folderName),
			filepath.Join(home, "Music", folderName),
			filepath.Join(home, "Músicas", folderName),
			filepath.Join(home, "Videos", folderName),
			filepath.Join(home, "Vídeos", folderName),
			filepath.Join(home, "Desktop", folderName),
			filepath.Join(home, "Downloads", folderName),
			filepath.Join(home, "OneDrive", folderName),
			filepath.Join(home, "OneDrive", "Music", folderName),
		)
	}
	if runtime.GOOS == "windows" {
		for _, drive := range []string{"C:\\", "D:\\", "E:\\", "F:\\"} {
			for _, folderName := range folderMarkerVariants {
				candidates = append(candidates,
					filepath.Join(drive, folderName),
					filepath.Join(drive, "Musicas", folderName),
					filepath.Join(drive, "Midia", folderName),
				)
			}
		}
	}
	for _, c := range candidates {
		if info, err := os.Stat(c); err == nil && info.IsDir() {
			return c
		}
	}
	return filepath.Join(home, "Music", FolderMarkerName)
}

func detectVLCExePath() string {
	if runtime.GOOS == "windows" {
		candidates := []string{
			`C:\Program Files\VideoLAN\VLC\vlc.exe`,
			`C:\Program Files (x86)\VideoLAN\VLC\vlc.exe`,
			filepath.Join(os.Getenv("LOCALAPPDATA"), `Programs\VideoLAN\VLC\vlc.exe`),
		}
		for _, c := range candidates {
			if _, err := os.Stat(c); err == nil {
				return c
			}
		}
		return `C:\Program Files\VideoLAN\VLC\vlc.exe`
	}
	return "vlc"
}

// ensureVLCRC configures %APPDATA%\vlc\vlcrc so VLC's HTTP interface works even
// when VLC is opened manually by double-clicking a video file in Explorer.
func ensureVLCRC(defaultPassword string, defaultPort int) (password string, port int) {
	password = defaultPassword
	port = defaultPort
	if runtime.GOOS != "windows" {
		return
	}
	appData := os.Getenv("APPDATA")
	if appData == "" {
		return
	}
	vlcDir := filepath.Join(appData, "vlc")
	vlcrcPath := filepath.Join(vlcDir, "vlcrc")
	data, err := os.ReadFile(vlcrcPath)
	if err != nil {
		// vlcrc doesn't exist yet; create minimal one bound strictly to 127.0.0.1 with random password
		_ = os.MkdirAll(vlcDir, 0755)
		minimal := "[core]\r\nextraintf=http\r\none-instance=1\r\none-instance-when-started-from-file=1\r\n\r\n[lua]\r\nhttp-host=127.0.0.1\r\nhttp-password=" + password + "\r\nhttp-port=8080\r\n"
		_ = os.WriteFile(vlcrcPath, []byte(minimal), 0600)
		return
	}

	lines := strings.Split(string(data), "\n")
	changed := false
	foundExtraIntf := false
	foundLuaPass := false
	foundLuaHost := false

	for i, rawLine := range lines {
		line := strings.TrimSpace(rawLine)
		if strings.HasPrefix(line, "http-port=") {
			val := strings.TrimPrefix(line, "http-port=")
			var p int
			if err := json.Unmarshal([]byte(val), &p); err == nil && p > 0 {
				port = p
			}
		}
		if strings.HasPrefix(line, "http-host=") {
			existingHost := strings.TrimSpace(strings.TrimPrefix(line, "http-host="))
			foundLuaHost = true
			if existingHost != "127.0.0.1" && existingHost != "::1" && existingHost != "localhost" {
				lines[i] = "http-host=127.0.0.1"
				changed = true
			}
		} else if strings.HasPrefix(line, "#http-host=") && !foundLuaHost {
			lines[i] = "http-host=127.0.0.1"
			foundLuaHost = true
			changed = true
		}
		if strings.HasPrefix(line, "http-password=") {
			existing := strings.TrimSpace(strings.TrimPrefix(line, "http-password="))
			if existing != "" && existing != "vlcsync" {
				password = existing
				foundLuaPass = true
			} else {
				lines[i] = "http-password=" + password
				foundLuaPass = true
				changed = true
			}
		} else if strings.HasPrefix(line, "#http-password=") && !foundLuaPass {
			lines[i] = "http-password=" + password
			foundLuaPass = true
			changed = true
		}

		if strings.HasPrefix(line, "extraintf=") {
			val := strings.TrimSpace(strings.TrimPrefix(line, "extraintf="))
			foundExtraIntf = true
			if !strings.Contains(val, "http") {
				if val == "" {
					lines[i] = "extraintf=http"
				} else {
					lines[i] = "extraintf=" + val + ":http"
				}
				changed = true
			}
		} else if strings.HasPrefix(line, "#extraintf=") && !foundExtraIntf {
			lines[i] = "extraintf=http"
			foundExtraIntf = true
			changed = true
		}
	}

	if !foundExtraIntf {
		lines = append(lines, "extraintf=http")
		changed = true
	}
	if !foundLuaHost {
		lines = append(lines, "http-host=127.0.0.1")
		changed = true
	}
	if !foundLuaPass {
		lines = append(lines, "http-password="+password)
		changed = true
	}

	if changed {
		_ = os.WriteFile(vlcrcPath+".bak", data, 0600)
		_ = os.WriteFile(vlcrcPath, []byte(strings.Join(lines, "\n")), 0600)
	}
	return
}

func loadOrInitConfig() (*AppState, error) {
	dir := getConfigDir()
	_ = os.MkdirAll(dir, 0755)
	cfgPath := filepath.Join(dir, "config.json")

	cfg := Config{
		MusicRoot:       detectDefaultMusicRoot(),
		VLCExePath:      detectVLCExePath(),
		VLCHTTPPort:     8080,
		VLCHTTPPassword: generateRandomToken(16),
		SyncToken:       generateRandomToken(12),
		StopMode:        "pause",
		AndroidPort:     DefaultAndroidPort,
		ListenPort:      DefaultPCPort,
	}

	if raw, err := os.ReadFile(cfgPath); err == nil {
		_ = json.Unmarshal(raw, &cfg)
	}
	if cfg.ListenPort == 0 {
		cfg.ListenPort = DefaultPCPort
	}
	if cfg.AndroidPort == 0 {
		cfg.AndroidPort = DefaultAndroidPort
	}
	if cfg.VLCHTTPPort == 0 {
		cfg.VLCHTTPPort = 8080
	}
	if cfg.VLCHTTPPassword == "" || cfg.VLCHTTPPassword == "vlcsync" {
		cfg.VLCHTTPPassword = generateRandomToken(16)
	}
	if strings.TrimSpace(cfg.SyncToken) == "" {
		cfg.SyncToken = generateRandomToken(12)
	}
	if cfg.StopMode != "pause" && cfg.StopMode != "close" {
		cfg.StopMode = "pause"
	}

	actualPass, actualPort := ensureVLCRC(cfg.VLCHTTPPassword, cfg.VLCHTTPPort)
	cfg.VLCHTTPPassword = actualPass
	cfg.VLCHTTPPort = actualPort

	st := &AppState{
		cfg:     cfg,
		cfgPath: cfgPath,
	}
	_ = st.saveConfig()
	return st, nil
}

func (s *AppState) saveConfig() error {
	s.mu.RLock()
	cfgCopy := s.cfg
	s.mu.RUnlock()
	raw, err := json.MarshalIndent(cfgCopy, "", "  ")
	if err != nil {
		return err
	}
	return os.WriteFile(s.cfgPath, raw, 0644)
}

func (s *AppState) getAndroidTarget() (ip string, port int) {
	s.mu.RLock()
	defer s.mu.RUnlock()
	port = s.cfg.AndroidPort
	if s.discoveredPort > 0 {
		port = s.discoveredPort
	}
	if strings.TrimSpace(s.cfg.AndroidIP) != "" {
		return strings.TrimSpace(s.cfg.AndroidIP), port
	}
	return s.discoveredPhoneIP, port
}

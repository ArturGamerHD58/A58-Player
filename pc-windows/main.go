package main

import (
	"flag"
	"fmt"
	"log"
	"net/http"
	"os"
	"os/exec"
	"runtime"
	"time"
)

func openBrowser(targetURL string) {
	switch runtime.GOOS {
	case "windows":
		_ = exec.Command("rundll32", "url.dll,FileProtocolHandler", targetURL).Start()
	case "darwin":
		_ = exec.Command("open", targetURL).Start()
	default:
		_ = exec.Command("xdg-open", targetURL).Start()
	}
}

func isAlreadyRunning(port int) bool {
	client := &http.Client{Timeout: 400 * time.Millisecond}
	resp, err := client.Get(fmt.Sprintf("http://127.0.0.1:%d/api/ping", port))
	if err != nil {
		return false
	}
	_ = resp.Body.Close()
	return resp.StatusCode == http.StatusOK
}

func main() {
	background := flag.Bool("background", false, "Rodar em segundo plano sem abrir o navegador")
	portFlag := flag.Int("port", 0, "Porta HTTP local (padrão: 47820)")
	flag.Parse()

	state, err := loadOrInitConfig()
	if err != nil {
		log.Fatalf("erro ao carregar configuração: %v", err)
	}

	port := state.cfg.ListenPort
	if *portFlag > 0 {
		port = *portFlag
		state.cfg.ListenPort = port
	}

	dashURL := fmt.Sprintf("http://127.0.0.1:%d", port)
	if isAlreadyRunning(port) {
		if !*background {
			client := &http.Client{Timeout: 800 * time.Millisecond}
			resp, err := client.Post(dashURL+"/api/show-window", "application/json", nil)
			if err == nil {
				_ = resp.Body.Close()
			} else {
				openBrowser(dashURL)
			}
		}
		return
	}

	state.startUDPDiscovery()
	state.startTray(dashURL)
	go func() {
		_, _ = state.setupADBUSBBridge()
	}()

	if !*background && runtime.GOOS == "windows" {
		go func() {
			time.Sleep(350 * time.Millisecond)
			openDashboardWindow(dashURL)
		}()
	}

	addr := fmt.Sprintf("0.0.0.0:%d", port)
	srv := &http.Server{
		Addr:    addr,
		Handler: state.buildMux(),
	}
	state.shutdownFn = func() {
		cleanupTray()
		go func() {
			time.Sleep(150 * time.Millisecond)
			_ = srv.Close()
			os.Exit(0)
		}()
	}

	log.Printf("A+Musicas VLC Sync (PC) rodando em %s (pasta: %s)", addr, state.cfg.MusicRoot)
	if err := srv.ListenAndServe(); err != nil && err != http.ErrServerClosed {
		log.Fatalf("falha no servidor HTTP: %v", err)
	}
}

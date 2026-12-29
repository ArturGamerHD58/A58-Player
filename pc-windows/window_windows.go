//go:build windows

package main

import (
	"log"
	"runtime"
	"sync"

	"github.com/jchv/go-webview2"
)

var (
	winMu   sync.Mutex
	winOpen bool
	winHwnd uintptr
)

func openDashboardWindow(dashURL string) {
	winMu.Lock()
	if winOpen {
		hwnd := winHwnd
		winMu.Unlock()
		if hwnd != 0 {
			procSetForegroundWindow.Call(hwnd)
		}
		return
	}
	winOpen = true
	winMu.Unlock()

	go func() {
		runtime.LockOSThread()
		defer runtime.UnlockOSThread()

		defer func() {
			winMu.Lock()
			winOpen = false
			winHwnd = 0
			winMu.Unlock()
		}()

		w := webview2.NewWithOptions(webview2.WebViewOptions{
			Debug:     false,
			AutoFocus: true,
			WindowOptions: webview2.WindowOptions{
				Title:  "A+Musicas VLC Sync",
				Width:  880,
				Height: 740,
				Center: true,
			},
		})
		if w == nil {
			log.Printf("aviso: WebView2 não disponível, abrindo no navegador padrão")
			openBrowser(dashURL)
			return
		}
		defer w.Destroy()

		winMu.Lock()
		winHwnd = uintptr(w.Window())
		winMu.Unlock()

		w.Navigate(dashURL)
		w.Run()
	}()
}

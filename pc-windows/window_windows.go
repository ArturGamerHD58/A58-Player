//go:build windows

package main

import (
	"log"
	"runtime"
	"sync"
	"syscall"
	"unsafe"

	"github.com/jchv/go-webview2"
)

var (
	procGetWindowLongPtrW = user32.NewProc("GetWindowLongPtrW")
	procSetWindowLongPtrW = user32.NewProc("SetWindowLongPtrW")
	procSetWindowPos      = user32.NewProc("SetWindowPos")
	procShowWindow        = user32.NewProc("ShowWindow")
	procIsZoomed          = user32.NewProc("IsZoomed")
	procReleaseCapture    = user32.NewProc("ReleaseCapture")
	procSendMessageW      = user32.NewProc("SendMessageW")
	dwmapi                = syscall.NewLazyDLL("dwmapi.dll")
	procDwmSetWinAttr     = dwmapi.NewProc("DwmSetWindowAttribute")
)

const (
	gwlStyle        = -16
	wsCaption       = 0x00C00000
	wsThickFrame    = 0x00040000
	wsBorder        = 0x00800000
	wsPopup         = 0x80000000
	wsMinimizeBox   = 0x00020000
	wsMaximizeBox   = 0x00010000
	wsSysMenu       = 0x00080000
	swpNoMove       = 0x0002
	swpNoSize       = 0x0001
	swpNoZOrder     = 0x0004
	swpFrameChanged = 0x0020
	swMinimize      = 6
	swMaximize      = 3
	swRestore       = 9
	wmClose         = 0x0010
	wmNCLButtonDown = 0x00A1
	htCaption       = 2
	dwmwaDarkMode   = 20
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
			Debug:     true,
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
		hwnd := uintptr(w.Window())
		winHwnd = hwnd
		winMu.Unlock()

		// Remove native white title bar while keeping minimize/maximize/snap behavior
		if hwnd != 0 {
			var dark int32 = 1
			_, _, _ = procDwmSetWinAttr.Call(hwnd, dwmwaDarkMode, uintptr(unsafe.Pointer(&dark)), unsafe.Sizeof(dark))

			idx := int32(gwlStyle)
			style, _, _ := procGetWindowLongPtrW.Call(hwnd, uintptr(idx))
			style &^= wsCaption
			style |= wsMinimizeBox | wsMaximizeBox | wsSysMenu
			_, _, _ = procSetWindowLongPtrW.Call(hwnd, uintptr(idx), style)
			_, _, _ = procSetWindowPos.Call(hwnd, 0, 0, 0, 0, 0, swpNoMove|swpNoSize|swpNoZOrder|swpFrameChanged)
		}

		// Bind window control functions to JavaScript
		_ = w.Bind("winDrag", func() {
			if hwnd != 0 {
				_, _, _ = procReleaseCapture.Call()
				_, _, _ = procSendMessageW.Call(hwnd, wmNCLButtonDown, htCaption, 0)
			}
		})
		_ = w.Bind("winMinimize", func() {
			if hwnd != 0 {
				_, _, _ = procShowWindow.Call(hwnd, swMinimize)
			}
		})
		_ = w.Bind("winToggleMaximize", func() {
			if hwnd != 0 {
				zoomed, _, _ := procIsZoomed.Call(hwnd)
				if zoomed != 0 {
					_, _, _ = procShowWindow.Call(hwnd, swRestore)
				} else {
					_, _, _ = procShowWindow.Call(hwnd, swMaximize)
				}
			}
		})
		_ = w.Bind("winClose", func() {
			if hwnd != 0 {
				_, _, _ = procPostMessageW.Call(hwnd, wmClose, 0, 0)
			}
		})

		w.Navigate(dashURL)
		w.Run()
	}()
}

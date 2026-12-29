//go:build windows

package main

import (
	"log"
	"runtime"
	"syscall"
	"unsafe"
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	shell32  = syscall.NewLazyDLL("shell32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")

	procRegisterClassExW        = user32.NewProc("RegisterClassExW")
	procCreateWindowExW         = user32.NewProc("CreateWindowExW")
	procDefWindowProcW          = user32.NewProc("DefWindowProcW")
	procGetMessageW             = user32.NewProc("GetMessageW")
	procTranslateMessage        = user32.NewProc("TranslateMessage")
	procDispatchMessageW        = user32.NewProc("DispatchMessageW")
	procPostMessageW            = user32.NewProc("PostMessageW")
	procPostQuitMessage         = user32.NewProc("PostQuitMessage")
	procLoadIconW               = user32.NewProc("LoadIconW")
	procCreatePopupMenu         = user32.NewProc("CreatePopupMenu")
	procAppendMenuW             = user32.NewProc("AppendMenuW")
	procDestroyMenu             = user32.NewProc("DestroyMenu")
	procTrackPopupMenu          = user32.NewProc("TrackPopupMenu")
	procGetCursorPos            = user32.NewProc("GetCursorPos")
	procSetForegroundWindow     = user32.NewProc("SetForegroundWindow")
	procRegisterWindowMessageW  = user32.NewProc("RegisterWindowMessageW")
	procShellNotifyIconW        = shell32.NewProc("Shell_NotifyIconW")
	procGetModuleHandleW        = kernel32.NewProc("GetModuleHandleW")
)

const (
	wmDestroy    = 0x0002
	wmCommand    = 0x0111
	wmApp        = 0x8000
	wmTrayIcon   = wmApp + 1
	wmNull       = 0x0000
	wmLButtonUp  = 0x0202
	wmLButtonDbl = 0x0203
	wmRButtonUp  = 0x0205

	nimAdd    = 0x00000000
	nimModify = 0x00000001
	nimDelete = 0x00000002

	nifMessage = 0x00000001
	nifIcon    = 0x00000002
	nifTip     = 0x00000004
	nifInfo    = 0x00000010

	niifInfo  = 0x00000001
	niifError = 0x00000003

	mfString    = 0x00000000
	mfSeparator = 0x00000800

	tpmRightButton = 0x0002
	tpmBottomAlign = 0x0020

	idiApplication = 32512

	cmdOpenDashboard = 1001
	cmdPullFromPhone = 1002
	cmdPushToPhone   = 1003
	cmdShutdown      = 1004
)

type wndClassExW struct {
	cbSize        uint32
	style         uint32
	lpfnWndProc   uintptr
	cbClsExtra    int32
	cbWndExtra    int32
	hInstance     uintptr
	hIcon         uintptr
	hCursor       uintptr
	hbrBackground uintptr
	lpszMenuName  *uint16
	lpszClassName *uint16
	hIconSm       uintptr
}

type point struct {
	x int32
	y int32
}

type winMsg struct {
	hWnd    uintptr
	message uint32
	wParam  uintptr
	lParam  uintptr
	time    uint32
	pt      point
}

type notifyIconDataW struct {
	cbSize           uint32
	hWnd             uintptr
	uID              uint32
	uFlags           uint32
	uCallbackMessage uint32
	hIcon            uintptr
	szTip            [128]uint16
	dwState          uint32
	dwStateMask      uint32
	szInfo           [256]uint16
	uVersion         uint32
	szInfoTitle      [64]uint16
	dwInfoFlags      uint32
	guidItem         [16]byte
	hBalloonIcon     uintptr
}

var (
	trayAppState    *AppState
	trayDashURL     string
	trayHwnd        uintptr
	trayIconHandle  uintptr
	wmTaskbarCreate uint32
)

func copyUTF16(dst []uint16, s string) {
	u, err := syscall.UTF16FromString(s)
	if err != nil {
		return
	}
	if len(u) > len(dst) {
		u = u[:len(dst)]
		u[len(u)-1] = 0
	}
	copy(dst, u)
}

func addTrayIcon(hwnd uintptr) {
	var nid notifyIconDataW
	nid.cbSize = uint32(unsafe.Sizeof(nid))
	nid.hWnd = hwnd
	nid.uID = 1
	nid.uFlags = nifMessage | nifIcon | nifTip
	nid.uCallbackMessage = wmTrayIcon
	nid.hIcon = trayIconHandle
	copyUTF16(nid.szTip[:], "A+Musicas VLC Sync (PC)")
	procShellNotifyIconW.Call(nimAdd, uintptr(unsafe.Pointer(&nid)))
}

func showTrayBalloon(title, text string, isErr bool) {
	if trayHwnd == 0 {
		return
	}
	var nid notifyIconDataW
	nid.cbSize = uint32(unsafe.Sizeof(nid))
	nid.hWnd = trayHwnd
	nid.uID = 1
	nid.uFlags = nifInfo
	copyUTF16(nid.szInfoTitle[:], title)
	copyUTF16(nid.szInfo[:], text)
	if isErr {
		nid.dwInfoFlags = niifError
	} else {
		nid.dwInfoFlags = niifInfo
	}
	procShellNotifyIconW.Call(nimModify, uintptr(unsafe.Pointer(&nid)))
}

func removeTrayIcon() {
	if trayHwnd == 0 {
		return
	}
	var nid notifyIconDataW
	nid.cbSize = uint32(unsafe.Sizeof(nid))
	nid.hWnd = trayHwnd
	nid.uID = 1
	procShellNotifyIconW.Call(nimDelete, uintptr(unsafe.Pointer(&nid)))
}

func showContextMenu(hwnd uintptr) {
	hMenu, _, _ := procCreatePopupMenu.Call()
	if hMenu == 0 {
		return
	}
	defer procDestroyMenu.Call(hMenu)

	appendItem := func(id uintptr, label string) {
		txt, _ := syscall.UTF16PtrFromString(label)
		procAppendMenuW.Call(hMenu, mfString, id, uintptr(unsafe.Pointer(txt)))
	}

	appendItem(cmdOpenDashboard, "Abrir Painel Web")
	procAppendMenuW.Call(hMenu, mfSeparator, 0, 0)
	appendItem(cmdPullFromPhone, "Puxar do Celular para este PC")
	appendItem(cmdPushToPhone, "Enviar deste PC para o Celular")
	procAppendMenuW.Call(hMenu, mfSeparator, 0, 0)
	appendItem(cmdShutdown, "Desligar (Bloquear Rede)")

	var pt point
	procGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
	procSetForegroundWindow.Call(hwnd)
	procTrackPopupMenu.Call(
		hMenu,
		tpmRightButton|tpmBottomAlign,
		uintptr(pt.x),
		uintptr(pt.y),
		0,
		hwnd,
		0,
	)
	procPostMessageW.Call(hwnd, wmNull, 0, 0)
}

func trayWndProc(hwnd uintptr, message uint32, wParam, lParam uintptr) uintptr {
	if wmTaskbarCreate != 0 && message == wmTaskbarCreate {
		addTrayIcon(hwnd)
		return 0
	}

	switch message {
	case wmTrayIcon:
		switch uint32(lParam) {
		case wmRButtonUp:
			showContextMenu(hwnd)
		case wmLButtonUp, wmLButtonDbl:
			showContextMenu(hwnd)
		}
		return 0

	case wmCommand:
		cmdID := uint32(wParam & 0xFFFF)
		switch cmdID {
		case cmdOpenDashboard:
			openDashboardWindow(trayDashURL)
		case cmdPullFromPhone:
			go func() {
				msg, err := trayAppState.pullFromPhone()
				if err != nil {
					showTrayBalloon("VLC Sync — Erro ao puxar", err.Error(), true)
				} else {
					showTrayBalloon("VLC Sync — Puxado do Celular", msg, false)
				}
			}()
		case cmdPushToPhone:
			go func() {
				msg, err := trayAppState.pushToPhone()
				if err != nil {
					showTrayBalloon("VLC Sync — Erro ao enviar", err.Error(), true)
				} else {
					showTrayBalloon("VLC Sync — Enviado para o Celular", msg, false)
				}
			}()
		case cmdShutdown:
			removeTrayIcon()
			if trayAppState != nil && trayAppState.shutdownFn != nil {
				trayAppState.shutdownFn()
			}
		}
		return 0

	case wmDestroy:
		removeTrayIcon()
		procPostQuitMessage.Call(0)
		return 0
	}

	ret, _, _ := procDefWindowProcW.Call(hwnd, uintptr(message), wParam, lParam)
	return ret
}

func (s *AppState) startTray(dashURL string) {
	trayAppState = s
	trayDashURL = dashURL

	go func() {
		runtime.LockOSThread()
		defer runtime.UnlockOSThread()

		hInst, _, _ := procGetModuleHandleW.Call(0)
		trayIconHandle, _, _ = procLoadIconW.Call(0, idiApplication)

		tbMsg, _ := syscall.UTF16PtrFromString("TaskbarCreated")
		r, _, _ := procRegisterWindowMessageW.Call(uintptr(unsafe.Pointer(tbMsg)))
		wmTaskbarCreate = uint32(r)

		className, _ := syscall.UTF16PtrFromString("VlcAMusicasSyncTrayClass")
		var wc wndClassExW
		wc.cbSize = uint32(unsafe.Sizeof(wc))
		wc.lpfnWndProc = syscall.NewCallback(trayWndProc)
		wc.hInstance = hInst
		wc.lpszClassName = className

		if atom, _, err := procRegisterClassExW.Call(uintptr(unsafe.Pointer(&wc))); atom == 0 {
			log.Printf("aviso: falha ao registrar classe da tray: %v", err)
			return
		}

		winTitle, _ := syscall.UTF16PtrFromString("VlcAMusicasSyncTray")
		hwnd, _, err := procCreateWindowExW.Call(
			0,
			uintptr(unsafe.Pointer(className)),
			uintptr(unsafe.Pointer(winTitle)),
			0,
			0, 0, 0, 0,
			0, 0, hInst, 0,
		)
		if hwnd == 0 {
			log.Printf("aviso: falha ao criar janela da tray: %v", err)
			return
		}

		trayHwnd = hwnd
		addTrayIcon(hwnd)

		var m winMsg
		for {
			res, _, _ := procGetMessageW.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
			if int32(res) <= 0 {
				break
			}
			procTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
			procDispatchMessageW.Call(uintptr(unsafe.Pointer(&m)))
		}
	}()
}

func cleanupTray() {
	removeTrayIcon()
}

# VLCswitch

A bidirectional **Windows ↔ Android** bridge to hand off VLC playback (full playlist/queue, current index, and exact timestamp) using a mirrored local folder — **no streaming**, each device plays its own local files — while automatically pausing or closing VLC on the other device.

## Mirrored Folder Configuration

No fixed folder name is required. `A+Musicas` (and variants like `A + Músicas`, `A + Musicas`, `A+Músicas`) is only used as the **default auto-detection marker**. You can use **any folder** on either device:

- **PC (Windows):**
  - Stored in `%APPDATA%\VlcAMusicasSync\config.json` under `"musicRoot"`.
  - Can be changed directly from the local dashboard (`http://127.0.0.1:47820`) using the folder picker button.
- **Android:**
  - Stored in the app preferences (`Prefs`) and editable directly in the main screen of the app.

The resolver matches tracks in 4 tiers (exact relative path → case-insensitive relative path → filename → normalized title) and preserves literal `+` characters in URIs.

## Protocol & Ports

See [PROTOCOL.md](PROTOCOL.md) for the full endpoint specification.

- **PC (Windows HTTP):** TCP `47820`
- **Android (HTTP):** TCP `47822`
- **LAN Auto-Discovery (UDP broadcast):** UDP `47821`

> Admin routes on the PC (`/`, `/api/config`, `/api/pick-folder`, `/api/discover`) are restricted to `localhost` (`127.0.0.1` / `::1`).

## Repository Structure

- `pc-windows/` — Zero-dependency Go service + local dark-theme web dashboard + VLC HTTP client (`:8080`).
- `vlc-lua-plugin/vlc_amusicas_sync.lua` — VLC Desktop Lua extension (**View > A+Musicas Sync**).
- `android-app/` — Pure Java Android app (SDK 35, no Gradle/AndroidX) with NotificationListenerService, ForegroundService, and Quick Settings tiles.
- `dist/` — Windows installer script (`Instalar-Windows.bat`), Lua plugin copy, and README notes.

## Build & Test

### PC (Windows / Go)
```bash
cd pc-windows
go test -v ./...
GOOS=windows GOARCH=amd64 go build -ldflags="-s -w -H=windowsgui" -o ../dist/windows/VlcSyncPC.exe .
```

### Android
```bash
bash android-app/build-apk.sh
```
Requires Android SDK 35 command-line tools (`aapt2`, `javac --release 11`, `d8`, `zipalign`, `apksigner`).


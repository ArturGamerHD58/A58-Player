@echo off
chcp 65001 >nul
setlocal

echo ========================================================
echo   Instalador - A+Musicas VLC Sync (Windows)
echo ========================================================
echo.

set "INSTALL_DIR=%LOCALAPPDATA%\VlcAMusicasSync"
set "VLC_LUA_DIR=%APPDATA%\vlc\lua\extensions"
set "STARTUP_DIR=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup"
set "DESKTOP_DIR=%USERPROFILE%\Desktop"

if not exist "%~dp0VlcSyncPC.exe" (
    echo [ERRO] VlcSyncPC.exe nao encontrado na mesma pasta deste instalador.
    pause
    exit /b 1
)

echo [1/5] Copiando VlcSyncPC.exe para %INSTALL_DIR%...
if not exist "%INSTALL_DIR%" mkdir "%INSTALL_DIR%"
taskkill /F /IM VlcSyncPC.exe >nul 2>&1
copy /Y "%~dp0VlcSyncPC.exe" "%INSTALL_DIR%\VlcSyncPC.exe" >nul

echo [2/5] Instalando plugin Lua do VLC em %VLC_LUA_DIR%...
if not exist "%VLC_LUA_DIR%" mkdir "%VLC_LUA_DIR%"
if exist "%~dp0vlc_amusicas_sync.lua" (
    copy /Y "%~dp0vlc_amusicas_sync.lua" "%VLC_LUA_DIR%\vlc_amusicas_sync.lua" >nul
)

echo [3/5] Configurando regra de Firewall apenas para redes PRIVADAS (portas 47820 TCP e 47821 UDP)...
netsh advfirewall firewall delete rule name="A+Musicas VLC Sync HTTP" >nul 2>&1
netsh advfirewall firewall add rule name="A+Musicas VLC Sync HTTP" dir=in action=allow protocol=TCP localport=47820 profile=private >nul 2>&1
netsh advfirewall firewall delete rule name="A+Musicas VLC Sync UDP" >nul 2>&1
netsh advfirewall firewall add rule name="A+Musicas VLC Sync UDP" dir=in action=allow protocol=UDP localport=47821 profile=private >nul 2>&1

echo [4/5] Criando atalhos (Inicializar com Windows + Area de Trabalho)...
powershell -NoProfile -Command "$ws = New-Object -ComObject WScript.Shell; $s1 = $ws.CreateShortcut('%STARTUP_DIR%\VlcSyncPC.lnk'); $s1.TargetPath = '%INSTALL_DIR%\VlcSyncPC.exe'; $s1.Arguments = '--background'; $s1.Save(); $s2 = $ws.CreateShortcut('%DESKTOP_DIR%\A+Musicas VLC Sync.lnk'); $s2.TargetPath = '%INSTALL_DIR%\VlcSyncPC.exe'; $s2.Save()" >nul 2>&1

echo [5/5] Iniciando A+Musicas VLC Sync...
start "" "%INSTALL_DIR%\VlcSyncPC.exe"

echo.
echo ========================================================
echo   Instalacao concluida com sucesso!
echo   - O painel abrira automaticamente no navegador.
echo   - No VLC, acesse: Exibir ^> A+Musicas Sync
echo   - Se o Firewall do Windows perguntar, clique em "Permitir acesso".
echo ========================================================
echo.
pause

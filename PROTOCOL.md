# Protocolo Bidirecional A+Musicas VLC Sync

## Portas na Rede Local (LAN Wi-Fi)
- **PC (Windows - `VlcSyncPC.exe`)**: HTTP `47820`
- **Celular (Android - `AMusicasVlcSync.apk`)**: HTTP `47822`
- **Descoberta Automática (UDP Broadcast)**: UDP `47821`

## Endpoints Simétricos (PC e Android)
- `GET /api/ping` — Status de conexão, nome do dispositivo e pasta `A+Musicas`.
- `GET /api/state` — Lista completa da fila/playlist atual do VLC, índice do clipe atual (`currentIndex`) e posição exata em milissegundos (`positionMs`).
- `POST /api/play` — Recebe a fila de caminhos relativos dentro de `A+Musicas`, resolve para os arquivos locais, abre o VLC (se estiver fechado), monta a fila, pula para `currentIndex` e posiciona em `positionMs`.
- `POST /api/stop` — Pausa (`{"mode":"pause"}`) ou fecha/desliga (`{"mode":"close"}`) o VLC automaticamente após a transferência.
- `POST /api/pull` — Puxa o que está tocando no outro dispositivo para este e pausa/fecha o VLC lá.
- `POST /api/push` — Envia o que está tocando neste dispositivo para o outro e pausa/fecha o VLC aqui.

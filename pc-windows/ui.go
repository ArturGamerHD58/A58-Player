package main

const dashboardHTML = `<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>A+Musicas VLC Sync — PC</title>
<style>
  :root {
    --bg: #0f1117;
    --card: #181c26;
    --border: #2a3142;
    --text: #e6ebf5;
    --muted: #8b95a8;
    --accent: #ff7a00;
    --accent-hover: #ff942e;
    --blue: #2f81f7;
    --blue-hover: #4c94ff;
    --green: #2ea043;
    --red: #f85149;
  }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: var(--bg);
    color: var(--text);
    padding: 24px;
    line-height: 1.5;
  }
  .container { max-width: 820px; margin: 0 auto; }
  header {
    display: flex; align-items: center; justify-content: space-between;
    margin-bottom: 20px; gap: 12px; flex-wrap: wrap;
  }
  h1 { font-size: 1.5rem; display: flex; align-items: center; gap: 10px; }
  .badge {
    font-size: 0.78rem; padding: 4px 10px; border-radius: 999px;
    background: rgba(255, 122, 0, 0.15); color: var(--accent); border: 1px solid rgba(255, 122, 0, 0.35);
  }
  .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; margin-bottom: 18px; }
  @media (max-width: 680px) { .grid { grid-template-columns: 1fr; } }
  .card {
    background: var(--card); border: 1px solid var(--border);
    border-radius: 12px; padding: 18px; margin-bottom: 16px;
  }
  .card h2 { font-size: 0.95rem; color: var(--muted); text-transform: uppercase; letter-spacing: 0.04em; margin-bottom: 10px; }
  .status-line { display: flex; align-items: center; gap: 8px; font-weight: 600; margin-bottom: 6px; }
  .dot { width: 10px; height: 10px; border-radius: 50%; background: var(--muted); display: inline-block; flex-shrink: 0; }
  .dot.on { background: var(--green); box-shadow: 0 0 8px var(--green); }
  .dot.warn { background: var(--accent); }
  .dot.off { background: var(--red); }
  .track-title { font-size: 1.05rem; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .meta { font-size: 0.85rem; color: var(--muted); margin-top: 4px; }
  .actions { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; margin-bottom: 18px; }
  @media (max-width: 680px) { .actions { grid-template-columns: 1fr; } }
  button {
    border: none; border-radius: 10px; cursor: pointer; font-weight: 600;
    transition: background 0.15s, transform 0.05s;
  }
  button:active { transform: scale(0.99); }
  .btn-big {
    padding: 16px 18px; font-size: 1rem; color: #fff;
    display: flex; align-items: center; justify-content: center; gap: 10px;
  }
  .btn-pull { background: var(--accent); }
  .btn-pull:hover { background: var(--accent-hover); }
  .btn-push { background: var(--blue); }
  .btn-push:hover { background: var(--blue-hover); }
  .btn-sec {
    background: #252b3b; color: var(--text); padding: 9px 14px; font-size: 0.88rem;
    border: 1px solid var(--border);
  }
  .btn-sec:hover { background: #30384d; }
  .toast {
    display: none; padding: 12px 16px; border-radius: 10px; margin-bottom: 16px;
    font-size: 0.92rem; font-weight: 500;
  }
  .toast.ok { display: block; background: rgba(46,160,67,0.16); border: 1px solid var(--green); color: #7ee787; }
  .toast.err { display: block; background: rgba(248,81,73,0.16); border: 1px solid var(--red); color: #ffa198; }
  .form-row { margin-bottom: 14px; }
  .form-row label { display: block; font-size: 0.86rem; color: var(--muted); margin-bottom: 6px; }
  .input-group { display: flex; gap: 8px; }
  input[type="text"], select {
    width: 100%; background: #0f131c; color: var(--text);
    border: 1px solid var(--border); border-radius: 8px; padding: 9px 12px; font-size: 0.92rem;
  }
  .footer-note { font-size: 0.82rem; color: var(--muted); margin-top: 8px; }
</style>
</head>
<body>
<div class="container">
  <header>
    <h1>🎬 A+Musicas VLC Sync <span class="badge">PC Windows</span></h1>
    <div style="display:flex; align-items:center; gap:10px; flex-wrap:wrap;">
      <div class="meta" id="pcIps">IP do PC: carregando...</div>
      <button class="btn-sec" style="background: var(--red); color:#fff; border:none;" onclick="doShutdown()">⏻ Desligar (Bloquear Rede)</button>
    </div>
  </header>

  <div id="toast" class="toast"></div>

  <div class="actions">
    <button class="btn-big btn-pull" onclick="doPull()">📱➡️💻 Puxar do Celular para este PC</button>
    <button class="btn-big btn-push" onclick="doPush()">💻➡️📱 Enviar deste PC para o Celular</button>
  </div>

  <div class="grid">
    <div class="card" style="margin-bottom:0">
      <h2>💻 VLC deste PC</h2>
      <div class="status-line"><span id="pcDot" class="dot"></span><span id="pcStatus">Verificando...</span></div>
      <div class="track-title" id="pcTitle">—</div>
      <div class="meta" id="pcMeta">Fila: 0 itens</div>
    </div>
    <div class="card" style="margin-bottom:0">
      <h2>📱 VLC do Celular</h2>
      <div class="status-line"><span id="phDot" class="dot"></span><span id="phStatus">Procurando na rede...</span></div>
      <div class="track-title" id="phTitle">—</div>
      <div class="meta" id="phMeta">Aguardando conexão Wi-Fi</div>
    </div>
  </div>

  <div class="card">
    <h2>⚙️ Configurações</h2>
    <div class="form-row">
      <label for="musicRoot">Pasta espelhada de músicas/vídeos no PC</label>
      <div class="input-group">
        <input type="text" id="musicRoot" placeholder="E:\A + Músicas">
        <button class="btn-sec" onclick="pickFolder('musicRoot')">Escolher Pasta...</button>
      </div>
    </div>

    <div class="form-row">
      <label for="vlcExePath">Pasta do VLC no PC (onde fica o vlc.exe)</label>
      <div class="input-group">
        <input type="text" id="vlcExePath" placeholder="C:\Program Files\VideoLAN\VLC\vlc.exe">
        <button class="btn-sec" onclick="pickFolder('vlcExePath')">Escolher Pasta...</button>
      </div>
    </div>

    <div class="form-row">
      <label for="stopMode">Ao transferir a música, o que fazer no outro dispositivo?</label>
      <select id="stopMode">
        <option value="pause">Apenas Pausar o VLC</option>
        <option value="close">Fechar / Parar o VLC automaticamente</option>
      </select>
    </div>

    <div class="form-row">
      <label for="androidIp">IP do Celular (deixe vazio para descoberta automática no Wi-Fi)</label>
      <div class="input-group">
        <input type="text" id="androidIp" placeholder="Automático (ex: 192.168.1.50)">
        <button class="btn-sec" onclick="discoverPhone()">Procurar Celular</button>
      </div>
      <div class="footer-note" id="discHint">Descoberta automática ativa na porta UDP 47821.</div>
    </div>

    <button class="btn-sec" style="background: var(--green); color:#fff; border:none;" onclick="saveConfig()">Salvar Configurações</button>
  </div>
</div>

<script>
function fmtTime(ms) {
  if (!ms || ms < 0) return "00:00";
  const s = Math.floor(ms / 1000);
  const m = Math.floor(s / 60);
  const r = s % 60;
  return String(m).padStart(2, '0') + ':' + String(r).padStart(2, '0');
}

function showToast(msg, isErr) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = 'toast ' + (isErr ? 'err' : 'ok');
}

async function refreshStatus() {
  try {
    const r = await fetch('/api/state');
    const st = await r.json();
    const dot = document.getElementById('pcDot');
    if (!st.vlcRunning) {
      dot.className = 'dot off';
      document.getElementById('pcStatus').textContent = 'VLC fechado (abre automaticamente ao puxar)';
      document.getElementById('pcTitle').textContent = '—';
      document.getElementById('pcMeta').textContent = 'Pronto para receber do celular';
    } else if (!st.hasMedia) {
      dot.className = 'dot warn';
      document.getElementById('pcStatus').textContent = 'VLC aberto (fila vazia)';
      document.getElementById('pcTitle').textContent = '—';
      document.getElementById('pcMeta').textContent = 'Nenhum clipe na fila';
    } else {
      dot.className = st.playing ? 'dot on' : 'dot warn';
      document.getElementById('pcStatus').textContent = st.playing ? 'Tocando' : 'Pausado';
      document.getElementById('pcTitle').textContent = st.currentTitle || 'Sem título';
      document.getElementById('pcMeta').textContent =
        fmtTime(st.positionMs) + ' / ' + fmtTime(st.durationMs) +
        ' • Item ' + (st.currentIndex + 1) + ' de ' + (st.items ? st.items.length : 0);
    }
  } catch (e) {}

  try {
    const r2 = await fetch('/api/peer-state');
    const pr = await r2.json();
    const dot = document.getElementById('phDot');
    if (!pr.ok) {
      dot.className = 'dot off';
      document.getElementById('phStatus').textContent = 'Desconectado';
      document.getElementById('phTitle').textContent = '—';
      document.getElementById('phMeta').textContent = pr.error || 'Celular não encontrado';
    } else {
      const st = pr.state;
      if (!st.hasMedia) {
        dot.className = 'dot warn';
        document.getElementById('phStatus').textContent = 'Conectado (' + pr.phoneIp + ')';
        document.getElementById('phTitle').textContent = 'Nada tocando no VLC';
        document.getElementById('phMeta').textContent = 'Pronto para receber do PC';
      } else {
        dot.className = st.playing ? 'dot on' : 'dot warn';
        document.getElementById('phStatus').textContent = (st.playing ? 'Tocando' : 'Pausado') + ' (' + pr.phoneIp + ')';
        document.getElementById('phTitle').textContent = st.currentTitle || 'Sem título';
        document.getElementById('phMeta').textContent =
          fmtTime(st.positionMs) + ' / ' + fmtTime(st.durationMs) +
          ' • Item ' + (st.currentIndex + 1) + ' de ' + (st.items ? st.items.length : 0);
      }
    }
  } catch (e) {}
}

async function loadConfig() {
  const r = await fetch('/api/config');
  const data = await r.json();
  if (!data.ok) return;
  document.getElementById('musicRoot').value = data.config.musicRoot || '';
  document.getElementById('vlcExePath').value = data.config.vlcExePath || '';
  document.getElementById('stopMode').value = data.config.stopMode || 'pause';
  document.getElementById('androidIp').value = data.config.androidIp || '';
  document.getElementById('pcIps').textContent = 'IP do PC: ' + ((data.lanIps && data.lanIps.length) ? data.lanIps.join(', ') : '127.0.0.1') + ':47820';
  if (data.discoveredPhoneIp) {
    document.getElementById('discHint').textContent = 'Celular detectado automaticamente: ' + data.discoveredPhoneIp + (data.discoveredName ? ' (' + data.discoveredName + ')' : '');
  }
}

async function saveConfig() {
  const payload = {
    musicRoot: document.getElementById('musicRoot').value.trim(),
    vlcExePath: document.getElementById('vlcExePath').value.trim(),
    stopMode: document.getElementById('stopMode').value,
    androidIp: document.getElementById('androidIp').value.trim()
  };
  const r = await fetch('/api/config', { method: 'POST', headers: {'Content-Type':'application/json'}, body: JSON.stringify(payload) });
  const data = await r.json();
  showToast(data.ok ? 'Configurações salvas!' : ('Erro: ' + data.error), !data.ok);
  refreshStatus();
}

async function pickFolder(targetId) {
  const r = await fetch('/api/pick-folder', { method: 'POST' });
  const data = await r.json();
  if (data.ok && data.path) {
    document.getElementById(targetId || 'musicRoot').value = data.path;
    saveConfig();
  } else if (data.error) {
    showToast(data.error, true);
  }
}

async function discoverPhone() {
  showToast('Procurando celular na rede Wi-Fi...', false);
  const r = await fetch('/api/discover', { method: 'POST' });
  const data = await r.json();
  if (data.phoneIp) {
    showToast('Celular encontrado: ' + data.phoneIp, false);
    document.getElementById('discHint').textContent = 'Celular detectado automaticamente: ' + data.phoneIp;
  } else {
    showToast('Nenhum celular respondeu. Verifique se o app A+Musicas Sync está aberto no mesmo Wi-Fi.', true);
  }
  refreshStatus();
}

async function doPull() {
  showToast('Puxando fila do celular...', false);
  const r = await fetch('/api/pull', { method: 'POST' });
  const data = await r.json();
  showToast(data.ok ? ('✅ ' + data.message) : ('❌ ' + data.error), !data.ok);
  setTimeout(refreshStatus, 600);
}

async function doPush() {
  showToast('Enviando fila para o celular...', false);
  const r = await fetch('/api/push', { method: 'POST' });
  const data = await r.json();
  showToast(data.ok ? ('✅ ' + data.message) : ('❌ ' + data.error), !data.ok);
  setTimeout(refreshStatus, 600);
}

async function doShutdown() {
  if (!confirm('Desligar o VlcSyncPC agora e bloquear qualquer tráfego de rede?')) return;
  try {
    await fetch('/api/shutdown', { method: 'POST' });
  } catch (e) {}
  clearInterval(pollTimer);
  showToast('⏻ Serviço encerrado. Nenhuma porta de rede está ativa. Você pode fechar esta aba.', false);
}

loadConfig();
refreshStatus();
const pollTimer = setInterval(refreshStatus, 2500);
</script>
</body>
</html>
`

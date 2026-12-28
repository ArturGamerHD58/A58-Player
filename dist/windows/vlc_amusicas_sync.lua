-- A+Musicas Sync — Plugin Lua para VLC Desktop (Windows)
-- Instale em: %APPDATA%\vlc\lua\extensions\vlc_amusicas_sync.lua
-- Acesse no VLC em: Exibir > A+Musicas Sync (Celular <-> PC)

local dlg = nil
local lbl_status = nil

function descriptor()
    return {
        title = "A+Musicas Sync (Celular <-> PC)",
        version = "1.0.0",
        author = "A+Musicas Sync",
        shortdesc = "Puxa e envia a fila + segundo exato entre VLC do Celular e PC",
        description = "Sincroniza a playlist atual da pasta espelhada A+Musicas entre Android e Windows via Wi-Fi local.",
        capabilities = {}
    }
end

local function http_get(url)
    local s = vlc.stream(url)
    if not s then
        return nil, "Serviço VlcSyncPC.exe não está rodando na porta 47820."
    end
    local chunks = {}
    while true do
        local data = s:read(4096)
        if not data or data == "" then break end
        table.insert(chunks, data)
    end
    return table.concat(chunks), nil
end

local function set_status(msg)
    if lbl_status then
        lbl_status:set_text(msg)
    end
end

local function on_check_status()
    set_status("Verificando celular na rede...")
    local body, err = http_get("http://127.0.0.1:47820/api/lua/status")
    if not body then
        set_status("ERRO: " .. err)
        return
    end
    set_status(body)
end

local function on_pull_from_phone()
    set_status("Puxando fila do celular...")
    -- Tenta primeiro via API HTTP do VLC (faz seek assíncrono preciso)
    local body, err = http_get("http://127.0.0.1:47820/api/pull?format=text")
    if body and string.sub(body, 1, 3) == "OK:" then
        set_status(body)
        return
    end

    -- Fallback direto em memória caso a interface HTTP do VLC ainda não tenha sido reiniciada
    local lua_body, lua_err = http_get("http://127.0.0.1:47820/api/lua/pull")
    if not lua_body then
        set_status("ERRO: " .. (lua_err or err or "falha de conexão"))
        return
    end

    local ok = false
    local err_msg = ""
    local target_idx = 0
    local pos_sec = 0
    local title = ""
    local mrls = {}

    for line in string.gmatch(lua_body, "[^\r\n]+") do
        if line == "OK=1" then
            ok = true
        elseif string.sub(line, 1, 6) == "ERROR=" then
            err_msg = string.sub(line, 7)
        elseif string.sub(line, 1, 6) == "INDEX=" then
            target_idx = tonumber(string.sub(line, 7)) or 0
        elseif string.sub(line, 1, 8) == "POS_SEC=" then
            pos_sec = tonumber(string.sub(line, 9)) or 0
        elseif string.sub(line, 1, 6) == "TITLE=" then
            title = string.sub(line, 7)
        elseif string.sub(line, 1, 4) == "MRL=" then
            table.insert(mrls, string.sub(line, 5))
        end
    end

    if not ok or #mrls == 0 then
        set_status("ERRO: " .. (err_msg ~= "" and err_msg or "nenhum arquivo encontrado"))
        return
    end

    vlc.playlist.clear()
    local items = {}
    for i, mrl in ipairs(mrls) do
        local opts = {}
        if (i - 1) == target_idx and pos_sec > 0 then
            table.insert(opts, "start-time=" .. tostring(pos_sec))
        end
        table.insert(items, { path = mrl, options = opts })
    end
    vlc.playlist.enqueue(items)

    local pl = vlc.playlist.get("playlist", false)
    if pl and pl.children and pl.children[target_idx + 1] then
        vlc.playlist.gotoitem(pl.children[target_idx + 1].id)
    else
        vlc.playlist.play()
    end

    set_status("OK: Tocando " .. title .. " (" .. tostring(#mrls) .. " item(ns))")
end

local function on_push_to_phone()
    set_status("Enviando fila para o celular...")
    local body, err = http_get("http://127.0.0.1:47820/api/push?format=text")
    if not body then
        set_status("ERRO: " .. err)
        return
    end
    set_status(body)
end

function activate()
    dlg = vlc.dialog("A+Musicas Sync (Celular <-> PC)")
    lbl_status = dlg:add_label("Clique abaixo para puxar do celular ou enviar para o celular.", 1, 1, 2, 1)
    dlg:add_button("Puxar do Celular p/ este PC", on_pull_from_phone, 1, 2, 1, 1)
    dlg:add_button("Enviar deste PC p/ o Celular", on_push_to_phone, 2, 2, 1, 1)
    dlg:add_button("Ver o que está tocando no Celular", on_check_status, 1, 3, 2, 1)
    on_check_status()
end

function deactivate()
    if dlg then
        dlg:delete()
        dlg = nil
    end
end

function close()
    vlc.deactivate()
end

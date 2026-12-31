package com.amusicas.vlcsync;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Semaphore;

public final class LanNode {
    private static final int MAX_CONCURRENT_HTTP = 16;
    private static final Semaphore HTTP_SLOTS = new Semaphore(MAX_CONCURRENT_HTTP);
    private static volatile boolean started = false;
    private static volatile ServerSocket httpServer;
    private static volatile DatagramSocket udpSocket;
    private static volatile Thread announcerThread;

    private LanNode() {}

    public static synchronized void ensureStarted(Context ctx) {
        if (started) return;
        started = true;
        final Context appCtx = ctx.getApplicationContext();

        new Thread(() -> runHttpServer(appCtx), "AMusicasHttpServer").start();
        new Thread(() -> runUdpListener(appCtx), "AMusicasUdpListener").start();
        announcerThread = new Thread(() -> runUdpAnnouncer(appCtx), "AMusicasUdpAnnouncer");
        announcerThread.start();
    }

    public static synchronized void stopAll() {
        started = false;
        try {
            if (httpServer != null) httpServer.close();
        } catch (Exception ignored) {}
        httpServer = null;
        try {
            if (udpSocket != null) udpSocket.close();
        } catch (Exception ignored) {}
        udpSocket = null;
        try {
            if (announcerThread != null) announcerThread.interrupt();
        } catch (Exception ignored) {}
        announcerThread = null;
    }

    public static void triggerDiscoveryAsync(Context ctx) {
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> sendUdpBroadcast(appCtx, "discover"), "AMusicasUdpDiscover").start();
    }

    private static void runHttpServer(Context ctx) {
        try {
            httpServer = new ServerSocket(Prefs.DEFAULT_ANDROID_PORT);
            while (started && !httpServer.isClosed()) {
                Socket client = httpServer.accept();
                if (!HTTP_SLOTS.tryAcquire()) {
                    try { client.close(); } catch (Exception ignored) {}
                    continue;
                }
                new Thread(() -> {
                    try {
                        handleHttpClient(ctx, client);
                    } finally {
                        HTTP_SLOTS.release();
                    }
                }, "AMusicasHttpConn").start();
            }
        } catch (Exception ignored) {
            // Stop UDP threads as well so we never leak duplicate discovery threads on retry
            stopAll();
        }
    }

    private static String readHeaderLine(InputStream in) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int prev = -1;
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                byte[] arr = baos.toByteArray();
                int len = arr.length;
                if (len > 0 && arr[len - 1] == '\r') len--;
                return new String(arr, 0, len, StandardCharsets.UTF_8);
            }
            baos.write(b);
            prev = b;
        }
        if (baos.size() == 0 && prev == -1) return null;
        return baos.toString("UTF-8");
    }

    private static void handleHttpClient(Context ctx, Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(6000);
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();

            String requestLine = readHeaderLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;

            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            String path = parts.length > 1 ? parts[1] : "/";
            int qIdx = path.indexOf('?');
            if (qIdx >= 0) path = path.substring(0, qIdx);

            int contentLength = 0;
            String providedToken = "";
            String line;
            while ((line = readHeaderLine(in)) != null && !line.isEmpty()) {
                String lowerLine = line.toLowerCase(Locale.ROOT);
                if (lowerLine.startsWith("content-length:")) {
                    try {
                        contentLength = Integer.parseInt(line.substring(15).trim());
                    } catch (Exception ignored) {}
                } else if (lowerLine.startsWith("x-sync-token:")) {
                    providedToken = line.substring(13).trim();
                }
            }

            if (contentLength < 0 || contentLength >= 2_000_000) {
                writeHttpJson(out, "413 Payload Too Large", new JSONObject().put("ok", false).put("error", "corpo muito grande"));
                return;
            }

            String body = "";
            if (contentLength > 0) {
                byte[] buf = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = in.read(buf, read, contentLength - read);
                    if (n < 0) break;
                    read += n;
                }
                body = new String(buf, 0, read, StandardCharsets.UTF_8);
            }

            JSONObject resp = new JSONObject();
            String status = "200 OK";
            if ("/api/ping".equals(path)) {
                resp.put("ok", true);
                resp.put("role", "android");
                resp.put("name", Build.MODEL);
            } else {
                String expectedToken = Prefs.getSyncToken(ctx);
                boolean tokenOk = !expectedToken.isEmpty() && MessageDigest.isEqual(
                        expectedToken.getBytes(StandardCharsets.UTF_8),
                        providedToken.getBytes(StandardCharsets.UTF_8)
                );
                if (!tokenOk) {
                    status = "401 Unauthorized";
                    resp.put("ok", false);
                    resp.put("error", "token inválido ou ausente (X-Sync-Token)");
                    writeHttpJson(out, status, resp);
                    return;
                }

                if ("/api/state".equals(path)) {
                    resp = VlcBridge.readState(ctx);
                } else if ("/api/stop".equals(path)) {
                    String mode = "";
                    if (!body.isEmpty()) {
                        try { mode = new JSONObject(body).optString("mode", ""); } catch (Exception ignored) {}
                    }
                    boolean ok = VlcBridge.stopOrPause(ctx, mode);
                    resp.put("ok", ok);
                } else if ("/api/play".equals(path) && "POST".equalsIgnoreCase(method)) {
                    JSONObject req = new JSONObject(body);
                    JSONArray items = req.optJSONArray("items");
                    int curIdx = req.optInt("currentIndex", 0);
                    long posMs = req.optLong("positionMs", 0L);

                    String musicRoot = Prefs.getMusicRoot(ctx);
                    AndroidResolver.ResolveResult res = AndroidResolver.resolveItems(musicRoot, items, curIdx);
                    if (res.files.isEmpty()) {
                        resp.put("ok", false);
                        resp.put("error", "Nenhum clipe correspondente encontrado em " + musicRoot);
                    } else {
                        VlcBridge.playQueueOnVlc(ctx, res.files, res.adjustedIndex, posMs);
                        resp.put("ok", true);
                        resp.put("matchedCount", res.files.size());
                        resp.put("startedFile", res.files.get(res.adjustedIndex).getName());
                    }
                } else if ("/api/pull".equals(path)) {
                    String msg = pullFromPcSync(ctx);
                    resp.put("ok", !msg.startsWith("ERRO:"));
                    resp.put("message", msg);
                } else if ("/api/push".equals(path)) {
                    String msg = pushToPcSync(ctx);
                    resp.put("ok", !msg.startsWith("ERRO:"));
                    resp.put("message", msg);
                } else {
                    status = "404 Not Found";
                    resp.put("ok", false);
                    resp.put("error", "rota desconhecida");
                }
            }

            writeHttpJson(out, status, resp);
        } catch (Exception ignored) {}
    }

    private static void writeHttpJson(OutputStream out, String status, JSONObject resp) throws Exception {
        byte[] respBytes = resp.toString().getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + status + "\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: " + respBytes.length + "\r\n" +
                "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.write(respBytes);
        out.flush();
    }

    private static void runUdpListener(Context ctx) {
        try {
            udpSocket = new DatagramSocket(Prefs.DISCOVERY_UDP_PORT);
            udpSocket.setBroadcast(true);
            byte[] buf = new byte[2048];
            while (started && !udpSocket.isClosed()) {
                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                udpSocket.receive(pkt);
                String text = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                try {
                    JSONObject obj = new JSONObject(text);
                    if ("pc".equals(obj.optString("role")) && (pkt.getAddress().isSiteLocalAddress() || pkt.getAddress().isLoopbackAddress())) {
                        String ip = pkt.getAddress().getHostAddress();
                        String name = obj.optString("name", "PC");
                        int port = obj.optInt("port", Prefs.DEFAULT_PC_PORT);
                        Prefs.setDiscoveredPc(ctx, ip, name, port);
                        if ("discover".equals(obj.optString("type"))) {
                            sendUdpUnicast(udpSocket, pkt.getAddress(), pkt.getPort());
                        }
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private static void runUdpAnnouncer(Context ctx) {
        sendUdpBroadcast(ctx, "discover");
        while (started) {
            try {
                Thread.sleep(10000);
                sendUdpBroadcast(ctx, "announce");
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    private static byte[] buildPacketBytes(String type) throws Exception {
        JSONObject pkt = new JSONObject();
        pkt.put("type", type);
        pkt.put("role", "android");
        pkt.put("name", Build.MODEL);
        pkt.put("port", Prefs.DEFAULT_ANDROID_PORT);
        return pkt.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void sendUdpUnicast(DatagramSocket sock, InetAddress addr, int port) {
        try {
            byte[] data = buildPacketBytes("announce");
            sock.send(new DatagramPacket(data, data.length, addr, port));
        } catch (Exception ignored) {}
    }

    private static void sendUdpBroadcast(Context ctx, String type) {
        try (DatagramSocket sock = new DatagramSocket()) {
            sock.setBroadcast(true);
            byte[] data = buildPacketBytes(type);
            List<InetAddress> targets = collectBroadcasts();
            for (InetAddress bcast : targets) {
                try {
                    sock.send(new DatagramPacket(data, data.length, bcast, Prefs.DISCOVERY_UDP_PORT));
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private static List<InetAddress> collectBroadcasts() {
        List<InetAddress> out = new ArrayList<>();
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) {}
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress b = ia.getBroadcast();
                    if (b instanceof Inet4Address && !out.contains(b)) {
                        out.add(b);
                    }
                }
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static String getLocalIpAddress() {
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }

    private static JSONObject httpRequest(Context ctx, String urlStr, String method, String jsonBody) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(3500);
        conn.setReadTimeout(12000);
        conn.setRequestMethod(method);
        String token = Prefs.getSyncToken(ctx);
        if (!token.isEmpty()) {
            conn.setRequestProperty("X-Sync-Token", token);
        }
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
        }
        InputStream is = conn.getResponseCode() >= 400 ? conn.getErrorStream() : conn.getInputStream();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (is != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) >= 0) baos.write(buf, 0, n);
            is.close();
        }
        conn.disconnect();
        return new JSONObject(baos.toString("UTF-8"));
    }

    public static JSONObject fetchPcStateSync(Context ctx) throws Exception {
        String ip = Prefs.getEffectivePcIp(ctx);
        if (ip.isEmpty()) {
            sendUdpBroadcast(ctx, "discover");
            Thread.sleep(450);
            ip = Prefs.getEffectivePcIp(ctx);
        }
        if (ip.isEmpty()) {
            throw new IllegalStateException("PC não encontrado no Wi-Fi. Abra o VlcSyncPC.exe no Windows ou informe o IP do PC.");
        }
        int port = Prefs.getPcPort(ctx);
        return httpRequest(ctx, "http://" + ip + ":" + port + "/api/state", "GET", null);
    }

    public static String pullFromPcSync(Context ctx) {
        try {
            JSONObject pcState = fetchPcStateSync(ctx);
            if (!pcState.optBoolean("hasMedia", false)) {
                return "ERRO: Nada tocando no VLC do PC agora.";
            }
            JSONArray items = pcState.optJSONArray("items");
            int curIdx = pcState.optInt("currentIndex", 0);
            long posMs = pcState.optLong("positionMs", 0L);

            String musicRoot = Prefs.getMusicRoot(ctx);
            AndroidResolver.ResolveResult res = AndroidResolver.resolveItems(musicRoot, items, curIdx);
            if (res.files.isEmpty()) {
                return "ERRO: Nenhum clipe correspondente encontrado em " + musicRoot;
            }

            // Pause/close PC VLC immediately
            String ip = Prefs.getEffectivePcIp(ctx);
            int port = Prefs.getPcPort(ctx);
            JSONObject stopReq = new JSONObject();
            stopReq.put("mode", Prefs.getStopMode(ctx));
            try {
                httpRequest(ctx, "http://" + ip + ":" + port + "/api/stop", "POST", stopReq.toString());
            } catch (Exception ignored) {}

            VlcBridge.playQueueOnVlc(ctx, res.files, res.adjustedIndex, posMs);
            long sec = posMs / 1000L;
            return String.format(Locale.ROOT, "Tocando %s (%02d:%02d) — %d clipe(s)",
                    res.files.get(res.adjustedIndex).getName(), sec / 60, sec % 60, res.files.size());
        } catch (Exception e) {
            return "ERRO: " + e.getMessage();
        }
    }

    public static String pushToPcSync(Context ctx) {
        try {
            JSONObject local = VlcBridge.readState(ctx);
            if (!local.optBoolean("ok", false)) {
                return "ERRO: " + local.optString("error", "falha ao ler VLC do celular");
            }
            if (!local.optBoolean("hasMedia", false)) {
                return "ERRO: Nada tocando no VLC do celular agora.";
            }
            String ip = Prefs.getEffectivePcIp(ctx);
            if (ip.isEmpty()) {
                sendUdpBroadcast(ctx, "discover");
                Thread.sleep(450);
                ip = Prefs.getEffectivePcIp(ctx);
            }
            if (ip.isEmpty()) {
                return "ERRO: PC não encontrado no Wi-Fi.";
            }
            int port = Prefs.getPcPort(ctx);

            JSONObject playReq = new JSONObject();
            playReq.put("currentIndex", local.optInt("currentIndex", 0));
            playReq.put("positionMs", local.optLong("positionMs", 0L));
            playReq.put("items", local.optJSONArray("items"));

            JSONObject res = httpRequest(ctx, "http://" + ip + ":" + port + "/api/play", "POST", playReq.toString());
            if (!res.optBoolean("ok", false)) {
                return "ERRO: " + res.optString("error", "PC recusou reprodução");
            }
            // Pause/stop local VLC
            VlcBridge.stopOrPause(ctx, Prefs.getStopMode(ctx));
            long sec = local.optLong("positionMs", 0L) / 1000L;
            return String.format(Locale.ROOT, "Enviado p/ PC: %s (%02d:%02d)",
                    res.optString("startedFile", ""), sec / 60, sec % 60);
        } catch (Exception e) {
            return "ERRO: " + e.getMessage();
        }
    }

    public static void pullFromPcAsync(Context ctx, Runnable onDone) {
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            String msg = pullFromPcSync(appCtx);
            showToast(appCtx, msg);
            if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
        }, "AMusicasPullPc").start();
    }

    public static void pushToPcAsync(Context ctx, Runnable onDone) {
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            String msg = pushToPcSync(appCtx);
            showToast(appCtx, msg);
            if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
        }, "AMusicasPushPc").start();
    }

    public static void showToast(Context ctx, String msg) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_LONG).show()
        );
    }
}

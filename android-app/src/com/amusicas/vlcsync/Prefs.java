package com.amusicas.vlcsync;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import java.io.File;

public final class Prefs {
    public static final int DEFAULT_PC_PORT = 47820;
    public static final int DEFAULT_ANDROID_PORT = 47822;
    public static final int DISCOVERY_UDP_PORT = 47821;
    public static final String FOLDER_MARKER = "A+Musicas";

    private static final String PREF_NAME = "amusicas_vlcsync_prefs";
    private static final String KEY_MUSIC_ROOT = "music_root";
    private static final String KEY_PC_IP = "pc_ip";
    private static final String KEY_PC_PORT = "pc_port";
    private static final String KEY_STOP_MODE = "stop_mode";
    private static final String KEY_DISC_PC_IP = "discovered_pc_ip";
    private static final String KEY_DISC_PC_NAME = "discovered_pc_name";
    private static final String KEY_KEEP_SERVICE = "keep_service";
    private static final String KEY_SYNC_TOKEN = "sync_token";

    private Prefs() {}

    private static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static String detectDefaultMusicRoot() {
        File ext = Environment.getExternalStorageDirectory();
        String base = ext != null ? ext.getAbsolutePath() : "/storage/emulated/0";
        String[] candidates = new String[] {
            base + "/" + FOLDER_MARKER,
            base + "/Music/" + FOLDER_MARKER,
            base + "/Movies/" + FOLDER_MARKER,
            base + "/Download/" + FOLDER_MARKER,
            base + "/Documents/" + FOLDER_MARKER
        };
        for (String c : candidates) {
            File f = new File(c);
            if (f.exists() && f.isDirectory()) {
                return f.getAbsolutePath();
            }
        }
        // Check external SD cards under /storage/
        File storageDir = new File("/storage");
        File[] mounts = storageDir.listFiles();
        if (mounts != null) {
            for (File m : mounts) {
                if (!m.isDirectory() || "emulated".equals(m.getName()) || "self".equals(m.getName())) {
                    continue;
                }
                File f = new File(m, FOLDER_MARKER);
                if (f.exists() && f.isDirectory()) {
                    return f.getAbsolutePath();
                }
            }
        }
        return base + "/" + FOLDER_MARKER;
    }

    public static String getMusicRoot(Context ctx) {
        String saved = sp(ctx).getString(KEY_MUSIC_ROOT, "");
        if (saved == null || saved.trim().isEmpty()) {
            saved = detectDefaultMusicRoot();
            setMusicRoot(ctx, saved);
        }
        return saved;
    }

    public static void setMusicRoot(Context ctx, String path) {
        sp(ctx).edit().putString(KEY_MUSIC_ROOT, path == null ? "" : path.trim()).apply();
    }

    public static String getManualPcIp(Context ctx) {
        String ip = sp(ctx).getString(KEY_PC_IP, "");
        return ip == null ? "" : ip.trim();
    }

    public static void setManualPcIp(Context ctx, String ip) {
        sp(ctx).edit().putString(KEY_PC_IP, ip == null ? "" : ip.trim()).apply();
    }

    public static int getPcPort(Context ctx) {
        int p = sp(ctx).getInt(KEY_PC_PORT, DEFAULT_PC_PORT);
        return p > 0 ? p : DEFAULT_PC_PORT;
    }

    public static void setPcPort(Context ctx, int port) {
        sp(ctx).edit().putInt(KEY_PC_PORT, port > 0 ? port : DEFAULT_PC_PORT).apply();
    }

    public static String getDiscoveredPcIp(Context ctx) {
        String ip = sp(ctx).getString(KEY_DISC_PC_IP, "");
        return ip == null ? "" : ip.trim();
    }

    public static String getDiscoveredPcName(Context ctx) {
        String n = sp(ctx).getString(KEY_DISC_PC_NAME, "");
        return n == null ? "" : n.trim();
    }

    public static void setDiscoveredPc(Context ctx, String ip, String name, int port) {
        SharedPreferences.Editor ed = sp(ctx).edit()
                .putString(KEY_DISC_PC_IP, ip == null ? "" : ip.trim())
                .putString(KEY_DISC_PC_NAME, name == null ? "" : name.trim());
        if (port > 0) {
            ed.putInt(KEY_PC_PORT, port);
        }
        ed.apply();
    }

    public static String getEffectivePcIp(Context ctx) {
        String manual = getManualPcIp(ctx);
        if (!manual.isEmpty()) return manual;
        return getDiscoveredPcIp(ctx);
    }

    public static String getStopMode(Context ctx) {
        String m = sp(ctx).getString(KEY_STOP_MODE, "pause");
        return "close".equals(m) ? "close" : "pause";
    }

    public static void setStopMode(Context ctx, String mode) {
        sp(ctx).edit().putString(KEY_STOP_MODE, "close".equals(mode) ? "close" : "pause").apply();
    }

    public static boolean getKeepService(Context ctx) {
        return sp(ctx).getBoolean(KEY_KEEP_SERVICE, true);
    }

    public static void setKeepService(Context ctx, boolean keep) {
        sp(ctx).edit().putBoolean(KEY_KEEP_SERVICE, keep).apply();
    }

    public static String getSyncToken(Context ctx) {
        String t = sp(ctx).getString(KEY_SYNC_TOKEN, "");
        return t == null ? "" : t.trim();
    }

    public static void setSyncToken(Context ctx, String token) {
        sp(ctx).edit().putString(KEY_SYNC_TOKEN, token == null ? "" : token.trim()).apply();
    }
}

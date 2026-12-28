package com.amusicas.vlcsync;

import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class VlcBridge {
    public static final String VLC_PKG = "org.videolan.vlc";
    private static final String HANDOFF_M3U8_NAME = "amusicas_handoff.m3u8";

    private VlcBridge() {}

    public static boolean isNotificationAccessEnabled(Context ctx) {
        String flat = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        String expected = new ComponentName(ctx, VlcNotificationListener.class).flattenToString();
        return flat.contains(expected) || flat.contains(ctx.getPackageName());
    }

    public static MediaController findVlcController(Context ctx) {
        if (!isNotificationAccessEnabled(ctx)) return null;
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return null;
            List<MediaController> controllers = msm.getActiveSessions(new ComponentName(ctx, VlcNotificationListener.class));
            for (MediaController c : controllers) {
                if (VLC_PKG.equals(c.getPackageName())) {
                    return c;
                }
            }
        } catch (SecurityException ignored) {
        }
        return null;
    }

    public static JSONObject readState(Context ctx) {
        JSONObject out = new JSONObject();
        try {
            out.put("ok", true);
            out.put("role", "android");
            out.put("deviceName", Build.MODEL);
            String musicRoot = Prefs.getMusicRoot(ctx);

            if (!isNotificationAccessEnabled(ctx)) {
                out.put("ok", false);
                out.put("error", "Permissão de acesso às notificações (sessão do VLC) não ativada no celular");
                return out;
            }

            MediaController ctrl = findVlcController(ctx);
            if (ctrl == null) {
                out.put("vlcRunning", false);
                out.put("playing", false);
                out.put("hasMedia", false);
                out.put("currentIndex", 0);
                out.put("positionMs", 0L);
                out.put("durationMs", 0L);
                out.put("currentTitle", "");
                out.put("items", new JSONArray());
                return out;
            }

            PlaybackState pState = ctrl.getPlaybackState();
            MediaMetadata meta = ctrl.getMetadata();
            List<MediaSession.QueueItem> queue = ctrl.getQueue();

            boolean playing = pState != null && pState.getState() == PlaybackState.STATE_PLAYING;
            long posMs = 0L;
            if (pState != null) {
                posMs = pState.getPosition();
                if (playing && pState.getLastPositionUpdateTime() > 0) {
                    long elapsed = SystemClock.elapsedRealtime() - pState.getLastPositionUpdateTime();
                    if (elapsed > 0) {
                        posMs += (long) (elapsed * pState.getPlaybackSpeed());
                    }
                }
                if (posMs < 0) posMs = 0;
            }

            long durMs = meta != null ? meta.getLong(MediaMetadata.METADATA_KEY_DURATION) : 0L;
            if (durMs < 0) durMs = 0;
            String metaTitle = "";
            if (meta != null) {
                CharSequence t = meta.getText(MediaMetadata.METADATA_KEY_TITLE);
                if (t == null) t = meta.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                if (t != null) metaTitle = t.toString();
            }

            JSONArray itemsArr = new JSONArray();
            int currentIndex = 0;
            long activeQueueId = pState != null ? pState.getActiveQueueItemId() : -1L;

            if (queue != null && !queue.isEmpty()) {
                for (int i = 0; i < queue.size(); i++) {
                    MediaSession.QueueItem qi = queue.get(i);
                    MediaDescription desc = qi.getDescription();
                    String uriStr = (desc != null && desc.getMediaUri() != null) ? desc.getMediaUri().toString() : "";
                    String title = (desc != null && desc.getTitle() != null) ? desc.getTitle().toString() : "";
                    itemsArr.put(AndroidResolver.extractMediaItem(uriStr, title, musicRoot));
                    if (qi.getQueueId() == activeQueueId) {
                        currentIndex = i;
                    }
                }
            } else if (!metaTitle.isEmpty()) {
                itemsArr.put(AndroidResolver.extractMediaItem("", metaTitle, musicRoot));
                currentIndex = 0;
            }

            String currentTitle = metaTitle;
            if (currentTitle.isEmpty() && itemsArr.length() > 0) {
                JSONObject cur = itemsArr.optJSONObject(currentIndex);
                if (cur != null) currentTitle = cur.optString("title", "");
            }

            out.put("vlcRunning", true);
            out.put("playing", playing);
            out.put("hasMedia", itemsArr.length() > 0);
            out.put("currentIndex", currentIndex);
            out.put("positionMs", posMs);
            out.put("durationMs", durMs);
            out.put("currentTitle", currentTitle);
            out.put("items", itemsArr);
        } catch (Exception e) {
            try {
                out.put("ok", false);
                out.put("error", e.getMessage());
            } catch (Exception ignored) {}
        }
        return out;
    }

    public static boolean stopOrPause(Context ctx, String mode) {
        MediaController ctrl = findVlcController(ctx);
        if (ctrl == null) return false;
        String effective = (mode == null || mode.isEmpty()) ? Prefs.getStopMode(ctx) : mode;
        if ("close".equals(effective)) {
            ctrl.getTransportControls().stop();
        } else {
            ctrl.getTransportControls().pause();
        }
        return true;
    }

    public static void playQueueOnVlc(Context ctx, List<File> files, int targetIndex, long positionMs) throws Exception {
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("Lista de arquivos vazia");
        }
        if (targetIndex < 0 || targetIndex >= files.size()) {
            targetIndex = 0;
        }
        File targetFile = files.get(targetIndex);
        boolean isVideo = AndroidResolver.isVideoFile(targetFile.getName());

        // Single video clip: try direct MediaStore content:// URI with native position extra
        if (files.size() == 1 && isVideo) {
            Uri videoUri = findVideoContentUri(ctx, targetFile);
            if (videoUri != null) {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setPackage(VLC_PKG);
                i.setDataAndType(videoUri, "video/*");
                i.putExtra("from_start", false);
                i.putExtra("position", positionMs);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ctx.startActivity(i);
                return;
            }
        }

        // Multi-item queue (or fallback): write M3U8 into MediaStore.Downloads so VLC's FileUtils.getUri
        // resolves authority=="media" back to a real file path (avoiding the fd:// bug!)
        Uri m3uUri = writeHandoffM3u8(ctx, files);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setPackage(VLC_PKG);
        i.setDataAndType(m3uUri, "application/x-mpegURL");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(i);

        final int finalIdx = targetIndex;
        final long finalPosMs = Math.max(0L, positionMs);
        final boolean finalIsVideo = isVideo;
        final Context appCtx = ctx.getApplicationContext();

        new Thread(() -> {
            try {
                long deadline = SystemClock.elapsedRealtime() + 5000L;
                MediaController ctrl = null;
                while (SystemClock.elapsedRealtime() < deadline) {
                    Thread.sleep(180);
                    ctrl = findVlcController(appCtx);
                    if (ctrl != null) {
                        List<MediaSession.QueueItem> q = ctrl.getQueue();
                        if (q != null && !q.isEmpty()) {
                            break;
                        }
                    }
                }
                if (ctrl != null && finalIdx > 0) {
                    ctrl.getTransportControls().skipToQueueItem(finalIdx);
                    Thread.sleep(250);
                }
                if (finalIsVideo) {
                    Intent vid = new Intent();
                    vid.setComponent(new ComponentName(VLC_PKG, "org.videolan.vlc.gui.video.VideoPlayerActivity"));
                    vid.putExtra("opened_position", finalIdx);
                    vid.putExtra("from_start", false);
                    vid.putExtra("position", finalPosMs);
                    vid.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    appCtx.startActivity(vid);
                }
                if (finalPosMs > 1000L && ctrl != null) {
                    long seekDeadline = SystemClock.elapsedRealtime() + 4000L;
                    while (SystemClock.elapsedRealtime() < seekDeadline) {
                        Thread.sleep(200);
                        PlaybackState ps = ctrl.getPlaybackState();
                        if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                            ctrl.getTransportControls().seekTo(finalPosMs);
                            Thread.sleep(250);
                            ctrl.getTransportControls().seekTo(finalPosMs);
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }, "VlcQueueSeekThread").start();
    }

    private static Uri findVideoContentUri(Context ctx, File file) {
        try {
            String[] proj = new String[] { MediaStore.Video.Media._ID };
            String sel = MediaStore.Video.Media.DATA + "=?";
            String[] args = new String[] { file.getAbsolutePath() };
            try (Cursor c = ctx.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, sel, args, null)) {
                if (c != null && c.moveToFirst()) {
                    long id = c.getLong(0);
                    return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static Uri writeHandoffM3u8(Context ctx, List<File> files) throws Exception {
        StringBuilder sb = new StringBuilder("#EXTM3U\n");
        for (File f : files) {
            sb.append("#EXTINF:-1,").append(f.getName()).append("\n");
            sb.append(AndroidResolver.fileToVlcUri(f)).append("\n");
        }
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Uri downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            // Delete previous handoff file if present
            try {
                ctx.getContentResolver().delete(
                        downloads,
                        MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                        new String[] { HANDOFF_M3U8_NAME }
                );
            } catch (Exception ignored) {}

            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, HANDOFF_M3U8_NAME);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/x-mpegURL");
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri inserted = ctx.getContentResolver().insert(downloads, cv);
            if (inserted == null) {
                throw new IllegalStateException("Não foi possível criar playlist temporária em Downloads");
            }
            try (OutputStream os = ctx.getContentResolver().openOutputStream(inserted, "wt")) {
                if (os == null) throw new IllegalStateException("Falha ao abrir stream de escrita do M3U8");
                os.write(bytes);
            }
            return inserted;
        } else {
            File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dl.exists()) dl.mkdirs();
            File out = new File(dl, HANDOFF_M3U8_NAME);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(bytes);
            }
            return Uri.fromFile(out);
        }
    }
}

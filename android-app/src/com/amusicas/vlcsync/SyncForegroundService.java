package com.amusicas.vlcsync;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

public class SyncForegroundService extends Service {
    public static final String ACTION_START = "com.amusicas.vlcsync.START";
    public static final String ACTION_PULL = "com.amusicas.vlcsync.PULL";
    public static final String ACTION_PUSH = "com.amusicas.vlcsync.PUSH";
    public static final String ACTION_SHUTDOWN = "com.amusicas.vlcsync.SHUTDOWN";
    private static final String CHANNEL_ID = "amusicas_vlcsync_channel";
    private static final int NOTIF_ID = 47822;

    public static void start(Context ctx) {
        Intent i = new Intent(ctx, SyncForegroundService.class);
        i.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(i);
        } else {
            ctx.startService(i);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        LanNode.ensureStarted(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification notif = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, notif);
        }

        if (intent != null && ACTION_SHUTDOWN.equals(intent.getAction())) {
            Prefs.setKeepService(this, false);
            LanNode.stopAll();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_PULL.equals(intent.getAction())) {
            LanNode.pullFromPcAsync(this, null);
        } else if (intent != null && ACTION_PUSH.equals(intent.getAction())) {
            LanNode.pushToPcAsync(this, null);
        }
        return START_STICKY;
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        LanNode.stopAll();
        stopForeground(true);
        stopSelf(startId);
    }

    @Override
    public void onDestroy() {
        LanNode.stopAll();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "A+Musicas VLC Sync",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("Mantém o celular visível no Wi-Fi para o VLC do PC");
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, openIntent, piFlags);

        Intent pullIntent = new Intent(this, SyncForegroundService.class).setAction(ACTION_PULL);
        PendingIntent pullPi = PendingIntent.getService(this, 1, pullIntent, piFlags);

        Intent pushIntent = new Intent(this, SyncForegroundService.class).setAction(ACTION_PUSH);
        PendingIntent pushPi = PendingIntent.getService(this, 2, pushIntent, piFlags);

        Intent shutIntent = new Intent(this, SyncForegroundService.class).setAction(ACTION_SHUTDOWN);
        PendingIntent shutPi = PendingIntent.getService(this, 3, shutIntent, piFlags);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return b.setContentTitle("A+Musicas VLC Sync ativo")
                .setContentText("Wi-Fi IP: " + LanNode.getLocalIpAddress() + ":47822")
                .setSmallIcon(R.drawable.ic_tile_pull)
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(R.drawable.ic_tile_pull, "Puxar do PC", pullPi).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_tile_push, "Enviar p/ PC", pushPi).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_tile_push, "Desligar", shutPi).build())
                .build();
    }
}

package com.amusicas.vlcsync;

import android.service.notification.NotificationListenerService;

public class VlcNotificationListener extends NotificationListenerService {
    @Override
    public void onCreate() {
        super.onCreate();
        LanNode.ensureStarted(this);
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        LanNode.ensureStarted(this);
    }
}

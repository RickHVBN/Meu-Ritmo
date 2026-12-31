package com.meuritmo.app;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

public class AguaServico extends Service {
    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = Lembretes.cartao(this);
        if (n == null) {
            if (intent != null) {
                subir(Lembretes.minimo(this));
                stopForeground(STOP_FOREGROUND_REMOVE);
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        subir(n);
        return START_STICKY;
    }

    private void subir(Notification n) {
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(Lembretes.ID_AGUA, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else
            startForeground(Lembretes.ID_AGUA, n);
    }
}

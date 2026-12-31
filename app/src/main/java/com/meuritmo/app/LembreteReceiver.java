package com.meuritmo.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class LembreteReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            Lembretes.aplicar(context);
            return;
        }
        if (Lembretes.AGUA.equals(intent.getAction())) {
            Lembretes.somarAgua(context, intent.getIntExtra("ml", 200));
            return;
        }
        if (Lembretes.TOQUE.equals(intent.getAction())) {
            String qual = intent.getStringExtra("qual");
            if ("bebidas".equals(qual)) Lembretes.aguaAoVivo(context);
            else Lembretes.mostrar(context, qual);
            Lembretes.aplicar(context);
        }
    }
}

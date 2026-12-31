package com.meuritmo.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class CaixaBloqueio extends BroadcastReceiver {
    static final String PEDIDO = "com.samsung.android.intent.action.REQUEST_SERVICEBOX_REMOTEVIEWS";
    static final String RESPOSTA = "com.samsung.android.intent.action.RESPONSE_SERVICEBOX_REMOTEVIEWS";
    static final String PAGINA_1 = "meuritmo_atividade_1x1";
    static final String PAGINA_2 = "meuritmo_atividade_2x1";

    @Override public void onReceive(Context c, Intent i) {
        if (i == null || !PEDIDO.equals(i.getAction())) return;
        String pedido = i.getStringExtra("pageId");
        if (pedido == null || pedido.isEmpty()) {
            responde(c, PAGINA_1, false);
            responde(c, PAGINA_2, true);
            return;
        }
        responde(c, pedido, larga(pedido));
    }

    private static boolean larga(String id) {
        String s = id.toLowerCase();
        return PAGINA_2.equals(id) || s.contains("larga") || s.contains("2x1") || s.contains("small") || s.contains("medium");
    }

    private static void responde(Context c, String pageId, boolean larga) {
        RemoteViews v = AtividadeWidget.montar(c, larga);
        c.sendBroadcast(new Intent(RESPOSTA)
                .setPackage("com.android.systemui")
                .putExtra("package", c.getPackageName())
                .putExtra("pageId", pageId)
                .putExtra("show", true)
                .putExtra("origin", v)
                .putExtra("aod", v));
    }
}

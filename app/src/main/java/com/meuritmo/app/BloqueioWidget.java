package com.meuritmo.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONObject;

/** Widgets novos da tela de bloqueio: passos 1×1 e sono 2×1. */
public class BloqueioWidget extends AppWidgetProvider {
    protected boolean sono() { return false; }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, montar(c, sono()));
    }

    static void publicar(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        pintar(c, m, PassosBloqueio.class, false);
        pintar(c, m, SonoBloqueio.class, true);
    }

    private static void pintar(Context c, AppWidgetManager m, Class<?> tipo, boolean sono) {
        for (int id : m.getAppWidgetIds(new ComponentName(c, tipo))) m.updateAppWidget(id, montar(c, sono));
    }

    static RemoteViews montar(Context c, boolean sono) {
        JSONObject imp = WidgetLeitura.objeto(c, "imp");
        String dia = WidgetLeitura.hoje();
        RemoteViews v = new RemoteViews(c.getPackageName(), sono ? R.layout.widget_sono_2 : R.layout.widget_passos_1);
        if (sono) {
            Double sleep = WidgetLeitura.valor(imp, "sleep", dia);
            v.setTextViewText(R.id.v_sono, WidgetLeitura.horas(sleep));
            v.setTextViewText(R.id.v_sono_rotulo, c.getString(R.string.widget_sono));
        } else {
            Double steps = WidgetLeitura.valor(imp, "steps", dia);
            v.setTextViewText(R.id.v_passos_lock, WidgetLeitura.numero(steps));
            v.setTextViewText(R.id.v_passos_rotulo, c.getString(R.string.widget_passos));
        }
        Intent abre = new Intent(c, com.meuritmo.app.nativo.NativoActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, sono ? 31 : 30, abre, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.raiz, pi);
        return v;
    }
}

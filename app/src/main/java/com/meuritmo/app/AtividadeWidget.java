package com.meuritmo.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.os.Bundle;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.RemoteViews;

import java.text.NumberFormat;
import java.util.Calendar;
import java.util.Locale;

public class AtividadeWidget extends AppWidgetProvider {
    static final String PREFS = "atividade";

    protected boolean larga() { return false; }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) pintar(c, m, id, larga());
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        pintar(c, m, id, larga());
    }

    static void gravar(Context c, int steps, int min, int kcal, int gSteps, int gMin, int gKcal) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("dia", hoje())
                .putInt("steps", Math.max(0, steps))
                .putInt("min", Math.max(0, min))
                .putInt("kcal", Math.max(0, kcal))
                .putInt("gSteps", Math.max(1, gSteps))
                .putInt("gMin", Math.max(1, gMin))
                .putInt("gKcal", Math.max(1, gKcal))
                .putBoolean("tem", steps > 0 || min > 0 || kcal > 0)
                .apply();
        publicar(c);
        BloqueioWidget.publicar(c);
        CasaWidget.publicar(c);
    }

    static void publicar(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        pintarTodos(c, m, AtividadeQuadrada.class, false);
        pintarTodos(c, m, AtividadeLarga.class, true);
    }

    private static void pintarTodos(Context c, AppWidgetManager m, Class<?> tipo, boolean larga) {
        int[] ids = m.getAppWidgetIds(new ComponentName(c, tipo));
        for (int id : ids) pintar(c, m, id, larga);
    }

    private static void pintar(Context c, AppWidgetManager m, int id, boolean larga) {
        m.updateAppWidget(id, montar(c, larga));
    }

    static RemoteViews montar(Context c, boolean larga) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean hoje = hoje().equals(p.getString("dia", ""));
        boolean tem = hoje && p.getBoolean("tem", p.getInt("steps", 0) + p.getInt("min", 0) + p.getInt("kcal", 0) > 0);
        int steps = tem ? p.getInt("steps", 0) : 0;
        int min = tem ? p.getInt("min", 0) : 0;
        int kcal = tem ? p.getInt("kcal", 0) : 0;
        int gSteps = Math.max(1, p.getInt("gSteps", 8000));
        int gMin = Math.max(1, p.getInt("gMin", 90));
        int gKcal = Math.max(1, p.getInt("gKcal", 500));
        int layout = larga ? R.layout.widget_atividade_2 : R.layout.widget_atividade_1;
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        v.setInt(android.R.id.background, "setBackgroundColor", 0x00000000);
        v.setImageViewBitmap(R.id.aneis, aneis(steps, min, kcal, gSteps, gMin, gKcal, larga ? 192 : 288));
        if (larga) {
            NumberFormat nf = NumberFormat.getIntegerInstance(Locale.getDefault());
            v.setTextViewText(R.id.v_passos, tem ? nf.format(steps) : "–");
            v.setTextViewText(R.id.v_min, tem ? nf.format(min) : "–");
            v.setTextViewText(R.id.v_kcal, tem ? nf.format(kcal) : "–");
        }
        Intent abre = new Intent(c, com.meuritmo.app.nativo.NativoActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, larga ? 21 : 20, abre, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.raiz, pi);
        return v;
    }

    private static Bitmap aneis(int steps, int min, int kcal, int gSteps, int gMin, int gKcal, int px) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float[] pct = {parte(steps, gSteps), parte(min, gMin), parte(kcal, gKcal)};
        int[] cor = {0xFF3ECF8E, 0xFFAAC7FF, 0xFFFF8A9A};
        float[] raio = {px * 0.42f, px * 0.29f, px * 0.16f};
        float traco = px * 0.095f;
        Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        base.setStyle(Paint.Style.STROKE);
        base.setStrokeCap(Paint.Cap.ROUND);
        base.setStrokeWidth(traco);
        Paint arco = new Paint(base);
        float cx = px / 2f;
        for (int i = 0; i < 3; i++) {
            base.setColor(0x55FFFFFF);
            c.drawCircle(cx, cx, raio[i], base);
            if (pct[i] <= 0f) continue;
            arco.setColor(cor[i]);
            float r = raio[i];
            RectF o = new RectF(cx - r, cx - r, cx + r, cx + r);
            c.drawArc(o, -90f, Math.max(8f, 360f * pct[i]), false, arco);
        }
        return bmp;
    }

    private static float parte(int v, int meta) {
        if (meta <= 0 || v <= 0) return 0f;
        return Math.min(1f, v / (float) meta);
    }

    static String hoje() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }
}

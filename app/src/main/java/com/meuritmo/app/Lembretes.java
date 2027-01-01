package com.meuritmo.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Calendar;

public class Lembretes {
    static final String PREFS = "lembretes";
    static final String AGUA = "com.meuritmo.app.AGUA";
    static final String TOQUE = "com.meuritmo.app.TOQUE";
    static final int ID_AGUA = 41;
    static final int ID_ATENCAO = 42;
    static final int ID_BACKUP = 43;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void canais(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager g = c.getSystemService(NotificationManager.class);
        if (g == null) return;
        g.deleteNotificationChannel("ritmo");
        NotificationChannel bebidas = g.getNotificationChannel("bebidas");
        if (bebidas != null && bebidas.getImportance() < NotificationManager.IMPORTANCE_DEFAULT)
            g.deleteNotificationChannel("bebidas");
        SharedPreferences pref = prefs(c);
        if (g.getNotificationChannel("bebidas") == null) {
            NotificationChannel canal = new NotificationChannel("bebidas", c.getString(R.string.canal_bebidas), NotificationManager.IMPORTANCE_DEFAULT);
            canal.setDescription(c.getString(R.string.canal_bebidas_desc));
            canal.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            canal.setSound(null, null);
            canal.enableVibration(false);
            canal.setShowBadge(false);
            g.createNotificationChannel(canal);
        }
        String[][] lista = {
                {"atencao", "Lembretes de atenção plena", "Um aviso por dia para a respiração"},
                {"ciclo", "Lembretes do ciclo", "Reservado para o calendário de ciclo"},
                {"remedios", "Lembretes de medicamentos", "Reservado para horários de remédio"},
                {"consultas", "Lembretes de consultas", "Reservado para consultas marcadas"},
                {"backup", "Cópia de segurança", "Lembrete para guardar uma cópia do app"}
        };
        for (String[] item : lista) {
            if (!pref.getBoolean(item[0], false) && !"ciclo".equals(item[0])) continue;
            if (g.getNotificationChannel(item[0]) != null) continue;
            NotificationChannel canal = new NotificationChannel(item[0], item[1], NotificationManager.IMPORTANCE_DEFAULT);
            canal.setDescription(item[2]);
            canal.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            canal.setShowBadge(true);
            g.createNotificationChannel(canal);
        }
    }

    public static void aplicar(Context c) {
        sincronizar(c);
        canais(c);
        SharedPreferences p = prefs(c);
        ajustarCanais(c, p);
        canais(c);
        aguaAoVivo(c);
        AlarmManager alarme = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (alarme == null) return;

        cancelarAgenda(c, alarme);
        String horariosJson = p.getString("horarios", "{}");
        try {
            org.json.JSONObject h = new org.json.JSONObject(horariosJson);
            agendarLista(c, alarme, p, h, "bebidas");
            agendarLista(c, alarme, p, h, "atencao");
            agendarLista(c, alarme, p, h, "remedios");
            agendarLista(c, alarme, p, h, "consultas");
            if (p.getBoolean("bebidas", false)) {
                int[] janela = janelaAgua(p);
                Calendar borda = proximaBorda(janela[0], janela[1]);
                agendarMillis(c, alarme, "agua-borda", borda.getTimeInMillis());
            }
        } catch (Exception ignored) {
            if (p.getBoolean("bebidas", false)) {
                Calendar quando = proximaBorda(p.getInt("inicio", 8), p.getInt("fim", 22));
                agendarMillis(c, alarme, "bebidas", quando.getTimeInMillis());
            }
            agendar(c, "atencao", p.getBoolean("atencao", false), p.getInt("horaAtencao", 20), 0, ID_ATENCAO);
        }
        agendar(c, "backup", p.getBoolean("backup", false), 10, 0, ID_BACKUP);
    }

    private static void agendarLista(Context c, AlarmManager alarme, SharedPreferences p, org.json.JSONObject h, String qual) {
        if (!p.getBoolean(qual, false) || !h.has(qual)) return;
        org.json.JSONArray arr = h.optJSONArray(qual);
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            int[] hm = horaMinuto(arr.opt(i));
            if (hm != null) agendarHora(c, alarme, qual, hm[0], hm[1]);
        }
    }

    private static int[] horaMinuto(Object valor) {
        if (valor instanceof Number) {
            int hora = ((Number) valor).intValue();
            if (hora < 0 || hora > 23) return null;
            return new int[]{hora, 0};
        }
        String texto = String.valueOf(valor == null ? "" : valor).trim();
        if (texto.isEmpty()) return null;
        String[] partes = texto.split(":");
        try {
            int hora = Integer.parseInt(partes[0]);
            int minuto = partes.length > 1 ? Integer.parseInt(partes[1]) : 0;
            if (hora < 0 || hora > 23 || minuto < 0 || minuto > 59) return null;
            return new int[]{hora, minuto};
        } catch (Exception e) {
            return null;
        }
    }

    private static void agendarHora(Context c, AlarmManager alarme, String qual, int hora, int minuto) {
        Calendar quando = Calendar.getInstance();
        quando.set(Calendar.HOUR_OF_DAY, hora);
        quando.set(Calendar.MINUTE, minuto);
        quando.set(Calendar.SECOND, 0);
        quando.set(Calendar.MILLISECOND, 0);
        if (quando.getTimeInMillis() <= System.currentTimeMillis()) quando.add(Calendar.DATE, 1);
        agendarMillis(c, alarme, qual + "-" + hora + "-" + minuto, quando.getTimeInMillis());
    }

    private static void cancelarAgenda(Context c, AlarmManager alarme) {
        SharedPreferences p = prefs(c);
        String anterior = p.getString("agenda", "");
        if (!anterior.isEmpty()) {
            for (String qual : anterior.split("\n")) {
                if (!qual.isEmpty()) alarme.cancel(pendente(c, qual));
            }
        }
        for (String qual : new String[]{"bebidas", "atencao", "remedios", "consultas", "backup", "agua-borda"}) {
            alarme.cancel(pendente(c, qual));
            for (int hora = 0; hora < 24; hora++) alarme.cancel(pendente(c, qual + "-" + hora));
        }
        p.edit().putString("agenda", "").apply();
    }

    private static void lembrarAgenda(Context c, String qual) {
        SharedPreferences p = prefs(c);
        String atual = p.getString("agenda", "");
        if (("\n" + atual + "\n").contains("\n" + qual + "\n")) return;
        p.edit().putString("agenda", atual.isEmpty() ? qual : atual + "\n" + qual).apply();
    }

    static void sincronizar(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager g = c.getSystemService(NotificationManager.class);
        if (g == null) return;
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        boolean mudou = false;
        for (String canal : new String[]{"bebidas", "atencao", "backup", "remedios", "consultas"}) {
            NotificationChannel atual = g.getNotificationChannel(canal);
            if (atual != null && atual.getImportance() == NotificationManager.IMPORTANCE_NONE && p.getBoolean(canal, false)) {
                e.putBoolean(canal, false);
                mudou = true;
            }
        }
        if (mudou) e.apply();
    }

    public static void salvarDoApp(Context c, String json) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(json == null ? "{}" : json);
            SharedPreferences.Editor e = prefs(c).edit();
            for (String k : new String[]{"bebidas", "atencao", "backup", "ciclo", "remedios", "consultas"})
                if (o.has(k)) e.putBoolean(k, o.optBoolean(k));
            for (String k : new String[]{"inicio", "fim", "horaAtencao"})
                if (o.has(k)) e.putInt(k, o.optInt(k));
            if (o.has("horarios")) {
                Object horarios = o.opt("horarios");
                e.putString("horarios", horarios == null ? "{}" : horarios.toString());
            }
            e.apply();
            aplicar(c);
        } catch (Exception ignored) {}
    }

    public static String estadoDoApp(Context c) {
        return estado(c);
    }

    public static int aguaDeHojeDoApp(Context c) {
        return deHoje(prefs(c));
    }

    /** A água somada na versão nativa, para a Now Bar e para a outra versão. */
    public static void aguaDoApp(Context c, String dia, int ml, int meta) {
        SharedPreferences p = prefs(c);
        p.edit().putString("aguaDia", dia).putInt("aguaMl", Math.max(0, ml)).putInt("aguaMeta", Math.max(100, meta))
                .putInt("aguaRev", p.getInt("aguaRev", 0) + 1).apply();
        aguaAoVivo(c);
    }

    static String estado(Context c) {
        sincronizar(c);
        SharedPreferences p = prefs(c);
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            for (String canal : new String[]{"bebidas", "atencao", "backup", "ciclo", "remedios", "consultas"})
                o.put(canal, p.getBoolean(canal, false));
            NotificationManager g = c.getSystemService(NotificationManager.class);
            o.put("sistema", g != null && g.areNotificationsEnabled());
        } catch (Exception ignored) {}
        return o.toString();
    }

    private static void ajustarCanais(Context c, SharedPreferences p) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager g = c.getSystemService(NotificationManager.class);
        if (g == null) return;
        for (String canal : new String[]{"atencao", "backup", "remedios", "consultas", "ciclo"}) {
            if (!p.getBoolean(canal, false) && g.getNotificationChannel(canal) != null)
                g.deleteNotificationChannel(canal);
        }
        canais(c);
    }

    static void aguaAoVivo(Context c) {
        Notification n = cartao(c);
        if (n == null) {
            parar(c);
            return;
        }
        if (c instanceof AguaServico) return;
        try {
            c.startForegroundService(new Intent(c, AguaServico.class));
        } catch (Exception e) {
            NotificationManager g = c.getSystemService(NotificationManager.class);
            if (g != null) g.notify(ID_AGUA, n);
        }
    }

    static Notification cartao(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("bebidas", false) || !noHorario(p)) return null;
        int ml = deHoje(p);
        int meta = Math.max(100, p.getInt("aguaMeta", 2000));
        if (ml >= meta) return null;
        int feito = Math.min(ml, meta);
        Notification.Builder b = novo(c, "bebidas")
                .setContentTitle("Água de hoje")
                .setContentText(feito + " de " + meta + " ml")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(abrir(c))
                .addAction(acao(c, 200, "+200 ml"))
                .addAction(acao(c, 500, "+500 ml"));
        if (Build.VERSION.SDK_INT < 36) b.setProgress(meta, feito, false);
        if (Build.VERSION.SDK_INT >= 31)
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        nowBar(c, b, feito, meta);
        promover(b, feito, meta);
        return b.build();
    }

    private static boolean noHorario(SharedPreferences p) {
        int[] janela = janelaAgua(p);
        int agora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return agora >= janela[0] && agora < janela[1];
    }

    private static int[] janelaAgua(SharedPreferences p) {
        int ini = p.getInt("inicio", 8);
        int fim = p.getInt("fim", 22);
        try {
            org.json.JSONArray arr = new org.json.JSONObject(p.getString("horarios", "{}")).optJSONArray("bebidas");
            if (arr != null && arr.length() > 0) {
                int primeiro = 24, ultimo = -1;
                for (int i = 0; i < arr.length(); i++) {
                    int[] hm = horaMinuto(arr.opt(i));
                    if (hm == null) continue;
                    if (hm[0] < primeiro) primeiro = hm[0];
                    if (hm[0] > ultimo) ultimo = hm[0];
                }
                if (ultimo >= 0) {
                    ini = primeiro;
                    fim = Math.min(24, Math.max(fim, ultimo + 1));
                }
            }
        } catch (Exception ignored) {}
        if (fim <= ini) fim = Math.min(24, ini + 1);
        return new int[]{ini, fim};
    }

    static Notification minimo(Context c) {
        return novo(c, "bebidas")
                .setContentTitle("Água de hoje")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private static void parar(Context c) {
        NotificationManager g = c.getSystemService(NotificationManager.class);
        if (g != null) g.cancel(ID_AGUA);
        if (!(c instanceof AguaServico)) c.stopService(new Intent(c, AguaServico.class));
    }

    static void mostrar(Context c, String qual) {
        SharedPreferences p = prefs(c);
        NotificationManager g = c.getSystemService(NotificationManager.class);
        if (g == null || qual == null) return;
        if (qual.startsWith("bebidas") && p.getBoolean("bebidas", false)) {
            g.notify(44, novo(c, "bebidas")
                    .setContentTitle("Hora de beber água")
                    .setContentText("Abra o Meu Ritmo ou some um copo na Now Bar.")
                    .setAutoCancel(true)
                    .setContentIntent(abrir(c))
                    .build());
            aguaAoVivo(c);
        }
        if (qual.startsWith("atencao") && p.getBoolean("atencao", false)) {
            g.notify(ID_ATENCAO, novo(c, "atencao")
                    .setContentTitle("Um minuto de respiração")
                    .setContentText("Seis ciclos: inspire 4 s e solte 6 s.")
                    .setAutoCancel(true)
                    .setContentIntent(abrir(c))
                    .build());
        }
        if (qual.startsWith("remedios") && p.getBoolean("remedios", false)) {
            g.notify(45, novo(c, "remedios")
                    .setContentTitle("Hora do medicamento")
                    .setContentText("O horário marcado no Meu Ritmo chegou.")
                    .setAutoCancel(true)
                    .setContentIntent(abrir(c))
                    .build());
        }
        if (qual.startsWith("consultas") && p.getBoolean("consultas", false)) {
            g.notify(46, novo(c, "consultas")
                    .setContentTitle("Hora da consulta")
                    .setContentText("O horário marcado no Meu Ritmo chegou.")
                    .setAutoCancel(true)
                    .setContentIntent(abrir(c))
                    .build());
        }
        if ("backup".equals(qual) && p.getBoolean("backup", false)) {
            long ultimo = p.getLong("backupVisto", 0);
            if (System.currentTimeMillis() - ultimo < 7L * 86400000) return;
            p.edit().putLong("backupVisto", System.currentTimeMillis()).apply();
            g.notify(ID_BACKUP, novo(c, "backup")
                    .setContentTitle("Hora de guardar uma cópia")
                    .setContentText("Faz uma semana. O backup fica em Ajustes.")
                    .setAutoCancel(true)
                    .setContentIntent(abrir(c))
                    .build());
        }
    }

    static void somarAgua(Context c, int ml) {
        SharedPreferences p = prefs(c);
        String hoje = hoje();
        int atual = hoje.equals(p.getString("aguaDia", "")) ? p.getInt("aguaMl", 0) : 0;
        int rev = p.getInt("aguaRev", 0) + 1;
        p.edit().putString("aguaDia", hoje).putInt("aguaMl", Math.max(0, atual + ml)).putInt("aguaRev", rev).apply();
        aguaAoVivo(c);
        MainActivity.avisarAgua();
    }

    static int deHoje(SharedPreferences p) {
        return hoje().equals(p.getString("aguaDia", "")) ? p.getInt("aguaMl", 0) : 0;
    }

    private static boolean naJanela(SharedPreferences p) {
        return noHorario(p);
    }

    private static Calendar proximaBorda(int ini, int fim) {
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 5);
        c.set(Calendar.MILLISECOND, 0);
        if (h < ini) c.set(Calendar.HOUR_OF_DAY, ini);
        else if (h < fim) c.set(Calendar.HOUR_OF_DAY, fim);
        else {
            c.add(Calendar.DATE, 1);
            c.set(Calendar.HOUR_OF_DAY, ini);
        }
        if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.MINUTE, 1);
        return c;
    }

    private static void agendar(Context c, String qual, boolean ligado, int hora, int minuto, int id) {
        AlarmManager alarme = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (alarme == null) return;
        PendingIntent pi = pendente(c, qual);
        if (!ligado) {
            alarme.cancel(pi);
            return;
        }
        Calendar quando = Calendar.getInstance();
        quando.set(Calendar.HOUR_OF_DAY, hora);
        quando.set(Calendar.MINUTE, minuto);
        quando.set(Calendar.SECOND, 10);
        quando.set(Calendar.MILLISECOND, 0);
        if (quando.getTimeInMillis() <= System.currentTimeMillis()) quando.add(Calendar.DATE, 1);
        agendarMillis(c, alarme, qual, quando.getTimeInMillis());
    }

    private static void agendarMillis(Context c, AlarmManager alarme, String qual, long quando) {
        lembrarAgenda(c, qual);
        PendingIntent pi = pendente(c, qual);
        try {
            if (Build.VERSION.SDK_INT >= 31 && alarme.canScheduleExactAlarms())
                alarme.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
            else alarme.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
        } catch (Exception e) {
            alarme.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi);
        }
    }

    private static PendingIntent pendente(Context c, String qual) {
        Intent i = new Intent(c, LembreteReceiver.class).setAction(TOQUE).putExtra("qual", qual);
        int req = qual.hashCode() & 0xffff;
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Notification.Action acao(Context c, int ml, String nome) {
        Intent i = new Intent(c, LembreteReceiver.class).setAction(AGUA).putExtra("ml", ml);
        PendingIntent pi = PendingIntent.getBroadcast(c, 100 + ml, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, nome, pi).build();
    }

    private static PendingIntent abrir(Context c) {
        Intent i = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Notification.Builder novo(Context c, String canal) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, canal)
                : new Notification.Builder(c);
        return b.setSmallIcon(R.drawable.ic_notif).setColor(0xFFB3261E);
    }

    private static void nowBar(Context c, Notification.Builder b, int feito, int meta) {
        String primario = feito + " ml";
        String secundario = "de " + meta + " ml";
        Bundle ex = new Bundle();
        ex.putInt("android.ongoingActivityNoti.style", 1);
        ex.putString("android.ongoingActivityNoti.primaryInfo", primario);
        ex.putString("android.ongoingActivityNoti.secondaryInfo", secundario);
        ex.putString("android.ongoingActivityNoti.chipExpandedText", primario);
        ex.putInt("android.ongoingActivityNoti.chipBgColor", 0xFFB3261E);
        ex.putInt("android.ongoingActivityNoti.progress", feito);
        ex.putInt("android.ongoingActivityNoti.progressMax", meta);
        ex.putInt("android.ongoingActivityNoti.actionType", 1);
        ex.putInt("android.ongoingActivityNoti.actionPrimarySet", 0);
        ex.putString("android.ongoingActivityNoti.nowbarPrimaryInfo", primario);
        ex.putString("android.ongoingActivityNoti.nowbarSecondaryInfo", secundario);
        try {
            Icon gota = gota(c);
            ex.putParcelable("android.ongoingActivityNoti.chipIcon", gota);
            ex.putParcelable("android.ongoingActivityNoti.secondaryInfoIcon", gota);
        } catch (Exception ignored) {}
        ex.putBoolean("android.requestPromotedOngoing", true);
        b.addExtras(ex);
        b.setVisibility(Notification.VISIBILITY_PUBLIC);
        b.setCategory(Notification.CATEGORY_PROGRESS);
        try {
            b.getClass().getMethod("setShortCriticalText", CharSequence.class).invoke(b, curto(feito));
        } catch (Exception ignored) {}
    }

    private static String curto(int ml) {
        String s = ml + "ml";
        return s.length() <= 7 ? s : (ml / 1000) + "L";
    }

    private static Icon gota(Context c) {
        Drawable d = c.getDrawable(R.drawable.ic_notif);
        Bitmap bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        if (d != null) {
            Canvas canvas = new Canvas(bmp);
            d.setBounds(0, 0, 128, 128);
            d.draw(canvas);
        }
        return Icon.createWithBitmap(bmp);
    }

    private static void promover(Notification.Builder b, int feito, int meta) {
        try {
            Method pedir = b.getClass().getMethod("setRequestPromotedOngoing", boolean.class);
            pedir.invoke(b, true);
        } catch (Exception ignored) {}
        if (Build.VERSION.SDK_INT < 36) return;
        try {
            Class<?> estilo = Class.forName("android.app.Notification$ProgressStyle");
            Object progress = estilo.getDeclaredConstructor().newInstance();
            try {
                Class<?> segmento = Class.forName("android.app.Notification$ProgressStyle$Segment");
                Object seg = segmento.getConstructor(int.class).newInstance(Math.max(1, meta));
                try { segmento.getMethod("setColor", int.class).invoke(seg, 0xFFB3261E); }
                catch (Exception ignored) {}
                try {
                    estilo.getMethod("addProgressSegment", segmento).invoke(progress, seg);
                } catch (Exception e) {
                    ArrayList<Object> lista = new ArrayList<>();
                    lista.add(seg);
                    estilo.getMethod("setProgressSegments", java.util.List.class).invoke(progress, lista);
                }
            } catch (Exception ignored) {}
            try { estilo.getMethod("setProgress", int.class).invoke(progress, feito); }
            catch (Exception ignored) {}
            try { estilo.getMethod("setStyledByProgress", boolean.class).invoke(progress, true); }
            catch (Exception ignored) {}
            b.setStyle((Notification.Style) progress);
        } catch (Exception ignored) {}
    }

    static String hoje() {
        Calendar c = Calendar.getInstance();
        return String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }
}

package com.meuritmo.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONObject;

/** Widgets do resumo, para a lista de adicionar widgets da tela inicial. */
public class CasaWidget extends AppWidgetProvider {
    protected String tipo() { return "energy"; }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, montar(c, tipo()));
    }

    static void publicar(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> tipo : TIPOS) {
            CasaWidget amostra;
            try { amostra = (CasaWidget) tipo.getDeclaredConstructor().newInstance(); }
            catch (Exception e) { continue; }
            for (int id : m.getAppWidgetIds(new ComponentName(c, tipo)))
                m.updateAppWidget(id, montar(c, amostra.tipo()));
        }
    }

    static final Class<?>[] TIPOS = {
            CasaEnergia.class, CasaSono.class, CasaPai.class, CasaAtiv.class, CasaFc.class, CasaTreino.class,
            CasaCarga.class, CasaPeso.class, CasaEstresse.class, CasaHr.class, CasaSpo2.class, CasaExame.class,
            CasaPassos.class, CasaAgua.class, CasaKm.class, CasaKcal.class, CasaMin.class, CasaRep.class,
            CasaRegul.class, CasaSeq.class
    };

    static RemoteViews montar(Context c, String tipo) {
        JSONObject imp = WidgetLeitura.objeto(c, "imp");
        JSONObject extra = WidgetLeitura.objeto(c, "extra");
        JSONObject estado = WidgetLeitura.objeto(c, "estado");
        String dia = WidgetLeitura.hoje();
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_casa);
        String titulo = c.getString(tituloDe(tipo));
        String valor = "–";
        String apoio = c.getString(R.string.widget_sem_dados);
        switch (tipo) {
            case "sono": {
                Double s = WidgetLeitura.valor(imp, "sleep", dia);
                valor = WidgetLeitura.horas(s);
                if (s != null) apoio = c.getString(R.string.widget_hoje);
                break;
            }
            case "ativ": {
                Double steps = WidgetLeitura.valor(imp, "steps", dia);
                Double min = WidgetLeitura.valor(imp, "min", dia);
                Double kcal = WidgetLeitura.valor(imp, "kcal", dia);
                valor = WidgetLeitura.numero(steps);
                apoio = (min == null ? "–" : WidgetLeitura.numero(min)) + " min · " + (kcal == null ? "–" : WidgetLeitura.numero(kcal)) + " kcal";
                break;
            }
            case "fc": {
                Double fc = WidgetLeitura.valor(imp, "fc", dia);
                valor = WidgetLeitura.numero(fc);
                apoio = fc == null ? c.getString(R.string.widget_sem_dados) : "bpm";
                break;
            }
            case "treino": {
                org.json.JSONArray w = extra.optJSONArray("w");
                int n = 0;
                double min = 0;
                if (w != null) for (int i = 0; i < w.length(); i++) {
                    org.json.JSONArray t = w.optJSONArray(i);
                    if (t != null && dia.equals(t.optString(0))) {
                        n++;
                        min += t.optDouble(2, 0);
                    }
                }
                valor = n == 0 ? "–" : String.valueOf(n);
                apoio = n == 0 ? c.getString(R.string.widget_sem_treino) : WidgetLeitura.numero(min) + " min";
                break;
            }
            case "carga": {
                Double load = WidgetLeitura.valor(imp, "load", dia);
                valor = WidgetLeitura.numero(load);
                apoio = load == null ? c.getString(R.string.widget_sem_dados) : c.getString(R.string.widget_pontos);
                break;
            }
            case "weight": {
                Double peso = ultimo(imp, "weight", dia);
                valor = WidgetLeitura.numero(peso);
                apoio = peso == null ? c.getString(R.string.widget_sem_dados) : "kg";
                break;
            }
            case "stress": {
                Double st = WidgetLeitura.valor(imp, "stress", dia);
                valor = WidgetLeitura.numero(st);
                apoio = st == null ? c.getString(R.string.widget_sem_dados) : c.getString(R.string.widget_de_100);
                break;
            }
            case "hr": {
                Double hr = WidgetLeitura.valor(imp, "hr", dia);
                valor = WidgetLeitura.numero(hr);
                apoio = hr == null ? c.getString(R.string.widget_sem_dados) : "bpm";
                break;
            }
            case "spo2": {
                Double o = ultimo(imp, "spo2", dia);
                valor = WidgetLeitura.numero(o);
                apoio = o == null ? c.getString(R.string.widget_sem_dados) : "%";
                break;
            }
            case "exame": {
                valor = "–";
                apoio = c.getString(R.string.widget_exames);
                break;
            }
            case "passos": {
                Double steps = WidgetLeitura.valor(imp, "steps", dia);
                valor = WidgetLeitura.numero(steps);
                apoio = steps == null ? c.getString(R.string.widget_sem_dados) : c.getString(R.string.widget_passos);
                break;
            }
            case "agua": {
                int ml = WidgetLeitura.agua(estado, dia);
                int meta = WidgetLeitura.metaAgua(estado);
                valor = String.valueOf(ml);
                apoio = ml + " / " + meta + " ml";
                break;
            }
            case "km": {
                Double km = WidgetLeitura.valor(imp, "km", dia);
                valor = WidgetLeitura.numero(km);
                apoio = km == null ? c.getString(R.string.widget_sem_dados) : "km";
                break;
            }
            case "kcal": {
                Double kcal = WidgetLeitura.valor(imp, "kcal", dia);
                valor = WidgetLeitura.numero(kcal);
                apoio = kcal == null ? c.getString(R.string.widget_sem_dados) : "kcal";
                break;
            }
            case "min": {
                Double min = WidgetLeitura.valor(imp, "min", dia);
                valor = WidgetLeitura.numero(min);
                apoio = min == null ? c.getString(R.string.widget_sem_dados) : "min";
                break;
            }
            case "rep": {
                Double rest = WidgetLeitura.valor(imp, "rest", dia);
                if (rest == null) rest = WidgetLeitura.valor(imp, "hr", dia);
                valor = WidgetLeitura.numero(rest);
                apoio = rest == null ? c.getString(R.string.widget_sem_dados) : "bpm";
                break;
            }
            case "energy": {
                Double e = WidgetLeitura.valor(imp, "energy", dia);
                valor = WidgetLeitura.numero(e);
                apoio = e == null ? c.getString(R.string.widget_energia_app) : c.getString(R.string.widget_hoje);
                break;
            }
            case "pai": {
                valor = "–";
                apoio = c.getString(R.string.widget_pai_app);
                break;
            }
            case "regul": {
                valor = "–";
                apoio = c.getString(R.string.widget_regul_app);
                break;
            }
            case "seq": {
                valor = "–";
                apoio = c.getString(R.string.widget_seq_app);
                break;
            }
            default:
                break;
        }
        v.setTextViewText(R.id.titulo, titulo);
        v.setTextViewText(R.id.valor, valor);
        v.setTextViewText(R.id.apoio, apoio);
        Intent abre = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, tipo.hashCode() & 0xffff, abre, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.raiz, pi);
        return v;
    }

    private static Double ultimo(JSONObject imp, String chave, String dia) {
        JSONObject grupo = imp.optJSONObject(chave);
        if (grupo == null) return null;
        String melhor = null;
        java.util.Iterator<String> it = grupo.keys();
        while (it.hasNext()) {
            String d = it.next();
            if (d.compareTo(dia) <= 0 && (melhor == null || d.compareTo(melhor) > 0)) melhor = d;
        }
        return melhor == null ? null : WidgetLeitura.valor(imp, chave, melhor);
    }

    private static int tituloDe(String tipo) {
        switch (tipo) {
            case "sono": return R.string.widget_nome_sono;
            case "pai": return R.string.widget_nome_pai;
            case "ativ": return R.string.widget_atividade;
            case "fc": return R.string.widget_nome_fc;
            case "treino": return R.string.widget_nome_treino;
            case "carga": return R.string.widget_nome_carga;
            case "weight": return R.string.widget_nome_peso;
            case "stress": return R.string.widget_nome_estresse;
            case "hr": return R.string.widget_nome_hr;
            case "spo2": return R.string.widget_nome_spo2;
            case "exame": return R.string.widget_nome_exame;
            case "passos": return R.string.widget_nome_passos;
            case "agua": return R.string.widget_nome_agua;
            case "km": return R.string.widget_nome_km;
            case "kcal": return R.string.widget_nome_kcal;
            case "min": return R.string.widget_nome_min;
            case "rep": return R.string.widget_nome_rep;
            case "regul": return R.string.widget_nome_regul;
            case "seq": return R.string.widget_nome_seq;
            default: return R.string.widget_nome_energia;
        }
    }
}

package com.meuritmo.app;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;

/** Lê os mesmos arquivos da versão nativa, para os widgets da tela inicial e da tela de bloqueio. */
public final class WidgetLeitura {
    private WidgetLeitura() {}

    static String hoje() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static JSONObject objeto(Context c, String chave) {
        File arq = new File(new File(c.getFilesDir(), "dados"), chave + ".json");
        if (!arq.isFile()) return new JSONObject();
        try (FileInputStream in = new FileInputStream(arq)) {
            return new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static Double valor(JSONObject imp, String chave, String dia) {
        JSONObject grupo = imp.optJSONObject(chave);
        if (grupo == null || !grupo.has(dia) || grupo.isNull(dia)) return null;
        double v = grupo.optDouble(dia, Double.NaN);
        return Double.isNaN(v) ? null : v;
    }

    static int inteiro(Double v) {
        return v == null ? 0 : Math.max(0, (int) Math.round(v));
    }

    static boolean tem(Double v) {
        return v != null;
    }

    static int meta(JSONObject estado, String chave, int padrao) {
        JSONObject goal = estado.optJSONObject("goal");
        if (goal == null) return padrao;
        return Math.max(1, goal.optInt(chave, padrao));
    }

    static int agua(JSONObject estado, String dia) {
        JSONObject agua = estado.optJSONObject("agua");
        if (agua == null) return 0;
        JSONObject d = agua.optJSONObject("d");
        return d == null ? 0 : Math.max(0, d.optInt(dia, 0));
    }

    static int metaAgua(JSONObject estado) {
        JSONObject agua = estado.optJSONObject("agua");
        return agua == null ? 2000 : Math.max(100, agua.optInt("meta", 2000));
    }

    static String numero(Double v) {
        if (v == null) return "–";
        if (Math.abs(v - Math.round(v)) < 0.05) return String.valueOf(Math.round(v));
        return String.format(Locale.getDefault(), "%.1f", v);
    }

    static String horas(Double v) {
        if (v == null) return "–";
        int min = (int) Math.round(v * 60);
        return (min / 60) + "h " + String.format(Locale.US, "%02d", min % 60);
    }

    public static void atualizarTudo(Context c) {
        puxarAtividade(c);
        AtividadeWidget.publicar(c);
        BloqueioWidget.publicar(c);
        CasaWidget.publicar(c);
    }

    static void puxarAtividade(Context c) {
        JSONObject imp = objeto(c, "imp");
        JSONObject estado = objeto(c, "estado");
        String dia = hoje();
        Double steps = valor(imp, "steps", dia);
        Double min = valor(imp, "min", dia);
        Double kcal = valor(imp, "kcal", dia);
        AtividadeWidget.gravar(
                c,
                inteiro(steps), inteiro(min), inteiro(kcal),
                meta(estado, "steps", 8000), meta(estado, "min", 90), meta(estado, "kcal", 500)
        );
    }
}

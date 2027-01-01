package com.meuritmo.app;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Guarda o último erro fatal para a tela de erro mostrar na próxima abertura. */
public final class RegistroErro {
    private static final String ARQUIVO = "ultimo-erro.txt";

    private RegistroErro() {}

    public static void instalar(Context context) {
        Context app = context.getApplicationContext();
        Thread.UncaughtExceptionHandler anterior = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, erro) -> {
            try { gravar(app, thread, erro); } catch (Throwable ignored) {}
            if (anterior != null) anterior.uncaughtException(thread, erro);
            else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    public static String ler(Context context) {
        File arq = new File(context.getFilesDir(), ARQUIVO);
        if (!arq.isFile()) return "";
        try (FileInputStream in = new FileInputStream(arq)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public static void limpar(Context context) {
        File arq = new File(context.getFilesDir(), ARQUIVO);
        if (arq.exists()) arq.delete();
    }

    private static void gravar(Context context, Thread thread, Throwable erro) {
        StringWriter sw = new StringWriter();
        erro.printStackTrace(new PrintWriter(sw));
        String texto = "Quando: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                + "\nAparelho: " + Build.MANUFACTURER + " " + Build.MODEL
                + "\nAndroid: " + Build.VERSION.RELEASE
                + "\nLinha: " + thread.getName()
                + "\n\n" + sw;
        Log.e("MeuRitmo", texto);
        try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), ARQUIVO))) {
            out.write(texto.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }
}

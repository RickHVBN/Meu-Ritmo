package com.meuritmo.app;

import android.content.Context;
import android.webkit.JavascriptInterface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Guarda os registros grandes em arquivo, fora do limite do armazenamento da tela. */
public final class DadosDisco {
    private final File pasta;
    private String aberto;
    private StringBuilder texto;

    public DadosDisco(Context context) {
        pasta = new File(context.getFilesDir(), "dados");
        if (!pasta.exists()) pasta.mkdirs();
    }

    @JavascriptInterface
    public int tamanho(String chave) {
        File arq = arquivo(chave);
        if (arq == null || !arq.isFile()) return -1;
        String texto = lerTexto(arq);
        return texto == null ? -1 : texto.length();
    }

    @JavascriptInterface
    public String trecho(String chave, int inicio, int n) {
        File arq = arquivo(chave);
        if (arq == null || !arq.isFile() || inicio < 0 || n <= 0) return "";
        String texto = lerTexto(arq);
        if (texto == null || inicio >= texto.length()) return "";
        return texto.substring(inicio, Math.min(texto.length(), inicio + n));
    }

    @JavascriptInterface
    public void inicio(String chave) {
        String nome = limpo(chave);
        if (nome == null) return;
        aberto = nome;
        texto = new StringBuilder();
    }

    @JavascriptInterface
    public void parte(String trecho) {
        if (trecho == null || texto == null) return;
        texto.append(trecho);
    }

    @JavascriptInterface
    public boolean fim() {
        if (aberto == null || texto == null) return false;
        String nome = aberto;
        String conteudo = texto.toString();
        aberto = null;
        texto = null;
        File destino = new File(pasta, nome + ".json");
        File temporario = new File(pasta, nome + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temporario)) {
            out.write(conteudo.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            temporario.delete();
            return false;
        }
        if (destino.exists() && !destino.delete()) {
            temporario.delete();
            return false;
        }
        return temporario.renameTo(destino);
    }

    private File arquivo(String chave) {
        String nome = limpo(chave);
        return nome == null ? null : new File(pasta, nome + ".json");
    }

    private static String limpo(String chave) {
        if (chave == null || !chave.matches("[A-Za-z0-9_-]{1,40}")) return null;
        return chave;
    }

    private static String lerTexto(File arq) {
        try (FileInputStream in = new FileInputStream(arq)) {
            byte[] bytes = in.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }
}

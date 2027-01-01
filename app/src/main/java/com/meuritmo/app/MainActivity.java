package com.meuritmo.app;

import android.app.AlarmManager;
import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import org.json.JSONObject;
import org.woheller69.freeDroidWarn.FreeDroidWarn;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Set;
import java.lang.ref.WeakReference;

public class MainActivity extends ComponentActivity {
    private static WeakReference<MainActivity> viva;
    private WebView web;
    private WebViewAssetLoader assets;
    private ValueCallback<Uri[]> arquivo;
    private boolean escolhaImagem;
    private String[] fotoPartes = new String[0];
    private StringBuilder copia;
    private String nomeCopia = "meu-ritmo-backup.json";
    private String tipoCopia = "application/json";
    private SaudeConnect saude;
    private DadosDisco dados;
    private volatile String leituraJson = "";
    private volatile String parcialJson = "";
    private String pedido;
    private boolean carregada;
    private final ActivityResultLauncher<Set<String>> pedirSaude = registerForActivityResult(SaudeConnect.contrato(), ok -> avisarSaude("hcDepoisPermissao"));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FreeDroidWarn.showWarningOnUpgrade(this, BuildConfig.VERSION_CODE);
        viva = new WeakReference<>(this);
        web = new WebView(this);
        int fundo = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES ? Color.parseColor("#141218") : Color.parseColor("#fef7ff");
        web.setBackgroundColor(fundo);
        web.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        if (Build.VERSION.SDK_INT >= 33) {
            s.setAlgorithmicDarkeningAllowed(false);
        }
        web.addJavascriptInterface(new Ponte(), "AndroidCopia");
        web.addJavascriptInterface(new Foto(), "AndroidFoto");
        web.addJavascriptInterface(new Saude(), "AndroidSaude");
        web.addJavascriptInterface(new Notif(), "AndroidNotif");
        web.addJavascriptInterface(new Widget(), "AndroidWidget");
        web.addJavascriptInterface(new App(), "AndroidApp");
        dados = new DadosDisco(this);
        web.addJavascriptInterface(dados, "AndroidDados");
        web.addJavascriptInterface(new Erro(), "AndroidErro");
        web.setSaveEnabled(false);
        saude = new SaudeConnect(this);
        saude.definirAndamento(msg -> {
            if (web == null || msg == null) return;
            String js = "window.hcProgresso&&window.hcProgresso(" + JSONObject.quote(msg) + ")";
            web.post(() -> web.evaluateJavascript(js, null));
        });
        saude.definirParcial(json -> {
            parcialJson = json == null ? "{}" : json;
            if (web != null) web.post(() -> {
                try { web.evaluateJavascript("window.hcParcialArquivo&&window.hcParcialArquivo()", null); }
                catch (Throwable ignored) {}
            });
            return kotlin.Unit.INSTANCE;
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (arquivo != null) arquivo.onReceiveValue(null);
                arquivo = cb;
                escolhaImagem = false;
                String[] tipos = params.getAcceptTypes();
                if (tipos != null) for (String t : tipos) if (t != null && t.toLowerCase().contains("image")) escolhaImagem = true;
                try {
                    Intent pedido = params.createIntent();
                    pedido.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(pedido, 41);
                } catch (ActivityNotFoundException e) {
                    arquivo = null;
                    cb.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "Não achei um app para escolher o arquivo.", Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            }
        });
        assets = new WebViewAssetLoader.Builder().addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(PONTE, null);
                carregada = true;
                irParaPedido();
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assets.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                String esquema = u.getScheme();
                if (esquema == null || esquema.equals("file") || esquema.equals("data") || esquema.equals("blob") || esquema.equals("about"))
                    return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (ActivityNotFoundException ignored) {}
                return true;
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (web == view) {
                    setContentView(new android.view.View(MainActivity.this));
                    web.destroy();
                    web = null;
                    if (!isFinishing()) recreate();
                }
                return true;
            }
        });
        setContentView(web);
        web.clearCache(true);
        Lembretes.canais(this);
        Lembretes.aplicar(this);
        pedirPermissoes();
        pedirAlarmeExato();
        pedirTela(getIntent());
        String url = "https://appassets.androidplatform.net/assets/www/index.html?v=1105037";
        if (savedInstanceState == null) url += "&abre=1";
        web.loadUrl(url);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        pedirTela(intent);
    }

    /** A versão nativa abre aqui o que ainda não tem tela própria. */
    private void pedirTela(Intent intent) {
        String tela = intent == null ? null : intent.getStringExtra("abrir");
        if (tela != null && tela.matches("broto|dados|aparencia|armaz|versao|exam")) pedido = tela;
        if (intent != null) intent.removeExtra("abrir");
    }

    private void irParaPedido() {
        if (web == null || pedido == null) return;
        String alvo = "broto".equals(pedido) || "exam".equals(pedido)
                ? "tab='" + pedido + "';cfs=null" : "tab='cfg';cfs='" + pedido + "'";
        pedido = null;
        web.postDelayed(() -> {
            if (web != null) web.evaluateJavascript("try{key=null;wk=null;" + alvo + ";render();scrollTo(0,0)}catch(e){}", null);
        }, 300);
    }

    /** Recarrega se a versão nativa gravou ajustes; só depois abre a tela pedida. */
    private void receberDaNativa() {
        if (web == null || !carregada) return;
        web.evaluateJavascript("!!(window.lerNativo&&window.lerNativo())", recarregou -> {
            if ("true".equals(recarregou)) carregada = false;
            else irParaPedido();
        });
    }

    static void avisarAgua() {
        MainActivity a = viva == null ? null : viva.get();
        if (a == null || a.web == null) return;
        a.web.post(() -> {
            if (a.web != null) a.web.evaluateJavascript("window.puxaAgua&&window.puxaAgua()", null);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        acordarTela();
        Lembretes.sincronizar(this);
        WidgetLeitura.atualizarTudo(this);
        receberDaNativa();
        avisarSaude("hcAtualizar");
        avisarSaude("notifSincronizar");
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) acordarTela();
    }

    private void acordarTela() {
        if (web == null) return;
        web.onResume();
        web.resumeTimers();
        web.setVisibility(android.view.View.VISIBLE);
        web.invalidate();
        web.evaluateJavascript("window.dispatchEvent(new Event('resize'))", null);
    }

    @Override
    protected void onPause() {
        // Não pausa o WebView: em alguns aparelhos a superfície some e fica só o fundo roxo até o toque.
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (viva != null && viva.get() == this) viva = null;
        if (web != null) {
            setContentView(new android.view.View(this));
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private void avisarSaude(String fn) {
        if (web != null) web.post(() -> web.evaluateJavascript("window." + fn + "&&window." + fn + "()", null));
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 41 || arquivo == null) return;
        Uri[] res = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
        if (escolhaImagem && res != null) for (int i = 0; i < res.length; i++) res[i] = jpeg(res[i]);
        arquivo.onReceiveValue(res);
        arquivo = null;
    }

    private void pedirAlarmeExato() {
        if (Build.VERSION.SDK_INT < 31) return;
        AlarmManager alarme = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (alarme == null || alarme.canScheduleExactAlarms()) return;
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .setData(Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {}
    }

    private void pedirPermissoes() {
        ArrayList<String> falta = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                falta.add(Manifest.permission.POST_NOTIFICATIONS);
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED)
                falta.add(Manifest.permission.READ_MEDIA_IMAGES);
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED)
                falta.add(Manifest.permission.READ_MEDIA_VIDEO);
            if (Build.VERSION.SDK_INT >= 34 && checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) != PackageManager.PERMISSION_GRANTED)
                falta.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
        } else if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            falta.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (!falta.isEmpty()) requestPermissions(falta.toArray(new String[0]), 33);
    }

    private Uri jpeg(Uri origem) {
        Bitmap bruto;
        try (InputStream in = getContentResolver().openInputStream(origem)) {
            if (in == null) return origem;
            bruto = BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return origem;
        }
        if (bruto == null) return origem;
        Bitmap foto = limitar(girar(bruto, origem), 1600);
        try {
            ByteArrayOutputStream mem = new ByteArrayOutputStream();
            if (!foto.compress(Bitmap.CompressFormat.JPEG, 90, mem)) return origem;
            byte[] bytes = mem.toByteArray();
            String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
            int passo = 180000, n = Math.max(1, (b64.length() + passo - 1) / passo);
            fotoPartes = new String[n];
            for (int i = 0; i < n; i++) fotoPartes[i] = b64.substring(i * passo, Math.min(b64.length(), (i + 1) * passo));
            File f = new File(getCacheDir(), "foto.jpg");
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(bytes); }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".arquivos", f);
            grantUriPermission(getPackageName(), uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= 26 && WebView.getCurrentWebViewPackage() != null)
                grantUriPermission(WebView.getCurrentWebViewPackage().packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return uri;
        } catch (Exception e) {
            return origem;
        } finally {
            if (!foto.isRecycled()) foto.recycle();
        }
    }

    private Bitmap girar(Bitmap b, Uri origem) {
        try (InputStream in = getContentResolver().openInputStream(origem)) {
            if (in == null) return b;
            int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int g = o == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
            if (g == 0) return b;
            Matrix m = new Matrix();
            m.postRotate(g);
            Bitmap n = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (n != b) b.recycle();
            return n;
        } catch (Exception e) {
            return b;
        }
    }

    private Bitmap limitar(Bitmap b, int max) {
        int w = b.getWidth(), h = b.getHeight();
        if (w <= max && h <= max) return b;
        float s = max / (float) Math.max(w, h);
        Bitmap n = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), true);
        if (n != b) b.recycle();
        return n;
    }

    private final class Erro {
        @JavascriptInterface public String ultimo() {
            return RegistroErro.ler(MainActivity.this);
        }
        @JavascriptInterface public void limpar() {
            RegistroErro.limpar(MainActivity.this);
        }
    }

    private final class App {
        @JavascriptInterface public void fechar() {
            runOnUiThread(() -> finishAndRemoveTask());
        }
    }

    private final class Saude {
        @JavascriptInterface public String estado() {
            try { return saude.estadoBloqueante(); }
            catch (Exception e) { return "{\"disponivel\":\"nao\",\"permissoes\":[],\"erro\":\"Não consegui consultar a Conexão Saúde.\"}"; }
        }

        @JavascriptInterface public void pedir() {
            runOnUiThread(() -> {
                try { pedirSaude.launch(SaudeConnect.permissoes(MainActivity.this)); }
                catch (Exception e) {
                    try { pedirSaude.launch(SaudeConnect.SO_DADOS); }
                    catch (Exception e2) { Toast.makeText(MainActivity.this, "Não consegui abrir as permissões da Conexão Saúde.", Toast.LENGTH_LONG).show(); }
                }
            });
        }

        @JavascriptInterface public void gerir() { runOnUiThread(() -> saude.abrirAjustes()); }

        @JavascriptInterface public void ler() {
            new Thread(() -> {
                String json;
                try { json = saude.lerBloqueante(); }
                catch (Throwable e) { json = "{\"erro\":\"Não consegui ler a Conexão Saúde.\"}"; }
                leituraJson = json == null ? "{\"erro\":\"Não consegui ler a Conexão Saúde.\"}" : json;
                if (web == null) return;
                web.post(() -> {
                    try { web.evaluateJavascript("window.hcReceberArquivo&&window.hcReceberArquivo()", null); }
                    catch (Throwable ignored) {}
                });
            }).start();
        }

        @JavascriptInterface public int tamanhoLeitura() {
            return leituraJson.length();
        }

        @JavascriptInterface public String trechoLeitura(int inicio, int n) {
            String texto = leituraJson;
            if (texto == null || inicio < 0 || n <= 0 || inicio >= texto.length()) return "";
            return texto.substring(inicio, Math.min(texto.length(), inicio + n));
        }

        @JavascriptInterface public int tamanhoParcial() {
            return parcialJson.length();
        }

        @JavascriptInterface public String trechoParcial(int inicio, int n) {
            String texto = parcialJson;
            if (texto == null || inicio < 0 || n <= 0 || inicio >= texto.length()) return "";
            return texto.substring(inicio, Math.min(texto.length(), inicio + n));
        }
    }

    private final class Notif {
        @JavascriptInterface public void salvar(String json) {
            Lembretes.salvarDoApp(MainActivity.this, json);
        }

        @JavascriptInterface public void definirAgua(String dia, int ml, int meta, int rev) {
            android.content.SharedPreferences p = Lembretes.prefs(MainActivity.this);
            if (rev < p.getInt("aguaRev", 0)) return;
            p.edit().putString("aguaDia", dia == null ? "" : dia).putInt("aguaMl", Math.max(0, ml)).putInt("aguaMeta", Math.max(100, meta)).putInt("aguaRev", Math.max(0, rev)).apply();
            Lembretes.aguaAoVivo(MainActivity.this);
        }

        @JavascriptInterface public String estado() {
            return Lembretes.estado(MainActivity.this);
        }

        @JavascriptInterface public String agua() {
            android.content.SharedPreferences p = Lembretes.prefs(MainActivity.this);
            return "{\"dia\":" + JSONObject.quote(Lembretes.hoje())
                    + ",\"ml\":" + Lembretes.deHoje(p)
                    + ",\"meta\":" + p.getInt("aguaMeta", 2000)
                    + ",\"rev\":" + p.getInt("aguaRev", 0) + "}";
        }

        @JavascriptInterface public void ajustes() {
            runOnUiThread(() -> abrirAjustes());
        }

        @JavascriptInterface public void vivo() {
            runOnUiThread(() -> abrirAoVivo());
        }
    }

    private final class Widget {
        @JavascriptInterface public void hoje(int steps, int min, int kcal, int gSteps, int gMin, int gKcal) {
            AtividadeWidget.gravar(MainActivity.this, steps, min, kcal, gSteps, gMin, gKcal);
        }
    }

    private void abrirAjustes() {
        Intent i = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
        try { startActivity(i); }
        catch (Exception e) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception ignored) {}
        }
    }

    private void abrirAoVivo() {
        String pkg = getPackageName();
        Intent[] lista = new Intent[] {
                new Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg),
                new Intent().setComponent(new android.content.ComponentName("com.android.settings", "com.samsung.android.settings.notification.live.LiveNotificationActivity")),
                new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg)
        };
        for (Intent i : lista) {
            try { startActivity(i); return; }
            catch (Exception ignored) {}
        }
    }

    private final class Foto {
        @JavascriptInterface public int partes() { return fotoPartes.length; }
        @JavascriptInterface public String parte(int i) { return i >= 0 && i < fotoPartes.length ? fotoPartes[i] : ""; }
    }

    private final class Ponte {
        @JavascriptInterface
        public void inicio(String nome, String tipo, int tamanho) {
            copia = new StringBuilder(Math.max(tamanho, 16));
            nomeCopia = limpo(nome);
            tipoCopia = tipo == null || tipo.isEmpty() ? "application/octet-stream" : tipo;
        }

        @JavascriptInterface
        public void parte(String trecho) {
            if (copia != null && trecho != null) copia.append(trecho);
        }

        @JavascriptInterface
        public void fim() {
            final String dados = copia == null ? "" : copia.toString();
            copia = null;
            runOnUiThread(() -> guardar(dados));
        }
    }

    private void guardar(String base64) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            File pasta = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (pasta != null && !pasta.exists()) pasta.mkdirs();
            File arq = new File(pasta, nomeCopia);
            try (FileOutputStream out = new FileOutputStream(arq)) {
                out.write(bytes);
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".arquivos", arq);
            Intent enviar = new Intent(Intent.ACTION_SEND);
            enviar.setType(tipoCopia);
            enviar.putExtra(Intent.EXTRA_STREAM, uri);
            enviar.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(enviar, "Salvar cópia"));
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui preparar a cópia.", Toast.LENGTH_LONG).show();
        }
    }

    private static String limpo(String nome) {
        if (nome == null || nome.isEmpty()) return "meu-ritmo-backup.json";
        String n = nome.replace('\\', '/');
        int barra = n.lastIndexOf('/');
        if (barra >= 0) n = n.substring(barra + 1);
        n = n.replaceAll("[^\\p{L}\\p{N}._ -]", "").trim();
        return n.isEmpty() ? "meu-ritmo-backup.json" : n;
    }

    private static final String PONTE = "(function(){if(window.__copiaApk)return;window.__copiaApk=1;"
            + "function manda(a){var nome=a.getAttribute('download')||'arquivo';fetch(a.href).then(function(r){return r.blob()}).then(function(b){"
            + "var fr=new FileReader();fr.onload=function(){var s=String(fr.result),i=s.indexOf(','),d=s.slice(i+1),p=0,n=180000;"
            + "AndroidCopia.inicio(nome,b.type||'application/octet-stream',d.length);while(p<d.length){AndroidCopia.parte(d.slice(p,p+n));p+=n}AndroidCopia.fim()};"
            + "fr.readAsDataURL(b)}).catch(function(){})}"
            + "var click=HTMLAnchorElement.prototype.click;HTMLAnchorElement.prototype.click=function(){"
            + "var h=this.href||'',nome=this.getAttribute('download');"
            + "if(nome&&(h.indexOf('blob:')===0||h.indexOf('data:')===0)){manda(this);return}"
            + "return click.apply(this,arguments)};"
            + "document.addEventListener('click',function(e){var a=e.target&&e.target.closest&&e.target.closest('a[download]');"
            + "if(!a)return;var h=a.href||'';if(h.indexOf('blob:')!==0&&h.indexOf('data:')!==0)return;"
            + "e.preventDefault();e.stopPropagation();manda(a)},true)})();";
}

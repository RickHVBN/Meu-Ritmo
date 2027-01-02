package com.meuritmo.app.nativo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.meuritmo.app.BuildConfig
import com.meuritmo.app.Lembretes
import com.meuritmo.app.MainActivity
import com.meuritmo.app.SaudeConnect
import com.meuritmo.app.WidgetLeitura
import org.json.JSONArray
import org.json.JSONObject
import org.woheller69.freeDroidWarn.FreeDroidWarn
import java.time.LocalDate

class NativoActivity : ComponentActivity() {
    private lateinit var dados: DadosNativos
    private lateinit var pedirSaude: ActivityResultLauncher<Set<String>>
    private lateinit var criarCopia: ActivityResultLauncher<String>
    private lateinit var criarTexto: ActivityResultLauncher<String>
    private var textoParaSalvar = ""
    private lateinit var abrirCopia: ActivityResultLauncher<Array<String>>
    private lateinit var pedirAviso: ActivityResultLauncher<String>
    private lateinit var escolherArquivo: ActivityResultLauncher<Array<String>>
    private var aoPermitir: (() -> Unit)? = null
    private var aoEscolher: ((android.net.Uri?, String) -> Unit)? = null
    private var depoisDoBackup: (() -> Unit)? = null
    private var aviso by mutableStateOf("")
    private var versaoDosDados by mutableIntStateOf(0)
    private var pausado by mutableStateOf(false)
    private var lendo = false
    private var lendoSaude by mutableStateOf(false)
    private var jaLeuAoAbrir = false

    private val sistema = object : Sistema {
        override fun lerSaude() = pedirLeitura()
        override fun gerirSaude() = SaudeConnect(this@NativoActivity).abrirAjustes()

        override fun estadoDaSaude(resposta: (JSONObject) -> Unit) {
            Thread {
                val estado = try { JSONObject(SaudeConnect(this@NativoActivity).estadoBloqueante()) } catch (_: Throwable) { JSONObject() }
                runOnUiThread { resposta(estado) }
            }.start()
        }

        override fun abrirNoApp(tela: String) {
            startActivity(Intent(this@NativoActivity, MainActivity::class.java).putExtra("abrir", tela))
        }

        override fun lembretes(): JSONObject = try { JSONObject(Lembretes.estadoDoApp(this@NativoActivity)) } catch (_: Exception) { JSONObject() }

        override fun salvarLembretes(ajustes: JSONObject) {
            val liga = listOf("bebidas", "atencao", "backup", "ciclo", "remedios", "consultas").any { ajustes.optBoolean(it) }
            if (liga && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                pedirAviso.launch(Manifest.permission.POST_NOTIFICATIONS)
            Lembretes.salvarDoApp(this@NativoActivity, ajustes.toString())
        }

        override fun categoriasDeNotificacao() {
            abrirPrimeira(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        }

        override fun notificacoesAoVivo() {
            abrirPrimeira(
                Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }

        override fun baixarBackup() = criarCopia.launch("meu-ritmo-backup.json")
        override fun baixarTexto(nome: String, texto: String) {
            textoParaSalvar = texto
            criarTexto.launch(nome)
        }
        override fun restaurarBackup() = abrirCopia.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
        override fun mudarIdioma(codigo: String) = Idioma.definir(this@NativoActivity, codigo)
        override fun tamanhoDosArquivos() = dados.tamanho()
        override fun escolherArquivo(tipos: Array<String>, resposta: (android.net.Uri?, String) -> Unit) {
            aoEscolher = resposta
            escolherArquivo.launch(tipos)
        }
        override fun fecharApp() = finishAffinity()
        override fun pedirBackupEDepois(depois: () -> Unit) {
            depoisDoBackup = depois
            criarCopia.launch("meu-ritmo-backup.json")
        }
    }

    private fun abrirPrimeira(vararg opcoes: Intent) {
        for (i in opcoes) {
            try {
                startActivity(i)
                return
            } catch (_: Exception) {}
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FreeDroidWarn.showWarningOnUpgrade(this, BuildConfig.VERSION_CODE)
        Idioma.iniciar(this)
        dados = DadosNativos(this)
        dados.mudarEstado { estado ->
            if (estado.optBoolean("w105")) return@mudarEstado
            val atuais = estado.optJSONArray("widgets")
            val lista = JSONArray()
            val vistos = mutableSetOf<String>()
            if (atuais != null) for (i in 0 until atuais.length()) {
                val item = atuais.optJSONArray(i) ?: continue
                lista.put(item)
                vistos.add(item.optString(0))
            } else widgetsPadrao.forEach { (id, tamanho) ->
                lista.put(JSONArray().put(id).put(tamanho))
                vistos.add(id)
            }
            listOf("hc-sinais", "hc-corpo", "hc-mov", "hc-nutri", "hc-mente", "hc-ciclo").forEach { id ->
                if (id !in vistos) lista.put(JSONArray().put(id).put("s"))
            }
            if (lista.length() > 0) estado.put("widgets", lista)
            estado.put("w105", true)
        }
        Lembretes.canais(this)
        Lembretes.aplicar(this)
        WidgetLeitura.atualizarTudo(this)
        pedirSaude = registerForActivityResult(SaudeConnect.contrato()) {
            aoPermitir?.invoke()
            aoPermitir = null
        }
        pedirAviso = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
        escolherArquivo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { origem ->
            val nome = origem?.let { uri ->
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.orEmpty()
            aoEscolher?.invoke(origem, nome)
            aoEscolher = null
        }
        criarCopia = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { destino ->
            if (destino == null) {
                depoisDoBackup = null
                return@registerForActivityResult
            }
            Thread {
                val ok = try {
                    contentResolver.openOutputStream(destino)?.use { it.write(dados.backup().toByteArray()) } != null
                } catch (_: Exception) { false }
                runOnUiThread {
                    avisarCurto(t(if (ok) "Cópia salva." else "Não foi possível salvar a cópia."))
                    val seguir = depoisDoBackup
                    depoisDoBackup = null
                    if (ok) seguir?.invoke()
                }
            }.start()
        }
        criarTexto = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { destino ->
            if (destino == null) return@registerForActivityResult
            val texto = textoParaSalvar
            textoParaSalvar = ""
            Thread {
                val ok = try {
                    contentResolver.openOutputStream(destino)?.use { it.write(texto.toByteArray()) } != null
                } catch (_: Exception) { false }
                runOnUiThread { avisarCurto(t(if (ok) "Registro salvo." else "Não foi possível salvar o registro.")) }
            }.start()
        }
        abrirCopia = registerForActivityResult(ActivityResultContracts.OpenDocument()) { origem ->
            if (origem != null) Thread {
                val ok = try {
                    val texto = contentResolver.openInputStream(origem)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    texto != null && dados.restaurar(texto)
                } catch (_: Exception) { false }
                runOnUiThread {
                    if (ok) {
                        dados.estado().optJSONObject("lembretes")?.let { Lembretes.salvarDoApp(this, it.toString()) }
                        versaoDosDados++
                        avisarCurto(t("Cópia restaurada."))
                    } else avisarCurto(t("Esse arquivo não é um backup do app."))
                }
            }.start()
        }
        setContent {
            TelaNativa(
                dados = dados,
                versao = versaoDosDados,
                aviso = aviso,
                pausado = pausado,
                sistema = sistema,
                aoAtualizar = { versaoDosDados++ },
                somarAgua = { ml -> somarAgua(ml) },
                barras = { escuro, fundo -> pintarBarras(escuro, fundo) },
                lendoSaude = lendoSaude
            )
        }
    }

    private fun somarAgua(ml: Int) {
        val hoje = LocalDate.now().toString()
        val (total, meta) = dados.somarAgua(hoje, ml, Lembretes.aguaDeHojeDoApp(this))
        Lembretes.aguaDoApp(this, hoje, total, meta)
        versaoDosDados++
    }

    private fun pintarBarras(escuro: Boolean, fundo: Int) {
        window.statusBarColor = fundo
        window.navigationBarColor = fundo
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !escuro
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !escuro
    }

    private fun avisarCurto(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_SHORT).show()

    override fun onResume() {
        super.onResume()
        pausado = false
        versaoDosDados++
        Lembretes.aplicar(this)
        WidgetLeitura.atualizarTudo(this)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!Preferencias(dados.estado()).borraFora)
        if (!jaLeuAoAbrir) {
            jaLeuAoAbrir = true
            if (dados.estado().optJSONObject("hc")?.optBoolean("ligado") == true) pedirLeitura()
        }
    }

    override fun onPause() {
        pausado = true
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!Preferencias(dados.estado()).borraFora)
        super.onPause()
    }

    private fun pedirLeitura() {
        if (lendo) return
        Thread {
            val estado = try { JSONObject(SaudeConnect(this).estadoBloqueante()) } catch (_: Exception) { JSONObject() }
            if (estado.optString("disponivel") != "sim") {
                runOnUiThread { aviso = t("A Conexão Saúde não está disponível neste aparelho.") }
                return@Thread
            }
            val concedidas = mutableSetOf<String>()
            val lista = estado.optJSONArray("permissoes") ?: JSONArray()
            for (i in 0 until lista.length()) concedidas.add(lista.optString(i))
            val falta = SaudeConnect.permissoes(this).any { it !in concedidas }
            runOnUiThread {
                if (falta) {
                    aoPermitir = { iniciarLeitura() }
                    try { pedirSaude.launch(SaudeConnect.permissoes(this)) }
                    catch (_: Exception) {
                        try { pedirSaude.launch(SaudeConnect.SO_DADOS) }
                        catch (_: Exception) { aviso = t("Não consegui abrir as permissões da Conexão Saúde.") }
                    }
                } else iniciarLeitura()
            }
        }.start()
    }

    private fun iniciarLeitura() {
        if (lendo) return
        lendo = true
        lendoSaude = true
        aviso = t("Procurando o início do histórico…")
        Thread {
            val saude = SaudeConnect(this)
            saude.definirAndamento { msg -> runOnUiThread { aviso = traduzirAndamento(msg) } }
            saude.definirParcial { json ->
                val resultado = dados.aplicarLeitura(json)
                runOnUiThread {
                    aviso = resultado
                    versaoDosDados++
                }
            }
            val json = try { saude.lerBloqueante() } catch (_: Throwable) {
                "{\"erro\":\"Não consegui ler a Conexão Saúde.\"}"
            }
            val resultado = dados.aplicarLeitura(json)
            runOnUiThread {
                lendo = false
                lendoSaude = false
                aviso = resultado
                versaoDosDados++
            }
        }.start()
    }
}

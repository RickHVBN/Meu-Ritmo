package com.meuritmo.app.nativo

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.meuritmo.app.BuildConfig
import com.meuritmo.app.SaudeConnect
import org.json.JSONArray
import org.json.JSONObject
import org.woheller69.freeDroidWarn.FreeDroidWarn
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class NativoActivity : ComponentActivity() {
    private lateinit var dados: DadosNativos
    private lateinit var pedirSaude: ActivityResultLauncher<Set<String>>
    private var aoPermitir: (() -> Unit)? = null
    private var recarregar: (() -> Unit)? = null
    private var progresso: ((String) -> Unit)? = null
    private var lendo = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FreeDroidWarn.showWarningOnUpgrade(this, BuildConfig.VERSION_CODE)
        val escuro = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val fundo = if (escuro) 0xFF141218.toInt() else 0xFFFEF7FF.toInt()
        window.statusBarColor = fundo
        window.navigationBarColor = fundo
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !escuro
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !escuro
        dados = DadosNativos(this)
        pedirSaude = registerForActivityResult(SaudeConnect.contrato()) {
            aoPermitir?.invoke()
            aoPermitir = null
        }
        setContent {
            TelaNativa(
                dados = dados,
                escuro = isSystemInDarkTheme(),
                ligar = { recarrega, aviso ->
                    recarregar = recarrega
                    progresso = aviso
                },
                ler = { pedirLeitura() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        recarregar?.invoke()
    }

    private fun pedirLeitura() {
        if (lendo) return
        Thread {
            val estado = try { JSONObject(SaudeConnect(this).estadoBloqueante()) } catch (_: Exception) { JSONObject() }
            if (estado.optString("disponivel") != "sim") {
                runOnUiThread { progresso?.invoke("A Conexão Saúde não está disponível neste aparelho.") }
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
                        catch (_: Exception) { progresso?.invoke("Não consegui abrir as permissões da Conexão Saúde.") }
                    }
                } else iniciarLeitura()
            }
        }.start()
    }

    private fun iniciarLeitura() {
        if (lendo) return
        lendo = true
        progresso?.invoke("Procurando o início do histórico…")
        Thread {
            val saude = SaudeConnect(this)
            saude.definirAndamento { msg -> runOnUiThread { progresso?.invoke(msg) } }
            saude.definirParcial { json ->
                val aviso = dados.aplicarLeitura(json)
                runOnUiThread {
                    progresso?.invoke(aviso)
                    recarregar?.invoke()
                }
            }
            val json = try { saude.lerBloqueante() } catch (_: Throwable) {
                "{\"erro\":\"Não consegui ler a Conexão Saúde.\"}"
            }
            val aviso = dados.aplicarLeitura(json)
            runOnUiThread {
                lendo = false
                progresso?.invoke(aviso)
                recarregar?.invoke()
            }
        }.start()
    }
}

private data class Cores(
    val fundo: Color,
    val cartao: Color,
    val texto: Color,
    val suave: Color,
    val linha: Color,
    val marca: Color,
    val sobreMarca: Color,
    val destaque: Color,
    val passos: Color,
    val sono: Color,
    val coracao: Color,
    val peso: Color
)

private val claras = Cores(
    fundo = Color(0xFFFEF7FF), cartao = Color(0xFFF3EDF7), texto = Color(0xFF1D1B20), suave = Color(0xFF49454F),
    linha = Color(0xFFCAC4D0), marca = Color(0xFF6750A4), sobreMarca = Color.White, destaque = Color(0xFFE6E0E9),
    passos = Color(0xFF1F9D63), sono = Color(0xFF6757D9), coracao = Color(0xFFE0475B), peso = Color(0xFF0E8FA3)
)

private val escuras = Cores(
    fundo = Color(0xFF141218), cartao = Color(0xFF211F26), texto = Color(0xFFE6E0E9), suave = Color(0xFFCAC4D0),
    linha = Color(0xFF49454F), marca = Color(0xFFD0BCFF), sobreMarca = Color(0xFF381E72), destaque = Color(0xFF36343B),
    passos = Color(0xFF3ECF8E), sono = Color(0xFF9B8CFF), coracao = Color(0xFFFF6B7D), peso = Color(0xFF35C3D8)
)

@Composable
private fun TelaNativa(dados: DadosNativos, escuro: Boolean, ligar: (() -> Unit, (String) -> Unit) -> Unit, ler: () -> Unit) {
    val cores = if (escuro) escuras else claras
    var aba by remember { mutableStateOf("home") }
    var area by remember { mutableStateOf<String?>(null) }
    var treinosAbertos by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }
    var imp by remember { mutableStateOf(dados.objeto("imp")) }
    var extra by remember { mutableStateOf(dados.objeto("extra")) }
    var estado by remember { mutableStateOf(dados.estado()) }
    var dia by remember { mutableStateOf(diaInicial(dados.objeto("imp"))) }
    var todoPeriodo by remember { mutableStateOf(true) }
    fun recarregar() {
        imp = dados.objeto("imp")
        extra = dados.objeto("extra")
        estado = dados.estado()
        if (DadosNativos.dias(imp, "steps").none { it == dia }) dia = diaInicial(imp)
    }
    ligar({ recarregar() }, { aviso = it })
    val dias = DadosNativos.dias(imp, "steps")
    Box(Modifier.fillMaxSize().background(cores.fundo).statusBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (aviso.isNotEmpty()) {
                Text(aviso, color = cores.suave, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            when {
                area != null -> Area(
                    area = area!!,
                    cores = cores,
                    imp = imp,
                    extra = extra,
                    estado = estado,
                    dia = dia,
                    dias = dias,
                    treinosAbertos = treinosAbertos,
                    todoPeriodo = todoPeriodo,
                    escolherArea = { area = it; treinosAbertos = false },
                    voltar = { area = null; treinosAbertos = false },
                    escolherDia = { dia = it },
                    abrirTreinos = { treinosAbertos = it },
                    mudarPeriodo = { todoPeriodo = it },
                    agua = { dados.somarAgua(dia, it); recarregar() }
                )
                aba == "perfil" -> Perfil(cores, estado)
                aba == "cfg" -> Ajustes(cores, estado, ler)
                aba == "trend" -> Espera(cores, "Tendências", "Esta tela ainda abre no ícone Meu Ritmo.")
                aba == "conq" -> Espera(cores, "Metas", "Esta tela ainda abre no ícone Meu Ritmo.")
                else -> Inicio(cores, imp, extra, estado, dia) { area = it }
            }
        }
        Barra(cores, aba, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)) {
            aba = it
            area = null
            treinosAbertos = false
        }
    }
}

@Composable
private fun Inicio(cores: Cores, imp: JSONObject, extra: JSONObject, estado: JSONObject, dia: String, abrir: (String) -> Unit) {
    val perfil = estado.optJSONObject("perfil")
    val nome = perfil?.optString("nome").orEmpty().ifBlank { "você" }
    val hora = LocalTime.now().hour
    val saudacao = when {
        hora in 5..11 -> "Bom dia"
        hora in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }
    Text("$saudacao,\n$nome", color = cores.texto, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
    Areas(cores, null) { abrir(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Widget(cores, "Passos", numero(imp, "steps", dia), "passos", cores.passos, Modifier.weight(1f)) { abrir("ativ") }
        Widget(cores, "Sono", numero(imp, "sleep", dia), "h", cores.sono, Modifier.weight(1f)) { abrir("sono") }
    }
    Widget(cores, "Atividade diária", numero(imp, "min", dia), "min", cores.passos, Modifier.fillMaxWidth()) { abrir("ativ") }
    Widget(cores, "Frequência cardíaca", numero(imp, "fc", dia), "bpm", cores.coracao, Modifier.fillMaxWidth()) { abrir("vitais") }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Widget(cores, "Peso", numero(imp, "weight", dia), "kg", cores.peso, Modifier.weight(1f)) { abrir("nutri") }
        val agua = estado.optJSONObject("agua")?.optJSONObject("d")?.optInt(dia, 0) ?: 0
        Widget(cores, "Água", if (agua > 0) agua.toString() else "–", "ml", cores.peso, Modifier.weight(1f)) { abrir("nutri") }
    }
    val treinos = extra.optJSONArray("w")?.length() ?: 0
    Widget(cores, "Treinos", if (treinos == 0) "–" else treinos.toString(), "no período", cores.marca, Modifier.fillMaxWidth()) { abrir("ativ") }
}

@Composable
private fun Area(
    area: String,
    cores: Cores,
    imp: JSONObject,
    extra: JSONObject,
    estado: JSONObject,
    dia: String,
    dias: List<String>,
    treinosAbertos: Boolean,
    todoPeriodo: Boolean,
    escolherArea: (String) -> Unit,
    voltar: () -> Unit,
    escolherDia: (String) -> Unit,
    abrirTreinos: (Boolean) -> Unit,
    mudarPeriodo: (Boolean) -> Unit,
    agua: (Int) -> Unit
) {
    Text("‹ Voltar", color = cores.suave, fontSize = 16.sp, modifier = Modifier.clickable(onClick = voltar).padding(vertical = 8.dp, horizontal = 4.dp))
    Areas(cores, area, escolherArea)
    when (area) {
        "ativ" -> {
            Segmento(cores, treinosAbertos, abrirTreinos)
            Titulo(cores, if (treinosAbertos) "Treinos" else "Atividade diária")
            if (treinosAbertos) Treinos(cores, extra, dia, todoPeriodo, mudarPeriodo)
            else {
                SeletorDia(cores, dia, dias, escolherDia)
                CartaoNumero(cores, "Passos", numero(imp, "steps", dia), "passos", cores.passos)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CartaoNumero(cores, "Distância", numero(imp, "km", dia), "km", cores.passos, Modifier.weight(1f))
                    CartaoNumero(cores, "Calorias", numero(imp, "kcal", dia), "kcal", cores.marca, Modifier.weight(1f))
                }
                CartaoNumero(cores, "Minutos ativos", numero(imp, "min", dia), "min", cores.passos)
            }
        }
        "sono" -> {
            Titulo(cores, "Sono")
            SeletorDia(cores, dia, dias, escolherDia)
            CartaoNumero(cores, "Duração", numero(imp, "sleep", dia), "h", cores.sono)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CartaoNumero(cores, "Batimentos", numero(imp, "hr", dia), "bpm", cores.coracao, Modifier.weight(1f))
                CartaoNumero(cores, "Oxigênio", numero(imp, "spo2", dia), "%", cores.peso, Modifier.weight(1f))
            }
            val noite = imp.optJSONObject("night")?.optJSONArray(dia)
            if (noite != null && noite.length() >= 2) {
                Cartao(cores) {
                    Linha(cores, "Início", minutos(noite.optInt(0)))
                    Linha(cores, "Fim", minutos(noite.optInt(1)))
                }
            }
        }
        "vitais" -> {
            Titulo(cores, "Informações Vitais")
            SeletorDia(cores, dia, dias, escolherDia)
            CartaoNumero(cores, "Frequência cardíaca", numero(imp, "fc", dia), "bpm", cores.coracao)
            CartaoNumero(cores, "Batimentos no sono", numero(imp, "hr", dia), "bpm", cores.coracao)
            CartaoNumero(cores, "Oxigênio", numero(imp, "spo2", dia), "%", cores.peso)
            CartaoNumero(cores, "Peso", numero(imp, "weight", dia), "kg", cores.peso)
        }
        "mente" -> {
            Titulo(cores, "Consciência Plena")
            Text("Os registros de atenção plena continuam no ícone Meu Ritmo.", color = cores.suave, fontSize = 14.sp)
        }
        else -> {
            Titulo(cores, "Nutrição")
            val meta = estado.optJSONObject("agua")?.optInt("meta", 2000) ?: 2000
            val aguaDia = estado.optJSONObject("agua")?.optJSONObject("d")?.optInt(dia, 0) ?: 0
            Cartao(cores) {
                Text("Hidratação", color = cores.peso, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("$aguaDia ml", color = cores.texto, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("de $meta ml", color = cores.suave, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pilula(cores, "+200 ml") { agua(200) }
                    Pilula(cores, "+500 ml") { agua(500) }
                }
            }
            CartaoNumero(cores, "Peso", numero(imp, "weight", dia), "kg", cores.peso)
            CartaoNumero(cores, "Calorias ativas", numero(imp, "kcal", dia), "kcal", cores.marca)
        }
    }
}

@Composable
private fun Treinos(cores: Cores, extra: JSONObject, dia: String, todoPeriodo: Boolean, mudar: (Boolean) -> Unit) {
    val todos = extra.optJSONArray("w") ?: JSONArray()
    val lista = mutableListOf<JSONArray>()
    for (i in 0 until todos.length()) {
        val treino = todos.optJSONArray(i) ?: continue
        if (todoPeriodo || treino.optString(0) == dia) lista.add(treino)
    }
    lista.sortByDescending { it.optString(0) + " " + (it.optJSONObject(5)?.optString("at") ?: "") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pilula(cores, "Todo o período", todoPeriodo) { mudar(true) }
        Pilula(cores, "Só este dia", !todoPeriodo) { mudar(false) }
    }
    Text(if (todoPeriodo) "${lista.size} treinos" else "${lista.size} treinos em ${dataCurta(dia)}", color = cores.suave, fontSize = 14.sp)
    Cartao(cores) {
        if (lista.isEmpty()) Text("Nenhum treino neste recorte.", color = cores.suave)
        lista.forEachIndexed { i, treino ->
            val meta = treino.optJSONObject(5)
            val km = meta?.optDouble("km") ?: 0.0
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text(treino.optString(1), color = cores.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    listOf(dataCurta(treino.optString(0)), meta?.optString("at").orEmpty(), "${treino.optInt(2)} min", "${treino.optInt(3)} kcal", if (km > 0) String.format(Locale("pt", "BR"), "%.1f km", km) else "").filter { it.isNotBlank() }.joinToString(" · "),
                    color = cores.suave,
                    fontSize = 14.sp
                )
            }
            if (i < lista.lastIndex) Spacer(Modifier.fillMaxWidth().height(1.dp).background(cores.linha))
        }
    }
}

@Composable
private fun Perfil(cores: Cores, estado: JSONObject) {
    Titulo(cores, "Perfil")
    val perfil = estado.optJSONObject("perfil") ?: JSONObject()
    Cartao(cores) {
        if (perfil.length() == 0) Text("O perfil aparece depois que o Meu Ritmo abrir uma vez.", color = cores.suave)
        else {
            Linha(cores, "Nome", perfil.optString("nome", "–"))
            Linha(cores, "Nascimento", perfil.optString("nasc", "–"))
            Linha(cores, "Altura", perfil.optString("altura", "–"))
            Linha(cores, "Sexo", perfil.optString("sexo", "–"))
        }
    }
}

@Composable
private fun Ajustes(cores: Cores, estado: JSONObject, ler: () -> Unit) {
    Titulo(cores, "Ajustes")
    Cartao(cores) {
        Text("Conexão Saúde", color = cores.texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        val regs = estado.optJSONObject("hc")?.optInt("regs") ?: 0
        Text(if (regs > 0) "Última leitura: $regs registros" else "Os registros ficam neste aparelho.", color = cores.suave, fontSize = 14.sp)
        Pilula(cores, "Ler Conexão Saúde", ativo = true, onClick = ler)
    }
    Text("Os lembretes continuam os mesmos.", color = cores.suave, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun Espera(cores: Cores, titulo: String, texto: String) {
    Titulo(cores, titulo)
    Cartao(cores) { Text(texto, color = cores.suave, fontSize = 16.sp) }
}

@Composable
private fun Areas(cores: Cores, atual: String?, escolher: (String) -> Unit) {
    val itens = listOf(
        "ativ" to Simbolos.CORRIDA,
        "sono" to Simbolos.SONO,
        "vitais" to Simbolos.CORACAO,
        "mente" to Simbolos.MENTE,
        "nutri" to Simbolos.COMIDA
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(cores.destaque).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        itens.forEach { (id, simbolo) ->
            val on = atual == id
            Column(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (on) cores.marca else Color.Transparent).clickable { escolher(id) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Simbolo(simbolo, if (on) cores.sobreMarca else cores.texto, 22.dp)
            }
        }
    }
}

@Composable
private fun Barra(cores: Cores, atual: String, modifier: Modifier, escolher: (String) -> Unit) {
    val itens = listOf(
        "home" to Simbolos.CASA,
        "trend" to Simbolos.GRAFICO,
        "conq" to Simbolos.ESTRELA,
        "perfil" to Simbolos.PESSOA,
        "cfg" to Simbolos.AJUSTES
    )
    Row(
        modifier.clip(RoundedCornerShape(999.dp)).background(cores.cartao).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itens.forEach { (id, simbolo) ->
            val on = atual == id
            Box(
                Modifier.height(48.dp).width(48.dp).clip(RoundedCornerShape(999.dp)).background(if (on) cores.texto else Color.Transparent).clickable { escolher(id) },
                contentAlignment = Alignment.Center
            ) {
                Simbolo(simbolo, if (on) cores.fundo else cores.suave, 22.dp)
            }
        }
    }
}

@Composable
private fun SeletorDia(cores: Cores, dia: String, dias: List<String>, escolher: (String) -> Unit) {
    val indice = dias.indexOf(dia)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Pilula(cores, "‹", enabled = indice > 0) { if (indice > 0) escolher(dias[indice - 1]) }
        Text(dataCurta(dia), color = cores.texto, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clip(RoundedCornerShape(999.dp)).background(cores.destaque).padding(vertical = 12.dp))
        Pilula(cores, "›", enabled = indice >= 0 && indice < dias.lastIndex) { if (indice >= 0 && indice < dias.lastIndex) escolher(dias[indice + 1]) }
    }
}

@Composable
private fun Segmento(cores: Cores, treinos: Boolean, mudar: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pilula(cores, "Resumo", !treinos) { mudar(false) }
        Pilula(cores, "Treinos", treinos) { mudar(true) }
    }
}

@Composable
private fun Widget(cores: Cores, titulo: String, valor: String, unidade: String, cor: Color, modifier: Modifier, abrir: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(28.dp)).background(cores.cartao).clickable(onClick = abrir).padding(16.dp)
    ) {
        Text(titulo, color = cor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(valor, color = cores.texto, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Text(unidade, color = cores.suave, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
private fun CartaoNumero(cores: Cores, titulo: String, valor: String, unidade: String, cor: Color, modifier: Modifier = Modifier.fillMaxWidth()) {
    Column(modifier.clip(RoundedCornerShape(28.dp)).background(cores.cartao).padding(16.dp)) {
        Text(titulo, color = cor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(valor, color = cores.texto, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(unidade, color = cores.suave, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

@Composable
private fun Cartao(cores: Cores, conteudo: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cores.cartao).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = { conteudo() }
    )
}

@Composable
private fun Linha(cores: Cores, nome: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(nome, color = cores.texto, fontSize = 16.sp)
        Text(valor, color = cores.texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Titulo(cores: Cores, texto: String) {
    Text(texto, color = cores.texto, fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
}

@Composable
private fun Pilula(cores: Cores, texto: String, ativo: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        texto,
        color = if (ativo) cores.fundo else cores.texto,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (ativo) cores.texto else cores.cartao).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

private fun numero(imp: JSONObject, chave: String, dia: String): String = DadosNativos.numero(imp, chave, dia)

private fun diaInicial(imp: JSONObject): String = DadosNativos.dias(imp, "steps").lastOrNull() ?: LocalDate.now().toString()

private fun minutos(valor: Int): String = "%02d:%02d".format(valor / 60, valor % 60)

private fun dataCurta(dia: String): String {
    val p = dia.split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else dia
}

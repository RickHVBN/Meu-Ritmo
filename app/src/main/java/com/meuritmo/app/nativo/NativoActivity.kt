package com.meuritmo.app.nativo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuritmo.app.BuildConfig
import com.meuritmo.app.SaudeConnect
import org.json.JSONArray
import org.json.JSONObject
import org.woheller69.freeDroidWarn.FreeDroidWarn
import java.time.LocalDate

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
        dados = DadosNativos(this)
        pedirSaude = registerForActivityResult(SaudeConnect.contrato()) {
            aoPermitir?.invoke()
            aoPermitir = null
        }
        setContent {
            val escuro = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (escuro) coresEscuras else coresClaras) {
                TelaNativa(
                    dados = dados,
                    ligar = { recarrega, aviso ->
                        recarregar = recarrega
                        progresso = aviso
                    },
                    ler = { pedirLeitura() }
                )
            }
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
            val disponivel = estado.optString("disponivel")
            if (disponivel != "sim") {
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

private val coresClaras = lightColorScheme(
    primary = Color(0xFF6750A4),
    background = Color(0xFFFEF7FF),
    surface = Color(0xFFF3EDF7),
    onBackground = Color(0xFF1D1B20),
    onSurface = Color(0xFF1D1B20)
)

private val coresEscuras = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    background = Color(0xFF141218),
    surface = Color(0xFF211F26),
    onBackground = Color(0xFFE6E0E9),
    onSurface = Color(0xFFE6E0E9)
)

@Composable
private fun TelaNativa(dados: DadosNativos, ligar: (() -> Unit, (String) -> Unit) -> Unit, ler: () -> Unit) {
    var aba by remember { mutableIntStateOf(0) }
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
    val abas = listOf("Resumo", "Atividade", "Sono", "Treinos", "Perfil")
    Scaffold(
        bottomBar = {
            NavigationBar {
                abas.forEachIndexed { i, nome ->
                    NavigationBarItem(
                        selected = aba == i,
                        onClick = { aba = i },
                        icon = { Text(if (aba == i) "●" else "○", fontSize = 12.sp) },
                        label = { Text(nome) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Meu Ritmo", style = MaterialTheme.typography.headlineMedium)
            Text("Versão nativa. A versão atual continua no ícone Meu Ritmo.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
            if (aviso.isNotEmpty()) Text(aviso)
            SeletorDia(dia, DadosNativos.dias(imp, "steps")) { dia = it }
            when (aba) {
                0 -> Resumo(imp, extra, estado, dia, ler) {
                    dados.somarAgua(dia, it)
                    recarregar()
                }
                1 -> Atividade(imp, dia)
                2 -> Sono(imp, dia)
                3 -> Treinos(extra, dia, todoPeriodo) { todoPeriodo = it }
                else -> Perfil(estado, ler)
            }
        }
    }
}

@Composable
private fun SeletorDia(dia: String, dias: List<String>, escolher: (String) -> Unit) {
    val indice = dias.indexOf(dia)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { if (indice > 0) escolher(dias[indice - 1]) }, enabled = indice > 0) { Text("Dia anterior") }
        Text(dia, modifier = Modifier.padding(top = 12.dp))
        TextButton(onClick = { if (indice >= 0 && indice < dias.lastIndex) escolher(dias[indice + 1]) }, enabled = indice >= 0 && indice < dias.lastIndex) { Text("Próximo dia") }
    }
}

@Composable
private fun Resumo(imp: JSONObject, extra: JSONObject, estado: JSONObject, dia: String, ler: () -> Unit, agua: (Int) -> Unit) {
    val perfil = estado.optJSONObject("perfil")
    val nome = perfil?.optString("nome").orEmpty()
    Cartao {
        Text(if (nome.isBlank()) "Resumo" else "Olá, $nome", style = MaterialTheme.typography.titleLarge)
        Linha("Passos", DadosNativos.numero(imp, "steps", dia))
        Linha("Sono", DadosNativos.numero(imp, "sleep", dia) + " h")
        Linha("Frequência cardíaca", DadosNativos.numero(imp, "fc", dia) + " bpm")
        Linha("Peso", DadosNativos.numero(imp, "weight", dia) + " kg")
        val aguaDia = estado.optJSONObject("agua")?.optJSONObject("d")?.optInt(dia, 0) ?: 0
        Linha("Água", "$aguaDia ml")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { agua(200) }) { Text("+200 ml") }
            Button(onClick = { agua(500) }) { Text("+500 ml") }
        }
        val treinos = extra.optJSONArray("w")
        Text(if (treinos == null || treinos.length() == 0) "Nenhum treino na cópia local." else "${treinos.length()} treinos na cópia local.")
        if (imp.length() == 0) Text("Abra o Meu Ritmo uma vez, ou leia a Conexão Saúde aqui, para aparecerem os registros.")
        Button(onClick = ler) { Text("Ler Conexão Saúde") }
    }
}

@Composable
private fun Atividade(imp: JSONObject, dia: String) {
    Cartao {
        Text("Atividade", style = MaterialTheme.typography.titleLarge)
        Linha("Passos", DadosNativos.numero(imp, "steps", dia))
        Linha("Distância", DadosNativos.numero(imp, "km", dia) + " km")
        Linha("Calorias ativas", DadosNativos.numero(imp, "kcal", dia))
        Linha("Minutos ativos", DadosNativos.numero(imp, "min", dia))
        Linha("Andares", DadosNativos.numero(imp, "andar", dia))
    }
}

@Composable
private fun Sono(imp: JSONObject, dia: String) {
    Cartao {
        Text("Sono", style = MaterialTheme.typography.titleLarge)
        Linha("Noite", dia)
        Linha("Duração", DadosNativos.numero(imp, "sleep", dia) + " h")
        Linha("Batimentos no sono", DadosNativos.numero(imp, "hr", dia) + " bpm")
        Linha("Oxigênio", DadosNativos.numero(imp, "spo2", dia) + " %")
        val noite = imp.optJSONObject("night")?.optJSONArray(dia)
        if (noite != null && noite.length() >= 2) {
            Linha("Início", minutos(noite.optInt(0)))
            Linha("Fim", minutos(noite.optInt(1)))
        }
    }
}

@Composable
private fun Treinos(extra: JSONObject, dia: String, todoPeriodo: Boolean, mudar: (Boolean) -> Unit) {
    val todos = extra.optJSONArray("w") ?: JSONArray()
    val lista = mutableListOf<JSONArray>()
    for (i in 0 until todos.length()) {
        val treino = todos.optJSONArray(i) ?: continue
        if (todoPeriodo || treino.optString(0) == dia) lista.add(treino)
    }
    lista.sortByDescending { it.optString(0) + " " + (it.optJSONObject(5)?.optString("at") ?: "") }
    Cartao {
        Text("Treinos", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { mudar(true) }) { Text("Todo o período") }
            Button(onClick = { mudar(false) }) { Text("Só este dia") }
        }
        Text(if (todoPeriodo) "${lista.size} treinos." else "${lista.size} treinos em $dia.")
        if (lista.isEmpty()) Text("Nenhum treino neste recorte.")
        lista.forEach { treino ->
            val meta = treino.optJSONObject(5)
            val km = meta?.optDouble("km") ?: 0.0
            val quando = listOf(treino.optString(0), meta?.optString("at").orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
            Text("$quando · ${treino.optString(1)} · ${treino.optInt(2)} min · ${treino.optInt(3)} kcal" + if (km > 0) " · ${"%.1f".format(km)} km" else "")
        }
    }
}

@Composable
private fun Perfil(estado: JSONObject, ler: () -> Unit) {
    val perfil = estado.optJSONObject("perfil") ?: JSONObject()
    val hc = estado.optJSONObject("hc")
    Cartao {
        Text("Perfil", style = MaterialTheme.typography.titleLarge)
        if (perfil.length() == 0) Text("O perfil aparece depois que o Meu Ritmo abrir uma vez nesta versão.")
        else {
            Linha("Nome", perfil.optString("nome", "–"))
            Linha("Nascimento", perfil.optString("nasc", "–"))
            Linha("Altura", perfil.optString("altura", "–"))
            Linha("Sexo", perfil.optString("sexo", "–"))
        }
        if (hc != null) Linha("Última leitura", "${hc.optInt("regs")} registros")
        Text("Os lembretes continuam os mesmos da versão atual.")
        Button(onClick = ler) { Text("Ler Conexão Saúde") }
    }
}

@Composable
private fun Cartao(conteudo: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(28.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = { conteudo() }
    )
}

@Composable
private fun Linha(nome: String, valor: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(nome)
        Text(valor)
    }
}

private fun diaInicial(imp: JSONObject): String {
    return DadosNativos.dias(imp, "steps").lastOrNull() ?: LocalDate.now().toString()
}

private fun minutos(valor: Int): String {
    val h = (valor / 60).coerceAtLeast(0)
    val m = (valor % 60).coerceAtLeast(0)
    return "%02d:%02d".format(h, m)
}

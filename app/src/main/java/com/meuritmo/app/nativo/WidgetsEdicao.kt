package com.meuritmo.app.nativo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private val iconeDoWidget = mapOf(
    "energy" to Simbolos.BOLT, "sono" to Simbolos.SONO, "pai" to Simbolos.FAVORITE,
    "ativ" to Simbolos.CORRIDA, "fc" to Simbolos.MONITOR_HEART, "treino" to Simbolos.HALTERE,
    "carga" to Simbolos.MONITORING, "weight" to Simbolos.PESSOA, "stress" to Simbolos.SELF_IMPROVEMENT,
    "hr" to Simbolos.SONO, "spo2" to Simbolos.WATER_DROP, "exame" to Simbolos.AGENDA,
    "passos" to Simbolos.CAMINHADA, "agua" to Simbolos.WATER_DROP, "km" to Simbolos.TENDENCIA,
    "kcal" to Simbolos.CHAMA, "min" to Simbolos.TIMER, "rep" to Simbolos.FAVORITE,
    "regul" to Simbolos.SCHEDULE, "seq" to Simbolos.ESTRELA,
    "hc-sinais" to Simbolos.MONITOR_HEART, "hc-corpo" to Simbolos.PESSOA, "hc-mov" to Simbolos.CORRIDA,
    "hc-nutri" to Simbolos.MACA, "hc-mente" to Simbolos.SELF_IMPROVEMENT, "hc-ciclo" to Simbolos.FAVORITE
)

private fun gravarWidgets(mudarEstado: ((JSONObject) -> Unit) -> Unit, lista: List<Pair<String, String>>) = mudarEstado { estado ->
    val saida = JSONArray()
    lista.forEach { (id, tamanho) -> saida.put(JSONArray().put(id).put(tamanho)) }
    estado.put("widgets", saida)
}

@Composable
internal fun EditorDeWidgets(registros: Registros, mudarEstado: ((JSONObject) -> Unit) -> Unit, concluir: () -> Unit) {
    val cores = LocalCores.current
    var lista by remember(registros) { mutableStateOf(widgetsEscolhidos(registros)) }
    var aberto by remember { mutableStateOf<String?>(null) }
    val ocultos = if (registros.prefs.ocultaPeso) setOf("weight", "exame") else emptySet()
    val disponiveis = nomesDosWidgets.keys.filter { id -> lista.none { it.first == id } && id !in ocultos }

    fun salvar(nova: List<Pair<String, String>>) {
        lista = nova
        gravarWidgets(mudarEstado, nova)
    }

    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Texto(t("Widgets"), Letra.titulo, modifier = Modifier.weight(1f))
        Box(
            Modifier.clip(RoundedCornerShape(22.dp)).background(cores.primario).clickable(onClick = concluir)
                .padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 44.dp),
            contentAlignment = Alignment.Center
        ) { Texto(t("Concluir"), Letra.botao, cores.sobrePrimario) }
    }
    Texto(t("Escolha o tamanho, a ordem e o que aparece no início."), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp))
    Secao(t("No início"))
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        lista.forEachIndexed { i, (id, tamanho) ->
            LinhaDeWidget(
                id, tamanho, i, lista.size, aberto == id,
                abrir = { aberto = if (aberto == id) null else id },
                mudarTamanho = { novo -> salvar(lista.map { if (it.first == id) id to novo else it }) },
                mover = { passo ->
                    val j = i + passo
                    if (j in lista.indices) salvar(lista.toMutableList().also { it[i] = lista[j]; it[j] = lista[i] })
                },
                remover = { salvar(lista.filter { it.first != id }); aberto = null },
                registros = registros
            )
        }
    }
    if (disponiveis.isNotEmpty()) {
        Secao(t("Disponíveis"))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            disponiveis.forEachIndexed { i, id ->
                LinhaDeWidget(
                    id, null, i, disponiveis.size, aberto == id,
                    abrir = { aberto = if (aberto == id) null else id },
                    mudarTamanho = { novo -> salvar(lista + (id to novo)); aberto = null },
                    mover = {},
                    remover = {},
                    registros = registros
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Texto(
            t("Restaurar padrão"), Letra.botao, cores.primario,
            Modifier.clickable {
                salvar(widgetsPadrao.filter { it.first !in ocultos })
                aberto = null
            }.padding(12.dp)
        )
    }
}

@Composable
private fun LinhaDeWidget(
    id: String, tamanho: String?, indice: Int, total: Int, aberto: Boolean,
    abrir: () -> Unit, mudarTamanho: (String) -> Unit, mover: (Int) -> Unit, remover: () -> Unit,
    registros: Registros
) {
    val cores = LocalCores.current
    val nome = t(nomesDosWidgets.getValue(id))
    Column(Modifier.fillMaxWidth().clip(cantoDeGrupo(indice, total, 24.dp, 6.dp)).background(cores.cartao)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = abrir).padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(10.dp)).background(cores.recipiente), contentAlignment = Alignment.Center) {
                Simbolo(iconeDoWidget[id] ?: Simbolos.BOLT, cores.primario, 17.dp)
            }
            Texto(nome, Letra.corpo.copy(peso = 600), modifier = Modifier.weight(1f), linhas = 2)
            if (tamanho != null) Texto(t(if (tamanho == "w") "Retangular" else "Quadrado"), Letra.nota, cores.suave)
            Simbolo(Simbolos.KEYBOARD_ARROW_DOWN, cores.suave, 22.dp, Modifier.rotate(if (aberto) 180f else 0f))
        }
        if (aberto) {
            Column(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(20.dp)).background(cores.alto).padding(horizontal = 8.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Previa(id, false, tamanho == "s", registros) { mudarTamanho("s") }
                Previa(id, true, tamanho == "w", registros) { mudarTamanho("w") }
                if (tamanho == null) {
                    Texto(t("Toque em um formato para adicionar."), Letra.nota, cores.suave)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.rotate(180f)) { BotaoRedondo(Simbolos.KEYBOARD_ARROW_DOWN, t("Subir") + " " + nome) { if (indice > 0) mover(-1) } }
                        BotaoRedondo(Simbolos.KEYBOARD_ARROW_DOWN, t("Descer") + " " + nome) { if (indice < total - 1) mover(1) }
                        Texto(
                            t("Remover"), Letra.botao, cores.texto,
                            Modifier.clip(RoundedCornerShape(22.dp)).background(cores.recipiente).clickable(onClick = remover)
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Previa(id: String, largo: Boolean, marcado: Boolean, registros: Registros, escolher: () -> Unit) {
    val cores = LocalCores.current
    val forma = RoundedCornerShape(32.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.then(if (largo) Modifier.fillMaxWidth() else Modifier.width(168.dp))
                .height(if (largo) 178.dp else 173.dp)
                .clip(forma)
                .border(2.dp, if (marcado) cores.primario else cores.alto, forma)
                .padding(3.dp)
        ) {
            Widget(Peca(id, largo), registros, registros.ultimoDia, Modifier.fillMaxSize(), ir = {})
            Box(Modifier.fillMaxSize().clickable(onClick = escolher))
        }
        Texto(
            (if (marcado) "✓ " else "") + t(if (largo) "Retangular" else "Quadrado"),
            Letra.nota, if (marcado) cores.primario else cores.suave, Modifier.padding(top = 6.dp)
        )
    }
}

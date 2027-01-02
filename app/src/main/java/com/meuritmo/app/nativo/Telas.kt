package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun Atividade(
    registros: Registros, dia: String, mudarDia: (String) -> Unit, treinos: Boolean, abrirTreinos: (Boolean) -> Unit,
    todoPeriodo: Boolean, mudarPeriodo: (Boolean) -> Unit, atividade: String, mudarAtividade: (String) -> Unit,
    quantos: Int, ir: (String) -> Unit, analise: Boolean = false, mudarAnalise: (Boolean) -> Unit = {},
    ano: String = "Todos", mudarAno: (String) -> Unit = {}, mudarEstado: ((JSONObject) -> Unit) -> Unit = {}
) {
    Colunas {
        Inteira {
            Segmento(listOf(t("Resumo"), t("Treinos")), if (treinos) 1 else 0, Modifier.padding(top = 14.dp)) { abrirTreinos(it == 1) }
            Titulo(if (treinos) t("Treinos") else t("Atividade diária"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
        }
        if (treinos) Inteira { TopoDosTreinos(registros, dia, todoPeriodo, quantos, mudarPeriodo, atividade, mudarAtividade, analise, mudarAnalise, ano, mudarAno, ir) }
        if (treinos && analise) AnaliseDosTreinos(registros, registros.treinos.filter {
            val noAno = ano == "Todos" || it.optString(0).startsWith(ano)
            noAno && (todoPeriodo || it.optString(0) == dia) && (atividade.isEmpty() || it.optString(1) == atividade)
        }, atividade, mudarEstado)
        else if (!treinos) AtividadeDoDia(registros, dia, { abrirTreinos(true) }, ir)
    }
}

@Composable
private fun AtividadeDoDia(registros: Registros, dia: String, verTreinos: () -> Unit, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val itens = listOf(Triple("steps", t("Passos"), cores.primario), Triple("min", t("Tempo ativo"), cores.terciario), Triple("kcal", t("Calorias ativas"), cores.primario))
    val unidades = mapOf("steps" to "", "min" to " min", "kcal" to " ${Unidades.uKcal}")
    fun converte(chave: String, v: Double?) = if (chave == "kcal") Unidades.kcal(v) else v
    CartaoDoPai(registros, dia) { ir("pai") }
    Cartao {
        Aneis(
            listOf("steps" to cores.primario, "min" to cores.terciario, "kcal" to cores.terciario).map { (chave, cor) ->
                val alvo = registros.meta(chave)
                (if (alvo > 0) ((registros.valor(chave, dia) ?: 0.0) / alvo).toFloat() else 0f) to cor
            },
            Modifier.align(Alignment.CenterHorizontally).size(170.dp), 42f, 11f, 9f, 100f
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itens.forEachIndexed { i, (chave, nome, cor) ->
                val forma = when (i) {
                    0 -> RoundedCornerShape(28.dp, 12.dp, 12.dp, 28.dp)
                    1 -> RoundedCornerShape(12.dp)
                    else -> RoundedCornerShape(12.dp, 28.dp, 28.dp, 12.dp)
                }
                Column(
                    Modifier.weight(1f).clip(forma).background(cores.tingido(cor, 0.18f)).clickable { ir(if (chave == "steps") "medida/steps" else "medida/$chave") }.padding(vertical = 14.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Texto(nome, Letra(12f, 20f, 600), linhas = 1)
                    Texto(num(converte(chave, registros.valor(chave, dia))), Letra(28f, 36f, 800), modifier = Modifier.padding(vertical = 2.dp))
                    Texto(t("de %s", "${num(converte(chave, registros.meta(chave)))}${unidades[chave]}"), Letra.nota, cores.suave, linhas = 1)
                }
            }
        }
        Linha2(t("Distância"), "${num(Unidades.km(registros.valor("km", dia)), 1)} ${Unidades.uKm}", Modifier.padding(top = 4.dp))
    }
    CartoesDaAtividade(registros, dia, ir)
    val doDia = registros.treinosDoDia(dia)
    var verOutros by remember(dia) { mutableStateOf(false) }
    Cartao {
        Texto(t("Treinos do dia"), Letra.cartao)
        if (doDia.isEmpty()) Texto(t("Nenhum treino nesta data."), Letra.nota, cores.suave)
        else {
            val visiveis = if (verOutros || doDia.size <= 3) doDia else doDia.take(3)
            visiveis.forEach { treino ->
                Cartao(abrir = { ir("treino/${chaveDoTreino(treino)}") }) {
                    Texto(treino.optString(1), Letra.cartao)
                    val partes = treino.optJSONObject(5)?.optJSONArray("parts")?.length() ?: 0
                    val apoio = listOfNotNull(
                        treino.optJSONObject(5)?.optString("at")?.takeIf { it.isNotBlank() },
                        if (partes > 0) t("%d exercícios", partes) else null,
                        medidaDoTreino(treino)
                    ).joinToString(" · ")
                    Texto(apoio, Letra.apoio, cores.suave)
                }
            }
            if (doDia.size > 3 && !verOutros) {
                BotaoTonal(t("Ver os outros %d do dia", doDia.size - 3), Modifier.fillMaxWidth().padding(top = 8.dp)) { verOutros = true }
            }
        }
        Spacer(Modifier.height(8.dp))
        BotaoTonal(t("Ver tudo"), onClick = verTreinos)
    }
    AtalhosDaConexao(registros, "ativ", ir)
}

private fun tempoCurto(minutos: Int) = if (minutos < 60) "$minutos min" else "${minutos / 60}h %02d".format(minutos % 60)

private fun medidaDoTreino(treino: JSONArray): String {
    val km = treino.optJSONObject(5)?.optDouble("km", 0.0) ?: 0.0
    return if (km > 0) "${num(Unidades.km(km), 1)} ${Unidades.uKm}" else tempoCurto(treino.optInt(2))
}

/** Resumo de 7 dias e os filtros, acima da lista de treinos. */
@Composable
private fun TopoDosTreinos(
    registros: Registros, dia: String, todoPeriodo: Boolean, quantos: Int, mudar: (Boolean) -> Unit,
    atividade: String, mudarAtividade: (String) -> Unit, analise: Boolean = false, mudarAnalise: (Boolean) -> Unit = {},
    ano: String = "Todos", mudarAno: (String) -> Unit = {}, ir: (String) -> Unit = {}
) {
    val cores = LocalCores.current
    val semana = seteDias(dia)
    val recentes = registros.treinos.filter { it.optString(0) in semana }
    val anteriores = registros.treinos.filter { it.optString(0) > diaMenos(dia, 14) && it.optString(0) <= diaMenos(dia, 7) }
    val dif = recentes.sumOf { it.optDouble(2) } - anteriores.sumOf { it.optDouble(2) }
    val carga = registros.calc.carga(registros.ultimoDia)
    val situacao = when {
        carga == null -> t("sem base")
        carga.razao < 0.8 -> t("abaixo do habitual")
        carga.razao <= 1.5 -> t("equilibrada")
        else -> t("acima do habitual")
    }
    Cartao(cor = cores.tingido(cores.terciario), abrir = { ir("carga") }) {
        Texto(t("Últimos 7 dias"), Letra.nota, cores.suave)
        Texto(tempoCurto(recentes.sumOf { it.optDouble(2, 0.0) }.roundToInt()), Letra.numero(32f).copy(peso = 850, largura = 115f), modifier = Modifier.padding(top = 8.dp))
        Texto("${recentes.size} ${if (recentes.size == 1) t("treino") else t("treinos")} · ${if (dif >= 0) "▲" else "▼"} ${tempoCurto(kotlin.math.abs(dif).roundToInt())} · ${t("carga")} $situacao ›", Letra.nota, cores.suave)
    }
    Spacer(Modifier.height(14.dp))
    Segmento(listOf(t("Histórico"), t("Análise")), if (analise) 1 else 0) { mudarAnalise(it == 1) }
    Spacer(Modifier.height(10.dp))
    val anos = listOf("Todos", "dia") + registros.treinos.map { it.optString(0).take(4) }.distinct().sortedDescending()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        anos.forEach { item ->
            val on = if (item == "dia") !todoPeriodo else item == ano && todoPeriodo
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(if (on) 20.dp else 8.dp)).background(if (on) cores.primario else cores.cartao)
                    .clickable {
                        if (item == "dia") { mudar(false); mudarAno("Todos") }
                        else { mudar(true); mudarAno(item) }
                    }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Texto(if (item == "Todos") t("Todo o período") else if (item == "dia") t("Dia %s", diaMes(dia)) else item, Letra.botao, if (on) cores.sobrePrimario else cores.texto) }
        }
    }
    Spacer(Modifier.height(10.dp))
    Escolha(listOf(t("Todo o período"), t("Só este dia")), if (todoPeriodo) 0 else 1) { mudar(it == 0) }
    val nomes = registros.treinos.map { it.optString(1) }.distinct().sorted()
    if (nomes.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf("") + nomes).forEach { n ->
            val on = n == atividade
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(if (on) 20.dp else 8.dp)).background(if (on) cores.primario else cores.cartao)
                    .clickable { mudarAtividade(n) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Texto(if (n.isEmpty()) t("Todas") else n, Letra.botao, if (on) cores.sobrePrimario else cores.texto) }
        }
    }
    Texto(
        if (todoPeriodo) t("%d treinos", quantos) else t("%d treinos em %s", quantos, dataCompleta(dia)),
        Letra.nota, cores.suave, Modifier.padding(start = 4.dp, top = 10.dp)
    )
    if (quantos == 0) {
        Spacer(Modifier.height(10.dp))
        Aviso(t("Nenhum treino neste recorte."))
    }
}

@Composable
private fun Escolha(opcoes: List<String>, escolhida: Int, escolher: (Int) -> Unit) {
    val cores = LocalCores.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        opcoes.forEachIndexed { i, nome ->
            val on = i == escolhida
            val forma = when {
                on -> RoundedCornerShape(20.dp)
                i == 0 -> RoundedCornerShape(20.dp, 8.dp, 8.dp, 20.dp)
                else -> RoundedCornerShape(8.dp, 20.dp, 20.dp, 8.dp)
            }
            Box(
                Modifier.weight(1f).height(48.dp).clip(forma).background(if (on) cores.texto else cores.cartao)
                    .clickable { escolher(i) },
                contentAlignment = Alignment.Center
            ) {
                Texto(nome, Letra.botao.copy(peso = 500), if (on) cores.fundo else cores.sobreRecipiente)
            }
        }
    }
}

@Composable
internal fun LinhaDeTreino(treino: JSONArray, mes: String?, primeiro: Boolean, ultimo: Boolean, abrir: () -> Unit = {}) {
    val cores = LocalCores.current
    val nome = treino.optString(1)
    val simbolo = when {
        nome.contains("Ciclismo", true) || nome.contains("Bicicleta", true) -> Simbolos.BICICLETA
        nome.contains("Caminhada", true) -> Simbolos.CAMINHADA
        nome.contains("Corrida", true) -> Simbolos.CORRIDA
        nome.contains("Academia", true) -> Simbolos.ACADEMIA
        else -> Simbolos.HALTERE
    }
    Column(Modifier.padding(bottom = 3.dp)) {
        if (mes != null) Texto(mes, Letra(16f, 24f, 500, 110f, 100f), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        val forma = RoundedCornerShape(
            topStart = if (primeiro) 16.dp else 4.dp, topEnd = if (primeiro) 16.dp else 4.dp,
            bottomStart = if (ultimo) 16.dp else 4.dp, bottomEnd = if (ultimo) 16.dp else 4.dp
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(forma).background(cores.cartao).clickable(onClick = abrir).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Forma(FormaM3.Cookie9, cores.recipiente, Modifier.fillMaxSize())
                Simbolo(simbolo, cores.sobreRecipiente, 20.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Texto(nome)
                val partes = treino.optJSONObject(5)?.optJSONArray("parts")?.length() ?: 0
                Texto(
                    listOfNotNull(
                        diaMes(treino.optString(0)).takeIf { it.isNotBlank() },
                        treino.optJSONObject(5)?.optString("at")?.takeIf { it.isNotBlank() },
                        if (partes > 0) t("%d exercícios", partes) else null
                    ).joinToString(" · "),
                    Letra.apoio, cores.suave
                )
            }
            Spacer(Modifier.width(12.dp))
            Texto(medidaDoTreino(treino), Letra.corpo.copy(peso = 700))
        }
    }
}

@Composable
internal fun Vitais(registros: Registros, dia: String, mudarDia: (String) -> Unit, ir: (String) -> Unit) {
    val cores = LocalCores.current
    Colunas {
        Inteira {
            Titulo(t("Informações Vitais"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CartaoVital(registros, dia, "fc", t("Frequência cardíaca"), "bpm", cores.terciario, Modifier.weight(1f)) { ir("fc") }
            CartaoVital(registros, dia, "hr", t("Batimentos no sono"), "bpm", cores.terciario, Modifier.weight(1f)) { ir("medida/hr") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CartaoVital(registros, dia, "spo2", t("Oxigênio no sangue"), "%", cores.primario, Modifier.weight(1f)) { ir("medida/spo2") }
            CartaoVital(registros, dia, "weight", t("Peso"), Unidades.uKg, cores.primario, Modifier.weight(1f), 1) { ir("weight") }
        }
        CartaoVital(registros, dia, "load", t("Carga de cardio"), t("pontos"), cores.terciario, Modifier.fillMaxWidth()) { ir("carga") }
        AtalhosDaConexao(registros, "vitais", ir)
    }
}

@Composable
private fun CartaoVital(
    registros: Registros, dia: String, chave: String, titulo: String, unidade: String, cor: Color, modifier: Modifier,
    casas: Int = 0, abrir: (() -> Unit)? = null
) {
    val cores = LocalCores.current
    fun converte(v: Double?) = if (chave == "weight") Unidades.kg(v) else v
    val serie = registros.ultimos(chave, dia, 14).map { it.first to converte(it.second)!! }
    val atual = converte(registros.valor(chave, dia))
    val anteriores = serie.dropLast(1).map { it.second }
    val comparacao = when {
        atual == null -> t("Sem registro")
        anteriores.isEmpty() -> t("Primeiro registro")
        else -> {
            val diferenca = atual - anteriores.average()
            if (abs(diferenca) < if (casas > 0) 0.05 else 0.5) t("Na sua média")
            else "${if (diferenca > 0) "↑" else "↓"} ${num(abs(diferenca), casas)} ${if (diferenca > 0) t("acima") else t("abaixo")}"
        }
    }
    val toque = if (abrir != null) Modifier.clickable(onClick = abrir) else Modifier
    Column(
        modifier.height(236.dp).clip(RoundedCornerShape(28.dp)).background(cores.tingido(cor)).then(toque)
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp)
    ) {
        Texto(titulo, Letra.widget.copy(linha = 20f), cor, Modifier.height(40.dp), linhas = 2)
        Texto(
            buildAnnotatedString {
                append(num(atual, casas))
                withStyle(SpanStyle(fontSize = 14.sp)) { append(" $unidade") }
            },
            Letra(36f, 40f, 800), modifier = Modifier.padding(top = 6.dp)
        )
        Texto(
            comparacao, Letra(11f, 20f, 600),
            modifier = Modifier.padding(top = 6.dp).background(cor.copy(alpha = 0.18f), RoundedCornerShape(999.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
            linhas = 1
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Linha(serie.map { it.second }, cor, Modifier.fillMaxWidth().height(52.dp))
        }
        Texto(serie.lastOrNull()?.let { dataMedia(it.first) }.orEmpty(), Letra(11f, 20f, 400), modifier = Modifier.padding(top = 6.dp))
    }
}


@Composable
internal fun Nutricao(registros: Registros, dia: String, agua: (Int) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val hoje = LocalDate.now().toString()
    val bebida = registros.agua(hoje)
    val alvo = registros.metaAgua()
    val parte = if (alvo > 0) bebida.toFloat() / alvo else 0f
    var calculo by remember { mutableStateOf(false) }
    var editarMeta by remember { mutableStateOf(false) }
    var metaTexto by remember(alvo) { mutableStateOf(alvo.toString()) }
    Colunas {
        Inteira { Titulo(t("Nutrição")) }
        Cartao {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Texto(t("Hidratação"), Letra.cartao, modifier = Modifier.weight(1f))
                Texto(t("Informações"), Letra.botao, cores.primario, Modifier.clickable { ir("agua") }.padding(8.dp))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(132.dp, 172.dp), contentAlignment = Alignment.BottomCenter) {
                    Gota(parte, cores.primario, Modifier.fillMaxSize())
                    Texto(
                        "${(parte * 100).roundToInt()}%", Letra(20f, 24f, 800),
                        modifier = Modifier.padding(bottom = 40.dp).background(cores.cartao, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
                Column(Modifier.weight(1f).padding(start = 20.dp)) {
                    Texto(num(bebida.toDouble()), Letra(57f, 60f, 850), cores.primario)
                    Texto(t("ml hoje"), cor = cores.sobreRecipiente)
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Texto(t("Meta"), cor = cores.sobreRecipiente)
                        Spacer(Modifier.width(8.dp))
                        Texto(
                            "${num(alvo.toDouble())} ml", Letra.corpo.copy(peso = 850), cores.sobreRecipiente,
                            Modifier.background(cores.recipiente, RoundedCornerShape(999.dp)).clickable { editarMeta = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                            linhas = 1
                        )
                    }
                }
            }
            val copos = coposDaAgua(registros)
            copos.chunked(2).forEach { linha ->
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    linha.forEach { copo ->
                        BotaoTonal(copo.first, Modifier.weight(1f), "${copo.second} ml", Simbolos.MAIS) { agua(copo.second) }
                    }
                    if (linha.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotaoTonal(t("Desfazer %d ml", copos.first().second), Modifier.weight(1f)) { agua(-copos.first().second) }
                BotaoTonal(t("Editar copos"), Modifier.weight(1f)) { ir("agua") }
            }
        }
        if (editarMeta) Cartao {
            Texto(t("Meta diária de água"), Letra.cartao)
            BasicTextField(
                metaTexto, { metaTexto = it.filter(Char::isDigit).take(4) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                textStyle = TextStyle(color = cores.texto),
                cursorBrush = SolidColor(cores.primario),
                decorationBox = { inner ->
                    Column {
                        Texto(t("Meta (ml)"), Letra.nota, cores.suave)
                        inner()
                    }
                }
            )
            val metaNumero = metaTexto.toIntOrNull()
            Texto(
                if (metaNumero != null && metaNumero in 500..6000) t("cerca de %d copos de 200 ml", (metaNumero / 200.0).roundToInt())
                else t("Use um valor entre 500 e 6.000 ml."),
                Letra.nota, cores.suave, Modifier.padding(top = 6.dp)
            )
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1500, 2000, 2500, 3000).forEach { valor ->
                    BotaoTonal(valor.toString(), Modifier.weight(1f)) { metaTexto = valor.toString() }
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotaoTonal("−100", Modifier.weight(1f)) { metaTexto = ((metaTexto.toIntOrNull() ?: alvo) - 100).coerceIn(500, 6000).toString() }
                BotaoTonal("+100", Modifier.weight(1f)) { metaTexto = ((metaTexto.toIntOrNull() ?: alvo) + 100).coerceIn(500, 6000).toString() }
            }
            BotaoTonal(t("Calcular pela minha rotina"), Modifier.fillMaxWidth().padding(top = 8.dp)) { editarMeta = false; calculo = true }
            BotaoTonal(t("Salvar"), Modifier.fillMaxWidth().padding(top = 8.dp), preenchido = true) {
                val nova = metaTexto.toIntOrNull()
                if (nova != null && nova in 500..6000) {
                    mudarEstado { estado ->
                        val agua = estado.optJSONObject("agua") ?: JSONObject().put("d", JSONObject())
                        agua.put("meta", nova)
                        estado.put("agua", agua)
                    }
                    editarMeta = false
                }
            }
            BotaoTonal(t("Cancelar"), Modifier.fillMaxWidth().padding(top = 8.dp)) { editarMeta = false }
        }
        ConviteDaAgua(registros, mudarEstado) { calculo = true }
        if (calculo) CalculoDaAgua(registros, mudarEstado) { calculo = false }
        val dias = registros.diasComAgua().take(5)
        if (dias.isNotEmpty()) Cartao {
            Texto(t("Últimos registros"), Letra.cartao)
            dias.forEachIndexed { i, d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texto(dataCompleta(d))
                    Texto("${num(registros.agua(d).toDouble())} ml")
                }
                if (i < dias.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(cores.linha))
            }
        }
        val peso = registros.ultimos("weight", hoje, 1).lastOrNull()
        if (peso != null) Composicao(registros, peso.first, peso.second) { ir("weight") }
        Cartao {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Texto(t("Gasto de energia"), Letra.cartao)
                Texto(dataCompleta(dia), Letra.nota, cores.suave)
            }
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cores.alto).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp).background(cores.recipiente, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Simbolo(Simbolos.CHAMA, cores.sobreRecipiente, 24.dp)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Texto(t("Ativas"), Letra.botao)
                    Texto(t("Movimento e exercícios"), Letra.nota, cores.suave)
                }
                Texto(registros.valor("kcal", dia)?.let { "${num(Unidades.kcal(it))} ${Unidades.uKcal}" } ?: "–", Letra.botao)
            }
            val basal = metabolismoBasal(registros, dia) ?: registros.numero("basal", dia)?.toInt()
            val ativas = registros.valor("kcal", dia)
            Linha2(t("Em repouso"), basal?.let { "${num(Unidades.kcal(it.toDouble()))} ${Unidades.uKcal}" } ?: "–", Modifier.padding(top = 8.dp))
            Texto(if (basal == null) t("Complete o perfil para estimar") else t("Estimativa pelo seu perfil"), Letra.nota, cores.suave)
            if (basal != null && ativas != null) Linha2(t("Total do dia"), "${num(Unidades.kcal(ativas + basal))} ${Unidades.uKcal}")
        }
        AtalhosDaConexao(registros, "nutri", ir)
    }
}

internal fun coposDaAgua(registros: Registros): List<Pair<String, Int>> {
    val lista = registros.estado.optJSONArray("aguaQtd")
    val lidos = if (lista == null) emptyList() else (0 until lista.length()).mapNotNull { i ->
        val item = lista.optJSONObject(i) ?: return@mapNotNull null
        val ml = item.optInt("ml")
        if (ml in 50..2000) item.optString("nome").ifBlank { "Dose" } to ml else null
    }
    return lidos.ifEmpty { listOf("Copo" to 200, "Garrafa" to 500) }
}

@Composable
private fun Composicao(registros: Registros, dia: String, kg: Double, abrir: () -> Unit = {}) {
    val cores = LocalCores.current
    val imc = registros.imc(kg)
    val adulto = registros.idade(data(dia) ?: LocalDate.now())?.let { it in 20..59 } == true
    val classe = if (imc == null || !adulto) null else when {
        imc < 18.5 -> t("Baixo peso") to cores.atencao
        imc < 25 -> t("Peso adequado") to cores.bom
        imc < 30 -> t("Sobrepeso") to cores.atencao
        else -> t("Obesidade") to cores.erro
    }
    Cartao(abrir = abrir) {
        Texto(t("Composição corporal"), Letra.cartao)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Texto(t("Peso em %s", dataCompleta(dia)), Letra.nota, cores.suave)
                Texto("${num(Unidades.kg(kg), 1)} ${Unidades.uKg}", Letra.numero(32f).copy(peso = 850, largura = 115f))
            }
            if (imc != null) Column(horizontalAlignment = Alignment.End) {
                Texto(t("IMC deste peso"), Letra.nota, cores.suave)
                Texto(num(imc, 1), Letra.numero(32f).copy(peso = 850, largura = 115f), classe?.second ?: cores.texto)
            }
        }
        if (classe != null) Texto(classe.first, Letra.botao, classe.second)
        if (imc != null) {
            Canvas(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp).height(16.dp)) {
                val vao = 3.dp.toPx()
                val faixas = listOf(3.5f to Color(0xFFC9960C), 6.5f to Color(0xFF2EA043), 5f to Color(0xFFE8710A), 5f to Color(0xFFD92D45))
                var x = 0f
                faixas.forEachIndexed { i, (largura, cor) ->
                    val w = largura / 20f * size.width
                    val sobra = if (i < faixas.lastIndex) vao else 0f
                    drawRoundRect(cor, Offset(x, 3.dp.toPx()), Size(w - sobra, 10.dp.toPx()), CornerRadius(4.dp.toPx()))
                    x += w
                }
                val marca = ((imc - 15) / 20).toFloat().coerceIn(0f, 1f) * size.width
                drawRoundRect(cores.texto, Offset(marca - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height), CornerRadius(1.5.dp.toPx()))
            }
        }
    }
}

@Composable
private fun Gota(parte: Float, cor: Color, modifier: Modifier) {
    val nivel by androidx.compose.animation.core.animateFloatAsState(parte.coerceIn(0f, 1f), LocalFisica.current.lenta(), label = "agua")
    var tempo by remember { mutableLongStateOf(0L) }
    val fisica = LocalFisica.current
    LaunchedEffect(fisica.ligada) {
        if (fisica.ligada) while (true) androidx.compose.runtime.withFrameMillis { tempo = it }
    }
    Canvas(modifier) {
        val gota = PathParser().parsePathString("M66 0C92 36 132 74 132 108a66 64 0 0 1-132 0C0 74 40 36 66 0Z").toPath()
        scale(size.width / 132f, size.height / 172f, pivot = Offset.Zero) {
            drawPath(gota, cor.copy(alpha = 0.16f))
            clipPath(gota) {
                val cheio = 172f * nivel
                val topo = 172f - cheio
                drawRect(cor, Offset(0f, topo), Size(132f, cheio))
                val onda = androidx.compose.ui.graphics.Path()
                val fase = if (fisica.ligada) (tempo % 4000) / 4000f * 50f else 0f
                onda.moveTo(-50f, topo)
                var x = -50f
                while (x <= 182f) {
                    val y = topo + 5f * kotlin.math.sin(((x + fase) / 50f) * (2f * Math.PI.toFloat()))
                    onda.lineTo(x, y)
                    x += 2f
                }
                onda.lineTo(182f, 172f)
                onda.lineTo(-50f, 172f)
                onda.close()
                drawPath(onda, cor)
            }
        }
    }
}

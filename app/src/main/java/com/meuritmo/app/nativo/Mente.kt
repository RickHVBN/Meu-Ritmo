package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

private val emocoes = listOf(
    "calmo" to "Calmo", "ansioso" to "Ansioso", "grato" to "Grato", "cansado" to "Cansado", "irritado" to "Irritado",
    "animado" to "Animado", "triste" to "Triste", "focado" to "Focado", "leve" to "Leve", "sobrecarregado" to "Sobrecarregado"
)
private val causas = listOf(
    "sono" to "Sono", "trabalho" to "Trabalho ou estudo", "treino" to "Treino", "pessoas" to "Pessoas",
    "saude" to "Saúde", "alimentacao" to "Alimentação", "tela" to "Tempo de tela", "clima" to "Clima", "nada" to "Nada em especial"
)
private val notasDeHumor = listOf("", "péssimo", "mal", "ok", "bem", "ótimo")
private val humorDoBroto = mapOf(1 to "alerta", 2 to "sono", 3 to "calmo", 4 to "feliz", 5 to "feliz")
private val duracoes = listOf(1, 3, 5, 10)

private data class Exercicio(val id: String, val nome: String, val tag: String, val humor: String, val fases: List<Pair<String, Int>>)

private val exercicios = listOf(
    Exercicio("caixa", "Em caixa", "Relaxamento", "calmo", listOf("Inspire" to 4, "Segure" to 4, "Solte" to 4, "Segure" to 4)),
    Exercicio("expira", "Expiração longa", "Sono", "sono", listOf("Inspire" to 4, "Segure" to 7, "Solte" to 8)),
    Exercicio("igual", "Igual", "Foco", "coach", listOf("Inspire" to 5, "Solte" to 5)),
    Exercicio("livre", "Personalizado", "Seu ritmo", "neutro", emptyList())
)

private fun menteDe(estado: JSONObject): JSONObject {
    val atual = estado.optJSONObject("mente") ?: JSONObject()
    if (atual.optJSONArray("h") == null) atual.put("h", JSONArray())
    if (atual.optJSONArray("s") == null) atual.put("s", JSONArray())
    val min = atual.optJSONObject("min") ?: JSONObject()
    listOf("caixa", "expira", "igual", "livre").forEach { if (!min.has(it)) min.put(it, 5) }
    atual.put("min", min)
    val padrao = atual.optJSONArray("padrao")
    if (padrao == null || padrao.length() != 4) atual.put("padrao", JSONArray().put(4).put(0).put(6).put(0))
    return atual
}

private fun humoresDoDia(mente: JSONObject, dia: String): List<JSONObject> {
    val lista = mente.optJSONArray("h") ?: return emptyList()
    return (0 until lista.length()).mapNotNull { lista.optJSONObject(it) }.filter { it.optString("d") == dia }
}

private fun sessoesDoDia(mente: JSONObject, dia: String): List<JSONObject> {
    val lista = mente.optJSONArray("s") ?: return emptyList()
    return (0 until lista.length()).mapNotNull { lista.optJSONObject(it) }.filter { it.optString("d") == dia }
}

private fun nomesDe(ids: JSONArray?, lista: List<Pair<String, String>>): List<String> {
    if (ids == null) return emptyList()
    return (0 until ids.length()).mapNotNull { i -> lista.firstOrNull { it.first == ids.optString(i) }?.second?.let { t(it) } }
}

private fun fasesDe(ex: Exercicio, mente: JSONObject): List<Pair<String, Int>> {
    val brutas = if (ex.id != "livre") ex.fases else {
        val p = mente.optJSONArray("padrao") ?: JSONArray()
        listOf("Inspire" to p.optInt(0, 4), "Segure" to p.optInt(1, 0), "Solte" to p.optInt(2, 6), "Segure" to p.optInt(3, 0))
    }
    val vivas = brutas.filter { it.second > 0 }
    return vivas.ifEmpty { listOf("Inspire" to 4, "Solte" to 4) }
}

private fun cap(texto: String) = texto.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Idioma.locale()) else it.toString() }

@Composable
internal fun Mente(
    registros: Registros, dia: String, mudarDia: (String) -> Unit, ir: (String) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit
) {
    val mente = menteDe(registros.estado)
    val humor = humoresDoDia(mente, dia).lastOrNull()
    val sessoes = sessoesDoDia(mente, dia)
    val ultima = sessoes.lastOrNull()
    val hoje = LocalDate.now().toString()
    val convite = dia == hoje || dia == registros.ultimoDia
    val semana = seteDias(LocalDate.now().toString())
    val daSemana = semana.mapNotNull { d -> humoresDoDia(mente, d).lastOrNull() }
    val ruins = daSemana.count { it.optInt("nota") <= 2 }
    val bons = daSemana.count { it.optInt("nota") >= 4 }
    val falaBroto = when {
        daSemana.isEmpty() -> t("Oi! Como você está hoje? Se quiser, me conta.")
        ruins > bons -> t("Os últimos dias pesaram um pouco, né? Vamos respirar juntos.")
        else -> t("Que bom te ver. Vamos tirar um minutinho para respirar?")
    }
    val emo = humor?.let { nomesDe(it.optJSONArray("emos"), emocoes).firstOrNull() }.orEmpty()
    val subHumor = if (humor != null) cap(t(notasDeHumor[humor.optInt("nota")])) + if (emo.isNotEmpty()) " · $emo" else ""
    else t("Como você está se sentindo?")
    val subAr = when {
        ultima != null -> "${ultima.optString("nome")} · ${ultima.optInt("min")} min"
        convite -> t("Respire fundo.")
        else -> t("Nenhuma sessão gravada.")
    }
    val humoresDoDia = humoresDoDia(mente, dia).size

    Colunas {
        Inteira {
            Titulo(t("Consciência Plena"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
        }
        CartaoDaMeditacao(falaBroto, ultima != null) { ir("mente/resp") }
        Bloco {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(LocalCores.current.cartao).padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
            ) {
                Texto(t("Atividades"), Letra.cartao, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp))
                LinhaDaAtividade(subHumor, t(if (humor != null) "Humor" else "Verificação de humor"), humoresDoDia, iconeHumor = true, humorRegistrado = humor != null) { ir("mente/humor") }
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(LocalCores.current.linha))
                LinhaDaAtividade(subAr, t("Exercício respiração"), sessoes.size, iconeHumor = false, humorRegistrado = false) { ir("mente/resp") }
            }
        }
        CartaoDoEstresse(registros, dia) { ir("estresse") }
        HumorEEstilo(registros, mente, dia, ir)
        AtalhosDaConexao(registros, "mente", ir)
    }
}

@Composable
private fun CartaoDaMeditacao(fala: String, feita: Boolean, abrir: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0xFF4A3D86)).clickable(onClick = abrir).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Broto("medita", 84.dp, descricao = fala)
            Texto(
                fala, Letra(14f, 20f, 500), Color.White,
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0x2BFFFFFF)).padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        Column(
            Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x1FFFFFFF)).padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Texto(t(if (feita) "Respiração feita" else "Atividade futura"), Letra(14f, 20f, 700), Color.White)
            Texto(t(if (feita) "Toque se quiser fazer de novo." else "Toque para escolher o ritmo."), Letra(14f, 20f, 400), Color.White.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun LinhaDaAtividade(apoio: String, titulo: String, quantos: Int, iconeHumor: Boolean, humorRegistrado: Boolean, abrir: () -> Unit) {
    val cores = LocalCores.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = abrir).heightIn(min = 76.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (iconeHumor) IconeDoHumor(humorRegistrado) else IconeDaRespiracao()
        Column(Modifier.weight(1f)) {
            Texto(titulo, Letra(16f, 22f, 650))
            Texto(apoio, Letra(14f, 20f, 400), cores.suave)
        }
        if (quantos > 0) Box(
            Modifier.heightIn(min = 28.dp).clip(RoundedCornerShape(999.dp)).background(cores.primario).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) { Texto(quantos.toString(), Letra(14f, 18f, 750), cores.sobrePrimario) }
    }
}

@Composable
private fun IconeDoHumor(registrado: Boolean) {
    Canvas(Modifier.size(48.dp)) {
        if (registrado) {
            drawCircle(Color(0xFFF6C445), size.minDimension * 16f / 48f)
            drawCircle(Color(0xFF3A2A00), 2.2.dp.toPx(), Offset(size.width * 18f / 48f, size.height * 21f / 48f))
            drawCircle(Color(0xFF3A2A00), 2.2.dp.toPx(), Offset(size.width * 30f / 48f, size.height * 21f / 48f))
            val boca = androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 16f / 48f, size.height * 26f / 48f)
                quadraticTo(size.width * 24f / 48f, size.height * 34f / 48f, size.width * 32f / 48f, size.height * 26f / 48f)
            }
            drawPath(boca, Color(0xFF3A2A00), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
        } else {
            drawCircle(Color(0xFFE8A87C), size.minDimension * 20f / 48f)
            val arco = androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 10f / 48f, size.height * 30f / 48f)
                cubicTo(size.width * 16f / 48f, size.height * 22f / 48f, size.width * 32f / 48f, size.height * 22f / 48f, size.width * 38f / 48f, size.height * 30f / 48f)
            }
            drawPath(arco, Color(0xFFC0562A), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            val cima = androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width * 14f / 48f, size.height * 22f / 48f)
                cubicTo(size.width * 18f / 48f, size.height * 16f / 48f, size.width * 30f / 48f, size.height * 16f / 48f, size.width * 34f / 48f, size.height * 22f / 48f)
            }
            drawPath(cima, Color(0xFFC0562A), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun IconeDaRespiracao() {
    Canvas(Modifier.size(48.dp)) {
        drawCircle(Color(0xFF7E57C2), size.minDimension * 12f / 48f, Offset(size.width * 20f / 48f, size.height * 24f / 48f))
        drawCircle(Color(0xFFB39DDB), size.minDimension * 12f / 48f, Offset(size.width * 30f / 48f, size.height * 24f / 48f))
    }
}

@Composable
private fun HumorEEstilo(registros: Registros, mente: JSONObject, dia: String, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val ds = seteDias(LocalDate.now().toString())
    val hum = ds.mapNotNull { d -> humoresDoDia(mente, d).lastOrNull() }
    val pct = (1..5).map { n -> if (hum.isEmpty()) 0 else (hum.count { it.optInt("nota") == n } * 100f / hum.size).roundToInt() }
    fun serie(chave: String) = ds.map { registros.valor(chave, it) }
    fun media(v: List<Double?>) = v.filterNotNull().takeIf { it.isNotEmpty() }?.average()
    val sono = serie("sleep")
    val ativo = serie("min")
    val est = serie("stress")
    val ms = media(sono)
    val ma = media(ativo)
    val me = media(est)
    val metaMin = registros.meta("min")
    val nomes = listOf("Péssimo", "Ruim", "Neutro", "Bom", "Ótimo")
    Cartao {
        Texto(t("Humor e estilo de vida"), Letra.cartao)
        Texto(t("Seu sono, tempo ativo e estresse nos últimos 7 dias, ao lado do humor."), Letra.apoio, cores.suave, Modifier.padding(top = 2.dp, bottom = 12.dp))
        Texto(t("Humor"), Letra(16f, 22f, 700), modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            (5 downTo 1).forEach { n ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    CaraDeHumor(n, Modifier.size(22.dp), corDoHumor(n))
                    Texto("${pct[n - 1]}%", Letra(14f, 18f, 700))
                }
            }
        }
        BarrasDeHumor(ds.map { d -> humoresDoDia(mente, d).lastOrNull()?.optInt("nota") }, Modifier.fillMaxWidth().height(80.dp))
        EixoDosDias(ds, dia)
        if (hum.isEmpty()) {
            Espaco()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(2.dp, cores.linha, RoundedCornerShape(20.dp)).clickable { ir("mente/humor") }
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { Texto(t("Registrar humor"), Letra.botao) }
        }
        Texto(t("Tempo de sono"), Letra(16f, 22f, 700), modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
        Texto(if (ms == null) t("Sem registros") else t("%s / dia", duracaoDaVida(ms)), Letra.apoio, cores.suave, Modifier.padding(bottom = 10.dp))
        BarrasDaVida(sono, Color(0xFF8F7BFF), 10.0, 7.0, 9.0, Modifier.fillMaxWidth().height(110.dp))
        EixoDosDias(ds, dia)
        Texto(t("Tempo ativo"), Letra(16f, 22f, 700), modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
        Texto(if (ma == null) t("Sem registros") else t("%s / dia", duracaoDaVida(ma / 60.0)), Letra.apoio, cores.suave, Modifier.padding(bottom = 10.dp))
        BarrasDaVida(ativo, Color(0xFF62D148), metaMin * 1.6, metaMin, metaMin * 1.5, Modifier.fillMaxWidth().height(110.dp))
        EixoDosDias(ds, dia)
        Texto(t("Estresse"), Letra(16f, 22f, 700), modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
        Texto(
            if (me == null) t("Sem registros")
            else t("%s / dia", t(if (me < 40) "Baixo" else if (me < 60) "Moderado" else "Alto")),
            Letra.apoio, cores.suave, Modifier.padding(bottom = 10.dp)
        )
        LinhaDoEstresse(est, Modifier.fillMaxWidth().height(104.dp))
        EixoDosDias(ds, dia)
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp))) {
                drawRect(cores.suave.copy(alpha = 0.35f))
            }
            Texto(
                t("Valor recomendado: sono de 7 a 9 h e, no tempo ativo, a partir da sua meta de %s min.", num(metaMin)),
                Letra.apoio, cores.suave, Modifier.weight(1f)
            )
        }
    }
}

private fun duracaoDaVida(horas: Double): String {
    val m = (horas * 60).roundToInt()
    return "${m / 60} h e ${m % 60} min"
}

private fun corDoHumor(nota: Int) = when (nota) {
    1 -> Color(0xFFFF8A80)
    2 -> Color(0xFFFFB26B)
    3 -> Color(0xFFFFD966)
    4 -> Color(0xFFA8DC7A)
    else -> Color(0xFF7FC4FF)
}

@Composable
internal fun TelaHumor(
    registros: Registros, dia: String, voltar: () -> Unit, ir: (String) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit
) {
    var passo by rememberSaveable { mutableIntStateOf(0) }
    var nota by rememberSaveable { mutableIntStateOf(0) }
    val emos = remember { mutableStateListOf<String>() }
    val causasMarcadas = remember { mutableStateListOf<String>() }
    var texto by rememberSaveable { mutableStateOf("") }
    var pronto by rememberSaveable { mutableStateOf(false) }
    val cores = LocalCores.current

    fun salvar() {
        mudarEstado { estado ->
            val mente = menteDe(estado)
            val lista = mente.optJSONArray("h") ?: JSONArray()
            lista.put(
                JSONObject().put("d", dia).put("nota", nota)
                    .put("emos", JSONArray(emos.toList()))
                    .put("causas", JSONArray(causasMarcadas.toList()))
                    .put("txt", texto.take(280))
            )
            val cortada = JSONArray()
            val inicio = max(0, lista.length() - 400)
            for (i in inicio until lista.length()) cortada.put(lista.get(i))
            mente.put("h", cortada)
            estado.put("mente", mente)
        }
        pronto = true
    }

    Colunas(colunas = 1) {
        Inteira {
            Voltar(t("Voltar")) {
                when {
                    pronto -> voltar()
                    passo > 0 -> passo--
                    else -> voltar()
                }
            }
            if (!pronto) Texto(t("%d de 3", passo + 1), Letra.nota, cores.suave, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        if (pronto) HumorPronto(nota, emos.toList(), causasMarcadas.toList(), texto, ir, voltar)
        else when (passo) {
            0 -> {
                Titulo(t("Como você está se sentindo?"))
                Paragrafo(t("Escolha o que chega mais perto de agora. Não tem resposta errada."))
                Espaco()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { n ->
                        val on = nota == n
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) cores.recipiente else cores.cartao)
                                .clickable { nota = n }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CaraDeHumor(n, Modifier.size(36.dp))
                            Texto(cap(t(notasDeHumor[n])), Letra.nota, if (on) cores.sobreRecipiente else cores.suave)
                        }
                    }
                }
                Espaco()
                BotaoTonal(t("Continuar"), Modifier.fillMaxWidth(), preenchido = true) { if (nota > 0) passo = 1 }
            }
            1 -> {
                Titulo(t("Quais emoções descrevem melhor?"))
                Paragrafo(t("Pode marcar mais de uma, ou seguir sem marcar."))
                Espaco()
                FichasMarcadas(emocoes, emos)
                Espaco()
                BotaoTonal(t("Continuar"), Modifier.fillMaxWidth(), preenchido = true) { passo = 2 }
            }
            else -> {
                Titulo(t("O que está fazendo você se sentir assim?"))
                Paragrafo(t("Marque o que pesou hoje. Se quiser, escreve uma frase."))
                Espaco()
                FichasMarcadas(causas, causasMarcadas)
                Espaco()
                BasicTextField(
                    texto, { texto = it.take(280) },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cores.alto).padding(16.dp),
                    textStyle = TextStyle(color = cores.texto, fontSize = 16.sp),
                    cursorBrush = SolidColor(cores.primario),
                    decorationBox = { campo ->
                        if (texto.isEmpty()) Texto(t("Opcional. O que aconteceu?"), cor = cores.suave)
                        campo()
                    }
                )
                Espaco()
                BotaoTonal(t("Salvar"), Modifier.fillMaxWidth(), preenchido = true) { salvar() }
            }
        }
    }
}

@Composable
private fun HumorPronto(nota: Int, emos: List<String>, causasIds: List<String>, texto: String, ir: (String) -> Unit, voltar: () -> Unit) {
    val humor = if (nota >= 4) "feliz" else "medita"
    val (titulo, frase) = when {
        nota <= 2 -> t("Obrigado por me contar") to t("Dias assim acontecem. Que tal respirar um pouco comigo?")
        nota == 3 -> t("Anotado") to t("Um minuto de pausa pode cair bem.")
        else -> t("Que bom saber!") to t("Aproveite esse momento com calma.")
    }
    CartaoFalante(humor, titulo) {
        Texto(titulo, Letra.cartao, Color.White)
        Texto(frase, Letra.apoio, Color.White.copy(alpha = 0.9f))
    }
    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CaraDeHumor(nota, Modifier.size(40.dp))
            Column {
                Texto(t("Seu humor"), Letra.nota, LocalCores.current.suave)
                Texto(cap(t(notasDeHumor[nota])), Letra.cartao)
            }
        }
        val sentindo = emos.mapNotNull { id -> emocoes.firstOrNull { it.first == id }?.second }.map { t(it) }
        val pesou = causasIds.mapNotNull { id -> causas.firstOrNull { it.first == id }?.second }.map { t(it) }
        if (sentindo.isNotEmpty()) {
            Espaco()
            Texto(t("Sentindo"), Letra.botao)
            Texto(sentindo.joinToString(" · "), Letra.apoio, LocalCores.current.suave)
        }
        if (pesou.isNotEmpty()) {
            Espaco()
            Texto(t("O que pesou"), Letra.botao)
            Texto(pesou.joinToString(" · "), Letra.apoio, LocalCores.current.suave)
        }
        if (texto.isNotBlank()) {
            Espaco()
            Texto(t("Você escreveu"), Letra.botao)
            Texto(texto, Letra.apoio)
        }
    }
    if (nota == 1) Aviso(t("Se estiver difícil demais, o CVV atende de graça no 188, a qualquer hora."))
    Espaco()
    if (nota <= 3) BotaoTonal(t("Respirar agora"), Modifier.fillMaxWidth(), preenchido = true) { ir("mente/resp") }
    Espaco(8.dp)
    BotaoTonal(t("Concluir"), Modifier.fillMaxWidth(), preenchido = nota > 3) { voltar() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FichasMarcadas(opcoes: List<Pair<String, String>>, marcadas: MutableList<String>) {
    val cores = LocalCores.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opcoes.forEach { (id, nome) ->
            val on = id in marcadas
            Texto(
                t(nome), Letra.botao, if (on) cores.sobrePrimario else cores.texto,
                Modifier.clip(RoundedCornerShape(999.dp)).background(if (on) cores.primario else cores.cartao)
                    .clickable { if (on) marcadas.remove(id) else marcadas.add(id) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
internal fun TelaExercicios(registros: Registros, dia: String, voltar: () -> Unit, ir: (String) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val mente = menteDe(registros.estado)
    val feitas = sessoesDoDia(mente, dia)
    Colunas {
        Inteira {
            Voltar(t("Consciência Plena"), voltar)
            Titulo(t("Exercício de respiração"))
            Paragrafo(t("Toque o ritmo para começar. O Broto cresce na inspiração."))
        }
        exercicios.forEach { ex ->
            val fases = fasesDe(ex, mente)
            val min = mente.optJSONObject("min")?.optInt(ex.id, 5) ?: 5
            val apoio = if (ex.id == "livre") "${fases.joinToString("-") { it.second.toString() }} · $min min · ${t(ex.tag)}"
            else "${fases.joinToString("-") { it.second.toString() }} · ${t(ex.tag)}"
            Cartao(abrir = { ir("mente/player/${ex.id}") }) {
                Texto(t(ex.nome), Letra.cartao)
                Texto(apoio, Letra.apoio, LocalCores.current.suave)
                Espaco()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotaoTonal(t("Começar"), preenchido = true) { ir("mente/player/${ex.id}") }
                    if (ex.id == "livre") BotaoTonal(t("Ajustar")) { ir("mente/livre") }
                    else BotaoTonal("$min min") {
                        mudarEstado { estado ->
                            val m = menteDe(estado)
                            val mins = m.optJSONObject("min") ?: JSONObject()
                            val atual = mins.optInt(ex.id, 5)
                            mins.put(ex.id, duracoes[(duracoes.indexOf(atual).coerceAtLeast(0) + 1) % duracoes.size])
                            m.put("min", mins)
                            estado.put("mente", m)
                        }
                    }
                }
            }
        }
        Bloco {
            SaibaMais(t("Como cada um funciona")) {
                Paragrafo(t("Em caixa. Quatro tempos iguais. Serve para desacelerar."))
                Paragrafo(t("Expiração longa. Soltar o ar leva o dobro. Ajuda na hora de dormir."))
                Paragrafo(t("Igual. Entra e sai no mesmo tempo. Bom para retomar o foco."))
                Paragrafo(t("Personalizado. Você escolhe os segundos de cada fase."))
            }
            if (feitas.isEmpty()) Paragrafo(t("Nenhuma sessão neste dia."))
            else {
                Secao(t("Neste dia"))
                feitas.forEach { s -> Linha2(s.optString("nome"), t("%d min", s.optInt("min"))) }
            }
        }
    }
}

@Composable
internal fun TelaRitmoLivre(registros: Registros, voltar: () -> Unit, ir: (String) -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val mente = menteDe(registros.estado)
    val padrao = (0..3).map { mente.optJSONArray("padrao")?.optInt(it) ?: listOf(4, 0, 6, 0)[it] }
    val nomes = listOf("Inspire", "Segure", "Solte", "Segure de novo")
    val min = mente.optJSONObject("min")?.optInt("livre", 5) ?: 5
    Colunas(colunas = 1) {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Seu ritmo"))
            Paragrafo(t("Zero pula a fase. O Broto segue só o que tiver tempo."))
        }
        Cartao {
            Texto(t("Padrão"), Letra.nota, LocalCores.current.suave)
            Texto(padrao.filter { it > 0 }.joinToString(" · ").ifEmpty { "—" }, Letra.cartao)
            val topo = padrao.maxOrNull()?.coerceAtLeast(1) ?: 1
            Row(Modifier.fillMaxWidth().height(72.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                padrao.forEach { segundos ->
                    Box(Modifier.weight(1f).height((8 + 56 * segundos / topo).dp).clip(RoundedCornerShape(8.dp)).background(LocalCores.current.primario))
                }
            }
        }
        nomes.forEachIndexed { i, nome ->
            Cartao {
                Passo("${padrao[i]} s", t(nome), {
                    mudarEstado { estado ->
                        val m = menteDe(estado)
                        val p = m.optJSONArray("padrao") ?: JSONArray()
                        p.put(i, (p.optInt(i) - 1).coerceIn(0, 12))
                        m.put("padrao", p)
                        estado.put("mente", m)
                    }
                }, {
                    mudarEstado { estado ->
                        val m = menteDe(estado)
                        val p = m.optJSONArray("padrao") ?: JSONArray()
                        p.put(i, (p.optInt(i) + 1).coerceIn(0, 12))
                        m.put("padrao", p)
                        estado.put("mente", m)
                    }
                })
            }
        }
        BotaoTonal(t("Começar"), Modifier.fillMaxWidth(), preenchido = true) { ir("mente/player/livre") }
        Espaco(8.dp)
        BotaoTonal(t("Duração · %d min", min), Modifier.fillMaxWidth()) {
            mudarEstado { estado ->
                val m = menteDe(estado)
                val mins = m.optJSONObject("min") ?: JSONObject()
                val atual = mins.optInt("livre", 5)
                mins.put("livre", duracoes[(duracoes.indexOf(atual).coerceAtLeast(0) + 1) % duracoes.size])
                m.put("min", mins)
                estado.put("mente", m)
            }
        }
    }
}

@Composable
internal fun TelaRespirar(registros: Registros, dia: String, id: String, voltar: () -> Unit, mudarEstado: ((JSONObject) -> Unit) -> Unit) {
    val mente = menteDe(registros.estado)
    val ex = exercicios.firstOrNull { it.id == id } ?: exercicios.first()
    val fases = fasesDe(ex, mente)
    val segundos = (mente.optJSONObject("min")?.optInt(ex.id, 5) ?: 5) * 60
    var rodando by rememberSaveable { mutableStateOf(false) }
    var acabou by rememberSaveable { mutableStateOf(false) }
    var inicio by rememberSaveable { mutableLongStateOf(0L) }
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var salvo by rememberSaveable { mutableStateOf(false) }
    val ciclo = fases.sumOf { it.second }.coerceAtLeast(1)
    val passado = if (!rodando) 0.0 else ((agora - inicio) / 1000.0).coerceAtLeast(0.0)
    val falta = (segundos - passado).coerceAtLeast(0.0)
    var resto = if (!rodando) 0.0 else passado % ciclo
    var indice = 0
    while (indice < fases.lastIndex && resto >= fases[indice].second) {
        resto -= fases[indice].second
        indice++
    }
    val fase = fases[indice]
    val qtd = if (!rodando || fase.second == 0) 0f else (resto / fase.second).toFloat()
    val suave = ((1 - cos(Math.PI * qtd)) / 2).toFloat()
    val escala = when {
        !rodando -> 1f
        fase.first == "Inspire" -> 0.92f + 0.16f * suave
        fase.first == "Solte" -> 1.08f - 0.16f * suave
        else -> 1f
    }

    LaunchedEffect(rodando) {
        while (rodando) {
            delay(40)
            agora = System.currentTimeMillis()
            if ((agora - inicio) / 1000.0 >= segundos) {
                rodando = false
                acabou = true
            }
        }
    }
    LaunchedEffect(acabou) {
        if (acabou && !salvo) {
            salvo = true
            mudarEstado { estado ->
                val m = menteDe(estado)
                val lista = m.optJSONArray("s") ?: JSONArray()
                lista.put(JSONObject().put("d", dia).put("ex", ex.id).put("nome", t(ex.nome)).put("min", max(1, (segundos / 60.0).roundToInt())))
                val cortada = JSONArray()
                val inicioLista = max(0, lista.length() - 400)
                for (i in inicioLista until lista.length()) cortada.put(lista.get(i))
                m.put("s", cortada)
                estado.put("mente", m)
            }
        }
    }

    val sopro = if (!rodando) 0.15f else if (fase.first == "Inspire") 0.15f + 0.7f * suave else if (fase.first == "Solte") 0.85f - 0.7f * suave else 0.5f
    Column(
        Modifier.fillMaxSize().background(Color(0xFF16141C)).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Texto(
            t("Fechar"), Letra.botao, Color.White,
            Modifier.align(Alignment.Start).clip(RoundedCornerShape(999.dp)).background(Color(0x1FFFFFFF)).clickable(onClick = voltar)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Texto(if (rodando) t(ex.nome) else fases.joinToString(" · ") { it.second.toString() }, Letra.apoio, Color.White.copy(alpha = 0.78f))
            Texto(
                when {
                    acabou -> t("Concluído")
                    rodando -> t(fase.first)
                    else -> t(ex.nome)
                },
                Letra(44f, 48f, 820, 128f, 100f), Color.White, Modifier.padding(top = 4.dp), alinhar = TextAlign.Center
            )
        }
        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val raio = size.minDimension * (0.34f + sopro * 0.12f)
                drawCircle(Color(0xFF8B78E6).copy(alpha = 0.18f + sopro * 0.28f), raio)
                if (rodando) drawArc(
                    Color.White.copy(alpha = 0.85f), -90f, 360f * qtd, false,
                    Offset(8.dp.toPx(), 8.dp.toPx()), Size(size.width - 16.dp.toPx(), size.height - 16.dp.toPx()),
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            Broto("medita", 200.dp, Modifier.graphicsLayer { scaleX = escala; scaleY = escala }, descricao = t(ex.nome))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (rodando) Texto("${(fase.second - resto).roundToInt().coerceAtLeast(1)}", Letra.numero(36f), Color.White)
            Texto(
                when {
                    acabou -> t("Você completou o exercício.")
                    rodando -> t("faltam %d s", falta.roundToInt())
                    else -> t("%d min", segundos / 60)
                },
                Letra.apoio, Color.White.copy(alpha = 0.86f)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 12.dp)) {
            Box(
                Modifier.widthIn(min = 220.dp).heightIn(min = 64.dp).clip(RoundedCornerShape(999.dp)).background(Color.White)
                    .clickable {
                        if (rodando) rodando = false
                        else {
                            acabou = false
                            salvo = false
                            inicio = System.currentTimeMillis()
                            agora = inicio
                            rodando = true
                        }
                    }.padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Texto(t(if (acabou) "Repetir" else if (rodando) "Parar" else "Começar"), Letra.botao.copy(peso = 800), Color(0xFF1B1B1F))
            }
            Texto(t("Pare se sentir tontura."), Letra.nota, Color.White.copy(alpha = 0.7f), Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun CaraDeHumor(nota: Int, modifier: Modifier, cor: Color = LocalCores.current.texto) {
    Canvas(modifier.semantics { contentDescription = cap(t(notasDeHumor.getOrElse(nota) { "" })) }) {
        val r = size.minDimension / 2
        drawCircle(cor.copy(alpha = 0.16f), r)
        val olhoY = size.height * 0.42f
        if (nota <= 2) {
            drawLine(cor, Offset(size.width * 0.30f, olhoY), Offset(size.width * 0.40f, olhoY), 3.dp.toPx(), StrokeCap.Round)
            drawLine(cor, Offset(size.width * 0.60f, olhoY), Offset(size.width * 0.70f, olhoY), 3.dp.toPx(), StrokeCap.Round)
        } else {
            drawCircle(cor, 2.4.dp.toPx(), Offset(size.width * 0.35f, olhoY))
            drawCircle(cor, 2.4.dp.toPx(), Offset(size.width * 0.65f, olhoY))
        }
        val pathBoca = androidx.compose.ui.graphics.Path()
        val y = size.height * 0.62f
        pathBoca.moveTo(size.width * 0.32f, y)
        val curva = when (nota) {
            1 -> y - size.height * 0.08f
            2 -> y
            3 -> y + size.height * 0.06f
            4 -> y + size.height * 0.12f
            else -> y + size.height * 0.16f
        }
        pathBoca.quadraticTo(size.width * 0.50f, curva, size.width * 0.68f, y)
        drawPath(pathBoca, cor, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun BarrasDeHumor(notas: List<Int?>, modifier: Modifier) {
    val cores = LocalCores.current
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        notas.forEach { n ->
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                if (n == null) Box(Modifier.size(8.dp).background(cores.linha, RoundedCornerShape(8.dp)))
                else Box(Modifier.width(16.dp).fillMaxHeight(n / 5f).background(corDoHumor(n), RoundedCornerShape(999.dp)))
            }
        }
    }
}

@Composable
private fun BarrasDaVida(valores: List<Double?>, cor: Color, teto: Double, de: Double, ate: Double, modifier: Modifier) {
    val cores = LocalCores.current
    val maximo = max(teto, valores.filterNotNull().maxOrNull() ?: 0.0)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val topo = size.height * (1f - (ate / maximo).toFloat().coerceIn(0f, 1f))
            val base = size.height * (1f - (de / maximo).toFloat().coerceIn(0f, 1f))
            drawRoundRect(
                cores.texto.copy(alpha = 0.12f),
                topLeft = Offset(0f, topo),
                size = androidx.compose.ui.geometry.Size(size.width, (base - topo).coerceAtLeast(0f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())
            )
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom) {
            valores.forEach { v ->
                Box(Modifier.weight(1f).fillMaxHeight().padding(bottom = 3.dp), contentAlignment = Alignment.BottomCenter) {
                    if (v == null) Box(Modifier.size(8.dp).background(cores.linha, RoundedCornerShape(8.dp)))
                    else {
                        val parte = max(0.06, v / maximo).toFloat().coerceAtMost(1f)
                        Box(Modifier.width(16.dp).fillMaxHeight(parte).background(cor, RoundedCornerShape(999.dp)))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).align(Alignment.BottomCenter).background(cores.linha))
    }
}

@Composable
private fun EixoDosDias(dias: List<String>, atual: String) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        dias.forEach { d ->
            Texto(
                d.takeLast(2).trimStart('0').ifEmpty { "0" },
                Letra(12f, 16f, 700),
                if (d == atual) LocalCores.current.primario else LocalCores.current.suave,
                Modifier.weight(1f),
                alinhar = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun LinhaDoEstresse(valores: List<Double?>, modifier: Modifier) {
    val cores = LocalCores.current
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val pontos = valores.mapIndexedNotNull { i, v ->
                v ?: return@mapIndexedNotNull null
                Offset((i + 0.5f) * size.width / valores.size, size.height * (1f - (v / 100.0).toFloat().coerceIn(0f, 1f)))
            }
            if (pontos.size > 1) {
                for (i in 0 until pontos.lastIndex) drawLine(cores.terciario, pontos[i], pontos[i + 1], 3.dp.toPx(), StrokeCap.Round)
            }
            pontos.forEach { p ->
                val v = valores[(p.x / size.width * valores.size).toInt().coerceIn(0, valores.lastIndex)] ?: return@forEach
                val tom = when {
                    v < 40 -> Color(0xFF5FD67A)
                    v < 60 -> Color(0xFFFFD84D)
                    else -> Color(0xFFFF9A4D)
                }
                drawCircle(tom, 5.dp.toPx(), p)
            }
        }
        Texto(t("Alto"), Letra(11f, 14f, 500), cores.suave, Modifier.align(Alignment.TopEnd))
        Texto(t("Relaxado"), Letra(11f, 14f, 500), cores.suave, Modifier.align(Alignment.BottomEnd))
    }
}

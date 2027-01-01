package com.meuritmo.app.nativo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Fundo dos cartões do Broto conforme o humor, como no HTML. */
internal fun corDoBroto(humor: String) = when (humor) {
    "feliz" -> Color(0xFF1D6B3B)
    "sono" -> Color(0xFF3D418F)
    "alerta" -> Color(0xFF8A4300)
    "coach" -> Color(0xFF9F1239)
    "neutro" -> Color(0xFF334155)
    else -> Color(0xFF1C5FA8)
}

private val vidroBranco = Color(0x2BFFFFFF)
private val linhaBranca = Color(0x1FFFFFFF)
private val destaqueOk = Color(0xFFFFE27A)

private enum class Ponta { Cima, Esquerda, Nenhuma }

/** Balão de fala do Broto. */
private fun Modifier.balao(ponta: Ponta, raio: Float = 16f, cor: Color = vidroBranco) = drawBehind {
    val r = raio.dp.toPx()
    drawRoundRect(cor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
    val t = 8.dp.toPx()
    val ponteiro = Path()
    when (ponta) {
        Ponta.Cima -> {
            ponteiro.moveTo(size.width / 2 - t, 0f)
            ponteiro.lineTo(size.width / 2, -t)
            ponteiro.lineTo(size.width / 2 + t, 0f)
        }
        Ponta.Esquerda -> {
            ponteiro.moveTo(0f, size.height / 2 - t)
            ponteiro.lineTo(-t, size.height / 2)
            ponteiro.lineTo(0f, size.height / 2 + t)
        }
        Ponta.Nenhuma -> return@drawBehind
    }
    ponteiro.close()
    drawPath(ponteiro, cor)
}

@Composable
private fun Seta(aberto: Boolean) {
    val giro by animateFloatAsState(if (aberto) 180f else 0f, LocalFisica.current.padrao(), label = "seta")
    Box(Modifier.size(40.dp).background(vidroBranco, CircleShape), contentAlignment = Alignment.Center) {
        Simbolo(Simbolos.KEYBOARD_ARROW_DOWN, Color.White, 24.dp, Modifier.graphicsLayer { rotationZ = giro })
    }
}

@Composable
private fun TextoBranco(texto: String, letra: Letra, modifier: Modifier = Modifier, alfa: Float = 1f, alinhar: TextAlign? = null) =
    Texto(texto, letra, Color.White.copy(alpha = alfa), modifier, alinhar)

@Composable
internal fun CartaoDoDia(
    resumo: ResumoDoDia, saudacao: String, fala: Boolean, comBroto: Boolean, borraNumeros: Boolean, aberto: Boolean,
    abrir: () -> Unit, ir: (String) -> Unit, conversar: () -> Unit
) {
    val humor = resumo.humor
    val forma = RoundedCornerShape(20.dp, 32.dp, 32.dp, 32.dp)
    Column(Modifier.fillMaxWidth().clip(forma).background(corDoBroto(humor)).animateContentSize(LocalFisica.current.padrao()).padding(22.dp)) {
        val deDuasColunas = LocalColunas.current > 1 && comBroto
        val tocavel = Modifier.clickable(role = Role.Button, onClick = abrir).semantics { stateDescription = if (aberto) "aberto" else "fechado" }
        Row(tocavel, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TextoBranco(if (comBroto) "Broto" else t(if (resumo.hoje) "Como está seu dia" else "Como foi seu dia"), Letra.cartao)
                if (comBroto) TextoBranco(t(if (resumo.hoje) "Como está seu dia" else "Como foi seu dia"), Letra.apoio, alfa = 0.85f)
            }
            Seta(aberto)
        }
        val palco: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), contentAlignment = Alignment.Center) {
                Broto(humor, 132.dp, descricao = resumo.fala)
            }
        }
        val resto: @Composable ColumnScope.() -> Unit = {
            Column(
                Modifier.align(Alignment.CenterHorizontally).then(tocavel)
                    .balao(if (comBroto && fala) (if (deDuasColunas) Ponta.Esquerda else Ponta.Cima) else Ponta.Nenhuma, 20f)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (saudacao.isNotEmpty()) TextoBranco(saudacao, Letra(14f, 20f, 500), Modifier.padding(bottom = 4.dp), alinhar = TextAlign.Center)
                TextoBranco(resumo.frase, Letra(16f, 24f, 800, 110f, 100f), alinhar = TextAlign.Center)
            }
            if (resumo.energia != null) Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x33000000))
                    .clickable { ir("energia") }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextoBranco(t("Energia estimada"), Letra.apoio, Modifier.weight(1f))
                TextoBranco(resumo.energia.toString(), Letra(32f, 40f, 850, 110f, 100f), Modifier.borrado(borraNumeros && !aberto))
                resumo.diferenca?.takeIf { it != 0 }?.let { TextoBranco("${if (it > 0) "▲" else "▼"} ${abs(it)}", Letra(16f, 24f, 700)) }
            }
            if (comBroto) Box(
                Modifier.fillMaxWidth().padding(top = 8.dp).toque(0.92f, aoTocar = conversar).clip(RoundedCornerShape(999.dp)).background(Color.White)
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center
            ) { Texto(t("Conversar comigo"), Letra(14f, 20f, 700), Color(0xFF1B1B1F)) }
        }
        if (deDuasColunas) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.weight(2f)) { palco() }
            Column(Modifier.weight(3f), content = resto)
        } else {
            if (comBroto) palco() else Spacer(Modifier.height(14.dp))
            resto()
        }
        if (aberto) DetalheDoDia(resumo, ir)
    }
}

@Composable
private fun DetalheDoDia(resumo: ResumoDoDia, ir: (String) -> Unit) {
    TextoBranco(resumo.quando, Letra.nota, Modifier.padding(top = 12.dp), alfa = 0.75f)
    if (resumo.itens.isNotEmpty()) {
        TextoBranco(t("Os números que olhei"), Letra(14f, 20f, 700), Modifier.padding(top = 18.dp, bottom = 8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            resumo.itens.forEachIndexed { i, item ->
                val ok = item.valor >= item.meta
                Column(
                    Modifier.fillMaxWidth().clip(cantoDeGrupo(i, resumo.itens.size, 20.dp, 8.dp)).background(linhaBranca)
                        .clickable { ir(item.area) }.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextoBranco(t(item.nome), Letra.apoio, Modifier.weight(1f))
                        Texto(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = if (ok) destaqueOk else Color.White, fontSize = 16.sp)) { append(item.texto) }
                                append(" " + t("de %s", item.de) + if (ok) " ✓" else "")
                            },
                            Letra(12f, 20f, 600), Color.White
                        )
                    }
                    Onda((item.valor / item.meta.coerceAtLeast(0.01)).toFloat(), if (ok) destaqueOk else Color.White, Modifier.padding(top = 6.dp))
                }
            }
        }
    }
    val chips = listOfNotNull(resumo.estresse?.let { t("Estresse %s", t(it)) }) + resumo.treinos
    if (chips.isNotEmpty()) Fichas(chips, Modifier.padding(top = 8.dp)) { i -> if (i == 0 && resumo.estresse != null) ir("estresse") }
    if (resumo.achados.isNotEmpty()) {
        TextoBranco(t("O que eu notei"), Letra(14f, 20f, 700), Modifier.padding(top = 18.dp, bottom = 8.dp))
        val tres = resumo.achados.take(3)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            tres.forEachIndexed { i, a ->
                Row(Modifier.fillMaxWidth().clip(cantoDeGrupo(i, tres.size, 20.dp, 8.dp)).background(linhaBranca).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (a.bom) Texto("✓ ", Letra(14f, 20f, 800), destaqueOk)
                    TextoBranco(a.texto, Letra.apoio)
                }
            }
        }
    }
    TextoBranco(t(if (resumo.hoje) "O que eu sugiro" else "Sugestão"), Letra(14f, 20f, 700), Modifier.padding(top = 18.dp, bottom = 8.dp))
    TextoBranco(resumo.acao, Letra.corpo, Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(linhaBranca).padding(horizontal = 16.dp, vertical = 14.dp))
}

/** Etiquetas em pílula, com quebra de linha. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Fichas(textos: List<String>, modifier: Modifier = Modifier, cor: Color = vidroBranco, tinta: Color = Color.White, tocar: (Int) -> Unit = {}) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        textos.forEachIndexed { i, texto ->
            Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp)).background(cor).clickable { tocar(i) }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Texto(texto, Letra(14f, 20f, 700), tinta)
            }
        }
    }
}

@Composable
internal fun CartaoTreinador(p: Prontidao, comBroto: Boolean, borraNumeros: Boolean, aberto: Boolean, visivel: Boolean, abrir: () -> Unit) {
    val v = p.nota
    if (v == null) {
        Cartao {
            Texto(t("Seu treino de hoje"), Letra.cartao)
            Texto(t("Ainda faltam dados para calcular."), Letra.nota, LocalCores.current.suave)
        }
        return
    }
    val lima = Color(0xFFB6FF6A)
    val escuro = Color(0xFF3B0715)
    val rosado = Color(0xFFFFDBE2)
    val (faixa, fazer, evitar) = when {
        v >= 80 -> Triple("Treino intenso", "Treino forte, se você se sentir bem.", "Pular o aquecimento.")
        v >= 60 -> Triple("Treino controlado", "Intensidade moderada.", "Buscar recordes hoje.")
        v >= 40 -> Triple("Treino leve", "Caminhada, mobilidade ou pedal leve.", "Cargas altas e tiros.")
        else -> Triple("Descanso", "Descansar, alongar e dormir cedo.", "Treino intenso ou longo.")
    }
    val falas = when {
        v >= 80 -> "Você está pronto. Hoje dá para puxar mais." to "Só não pula o aquecimento."
        v >= 60 -> "Dá para treinar hoje, sem forçar demais." to "Deixa o recorde para outro dia."
        v >= 40 -> "Hoje vai no leve." to "Uma caminhada ou um alongamento já vale."
        else -> "Hoje é dia de descansar." to "Alonga um pouco e dorme cedo."
    }
    fun atencao(s: Sinal) = "acima" in s.texto || "abaixo" in s.texto
    val alerta = p.sinais.firstOrNull(::atencao)
    val segunda = if (alerta == null) t(falas.second) else t(
        "Fica de olho, %s",
        t(
            if (alerta.texto.startsWith("Carga")) "sua carga de treino está acima do habitual."
            else if (alerta.texto.startsWith("Batimentos")) "seus batimentos em repouso acima do habitual."
            else "seu sono ficou abaixo do ideal."
        )
    )
    var trocou by remember { mutableStateOf(false) }
    LaunchedEffect(visivel) {
        trocou = false
        if (visivel) {
            delay(2400)
            trocou = true
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(corDoBroto("coach"))
            .animateContentSize(LocalFisica.current.padrao()).clickable(onClick = abrir).padding(20.dp)
    ) {
        TextoBranco(t("Treinador"), Letra.cartao)
        TextoBranco(t("Seu treino de hoje"), Letra(14f, 20f, 500), alfa = 0.85f)
        if (comBroto) Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            Broto("coach", 132.dp, descricao = t(falas.first))
        }
        Box(Modifier.fillMaxWidth().padding(top = 14.dp).balao(if (comBroto) Ponta.Cima else Ponta.Nenhuma).padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(trocou, transitionSpec = { fadeIn(tween(250, 150)) togetherWith fadeOut(tween(250)) }, label = "fala") { s ->
                TextoBranco(if (s) segunda else t(falas.first), Letra(16f, 20f, 700), alinhar = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Texto(t(faixa), Letra(28f, 32f, 850, 118f, 100f), lima)
                Texto(t(fazer), Letra.apoio, rosado, Modifier.padding(top = 4.dp))
            }
            Column(
                Modifier.size(84.dp).background(lima, RoundedCornerShape(28.dp)).semantics { stateDescription = t("Prontidão %d de 100", v) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) { Texto(v.toString(), Letra(32f, 34f, 900, 110f, 100f), escuro, Modifier.borrado(borraNumeros && !aberto)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            p.sinais.forEach { s ->
                val cor = if (atencao(s)) Color(0xFFF2B33D) else lima
                Column(Modifier.weight(s.peso.toFloat())) {
                    Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(999.dp)).background(lima.copy(alpha = 0.22f))) {
                        Box(Modifier.fillMaxWidth((s.valor / 100).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(cor, RoundedCornerShape(999.dp)))
                    }
                    TextoBranco(t(s.rotulo), Letra(12f, 16f, 400), Modifier.padding(top = 6.dp))
                    TextoBranco(s.valor.roundToInt().toString(), Letra(16f, 20f, 800))
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) { Seta(aberto) }
        if (aberto) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                p.sinais.forEach { s ->
                    val at = atencao(s)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(22.dp).background(if (at) Color(0xFFF2B33D) else lima, if (at) CircleShape else RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            Texto(if (at) "!" else "✓", Letra(12f, 16f, 800), if (at) Color(0xFF2B1D00) else escuro)
                        }
                        TextoBranco(t(s.texto), Letra.apoio)
                    }
                }
                BlocoDoTreinador(t("Fazer"), t(fazer))
                BlocoDoTreinador(t("Evitar"), t(evitar))
                val confianca = if (p.falta.isEmpty()) t("Confiança média.") else t("Confiança baixa. Falta: %s.", p.falta.joinToString(", ") { t(it) })
                Texto(
                    "$confianca ${t("Sem dados de VFC.")}\n${t("Sono 50%%, repouso 25%%, carga 25%%.")}\n${t("Guia de bem-estar, não é orientação médica. Com dor ou mal-estar, não treine.")}",
                    Letra.nota, rosado
                )
            }
        }
    }
}

@Composable
private fun BlocoDoTreinador(titulo: String, texto: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(linhaBranca).padding(horizontal = 16.dp, vertical = 12.dp)) {
        TextoBranco(titulo, Letra.nota, alfa = 0.8f)
        TextoBranco(texto, Letra.corpo)
    }
}

/** Os dois cartões do início, que se revezam a cada 5 segundos como no HTML. */
@Composable
internal fun Duo(paginas: List<Pair<String, @Composable (visivel: Boolean) -> Unit>>, parado: Boolean) {
    val cores = LocalCores.current
    val fisica = LocalFisica.current
    var atual by rememberSaveable { mutableIntStateOf(0) }
    var segurando by remember { mutableStateOf(false) }
    val progresso = remember { Animatable(0f) }
    LaunchedEffect(atual, parado, segurando) {
        progresso.snapTo(0f)
        if (!parado && !segurando && fisica.ligada) {
            progresso.animateTo(1f, tween(5000, easing = LinearEasing))
            atual = 1 - atual
        }
    }
    Column {
        Box(
            Modifier.pointerInput(Unit) {
                detectTapGestures(onPress = {
                    segurando = true
                    tryAwaitRelease()
                    segurando = false
                })
            }
        ) {
            AnimatedContent(
                atual,
                transitionSpec = {
                    (fadeIn(tween(450)) + slideInHorizontally(fisica.padrao()) { it / 12 * if (targetState > initialState) 1 else -1 }) togetherWith
                        (fadeOut(tween(200)) + slideOutHorizontally { -it / 12 })
                },
                label = "duo"
            ) { i -> paginas[i].second(i == atual) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            paginas.forEachIndexed { i, (nome, _) ->
                val on = i == atual
                Box(
                    Modifier.widthIn(min = 104.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp)).background(cores.cartao)
                        .then(if (on) Modifier.border(2.dp, cores.primario, RoundedCornerShape(999.dp)) else Modifier)
                        .drawBehind { if (on) drawRect(cores.primario.copy(alpha = 0.22f), size = size.copy(width = size.width * progresso.value)) }
                        .clickable { atual = i }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) { Texto(t(nome), Letra(14f, 20f, 700)) }
            }
        }
    }
}

/** Cartão com o Broto à esquerda e a fala no balão (classe .bs do HTML). */
@Composable
internal fun CartaoFalante(humor: String, fala: String, comFala: Boolean = true, forma: RoundedCornerShape = RoundedCornerShape(28.dp), conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(forma).background(corDoBroto(humor)).animateContentSize(LocalFisica.current.padrao()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(Modifier.padding(bottom = 12.dp).height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Broto(humor, 84.dp, descricao = fala)
            if (comFala) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                fala.split('|').forEachIndexed { i, parte ->
                    TextoBranco(parte, Letra(16f, 20f, 700), Modifier.balao(if (i == 0) Ponta.Esquerda else Ponta.Nenhuma).padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
        }
        conteudo()
    }
}

@Composable
internal fun DicaDoBroto(titulo: String, texto: String, forma: RoundedCornerShape) {
    Column(Modifier.fillMaxWidth().clip(forma).background(linhaBranca).padding(horizontal = 16.dp, vertical = 12.dp)) {
        TextoBranco(titulo, Letra(16f, 24f, 700))
        TextoBranco(texto, Letra(14f, 20f, 400))
    }
}

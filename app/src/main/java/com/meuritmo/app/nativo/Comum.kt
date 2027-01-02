package com.meuritmo.app.nativo

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Borra números quando a privacidade pede. Antes do Android 12 o texto some. */
internal fun Modifier.borrado(ligado: Boolean): Modifier =
    if (!ligado) this else if (Build.VERSION.SDK_INT >= 31) blur(7.dp) else alpha(0f)

/** Par claro/escuro do light-dark() do HTML. */
@Composable
internal fun corPar(claro: Long, escuro: Long) = Color(if (LocalCores.current.texto.luminance() > 0.5f) escuro else claro)

internal fun faixaDeNota(v: Int): Pair<String, Color> = when {
    v >= 85 -> "Excelente" to Color(0xFF1F8FFF)
    v >= 70 -> "Boa" to Color(0xFF2EA043)
    v >= 60 -> "Razoável" to Color(0xFFC9960C)
    else -> "Precisa de atenção" to Color(0xFFE8710A)
}

/** Verde, âmbar ou vermelho conforme a palavra, como o realce do HTML. */
@Composable
internal fun tomDaPalavra(palavra: String): Color {
    val cores = LocalCores.current
    return when (palavra) {
        "Excelente", "Boa", "Bom", "Equilibrada", "Continue assim", "Peso adequado" -> cores.bom
        "Razoável", "Vale observar", "Sobrepeso", "Acima", "Abaixo" -> cores.atencao
        else -> cores.erro
    }
}

@Composable
internal fun situacaoDaCarga(x: Carga?): Pair<String, Color> = when {
    x == null -> "Sem base" to LocalCores.current.suave
    x.razao < 0.8 -> "Abaixo" to corPar(0xFF0A5FB0, 0xFF8EC5FF)
    x.razao <= 1.5 -> "Equilibrada" to corPar(0xFF006D3B, 0xFF63D98A)
    else -> "Acima" to corPar(0xFF9A4A00, 0xFFFF9D4D)
}

@Composable
internal fun situacaoDoEstresse(v: Double?): Pair<String, Color> = when {
    v == null -> "Sem registro" to LocalCores.current.suave
    v < 40 -> "Baixo" to corPar(0xFF006D3B, 0xFF63D98A)
    v < 70 -> "Médio" to corPar(0xFF7A5900, 0xFFF0C24B)
    else -> "Alto" to corPar(0xFF9A4A00, 0xFFFF9D4D)
}

/** Título de cartão. */
@Composable
internal fun Cabecalho(titulo: String, apoio: String = "") {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Texto(titulo, Letra.cartao, modifier = Modifier.weight(1f))
        if (apoio.isNotEmpty()) Texto(apoio, Letra.nota, LocalCores.current.suave)
    }
}

/** "Saiba mais" abre a folha de baixo, como no HTML. */
@Composable
internal fun SaibaMais(titulo: String, modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    val cores = LocalCores.current
    var aberto by rememberSaveable(titulo) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable { aberto = true }.semantics { stateDescription = if (aberto) "aberto" else "fechado" }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Texto(titulo, Letra.botao, cores.primario, Modifier.weight(1f))
            Simbolo(Simbolos.ADD, cores.primario, 20.dp)
        }
    }
    if (aberto) Dialog(onDismissRequest = { aberto = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(cores.cartao).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp).size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(999.dp)).background(cores.suave))
            Texto(titulo, Letra.cartao, modifier = Modifier.padding(bottom = 12.dp))
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { conteudo() }
            Box(
                Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp).clip(RoundedCornerShape(999.dp)).background(cores.primario).clickable { aberto = false },
                contentAlignment = Alignment.Center
            ) { Texto(t("Fechar"), Letra.botao, cores.sobrePrimario) }
        }
        }
    }
}

@Composable
internal fun Paragrafo(texto: String) = Texto(texto, Letra.apoio, LocalCores.current.suave)

/** Linha com rótulo à esquerda e valor à direita. */
@Composable
internal fun Linha2(nome: String, valor: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Texto(nome, modifier = Modifier.weight(1f))
        Texto(valor, Letra.corpo.copy(peso = 700))
    }
}

/** Anel de progresso com um número no centro. */
@Composable
internal fun AnelDeNota(parte: Float, cor: Color, tamanho: Dp, conteudo: @Composable () -> Unit) {
    val trilha = LocalCores.current.alto
    Box(Modifier.size(tamanho), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 12.dp.toPx()
            val canto = Offset(w / 2, w / 2)
            val lado = Size(size.width - w, size.height - w)
            drawArc(trilha, 0f, 360f, false, canto, lado, style = Stroke(w))
            drawArc(cor, -90f, 360f * parte.coerceIn(0f, 1f), false, canto, lado, style = Stroke(w, cap = StrokeCap.Round))
        }
        conteudo()
    }
}

/** Número grande sobre uma forma do banco. */
@Composable
internal fun SeloDeForma(forma: FormaM3, cor: Color, tamanho: Dp, modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    Box(modifier.size(tamanho), contentAlignment = Alignment.Center) {
        Forma(forma, cor, Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) { conteudo() }
    }
}

/** Item numerado das dicas. */
@Composable
internal fun ItemNumerado(numero: Int, titulo: String, texto: String, forma: RoundedCornerShape) {
    val cores = LocalCores.current
    Row(Modifier.fillMaxWidth().clip(forma).background(cores.cartao).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(32.dp).background(cores.primario, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Texto(numero.toString(), Letra.botao, cores.sobrePrimario, alinhar = TextAlign.Center)
        }
        Column(Modifier.weight(1f)) {
            Texto(titulo, Letra.corpo.copy(peso = 700))
            Texto(texto, Letra.apoio, cores.suave)
        }
    }
}

@Composable
internal fun Espaco(altura: Dp = 10.dp) = Spacer(Modifier.height(altura))

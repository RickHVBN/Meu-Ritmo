package com.meuritmo.app.nativo

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

private data class CaixaDoMapa(val pontos: List<Offset>, val tiles: List<Triple<Int, Int, Offset>>)

@Composable
internal fun MapaDoPercurso(pontos: List<Pair<Double, Double>>) {
    val cores = LocalCores.current
    var ajuste by remember { mutableIntStateOf(0) }
    var imagens by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var falhou by remember { mutableStateOf(false) }
    val caixa = remember(pontos, ajuste) { projetar(pontos, ajuste) }
    LaunchedEffect(caixa, ajuste) {
        falhou = false
        val z = zoomDoMapa(pontos, ajuste)
        val carregadas = mutableMapOf<String, ImageBitmap>()
        caixa.tiles.forEach { (x, y, _) ->
            val chave = "$z/$x/$y"
            val bitmap = withContext(Dispatchers.IO) { baixarTile(z, x, y) }
            if (bitmap != null) carregadas[chave] = bitmap
            else falhou = true
        }
        imagens = carregadas
    }
    Canvas(Modifier.fillMaxWidth().height(280.dp).padding(top = 8.dp)) {
        val z = zoomDoMapa(pontos, ajuste)
        caixa.tiles.forEach { (x, y, origem) ->
            imagens["$z/$x/$y"]?.let { img ->
                drawImage(img, dstOffset = IntOffset(origem.x.toInt(), origem.y.toInt()), dstSize = IntSize(256, 256))
            }
        }
        if (caixa.pontos.size > 1) {
            for (i in 1 until caixa.pontos.size) {
                drawLine(Color(0xFF2A6FDB), caixa.pontos[i - 1], caixa.pontos[i], strokeWidth = 8f)
            }
            drawCircle(Color(0xFF1F9D63), 10f, caixa.pontos.first())
            drawCircle(Color(0xFFD92D45), 8f, caixa.pontos.last())
        }
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotaoTonal("−") { ajuste = (ajuste - 1).coerceAtLeast(-4) }
        BotaoTonal("+") { ajuste = (ajuste + 1).coerceAtMost(4) }
    }
    Texto(
        if (falhou) t("O fundo do mapa não carregou. O trajeto continua visível.")
        else t("Verde é o início e vermelho o fim. © OpenStreetMap © CARTO"),
        Letra.nota, cores.suave, Modifier.padding(top = 6.dp)
    )
}

private fun zoomDoMapa(pontos: List<Pair<Double, Double>>, ajuste: Int): Int {
    var z = 17
    while (z > 2) {
        val xs = pontos.map { projetarPonto(it, z).x }
        val ys = pontos.map { projetarPonto(it, z).y }
        if (xs.max() - xs.min() < 320 && ys.max() - ys.min() < 240) break
        z--
    }
    return (z + ajuste).coerceIn(2, 19)
}

private fun projetarPonto(p: Pair<Double, Double>, z: Int): Offset {
    val n = 256.0 * (1 shl z)
    val lat = p.first * PI / 180.0
    val x = ((p.second + 180.0) / 360.0 * n).toFloat()
    val y = ((1.0 - ln(tan(lat) + 1.0 / cos(lat)) / PI) / 2.0 * n).toFloat()
    return Offset(x, y)
}

private fun projetar(pontos: List<Pair<Double, Double>>, ajuste: Int): CaixaDoMapa {
    val z = zoomDoMapa(pontos, ajuste)
    val brutos = pontos.map { projetarPonto(it, z) }
    val cx = (brutos.minOf { it.x } + brutos.maxOf { it.x }) / 2f
    val cy = (brutos.minOf { it.y } + brutos.maxOf { it.y }) / 2f
    val ox = cx - 180f
    val oy = cy - 140f
    val locais = brutos.map { Offset(it.x - ox, it.y - oy) }
    val tiles = mutableListOf<Triple<Int, Int, Offset>>()
    val x0 = kotlin.math.floor(ox / 256.0).toInt()
    val y0 = kotlin.math.floor(oy / 256.0).toInt()
    val x1 = kotlin.math.floor((ox + 360f) / 256.0).toInt()
    val y1 = kotlin.math.floor((oy + 280f) / 256.0).toInt()
    val limite = (1 shl z) - 1
    for (x in x0..x1) for (y in y0..y1) {
        if (x in 0..limite && y in 0..limite) tiles.add(Triple(x, y, Offset(x * 256f - ox, y * 256f - oy)))
    }
    return CaixaDoMapa(locais, tiles)
}

private fun baixarTile(z: Int, x: Int, y: Int): ImageBitmap? {
    val urls = listOf(
        "https://a.basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y.png",
        "https://tile.openstreetmap.org/$z/$x/$y.png"
    )
    urls.forEach { endereco ->
        try {
            val conexao = (URL(endereco).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "MeuRitmo/0.1")
            }
            conexao.inputStream.use { fluxo ->
                val bitmap = BitmapFactory.decodeStream(fluxo)
                if (bitmap != null) return bitmap.asImageBitmap()
            }
        } catch (_: Exception) {
        }
    }
    return null
}

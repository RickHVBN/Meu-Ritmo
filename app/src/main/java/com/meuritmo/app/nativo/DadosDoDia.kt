package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import kotlin.math.roundToInt

internal fun chaveDoTreino(treino: JSONArray) = treino.optString(0) + " " + treino.optJSONObject(5)?.optString("at").orEmpty()

internal fun metabolismoBasal(registros: Registros, dia: String): Int? {
    registros.numero("basal", dia)?.let { return it.roundToInt() }
    val peso = registros.serie("weight").headMap(dia, true).values.lastOrNull() ?: return null
    val altura = registros.altura() ?: return null
    val idade = registros.idade(data(dia) ?: return null) ?: return null
    val sexo = registros.campo("sexo")
    if (sexo.isBlank()) return null
    return (10 * peso + 6.25 * altura - 5 * idade + if (registros.feminino()) -161 else 5).roundToInt()
}

@Composable
internal fun CartoesDaAtividade(registros: Registros, dia: String, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val doDia = registros.treinosDoDia(dia)
    val basalLido = registros.numero("basal", dia)
    val basal = metabolismoBasal(registros, dia)
    val gastoLido = registros.numero("gasto", dia)
    val kcal = registros.valor("kcal", dia)
    val gasto = gastoLido ?: if (basal != null && kcal != null) basal + kcal else null
    Cartao {
        Linha2(t("Total de calorias gastas"), gasto?.let { "${num(Unidades.kcal(it))} ${Unidades.uKcal}" } ?: "–")
        when {
            gastoLido != null -> Paragrafo(t("Total lido da Conexão Saúde ou do arquivo importado."))
            basal == null -> Paragrafo(t("Para estimar o total, preencha o sexo em Ajustes, Perfil."))
            basalLido == null -> Paragrafo(t("Total estimado: calorias ativas mais o gasto basal do dia inteiro (fórmula de Mifflin-St Jeor)."))
        }
    }
    val passos = registros.numerosDaHora(dia, "s")
    val minutosHora = registros.numerosDaHora(dia, "m")
    val caloriasHora = registros.numerosDaHora(dia, "c")
    val minutos = minutosHora ?: horasDosTreinos(doDia, false)
    val calorias = caloriasHora ?: horasDosTreinos(doDia, true)
    Cartao {
        GraficoOuVazio(t("Passos"), passos, cores.primario, t("passos"))
        GraficoOuVazio(t("Tempo ativo"), minutos, cores.terciario, "min", if (minutosHora == null && minutos != null) t("só treinos") else "")
        GraficoOuVazio(t("Calorias ativas"), calorias, cores.primario, Unidades.uKcal, if (caloriasHora == null && calorias != null) t("só treinos") else "")
    }
    val mapa = doDia.mapNotNull { registros.gps(chaveDoTreino(it)).takeIf { p -> p.size > 1 } }.firstOrNull()
    if (mapa != null) Cartao {
        Texto(t("Mapa do percurso"), Letra.cartao, cores.terciario)
        MapaDoPercurso(mapa)
    }
    val ref = registros.referencia(dia)
    var elevada: Double? = null
    if (ref != null) doDia.forEach { treino ->
        val hr = treino.optJSONObject(5)?.optJSONArray("hr")
        if (hr != null && hr.length() > 0) {
            val corte = ref.first + 0.4 * (ref.second - ref.first)
            var altos = 0
            for (i in 0 until hr.length()) if (hr.optDouble(i) >= corte) altos++
            elevada = (elevada ?: 0.0) + treino.optDouble(2) * altos / hr.length()
        }
    }
    val horasAtivas = passos?.count { it >= 100 }
    Cartao {
        Texto(t("Movimento"), Letra.cartao)
        Linha2(t("Andares"), registros.numero("andar", dia)?.let { num(it) } ?: "–")
        Linha2(t("Horas em atividade"), horasAtivas?.let { t("%d h", it) } ?: "–")
        Texto(t("Tempo"), Letra.cartao, modifier = Modifier.padding(top = 8.dp))
        Linha2(t("Tempo em treino"), if (doDia.isEmpty()) "–" else t("%s min", num(doDia.sumOf { it.optDouble(2) })))
        Linha2(t("Treino com FC elevada"), elevada?.let { t("%s min", num(it)) } ?: "–")
        Texto(t("Calorias"), Letra.cartao, modifier = Modifier.padding(top = 8.dp))
        Linha2(t("Calorias do exercício"), if (doDia.isEmpty()) "–" else "${num(Unidades.kcal(doDia.sumOf { it.optDouble(3) }))} ${Unidades.uKcal}")
        Paragrafo(t("Andares e dados por hora vêm das importações. Hora em atividade é a que tem 100 passos ou mais. FC elevada é 40% ou mais da reserva cardíaca."))
    }
}

private fun horasDosTreinos(treinos: List<org.json.JSONArray>, calorias: Boolean): List<Double>? {
    if (treinos.isEmpty()) return null
    val horas = DoubleArray(24)
    treinos.forEach { treino ->
        val at = treino.optJSONObject(5)?.optString("at").orEmpty()
        val inicio = (at.take(2).toIntOrNull() ?: 0) * 60 + (at.drop(3).take(2).toIntOrNull() ?: 0)
        val dur = maxOf(1, treino.optDouble(2).toInt())
        val fatia = if (calorias) treino.optDouble(3) / dur else 1.0
        for (i in 0 until dur) horas[((inicio + i) / 60) % 24] += fatia
    }
    return horas.toList().takeIf { lista -> lista.any { it > 0 } }
}

@Composable
private fun GraficoOuVazio(nome: String, valores: List<Double>?, cor: Color, unidade: String, nota: String = "") {
    val cores = LocalCores.current
    Texto(nome, Letra.cartao, modifier = Modifier.padding(top = 8.dp))
    if (valores == null || valores.none { it > 0 }) Texto(t("Sem registro por hora nesta data."), Letra.nota, cores.suave)
    else {
        val pico = valores.indices.maxBy { valores[it] }
        Texto(t("Período mais ativo: %s às %s", "%02d:00".format(pico), "%02d:00".format((pico + 1) % 24)) + if (nota.isEmpty()) "" else " · $nota", Letra.apoio, cores.suave)
        GraficoDeHoras(valores, cor)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0h", "6h", "12h", "18h").forEach { Texto(it, Letra.nota, cores.suave) }
        }
        Texto(unidade, Letra.nota, cores.suave)
    }
}

@Composable
internal fun Percurso(pontos: List<Pair<Double, Double>>, cor: Color) {
    val cores = LocalCores.current
    Canvas(Modifier.fillMaxWidth().height(220.dp).padding(top = 8.dp)) {
        if (pontos.size < 2) return@Canvas
        val xs = pontos.map { it.second }
        val ys = pontos.map { it.first }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        fun px(p: Pair<Double, Double>): Offset {
            val x = if (maxX == minX) size.width / 2 else ((p.second - minX) / (maxX - minX) * (size.width - 24) + 12).toFloat()
            val y = if (maxY == minY) size.height / 2 else ((maxY - p.first) / (maxY - minY) * (size.height - 24) + 12).toFloat()
            return Offset(x, y)
        }
        val caminho = Path()
        pontos.forEachIndexed { i, p -> val o = px(p); if (i == 0) caminho.moveTo(o.x, o.y) else caminho.lineTo(o.x, o.y) }
        drawPath(caminho, cor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f))
        drawCircle(Color(0xFF1F9D63), 10f, px(pontos.first()))
        drawCircle(Color(0xFFD92D45), 8f, px(pontos.last()))
    }
    Texto(t("Verde é o início e vermelho o fim."), Letra.nota, cores.suave)
}

@Composable
internal fun DesenhoDaRota(pontos: List<String>, cor: Color) {
    val pares = pontos.mapNotNull {
        val p = it.split(',')
        if (p.size < 2) null else (p[0].toFloatOrNull() ?: return@mapNotNull null) to (p[1].toFloatOrNull() ?: return@mapNotNull null)
    }
    if (pares.size < 2) return
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        val caminho = Path()
        pares.forEachIndexed { i, (x, y) ->
            val px = x / 300f * size.width
            val py = y / 200f * size.height
            if (i == 0) caminho.moveTo(px, py) else caminho.lineTo(px, py)
        }
        drawPath(caminho, cor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f))
        val primeiro = pares.first()
        val ultimo = pares.last()
        drawCircle(Color(0xFF1F9D63), 10f, Offset(primeiro.first / 300f * size.width, primeiro.second / 200f * size.height))
        drawCircle(Color(0xFFD92D45), 8f, Offset(ultimo.first / 300f * size.width, ultimo.second / 200f * size.height))
    }
    Texto(t("Só o desenho do trajeto, sem mapa. Verde é o início e vermelho o fim."), Letra.nota, LocalCores.current.suave)
}

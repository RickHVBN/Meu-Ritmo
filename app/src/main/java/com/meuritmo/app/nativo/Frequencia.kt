package com.meuritmo.app.nativo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
internal fun TelaFrequencia(registros: Registros, dia: String, mudarDia: (String) -> Unit, voltar: () -> Unit, ir: (String) -> Unit) {
    val cores = LocalCores.current
    val coracao = registros.coracaoDoDia(dia)
    val sono = registros.serie("sleep").filterKeys { it <= dia }.values.toList().takeLast(30)
    val minutos = registros.serie("min").filterKeys { it <= dia }.values.toList().takeLast(30)
    val peso = registros.serie("weight").headMap(dia, true).values.lastOrNull()
    val altura = registros.altura()?.div(100.0)
    val imc = if (peso != null && altura != null && altura > 0) peso / altura / altura else null
    val mediaSono = sono.takeIf { it.isNotEmpty() }?.average()
    val semanaAtiva = if (minutos.size >= 7) minutos.average() * 7 else null
    fun notaAtiv(v: Double?) = when {
        v == null -> null
        v >= 150 -> 100
        v >= 120 -> 90
        v >= 90 -> 80
        v >= 60 -> 60
        v >= 30 -> 40
        v >= 1 -> 20
        else -> 0
    }
    fun notaSono(v: Double?) = when {
        v == null -> null
        v >= 7 && v < 9 -> 100
        v >= 9 && v < 10 -> 90
        v >= 6 && v < 7 -> 70
        (v >= 5 && v < 6) || v >= 10 -> 40
        v >= 4 && v < 5 -> 20
        else -> 0
    }
    fun notaImc(v: Double?) = when {
        v == null -> null
        v < 25 -> 100
        v < 30 -> 70
        v < 35 -> 30
        v < 40 -> 15
        else -> 0
    }
    val notas = listOf(notaAtiv(semanaAtiva), notaSono(mediaSono), notaImc(imc))
    val validas = notas.filterNotNull()
    val nota = if (validas.isEmpty()) null else validas.average().roundToInt()
    val faixa = when {
        nota == null -> t("Sem dados")
        nota >= 80 -> t("Alta")
        nota >= 50 -> t("Moderada")
        else -> t("Baixa")
    }
    val ecg = registros.ecgs().filter { it.first <= dia }.maxByOrNull { it.first }
    val bpmEcg = ecg?.second?.let { Regex("(\\d+)\\s*bpm").find(it)?.groupValues?.get(1)?.toIntOrNull() }
    val leituras = registros.leiturasDoDia(dia)
    val hoje = registros.valor("fc", dia)
    val ontem = registros.valor("fc", diaMenos(dia, 1))
    fun mediaFc(n: Int) = registros.serie("fc").filterKeys { it <= dia && it > diaMenos(dia, n) }.values.takeIf { it.isNotEmpty() }?.average()
    val base = registros.serie("fc").filterKeys { it < dia && it >= diaMenos(dia, 30) }.values.toList()
    val mediaBase = if (base.size >= 7) base.average() else null
    val desvio = mediaBase?.let { m -> sqrt(base.map { (it - m) * (it - m) }.average()) }
    val repouso = registros.serie("rest").headMap(dia, true)
    val ultimoRep = repouso.entries.lastOrNull()
    Colunas {
        Inteira {
            Voltar(voltar = voltar)
            Titulo(t("Frequência cardíaca"))
            SeletorDia(dia, registros.diasNavegaveis, mudarDia)
            BotaoHistorico { ir("historico/fc") }
        }
        Cartao(cor = cores.tingido(cores.terciario, 0.16f)) {
            Texto(nota?.toString() ?: "–", Letra.numero(44f))
            Texto(t("de 100"), Letra.apoio, cores.suave)
            Texto(t("Hábitos do coração: %s", faixa), Letra.cartao)
            Texto(t("Últimos 30 dias"), Letra.nota, cores.suave)
            var dica by remember(dia) { mutableIntStateOf(-1) }
            val itens = listOf(
                Triple(t("Atividade"), semanaAtiva?.let { t("%d min/semana", it.roundToInt()) } ?: t("sem dados"), t("Referência: 150 min por semana de atividade moderada.")),
                Triple(t("Sono"), mediaSono?.let { "${num(it, 1)} h" } ?: t("sem dados"), t("Referência: de 7 a 9 horas por noite.")),
                Triple(t("Peso (IMC)"), imc?.let { num(it, 1) } ?: t("sem dados"), t("Referência: IMC abaixo de 25."))
            )
            itens.forEachIndexed { i, item ->
                Linha2(item.first, item.second, Modifier.clickable { dica = if (dica == i) -1 else i })
                if (dica == i) Paragrafo(t("Você: %s. %s", item.second, item.third))
            }
            SaibaMais(t("Saiba mais")) {
                Paragrafo(t("Baseado nas faixas do Life’s Essential 8, da American Heart Association. A média usa só o que o app mede: 3 dos 8 itens. Ficam de fora alimentação, nicotina, pressão, colesterol e glicose."))
                Paragrafo(t("Os minutos ativos do app são usados como atividade moderada ou vigorosa, o que é uma aproximação. A nota não é diagnóstico nem mede o risco de doença."))
            }
        }
        Cartao {
            if (coracao == null) Texto(t("Sem batimentos registrados fora do sono nesta data."), Letra.apoio, cores.suave)
            else {
                val horas = (0 until 24).map { h ->
                    val fatia = coracao.amostras.drop(h * 4).take(4).filterNotNull()
                    if (fatia.isEmpty()) null else fatia.min() to fatia.max()
                }
                val ultima = horas.indexOfLast { it != null }.coerceAtLeast(0)
                var hora by remember(dia) { mutableIntStateOf(ultima) }
                val par = horas.getOrNull(hora)
                Texto(if (par == null) "–" else if (par.first == par.second) num(par.first) else "${num(par.first)}–${num(par.second)}", Letra.numero(28f))
                Texto(t("%dh às %dh", hora, hora + 1), Letra.apoio, cores.suave)
                Canvas(
                    Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp)
                        .pointerInput(dia) { detectTapGestures { off -> hora = ((off.x / size.width) * 24).toInt().coerceIn(0, 23) } }
                        .pointerInput(dia) {
                            detectHorizontalDragGestures { change, _ ->
                                hora = ((change.position.x / size.width) * 24).toInt().coerceIn(0, 23)
                            }
                        }
                ) {
                    val g = (coracao.maximo - coracao.minimo).coerceAtLeast(1.0)
                    horas.forEachIndexed { h, faixaHora ->
                        if (faixaHora != null) {
                            val x = size.width * (h + 0.5f) / 24f
                            val y1 = size.height * (1f - ((faixaHora.second - coracao.minimo) / g).toFloat())
                            val y0 = size.height * (1f - ((faixaHora.first - coracao.minimo) / g).toFloat())
                            drawLine(if (h == hora) cores.primario else cores.terciario, Offset(x, y0), Offset(x, y1.coerceAtMost(y0 - 6f)), strokeWidth = 8f)
                        }
                    }
                }
                Texto(t("Toque ou deslize nas barras. Fora do sono."), Letra.nota, cores.suave)
            }
        }
        if (bpmEcg != null && ecg != null) Cartao {
            Texto(t("ECG e frequência cardíaca"), Letra.cartao)
            Linha2(t("ECG de %s", dataCompleta(ecg.first)), "$bpmEcg bpm")
            val perto = registros.serie("rest").filterKeys { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(it), java.time.LocalDate.parse(ecg.first))) <= 30 }.values
            Linha2(t("Repouso perto do exame"), if (perto.isEmpty()) t("sem dados") else "${perto.average().roundToInt()} bpm")
            val atual = registros.serie("rest").filterKeys { it <= dia && it > diaMenos(dia, 30) }.values
            Linha2(t("Repouso, últimos 30 dias"), if (atual.isEmpty()) t("sem dados") else "${atual.average().roundToInt()} bpm")
            val fora = registros.serie("fc").filterKeys { it <= dia && it > diaMenos(dia, 30) }.values
            Linha2(t("Fora do sono, últimos 30 dias"), if (fora.isEmpty()) t("sem dados") else "${fora.average().roundToInt()} bpm")
            val atualRep = registros.serie("rest").filterKeys { it <= dia && it > diaMenos(dia, 30) }.values
            if (atualRep.isNotEmpty()) Paragrafo(t("Repouso atual %d bpm %s do ECG.", kotlin.math.abs(atualRep.average() - bpmEcg).roundToInt(), if (atualRep.average() < bpmEcg) t("abaixo") else t("acima")))
            SaibaMais(t("Saiba mais")) {
                Paragrafo(t("Laudo registrado: %s.", ecg.second))
                Paragrafo(t("O ECG grava poucos segundos, deitado e em repouso. O relógio mede em outros momentos, então uma diferença é esperada. A frequência sozinha não mostra o ritmo e não substitui um exame."))
            }
        }
        Inteira { Secao(t("Estatísticas")) }
        Cartao {
            Linha2(t("Média"), "${num(hoje)} bpm")
            Linha2(t("Mínimo"), coracao?.let { "${num(it.minimo)} bpm" } ?: "–")
            Linha2(t("Máximo"), coracao?.let { "${num(it.maximo)} bpm" } ?: "–")
            if (leituras != null) Linha2(t("Leituras"), leituras.second.size.toString())
            else Linha2(t("Períodos de 15 min"), coracao?.amostras?.count { it != null }?.toString() ?: "–")
            val variacao = if (hoje != null && ontem != null && ontem != 0.0) ((hoje - ontem) / ontem * 100).roundToInt() else null
            Linha2(t("Vs. dia anterior"), if (variacao == null) "–" else "${if (variacao > 0) "+" else ""}$variacao%")
            listOf(30, 60, 90).forEach { n -> Linha2(t("Média de %d dias", n), mediaFc(n)?.let { "${num(it)} bpm" } ?: "–") }
            val habitual = when {
                hoje == null || mediaBase == null || desvio == null -> "–"
                hoje > mediaBase + desvio -> t("Acima")
                hoje < mediaBase - desvio -> t("Abaixo")
                else -> t("Habitual")
            }
            Linha2(t("Intervalo habitual"), habitual)
            val desvioPct = if (hoje != null && mediaBase != null && mediaBase != 0.0) ((hoje - mediaBase) / mediaBase * 100).roundToInt() else null
            Linha2(t("Desvio da linha de base"), if (desvioPct == null) "–" else "${if (desvioPct > 0) "+" else ""}$desvioPct%")
            Paragrafo(t("Média, mínimo e máximo consideram o período fora do sono. A linha de base é a média dos 30 dias anteriores."))
        }
        val regs = leituras?.second ?: coracao?.amostras?.mapIndexedNotNull { i, v -> v?.let { (i * 15) to it.roundToInt() } }.orEmpty()
        if (regs.isNotEmpty()) Cartao {
            Texto(t("Registros"), Letra.cartao)
            var todos by remember(dia) { mutableStateOf(false) }
            val fonte = leituras?.first ?: t("Média de 15 min")
            regs.asReversed().take(if (todos) regs.size else 7).forEach { (min, bpm) ->
                Linha2("$bpm bpm", "${dataCompleta(dia)} · ${relogio(min)} · $fonte")
            }
            if (regs.size > 7 && !todos) BotaoTonal(t("Ver os outros %d", regs.size - 7), Modifier.padding(top = 8.dp)) { todos = true }
        }
        Cartao {
            Texto(t("Repouso"), Letra.cartao)
            if (ultimoRep == null) Texto(t("Sem dados de repouso até esta data."), Letra.apoio, cores.suave)
            else {
                Texto("${ultimoRep.value.roundToInt()} bpm", Letra.numero(32f))
                Texto(if (ultimoRep.key == dia) t("Nesta data") else t("Último valor, de %s", dataCompleta(ultimoRep.key)), Letra.apoio, cores.suave)
                fun mediaRep(n: Int, off: Int = 0) = repouso.filterKeys { val g = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(it), java.time.LocalDate.parse(dia)); g >= off && g < off + n }.values.takeIf { it.isNotEmpty() }?.average()
                Linha2(t("Média de 7 dias"), mediaRep(7)?.let { "${num(it)} bpm" } ?: "–")
                Linha2(t("Média de 30 dias"), mediaRep(30)?.let { "${num(it)} bpm" } ?: "–")
                Linha2(t("30 dias anteriores"), mediaRep(30, 30)?.let { "${num(it)} bpm" } ?: "–")
                Linha2(t("Média de 1 ano"), mediaRep(365)?.let { "${num(it)} bpm" } ?: "–")
                val a30 = mediaRep(30)
                val ant30 = mediaRep(30, 30)
                if (a30 != null && ant30 != null) {
                    val dif = a30.roundToInt() - ant30.roundToInt()
                    Paragrafo(if (dif == 0) t("Estável em relação aos 30 dias anteriores.") else t("%d bpm %s em relação aos 30 dias anteriores.", kotlin.math.abs(dif), if (dif > 0) t("acima") else t("abaixo")))
                }
                Texto(t("Últimos 90 dias"), Letra.cartao, modifier = Modifier.padding(top = 8.dp))
                val noventa = repouso.filterKeys { it <= dia && it > diaMenos(dia, 90) }.values.toList()
                if (noventa.size > 1) Linha(noventa, cores.terciario, Modifier.fillMaxWidth().padding(top = 8.dp).height(72.dp))
                Paragrafo(t("Estimativa do app: mediana, em 30 dias, dos 5% batimentos mais baixos durante o sono. Costuma ficar abaixo da medida feita acordado e sentado. Nos dias importados, é calculado na importação quando há pelo menos 60 batimentos durante o sono."))
                val alta = registros.prefs.alertaAlto
                val baixa = registros.prefs.alertaBaixo
                val v = ultimoRep.value.roundToInt()
                if (v > alta) Texto(t("Batimentos em repouso acima de %d bpm", alta), Letra.botao, cores.erro)
                if (v < baixa) Texto(t("Batimentos em repouso abaixo de %d bpm", baixa), Letra.botao, cores.erro)
            }
        }
        Cartao {
            Texto(t("Hábitos saudáveis"), Letra.cartao)
            Paragrafo(t("Fazer 150 min de atividade moderada ou 75 min vigorosa por semana."))
            Paragrafo(t("Dormir de 7 a 9 horas."))
            Paragrafo(t("Não fumar e evitar fumaça de cigarro."))
            Paragrafo(t("Priorizar frutas, verduras, grãos integrais e menos sal e ultraprocessados."))
            Paragrafo(t("Acompanhar pressão, colesterol e glicose com um profissional."))
        }
        Texto(t("Dor no peito, falta de ar ou desmaio: ligue 192."), Letra.botao, cores.erro, Modifier.padding(8.dp))
    }
}

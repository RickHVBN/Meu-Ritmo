package com.meuritmo.app.nativo

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** As contas da versão em HTML, com os mesmos pesos, cortes e textos. */

private fun media(l: List<Double>) = l.sum() / l.size
private fun desvioMedio(l: List<Double>): Double = media(l).let { m -> media(l.map { abs(it - m) }) }
private fun limita(v: Double) = v.coerceIn(0.0, 100.0)
private fun arredonda(v: Double) = Math.round(v).toInt()
private fun volta1440(v: Double) = ((arredonda(v) % 1440) + 1440) % 1440
private fun mediana(l: List<Int>) = l.sorted()[l.size / 2]

internal data class Fator(val nome: String, val grupo: String, val peso: Int, val nota: Int)

internal data class Fases(val minutos: Map<Char, Int>, val parte: Map<Char, Double>, val ciclos: Int)

internal data class Nota(
    val tempo: Double, val descanso: Double, val profundo: Double, val rem: Double, val ciclos: Double,
    val fases: Fases, val horas: Double, val total: Int, val bonus: Int
)

internal data class Cochilo(val inicio: Int, val minutos: Int, val pontos: Int, val motivo: String)

internal data class Regularidade(
    val noites: List<Triple<String, Int, Int>>, val dias: List<String>,
    val variacaoDeitar: Double, val variacaoAcordar: Double, val nivel: Int, val compensados: List<String>
)

internal data class Respiracao(val nota: Int, val media: Double, val minimo: Int?, val total: Int, val baixo: Int, val daNoite: Boolean)

internal data class Carga(val razao: Double, val semana: Double, val normal: Double)

internal data class Sinal(val peso: Int, val valor: Double, val texto: String, val rotulo: String)
internal data class Prontidao(val nota: Int?, val sinais: List<Sinal>, val falta: List<String>)

internal data class PaiDia(val bruto: Double, val baixa: Int, val moderada: Int, val alta: Int, val vazio: Boolean)
internal data class PaiDaSemana(val dia: String, val pontos: Int, val fator: Double, val detalhe: PaiDia?)
internal data class Pai(val dias: List<PaiDaSemana>, val total: Int, val comDados: Int)

internal data class Achado(val peso: Double, val texto: String, val bom: Boolean)
internal data class ItemDoDia(val area: String, val nome: String, val valor: Double, val meta: Double, val texto: String, val de: String)
internal data class ResumoDoDia(
    val humor: String, val fala: String, val frase: String, val energia: Int?, val diferenca: Int?,
    val destaque: String, val acao: String, val quando: String, val itens: List<ItemDoDia>,
    val estresse: String?, val treinos: List<String>, val achados: List<Achado>, val hoje: Boolean
)

internal data class Dica(val titulo: String, val texto: String)
internal data class DicasDoSono(val humor: String, val fala: String, val dicas: List<Dica>)
internal data class Horario(val faixaDe: Int, val faixaAte: Int, val horas: Double, val acordar: Int?, val dormir: Int?, val desacelerar: Int?)

internal data class Tendencia(
    val chave: String, val nome: String, val unidade: String, val casas: Int, val terciaria: Boolean,
    val serie: Map<String, Double>, val atual: List<Double>, val anterior: List<Double>,
    val x: Double?, val y: Double?, val grupo: String, val texto: String, val bom: Boolean?
)

internal data class Comparacao(val chave: String, val nome: String, val unidade: String, val casas: Int, val x: Double?, val y: Double?, val sentido: Int, val texto: String)
internal data class Padrao(val chave: String, val nome: String, val unidade: String, val casas: Int, val medias: List<Double>, val dias: List<Int>)

internal data class Medalhas(val nome: String, val unidade: String, val valor: Double, val alvos: List<Int>)

internal class Calculos(private val r: Registros) {
    private val hojeIso = LocalDate.now().toString()

    /** Frequência em repouso e máxima por noite, igual à calcRef(). */
    val referencia: java.util.TreeMap<String, Pair<Int, Int>> by lazy {
        val ref = java.util.TreeMap<String, Pair<Int, Int>>()
        val base = r.imp.optJSONObject("ref")
        base?.keys()?.forEach { d ->
            val a = base.optJSONArray(d) ?: return@forEach
            if (!r.apagado(d)) ref[d] = a.optInt(0) to a.optInt(1)
        }
        val originais = ref.keys.toSet()
        val p5 = r.imp.optJSONObject("p5") ?: JSONObject()
        p5.keys().asSequence().filter { !r.apagado(it) }.sorted().forEach { d ->
            if (d in originais) return@forEach
            val valores = mutableListOf<Int>()
            var maximaAnterior = 0
            for (i in 0 until 30) {
                val x = diaMenos(d, i)
                val v = p5.optJSONArray(x)?.optInt(0)?.takeIf { it > 0 } ?: ref[x]?.first
                if (v != null && v > 0) valores.add(v)
                if (i > 0 && maximaAnterior == 0) maximaAnterior = ref[x]?.second ?: 0
            }
            if (valores.isEmpty()) return@forEach
            valores.sort()
            val h = valores.size / 2
            val rep = if (valores.size % 2 == 1) valores[h].toDouble() else (valores[h - 1] + valores[h]) / 2.0
            val propria = p5.optJSONArray(d)?.optInt(1) ?: 0
            ref[d] = arredonda(rep) to (if (propria > 0) propria else if (maximaAnterior > 0) maximaAnterior else 194)
        }
        ref
    }

    private val energiaCompleta: Pair<java.util.TreeMap<String, Int>, Map<String, List<Fator>>> by lazy { calculaEnergia() }
    val energia: java.util.TreeMap<String, Int> get() = energiaCompleta.first
    fun fatores(dia: String): List<Fator>? = energiaCompleta.second[dia]

    private fun calculaEnergia(): Pair<java.util.TreeMap<String, Int>, Map<String, List<Fator>>> {
        val sono = r.serie("sleep")
        val ativos = r.serie("min")
        val carga = r.serie("load")
        val coracao = r.serie("hr")
        fun antes(d: LocalDate, n: Int, i: Int = 0) = List(n) { d.minusDays((it + i).toLong()).toString() }
        fun valores(m: Map<String, Double>, dias: List<String>) = dias.mapNotNull { m[it] }
        fun noites(dias: List<String>) = dias.mapNotNull { r.noite(it) }
        fun deita(n: Noite) = ((n.inicio + 720) % 1440).toDouble()
        val saida = java.util.TreeMap<String, Int>()
        val fatoresPorDia = HashMap<String, List<Fator>>()
        for ((d, horas) in sono) {
            val hoje = data(d) ?: continue
            val f = mutableListOf<Fator>()
            fun soma(nome: String, grupo: String, peso: Int, valor: Double) = f.add(Fator(nome, grupo, peso, arredonda(limita(valor))))
            soma("Sono da noite", "Sono", 15, 100 - max(0.0, 8 - horas) * 25 - max(0.0, horas - 9.5) * 15)
            val semana = valores(sono, antes(hoje, 7))
            if (semana.size >= 3) {
                soma("Média de sono em 7 dias", "Sono", 15, 100 - max(0.0, 8 - media(semana)) * 25)
                soma("Consistência da duração", "Sono", 10, 100 - desvioMedio(semana) * 50)
            }
            val desta = r.noite(d)
            val recentes = noites(antes(hoje, 7))
            if (desta != null && recentes.size >= 3) {
                val espalhado = (desvioMedio(recentes.map(::deita)) + desvioMedio(recentes.map { deita(it) + it.duracao })) / 2
                soma("Regularidade dos horários", "Sono", 10, 100 - max(0.0, espalhado - 20) * 0.8)
                val antigas = noites(antes(hoje, 28, 1))
                if (antigas.size >= 7) {
                    fun meio(n: Noite) = deita(n) + n.duracao / 2.0
                    soma("Horário do sono", "Sono", 5, 100 - max(0.0, abs(meio(desta) - media(antigas.map(::meio))) - 30) * 0.5)
                }
            }
            val ontem = hoje.minusDays(1).toString()
            val razoes = listOf(ativos, carga).mapNotNull { m ->
                val base = valores(m, antes(hoje, 28, 2))
                val v = m[ontem]
                if (v != null && base.size >= 7 && media(base) > 0) v / media(base) else null
            }
            if (razoes.isNotEmpty()) {
                val x = media(razoes)
                soma("Atividade do dia anterior", "Atividade", 20, if (x > 1.3) 100 - (x - 1.3) * 60 else 60 + 40 * min(x, 1.0))
            }
            val ativosRecentes = valores(ativos, antes(hoje, 7, 1))
            if (ativosRecentes.size >= 3) soma("Consistência da atividade", "Atividade", 10, 40.0 + 10 * ativosRecentes.count { it >= 30 })
            val batimentosBase = valores(coracao, antes(hoje, 28, 1))
            val noiteHr = coracao[d]
            if (noiteHr != null && noiteHr != 0.0 && batimentosBase.size >= 3) soma("Batimentos no sono", "Batimentos", 15, 80 - (noiteHr - media(batimentosBase)) * 8)
            if (razoes.isEmpty() && ativosRecentes.size < 3) continue
            fatoresPorDia[d] = f
            saida[d] = arredonda(f.sumOf { (it.peso * it.nota).toDouble() } / f.sumOf { it.peso })
        }
        return saida to fatoresPorDia
    }

    fun fases(dia: String): Fases? {
        val noite = r.noite(dia) ?: return null
        val t = mutableMapOf('a' to 0, 'r' to 0, 'l' to 0, 'd' to 0)
        var ciclos = 0
        var ultima = ' '
        for ((c, m) in noite.fases) {
            if (c in t) t[c] = t.getValue(c) + m
            if (c == 'r' && ultima != 'r') ciclos++
            ultima = c
        }
        val tudo = t.values.sum()
        if (tudo == 0) return null
        return Fases(t, t.mapValues { it.value * 100.0 / tudo }, ciclos)
    }

    fun cochilos(dia: String): Pair<Int, List<Cochilo>> {
        var bonus = 0
        val curta = (r.valor("sleep", dia) ?: 0.0) < r.meta("sleep")
        val itens = r.cochilos(dia).map { (inicio, minutos) ->
            var pontos = 0
            val motivo = if (!curta) "a noite já atingiu a meta"
            else if (minutos < 10) "menos de 10 min"
            else if (minutos > 90) "mais de 90 min"
            else if (inicio >= 900) "começou depois das 15:00"
            else {
                pontos = if (minutos <= 30) 3 else 2
                if (minutos <= 30) "cochilo curto" else "cochilo médio"
            }
            pontos = min(pontos, 5 - bonus)
            bonus += pontos
            Cochilo(inicio, minutos, pontos, motivo)
        }
        return bonus to itens
    }

    fun nota(dia: String): Nota? {
        val x = fases(dia) ?: return null
        val h = r.valor("sleep", dia) ?: return null
        val tempo = limita(100 - max(0.0, 8 - h) * 22)
        val descanso = limita(100 - max(0.0, x.parte.getValue('a') - 5) * 5)
        val profundo = limita(x.parte.getValue('d') / 16 * 100)
        val rem = limita(x.parte.getValue('r') / 22 * 100)
        val ciclos = limita(x.ciclos / 5.0 * 100)
        val base = arredonda(tempo * 0.4 + descanso * 0.2 + profundo * 0.15 + rem * 0.15 + ciclos * 0.1)
        val bonus = min(cochilos(dia).first, 100 - base)
        return Nota(tempo, descanso, profundo, rem, ciclos, x, h, base + bonus, bonus)
    }

    private fun ehNoite(n: Noite): Boolean {
        val h = (n.inicio % 1440) / 60.0
        return h >= r.prefs.noiteInicio || h < r.prefs.noiteFim
    }

    /** Sono que começou fora do horário da noite, avisado como cochilo. */
    fun sonoDeDia(dia: String): Int? {
        val n = r.noite(dia) ?: return null
        val h = (n.inicio % 1440) / 60.0
        return if (h < r.prefs.noiteInicio && h >= r.prefs.noiteFim) n.inicio else null
    }

    fun regularidade(dia: String): Regularidade? {
        val dias = seteDias(dia)
        val lista = dias.mapNotNull { d ->
            val n = r.noite(d)?.takeIf(::ehNoite) ?: return@mapNotNull null
            val i = (n.inicio + 720) % 1440
            Triple(d, i, i + n.duracao)
        }
        if (lista.size < 3) return null
        val di = desvioMedio(lista.map { it.second.toDouble() })
        val df = desvioMedio(lista.map { it.third.toDouble() })
        val t = (di + df) / 2
        val base = if (t <= 30) 0 else if (t <= 60) 1 else if (t <= 90) 2 else 3
        val habitual = media(lista.map { it.second.toDouble() })
        fun noiteDe(d: String) = r.noite(d)?.takeIf(::ehNoite)
        fun curta(d: String) = noiteDe(d)?.let { it.duracao < 360 } == true
        fun ruim(d: String) = noiteDe(d)?.let { curta(d) || abs((it.inicio + 720) % 1440 - habitual) > 90 } == true
        val compensados = dias.filter { d ->
            val n = r.noite(d)
            val longo = (n != null && !ehNoite(n) && n.duracao >= 90) || r.cochilos(d).any { it.second >= 90 }
            val ultima = if (noiteDe(d) != null) d else diaMenos(d, 1)
            longo && (curta(ultima) || (1..3).count { ruim(diaMenos(d, it)) } >= 2)
        }
        val nivel = if (compensados.isNotEmpty()) min(3, base + 1) else base
        return Regularidade(lista, dias, di, df, nivel, compensados)
    }

    /** Leituras de oxigênio da noite, só a partir de cinco. */
    private fun oxigenioDaNoite(dia: String): List<Int>? =
        r.leituras(r.serieDaNoite(dia), "o").filter { it in 70..100 }.takeIf { it.size >= 5 }

    fun respiracao(dia: String): Respiracao? {
        val v = oxigenioDaNoite(dia)
        if (v != null) {
            val m = v.average()
            val menor = v.min()
            val baixo = v.count { it < 90 }
            var q = if (m >= 98) 100.0 else if (m >= 97) 96.0 else if (m >= 96) 92.0 else if (m >= 95) 84.0 else if (m >= 94) 74.0
            else if (m >= 93) 64.0 else if (m >= 90) 52.0 else max(15.0, Math.round((m - 70) * 1.5).toDouble())
            q -= arredonda(baixo.toDouble() / v.size * 120)
            if (menor < 80) q -= 8
            return Respiracao(arredonda(limita(q)), m, menor, v.size, baixo, true)
        }
        val s = r.valor("spo2", dia)?.takeIf { it in 50.0..100.0 } ?: return null
        val q = if (s >= 98) 100.0 else if (s >= 97) 96.0 else if (s >= 96) 92.0 else if (s >= 95) 86.0 else if (s >= 94) 78.0
        else if (s >= 93) 70.0 else if (s >= 90) 60.0 else if (s >= 88) 48.0 else Math.round(s - 40).toDouble()
        return Respiracao(arredonda(limita(q)), s, null, 0, 0, false)
    }

    fun carga(dia: String): Carga? {
        val serie = r.serie("load")
        val fim = data(dia) ?: return null
        fun janela(a: Long) = serie.subMap(fim.minusDays(a).toString(), false, dia, true).values.toList()
        val semana = janela(7)
        val mes = janela(28)
        if (mes.size < 14 || semana.size < 4 || mes.sum() < 50) return null
        return Carga(media(semana) / media(mes), semana.sum(), media(mes) * 7)
    }

    fun prontidao(dia: String): Prontidao {
        val sinais = mutableListOf<Sinal>()
        val falta = mutableListOf<String>()
        val q = nota(dia)
        if (q != null) sinais.add(Sinal(50, q.total.toDouble(), if (q.total >= 70) "O sono ajudou na recuperação." else "O sono ficou abaixo do ideal.", "Sono"))
        else falta.add("sono")
        val datas = referencia.headMap(dia, true).filterValues { it.first > 0 }.keys.toList()
        val u = datas.lastOrNull()
        val base = datas.dropLast(1).takeLast(30).map { referencia.getValue(it).first.toDouble() }
        if (u != null && base.size >= 7 && ChronoUnit.DAYS.between(data(u), data(dia)) <= 3) {
            val dif = referencia.getValue(u).first - media(base)
            sinais.add(Sinal(25, limita(100 - max(0.0, dif) * 8), if (dif > 3) "Batimentos em repouso acima do seu habitual." else "Batimentos em repouso dentro do habitual.", "Repouso"))
        } else falta.add("batimentos em repouso")
        val c = carga(dia)
        if (c != null) sinais.add(
            Sinal(25, limita(100 - max(0.0, c.razao - 1.1) * 100), if (c.razao > 1.3) "Carga de treino acima do habitual." else if (c.razao < 0.8) "Carga de treino leve nesta semana." else "Carga de treino equilibrada.", "Carga")
        ) else falta.add("carga de treino")
        if (sinais.size < 2) return Prontidao(null, sinais, falta)
        val v = min(if (c != null && c.razao > 1.3) 79 else 100, arredonda(sinais.sumOf { it.peso * it.valor } / sinais.sumOf { it.peso }))
        return Prontidao(v, sinais, falta)
    }

    /** Repouso e máxima usados pelo PAI: perfil, depois a noite, depois a idade. */
    fun basesDoPai(dia: String): Pair<Int, Int> {
        val idade = data(dia)?.let { r.idade(it) }
        val estimada = if (idade == null) 190 else arredonda(if (r.feminino()) 206 - 0.88 * idade else 208 - 0.7 * idade)
        val ref = referencia[dia]
        val repouso = arredonda(r.campo("fcrep").toDoubleOrNull()?.takeIf { it > 0 } ?: ref?.first?.takeIf { it > 0 }?.toDouble() ?: 60.0)
        val maxima = arredonda(r.campo("fcmax").toDoubleOrNull()?.takeIf { it > 0 } ?: ref?.second?.takeIf { it > 0 }?.toDouble() ?: estimada.toDouble())
        return repouso to max(maxima, repouso + 30)
    }

    fun taxaDoPai(x: Double): Double = when {
        x.isNaN() || x < 0.45 -> 0.0
        x < 0.6 -> (x - 0.45) / 0.15 * 0.25
        x < 0.75 -> 0.25 + (x - 0.6) / 0.15 * 0.583
        x < 0.9 -> 0.833 + (x - 0.75) / 0.15 * 1.117
        else -> min(2.4, 1.95 + (min(x, 1.05) - 0.9) / 0.15 * 0.45)
    }

    private fun paiDoDia(dia: String): PaiDia? {
        val dados = r.coracaoDoDia(dia) ?: return null
        val (repouso, maxima) = basesDoPai(dia)
        var bruto = 0.0
        var baixa = 0
        var moderada = 0
        var alta = 0
        var n = 0
        for (hr in dados.amostras) {
            if (hr == null || !(hr > 30 && hr < 230)) continue
            n++
            val x = (hr - repouso) / (maxima - repouso)
            val p = taxaDoPai(x) * 15
            if (p <= 0) continue
            bruto += p
            if (x < 0.6) baixa += 15 else if (x < 0.8) moderada += 15 else alta += 15
        }
        return if (n == 0) PaiDia(0.0, 0, 0, 0, true) else PaiDia(bruto, baixa, moderada, alta, false)
    }

    private val semanasPai = HashMap<String, Pai>()

    fun pai(fim: String): Pai = semanasPai.getOrPut(fim) {
        var acumulado = 0
        var comDados = 0
        val dias = (6 downTo 0).map { i ->
            val d = diaMenos(fim, i)
            val p = paiDoDia(d)
            val fator = if (acumulado >= 100) 0.45 else if (acumulado >= 50) 0.72 else 1.0
            var pontos = 0
            if (p != null && !p.vazio) {
                pontos = min(75, arredonda(p.bruto * fator))
                acumulado += pontos
                comDados++
            }
            PaiDaSemana(d, pontos, fator, p)
        }
        Pai(dias, acumulado, comDados)
    }

    private fun horasMin(h: Double): String = arredonda(h * 60).let { "%dh%02d".format(it / 60, it % 60) }

    /** O cartão "Como está seu dia" do Broto. Nulo quando não há nada no dia. */
    fun resumo(dia: String): ResumoDoDia? {
        val hoje = dia == hojeIso
        val h = r.valor("sleep", dia)
        val passos = r.valor("steps", dia)
        val ativos = r.valor("min", dia)
        val estresse = r.valor("stress", dia)
        val treinos = r.treinosDoDia(dia).map { it.optString(1) }
        if (passos == null && ativos == null && treinos.isEmpty() && estresse == null && h == null) return null
        val metaPassos = r.meta("steps")
        val metaMin = r.meta("min")
        val metaSono = r.meta("sleep")
        val curto = h != null && h < metaSono
        val ativo = (passos != null && passos >= metaPassos) || (ativos != null && ativos >= metaMin)
        val frase = t(
            if (curto && ativo) (if (hoje) "Muito movimento e pouco sono. Vá com calma." else "Dia ativo depois de noite curta.")
            else if (curto) (if (hoje) "Noite curta. Comece devagar." else "Você dormiu abaixo da meta.")
            else if (ativo) (if (hoje) "Meta batida. Bom ritmo!" else "Você bateu a meta. Dia ativo!")
            else (if (hoje) "Ainda dá para se mexer um pouco." else "Dia mais parado, e tudo bem.")
        )
        val itens = buildList {
            if (passos != null) add(ItemDoDia("ativ", "Passos", passos, metaPassos, num(passos), num(metaPassos)))
            if (ativos != null) add(ItemDoDia("ativ", "Minutos ativos", ativos, metaMin, num(ativos), num(metaMin)))
            if (h != null) add(ItemDoDia("sono", "Sono da noite", h, metaSono, horasMin(h), "${num(metaSono, 2)} h"))
        }

        fun antes(chave: String) = r.serie(chave).headMap(dia, false).values.toList().takeLast(30)
        fun desvio(chave: String, v: Double?): Double? {
            val a = antes(chave)
            return if (v != null && a.size >= 7 && media(a) > 0) v / media(a) - 1 else null
        }
        val achados = mutableListOf<Achado>()
        fun compara(chave: String, v: Double?, modelo: String, peso: Double) {
            val x = desvio(chave, v) ?: return
            if (abs(x) < 0.15) return
            achados.add(Achado(abs(x) * peso, t(modelo, arredonda(abs(x) * 100), t(if (x > 0) "acima" else "abaixo")), x > 0))
        }
        if (!hoje) {
            compara("steps", passos, "Os passos ficaram %d%% %s do que tem sido comum para você.", 1.0)
            compara("min", ativos, "Os minutos ativos ficaram %d%% %s do que tem sido comum para você.", 0.8)
        }
        compara("sleep", h, "O sono ficou %d%% %s do que tem sido comum para você.", 2.5)

        var seq = 0
        var cursor = if (hoje) diaMenos(dia, 1) else dia
        while ((r.valor("min", cursor) ?: -1.0) >= metaMin) {
            seq++
            cursor = diaMenos(cursor, 1)
        }
        if (seq >= 2) achados.add(Achado(0.4 + seq / 20.0, t("São %d dias seguidos na meta de minutos ativos. A constância está boa.", seq), true))

        val noites = (0..2).mapNotNull { r.valor("sleep", diaMenos(dia, it)) }
        val divida = noites.sumOf { max(0.0, metaSono - it) }
        if (noites.size == 3 && divida >= 2) achados.add(Achado(1.2, t("Nas últimas 3 noites, faltaram %s de sono somados. O cansaço pode ir se acumulando.", horasMin(divida)), false))

        val base = referencia.headMap(dia, false).values.filter { it.first > 0 }.takeLast(30).map { it.first.toDouble() }
        val repouso = referencia[dia]?.first?.takeIf { it > 0 }
        val repousoAlto = repouso != null && base.size >= 7 && repouso - media(base) > 3
        if (repousoAlto) achados.add(Achado(1.5, t("Seus batimentos em repouso estão %d bpm acima do habitual. Isso pede um pouco mais de calma.", arredonda(repouso!! - media(base))), false))
        val pesada = (carga(dia)?.razao ?: 0.0) > 1.5
        if (pesada) achados.add(Achado(1.4, t("A carga de treino subiu rápido nesta semana. Melhor recuperar antes de aumentar de novo."), false))
        achados.sortByDescending { it.peso }

        val falta = if (passos != null) metaPassos - passos else 0.0
        val sonoCurtoDemais = h != null && h < metaSono - 1
        val acao = when {
            repousoAlto || pesada -> t("Hoje eu priorizaria recuperação: um treino leve e bastante água.")
            divida >= 2 || sonoCurtoDemais -> t("Na próxima noite, tente deitar um pouco mais cedo para repor o sono.")
            hoje && falta > 500 -> t("Uma caminhada de uns %d minutos ajuda a chegar na meta de passos.", arredonda(falta / 100))
            else -> t("Pode seguir nesse ritmo. Está funcionando.")
        }
        val humor = if (repousoAlto || pesada) "alerta" else if (divida >= 2 || sonoCurtoDemais) "sono" else if (ativo) "feliz" else "calmo"
        val fala = t(
            when (humor) {
                "alerta" -> "Vamos com calma. Tem um sinal pedindo para você não forçar hoje."
                "sono" -> "A noite foi curta, e o corpo ainda está cobrando esse sono."
                "feliz" -> "O dia está rendendo. Você chegou onde tinha combinado."
                else -> "Nada fora do comum. O dia está dentro do que você costuma fazer."
            }
        )
        val nota = energia[dia]
        val ontem = energia[diaMenos(dia, 1)]
        val amostras = r.coracaoDoDia(dia)?.amostras
        val ultima = amostras?.indexOfLast { it != null } ?: -1
        val dataLonga = data(dia)?.format(DateTimeFormatter.ofPattern(if (Idioma.codigo() == "en") "MMMM d" else "d 'de' MMMM", Idioma.locale())) ?: dia
        val quando = if (ultima >= 0) t("Último registro às %s de %s", relogio((ultima + 1) * 15 - 15), dataLonga) else t("Registros de %s", dataLonga)
        return ResumoDoDia(
            humor, fala, frase, nota, if (nota != null && ontem != null) nota - ontem else null,
            achados.firstOrNull()?.texto ?: acao, acao, quando, itens,
            estresse?.let { nivelDeEstresse(it) }, treinos.distinct(), achados, hoje
        )
    }

    fun nivelDeEstresse(v: Double) = if (v < 40) "baixo" else if (v < 60) "moderado" else "alto"

    fun horarioIdeal(): Horario {
        val idade = r.idade()
        val (de, ate) = when {
            idade == null -> 7 to 9
            idade < 14 -> 9 to 11
            idade < 18 -> 8 to 10
            idade < 65 -> 7 to 9
            else -> 7 to 8
        }
        val noites = r.diasComNoite.mapNotNull { r.noite(it) }.filter { n ->
            val a = volta1440(n.inicio.toDouble())
            (a >= 1080 || a < 600) && n.duracao >= 180
        }.takeLast(7)
        val meta = r.meta("sleep")
        val horas = min(ate.toDouble(), max(de.toDouble(), if (meta > 0) meta else de.toDouble()))
        if (noites.size < 3) return Horario(de, ate, horas, null, null, null)
        val acordar = mediana(noites.map { volta1440((it.inicio + it.duracao).toDouble()) })
        val dormir = volta1440(acordar - horas * 60)
        return Horario(de, ate, horas, acordar, dormir, volta1440((dormir - 45).toDouble()))
    }

    /** Sugestões do Broto na tela de Sono. Nulo quando a noite não existe. */
    fun dicasDoSono(dia: String, agora: LocalTime = LocalTime.now()): DicasDoSono? {
        r.noite(dia) ?: return null
        val x = fases(dia)
        val h = horasDaNoite(dia)
        val meta = r.meta("sleep")
        val semana = (0..6).map { diaMenos(dia, it) }.mapNotNull { r.noite(it) }.filter { n ->
            val a = volta1440(n.inicio.toDouble())
            a >= 1080 || a < 600
        }
        val deitar = semana.map { volta1440((it.inicio + 720).toDouble()).toDouble() }
        val lista = mutableListOf<Dica>()
        if (h != null && h < meta) {
            val falta = arredonda((meta - h) * 60)
            val texto = if (falta < 60) "$falta min" else "${falta / 60}h%02d".format(falta % 60)
            lista.add(Dica(t("Deite mais cedo"), t("Faltaram %s para a sua meta.", texto)))
        }
        if (semana.size >= 3) {
            val v = desvioMedio(deitar)
            if (v > 60) lista.add(Dica(t("Horário mais regular"), t("Sua hora de dormir variou em média %d min nos últimos 7 dias. Escolha um horário e tente repetir.", arredonda(v))))
        }
        if (x != null) {
            if (x.parte.getValue('a') > 9) lista.add(Dica(t("Menos despertares"), t("Você passou %d%% da noite acordado. Quarto escuro, silencioso e fresco costuma ajudar.", arredonda(x.parte.getValue('a')))))
            if (x.parte.getValue('d') < 13) lista.add(Dica(t("Sono profundo"), t("Ficou em %d%% da noite. Evite álcool e refeições pesadas perto de deitar.", arredonda(x.parte.getValue('d')))))
            if (x.parte.getValue('r') < 18) lista.add(Dica(t("Sono REM"), t("Ficou em %d%% da noite. O REM se concentra no fim do sono, então evite encurtar a manhã.", arredonda(x.parte.getValue('r')))))
        }
        val tres = lista.take(3)
        var humor = if (h != null && h < meta - 1) "sono" else if (tres.isNotEmpty()) "calmo" else "feliz"
        var fala = when {
            tres.isEmpty() -> t("A noite ficou boa. Pode repetir o que funcionou.")
            tres.size == 1 -> t("Olhei a sua noite e tem um ajuste que pode ajudar.")
            else -> t("Olhei a sua noite e separei %d ajustes simples.", tres.size)
        }
        val horario = horarioIdeal()
        val tarde = agora.hour >= 22 || agora.hour < 5
        val novas = mutableListOf<Dica>()
        if (horario.dormir != null) novas.add(
            Dica(t("Seu horário ideal"), t("Esteja dormindo até %s e desacelere a partir de %s. A conta considera que você acorda perto de %s.", relogio(horario.dormir), relogio(horario.desacelerar!!), relogio(horario.acordar!!)))
        )
        if (tarde) {
            novas.add(Dica(t("Agora à noite"), t("Baixe as luzes, deixe o celular e mantenha o quarto escuro, silencioso e fresco.")))
            humor = "sono"
            fala = t("Já passou das 22h. Vamos desacelerar?")
        }
        return DicasDoSono(humor, fala, novas + tres.take(max(0, 3 - novas.size)))
    }

    /**
     * Horas que o cartão do Broto usa na tela de Sono.
     * A série do dia manda, como no HTML. Sem ela, vale o tempo dormindo de fato da noite.
     */
    private fun horasDaNoite(dia: String): Double? {
        r.valor("sleep", dia)?.let { return it }
        val noite = r.noite(dia) ?: return null
        val acordado = fases(dia)?.minutos?.get('a') ?: 0
        val horas = ((noite.duracao - acordado).coerceAtLeast(0)) / 60.0
        return horas.takeIf { it > 0.0 }
    }

    fun tendencia(chave: String, nome: String, unidade: String, casas: Int, terciaria: Boolean, sentido: Int, corte: Int, periodo: Int): Tendencia {
        val serie: Map<String, Double> = r.serie(chave)
        val fim = data(r.ultimoDia) ?: LocalDate.now()
        fun janela(i: Int) = serie.entries.filter { (d, _) ->
            val x = ChronoUnit.DAYS.between(data(d), fim)
            x >= periodo * i && x < periodo * (i + 1)
        }.map { it.value }
        val a = janela(0)
        val b = janela(1)
        val minimo = if (chave == "weight") 2.0 else periodo / 3.0
        val ok = a.size >= minimo && b.size >= minimo
        val x = a.takeIf { it.isNotEmpty() }?.let(::media)
        val y = b.takeIf { it.isNotEmpty() }?.let(::media)
        val pct = if (ok && y != null && y != 0.0) (x!! - y) / y * 100 else null
        var grupo = "sem"
        var texto = t("Sem base suficiente")
        var bom: Boolean? = null
        if (pct != null) {
            if (abs(pct) < corte) {
                grupo = "est"
                texto = "→ " + t("Estável")
            } else {
                var s = sentido
                if (chave == "sleep" && x!! >= r.meta("sleep") && y!! >= r.meta("sleep")) s = 0
                grupo = if (s == 0) "out" else if (pct * s > 0) "mel" else "pio"
                texto = "${if (pct > 0) "▲" else "▼"} ${num(abs(pct))}%"
                if (s != 0) bom = grupo == "mel"
            }
        }
        return Tendencia(chave, nome, unidade, casas, terciaria, serie, a, b, x, y, grupo, texto, bom)
    }

    fun comparacoes(): List<Comparacao> {
        val fim = data(r.ultimoDia) ?: LocalDate.now()
        fun mede(chave: String, nome: String, unidade: String, sentido: Int, casas: Int): Comparacao {
            fun periodo(a: Long, b: Long) = r.serie(chave).entries.filter { (d, _) -> ChronoUnit.DAYS.between(data(d), fim).let { it >= a && it < b } }
                .map { it.value }.takeIf { it.isNotEmpty() }?.let(::media)
            val x = periodo(0, 7)
            val y = periodo(7, 14)
            val ok = x != null && y != null
            val d = if (ok) x!! - y!! else 0.0
            val plano = abs(d) < abs(y ?: 0.0) * 0.03
            val cor = if (!ok || plano || sentido == 0) 0 else if (d * sentido > 0) 1 else -1
            val texto = if (!ok) "" else if (plano) "→ " + t("estável") else "${if (d > 0) "▲" else "▼"} ${numFixo(abs(d), casas)} $unidade".trim()
            return Comparacao(chave, nome, unidade, casas, x, y, cor, texto)
        }
        return listOf(
            mede("sleep", "Sono", "h", 1, 1), mede("steps", "Passos", "", 1, 0), mede("min", "Minutos ativos", "min", 1, 0),
            mede("hr", "Coração no sono", "bpm", -1, 0), mede("weight", "Peso", "kg", 0, 1)
        )
    }

    fun padroes(): List<Padrao> {
        val comTreino = r.treinos.map { it.optString(0) }.toSet()
        val fim = data(r.ultimoDia) ?: LocalDate.now()
        fun mede(chave: String, nome: String, unidade: String, atraso: Int, casas: Int): Padrao? {
            val grupos = listOf(mutableListOf<Double>(), mutableListOf<Double>())
            r.serie(chave).forEach { (d, v) ->
                if (ChronoUnit.DAYS.between(data(d), fim) < 365) grupos[if (diaMenos(d, atraso) in comTreino) 0 else 1].add(v)
            }
            if (grupos[0].size < 10 || grupos[1].size < 10) return null
            return Padrao(chave, nome, unidade, casas, grupos.map { media(it) }, grupos.map { it.size })
        }
        return listOfNotNull(
            mede("sleep", "Sono na noite seguinte", "h", 1, 1), mede("hr", "Coração na noite seguinte", "bpm", 1, 0),
            mede("steps", "Passos no dia", "", 0, 0), mede("stress", "Estresse no dia", "de 100", 0, 0)
        )
    }

    fun medalhas(): List<Medalhas> {
        val metaMin = r.meta("min")
        var seq = 0
        var maior = 0
        var anterior: LocalDate? = null
        r.serie("min").forEach { (d, v) ->
            val dia = data(d)
            seq = if (v >= metaMin) (if (anterior != null && anterior!!.plusDays(1) == dia) seq + 1 else 1) else 0
            anterior = if (v >= metaMin) dia else null
            maior = max(maior, seq)
        }
        return listOf(
            Medalhas("Dias na meta de passos", "dias", r.serie("steps").values.count { it >= r.meta("steps") }.toDouble(), listOf(10, 50, 100, 365)),
            Medalhas("Recorde de passos em um dia", "passos", r.serie("steps").values.maxOrNull() ?: 0.0, listOf(10000, 15000, 20000, 30000)),
            Medalhas("Maior sequência de minutos ativos", "dias seguidos", maior.toDouble(), listOf(3, 7, 14, 30)),
            Medalhas("Treinos registrados", "treinos", r.treinos.size.toDouble(), listOf(10, 50, 100, 500)),
            Medalhas("Distância em treinos", "km", r.treinos.sumOf { it.optJSONObject(5)?.optDouble("km", 0.0) ?: 0.0 }, listOf(50, 100, 500, 1000)),
            Medalhas("Noites na meta de sono", "noites", r.serie("sleep").values.count { it >= r.meta("sleep") }.toDouble(), listOf(10, 50, 100, 365))
        )
    }
}

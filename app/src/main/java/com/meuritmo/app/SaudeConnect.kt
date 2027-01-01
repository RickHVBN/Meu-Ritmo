package com.meuritmo.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalBodyTemperatureRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyTemperatureRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.CervicalMucusRecord
import androidx.health.connect.client.records.CyclingPedalingCadenceRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.IntermenstrualBleedingRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.MindfulnessSessionRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OvulationTestRecord
import androidx.health.connect.client.records.PlannedExerciseSessionRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.SexualActivityRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WheelchairPushesRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.reflect.KClass

@OptIn(androidx.health.connect.client.feature.ExperimentalFeatureAvailabilityApi::class)
class SaudeConnect(private val context: Context) {
    private val zona = ZoneId.systemDefault()
    private var andamento: ((String) -> Unit)? = null
    private var parcial: ((String) -> Unit)? = null

    fun definirAndamento(aviso: AndamentoSaude) {
        andamento = { aviso.texto(it) }
    }

    fun definirParcial(aviso: (String) -> Unit) {
        parcial = aviso
    }

    fun estadoBloqueante(): String = runBlocking {
        val o = JSONObject()
        val status = HealthConnectClient.getSdkStatus(context)
        o.put("disponivel", when (status) {
            HealthConnectClient.SDK_AVAILABLE -> "sim"
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "atualizar"
            else -> "nao"
        })
        val perms = JSONArray()
        if (status == HealthConnectClient.SDK_AVAILABLE) {
            try {
                HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
                    .forEach { perms.put(it) }
            } catch (_: Exception) {}
        }
        o.put("permissoes", perms)
        val pedir = JSONArray()
        permissoes(context).forEach { pedir.put(it) }
        o.put("pedir", pedir)
        o.toString()
    }

    fun lerBloqueante(): String = try {
        runBlocking { ler() }
    } catch (e: Throwable) {
        JSONObject().put("erro", e.message ?: "Não consegui ler a Conexão Saúde.").toString()
    }

    fun abrirAjustes() {
        val status = HealthConnectClient.getSdkStatus(context)
        val intent = if (status == HealthConnectClient.SDK_AVAILABLE) {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private suspend fun ler(): String {
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        val historico = granted.any { it.contains("HISTORY") }
        val limite = Instant.now().plusSeconds(60)
        var inicio = if (historico) {
            LocalDate.of(2000, 1, 1).atStartOfDay(zona).toInstant()
        } else {
            limite.minus(30, ChronoUnit.DAYS)
        }
        if (historico) {
            val anoLimite = limite.atZone(zona).year
            var ano = 2000
            while (ano < anoLimite) {
                val a = LocalDate.of(ano, 1, 1).atStartOfDay(zona).toInstant()
                val b0 = LocalDate.of(ano + 1, 1, 1).atStartOfDay(zona).toInstant()
                val b = if (b0.isAfter(limite)) limite else b0
                val filtroAno = TimeRangeFilter.between(a, b)
                suspend fun <T : Record> tem(tipo: KClass<T>): Boolean {
                    if (!granted.contains(HealthPermission.getReadPermission(tipo))) return false
                    return client.readRecords(
                        ReadRecordsRequest(recordType = tipo, timeRangeFilter = filtroAno, pageSize = 1)
                    ).records.isNotEmpty()
                }
                if (tem(StepsRecord::class) || tem(SleepSessionRecord::class) || tem(WeightRecord::class) || tem(HeartRateRecord::class) || tem(ExerciseSessionRecord::class)) {
                    inicio = a
                    break
                }
                ano++
            }
        }
        val passos = mutableMapOf<String, Long>()
        val horaPassos = mutableMapOf<String, DoubleArray>()
        val minutoPassos = mutableMapOf<String, IntArray>()
        val horaKcal = mutableMapOf<String, DoubleArray>()
        val horaTotal = mutableMapOf<String, DoubleArray>()
        val passosTrecho = mutableListOf<Triple<Instant, Instant, Long>>()
        val passosReg = mutableListOf<StepsRecord>()
        val kmTrecho = mutableListOf<Triple<Instant, Instant, Double>>()
        val kcalTrecho = mutableListOf<Triple<Instant, Instant, Double>>()
        val oxSoma = mutableMapOf<String, Double>()
        val oxN = mutableMapOf<String, Int>()
        val hrBaldeSoma = mutableMapOf<String, DoubleArray>()
        val hrBaldeN = mutableMapOf<String, IntArray>()
        val hrMin = mutableMapOf<String, Long>()
        val hrMax = mutableMapOf<String, Long>()
        val leitDia = mutableMapOf<String, MutableList<Pair<Int, Long>>>()
        val hrSonoSoma = mutableMapOf<String, Double>()
        val hrSonoN = mutableMapOf<String, Int>()
        val sonoHrFaixa = mutableMapOf<String, Faixa>()
        val sonoOxFaixa = mutableMapOf<String, Faixa>()
        val sonoOxBaixo = mutableMapOf<String, Int>()
        val treinoHr = mutableMapOf<Int, MutableList<Int>>()
        val corteLeit = limite.minus(14, ChronoUnit.DAYS)
        val sonos = mutableListOf<SleepSessionRecord>()
        val exercicios = mutableListOf<ExerciseSessionRecord>()
        val km = mutableMapOf<String, Double>()
        val kcal = mutableMapOf<String, Double>()
        val total = mutableMapOf<String, Double>()
        val sono = mutableMapOf<String, Double>()
        val noite = mutableMapOf<String, JSONArray>()
        val noiteSessao = mutableMapOf<String, SleepSessionRecord>()
        val peso = mutableMapOf<String, Double>()
        val fcSoma = mutableMapOf<String, Double>()
        val fcN = mutableMapOf<String, Int>()
        val andar = mutableMapOf<String, Double>()
        val agua = mutableMapOf<String, Double>()
        var altura = 0
        var vfc = 0.0
        var regs = 0
        val treinos = JSONArray()

        var deData: String? = null
        var ateData: String? = null
        fun dia(i: Instant): String {
            val d = i.atZone(zona).toLocalDate().toString()
            if (deData == null || d < deData!!) deData = d
            if (ateData == null || d > ateData!!) ateData = d
            return d
        }
        fun horaDe(i: Instant) = i.atZone(zona).hour
        fun minutos(i: Instant): Int {
            val t = i.atZone(zona)
            return t.hour * 60 + t.minute
        }
        var ultimoAviso = 0L
        fun avisar(msg: String) {
            val agora = System.currentTimeMillis()
            if (agora - ultimoAviso < 400) return
            ultimoAviso = agora
            andamento?.invoke("$msg ${regs} registros")
        }
        fun mandarParcial(etapa: String) {
            val o = JSONObject()
            o.put("parcial", true)
            o.put("regs", regs)
            o.put("msg", etapa)
            val dias = JSONObject()
            fun mapa(nome: String, m: Map<String, out Number>) {
                if (m.isEmpty()) return
                val j = JSONObject()
                m.forEach { (d, v) -> j.put(d, v) }
                dias.put(nome, j)
            }
            mapa("steps", passos)
            mapa("sleep", sono)
            mapa("weight", peso)
            if (noite.isNotEmpty()) {
                val j = JSONObject()
                noite.forEach { (d, a) -> j.put(d, a) }
                dias.put("night", j)
            }
            if (treinos.length() > 0) o.put("treinos", treinos)
            o.put("dias", dias)
            parcial?.invoke(o.toString())
            andamento?.invoke("$etapa ${regs} registros")
        }
        suspend fun <T : Record> cada(tipo: KClass<T>, nome: String, quando: (T) -> Instant, ate: (T) -> Instant = quando, bloco: (T) -> Unit) {
            if (!granted.contains(HealthPermission.getReadPermission(tipo))) return
            var cursor = inicio
            while (cursor.isBefore(limite)) {
                val proximo = cursor.plus(90, ChronoUnit.DAYS)
                var fimFatia = if (proximo.isAfter(limite)) limite else proximo
                if (!fimFatia.isAfter(cursor)) {
                    fimFatia = cursor.plusSeconds(1)
                    if (!fimFatia.isBefore(limite)) break
                }
                val filtro = TimeRangeFilter.between(cursor, fimFatia)
                avisar("Lendo $nome de ${cursor.atZone(zona).year}…")
                var token: String? = null
                do {
                    try {
                        val resp = client.readRecords(
                            ReadRecordsRequest(recordType = tipo, timeRangeFilter = filtro, pageSize = 500, pageToken = token)
                        )
                        resp.records.forEach { r ->
                            val marca = quando(r)
                            val fimReg = ate(r)
                            val comecaNaFatia = !marca.isBefore(cursor) && marca.isBefore(fimFatia)
                            val atravessaInicio = cursor == inicio && marca.isBefore(inicio) && fimReg.isAfter(inicio)
                            if (comecaNaFatia || atravessaInicio) {
                                regs++
                                bloco(r)
                            }
                        }
                        token = resp.pageToken
                        avisar("Lendo $nome…")
                    } catch (e: Exception) {
                        break
                    }
                } while (token != null)
                cursor = fimFatia
            }
        }

        cada(StepsRecord::class, "passos", { it.startTime }, { it.endTime }) { r ->
            passosReg.add(r)
        }
        val diasFinos = passosReg.filter { ChronoUnit.MINUTES.between(it.startTime, it.endTime) <= 30 }
            .map { dia(it.startTime) }.toSet()
        for (r in passosReg) {
            val d = dia(r.startTime)
            dia(r.endTime)
            val minutos = ChronoUnit.MINUTES.between(r.startTime, r.endTime)
            if (minutos > 60 && d in diasFinos) continue
            passosTrecho.add(Triple(r.startTime, r.endTime, r.count))
            passos[d] = (passos[d] ?: 0) + r.count
            if (minutos <= 60) {
                if (minutos > 20) espalharHora(r.startTime, r.endTime, r.count.toDouble(), horaPassos)
                else espalhar(r.startTime, r.endTime, r.count.toDouble(), horaPassos, minutoPassos) { _, _ -> }
            }
        }
        passosReg.clear()
        mandarParcial("Passos salvos.")
        cada(DistanceRecord::class, "distância", { it.startTime }, { it.endTime }) { r ->
            val d = dia(r.startTime)
            km[d] = (km[d] ?: 0.0) + r.distance.inMeters / 1000.0
            kmTrecho.add(Triple(r.startTime, r.endTime, r.distance.inMeters / 1000.0))
        }
        cada(ActiveCaloriesBurnedRecord::class, "calorias", { it.startTime }, { it.endTime }) { r ->
            val d = dia(r.startTime)
            val v = r.energy.inKilocalories
            kcal[d] = (kcal[d] ?: 0.0) + v
            espalharHora(r.startTime, r.endTime, v, horaKcal)
            kcalTrecho.add(Triple(r.startTime, r.endTime, v))
        }
        cada(TotalCaloriesBurnedRecord::class, "calorias totais", { it.startTime }, { it.endTime }) { r ->
            val d = dia(r.startTime)
            total[d] = (total[d] ?: 0.0) + r.energy.inKilocalories
            espalharHora(r.startTime, r.endTime, r.energy.inKilocalories, horaTotal)
        }
        cada(ExerciseSessionRecord::class, "exercícios", { it.startTime }, { it.endTime }) { r ->
            exercicios.add(r)
        }
        cada(SleepSessionRecord::class, "sono", { it.startTime }, { it.endTime }) { r ->
            sonos.add(r)
            val d = dia(r.endTime)
            val acordado = r.stages.filter { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE || it.stage == SleepSessionRecord.STAGE_TYPE_OUT_OF_BED }
                .sumOf { (it.endTime.epochSecond - it.startTime.epochSecond).coerceAtLeast(0) }
            val horas = ((r.endTime.epochSecond - r.startTime.epochSecond) - acordado).coerceAtLeast(0) / 3600.0
            sono[d] = (sono[d] ?: 0.0) + horas
            val len = ((r.endTime.epochSecond - r.startTime.epochSecond) / 60).toInt().coerceAtLeast(1)
            val atual = noite[d]
            if (atual == null || len > atual.getInt(1)) {
                noite[d] = JSONArray().put(minutos(r.startTime)).put(len).put(fases(r))
                noiteSessao[d] = r
            }
        }
        mandarParcial("Sono salvo.")
        cada(WeightRecord::class, "peso", { it.time }) { r -> peso[dia(r.time)] = r.weight.inKilograms }
        cada(HeightRecord::class, "altura", { it.time }) { r ->
            val cm = (r.height.inMeters * 100).toInt()
            if (cm in 50..250) altura = cm
        }
        val sonosOrd = sonos.sortedBy { it.startTime }
        val exerciciosOrd = exercicios.withIndex().sortedBy { it.value.startTime }
        cada(OxygenSaturationRecord::class, "oxigênio", { it.time }) { r ->
            val d = dia(r.time)
            val valor = r.percentage.value
            oxSoma[d] = (oxSoma[d] ?: 0.0) + valor
            oxN[d] = (oxN[d] ?: 0) + 1
            val noitesOx = sessoesEm(r.time, sonosOrd).ifEmpty {
                sonosOrd.filter { noiteReg ->
                    !r.time.isBefore(noiteReg.startTime.minusSeconds(30 * 60)) && r.time.isBefore(noiteReg.endTime.plusSeconds(30 * 60))
                }
            }
            for (noiteReg in noitesOx) {
                val diaNoite = dia(noiteReg.endTime)
                if (noiteSessao[diaNoite] !== noiteReg) continue
                val ini = noiteReg.startTime.minusSeconds(30 * 60)
                val fim = noiteReg.endTime.plusSeconds(30 * 60)
                sonoOxFaixa.getOrPut(diaNoite) { Faixa(48) }.add(r.time, valor, ini, fim)
                if (valor < 90) sonoOxBaixo[diaNoite] = (sonoOxBaixo[diaNoite] ?: 0) + 1
            }
        }
        cada(HeartRateRecord::class, "coração", { it.startTime }, { it.endTime }) { r ->
            r.samples.forEach { s ->
                val d = dia(s.time)
                val bpm = s.beatsPerMinute
                val minuto = minutos(s.time)
                for (noiteReg in sessoesEm(s.time, sonosOrd)) {
                    val diaNoite = dia(noiteReg.endTime)
                    hrSonoSoma[diaNoite] = (hrSonoSoma[diaNoite] ?: 0.0) + bpm
                    hrSonoN[diaNoite] = (hrSonoN[diaNoite] ?: 0) + 1
                    if (noiteSessao[diaNoite] === noiteReg) {
                        sonoHrFaixa.getOrPut(diaNoite) { Faixa(48) }.add(s.time, bpm.toDouble(), noiteReg.startTime, noiteReg.endTime)
                    }
                }
                if (sessoesEm(s.time, sonosOrd).isEmpty()) {
                    fcSoma[d] = (fcSoma[d] ?: 0.0) + bpm
                    fcN[d] = (fcN[d] ?: 0) + 1
                    hrMin[d] = minOf(hrMin[d] ?: bpm, bpm)
                    hrMax[d] = maxOf(hrMax[d] ?: bpm, bpm)
                    val balde = (minuto / 15).coerceIn(0, 95)
                    hrBaldeSoma.getOrPut(d) { DoubleArray(96) }[balde] += bpm.toDouble()
                    hrBaldeN.getOrPut(d) { IntArray(96) }[balde]++
                    if (!s.time.isBefore(corteLeit)) {
                        val lista = leitDia.getOrPut(d) { mutableListOf() }
                        lista.add(minuto to bpm)
                        if (lista.size > 480) {
                            val fino = lista.filterIndexed { i, _ -> i % 2 == 0 }
                            lista.clear()
                            lista.addAll(fino)
                        }
                    }
                }
                for (item in exerciciosEm(s.time, exerciciosOrd)) {
                    treinoHr.getOrPut(item.index) { mutableListOf() }.add(bpm.toInt())
                }
            }
        }
        mandarParcial("Coração e oxigênio salvos.")
        cada(RestingHeartRateRecord::class, "repouso", { it.time }) { r ->
            val d = dia(r.time)
            if (fcN[d] == null) {
                fcSoma[d] = r.beatsPerMinute.toDouble()
                fcN[d] = 1
            }
        }
        cada(HeartRateVariabilityRmssdRecord::class, "variabilidade", { it.time }) { r ->
            vfc = r.heartRateVariabilityMillis
        }
        cada(FloorsClimbedRecord::class, "andares", { it.startTime }) { r ->
            val d = dia(r.startTime)
            andar[d] = (andar[d] ?: 0.0) + r.floors
        }
        cada(HydrationRecord::class, "água", { it.startTime }) { r ->
            val d = dia(r.startTime)
            agua[d] = (agua[d] ?: 0.0) + r.volume.inLiters * 1000.0
        }

        val diasJson = JSONObject()
        fun porDia(nome: String, m: Map<String, Number>, casas: Int) {
            if (m.isEmpty()) return
            val o = JSONObject()
            m.forEach { (d, v) ->
                val n = if (casas == 0) Math.round(v.toDouble()) else Math.round(v.toDouble() * 10.0) / 10.0
                if (n.toDouble() > 0) o.put(d, n)
            }
            if (o.length() > 0) diasJson.put(nome, o)
        }
        porDia("steps", passos, 0)
        porDia("km", km, 1)
        val basal = mutableMapOf<String, Double>()
        total.forEach { (d, t) ->
            val ativo = kcal[d] ?: 0.0
            if (t - ativo > 500) basal[d] = t - ativo
        }
        if (kcal.isEmpty()) {
            total.forEach { (d, t) ->
                val base = basal[d]
                if (base != null && t > base) kcal[d] = t - base
            }
        }
        porDia("kcal", kcal, 0)
        porDia("sleep", sono, 1)
        porDia("weight", peso, 1)
        porDia("spo2", oxN.mapValues { (oxSoma[it.key] ?: 0.0) / it.value }, 0)
        val mediasFc = fcN.mapValues { (d, n) -> (fcSoma[d] ?: 0.0) / n }
        porDia("fc", mediasFc, 0)
        val leitJson = JSONObject()
        val hrdayJson = JSONObject()
        for ((d, n) in fcN) {
            if (n <= 0) continue
            val somas = hrBaldeSoma[d] ?: DoubleArray(96)
            val contas = hrBaldeN[d] ?: IntArray(96)
            hrdayJson.put(
                d,
                JSONArray()
                    .put(hrMin[d] ?: 0)
                    .put(hrMax[d] ?: 0)
                    .put((0 until 96).joinToString(",") { i -> if (contas[i] == 0) "" else Math.round(somas[i] / contas[i]).toString() })
            )
            val lista = leitDia[d] ?: continue
            if (lista.isEmpty()) continue
            val linhas = JSONArray()
            val ordenada = lista.sortedBy { it.first }
            val passo = (ordenada.size / 240).coerceAtLeast(1)
            ordenada.filterIndexed { i, _ -> i % passo == 0 }.forEach { (min, bpm) ->
                linhas.put(JSONArray().put(min).put(bpm))
            }
            leitJson.put(d, JSONArray().put("Conexão Saúde").put(linhas))
        }
        if (leitJson.length() > 0) diasJson.put("leit", leitJson)
        porDia("basal", basal, 0)
        porDia("gasto", total, 0)
        if (noite.isNotEmpty()) {
            val o = JSONObject()
            noite.forEach { (d, a) -> o.put(d, a) }
            diasJson.put("night", o)
        }
        if (andar.isNotEmpty()) {
            val o = JSONObject()
            andar.forEach { (d, v) -> if (v > 0) o.put(d, Math.round(v)) }
            if (o.length() > 0) diasJson.put("andar", o)
        }
        porDia("hr", hrSonoN.mapValues { (hrSonoSoma[it.key] ?: 0.0) / it.value }, 0)
        val noitesSerie = JSONObject()
        for ((d, _) in noiteSessao) {
            val serie = JSONObject()
            val bat = sonoHrFaixa[d]?.lista()
            val oxi = sonoOxFaixa[d]?.lista()
            if (bat != null && bat.any { it > 0 }) serie.put("h", JSONArray(bat))
            if (oxi != null && oxi.any { it > 0 }) {
                serie.put("o", JSONArray(oxi))
                serie.put("low", (sonoOxBaixo[d] ?: 0) * 60)
            }
            if (serie.length() > 0) noitesSerie.put(d, serie)
        }
        if (noitesSerie.length() > 0) diasJson.put("sn", noitesSerie)

        for ((indice, ex) in exercicios.withIndex()) {
            val d = dia(ex.endTime)
            val min = ((ex.endTime.epochSecond - ex.startTime.epochSecond) / 60).toInt().coerceAtLeast(1)
            val t = ex.startTime.atZone(zona)
            var kmSessao = somaTrecho(kmTrecho, ex.startTime, ex.endTime)
            var kcalSessao = somaTrecho(kcalTrecho, ex.startTime, ex.endTime)
            var passosSessao = somaTrecho(passosTrecho.map { Triple(it.first, it.second, it.third.toDouble()) }, ex.startTime, ex.endTime)
            var bat = treinoHr[indice] ?: emptyList()
            val agg = agregarTreino(client, granted, ex.startTime, ex.endTime)
            if (kmSessao < 0.01) agg.km?.let { kmSessao = it }
            if (kcalSessao < 1) agg.kcal?.let { kcalSessao = it }
            if (passosSessao < 1) agg.passos?.let { passosSessao = it }
            if (bat.size < 2 && agg.bpm != null) bat = listOf(agg.bpm, agg.bpmMax ?: agg.bpm)
            val o = JSONObject()
            o.put("at", "%02d:%02d".format(t.hour, t.minute))
            o.put("km", Math.round(kmSessao * 100.0) / 100.0)
            o.put("passos", Math.round(passosSessao))
            if (bat.isNotEmpty()) {
                val passo = (bat.size / 80).coerceAtLeast(1)
                o.put("hr", JSONArray(bat.filterIndexed { i, _ -> i % passo == 0 }))
            }
            ex.title?.takeIf { it.isNotBlank() }?.let { o.put("titulo", it) }
            val nome = ex.title?.takeIf { it.isNotBlank() } ?: nomeTreino(ex.exerciseType)
            val rota = ex.exerciseRouteResult
            if (rota is ExerciseRouteResult.Data) {
                val pts = rota.exerciseRoute.route
                if (pts.size > 1) {
                    val passo = (pts.size / 180).coerceAtLeast(1)
                    val linha = JSONArray()
                    pts.forEachIndexed { i, p ->
                        if (i % passo == 0 || i == pts.lastIndex) linha.put(JSONArray().put(p.latitude).put(p.longitude))
                    }
                    o.put("rota", linha)
                }
            }
            treinos.put(JSONArray().put(d).put(nome).put(min).put(Math.round(kcalSessao)).put("Conexão Saúde").put(o))
            if (indice % 10 == 0) {
                avisar("Salvando treinos…")
                mandarParcial("Treinos salvos.")
            }
        }
        if (treinos.length() > 0) mandarParcial("Treinos salvos.")
        val minutosDia = mutableMapOf<String, Int>()
        for (i in 0 until treinos.length()) {
            val a = treinos.getJSONArray(i)
            val d = a.getString(0)
            minutosDia[d] = (minutosDia[d] ?: 0) + a.getInt(2)
        }
        val horas = JSONObject()
        (horaPassos.keys + horaKcal.keys + horaTotal.keys + minutoPassos.keys).forEach { d ->
            val s = horaPassos[d] ?: DoubleArray(24)
            var c = horaKcal[d] ?: DoubleArray(24)
            if (c.all { it <= 0.0 }) {
                val tot = horaTotal[d]
                val base = basal[d]
                if (tot != null && base != null) c = DoubleArray(24) { h -> (tot[h] - base / 24.0).coerceAtLeast(0.0) }
            }
            val mins = minutoPassos[d] ?: IntArray(24 * 60)
            if (s.any { it > 0.0 } || c.any { it > 0.0 } || mins.any { it > 0 }) {
                val o = JSONObject()
                o.put("s", JSONArray(s.map { Math.round(it) }))
                val ativos = JSONArray()
                var somaMin = 0
                for (h in 0 until 24) {
                    var n = 0
                    for (m in 0 until 60) if (mins[h * 60 + m] > 0) n++
                    ativos.put(n)
                    somaMin += n
                }
                o.put("m", ativos)
                o.put("c", JSONArray(c.map { Math.round(it) }))
                horas.put(d, o)
                minutosDia[d] = maxOf(minutosDia[d] ?: 0, somaMin)
            }
        }
        porDia("min", minutosDia, 0)
        if (horas.length() > 0) diasJson.put("hora", horas)
        val extra = SaudeOutros(zona, ::nomeTreino).ler(client, granted, inicio, limite) { avisar(it) }
        regs += extra.second
        val gps = JSONObject()
        for (i in 0 until treinos.length()) {
            val w = treinos.getJSONArray(i)
            val meta = w.optJSONObject(5) ?: continue
            val rota = meta.optJSONArray("rota") ?: continue
            gps.put(w.getString(0) + " " + meta.optString("at"), rota)
            meta.remove("rota")
        }

        val inicioData = deData
        val fimData = ateData
        val dias = if (inicioData != null && fimData != null) {
            ChronoUnit.DAYS.between(LocalDate.parse(inicioData), LocalDate.parse(fimData)).toInt().coerceAtLeast(1)
        } else 0
        return JSONObject()
            .put("dias", diasJson)
            .put("treinos", treinos)
            .put("gps", gps)
            .put("hrday", hrdayJson)
            .put("outros", extra.first)
            .put("agua", JSONObject(agua.mapValues { Math.round(it.value) }))
            .put("altura", altura)
            .put("vfc", Math.round(vfc))
            .put("regs", regs)
            .put("janela", if (historico) dias else 30)
            .put("todo", historico)
            .put("de", inicioData ?: "")
            .put("ate", fimData ?: "")
            .toString()
    }

    private class Faixa(n: Int) {
        private val soma = DoubleArray(n)
        private val cont = IntArray(n)
        fun add(quando: Instant, valor: Double, ini: Instant, fim: Instant) {
            if (quando.isBefore(ini) || !quando.isBefore(fim)) return
            val dur = (fim.epochSecond - ini.epochSecond).coerceAtLeast(1)
            val i = (((quando.epochSecond - ini.epochSecond) * soma.size) / dur).toInt().coerceIn(0, soma.lastIndex)
            soma[i] += valor
            cont[i]++
        }
        fun lista(): List<Int> = List(soma.size) { i -> if (cont[i] == 0) 0 else Math.round(soma[i] / cont[i]).toInt() }
    }

    private fun sessoesEm(quando: Instant, sonos: List<SleepSessionRecord>): List<SleepSessionRecord> {
        val achadas = mutableListOf<SleepSessionRecord>()
        var lo = 0
        var hi = sonos.size
        while (lo < hi) {
            val meio = (lo + hi) ushr 1
            if (sonos[meio].startTime.isAfter(quando)) hi = meio else lo = meio + 1
        }
        var i = lo - 1
        while (i >= 0) {
            val sono = sonos[i]
            if (!quando.isBefore(sono.startTime) && quando.isBefore(sono.endTime)) achadas.add(sono)
            if (sono.startTime.isBefore(quando.minus(2, ChronoUnit.DAYS))) break
            i--
        }
        return achadas
    }

    private fun exerciciosEm(quando: Instant, exercicios: List<IndexedValue<ExerciseSessionRecord>>): List<IndexedValue<ExerciseSessionRecord>> {
        val achados = mutableListOf<IndexedValue<ExerciseSessionRecord>>()
        var lo = 0
        var hi = exercicios.size
        while (lo < hi) {
            val meio = (lo + hi) ushr 1
            if (exercicios[meio].value.startTime.isAfter(quando)) hi = meio else lo = meio + 1
        }
        var i = lo - 1
        while (i >= 0) {
            val item = exercicios[i]
            if (!quando.isBefore(item.value.startTime) && !quando.isAfter(item.value.endTime)) achados.add(item)
            if (item.value.startTime.isBefore(quando.minus(1, ChronoUnit.DAYS))) break
            i--
        }
        return achados
    }

    private fun fases(r: SleepSessionRecord): String {
        if (r.stages.isEmpty()) return ""
        val sb = StringBuilder()
        var pos = r.startTime
        for (g in r.stages.sortedBy { it.startTime }) {
            if (g.startTime.isAfter(pos)) sb.append('x').append(((g.startTime.epochSecond - pos.epochSecond) / 60).coerceAtLeast(0))
            val letra = when (g.stage) {
                SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> 'a'
                SleepSessionRecord.STAGE_TYPE_REM -> 'r'
                SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING -> 'l'
                SleepSessionRecord.STAGE_TYPE_DEEP -> 'd'
                else -> 'x'
            }
            sb.append(letra).append(((g.endTime.epochSecond - g.startTime.epochSecond) / 60).coerceAtLeast(0))
            if (g.endTime.isAfter(pos)) pos = g.endTime
        }
        return sb.toString()
    }

    private fun espalharHora(inicio: Instant, fim: Instant, total: Double, horas: MutableMap<String, DoubleArray>) {
        val minutos = mutableMapOf<String, IntArray>()
        espalhar(inicio, fim, total, horas, minutos) { _, _ -> }
    }

    private fun espalhar(inicio: Instant, fim: Instant, total: Double, horas: MutableMap<String, DoubleArray>, minutos: MutableMap<String, IntArray>, somar: (String, Long) -> Unit) {
        val dur = (fim.epochSecond - inicio.epochSecond).coerceAtLeast(60)
        var t = inicio
        var restante = total
        while (t.isBefore(fim) || (t == inicio && !fim.isAfter(inicio))) {
            val z = t.atZone(zona)
            val d = z.toLocalDate().toString()
            val proximoMin = z.withSecond(0).withNano(0).plusMinutes(1).toInstant()
            val corte = if (proximoMin.isBefore(fim)) proximoMin else fim
            val fatia = (corte.epochSecond - t.epochSecond).coerceAtLeast(1)
            val parte = if (!corte.isBefore(fim)) restante else total * fatia / dur
            restante -= parte
            val min = z.hour * 60 + z.minute
            minutos.getOrPut(d) { IntArray(24 * 60) }[min] += Math.round(parte).toInt()
            horas.getOrPut(d) { DoubleArray(24) }[z.hour] += parte
            somar(d, Math.round(parte))
            if (!corte.isBefore(fim) || !corte.isAfter(t)) break
            t = corte
        }
    }

    private fun serieCardiaca(
        amostras: List<Pair<Instant, Long>>,
        sonos: List<SleepSessionRecord>
    ): Triple<Map<String, Double>, JSONObject, JSONObject> {
        val porDia = mutableMapOf<String, MutableList<Pair<Int, Long>>>()
        val sonoOrd = sonos.sortedBy { it.startTime }
        for ((quando, bpm) in amostras) {
            val z = quando.atZone(zona)
            val d = z.toLocalDate().toString()
            if (dormindo(quando, sonoOrd)) continue
            porDia.getOrPut(d) { mutableListOf() }.add((z.hour * 60 + z.minute) to bpm)
        }
        val medias = mutableMapOf<String, Double>()
        val leit = JSONObject()
        val hrday = JSONObject()
        val recentes = porDia.keys.sorted().takeLast(14).toSet()
        for ((d, lista) in porDia) {
            if (lista.isEmpty()) continue
            medias[d] = lista.map { it.second }.average()
            val baldes = Array(96) { mutableListOf<Long>() }
            for ((min, bpm) in lista) baldes[(min / 15).coerceIn(0, 95)].add(bpm)
            val valores = lista.map { it.second }
            hrday.put(
                d,
                JSONArray()
                    .put(valores.minOrNull() ?: 0)
                    .put(valores.maxOrNull() ?: 0)
                    .put(baldes.joinToString(",") { b -> if (b.isEmpty()) "" else Math.round(b.average()).toString() })
            )
            if (d in recentes) {
                val linhas = JSONArray()
                val ordenada = lista.sortedBy { it.first }
                val passo = (ordenada.size / 240).coerceAtLeast(1)
                ordenada.filterIndexed { i, _ -> i % passo == 0 }.forEach { (min, bpm) ->
                    linhas.put(JSONArray().put(min).put(bpm))
                }
                leit.put(d, JSONArray().put("Conexão Saúde").put(linhas))
            }
        }
        return Triple(medias, leit, hrday)
    }

    private fun dormindo(quando: Instant, sonos: List<SleepSessionRecord>): Boolean {
        var lo = 0
        var hi = sonos.size
        while (lo < hi) {
            val meio = (lo + hi) ushr 1
            if (sonos[meio].startTime.isAfter(quando)) hi = meio else lo = meio + 1
        }
        var i = lo - 1
        while (i >= 0) {
            val sono = sonos[i]
            if (!quando.isBefore(sono.startTime) && quando.isBefore(sono.endTime)) return true
            if (sono.startTime.isBefore(quando.minus(2, ChronoUnit.DAYS))) break
            i--
        }
        return false
    }

    private fun faixas(amostras: List<Pair<Instant, Double>>, ini: Instant, fim: Instant, n: Int = 48): List<Int> {
        val soma = DoubleArray(n)
        val cont = IntArray(n)
        val dur = (fim.epochSecond - ini.epochSecond).coerceAtLeast(1)
        for ((quando, valor) in amostras) {
            if (quando.isBefore(ini) || !quando.isBefore(fim)) continue
            val i = (((quando.epochSecond - ini.epochSecond) * n) / dur).toInt().coerceIn(0, n - 1)
            soma[i] += valor
            cont[i]++
        }
        return List(n) { i -> if (cont[i] == 0) 0 else Math.round(soma[i] / cont[i]).toInt() }
    }

    private data class AggTreino(val km: Double?, val kcal: Double?, val passos: Double?, val bpm: Int?, val bpmMax: Int?)

    private suspend fun agregarTreino(client: HealthConnectClient, granted: Set<String>, ini: Instant, fim: Instant): AggTreino {
        val metricas = mutableSetOf<AggregateMetric<*>>()
        if (granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))) metricas.add(DistanceRecord.DISTANCE_TOTAL)
        if (granted.contains(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class))) metricas.add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
        if (granted.contains(HealthPermission.getReadPermission(StepsRecord::class))) metricas.add(StepsRecord.COUNT_TOTAL)
        if (granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class))) {
            metricas.add(HeartRateRecord.BPM_AVG)
            metricas.add(HeartRateRecord.BPM_MAX)
        }
        if (metricas.isEmpty() || !fim.isAfter(ini)) return AggTreino(null, null, null, null, null)
        return try {
            val r = client.aggregate(AggregateRequest(metricas, TimeRangeFilter.between(ini, fim)))
            val km = r[DistanceRecord.DISTANCE_TOTAL]?.inKilometers
            var kcal = r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
            if ((kcal ?: 0.0) < 1.0 && granted.contains(HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class))) {
                try {
                    val total = client.aggregate(
                        AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), TimeRangeFilter.between(ini, fim))
                    )[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories
                    if (total != null && total > 1.0) kcal = total
                } catch (_: Exception) {}
            }
            AggTreino(
                km,
                kcal,
                r[StepsRecord.COUNT_TOTAL]?.toDouble(),
                r[HeartRateRecord.BPM_AVG]?.toInt(),
                r[HeartRateRecord.BPM_MAX]?.toInt()
            )
        } catch (_: Exception) {
            AggTreino(null, null, null, null, null)
        }
    }

    private fun somaTrecho(lista: List<Triple<Instant, Instant, Double>>, ini: Instant, fim: Instant): Double {
        var soma = 0.0
        for ((a, b, v) in lista) {
            val de = if (a.isAfter(ini)) a else ini
            val ate = if (b.isBefore(fim)) b else fim
            if (!ate.isAfter(de)) continue
            val dur = (b.epochSecond - a.epochSecond).coerceAtLeast(1)
            soma += v * (ate.epochSecond - de.epochSecond).toDouble() / dur
        }
        return soma
    }

    private fun nomeTreino(tipo: Int) = when (tipo) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Corrida"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Caminhada"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Ciclismo"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Trilha"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Natação"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Musculação"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elíptico"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "Treino funcional"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dança"
        else -> "Exercício"
    }

    companion object {
        private val TIPOS = listOf(
            StepsRecord::class,
            StepsCadenceRecord::class,
            DistanceRecord::class,
            ExerciseSessionRecord::class,
            CyclingPedalingCadenceRecord::class,
            ElevationGainedRecord::class,
            WheelchairPushesRecord::class,
            PowerRecord::class,
            SpeedRecord::class,
            Vo2MaxRecord::class,
            SleepSessionRecord::class,
            HeartRateRecord::class,
            RestingHeartRateRecord::class,
            HeartRateVariabilityRmssdRecord::class,
            BloodGlucoseRecord::class,
            BloodPressureRecord::class,
            RespiratoryRateRecord::class,
            BodyTemperatureRecord::class,
            BasalBodyTemperatureRecord::class,
            WeightRecord::class,
            HeightRecord::class,
            BodyFatRecord::class,
            LeanBodyMassRecord::class,
            BoneMassRecord::class,
            BodyWaterMassRecord::class,
            BasalMetabolicRateRecord::class,
            ActiveCaloriesBurnedRecord::class,
            TotalCaloriesBurnedRecord::class,
            FloorsClimbedRecord::class,
            HydrationRecord::class,
            NutritionRecord::class,
            OxygenSaturationRecord::class,
            SexualActivityRecord::class,
            MenstruationFlowRecord::class,
            MenstruationPeriodRecord::class,
            IntermenstrualBleedingRecord::class,
            CervicalMucusRecord::class,
            OvulationTestRecord::class
        )

        private val TIPOS_RECURSO = listOf(
            MindfulnessSessionRecord::class to HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION,
            SkinTemperatureRecord::class to HealthConnectFeatures.FEATURE_SKIN_TEMPERATURE,
            PlannedExerciseSessionRecord::class to HealthConnectFeatures.FEATURE_PLANNED_EXERCISE
        )

        const val ROTA = "android.permission.health.READ_EXERCISE_ROUTE"

        @JvmStatic
        fun permissoes(context: Context): Set<String> {
            val saida = TIPOS.map { HealthPermission.getReadPermission(it) }.toMutableSet()
            saida.add(ROTA)
            saida.add(HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)
            saida.add(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND)
            try {
                val recursos = HealthConnectClient.getOrCreate(context).features
                for ((tipo, recurso) in TIPOS_RECURSO) {
                    if (recursos.getFeatureStatus(recurso) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE)
                        saida.add(HealthPermission.getReadPermission(tipo))
                }
            } catch (_: Exception) {}
            return saida
        }

        @JvmField
        val PEDIR: Set<String> = TIPOS.map { HealthPermission.getReadPermission(it) }.toSet() + setOf(
            ROTA,
            HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY,
            HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
        )

        @JvmField
        val SO_DADOS: Set<String> = TIPOS.map { HealthPermission.getReadPermission(it) }.toSet()

        @JvmStatic
        fun contrato() = PermissionController.createRequestPermissionResultContract()
    }
}

package com.meuritmo.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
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

class SaudeConnect(private val context: Context) {
    private val zona = ZoneId.systemDefault()
    private var andamento: ((String) -> Unit)? = null

    fun definirAndamento(aviso: AndamentoSaude) {
        andamento = { aviso.texto(it) }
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
        o.toString()
    }

    fun lerBloqueante(): String = try {
        runBlocking { ler() }
    } catch (e: Exception) {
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
        val passosTrecho = mutableListOf<Triple<Instant, Instant, Long>>()
        val kmTrecho = mutableListOf<Triple<Instant, Instant, Double>>()
        val kcalTrecho = mutableListOf<Triple<Instant, Instant, Double>>()
        val fcAmostra = mutableListOf<Pair<Instant, Long>>()
        val oxAmostra = mutableListOf<Pair<Instant, Double>>()
        val sonos = mutableListOf<SleepSessionRecord>()
        val exercicios = mutableListOf<ExerciseSessionRecord>()
        val km = mutableMapOf<String, Double>()
        val kcal = mutableMapOf<String, Double>()
        val total = mutableMapOf<String, Double>()
        val sono = mutableMapOf<String, Double>()
        val noite = mutableMapOf<String, JSONArray>()
        val peso = mutableMapOf<String, Double>()
        val ox = mutableMapOf<String, MutableList<Double>>()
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
            if (agora - ultimoAviso < 1500) return
            ultimoAviso = agora
            andamento?.invoke(msg)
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
                    } catch (e: Exception) {
                        break
                    }
                } while (token != null)
                cursor = fimFatia
            }
        }

        cada(StepsRecord::class, "passos", { it.startTime }, { it.endTime }) { r ->
            passosTrecho.add(Triple(r.startTime, r.endTime, r.count))
            val d = dia(r.startTime)
            dia(r.endTime)
            passos[d] = (passos[d] ?: 0) + r.count
            espalhar(r.startTime, r.endTime, r.count.toDouble(), horaPassos, minutoPassos) { _, _ -> }
        }
        cada(DistanceRecord::class, "distância", { it.startTime }, { it.endTime }) { r ->
            val d = dia(r.startTime)
            km[d] = (km[d] ?: 0.0) + r.distance.inMeters / 1000.0
            kmTrecho.add(Triple(r.startTime, r.endTime, r.distance.inMeters / 1000.0))
        }
        cada(ActiveCaloriesBurnedRecord::class, "calorias", { it.startTime }, { it.endTime }) { r ->
            val d = dia(r.startTime)
            val v = r.energy.inKilocalories
            kcal[d] = (kcal[d] ?: 0.0) + v
            horaKcal.getOrPut(d) { DoubleArray(24) }[horaDe(r.startTime)] += v
            kcalTrecho.add(Triple(r.startTime, r.endTime, v))
        }
        cada(TotalCaloriesBurnedRecord::class, "calorias totais", { it.startTime }) { r ->
            val d = dia(r.startTime)
            total[d] = (total[d] ?: 0.0) + r.energy.inKilocalories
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
            }
        }
        cada(WeightRecord::class, "peso", { it.time }) { r -> peso[dia(r.time)] = r.weight.inKilograms }
        cada(HeightRecord::class, "altura", { it.time }) { r ->
            val cm = (r.height.inMeters * 100).toInt()
            if (cm in 50..250) altura = cm
        }
        cada(OxygenSaturationRecord::class, "oxigênio", { it.time }) { r ->
            ox.getOrPut(dia(r.time)) { mutableListOf() }.add(r.percentage.value)
            oxAmostra.add(r.time to r.percentage.value)
        }
        cada(HeartRateRecord::class, "coração", { it.startTime }, { it.endTime }) { r ->
            r.samples.forEach { s ->
                val d = dia(s.time)
                fcSoma[d] = (fcSoma[d] ?: 0.0) + s.beatsPerMinute
                fcN[d] = (fcN[d] ?: 0) + 1
                fcAmostra.add(s.time to s.beatsPerMinute)
            }
        }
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
        porDia("kcal", kcal, 0)
        porDia("sleep", sono, 1)
        porDia("weight", peso, 1)
        val minutosDia = mutableMapOf<String, Int>()
        for (i in 0 until treinos.length()) {
            val a = treinos.getJSONArray(i)
            val d = a.getString(0)
            minutosDia[d] = (minutosDia[d] ?: 0) + a.getInt(2)
        }
        porDia("min", minutosDia, 0)
        porDia("spo2", ox.mapValues { it.value.average() }, 0)
        porDia("fc", fcN.mapValues { (fcSoma[it.key] ?: 0.0) / it.value }, 0)
        val basal = mutableMapOf<String, Double>()
        total.forEach { (d, t) ->
            val ativo = kcal[d] ?: 0.0
            if (t - ativo > 500) basal[d] = t - ativo
        }
        porDia("basal", basal, 0)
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
        val hrSono = mutableMapOf<String, Double>()
        val hrSonoN = mutableMapOf<String, Int>()
        for (sonoReg in sonos) {
            val d = dia(sonoReg.endTime)
            fcAmostra.forEach { (quando, bpm) ->
                if (!quando.isBefore(sonoReg.startTime) && quando.isBefore(sonoReg.endTime)) {
                    hrSono[d] = (hrSono[d] ?: 0.0) + bpm
                    hrSonoN[d] = (hrSonoN[d] ?: 0) + 1
                }
            }
            val oxSono = oxAmostra.filter { (quando, _) -> !quando.isBefore(sonoReg.startTime) && quando.isBefore(sonoReg.endTime) }.map { it.second }
            if (oxSono.isNotEmpty()) ox.getOrPut(d) { mutableListOf() }.addAll(oxSono)
        }
        porDia("hr", hrSonoN.mapValues { (hrSono[it.key] ?: 0.0) / it.value }, 0)

        for (ex in exercicios) {
            val d = dia(ex.endTime)
            val min = ((ex.endTime.epochSecond - ex.startTime.epochSecond) / 60).toInt().coerceAtLeast(1)
            val t = ex.startTime.atZone(zona)
            val kmSessao = somaTrecho(kmTrecho, ex.startTime, ex.endTime)
            val kcalSessao = somaTrecho(kcalTrecho, ex.startTime, ex.endTime)
            val passosSessao = somaTrecho(passosTrecho.map { Triple(it.first, it.second, it.third.toDouble()) }, ex.startTime, ex.endTime)
            val bat = fcAmostra.filter { (quando, _) -> !quando.isBefore(ex.startTime) && !quando.isAfter(ex.endTime) }.map { it.second.toInt() }
            val o = JSONObject()
            o.put("at", "%02d:%02d".format(t.hour, t.minute))
            o.put("km", Math.round(kmSessao * 100.0) / 100.0)
            o.put("passos", Math.round(passosSessao))
            if (bat.isNotEmpty()) o.put("hr", JSONArray(bat))
            ex.title?.takeIf { it.isNotBlank() }?.let { o.put("titulo", it) }
            val nome = ex.title?.takeIf { it.isNotBlank() } ?: nomeTreino(ex.exerciseType)
            treinos.put(JSONArray().put(d).put(nome).put(min).put(Math.round(kcalSessao)).put("Conexão Saúde").put(o))
        }

        val horas = JSONObject()
        (horaPassos.keys + horaKcal.keys + minutoPassos.keys).forEach { d ->
            val s = horaPassos[d] ?: DoubleArray(24)
            val c = horaKcal[d] ?: DoubleArray(24)
            val mins = minutoPassos[d] ?: IntArray(24 * 60)
            if (s.any { it > 0.0 } || c.any { it > 0.0 } || mins.any { it > 0 }) {
                val o = JSONObject()
                o.put("s", JSONArray(s.map { Math.round(it) }))
                val ativos = JSONArray()
                for (h in 0 until 24) {
                    var n = 0
                    for (m in 0 until 60) if (mins[h * 60 + m] > 0) n++
                    ativos.put(n)
                }
                o.put("m", ativos)
                o.put("c", JSONArray(c.map { Math.round(it) }))
                o.put("p", JSONArray(mins.toList()))
                horas.put(d, o)
            }
        }
        if (horas.length() > 0) diasJson.put("hora", horas)

        val inicioData = deData
        val fimData = ateData
        val dias = if (inicioData != null && fimData != null) {
            ChronoUnit.DAYS.between(LocalDate.parse(inicioData), LocalDate.parse(fimData)).toInt().coerceAtLeast(1)
        } else 0
        return JSONObject()
            .put("dias", diasJson)
            .put("treinos", treinos)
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
            DistanceRecord::class,
            ExerciseSessionRecord::class,
            SleepSessionRecord::class,
            HeartRateRecord::class,
            RestingHeartRateRecord::class,
            HeartRateVariabilityRmssdRecord::class,
            WeightRecord::class,
            HeightRecord::class,
            ActiveCaloriesBurnedRecord::class,
            TotalCaloriesBurnedRecord::class,
            FloorsClimbedRecord::class,
            HydrationRecord::class,
            OxygenSaturationRecord::class
        )

        @JvmField
        val PEDIR: Set<String> = TIPOS.map { HealthPermission.getReadPermission(it) }.toSet() +
            "android.permission.health.READ_HEALTH_DATA_HISTORY"

        @JvmField
        val SO_DADOS: Set<String> = TIPOS.map { HealthPermission.getReadPermission(it) }.toSet()

        @JvmStatic
        fun contrato() = PermissionController.createRequestPermissionResultContract()
    }
}

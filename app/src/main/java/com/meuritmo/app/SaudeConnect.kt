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
        val horaKcal = mutableMapOf<String, DoubleArray>()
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
        suspend fun <T : Record> cada(tipo: KClass<T>, nome: String, quando: (T) -> Instant, bloco: (T) -> Unit) {
            if (!granted.contains(HealthPermission.getReadPermission(tipo))) return
            var cursor = inicio
            while (cursor.isBefore(limite)) {
                val proximo = cursor.plus(90, ChronoUnit.DAYS)
                var fimFatia = if (proximo.isAfter(limite)) limite else proximo
                // Garante start < end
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
                            if (!marca.isBefore(cursor) && marca.isBefore(fimFatia)) {
                                regs++
                                bloco(r)
                            }
                        }
                        token = resp.pageToken
                    } catch (e: Exception) {
                        // Ignora fatia com problema e segue
                        break
                    }
                } while (token != null)
                cursor = fimFatia
            }
        }

        cada(StepsRecord::class, "passos", { it.startTime }) { r ->
            val d = dia(r.startTime)
            passos[d] = (passos[d] ?: 0) + r.count
            horaPassos.getOrPut(d) { DoubleArray(24) }[horaDe(r.startTime)] += r.count.toDouble()
        }
        cada(DistanceRecord::class, "distância", { it.startTime }) { r ->
            val d = dia(r.startTime)
            km[d] = (km[d] ?: 0.0) + r.distance.inMeters / 1000.0
        }
        cada(ActiveCaloriesBurnedRecord::class, "calorias", { it.startTime }) { r ->
            val d = dia(r.startTime)
            val v = r.energy.inKilocalories
            kcal[d] = (kcal[d] ?: 0.0) + v
            horaKcal.getOrPut(d) { DoubleArray(24) }[horaDe(r.startTime)] += v
        }
        cada(TotalCaloriesBurnedRecord::class, "calorias totais", { it.startTime }) { r ->
            val d = dia(r.startTime)
            total[d] = (total[d] ?: 0.0) + r.energy.inKilocalories
        }
        cada(ExerciseSessionRecord::class, "exercícios", { it.startTime }) { r ->
            val d = dia(r.endTime)
            val min = ((r.endTime.epochSecond - r.startTime.epochSecond) / 60).toInt().coerceAtLeast(1)
            val t = r.startTime.atZone(zona)
            val o = JSONObject()
            o.put("at", "%02d:%02d".format(t.hour, t.minute))
            o.put("km", 0)
            val nome = r.title?.takeIf { it.isNotBlank() } ?: nomeTreino(r.exerciseType)
            treinos.put(JSONArray().put(d).put(nome).put(min).put(0).put("Conexão Saúde").put(o))
        }
        cada(SleepSessionRecord::class, "sono", { it.startTime }) { r ->
            val d = dia(r.endTime)
            val acordado = r.stages.filter { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE }
                .sumOf { (it.endTime.epochSecond - it.startTime.epochSecond).coerceAtLeast(0) }
            val horas = ((r.endTime.epochSecond - r.startTime.epochSecond) - acordado).coerceAtLeast(0) / 3600.0
            sono[d] = (sono[d] ?: 0.0) + horas
            val len = (horas * 60).toInt()
            val atual = noite[d]
            if (len > 0 && (atual == null || len > atual.getInt(1))) {
                noite[d] = JSONArray().put(minutos(r.startTime)).put(len).put("")
            }
        }
        cada(WeightRecord::class, "peso", { it.time }) { r -> peso[dia(r.time)] = r.weight.inKilograms }
        cada(HeightRecord::class, "altura", { it.time }) { r ->
            val cm = (r.height.inMeters * 100).toInt()
            if (cm in 50..250) altura = cm
        }
        cada(OxygenSaturationRecord::class, "oxigênio", { it.time }) { r ->
            ox.getOrPut(dia(r.time)) { mutableListOf() }.add(r.percentage.value)
        }
        cada(HeartRateRecord::class, "coração", { it.startTime }) { r ->
            val d = dia(r.startTime)
            r.samples.forEach { s ->
                fcSoma[d] = (fcSoma[d] ?: 0.0) + s.beatsPerMinute
                fcN[d] = (fcN[d] ?: 0) + 1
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
        val horas = JSONObject()
        (horaPassos.keys + horaKcal.keys).forEach { d ->
            val s = horaPassos[d] ?: DoubleArray(24)
            val c = horaKcal[d] ?: DoubleArray(24)
            if (s.any { it > 0.0 } || c.any { it > 0.0 }) {
                val o = JSONObject()
                o.put("s", JSONArray(s.map { Math.round(it) }))
                o.put("m", JSONObject.NULL)
                o.put("c", JSONArray(c.map { Math.round(it) }))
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

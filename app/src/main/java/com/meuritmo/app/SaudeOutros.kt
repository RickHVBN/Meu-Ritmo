package com.meuritmo.app

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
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
import androidx.health.connect.client.records.ElevationGainedRecord
import androidx.health.connect.client.records.IntermenstrualBleedingRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.MindfulnessSessionRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OvulationTestRecord
import androidx.health.connect.client.records.PlannedExerciseSessionRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.SexualActivityRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WheelchairPushesRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.PriorityQueue
import kotlin.reflect.KClass

/** Lê os tipos da Conexão Saúde que ainda não têm tela própria e guarda uma cópia local. */
class SaudeOutros(private val zona: ZoneId, private val nomeTreino: (Int) -> String) {
    suspend fun ler(
        client: HealthConnectClient,
        granted: Set<String>,
        inicio: Instant,
        limite: Instant,
        aviso: (String) -> Unit
    ): Pair<JSONObject, Int> {
        val saida = JSONObject()
        var regs = 0
        suspend fun <T : Record> puxar(tipo: KClass<T>, nome: String, quando: (T) -> Instant, valor: (T) -> Any?) {
            if (!granted.contains(HealthPermission.getReadPermission(tipo))) return
            aviso("Lendo $nome…")
            val recentes = PriorityQueue<Pair<Instant, JSONArray>>(compareBy { it.first })
            var n = 0
            var cursor = inicio
            while (cursor.isBefore(limite)) {
                val proximo = cursor.plus(90, ChronoUnit.DAYS)
                val fim = if (proximo.isAfter(limite)) limite else proximo
                if (!fim.isAfter(cursor)) break
                var token: String? = null
                do {
                    try {
                        val resp = client.readRecords(
                            ReadRecordsRequest(recordType = tipo, timeRangeFilter = TimeRangeFilter.between(cursor, fim), pageSize = 500, pageToken = token)
                        )
                        for (r in resp.records) {
                            val marca = quando(r)
                            if (marca.isBefore(cursor) || !marca.isBefore(fim)) continue
                            n++
                            regs++
                            if (recentes.size < LIMITE || marca.isAfter(recentes.peek()!!.first)) {
                                val linha = JSONArray()
                                linha.put(marca.atZone(zona).toLocalDateTime().toString())
                                when (val v = valor(r)) {
                                    null -> linha.put(JSONObject.NULL)
                                    is Number -> linha.put(v)
                                    else -> linha.put(v.toString())
                                }
                                recentes.add(marca to linha)
                                if (recentes.size > LIMITE) recentes.poll()
                            }
                        }
                        token = resp.pageToken
                    } catch (_: Exception) {
                        token = null
                    }
                } while (token != null)
                cursor = fim
            }
            val itens = JSONArray()
            recentes.sortedBy { it.first }.forEach { itens.put(it.second) }
            if (n > 0) saida.put(nome, JSONObject().put("n", n).put("itens", itens))
        }

        puxar(ElevationGainedRecord::class, "elevacao", { it.startTime }) { Math.round(it.elevation.inMeters * 10.0) / 10.0 }
        puxar(WheelchairPushesRecord::class, "cadeira", { it.startTime }) { it.count }
        puxar(PowerRecord::class, "potencia", { it.startTime }) { media(it.samples.map { s -> s.power.inWatts }) }
        puxar(SpeedRecord::class, "velocidade", { it.startTime }) { media(it.samples.map { s -> s.speed.inKilometersPerHour }) }
        puxar(Vo2MaxRecord::class, "vo2", { it.time }) { Math.round(it.vo2MillilitersPerMinuteKilogram * 10.0) / 10.0 }
        puxar(PlannedExerciseSessionRecord::class, "plano", { it.startTime }) { it.title?.takeIf { t -> t.isNotBlank() } ?: nomeTreino(it.exerciseType) }
        puxar(StepsCadenceRecord::class, "cadenciaPassos", { it.startTime }) { media(it.samples.map { s -> s.rate }) }
        puxar(CyclingPedalingCadenceRecord::class, "cadenciaPedal", { it.startTime }) { media(it.samples.map { s -> s.revolutionsPerMinute }) }
        puxar(MindfulnessSessionRecord::class, "mindfulness", { it.startTime }) {
            val min = ((it.endTime.epochSecond - it.startTime.epochSecond) / 60).coerceAtLeast(1)
            (it.title ?: "Sessão") + " · " + min + " min"
        }
        puxar(BodyWaterMassRecord::class, "aguaCorporal", { it.time }) { Math.round(it.mass.inKilograms * 10.0) / 10.0 }
        puxar(BodyFatRecord::class, "gordura", { it.time }) { Math.round(it.percentage.value * 10.0) / 10.0 }
        puxar(LeanBodyMassRecord::class, "massaMagra", { it.time }) { Math.round(it.mass.inKilograms * 10.0) / 10.0 }
        puxar(BoneMassRecord::class, "osso", { it.time }) { Math.round(it.mass.inKilograms * 10.0) / 10.0 }
        puxar(BasalMetabolicRateRecord::class, "metabolica", { it.time }) { Math.round(it.basalMetabolicRate.inKilocaloriesPerDay) }
        puxar(NutritionRecord::class, "nutricao", { it.startTime }) {
            val kcal = it.energy?.inKilocalories?.let { v -> Math.round(v).toString() + " kcal" } ?: ""
            listOf(it.name ?: "Refeição", kcal).filter { s -> s.isNotBlank() }.joinToString(" · ")
        }
        puxar(BloodGlucoseRecord::class, "glicemia", { it.time }) { Math.round(it.level.inMilligramsPerDeciliter) }
        puxar(BloodPressureRecord::class, "pressao", { it.time }) {
            Math.round(it.systolic.inMillimetersOfMercury).toString() + "/" + Math.round(it.diastolic.inMillimetersOfMercury)
        }
        puxar(RespiratoryRateRecord::class, "respiracao", { it.time }) { Math.round(it.rate * 10.0) / 10.0 }
        puxar(BodyTemperatureRecord::class, "temperatura", { it.time }) { Math.round(it.temperature.inCelsius * 10.0) / 10.0 }
        puxar(BasalBodyTemperatureRecord::class, "temperaturaBasal", { it.time }) { Math.round(it.temperature.inCelsius * 10.0) / 10.0 }
        puxar(SkinTemperatureRecord::class, "pele", { it.startTime }) {
            if (it.deltas.isEmpty()) it.baseline?.inCelsius else media(it.deltas.map { d -> d.delta.inCelsius })
        }
        puxar(SexualActivityRecord::class, "atividadeSexual", { it.time }) { it.protectionUsed }
        puxar(MenstruationPeriodRecord::class, "menstruacao", { it.startTime }) {
            ((it.endTime.epochSecond - it.startTime.epochSecond) / 3600).coerceAtLeast(1)
        }
        puxar(MenstruationFlowRecord::class, "fluxo", { it.time }) { it.flow }
        puxar(IntermenstrualBleedingRecord::class, "escape", { it.time }) { 1 }
        puxar(CervicalMucusRecord::class, "muco", { it.time }) { it.appearance }
        puxar(OvulationTestRecord::class, "ovulacao", { it.time }) { it.result }
        return saida to regs
    }

    private companion object {
        const val LIMITE = 400
    }

    private fun media(v: List<Double>): Double? {
        if (v.isEmpty()) return null
        return Math.round(v.average() * 10.0) / 10.0
    }
}

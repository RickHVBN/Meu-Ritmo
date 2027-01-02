package com.meuritmo.app.nativo

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Idioma da versão nativa. Português fica o padrão. Inglês e espanhol entram pela escolha em Ajustes. */
internal object Idioma {
    var escolha by mutableStateOf("sistema")
        private set

    fun iniciar(context: Context) {
        escolha = context.getSharedPreferences("nativo", Context.MODE_PRIVATE).getString("idioma", "sistema") ?: "sistema"
        if (Build.VERSION.SDK_INT >= 33 && escolha != "sistema") definir(context, escolha)
    }

    fun definir(context: Context, valor: String) {
        escolha = valor
        context.getSharedPreferences("nativo", Context.MODE_PRIVATE).edit().putString("idioma", valor).apply()
        if (Build.VERSION.SDK_INT >= 33) {
            val gerente = context.getSystemService(LocaleManager::class.java) ?: return
            gerente.applicationLocales = when (valor) {
                "en" -> LocaleList.forLanguageTags("en")
                "es" -> LocaleList.forLanguageTags("es")
                "pt" -> LocaleList.forLanguageTags("pt-BR")
                else -> LocaleList.getEmptyLocaleList()
            }
        }
    }

    fun codigo(): String {
        if (escolha == "en" || escolha == "es" || escolha == "pt") return escolha
        return when (Locale.getDefault().language) {
            "en" -> "en"
            "es" -> "es"
            else -> "pt"
        }
    }

    fun locale(): Locale = when (codigo()) {
        "en" -> Locale.US
        "es" -> Locale("es", "ES")
        else -> Locale("pt", "BR")
    }
}

private fun modelo(portugues: String): String {
    val codigo = Idioma.codigo()
    if (codigo == "pt") return portugues
    val par = FRASES[portugues] ?: FRASES_NOVAS[portugues] ?: FRASES_TELAS[portugues] ?: return portugues
    return if (codigo == "en") par.first else par.second
}

/** Sem valores para preencher, o %% do modelo vira um % só. */
internal fun t(portugues: String): String = modelo(portugues).replace("%%", "%")

internal fun t(portugues: String, vararg valores: Any): String = modelo(portugues).format(Idioma.locale(), *valores)

/** Traduz o andamento que a leitura da Conexão Saúde ainda manda em português. */
internal fun traduzirAndamento(texto: String): String {
    if (Idioma.codigo() == "pt") return texto
    var saida = texto
    ANDAMENTO.forEach { (pt, par) ->
        val destino = if (Idioma.codigo() == "en") par.first else par.second
        saida = saida.replace(pt, destino)
    }
    return saida
}

private val ANDAMENTO = listOf(
    "Procurando o início do histórico…" to ("Looking for the start of the history…" to "Buscando el inicio del historial…"),
    "Não consegui ler a Conexão Saúde." to ("I could not read Health Connect." to "No pude leer Conexión Salud."),
    "Não consegui abrir as permissões da Conexão Saúde." to ("I could not open Health Connect permissions." to "No pude abrir los permisos de Conexión Salud."),
    "A Conexão Saúde não está disponível neste aparelho." to ("Health Connect is not available on this device." to "Conexión Salud no está disponible en este aparato."),
    "Leitura gravada:" to ("Reading saved:" to "Lectura guardada:"),
    "Salvei" to ("Saved" to "Guardé"),
    "registros até agora." to ("records so far." to "registros hasta ahora."),
    "registros." to ("records." to "registros."),
    " registros" to (" records" to " registros"),
    "Lendo " to ("Reading " to "Leyendo "),
    " salvos." to (" saved." to " guardados."),
    "passos" to ("steps" to "pasos"),
    "distância" to ("distance" to "distancia"),
    "calorias" to ("calories" to "calorías"),
    "sono" to ("sleep" to "sueño"),
    "batimentos" to ("heart rate" to "pulsaciones"),
    "oxigênio" to ("oxygen" to "oxígeno"),
    "peso" to ("weight" to "peso")
)

private val FRASES = mapOf(
    "Atividade" to ("Activity" to "Actividad"),
    "Sono" to ("Sleep" to "Sueño"),
    "Informações Vitais" to ("Vital signs" to "Signos vitales"),
    "Consciência Plena" to ("Mindfulness" to "Atención plena"),
    "Nutrição" to ("Nutrition" to "Nutrición"),
    "Resumo" to ("Summary" to "Resumen"),
    "Tendências" to ("Trends" to "Tendencias"),
    "Metas" to ("Goals" to "Metas"),
    "Perfil" to ("Profile" to "Perfil"),
    "Ajustes" to ("Settings" to "Ajustes"),
    "Dia anterior" to ("Previous day" to "Día anterior"),
    "Próximo dia" to ("Next day" to "Día siguiente"),
    "Treinos" to ("Workouts" to "Entrenos"),
    "Atividade diária" to ("Daily activity" to "Actividad diaria"),
    "Esta tela ainda abre no ícone Meu Ritmo." to ("This screen still opens from the Meu Ritmo icon." to "Esta pantalla todavía se abre desde el icono Meu Ritmo."),
    "Os registros de atenção plena continuam no ícone Meu Ritmo." to ("Mindfulness records are still on the Meu Ritmo icon." to "Los registros de atención plena siguen en el icono Meu Ritmo."),
    "Bom dia" to ("Good morning" to "Buenos días"),
    "Boa tarde" to ("Good afternoon" to "Buenas tardes"),
    "Boa noite" to ("Good evening" to "Buenas noches"),
    "Frequência cardíaca" to ("Heart rate" to "Frecuencia cardíaca"),
    "Treinos da semana" to ("Workouts this week" to "Entrenos de la semana"),
    "Composição corporal" to ("Body composition" to "Composición corporal"),
    "Batimentos no sono" to ("Sleeping heart rate" to "Pulsaciones al dormir"),
    "Oxigênio no sangue" to ("Blood oxygen" to "Oxígeno en sangre"),
    "Sequência de passos" to ("Step streak" to "Racha de pasos"),
    "Passos" to ("Steps" to "Pasos"),
    "Água" to ("Water" to "Agua"),
    "Distância" to ("Distance" to "Distancia"),
    "Calorias ativas" to ("Active calories" to "Calorías activas"),
    "Minutos ativos" to ("Active minutes" to "Minutos activos"),
    "Sem dados" to ("No data" to "Sin datos"),
    "Sem dados nesta data" to ("No data on this date" to "Sin datos en esta fecha"),
    "%d%% da meta" to ("%d%% of the goal" to "%d%% de la meta"),
    "Últimos 7 dias" to ("Last 7 days" to "Últimos 7 días"),
    "Média do dia" to ("Daily average" to "Media del día"),
    "sessão" to ("session" to "sesión"),
    "sessões" to ("sessions" to "sesiones"),
    "Dormindo" to ("Asleep" to "Dormido"),
    "dia" to ("day" to "día"),
    "dias" to ("days" to "días"),
    "Recorde: %s" to ("Record: %s" to "Récord: %s"),
    "Meta batida" to ("Goal reached" to "Meta alcanzada"),
    "Faltam %s ml" to ("%s ml left" to "Faltan %s ml"),
    "passos" to ("steps" to "pasos"),
    "Tempo ativo" to ("Active time" to "Tiempo activo"),
    "de %s" to ("of %s" to "de %s"),
    "Treinos do dia" to ("Workouts today" to "Entrenos del día"),
    "Nenhum treino nesta data." to ("No workout on this date." to "Ningún entreno en esta fecha."),
    "Ver tudo" to ("See all" to "Ver todo"),
    "treino" to ("workout" to "entreno"),
    "treinos" to ("workouts" to "entrenos"),
    "Todo o período" to ("Whole period" to "Todo el período"),
    "Só este dia" to ("This day only" to "Solo este día"),
    "%d treinos" to ("%d workouts" to "%d entrenos"),
    "%d treinos em %s" to ("%d workouts on %s" to "%d entrenos el %s"),
    "Nenhum treino neste recorte." to ("No workouts in this range." to "Ningún entreno en este recorte."),
    "Sem sono registrado nesta data." to ("No sleep recorded on this date." to "No hay sueño registrado en esta fecha."),
    "%s às %s" to ("%s to %s" to "%s a %s"),
    " dormindo" to (" asleep" to " dormido"),
    "Fases do sono" to ("Sleep stages" to "Fases del sueño"),
    "Acordado" to ("Awake" to "Despierto"),
    "Leve" to ("Light" to "Ligero"),
    "Profundo" to ("Deep" to "Profundo"),
    "Sem medições nesta noite." to ("No readings this night." to "Sin mediciones esta noche."),
    " bpm média da noite" to (" bpm night average" to " bpm media de la noche"),
    "Tempo de sono nos últimos 7 dias" to ("Sleep time in the last 7 days" to "Tiempo de sueño en los últimos 7 días"),
    "média por noite" to ("average per night" to "media por noche"),
    "linha: meta %s h" to ("line: goal %s h" to "línea: meta %s h"),
    "Sem registro" to ("No record" to "Sin registro"),
    "Primeiro registro" to ("First record" to "Primer registro"),
    "Na sua média" to ("Around your average" to "En tu media"),
    "acima" to ("above" to "por encima"),
    "abaixo" to ("below" to "por debajo"),
    "Hidratação" to ("Hydration" to "Hidratación"),
    "ml hoje" to ("ml today" to "ml hoy"),
    "Meta" to ("Goal" to "Meta"),
    "Copo" to ("Cup" to "Vaso"),
    "Garrafa" to ("Bottle" to "Botella"),
    "Últimos registros" to ("Latest records" to "Últimos registros"),
    "Gasto de energia" to ("Energy used" to "Gasto de energía"),
    "Ativas" to ("Active" to "Activas"),
    "Movimento e exercícios" to ("Movement and exercise" to "Movimiento y ejercicio"),
    "Peso em %s" to ("Weight on %s" to "Peso el %s"),
    "IMC deste peso" to ("BMI for this weight" to "IMC de este peso"),
    "Baixo peso" to ("Underweight" to "Bajo peso"),
    "Peso adequado" to ("Healthy weight" to "Peso adecuado"),
    "Sobrepeso" to ("Overweight" to "Sobrepeso"),
    "Obesidade" to ("Obesity" to "Obesidad"),
    "Perfil pessoal" to ("Personal profile" to "Perfil personal"),
    "O perfil aparece depois que o Meu Ritmo abrir uma vez." to ("The profile appears after Meu Ritmo opens once." to "El perfil aparece después de abrir Meu Ritmo una vez."),
    "%d anos" to ("%d years" to "%d años"),
    "Peso" to ("Weight" to "Peso"),
    "Altura" to ("Height" to "Altura"),
    "informada" to ("entered" to "indicada"),
    "Seus dados" to ("Your data" to "Tus datos"),
    "Conexão Saúde" to ("Health Connect" to "Conexión Salud"),
    "Ler passos, sono, coração e peso" to ("Read steps, sleep, heart rate and weight" to "Leer pasos, sueño, corazón y peso"),
    "Última leitura: %s registros. Os lembretes continuam os mesmos." to ("Last reading: %s records. Reminders stay the same." to "Última lectura: %s registros. Los recordatorios siguen iguales."),
    "Os registros ficam neste aparelho. Os lembretes continuam os mesmos." to ("Records stay on this device. Reminders stay the same." to "Los registros se quedan en este aparato. Los recordatorios siguen iguales."),
    "Idioma" to ("Language" to "Idioma"),
    "Seguir o celular" to ("Follow the phone" to "Seguir el teléfono"),
    "Português" to ("Portuguese" to "Portugués"),
    "Hoje" to ("Today" to "Hoy"),
    "Ontem" to ("Yesterday" to "Ayer"),
    "Não consegui ler a Conexão Saúde." to ("I could not read Health Connect." to "No pude leer Conexión Salud."),
    "Salvei %d registros até agora." to ("Saved %d records so far." to "Guardé %d registros hasta ahora."),
    "Leitura gravada: %d registros." to ("Reading saved: %d records." to "Lectura guardada: %d registros.")
)

package com.meuritmo.app.nativo

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Canto de grupo do HTML: grande nas pontas e pequeno entre os itens. */
internal fun cantoDeGrupo(indice: Int, total: Int, fora: Dp = 16.dp, dentro: Dp = 4.dp) = RoundedCornerShape(
    topStart = if (indice == 0) fora else dentro,
    topEnd = if (indice == 0) fora else dentro,
    bottomStart = if (indice == total - 1) fora else dentro,
    bottomEnd = if (indice == total - 1) fora else dentro
)

@Composable
internal fun Titulo(texto: String, icone: String? = null) {
    val letra = if (texto.length > 14) Letra.titulo.copy(tamanho = 28f, linha = 36f) else Letra.titulo
    Row(
        Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icone != null) Simbolo(icone, LocalCores.current.texto, 42.dp)
        Texto(texto, letra)
    }
}

@Composable
internal fun Cartao(
    modifier: Modifier = Modifier.fillMaxWidth(),
    cor: Color = LocalCores.current.cartao,
    forma: Shape = RoundedCornerShape(28.dp),
    abrir: (() -> Unit)? = null,
    conteudo: @Composable ColumnScope.() -> Unit
) {
    val toque = if (abrir != null) Modifier.clickable(onClick = abrir) else Modifier
    Column(modifier.clip(forma).background(cor).then(toque).padding(16.dp), content = conteudo)
}

@Composable
internal fun Areas(atual: String?, escolher: (String) -> Unit) {
    val cores = LocalCores.current
    val itens = listOf(
        Triple("ativ", Simbolos.CORRIDA, t("Atividade")),
        Triple("sono", Simbolos.SONO, t("Sono")),
        Triple("vitais", Simbolos.CORACAO, t("Informações Vitais")),
        Triple("mente", Simbolos.MENTE, t("Consciência Plena")),
        Triple("nutri", Simbolos.MACA, t("Nutrição"))
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itens.forEach { (id, simbolo, nome) ->
            val on = atual == id
            Box(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (on) cores.primario else cores.cartao)
                    .clickable { escolher(id) }.semantics { contentDescription = nome },
                contentAlignment = Alignment.Center
            ) {
                Simbolo(simbolo, if (on) cores.sobrePrimario else cores.texto, 22.dp)
            }
        }
    }
}

@Composable
internal fun Barra(atual: String, modifier: Modifier, escolher: (String) -> Unit) {
    val cores = LocalCores.current
    val itens = listOf(
        Triple("home", Simbolos.CASA, t("Resumo")),
        Triple("trend", Simbolos.TENDENCIA, t("Tendências")),
        Triple("conq", Simbolos.ESTRELA, t("Metas")),
        Triple("perfil", Simbolos.PESSOA, t("Perfil")),
        Triple("cfg", Simbolos.AJUSTES, t("Ajustes"))
    )
    val indice = itens.indexOfFirst { it.first == atual }.coerceAtLeast(0)
    val destaque by animateDpAsState(60.dp * indice, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "barra")
    val pilula = RoundedCornerShape(999.dp)
    Box(modifier.shadow(4.dp, pilula).background(cores.alto).padding(8.dp)) {
        Box(Modifier.offset(x = destaque).size(56.dp, 48.dp).background(cores.primario, pilula))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itens.forEach { (id, simbolo, nome) ->
                Box(
                    Modifier.size(56.dp, 48.dp).clip(pilula).clickable { escolher(id) }.semantics { contentDescription = nome },
                    contentAlignment = Alignment.Center
                ) {
                    Simbolo(simbolo, if (atual == id) cores.sobrePrimario else cores.suave, 24.dp)
                }
            }
        }
    }
}

@Composable
internal fun SeletorDia(dia: String, dias: List<String>, escolher: (String) -> Unit) {
    val cores = LocalCores.current
    val indice = dias.indexOf(dia)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SetaDia(Simbolos.ANTERIOR, t("Dia anterior"), indice > 0, RoundedCornerShape(28.dp, 12.dp, 12.dp, 28.dp)) { escolher(dias[indice - 1]) }
        Row(
            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).background(cores.cartao),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Simbolo(Simbolos.AGENDA, cores.primario, 20.dp)
            Spacer(Modifier.width(10.dp))
            Texto(rotuloDia(dia), Letra.botao.copy(tamanho = 16f), linhas = 1)
        }
        SetaDia(Simbolos.PROXIMO, t("Próximo dia"), indice >= 0 && indice < dias.lastIndex, RoundedCornerShape(12.dp, 28.dp, 28.dp, 12.dp)) { escolher(dias[indice + 1]) }
    }
}

@Composable
private fun SetaDia(simbolo: String, nome: String, ativa: Boolean, forma: Shape, ir: () -> Unit) {
    val cores = LocalCores.current
    Box(
        Modifier.width(52.dp).height(56.dp).alpha(if (ativa) 1f else 0.38f).clip(forma).background(cores.recipiente)
            .clickable(enabled = ativa, onClick = ir).semantics { contentDescription = nome },
        contentAlignment = Alignment.Center
    ) {
        Simbolo(simbolo, cores.sobreRecipiente, 36.dp)
    }
}

/** Alternador Resumo e Treinos da atividade. */
@Composable
internal fun Segmento(treinos: Boolean, mudar: (Boolean) -> Unit) {
    val cores = LocalCores.current
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(t("Resumo") to false, t("Treinos") to true).forEachIndexed { i, (nome, valor) ->
            val on = treinos == valor
            val forma = when {
                on -> RoundedCornerShape(16.dp)
                i == 0 -> RoundedCornerShape(28.dp, 8.dp, 8.dp, 28.dp)
                else -> RoundedCornerShape(8.dp, 28.dp, 28.dp, 8.dp)
            }
            Box(
                Modifier.weight(1f).height(48.dp).clip(forma).background(if (on) cores.primario else cores.recipiente)
                    .clickable { mudar(valor) },
                contentAlignment = Alignment.Center
            ) {
                Texto(nome, Letra.botao, if (on) cores.sobrePrimario else cores.sobreRecipiente)
            }
        }
    }
}

@Composable
internal fun Escolha(opcoes: List<String>, escolhida: Int, escolher: (Int) -> Unit) {
    val cores = LocalCores.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        opcoes.forEachIndexed { i, nome ->
            val on = i == escolhida
            val forma = when {
                on -> RoundedCornerShape(20.dp)
                i == 0 -> RoundedCornerShape(20.dp, 8.dp, 8.dp, 20.dp)
                else -> RoundedCornerShape(8.dp, 20.dp, 20.dp, 8.dp)
            }
            Box(
                Modifier.weight(1f).height(48.dp).clip(forma).background(if (on) cores.texto else cores.cartao)
                    .clickable { escolher(i) },
                contentAlignment = Alignment.Center
            ) {
                Texto(nome, Letra.botao.copy(peso = 500), if (on) cores.fundo else cores.sobreRecipiente)
            }
        }
    }
}

/** Item de lista dos Ajustes e da Conexão Saúde: selo redondo, nome e descrição. */
@Composable
internal fun ItemLista(simbolo: String, fundoSelo: Color, titulo: String, descricao: String, forma: Shape, abrir: () -> Unit) {
    val cores = LocalCores.current
    Row(
        Modifier.fillMaxWidth().clip(forma).background(cores.cartao).clickable(onClick = abrir)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).background(fundoSelo, CircleShape), contentAlignment = Alignment.Center) {
            Simbolo(simbolo, cores.sobreRecipiente, 24.dp)
        }
        Column(Modifier.weight(1f)) {
            Texto(titulo, Letra.corpo.copy(peso = 600))
            Texto(descricao, Letra.nota.copy(tamanho = 13f, linha = 18f), cores.suave)
        }
    }
}

@Composable
internal fun BotaoTonal(
    titulo: String,
    modifier: Modifier = Modifier,
    apoio: String? = null,
    simbolo: String? = null,
    onClick: () -> Unit
) {
    val cores = LocalCores.current
    Row(
        modifier.height(if (apoio == null) 48.dp else 64.dp).clip(RoundedCornerShape(999.dp)).background(cores.recipiente)
            .clickable(onClick = onClick).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (simbolo != null) Simbolo(simbolo, cores.sobreRecipiente, 20.dp)
        Column {
            Texto(titulo, if (apoio == null) Letra.botao.copy(peso = 500) else Letra.botao.copy(tamanho = 16f, peso = 800), cores.sobreRecipiente)
            if (apoio != null) Texto(apoio, Letra.apoio, cores.sobreRecipiente)
        }
    }
}

@Composable
internal fun Aviso(texto: String) {
    Cartao { Texto(texto, Letra.apoio, LocalCores.current.suave, Modifier.fillMaxWidth(), TextAlign.Start) }
}

internal fun data(dia: String): LocalDate? = try { LocalDate.parse(dia) } catch (_: Exception) { null }

internal fun rotuloDia(dia: String): String {
    val d = data(dia) ?: return dia
    val hoje = LocalDate.now()
    val local = Idioma.locale()
    val nome = when (d) {
        hoje -> t("Hoje")
        hoje.minusDays(1) -> t("Ontem")
        else -> d.format(DateTimeFormatter.ofPattern("EEE", local)).removeSuffix(".").replaceFirstChar { it.uppercase() }
    }
    val resto = d.format(DateTimeFormatter.ofPattern("d MMM", local)).replace(".", "")
    return if (d.year == hoje.year) "$nome, $resto" else "$nome, $resto ${d.year}"
}

internal fun dataCompleta(dia: String): String {
    val formato = if (Idioma.codigo() == "en") "MM/dd/yyyy" else "dd/MM/yyyy"
    return data(dia)?.format(DateTimeFormatter.ofPattern(formato, Idioma.locale())) ?: dia
}

internal fun dataMedia(dia: String): String = data(dia)?.format(DateTimeFormatter.ofPattern("d MMM", Idioma.locale()))?.replace(".", "") ?: dia

internal fun diaMes(dia: String): String {
    val formato = if (Idioma.codigo() == "en") "MM/dd" else "dd/MM"
    return data(dia)?.format(DateTimeFormatter.ofPattern(formato, Idioma.locale())) ?: dia
}

internal fun mesAno(dia: String): String {
    val formato = if (Idioma.codigo() == "pt") "MMMM 'de' yyyy" else "MMMM yyyy"
    return data(dia)?.format(DateTimeFormatter.ofPattern(formato, Idioma.locale()))?.replaceFirstChar { it.uppercase() } ?: dia
}

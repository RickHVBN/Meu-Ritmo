package com.meuritmo.app.nativo

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.stateDescription
import android.app.DatePickerDialog
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter

/** Canto de grupo do HTML: grande nas pontas e pequeno entre os itens. */
internal fun cantoDeGrupo(indice: Int, total: Int, fora: Dp = 16.dp, dentro: Dp = 4.dp) = RoundedCornerShape(
    topStart = if (indice == 0) fora else dentro,
    topEnd = if (indice == 0) fora else dentro,
    bottomStart = if (indice == total - 1) fora else dentro,
    bottomEnd = if (indice == total - 1) fora else dentro
)

@Composable
internal fun Titulo(texto: String, icone: String? = null, topo: Dp = 16.dp, base: Dp = 20.dp) {
    val letra = if (texto.length > 14) Letra.titulo.copy(tamanho = 28f, linha = 36f) else Letra.titulo
    Row(
        Modifier.padding(start = 4.dp, end = 4.dp, top = topo, bottom = base),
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
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    val desenho = if (abrir != null && forma == RoundedCornerShape(28.dp)) formaDeToque(apertado, Cantos(28.dp), 48.dp) else forma
    val toque = if (abrir != null) Modifier.clickable(fonte, LocalIndication.current, onClick = abrir) else Modifier
    Column(modifier.encolhe(apertado, 0.96f).clip(desenho).background(cor).then(toque).padding(16.dp), content = conteudo)
}

private fun areas() = listOf(
    Triple("ativ", Simbolos.CORRIDA, t("Atividade") to t("Atividade")),
    Triple("sono", Simbolos.SONO, t("Sono") to t("Sono")),
    Triple("vitais", Simbolos.CORACAO, t("Informações Vitais") to t("Vitais")),
    Triple("mente", Simbolos.MENTE, t("Consciência Plena") to t("Mente")),
    Triple("nutri", Simbolos.MACA, t("Nutrição") to t("Nutrição"))
)

@Composable
internal fun Areas(atual: String?, escolher: (String) -> Unit) {
    val cores = LocalCores.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        areas().forEach { (id, simbolo, nomes) ->
            val on = atual == id
            val fonte = remember { MutableInteractionSource() }
            val apertado by fonte.collectIsPressedAsState()
            Column(
                Modifier.weight(1f).height(64.dp).encolhe(apertado, 0.9f)
                    .clip(formaDeToque(apertado, Cantos(16.dp), 8.dp))
                    .background(if (on) cores.primario else cores.cartao)
                    .clickable(fonte, LocalIndication.current) { escolher(id) }.semantics { contentDescription = nomes.first },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Simbolo(simbolo, if (on) cores.sobrePrimario else cores.texto, 22.dp, Modifier.surgeDaForma(on))
                Texto(nomes.second, Letra.nota.copy(tamanho = 11f, linha = 14f, peso = 600), if (on) cores.sobrePrimario else cores.texto, linhas = 1)
            }
        }
    }
}

@Composable
internal fun SeletorDia(dia: String, dias: List<String>, escolher: (String) -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val indice = dias.indexOf(dia)
    val anterior = if (indice >= 0) dias.getOrNull(indice - 1) else dias.lastOrNull { it < dia }
    val proximo = if (indice >= 0) dias.getOrNull(indice + 1) else dias.firstOrNull { it > dia }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SetaDia(Simbolos.ANTERIOR, t("Dia anterior"), anterior != null, Cantos(28.dp, 16.dp, 16.dp, 28.dp)) { anterior?.let(escolher) }
        Row(
            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp)).background(cores.cartao).clickable {
                val atual = runCatching { LocalDate.parse(dia) }.getOrDefault(LocalDate.now())
                DatePickerDialog(contexto, { _, ano, mes, diaDoMes ->
                    val escolhido = "%04d-%02d-%02d".format(ano, mes + 1, diaDoMes)
                    if (dias.isEmpty() || escolhido in dias) escolher(escolhido)
                    else dias.minByOrNull { kotlin.math.abs(LocalDate.parse(it).toEpochDay() - LocalDate.parse(escolhido).toEpochDay()) }?.let(escolher)
                }, atual.year, atual.monthValue - 1, atual.dayOfMonth).apply {
                    dias.minOrNull()?.let { datePicker.minDate = LocalDate.parse(it).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
                    dias.maxOrNull()?.let { datePicker.maxDate = LocalDate.parse(it).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
                }.show()
            },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Simbolo(Simbolos.AGENDA, cores.primario, 20.dp)
            Spacer(Modifier.width(10.dp))
            Texto(rotuloDia(dia), Letra.botao.copy(tamanho = 16f), linhas = 1)
        }
        SetaDia(Simbolos.PROXIMO, t("Próximo dia"), proximo != null, Cantos(16.dp, 28.dp, 28.dp, 16.dp)) { proximo?.let(escolher) }
    }
}

@Composable
private fun SetaDia(simbolo: String, nome: String, ativa: Boolean, cantos: Cantos, ir: () -> Unit) {
    val cores = LocalCores.current
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    val forma = formaDeToque(ativa && apertado, cantos, 12.dp)
    Box(
        Modifier.width(52.dp).height(56.dp).alpha(if (ativa) 1f else 0.38f).clip(forma).background(cores.recipiente)
            .clickable(fonte, LocalIndication.current, enabled = ativa, onClick = ir).semantics { contentDescription = nome },
        contentAlignment = Alignment.Center
    ) {
        Simbolo(simbolo, cores.sobreRecipiente, 36.dp)
    }
}

/** Alternador de duas ou três partes, como o Resumo e Treinos da atividade. */
@Composable
internal fun Segmento(opcoes: List<String>, escolhida: Int, modifier: Modifier = Modifier, altura: Dp = 48.dp, mudar: (Int) -> Unit) {
    val cores = LocalCores.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        opcoes.forEachIndexed { i, nome ->
            val on = escolhida == i
            val fonte = remember { MutableInteractionSource() }
            val apertado by fonte.collectIsPressedAsState()
            val repouso = when {
                on -> Cantos(altura / 2)
                i == 0 -> Cantos(altura / 2, 8.dp, 8.dp, altura / 2)
                i == opcoes.lastIndex -> Cantos(8.dp, altura / 2, altura / 2, 8.dp)
                else -> Cantos(8.dp)
            }
            Box(
                Modifier.weight(if (on) 1.2f else 1f).heightIn(min = altura).clip(formaDeToque(apertado, repouso, 12.dp))
                    .background(if (on) cores.primario else cores.recipiente)
                    .clickable(fonte, LocalIndication.current) { mudar(i) }
                    .semantics { stateDescription = if (on) "✓" else "" }.padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Texto(nome, Letra.botao, if (on) cores.sobrePrimario else cores.sobreRecipiente, alinhar = TextAlign.Center)
            }
        }
    }
}

/** Selo redondo, nome e descrição, dos Ajustes, Perfil e Conexão Saúde. */
@Composable
internal fun ItemLista(
    simbolo: String, fundoSelo: Color, titulo: String, descricao: String, forma: Shape,
    fim: String = Simbolos.CHEVRON_RIGHT, abrir: () -> Unit
) {
    val cores = LocalCores.current
    Row(
        Modifier.fillMaxWidth().toque(0.98f, aoTocar = abrir).clip(forma).background(cores.cartao)
            .padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).background(fundoSelo, CircleShape), contentAlignment = Alignment.Center) {
            Simbolo(simbolo, cores.sobreRecipiente, 22.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Texto(titulo, Letra.corpo.copy(peso = 600))
            if (descricao.isNotEmpty()) Texto(descricao, Letra.nota.copy(tamanho = 13f, linha = 18f), cores.suave)
        }
        Simbolo(fim, cores.suave, 20.dp)
    }
}

@Composable
internal fun BotaoTonal(
    titulo: String,
    modifier: Modifier = Modifier,
    apoio: String? = null,
    simbolo: String? = null,
    preenchido: Boolean = false,
    onClick: () -> Unit
) {
    val cores = LocalCores.current
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    val altura = if (apoio == null) 48.dp else 64.dp
    val forma = formaDeToque(apertado, Cantos(altura / 2), if (apoio == null) 12.dp else 16.dp)
    val tinta = if (preenchido) cores.sobrePrimario else cores.sobreRecipiente
    Row(
        modifier.heightIn(min = altura).encolhe(apertado, 0.92f).clip(forma).background(if (preenchido) cores.primario else cores.recipiente)
            .clickable(fonte, LocalIndication.current, onClick = onClick).padding(horizontal = 18.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (simbolo != null) Simbolo(simbolo, tinta, 20.dp)
        Column {
            Texto(titulo, if (apoio == null) Letra.botao.copy(peso = 500) else Letra.botao.copy(tamanho = 16f, peso = 800), tinta)
            if (apoio != null) Texto(apoio, Letra.apoio, tinta)
        }
    }
}

@Composable
internal fun Aviso(texto: String) {
    Cartao { Texto(texto, Letra.apoio, LocalCores.current.suave, Modifier.fillMaxWidth(), TextAlign.Start) }
}

/** Botão "‹ Voltar" das subtelas. */
@Composable
internal fun Voltar(texto: String = t("Voltar"), voltar: () -> Unit) {
    val cores = LocalCores.current
    Row(
        Modifier.padding(top = 4.dp).toque(0.92f, aoTocar = voltar).clip(RoundedCornerShape(999.dp)).background(cores.cartao)
            .heightIn(min = 48.dp).padding(start = 10.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Simbolo(Simbolos.ANTERIOR, cores.primario, 20.dp)
        Texto(texto, Letra.botao, cores.primario)
    }
}

@Composable
internal fun Secao(titulo: String, modifier: Modifier = Modifier) {
    Texto(titulo, Letra(14f, 20f, 500, 110f, 100f), LocalCores.current.primario, modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp))
}

/** Interruptor com rótulo, no lugar dos botões role="switch" do HTML. */
@Composable
internal fun Chave(titulo: String, descricao: String, ligada: Boolean, forma: Shape, simbolo: String? = null, ativa: Boolean = true, mudar: (Boolean) -> Unit) {
    val cores = LocalCores.current
    Row(
        Modifier.fillMaxWidth().alpha(if (ativa) 1f else 0.4f).clip(forma).background(cores.cartao)
            .clickable(enabled = ativa, role = Role.Switch) { mudar(!ligada) }
            .semantics { stateDescription = if (ligada) "ligado" else "desligado" }
            .padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (simbolo != null) Box(
            Modifier.size(44.dp).background(if (ligada) cores.recipiente else cores.alto, RoundedCornerShape(if (ligada) 16.dp else 22.dp)),
            contentAlignment = Alignment.Center
        ) { Simbolo(simbolo, cores.sobreRecipiente, 22.dp) }
        Column(Modifier.weight(1f)) {
            Texto(titulo, Letra.corpo.copy(peso = 600))
            if (descricao.isNotEmpty()) Texto(descricao, Letra.apoio, cores.suave)
        }
        Interruptor(ligada)
    }
}

@Composable
private fun Interruptor(ligada: Boolean) {
    val cores = LocalCores.current
    Box(
        Modifier.size(52.dp, 32.dp).background(if (ligada) cores.primario else cores.alto, CircleShape).padding(if (ligada) 4.dp else 8.dp),
        contentAlignment = if (ligada) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(if (ligada) 24.dp else 16.dp).background(if (ligada) cores.sobrePrimario else cores.suave, CircleShape), contentAlignment = Alignment.Center) {
            if (ligada) Simbolo(Simbolos.CHECK, cores.primario, 16.dp)
        }
    }
}

/** Lista de escolha única, com o círculo marcado como no HTML. */
@Composable
internal fun Opcoes(opcoes: List<Pair<String, String>>, marcada: String, descricoes: Map<String, String> = emptyMap(), escolher: (String) -> Unit) {
    val cores = LocalCores.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        opcoes.forEachIndexed { i, (codigo, nome) ->
            val on = codigo == marcada
            Row(
                Modifier.fillMaxWidth().clip(if (on) RoundedCornerShape(16.dp) else cantoDeGrupo(i, opcoes.size))
                    .background(if (on) cores.recipiente else cores.cartao)
                    .clickable(role = Role.RadioButton) { escolher(codigo) }
                    .semantics { stateDescription = if (on) "✓" else "" }
                    .padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Texto(nome)
                    descricoes[codigo]?.let { Texto(it, Letra.nota, cores.suave) }
                }
                Box(Modifier.size(20.dp).background(cores.texto, CircleShape).padding(if (on) 6.dp else 2.dp)) {
                    Box(Modifier.size(20.dp).background(if (on) cores.sobrePrimario else cores.cartao, CircleShape))
                }
            }
        }
    }
}

/** Menos, valor e mais, como o passo das metas. */
@Composable
internal fun Passo(valor: String, rotulo: String, menos: () -> Unit, mais: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        BotaoRedondo(Simbolos.REMOVE, t("Diminuir") + ": " + rotulo, menos)
        Texto(valor, Letra(24f, 32f, 800, 110f, 100f), modifier = Modifier.weight(1f), alinhar = TextAlign.Center)
        BotaoRedondo(Simbolos.ADD, t("Aumentar") + ": " + rotulo, mais)
    }
}

@Composable
internal fun BotaoRedondo(simbolo: String, nome: String, acao: () -> Unit) {
    val cores = LocalCores.current
    val fonte = remember { MutableInteractionSource() }
    val apertado by fonte.collectIsPressedAsState()
    Box(
        Modifier.size(56.dp).clip(formaDeToque(apertado, Cantos(28.dp), 12.dp)).background(cores.recipiente)
            .clickable(fonte, LocalIndication.current, onClick = acao).semantics { contentDescription = nome },
        contentAlignment = Alignment.Center
    ) { Simbolo(simbolo, cores.sobreRecipiente, 24.dp) }
}

/** Campo de texto preenchido, gravado quando perde o foco. */
@Composable
internal fun Campo(
    rotulo: String, valor: String, ajuda: String = "", dica: String = "", teclado: KeyboardType = KeyboardType.Text,
    linhas: Int = 1, gravar: (String) -> Unit
) {
    val cores = LocalCores.current
    val digitado = remember(valor) { mutableStateOf(valor) }
    var texto by digitado
    var focado by remember { mutableStateOf(false) }
    val salvo by rememberUpdatedState(valor)
    val aoGravar by rememberUpdatedState(gravar)
    DisposableEffect(digitado) { onDispose { if (digitado.value != salvo) aoGravar(digitado.value) } }
    LaunchedEffect(texto) {
        if (texto != valor) {
            kotlinx.coroutines.delay(600)
            gravar(texto)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Texto(rotulo, Letra.botao)
        if (ajuda.isNotEmpty()) Texto(ajuda, Letra.nota, cores.suave)
        BasicTextField(
            texto, { texto = it },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).onFocusChanged {
                if (focado && !it.isFocused && texto != valor) gravar(texto)
                focado = it.isFocused
            }.semantics { contentDescription = rotulo },
            textStyle = Letra.corpo.estilo().copy(color = cores.texto),
            keyboardOptions = KeyboardOptions(keyboardType = teclado),
            singleLine = linhas == 1,
            minLines = linhas,
            cursorBrush = SolidColor(cores.primario),
            decorationBox = { campo ->
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cores.alto)
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    if (texto.isEmpty() && dica.isNotEmpty()) Texto(dica, Letra.corpo, cores.suave)
                    campo()
                }
            }
        )
    }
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

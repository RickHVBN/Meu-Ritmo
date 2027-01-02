package com.meuritmo.app.nativo

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ImportarDados(dados: DadosNativos, sistema: Sistema, aoImportar: () -> Unit) {
    val cores = LocalCores.current
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var aberto by remember { mutableStateOf("samsung") }
    var senhaZepp by remember { mutableStateOf("") }
    var senhaOpen by remember { mutableStateOf("") }
    var verZepp by remember { mutableStateOf(false) }
    var verOpen by remember { mutableStateOf(false) }
    var estado by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var plano by remember { mutableStateOf<PlanoSamsung?>(null) }
    var arquivoSamsung by remember { mutableStateOf<File?>(null) }
    var nomeSamsung by remember { mutableStateOf("") }
    var importado by remember { mutableStateOf(false) }
    var registro by remember { mutableStateOf("") }

    fun copiar(uri: Uri, nome: String): File {
        val destino = File(contexto.cacheDir, "importar-" + nome.ifBlank { "arquivo" })
        contexto.contentResolver.openInputStream(uri)?.use { entrada -> destino.outputStream().use { entrada.copyTo(it) } }
        return destino
    }

    fun trabalhar(bloco: () -> String) {
        ocupado = true
        escopo.launch {
            val texto = withContext(Dispatchers.IO) {
                try { bloco() } catch (e: SenhaErrada) { t("Senha incorreta.") }
                catch (_: Exception) { t("Não consegui ler esse arquivo.") }
            }
            estado = texto
            ocupado = false
            aoImportar()
        }
    }

    Texto(t("Escolha de onde vêm os dados. O arquivo é lido neste aparelho."), Letra.apoio, cores.suave, Modifier.padding(start = 4.dp, bottom = 12.dp))

    CartaoFonte(
        aberta = aberto == "samsung",
        destaque = true,
        icone = Simbolos.HALTERE,
        titulo = "Samsung Health",
        descricao = t("Passos, sono, treinos, batimentos, peso e estresse."),
        abrir = { aberto = if (aberto == "samsung") "" else "samsung" }
    ) {
        AjudaSamsung()
        if (plano != null && arquivoSamsung != null) {
            val p = plano!!
            val novos = p.itens.sumOf { it.novos + it.maior } + p.treinos.size + p.diasHr.size
            Texto(t(if (importado) "O que entrou" else "O que tem neste arquivo"), Letra.cartao)
            if (nomeSamsung.isNotEmpty()) Texto(nomeSamsung, Letra.apoio, cores.suave)
            Texto(
                t(if (importado) "Estes registros foram gravados neste aparelho." else "Nada foi gravado. Você escolhe se importa."),
                Letra.nota, cores.suave
            )
            Texto(novos.toString(), Letra.numero(36f))
            Texto(
                t(if (importado) "novidades gravadas" else if (novos > 0) "novidades para importar" else "Nada novo neste arquivo"),
                Letra.apoio, cores.suave
            )
            Texto(t(if (importado) "Entrou no app" else "Por medida"), Letra.cartao, modifier = Modifier.padding(top = 8.dp))
            p.itens.forEach { item ->
                val quantidade = item.novos + item.maior
                val rotulo = when {
                    quantidade == 0 -> t("nada novo")
                    importado && quantidade == 1 -> t("1 entrou")
                    importado -> t("%d entraram", quantidade)
                    quantidade == 1 -> t("1 entra")
                    else -> t("%d entram", quantidade)
                }
                SaibaMais(t(item.nome) + " · " + rotulo) {
                    val partes = mutableListOf(t("%d no arquivo", item.noArquivo), t("%d já estavam", item.jaEstavam))
                    if (item.maior > 0) partes.add(t("%d com total maior", item.maior))
                    if (item.nota.isNotEmpty()) partes.add(t(item.nota))
                    Texto(partes.joinToString(" · "), Letra.nota, cores.suave)
                    item.exemplos.forEach { exemplo ->
                        Texto(
                            t("%s: %s → %s %s", dataCompleta(exemplo.dia), num(exemplo.antes, item.decimais), num(exemplo.depois, item.decimais), item.unidade).trim(),
                            Letra.nota, cores.suave
                        )
                    }
                }
            }
            SaibaMais(t("Treinos") + " · " + if (p.treinos.isEmpty()) t("nada novo") else p.treinos.size.toString()) {
                Texto(
                    t("%d no arquivo · %d já estavam · %d caminhadas automáticas de fora", p.treinos.size + p.jaTreinos + p.caminhadas, p.jaTreinos, p.caminhadas),
                    Letra.nota, cores.suave
                )
                p.treinos.take(4).forEach { treino ->
                    Texto("${dataCompleta(treino.dia)} ${treino.hora} · ${treino.nome}", Letra.nota, cores.suave)
                }
                if (p.treinos.size > 4) Texto(t("e mais %d", p.treinos.size - 4), Letra.nota, cores.suave)
            }
            SaibaMais(t("Batimentos") + " · " + if (p.diasHr.isEmpty()) t("nada novo") else t("%d dias", p.diasHr.size)) {
                Texto(t("%d dias com curva · %d já estavam.", p.diasHr.size + p.jaHr, p.jaHr), Letra.nota, cores.suave)
                if (!importado) Texto(t("A média do dia, o coração no sono e a carga são calculados ao importar, só nestes dias."), Letra.nota, cores.suave)
                if (p.soltos == 1) Texto(t("1 leitura solta sem curva ficou de fora."), Letra.nota, cores.suave)
                else if (p.soltos > 1) Texto(t("%d leituras soltas sem curva ficaram de fora.", p.soltos), Letra.nota, cores.suave)
            }
            SaibaMais(t("O que não entra de novo")) {
                Texto(t("Um dia que já está no app permanece. Não é substituído nem somado outra vez."), Letra.nota, cores.suave)
                Texto(t("Em passos, calorias, distância e minutos, o número só sobe quando o arquivo traz um total maior. Diferença de arredondamento fica de fora."), Letra.nota, cores.suave)
                Texto(t("%d caminhadas automáticas não viram treino: os passos delas já estão no dia.", p.caminhadas), Letra.nota, cores.suave)
                val impossiveis = buildList {
                    if (p.invalidosEstresse > 0) add(t("%d de estresse", p.invalidosEstresse))
                    if (p.invalidosBatimentos > 0) add(t("%d de batimentos", p.invalidosBatimentos))
                }
                if (impossiveis.isNotEmpty()) Texto(t("Datas de relógio impossíveis ignoradas: %s.", impossiveis.joinToString(" e ")), Letra.nota, cores.suave)
                val distancia = p.itens.firstOrNull { it.id == "km" }
                if (distancia?.exemplos?.any { it.depois - it.antes >= 5 } == true) {
                    Texto(t("Em alguns dias a distância do arquivo é bem maior que a do app. Os exemplos estão acima. Se não fizer sentido, cancele."), Letra.nota, cores.suave)
                }
            }
            if (importado) {
                BotaoTonal(t("Baixar registro da importação"), Modifier.fillMaxWidth()) {
                    sistema.baixarTexto("Meu-Ritmo-importacao-Samsung.txt", registro)
                }
                BotaoTonal(t("Concluir"), Modifier.fillMaxWidth(), preenchido = true) {
                    plano = null
                    arquivoSamsung = null
                    importado = false
                    registro = ""
                    estado = ""
                }
            } else {
                if (novos > 0) BotaoTonal(t("Importar o que é novo"), Modifier.fillMaxWidth(), preenchido = true) {
                    if (!ocupado) {
                        ocupado = true
                        escopo.launch {
                            val msg = withContext(Dispatchers.IO) {
                                try { gravarSamsung(arquivoSamsung!!, dados, p) }
                                catch (_: Exception) { t("Não consegui ler esse arquivo.") }
                            }
                            if (!msg.startsWith(t("Não consegui"))) {
                                registro = textoDoRegistro(p, nomeSamsung, p.diasHr.size, p.diasHr.size)
                                importado = true
                            }
                            estado = msg
                            ocupado = false
                            aoImportar()
                        }
                    }
                }
                BotaoTonal(t(if (novos > 0) "Cancelar" else "Fechar"), Modifier.fillMaxWidth()) {
                    plano = null
                    arquivoSamsung = null
                    importado = false
                    estado = ""
                }
            }
        } else {
            BotaoArquivo(".zip", destaque = true, ocupado = ocupado) {
                sistema.escolherArquivo(arrayOf("application/zip", "application/octet-stream", "*/*")) { uri, nome ->
                    if (uri == null) return@escolherArquivo
                    ocupado = true
                    estado = t("Lendo o arquivo. Pode demorar alguns minutos.")
                    escopo.launch {
                        val resultado = withContext(Dispatchers.IO) {
                            try {
                                val arquivo = copiar(uri, nome.ifBlank { "samsung.zip" })
                                arquivo to analisarSamsung(arquivo, dados)
                            } catch (_: Exception) { null }
                        }
                        ocupado = false
                        if (resultado == null || !resultado.second.reconhecido) {
                            estado = t("Esse zip não parece uma exportação do Samsung Health. Compacte a pasta de dentro de Samsung Health, não a pasta de fora.")
                        } else {
                            arquivoSamsung = resultado.first
                            plano = resultado.second
                            nomeSamsung = nome.ifBlank { "samsung.zip" }
                            importado = false
                            estado = ""
                        }
                    }
                }
            }
        }
    }
    Espaco(4.dp)
    CartaoFonte(
        aberta = aberto == "zepp",
        destaque = false,
        icone = Simbolos.CAMINHADA,
        titulo = "Xiaomi (Zepp Life)",
        descricao = t("Histórico da Mi Band."),
        abrir = { aberto = if (aberto == "zepp") "" else "zepp" }
    ) {
        CampoSenha(senhaZepp, verZepp, { senhaZepp = it }, { verZepp = !verZepp })
        BotaoArquivo(".zip", destaque = false, ocupado = ocupado) {
            if (senhaZepp.isBlank()) { estado = t("Digite a senha antes de escolher o arquivo."); return@BotaoArquivo }
            sistema.escolherArquivo(arrayOf("application/zip", "application/octet-stream", "*/*")) { uri, nome ->
                if (uri == null) return@escolherArquivo
                estado = t("Lendo o arquivo. Pode demorar alguns minutos.")
                trabalhar { lerZepp(copiar(uri, nome.ifBlank { "zepp.zip" }), senhaZepp, dados) }
            }
        }
    }
    Espaco(4.dp)
    CartaoFonte(
        aberta = aberto == "open",
        destaque = false,
        icone = Simbolos.MONITOR_HEART,
        titulo = "Backup do OpenVitals",
        descricao = t("Arquivo criptografado do app."),
        abrir = { aberto = if (aberto == "open") "" else "open" }
    ) {
        CampoSenha(senhaOpen, verOpen, { senhaOpen = it }, { verOpen = !verOpen })
        BotaoArquivo(".ovbk", destaque = false, ocupado = ocupado) {
            if (senhaOpen.isBlank()) { estado = t("Digite a senha antes de escolher o arquivo."); return@BotaoArquivo }
            sistema.escolherArquivo(arrayOf("*/*")) { uri, nome ->
                if (uri == null) return@escolherArquivo
                estado = t("Lendo o arquivo. Pode demorar alguns minutos.")
                trabalhar { lerOpenVitals(copiar(uri, nome.ifBlank { "backup.ovbk" }), senhaOpen, dados) }
            }
        }
    }
    if (estado.isNotEmpty()) {
        Espaco(8.dp)
        Texto(estado, Letra.apoio, cores.suave, Modifier.fillMaxWidth().padding(horizontal = 4.dp))
    }
}

@Composable
private fun CartaoFonte(
    aberta: Boolean, destaque: Boolean, icone: String, titulo: String, descricao: String,
    abrir: () -> Unit, conteudo: @Composable () -> Unit
) {
    val cores = LocalCores.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (destaque) 28.dp else 20.dp)).background(cores.cartao).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = abrir), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.size(56.dp).clip(if (destaque) CircleShape else RoundedCornerShape(20.dp))
                    .background(if (destaque) cores.primario else cores.recipiente),
                contentAlignment = Alignment.Center
            ) { Simbolo(icone, if (destaque) cores.sobrePrimario else cores.sobreRecipiente, 26.dp) }
            Column(Modifier.weight(1f)) {
                Texto(titulo, Letra(22f, 26f, 750, 112f, 100f))
                Texto(descricao, Letra.nota, cores.suave)
            }
            Simbolo(Simbolos.KEYBOARD_ARROW_DOWN, cores.suave, 22.dp, Modifier.rotate(if (aberta) 180f else 0f))
        }
        if (aberta) conteudo()
    }
}

@Composable
private fun BotaoArquivo(extensao: String, destaque: Boolean, ocupado: Boolean, escolher: () -> Unit) {
    val cores = LocalCores.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp))
            .background(if (destaque) cores.primario else cores.recipiente)
            .clickable(enabled = !ocupado, onClick = escolher)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Texto(t("Escolher arquivo"), Letra.botao, if (destaque) cores.sobrePrimario else cores.sobreRecipiente)
        Texto(extensao, Letra.nota.copy(peso = 700), if (destaque) cores.sobrePrimario else cores.sobreRecipiente, Modifier.padding(start = 8.dp).clip(RoundedCornerShape(999.dp)).background((if (destaque) cores.sobrePrimario else cores.sobreRecipiente).copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
private fun CampoSenha(valor: String, visivel: Boolean, mudar: (String) -> Unit, alternar: () -> Unit) {
    val cores = LocalCores.current
    Box(Modifier.fillMaxWidth()) {
        BasicTextField(
            valor, mudar, Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(cores.alto).padding(start = 16.dp, end = 96.dp, top = 16.dp, bottom = 16.dp),
            textStyle = Letra.corpo.estilo().copy(color = cores.texto),
            cursorBrush = SolidColor(cores.primario),
            visualTransformation = if (visivel) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            decorationBox = { campo ->
                if (valor.isEmpty()) Texto(t("Senha do arquivo"), Letra.corpo, cores.suave)
                campo()
            }
        )
        Texto(
            t(if (visivel) "Ocultar" else "Mostrar"), Letra.botao, cores.primario,
            Modifier.align(Alignment.CenterEnd).clickable(onClick = alternar).padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun AjudaSamsung() {
    val cores = LocalCores.current
    var aberta by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cores.texto.copy(alpha = 0.06f)).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().clickable { aberta = !aberta }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Texto(t("Como baixar no Samsung Health"), Letra.botao, modifier = Modifier.weight(1f))
            Simbolo(Simbolos.KEYBOARD_ARROW_DOWN, cores.primario, 20.dp, Modifier.rotate(if (aberta) 180f else 0f))
        }
        if (aberta) {
            listOf(
                "Abra o Samsung Health e entre em Configurações.",
                "Toque em Baixar dados pessoais e depois em Baixar. O arquivo vem dos servidores da Samsung.",
                "Ao terminar, em Downloads aparece a pasta Samsung Health.",
                "Dentro dela há outra pasta: samsunghealth_, a conta Samsung e um código. O código muda em todo download.",
                "Na primeira vez o celular cria as duas pastas. Se já houver uma exportação, ele só cria a pasta nova dentro de Samsung Health.",
                "Compacte essa pasta de dentro, a da exportação. Não compacte a pasta Samsung Health.",
                "Volte aqui e escolha o zip."
            ).forEachIndexed { i, passo ->
                Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(cores.recipiente), contentAlignment = Alignment.Center) {
                        Texto("${i + 1}", Letra.nota.copy(peso = 700), cores.sobreRecipiente)
                    }
                    Texto(t(passo), Letra.apoio)
                }
            }
            Texto(t("Se o zip reunir várias exportações, entra a lista mais recente de cada tipo."), Letra.nota, cores.suave, Modifier.padding(bottom = 16.dp))
        }
    }
}

package de.arqueirover.obranobolso.ui.screens

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import de.arqueirover.obranobolso.core.TextoRico
import de.arqueirover.obranobolso.ui.common.MenuSuspenso
import de.arqueirover.obranobolso.ui.common.ToastBus
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.core.Compartilhar
import de.arqueirover.obranobolso.core.Midia
import de.arqueirover.obranobolso.ui.common.BotaoWhatsApp
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.SeloDrive
import de.arqueirover.obranobolso.ui.common.Vazio
import de.arqueirover.obranobolso.ui.common.dataLegivel
import de.arqueirover.obranobolso.ui.common.estadoDriveDeNota
import de.arqueirover.obranobolso.ui.theme.FormaBotao

/** Notas em blocos de duas colunas, com edição de texto/desenho e seleção múltipla para excluir. */
@Composable
fun NotasAba(
    notas: List<NotaEntity>,
    fotos: List<FotoEntity>,
    nomes: Map<String, String>,
    acoes: AcoesGaleria,
    onEditar: (NotaEntity) -> Unit = {},
    onExcluirNotas: (List<NotaEntity>) -> Unit = {},
    onReordenar: (List<String>) -> Unit = {},
) {
    if (notas.isEmpty() && fotos.isEmpty()) {
        Vazio(Icones.Notas, stringResource(R.string.notas_vazio))
        return
    }
    var selecionando by remember { mutableStateOf(false) }
    val marcadas = remember { mutableStateListOf<String>() }
    var confirmarExclusao by remember { mutableStateOf(false) }
    var menuDaNota by remember { mutableStateOf<String?>(null) }
    val copiador = LocalClipboardManager.current
    val vibrar = LocalHapticFeedback.current
    val msgCopiado = stringResource(R.string.comum_copiado)

    if (notas.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selecionando) {
                Text(
                    "${marcadas.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                if (marcadas.isNotEmpty()) {
                    IconButton(onClick = { confirmarExclusao = true }) {
                        Icon(Icones.Lixo, contentDescription = stringResource(R.string.comum_excluir), tint = MaterialTheme.colorScheme.error)
                    }
                }
                IconButton(onClick = { selecionando = false; marcadas.clear() }) {
                    Icon(Icones.Fechar, contentDescription = stringResource(R.string.comum_cancelar))
                }
            } else {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { selecionando = true; marcadas.clear() }) {
                    Icon(Icones.CaixaCheia, contentDescription = stringResource(R.string.galeria_selecionar))
                }
            }
        }
        var ordemLocal by remember(notas) { mutableStateOf(notas) }
        var arrastandoId by remember { mutableStateOf<String?>(null) }
        var deslocamentoArrasto by remember { mutableStateOf(Offset.Zero) }
        var baseCentroArrasto by remember { mutableStateOf(Offset.Zero) }
        val limitesBlocos = remember { mutableStateMapOf<String, Rect>() }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Cada coluna tem altura própria, para os blocos se ajustarem sem buracos.
            listOf(0, 1).forEach { coluna ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ordemLocal.filterIndexed { i, _ -> i % 2 == coluna }.forEach { nota ->
                        val marcada = nota.id in marcadas
                        val arrastandoEste = arrastandoId == nota.id
                        BlocoNota(
                            n = nota,
                            driveLigado = acoes.driveLigado,
                            selecionando = selecionando,
                            marcada = marcada,
                            arrastando = arrastandoEste,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    if (!arrastandoEste) {
                                        limitesBlocos[nota.id] = coords.boundsInRoot()
                                    }
                                }
                                .zIndex(if (arrastandoEste) 10f else 0f)
                                .graphicsLayer {
                                    if (arrastandoEste) {
                                        translationX = deslocamentoArrasto.x
                                        translationY = deslocamentoArrasto.y
                                        scaleX = 1.03f
                                        scaleY = 1.03f
                                    }
                                }
                                .pointerInput(nota.id, selecionando, ordemLocal.size) {
                                    if (selecionando) return@pointerInput
                                    var andou = 0f
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            andou = 0f
                                            vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                                            arrastandoId = nota.id
                                            deslocamentoArrasto = Offset.Zero
                                            baseCentroArrasto = limitesBlocos[nota.id]?.center ?: Offset.Zero
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            andou += dragAmount.getDistance()
                                            deslocamentoArrasto += dragAmount
                                            val pontoAtual = baseCentroArrasto + deslocamentoArrasto
                                            val alvo = limitesBlocos.entries.firstOrNull { (outroId, rect) ->
                                                outroId != nota.id && rect.contains(pontoAtual)
                                            }?.key
                                            if (alvo != null) {
                                                val lista = ordemLocal.toMutableList()
                                                val de = lista.indexOfFirst { it.id == nota.id }
                                                val para = lista.indexOfFirst { it.id == alvo }
                                                if (de >= 0 && para >= 0 && de != para) {
                                                    val movido = lista.removeAt(de)
                                                    lista.add(para, movido)
                                                    ordemLocal = lista
                                                    baseCentroArrasto = limitesBlocos[alvo]?.center ?: pontoAtual
                                                    deslocamentoArrasto = Offset.Zero
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            val finalIds = ordemLocal.map { it.id }
                                            arrastandoId = null
                                            deslocamentoArrasto = Offset.Zero
                                            // Segurar e soltar no mesmo lugar abre o menu; arrastar muda a ordem.
                                            if (andou < viewConfiguration.touchSlop) {
                                                if (nota.texto.isNotBlank()) menuDaNota = nota.id
                                            } else {
                                                onReordenar(finalIds)
                                            }
                                        },
                                        onDragCancel = {
                                            arrastandoId = null
                                            deslocamentoArrasto = Offset.Zero
                                            ordemLocal = notas
                                        },
                                    )
                                },
                            onAlternarMarcacao = {
                                if (marcada) marcadas.remove(nota.id) else marcadas.add(nota.id)
                            },
                            onEditar = { onEditar(nota) },
                            menuAberto = menuDaNota == nota.id,
                            onFecharMenu = { menuDaNota = null },
                            // Copia só o texto; as quebras de linha ficam e o título leva uma linha em branco.
                            onCopiar = {
                                copiador.setText(AnnotatedString(TextoRico.semFormato(nota.texto)))
                                ToastBus.sucesso(msgCopiado)
                            },
                        )
                    }
                }
            }
        }
    }
    if (fotos.isNotEmpty()) Galeria(fotos, nomes, acoes)

    if (confirmarExclusao) {
        val alvos = notas.filter { it.id in marcadas }
        DuplaConfirmacao(
            pergunta = stringResource(R.string.notas_confirmar_excluir),
            onConfirmar = {
                onExcluirNotas(alvos)
                selecionando = false
                marcadas.clear()
            },
            onFechar = { confirmarExclusao = false },
        )
    }
}

@Composable
private fun BlocoNota(
    n: NotaEntity,
    driveLigado: Boolean,
    selecionando: Boolean,
    marcada: Boolean,
    arrastando: Boolean = false,
    modifier: Modifier = Modifier,
    onAlternarMarcacao: () -> Unit,
    onEditar: () -> Unit,
    menuAberto: Boolean = false,
    onFecharMenu: () -> Unit = {},
    onCopiar: () -> Unit = {},
) {
    val (icone, tipo) = when {
        n.tipo == "audio" -> Icones.Mic to R.string.notas_gravacao_audio
        n.tipo == "video" -> Icones.Video to R.string.notas_gravacao_video
        n.tipo == "desenho" -> Icones.Desenho to R.string.notas_tipo_desenho
        else -> Icones.Nota to R.string.notas_tipo_nota
    }
    val editavel = n.tipo == "nota" || n.tipo == "alerta" || n.tipo == "solicitar_cliente" || n.tipo == "desenho"
    Card(
        border = when {
            arrastando -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            marcada -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            else -> null
        },
        modifier = modifier
            .fillMaxWidth()
            .let { if (selecionando) it.clickable(onClick = onAlternarMarcacao) else it },
    ) {
        MenuSuspenso(expanded = menuAberto, onDismissRequest = onFecharMenu) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.texto_copiar)) },
                leadingIcon = { Icon(Icones.Copiar, contentDescription = null) },
                onClick = { onFecharMenu(); onCopiar() },
            )
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(if (n.origem == "acesso_obra") R.string.notas_ponteiro_acesso else tipo),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (selecionando) {
                    Icon(
                        if (marcada) Icones.CertoCheio else Icones.Circulo,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                } else if (editavel) {
                    IconButton(onClick = onEditar) {
                        Icon(Icones.Lapis, contentDescription = stringResource(R.string.comum_editar))
                    }
                }
            }
            if (n.texto.isNotEmpty()) TextoFormatado(n.texto)
            n.desenhoCaminhoPng?.let { caminho ->
                var ampliado by remember(caminho) { mutableStateOf(false) }
                val imagem = remember(caminho, n.atualizadoEm) { BitmapFactory.decodeFile(caminho)?.asImageBitmap() }
                imagem?.let { bmp ->
                    Surface(
                        shape = FormaBotao,
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(FormaBotao)
                            .clickable(enabled = !selecionando) { ampliado = true },
                    ) {
                        Image(
                            bmp,
                            n.texto.ifEmpty { stringResource(R.string.notas_tipo_desenho) },
                            Modifier.fillMaxWidth().heightIn(max = 160.dp),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    if (ampliado) {
                        Dialog(onDismissRequest = { ampliado = false }) {
                            Surface(shape = FormaBotao, color = Color.White) {
                                Image(bmp, n.texto, Modifier.fillMaxWidth().padding(8.dp), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
            }
            n.midiaCaminho?.let { TocadorNota(n.tipo, it) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    dataLegivel(n.criadaEm),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (driveLigado) {
                    val temArquivo = !n.desenhoCaminhoPng.isNullOrBlank() || !n.midiaCaminho.isNullOrBlank()
                    SeloDrive(estadoDriveDeNota(n.sincronizadaVersao, n.versao, temArquivo, n.driveMidiaFileId))
                }
                if (!selecionando) {
                    BotaoWhatsApp(texto = TextoRico.semFormato(n.texto)) { contexto ->
                        val anexo = n.midiaCaminho ?: n.desenhoCaminhoPng
                        listOfNotNull(anexo?.let { Compartilhar.copiaDeArquivo(contexto, it, Midia.nomeBase("", "Nota", n.criadaEm)) })
                    }
                }
            }
        }
    }
}

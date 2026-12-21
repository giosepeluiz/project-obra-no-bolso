package de.arqueirover.obranobolso.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Bandeja
import de.arqueirover.obranobolso.ui.common.InterruptorElastico

/**
 * Editor da barra inferior da obra: o formato é escolhido por miniaturas (como no PC),
 * a lista de seções fica recolhida e a ordem muda arrastando e soltando.
 */
@Composable
fun EditorBandeja(texto: String, onMudar: (Bandeja.Config?) -> Unit) {
    val conf = Bandeja.ler(texto)
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        listOf(Bandeja.DUAS_LINHAS to R.string.bandeja_duas_linhas, Bandeja.UMA_LINHA to R.string.bandeja_uma_linha).forEach { (v, r) ->
            CartaoFormato(
                selecionado = conf.layout == v,
                umaLinha = v == Bandeja.UMA_LINHA,
                rotulo = stringResource(r),
                modifier = Modifier.weight(1f),
            ) { onMudar(conf.copy(layout = v)) }
        }
    }
    ListaSecoesRecolhivel(conf, onMudar)
}

/** Cartão com a miniatura de um formato da barra; o escolhido ganha borda na cor do app. */
@Composable
private fun CartaoFormato(selecionado: Boolean, umaLinha: Boolean, rotulo: String, modifier: Modifier, onClick: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val borda by animateDpAsState(if (selecionado) 2.dp else 1.dp, label = "bordaFormato")
    val escala by animateFloatAsState(
        if (selecionado) 1f else 0.97f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "escalaFormato",
    )
    Column(
        modifier
            .graphicsLayer { scaleX = escala; scaleY = escala }
            .clip(RoundedCornerShape(14.dp))
            .border(borda, if (selecionado) cores.primary else cores.outlineVariant, RoundedCornerShape(14.dp))
            .background(if (selecionado) cores.primaryContainer.copy(alpha = 0.5f) else cores.surface)
            .selectable(selected = selecionado, role = Role.RadioButton, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MiniaturaBarra(umaLinha, Modifier.fillMaxWidth().aspectRatio(1.25f))
        Text(
            rotulo,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selecionado) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selecionado) cores.primary else cores.onSurface,
        )
    }
}

/** Desenho simples de um celular com a barra embaixo: duas linhas de 5 ou uma linha que continua para o lado. */
@Composable
private fun MiniaturaBarra(umaLinha: Boolean, modifier: Modifier) {
    val cores = MaterialTheme.colorScheme
    val fundo = cores.background
    val superficie = cores.surface
    val linha = cores.outlineVariant
    val ativo = cores.primary
    val apagado = cores.onSurfaceVariant.copy(alpha = 0.35f)
    Canvas(modifier) {
        val r = CornerRadius(10.dp.toPx())
        // Corpo do celular.
        drawRoundRect(fundo, cornerRadius = r)
        drawRoundRect(linha, cornerRadius = r, style = Stroke(1.dp.toPx()))
        val m = 8.dp.toPx()
        // Conteúdo da tela: um título e dois cartões.
        barra(Offset(m, m), Size(size.width * 0.45f, 4.dp.toPx()), apagado)
        val cartaoH = size.height * 0.16f
        for (i in 0..1) {
            val y = m + 10.dp.toPx() + i * (cartaoH + 5.dp.toPx())
            drawRoundRect(superficie, Offset(m, y), Size(size.width - 2 * m, cartaoH), CornerRadius(4.dp.toPx()))
            drawRoundRect(linha, Offset(m, y), Size(size.width - 2 * m, cartaoH), CornerRadius(4.dp.toPx()), style = Stroke(0.8.dp.toPx()))
        }
        // Barra inferior.
        val altura = if (umaLinha) size.height * 0.17f else size.height * 0.27f
        val topo = size.height - altura
        drawRoundRect(superficie, Offset(0f, topo), Size(size.width, altura), CornerRadius(8.dp.toPx()))
        drawLine(linha, Offset(0f, topo), Offset(size.width, topo), 1.dp.toPx())
        val icone = 7.dp.toPx()
        if (umaLinha) {
            // Ícones que passam da borda: a barra rola para o lado.
            val passo = size.width / 5.6f
            val y = topo + altura / 2 - icone / 2
            for (i in 0..5) {
                val x = m + i * passo
                drawRoundRect(if (i == 0) ativo else apagado, Offset(x, y), Size(icone, icone), CornerRadius(2.dp.toPx()))
            }
            // Setinha indicando a rolagem.
            val s = 4.dp.toPx(); val cx = size.width - m / 2 - s; val cy = topo + altura / 2
            drawLine(apagado, Offset(cx, cy - s), Offset(cx + s, cy), 1.5.dp.toPx())
            drawLine(apagado, Offset(cx + s, cy), Offset(cx, cy + s), 1.5.dp.toPx())
        } else {
            // Puxador e duas linhas de 5 (a de baixo mais apagada: fica recolhida).
            barra(Offset(size.width / 2 - 6.dp.toPx(), topo + 3.dp.toPx()), Size(12.dp.toPx(), 2.dp.toPx()), apagado)
            val passo = (size.width - 2 * m) / 5
            for (linhaI in 0..1) {
                val y = topo + 9.dp.toPx() + linhaI * (icone + 7.dp.toPx())
                for (i in 0..4) {
                    if (linhaI == 1 && i > 2) continue
                    val x = m + i * passo + passo / 2 - icone / 2
                    val cor = when {
                        linhaI == 0 && i == 0 -> ativo
                        linhaI == 1 -> apagado.copy(alpha = 0.18f)
                        else -> apagado
                    }
                    drawRoundRect(cor, Offset(x, y), Size(icone, icone), CornerRadius(2.dp.toPx()))
                }
            }
        }
    }
}

private fun DrawScope.barra(o: Offset, s: Size, cor: Color) =
    drawRoundRect(cor, o, s, CornerRadius(s.height / 2))

/** Cabeçalho "Seções e ordem" que abre e fecha a lista. */
@Composable
private fun ListaSecoesRecolhivel(conf: Bandeja.Config, onMudar: (Bandeja.Config?) -> Unit) {
    var aberta by rememberSaveable { mutableStateOf(false) }
    val giro by animateFloatAsState(if (aberta) 180f else 0f, spring(dampingRatio = 0.6f), label = "giroSecoes")
    val cores = MaterialTheme.colorScheme
    val estado = stringResource(if (aberta) R.string.bandeja_recolher else R.string.bandeja_expandir)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, cores.outlineVariant, RoundedCornerShape(14.dp))
            .background(cores.surface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = aberta, role = Role.Button) { aberta = it }
                .semantics { stateDescription = estado }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.bandeja_secoes), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.bandeja_secoes_resumo)
                        .replace("{n}", conf.itens.size.toString())
                        .replace("{t}", Bandeja.SECOES.size.toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = cores.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.rotate(giro))
        }
        AnimatedVisibility(
            visible = aberta,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
        ) {
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                HorizontalDivider(color = cores.outlineVariant.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(if (conf.umaLinha) R.string.bandeja_arrastar else R.string.bandeja_linha_de_cima),
                    style = MaterialTheme.typography.bodySmall,
                    color = cores.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                ListaArrastavel(conf, onMudar)
                TextButton(onClick = { onMudar(null) }) { Text(stringResource(R.string.bandeja_restaurar)) }
            }
        }
    }
}

/**
 * Seções ligadas (arrastáveis, na ordem da barra) e, depois de uma linha, as desligadas.
 * Arrasta-se pelo puxador ou segurando a linha; quem usa leitor de tela tem as ações Subir e Descer.
 */
@Composable
private fun ListaArrastavel(conf: Bandeja.Config, onMudar: (Bandeja.Config?) -> Unit) {
    val cores = MaterialTheme.colorScheme
    val haptico = LocalHapticFeedback.current
    // Ordem local enquanto se arrasta; só vai para as preferências ao soltar.
    var ordem by remember(conf.itens) { mutableStateOf(conf.itens) }
    var arrastando by remember { mutableStateOf<String?>(null) }
    var deslocamento by remember { mutableFloatStateOf(0f) }
    var alturaLinha by remember { mutableIntStateOf(1) }
    val confAtual by rememberUpdatedState(conf)
    val subir = stringResource(R.string.bandeja_subir)
    val descer = stringResource(R.string.bandeja_descer)
    val linhaDeCima = !conf.umaLinha

    fun mover(id: String, para: Int) {
        val l = ordem.toMutableList()
        val de = l.indexOf(id)
        if (de < 0 || para !in l.indices || de == para) return
        l.add(para, l.removeAt(de))
        ordem = l
    }
    fun gravar() { if (ordem != confAtual.itens) onMudar(confAtual.copy(itens = ordem)) }

    val inicio: (String) -> Unit = { id -> arrastando = id; deslocamento = 0f; haptico.performHapticFeedback(HapticFeedbackType.LongPress) }
    val fim: () -> Unit = { arrastando = null; deslocamento = 0f; gravar() }
    val passo: (String, Float) -> Unit = { id, dy ->
        deslocamento += dy
        val i = ordem.indexOf(id)
        // Passou da metade da linha vizinha: troca de lugar e compensa o deslocamento.
        if (deslocamento > alturaLinha / 2f && i < ordem.lastIndex) {
            mover(id, i + 1); deslocamento -= alturaLinha
            haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (deslocamento < -alturaLinha / 2f && i > 0) {
            mover(id, i - 1); deslocamento += alturaLinha
            haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    ordem.forEachIndexed { i, id ->
        key(id) {
            val esteArrasta = arrastando == id
            val elevacao by animateDpAsState(if (esteArrasta) 8.dp else 0.dp, label = "elevacao")
            val escala by animateFloatAsState(if (esteArrasta) 1.03f else 1f, label = "escalaItem")
            val nome = nomeSecaoBandeja(id)
            Row(
                Modifier
                    .fillMaxWidth()
                    .zIndex(if (esteArrasta) 1f else 0f)
                    .onSizeChanged { alturaLinha = it.height }
                    .graphicsLayer {
                        translationY = if (esteArrasta) deslocamento else 0f
                        scaleX = escala; scaleY = escala
                    }
                    .shadow(elevacao, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (esteArrasta) cores.surfaceContainerHigh else cores.surface)
                    .pointerInput(id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { inicio(id) },
                            onDragEnd = fim,
                            onDragCancel = fim,
                            onDrag = { c, d -> c.consume(); passo(id, d.y) },
                        )
                    }
                    .semantics(mergeDescendants = true) {
                        customActions = listOfNotNull(
                            if (i > 0) CustomAccessibilityAction("$subir: $nome") { mover(id, i - 1); gravar(); true } else null,
                            if (i < ordem.lastIndex) CustomAccessibilityAction("$descer: $nome") { mover(id, i + 1); gravar(); true } else null,
                        )
                    }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Puxador: arrasta na hora, sem precisar segurar.
                Box(
                    Modifier
                        .size(44.dp)
                        .pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { inicio(id) },
                                onDragEnd = fim,
                                onDragCancel = fim,
                                onDrag = { c, d -> c.consume(); passo(id, d.y) },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = cores.onSurfaceVariant)
                }
                val destaque = linhaDeCima && i < 5
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (destaque) cores.primaryContainer else cores.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (destaque) cores.onPrimaryContainer else cores.onSurfaceVariant,
                    )
                }
                Text(nome, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
                InterruptorElastico(true, { v ->
                    if (!v && confAtual.itens.size > 1) onMudar(confAtual.copy(itens = confAtual.itens - id))
                }, habilitado = conf.itens.size > 1)
            }
        }
        // Linha que separa as 5 que ficam sempre à vista das que ficam na parte recolhida.
        if (linhaDeCima && i == 4 && ordem.size > 5) {
            HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = cores.outlineVariant)
        }
    }

    val desligadas = Bandeja.SECOES.filter { it !in ordem }
    if (desligadas.isNotEmpty()) {
        Text(
            stringResource(R.string.bandeja_desligadas),
            style = MaterialTheme.typography.labelMedium,
            color = cores.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
        )
        desligadas.forEach { id ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(44.dp + 26.dp))
                Text(
                    nomeSecaoBandeja(id),
                    style = MaterialTheme.typography.bodyLarge,
                    color = cores.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                InterruptorElastico(false, { v ->
                    if (v) onMudar(conf.copy(itens = (conf.itens + id).take(Bandeja.MAXIMO)))
                })
            }
        }
    }
}

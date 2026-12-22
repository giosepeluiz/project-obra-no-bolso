package de.arqueirover.obranobolso.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BorderBottom
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Elevator
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Microwave
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R

/** Um item da conferência já com o texto pronto e o grupo onde ele mora. */
data class PassoConferencia(val id: String, val rotulo: String, val grupo: String)

private val VERDE = Color(0xFF16A34A)

/** Ícone de cada item de fábrica; os criados pela pessoa usam o de tarefa. */
private fun iconeDoPasso(id: String): ImageVector = when (id) {
    "medidas" -> Icons.Rounded.Straighten
    "modulos_moveis" -> Icons.Rounded.Kitchen
    "centro_equipamentos" -> Icons.Rounded.CenterFocusStrong
    "rodatampos_forras" -> Icons.Rounded.BorderBottom
    "rasgos_rebaixo" -> Icons.Rounded.ContentCut
    "acessorios_bancada" -> Icons.Rounded.Handyman
    "tomadas" -> Icons.Rounded.Power
    "equipamentos" -> Icons.Rounded.Microwave
    "fotos_obra" -> Icons.Rounded.PhotoCamera
    "acesso_obra" -> Icons.Rounded.DoorFront
    "elevadores_escadas" -> Icons.Rounded.Elevator
    "estacionamento" -> Icons.Rounded.LocalParking
    else -> Icons.Rounded.TaskAlt
}

/** Dica curta do que fazer em cada item de fábrica (os da pessoa não têm). */
@Composable
private fun dicaDoPasso(id: String): String? {
    val res = when (id) {
        "medidas" -> R.string.conferencia_dica_medidas
        "modulos_moveis" -> R.string.conferencia_dica_modulos_moveis
        "centro_equipamentos" -> R.string.conferencia_dica_centro_equipamentos
        "rodatampos_forras" -> R.string.conferencia_dica_rodatampos_forras
        "rasgos_rebaixo" -> R.string.conferencia_dica_rasgos_rebaixo
        "acessorios_bancada" -> R.string.conferencia_dica_acessorios_bancada
        "tomadas" -> R.string.conferencia_dica_tomadas
        "equipamentos" -> R.string.conferencia_dica_equipamentos
        "fotos_obra" -> R.string.conferencia_dica_fotos_obra
        "acesso_obra" -> R.string.conferencia_dica_acesso_obra
        "elevadores_escadas" -> R.string.conferencia_dica_elevadores_escadas
        "estacionamento" -> R.string.conferencia_dica_estacionamento
        else -> null
    }
    return res?.let { stringResource(it) }
}

/**
 * Conferência como um guia de saída da obra: um anel com o quanto falta, o próximo passo em
 * destaque (com o que fazer), o resto do que falta por grupo e o já conferido recolhido.
 * É como abrir pela primeira vez: a tela diz o que fazer para nada ficar esquecido.
 */
@Composable
fun ConferenciaGuiada(
    passos: List<PassoConferencia>,
    marcado: (String) -> Boolean,
    onAlternar: (String, Boolean) -> Unit,
) {
    val haptico = LocalHapticFeedback.current
    // "Depois" só muda a ordem nesta tela; nada é gravado.
    var adiados by rememberSaveable { mutableStateOf(listOf<String>()) }
    var verFeitos by rememberSaveable { mutableStateOf(false) }
    val pendentes = passos.filter { !marcado(it.id) }
    val feitos = passos.filter { marcado(it.id) }
    val proximo = pendentes.sortedBy { adiados.indexOf(it.id) }.firstOrNull()

    fun alternar(id: String, valor: Boolean) {
        haptico.performHapticFeedback(if (valor) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        adiados = adiados - id
        onAlternar(id, valor)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ResumoGuia(feitos = feitos.size, total = passos.size)

        AnimatedContent(
            targetState = proximo,
            transitionSpec = {
                (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(tween(180)))
                    .togetherWith(slideOutHorizontally(tween(160)) { -it / 3 } + fadeOut(tween(120)))
            },
            contentKey = { it?.id },
            label = "proximoPasso",
        ) { passo ->
            if (passo != null) {
                CartaoProximo(
                    passo = passo,
                    podeAdiar = pendentes.size > 1,
                    onConferido = { alternar(passo.id, true) },
                    onDepois = { adiados = (adiados - passo.id) + passo.id },
                )
            }
        }

        // O resto do que falta, por grupo, menos o que está em destaque.
        val resto = pendentes.filter { it.id != proximo?.id }
        if (resto.isNotEmpty()) {
            Text(
                stringResource(R.string.conferencia_falta_grupo),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
            resto.groupBy { it.grupo }.forEach { (grupo, itens) ->
                Card(
                    Modifier.fillMaxWidth().animateContentSize(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            grupo,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        itens.forEachIndexed { i, p ->
                            LinhaPasso(p, marcado = false, onAlternar = { alternar(p.id, it) })
                            if (i < itens.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        // Já conferidos: recolhidos, abrem para desmarcar.
        if (feitos.isNotEmpty()) {
            val giro by animateFloatAsState(if (verFeitos) 180f else 0f, label = "giroFeitos")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(verFeitos, role = Role.Button) { verFeitos = it }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.TaskAlt, contentDescription = null, tint = VERDE, modifier = Modifier.size(20.dp))
                        Text(
                            stringResource(R.string.conferencia_feitos).replace("{n}", feitos.size.toString()),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.rotate(giro))
                    }
                    AnimatedVisibility(verFeitos, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                            feitos.forEachIndexed { i, p ->
                                LinhaPasso(p, marcado = true, onAlternar = { alternar(p.id, it) })
                                if (i < feitos.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Cabeçalho com o anel de progresso e o que falta. */
@Composable
private fun ResumoGuia(feitos: Int, total: Int) {
    val fracao = if (total == 0) 1f else feitos.toFloat() / total
    val anel by animateFloatAsState(fracao, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "anelConferencia")
    val tudo = feitos >= total
    val falta = total - feitos
    val trilho = MaterialTheme.colorScheme.outlineVariant
    val cor = if (tudo) VERDE else MaterialTheme.colorScheme.primary
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(64.dp).semantics { contentDescription = "$feitos / $total" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(64.dp)) {
                    val traco = 7.dp.toPx()
                    val lado = size.minDimension - traco
                    val canto = Offset(traco / 2, traco / 2)
                    drawArc(trilho, -90f, 360f, false, canto, Size(lado, lado), style = Stroke(traco))
                    drawArc(cor, -90f, 360f * anel, false, canto, Size(lado, lado), style = Stroke(traco, cap = StrokeCap.Round))
                }
                if (tudo) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = VERDE, modifier = Modifier.size(28.dp))
                } else {
                    Text("$feitos/$total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.conferencia_guia_titulo),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
                Text(
                    when {
                        tudo -> stringResource(R.string.conferencia_guia_tudo)
                        falta == 1 -> stringResource(R.string.conferencia_guia_falta_um).replace("{t}", total.toString())
                        else -> stringResource(R.string.conferencia_guia_falta).replace("{n}", falta.toString()).replace("{t}", total.toString())
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    if (tudo) stringResource(R.string.conferencia_guia_tudo_sub) else stringResource(R.string.conferencia_aviso_checklist),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

/** O próximo passo em destaque: ícone grande, o que fazer e os botões Conferido e Depois. */
@Composable
private fun CartaoProximo(passo: PassoConferencia, podeAdiar: Boolean, onConferido: () -> Unit, onDepois: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "${stringResource(R.string.conferencia_proximo)} · ${passo.grupo}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(iconeDoPasso(passo.id), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(passo.rotulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    dicaDoPasso(passo.id)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                if (podeAdiar) TextButton(onClick = onDepois) { Text(stringResource(R.string.conferencia_depois)) }
                Button(onClick = onConferido) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.conferencia_conferido), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/** Linha de um passo: ícone, texto e o círculo que marca (verde quando conferido). */
@Composable
private fun LinhaPasso(passo: PassoConferencia, marcado: Boolean, onAlternar: (Boolean) -> Unit) {
    val escala by animateFloatAsState(if (marcado) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "checkPasso")
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .toggleable(marcado, role = Role.Checkbox, onValueChange = onAlternar)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            iconeDoPasso(passo.id),
            contentDescription = null,
            tint = if (marcado) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                passo.rotulo,
                style = MaterialTheme.typography.bodyLarge,
                color = if (marcado) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (marcado) {
                Text(stringResource(R.string.conferencia_desmarcar), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (marcado) VERDE.copy(alpha = escala.coerceIn(0f, 1f)) else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                border = BorderStroke(2.dp, if (marcado) VERDE else MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(26.dp),
            ) {}
            if (marcado) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp * escala.coerceAtLeast(0.01f)))
        }
    }
}

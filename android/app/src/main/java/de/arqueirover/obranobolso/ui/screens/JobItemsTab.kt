package de.arqueirover.obranobolso.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BorderBottom
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Elevator
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Soap
import androidx.compose.material.icons.rounded.Stairs
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.ItemChecklistEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.Resposta
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.theme.FormaBotao

private val NOMES_FABRICA = mapOf(
    "rodatampos" to R.string.itens_f_rodatampos,
    "rasgos" to R.string.itens_f_rasgos,
    "rebaixo" to R.string.itens_f_rebaixo,
    "doseador" to R.string.itens_f_doseador,
    "triturador" to R.string.itens_f_triturador,
    "filtro-agua" to R.string.itens_f_filtro_agua,
    "tomada-bancada" to R.string.itens_f_tomada_bancada,
    "estacionamento" to R.string.itens_f_estacionamento,
    "mais-pessoas" to R.string.itens_f_mais_pessoas,
    "carro" to R.string.itens_f_carro,
    "grua" to R.string.itens_f_grua,
    "elevador" to R.string.itens_f_elevador,
    "dificuldade-escadas" to R.string.itens_f_dificuldade_escadas,
    "escadas" to R.string.itens_f_escadas,
)

/** Nome digitado pela pessoa ou, nos itens de fábrica, o traduzido. */
@Composable
fun nomeDoItem(item: ItemChecklistEntity): String =
    item.rotulo.ifEmpty { NOMES_FABRICA[item.id]?.let { stringResource(it) } ?: item.id }

private data class PedidoNotaSwitch(
    val nomeItem: String,
    val comoAcesso: Boolean,
    val existente: NotaEntity?,
)

/** Ícone de cada item de fábrica; os criados pela pessoa usam um visto. */
private val ICONES_ITEM: Map<String, ImageVector> = mapOf(
    "rodatampos" to Icons.Rounded.BorderBottom,
    "rasgos" to Icons.Rounded.ContentCut,
    "rebaixo" to Icons.Rounded.VerticalAlignBottom,
    "doseador" to Icons.Rounded.Soap,
    "triturador" to Icons.Rounded.Recycling,
    "filtro-agua" to Icons.Rounded.WaterDrop,
    "tomada-bancada" to Icons.Rounded.ElectricalServices,
    "estacionamento" to Icons.Rounded.LocalParking,
    "mais-pessoas" to Icons.Rounded.Groups,
    "carro" to Icons.Rounded.LocalShipping,
    "grua" to Icons.Rounded.Construction,
    "elevador" to Icons.Rounded.Elevator,
    "dificuldade-escadas" to Icons.Rounded.Stairs,
    "escadas" to Icons.Rounded.Stairs,
)

/** Itens que são (ou pedem) um equipamento: ligados, mostram o atalho para Equipamentos. */
private val ITENS_EQUIPAMENTO = setOf("doseador", "triturador", "filtro-agua", "tomada-bancada")

/**
 * Checklist em cartões de toque, dois por linha: tocar liga ou desliga, e o cartão ligado
 * mostra só o que falta escolher (lado, nota, tomada). No topo, um resumo do que foi marcado
 * e o atalho para os equipamentos da obra.
 */
@Composable
fun ItensObraAba(
    itens: ItensObra,
    lista: List<ItemChecklistEntity>,
    onResponder: (itemId: String, resposta: Resposta) -> Unit,
    onGerenciar: () -> Unit,
    grupos: List<String> = listOf("bancada", "logistica"),
    tomadaAdicionada: Boolean = false,
    notas: List<NotaEntity> = emptyList(),
    qtdEquipamentos: Int = 0,
    onIrEquipamentos: () -> Unit = {},
    mostrarResumo: Boolean = "bancada" in grupos,
    onAdicionarTomada: () -> Unit = {},
    onAdicionarNota: (texto: String, comoAcesso: Boolean) -> Unit = { _, _ -> },
    onEditarNota: (notaId: String, texto: String) -> Unit = { _, _ -> },
    onExcluirNota: (notaId: String) -> Unit = {},
) {
    var notaItem by remember { mutableStateOf<PedidoNotaSwitch?>(null) }
    var textoNota by remember { mutableStateOf("") }
    var confirmarEdicao by remember { mutableStateOf(false) }

    val visiveis = lista.filter { it.grupo in grupos && (it.excluidoEm == null || itens.respondido(it.id)) }
    val marcados = visiveis.count { ligadoDe(it, itens.resposta(it.id)) }
    val marcadosAnimado by animateIntAsState(marcados, tween(300), label = "marcados")

    // Resumo: quanto foi marcado e o caminho direto para os equipamentos.
    if (mostrarResumo) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("$marcadosAnimado / ${visiveis.size}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.itens_marcados), style = MaterialTheme.typography.bodySmall)
            }
        }
        Surface(
            onClick = onIrEquipamentos,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Kitchen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.itens_equipamentos_qtd).replace("{n}", "$qtdEquipamentos"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.itens_ver_equipamentos), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    grupos.forEach { grupo ->
        val doGrupo = visiveis.filter { it.grupo == grupo }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                stringResource(if (grupo == "bancada") R.string.itens_bancada else R.string.itens_logistica),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${doGrupo.count { ligadoDe(it, itens.resposta(it.id)) }}/${doGrupo.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onGerenciar) {
                Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.itens_gerenciar))
            }
        }
        doGrupo.chunked(2).forEach { par ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                par.forEach { item ->
                    key(item.id) {
                        CartaoItemChecklist(
                            item = item,
                            r = itens.resposta(item.id),
                            notas = notas,
                            tomadaAdicionada = tomadaAdicionada,
                            onResponder = { resp -> onResponder(item.id, resp) },
                            onAdicionarTomada = onAdicionarTomada,
                            onIrEquipamentos = onIrEquipamentos,
                            onPedirNota = { nome, existente ->
                                textoNota = existente?.texto?.removePrefix("$nome: ").orEmpty()
                                notaItem = PedidoNotaSwitch(nome, item.grupo == "logistica", existente)
                            },
                            onExcluirNotaDoSwitch = onExcluirNota,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    notaItem?.let { pedido ->
        if (confirmarEdicao && pedido.existente != null) {
            DuplaConfirmacao(
                pergunta = "${stringResource(R.string.comum_editar)}?",
                onConfirmar = {
                    confirmarEdicao = false
                    onEditarNota(pedido.existente.id, "${pedido.nomeItem}: ${textoNota.trim()}")
                    notaItem = null
                    textoNota = ""
                },
                onFechar = { confirmarEdicao = false },
            )
        }
        AlertDialog(
            onDismissRequest = { notaItem = null },
            title = { Text(pedido.nomeItem) },
            text = {
                OutlinedTextField(
                    value = textoNota,
                    onValueChange = { textoNota = it.take(5000) },
                    label = { Text(stringResource(R.string.notas_placeholder)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    shape = FormaBotao,
                    enabled = textoNota.isNotBlank(),
                    onClick = {
                        if (pedido.existente != null) {
                            confirmarEdicao = true
                        } else {
                            onAdicionarNota("${pedido.nomeItem}: ${textoNota.trim()}", pedido.comoAcesso)
                            notaItem = null
                            textoNota = ""
                        }
                    },
                ) { Text(stringResource(if (pedido.existente != null) R.string.comum_confirmar else R.string.comum_adicionar)) }
            },
            dismissButton = { TextButton(onClick = { notaItem = null }) { Text(stringResource(R.string.comum_cancelar)) } },
        )
    }
}

/** Item ligado? Nos de nível, "médio" ou "difícil" antigos contam como ligados. */
private fun ligadoDe(item: ItemChecklistEntity, r: Resposta): Boolean =
    if (item.tipo == "nivel") r.tem ?: (r.nivel == "medium" || r.nivel == "medio" || r.nivel == "hard" || r.nivel == "dificil")
    else r.tem == true

@Composable
private fun CartaoItemChecklist(
    item: ItemChecklistEntity,
    r: Resposta,
    notas: List<NotaEntity>,
    tomadaAdicionada: Boolean,
    onResponder: (Resposta) -> Unit,
    onAdicionarTomada: () -> Unit,
    onIrEquipamentos: () -> Unit,
    onPedirNota: (String, NotaEntity?) -> Unit,
    onExcluirNotaDoSwitch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nome = nomeDoItem(item)
    val ligado = ligadoDe(item, r)
    val existente = if (item.tipo == "nivel") notas.firstOrNull { it.excluidoEm == null && it.tipo == "nota" && it.texto.startsWith("$nome: ") } else null
    val fundo by animateColorAsState(
        if (ligado) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        tween(200), label = "fundoItem",
    )
    val borda by animateColorAsState(
        if (ligado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        tween(200), label = "bordaItem",
    )
    // O visto entra com um pequeno salto quando o item é ligado.
    val salto = remember { Animatable(1f) }
    LaunchedEffect(ligado) {
        if (ligado) {
            salto.snapTo(0.4f)
            salto.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        }
    }
    fun alternar(ativo: Boolean) {
        if (item.tipo == "nivel") {
            onResponder(r.copy(tem = ativo, nivel = null))
            if (!ativo && existente != null) onExcluirNotaDoSwitch(existente.id)
        } else {
            onResponder(r.copy(tem = ativo))
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = fundo,
        border = BorderStroke(if (ligado) 1.5.dp else 1.dp, borda),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth().toggleable(value = ligado, role = Role.Checkbox, onValueChange = ::alternar),
            ) {
                Icon(
                    ICONES_ITEM[item.id] ?: Icons.Rounded.TaskAlt,
                    contentDescription = null,
                    tint = if (ligado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    if (ligado) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp).scale(salto.value))
                    } else {
                        Box(
                            Modifier.size(18.dp).border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, androidx.compose.foundation.shape.CircleShape),
                        )
                    }
                }
            }
            Text(
                nome,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (ligado) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp).toggleable(value = ligado, role = Role.Checkbox, onValueChange = ::alternar),
            )
            // Só aparece o que ainda falta decidir, com o item ligado.
            AnimatedVisibility(
                visible = ligado,
                enter = expandVertically(spring(dampingRatio = 0.7f)) + fadeIn(),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(100)),
            ) {
                Column(Modifier.padding(top = 6.dp)) {
                    when {
                        // Lado: seletor de duas metades que cabe em qualquer largura de cartão.
                        item.tipo == "lado" -> Row(
                            Modifier.fillMaxWidth().height(36.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                        ) {
                            listOf("left" to R.string.itens_esquerda, "right" to R.string.itens_direita).forEach { (v, texto) ->
                                val ativo = r.lado == v || (v == "left" && r.lado == "esquerda") || (v == "right" && r.lado == "direita")
                                val corFundo by animateColorAsState(if (ativo) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, tween(180), label = "lado")
                                Box(
                                    Modifier.weight(1f).fillMaxHeight().padding(2.dp).clip(RoundedCornerShape(8.dp))
                                        .background(corFundo)
                                        .toggleable(value = ativo, role = Role.RadioButton) { onResponder(r.copy(lado = if (ativo) null else v)) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        stringResource(texto),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (ativo) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        item.tipo == "nivel" -> TextButton(onClick = { onPedirNota(nome, existente) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                            Icon(if (existente != null) Icons.Rounded.EditNote else Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                stringResource(if (existente != null) R.string.comum_editar else R.string.notas_adicionar_curto),
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                    if (item.id == "tomada-bancada") {
                        TextButton(
                            onClick = if (tomadaAdicionada) onIrEquipamentos else onAdicionarTomada,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                        ) {
                            Icon(if (tomadaAdicionada) Icons.Rounded.CheckCircle else Icons.Rounded.ElectricalServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                stringResource(if (tomadaAdicionada) R.string.itens_tomada_adicionada else R.string.itens_adicionar_tomada),
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 2,
                            )
                        }
                    } else if (item.id in ITENS_EQUIPAMENTO) {
                        TextButton(onClick = onIrEquipamentos, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                            Text(stringResource(R.string.itens_ver_equipamentos))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

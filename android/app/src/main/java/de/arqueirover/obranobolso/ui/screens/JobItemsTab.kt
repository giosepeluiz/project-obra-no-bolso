package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.ItemChecklistEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.Resposta
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.LinhaInterruptor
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

/** Checklist em interruptores separados visualmente por cartões; abre modal de tomada quando ativada. */
@Composable
fun ItensObraAba(
    itens: ItensObra,
    lista: List<ItemChecklistEntity>,
    onResponder: (itemId: String, resposta: Resposta) -> Unit,
    onGerenciar: () -> Unit,
    grupos: List<String> = listOf("bancada", "logistica"),
    tomadaAdicionada: Boolean = false,
    notas: List<NotaEntity> = emptyList(),
    onAdicionarTomada: () -> Unit = {},
    onAdicionarNota: (texto: String, comoAcesso: Boolean) -> Unit = { _, _ -> },
    onEditarNota: (notaId: String, texto: String) -> Unit = { _, _ -> },
    onExcluirNota: (notaId: String) -> Unit = {},
) {
    var notaItem by remember { mutableStateOf<PedidoNotaSwitch?>(null) }
    var textoNota by remember { mutableStateOf("") }
    var confirmarEdicao by remember { mutableStateOf(false) }

    grupos.forEach { grupo ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(if (grupo == "bancada") R.string.itens_bancada else R.string.itens_logistica),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onGerenciar) {
                        Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.itens_gerenciar))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                lista.filter { it.grupo == grupo && (it.excluidoEm == null || itens.respondido(it.id)) }.forEach { item ->
                    key(item.id) {
                        LinhaItemChecklist(
                            item = item,
                            r = itens.resposta(item.id),
                            notas = notas,
                            tomadaAdicionada = tomadaAdicionada,
                            onResponder = { resp -> onResponder(item.id, resp) },
                            onAdicionarTomada = onAdicionarTomada,
                            onPedirNota = { nome, existente ->
                                textoNota = existente?.texto?.removePrefix("$nome: ").orEmpty()
                                notaItem = PedidoNotaSwitch(nome, item.grupo == "logistica", existente)
                            },
                            onExcluirNotaDoSwitch = onExcluirNota,
                        )
                    }
                }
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

@Composable
private fun LinhaItemChecklist(
    item: ItemChecklistEntity,
    r: Resposta,
    notas: List<NotaEntity>,
    tomadaAdicionada: Boolean,
    onResponder: (Resposta) -> Unit,
    onAdicionarTomada: () -> Unit,
    onPedirNota: (String, NotaEntity?) -> Unit,
    onExcluirNotaDoSwitch: (String) -> Unit,
) {
    val nome = nomeDoItem(item)
    if (item.tipo == "nivel") {
        // Itens com observação: ícone só aparece ligado; desligar o switch remove a nota dele.
        val ligado = r.tem ?: (r.nivel == "medium" || r.nivel == "medio" || r.nivel == "hard" || r.nivel == "dificil")
        val existente = notas.firstOrNull { it.excluidoEm == null && it.tipo == "nota" && it.texto.startsWith("$nome: ") }
        LinhaInterruptor(nome, ligado, { ativo ->
            onResponder(r.copy(tem = ativo, nivel = null))
            if (!ativo && existente != null) {
                onExcluirNotaDoSwitch(existente.id)
            }
        }) {
            if (ligado) {
                IconButton(onClick = { onPedirNota(nome, existente) }) {
                    Icon(
                        if (existente != null) Icons.Rounded.EditNote else Icons.Rounded.NoteAdd,
                        contentDescription = stringResource(if (existente != null) R.string.comum_editar else R.string.notas_adicionar_curto) + ": $nome",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        return
    }
    LinhaInterruptor(nome, r.tem == true, { onResponder(r.copy(tem = it)) }) {
        if (item.id == "tomada-bancada" && r.tem == true) {
            if (tomadaAdicionada) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.itens_tomada_adicionada),
                    tint = Color(0xFF16A34A),
                    modifier = Modifier.padding(end = 2.dp),
                )
            }
            IconButton(onClick = onAdicionarTomada) {
                Icon(
                    Icons.Rounded.ElectricalServices,
                    contentDescription = stringResource(R.string.itens_adicionar_tomada),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else if (item.tipo == "lado" && r.tem == true) {
            listOf("left" to R.string.itens_esquerda, "right" to R.string.itens_direita).forEach { (v, texto) ->
                val ativo = r.lado == v || (v == "left" && r.lado == "esquerda") || (v == "right" && r.lado == "direita")
                FilterChip(
                    selected = ativo,
                    onClick = { onResponder(r.copy(lado = if (ativo) null else v)) },
                    label = { Text(stringResource(texto)) },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

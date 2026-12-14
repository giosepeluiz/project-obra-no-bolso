package de.arqueirover.obranobolso.ui.telas

import de.arqueirover.obranobolso.ui.comum.DuplaConfirmacao
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.DeleteForever
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.ui.comum.LogotipoOu
import de.arqueirover.obranobolso.dados.ConfigUsuario
import de.arqueirover.obranobolso.dados.ItemLixeiraEntity
import de.arqueirover.obranobolso.dados.ObraEntity
import de.arqueirover.obranobolso.dados.PreferenciasStore
import de.arqueirover.obranobolso.nucleo.RegrasLocal
import de.arqueirover.obranobolso.ui.tema.AzulJeans
import de.arqueirover.obranobolso.ui.tema.SpaceGroteskFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.HomeWork
import de.arqueirover.obranobolso.ui.comum.Vazio
import de.arqueirover.obranobolso.ui.comum.dataLegivel

@Composable
fun ListaObrasScreen(
    obras: List<ObraEntity>,
    config: ConfigUsuario,
    onAbrirObra: (String) -> Unit,

) {
    var busca by remember { mutableStateOf("") }
    val filtradas = remember(obras, busca) {
        val q = busca.trim().lowercase()
        if (q.isEmpty()) obras else obras.filter {
            it.nome.lowercase().contains(q) ||
                it.fo.lowercase().contains(q) ||
                it.cliente.lowercase().contains(q) ||
                it.morada.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LogotipoOu(config.logotipoEmpresa, 44) {
                Image(
                    painter = painterResource(R.drawable.android_foreground),
                    contentDescription = stringResource(R.string.app_nome),
                    modifier = Modifier
                        .size(44.dp)
                        .background(AzulJeans, RoundedCornerShape(10.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Obra ") }
                        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append("no ") }
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Bolso") }
                    },
                    fontFamily = SpaceGroteskFamily,
                    style = MaterialTheme.typography.titleLarge,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (config.contaGoogleEmail.isNullOrBlank()) {
                            stringResource(R.string.armazenamento_modo_local)
                        } else {
                            stringResource(R.string.armazenamento_drive_ligado)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            placeholder = { Text(stringResource(R.string.lista_buscar_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (filtradas.isEmpty()) {
            Vazio(Icons.Rounded.HomeWork, stringResource(R.string.lista_vazio), Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtradas, key = { it.id }) { obra ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .clickable { onAbrirObra(obra.id) },
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = obra.nome,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = listOf(obra.fo, obra.cliente, estadoLegivel(obra.estado))
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ") + " · " + dataLegivel(obra.atualizadoEm),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Confirmação simples, para desarquivar e restaurar. */
@Composable
fun Confirmacao(pergunta: String, onConfirmar: () -> Unit, onFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(stringResource(R.string.comum_confirmar)) },
        text = { Text(pergunta) },
        confirmButton = {
            Button(onClick = { onConfirmar(); onFechar() }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(stringResource(R.string.comum_confirmar))
            }
        },
        dismissButton = {
            TextButton(onClick = onFechar, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text(stringResource(R.string.comum_cancelar)) }
        },
    )
}

@Composable
fun LixeiraScreen(
    itens: List<ItemLixeiraEntity>,
    tamanho: suspend (List<ItemLixeiraEntity>) -> Long,
    onRestaurar: (List<ItemLixeiraEntity>) -> Unit,
    onApagar: (List<ItemLixeiraEntity>) -> Unit,
    onLimparTudo: (String) -> Unit,
) {
    val contexto = LocalContext.current
    val scope = rememberCoroutineScope()
    var marcados by remember { mutableStateOf(setOf<String>()) }
    var restaurar by remember { mutableStateOf<List<ItemLixeiraEntity>?>(null) }
    var apagar by remember { mutableStateOf<Pair<List<ItemLixeiraEntity>, String>?>(null) }
    var modalLimpar by remember { mutableStateOf(false) }
    var espacoTotal by remember { mutableStateOf("") }
    var textoConfirm by remember { mutableStateOf("") }
    val escolhidos = itens.filter { it.itemId in marcados }

    // O tamanho é medido antes de perguntar, para a pessoa saber o que ganha.
    fun pedirApagar(lista: List<ItemLixeiraEntity>) {
        scope.launch { apagar = lista to Formatter.formatShortFileSize(contexto, tamanho(lista)) }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.lixeira_titulo), style = MaterialTheme.typography.titleLarge)
            Button(
                enabled = itens.isNotEmpty(),
                onClick = {
                    textoConfirm = ""
                    espacoTotal = ""
                    modalLimpar = true
                    scope.launch { espacoTotal = Formatter.formatShortFileSize(contexto, tamanho(itens)) }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null)
                Text(" ${stringResource(R.string.lixeira_limpar)}")
            }
        }

        if (itens.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.lixeira_vazia), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = escolhidos.size == itens.size,
                    onCheckedChange = { marcar -> marcados = if (marcar) itens.map { it.itemId }.toSet() else emptySet() },
                )
                Text(stringResource(R.string.lixeira_selecionar_todos), Modifier.weight(1f))
                IconButton(enabled = escolhidos.isNotEmpty(), onClick = { restaurar = escolhidos }) {
                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = stringResource(R.string.lixeira_restaurar_selecionados))
                }
                IconButton(enabled = escolhidos.isNotEmpty(), onClick = { pedirApagar(escolhidos) }) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = stringResource(R.string.lixeira_apagar_selecionados))
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(itens, key = { it.itemId }) { item ->
                    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = item.itemId in marcados,
                                onCheckedChange = { marcados = if (it) marcados + item.itemId else marcados - item.itemId },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.descricao, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${item.obraNome} · ${dataLegivel(item.movidoEm)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { restaurar = listOf(item) }) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = stringResource(R.string.comum_restaurar))
                            }
                            IconButton(onClick = { pedirApagar(listOf(item)) }) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = stringResource(R.string.lixeira_apagar), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    restaurar?.let { lista ->
        Confirmacao(
            stringResource(R.string.lixeira_confirmar_restaurar, lista.size),
            onConfirmar = { onRestaurar(lista); marcados = emptySet() },
            onFechar = { restaurar = null },
        )
    }
    apagar?.let { (lista, espaco) ->
        DuplaConfirmacao(
            pergunta = stringResource(R.string.lixeira_confirmar_apagar, lista.size, espaco),
            onConfirmar = { onApagar(lista); marcados = emptySet() },
            onFechar = { apagar = null },
        )
    }
    if (modalLimpar) {
        AlertDialog(
            onDismissRequest = { modalLimpar = false },
            title = { Text(stringResource(R.string.lixeira_limpar)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.lixeira_confirmar_limpar))
                    if (espacoTotal.isNotEmpty()) Text(stringResource(R.string.lixeira_espaco, espacoTotal), fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = textoConfirm,
                        onValueChange = { textoConfirm = it },
                        placeholder = { Text("LIMPAR") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = RegrasLocal.validarConfirmacaoLimpar(textoConfirm),
                    onClick = {
                        onLimparTudo(textoConfirm)
                        modalLimpar = false
                        marcados = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_confirmar)) }
            },
            dismissButton = {
                TextButton(onClick = { modalLimpar = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text(stringResource(R.string.comum_cancelar))
                }
            },
        )
    }
}

/** Estado da obra no idioma escolhido. */
@Composable
private fun estadoLegivel(estado: String): String = stringResource(
    when (estado) {
        "concluida" -> R.string.retificacao_estado_concluida
        "em_obra" -> R.string.retificacao_estado_em_obra
        else -> R.string.retificacao_estado_preparada
    }
)

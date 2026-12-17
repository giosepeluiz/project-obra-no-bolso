package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Catalogo
import de.arqueirover.obranobolso.core.ItemCatalogo

/** Lista curta de sugestões por baixo do campo que se está a escrever. */
@Composable
fun <T> Sugestoes(opcoes: List<T>, titulo: (T) -> String, detalhe: (T) -> String = { "" }, onEscolher: (T) -> Unit) {
    if (opcoes.isEmpty()) return
    val visiveis = opcoes.take(5)
    Card(Modifier.fillMaxWidth()) {
        visiveis.forEachIndexed { idx, opcao ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEscolher(opcao) }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(titulo(opcao), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                val extra = detalhe(opcao)
                if (extra.isNotEmpty()) {
                    Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            if (idx < visiveis.lastIndex) HorizontalDivider()
        }
    }
}

/** Todos os equipamentos da base, com pesquisa e filtros. */
@Composable
fun JanelaCatalogo(
    lista: List<ItemCatalogo>,
    categorias: List<Pair<String, String>>,
    onEscolher: (ItemCatalogo) -> Unit,
    onFechar: () -> Unit,
) {
    var consulta by rememberSaveable { mutableStateOf("") }
    var categoria by rememberSaveable { mutableStateOf("") }
    var marca by rememberSaveable { mutableStateOf("") }
    fun nomeCategoria(id: String) = categorias.firstOrNull { it.first == Catalogo.CATEGORIA_APP[id] }?.second ?: id
    val daCategoria = lista.filter { categoria.isEmpty() || it.categoria == categoria }
    val itens = Catalogo.filtrar(daCategoria, consulta).filter { marca.isEmpty() || it.marca == marca }

    Dialog(onDismissRequest = onFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.catalogo_titulo), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onFechar) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.comum_cancelar)) }
                }
                OutlinedTextField(value = consulta, onValueChange = { consulta = it.take(120) }, singleLine = true, label = { Text(stringResource(R.string.catalogo_pesquisar)) }, modifier = Modifier.fillMaxWidth())
                CampoEscolha(
                    stringResource(R.string.equip_tipo),
                    categoria,
                    listOf("" to stringResource(R.string.catalogo_todas_categorias)) + lista.map { it.categoria }.filter { it.isNotEmpty() }.distinct().map { it to nomeCategoria(it) },
                    { categoria = it; marca = "" },
                    Modifier.fillMaxWidth(),
                    comVazio = false,
                )
                CampoEscolha(
                    stringResource(R.string.equipamentos_marca),
                    marca,
                    listOf("" to stringResource(R.string.catalogo_todas_marcas)) + Catalogo.marcas(daCategoria).map { it to it },
                    { marca = it },
                    Modifier.fillMaxWidth(),
                    comVazio = false,
                )
                Text(
                    when {
                        lista.isEmpty() -> stringResource(R.string.base_nunca)
                        itens.isEmpty() -> stringResource(R.string.catalogo_nada)
                        else -> stringResource(R.string.catalogo_total, itens.size)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyColumn(Modifier.weight(1f)) {
                    items(itens) { item ->
                        Column(Modifier.fillMaxWidth().clickable { onEscolher(item) }.defaultMinSize(minHeight = 56.dp).padding(vertical = 8.dp)) {
                            Text(item.nome, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOf(nomeCategoria(item.categoria), item.medida, item.referencia).filter { it.isNotEmpty() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

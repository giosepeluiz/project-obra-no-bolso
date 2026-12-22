package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.GoogleDriveAuth
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import java.text.Normalizer

/** O que a janela mostra. [todas] falso: só as planilhas já escolhidas antes, porque a leitura das outras não foi permitida. */
internal data class ListaPlanilhasAberta(
    val tokenApp: String,
    val tokenLeitura: String?,
    val planilhas: List<GoogleDriveAuth.PlanilhaDriveAndroid>,
) {
    val todas get() = tokenLeitura != null
}

private fun simples(s: String) =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/** Janela do app para escolher a planilha. Ver todas é opcional: uma permissão à parte, só de leitura, explicada antes. */
@Composable
internal fun DialogoListaPlanilhas(
    lista: ListaPlanilhasAberta,
    ocupado: Boolean,
    erro: String?,
    onEscolher: (GoogleDriveAuth.PlanilhaDriveAndroid) -> Unit,
    onPermitir: () -> Unit,
    onProcurarOutra: () -> Unit,
    onFechar: () -> Unit,
) {
    Dialog(onDismissRequest = onFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ConteudoListaPlanilhas(lista, ocupado, erro, onEscolher, onPermitir, onProcurarOutra, onFechar)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConteudoListaPlanilhas(
    lista: ListaPlanilhasAberta,
    ocupado: Boolean,
    erro: String?,
    onEscolher: (GoogleDriveAuth.PlanilhaDriveAndroid) -> Unit,
    onPermitir: () -> Unit,
    onProcurarOutra: () -> Unit,
    onFechar: () -> Unit,
) {
    var filtro by rememberSaveable { mutableStateOf("") }
    val visiveis = remember(lista, filtro) { lista.planilhas.filter { simples(filtro.trim()) in simples(it.nome) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.planilha_lista_titulo)) },
                navigationIcon = {
                    IconButton(onClick = onFechar) {
                        Icon(Icones.Fechar, contentDescription = stringResource(R.string.comum_fechar))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (ocupado) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (erro != null) {
                item {
                    Text(
                        erro,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            if (!lista.todas) item { PedidoLeitura(ocupado, onPermitir, onProcurarOutra) }
            if (lista.todas || lista.planilhas.isNotEmpty()) {
                item {
                    Text(
                        stringResource(if (lista.todas) R.string.planilha_lista_todas else R.string.planilha_lista_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (lista.planilhas.size > 5) {
                item {
                    OutlinedTextField(
                        value = filtro,
                        onValueChange = { filtro = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.planilha_filtrar)) },
                        leadingIcon = { Icon(Icones.Busca, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (visiveis.isEmpty() && (lista.todas || lista.planilhas.isNotEmpty())) {
                item { Text(stringResource(R.string.planilha_nenhuma), modifier = Modifier.padding(16.dp)) }
            }
            items(visiveis, key = { it.id }) { p ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(enabled = !ocupado) { onEscolher(p) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(Icones.Tabela, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Text(p.nome, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider()
            }
        }
    }
}

/** Antes da tela do Google: o que é pedido, para quê e a garantia de que nada é gravado fora da pasta do app. */
@Composable
private fun PedidoLeitura(ocupado: Boolean, onPermitir: () -> Unit, onProcurarOutra: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = FormaBotao,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icones.Escudo, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.planilha_permitir_titulo), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.planilha_permitir_desc), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.planilha_permitir_garantia),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(stringResource(R.string.planilha_permitir_google), style = MaterialTheme.typography.bodySmall)
            Button(onClick = onPermitir, enabled = !ocupado, shape = FormaBotao, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.planilha_permitir_botao))
            }
            OutlinedButton(onClick = onProcurarOutra, enabled = !ocupado, shape = FormaBotao, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icones.Busca, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.planilha_procurar_outra))
            }
        }
    }
}

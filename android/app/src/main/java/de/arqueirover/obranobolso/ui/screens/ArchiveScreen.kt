package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.AgrupamentoObras
import de.arqueirover.obranobolso.core.FiltroListaObras
import de.arqueirover.obranobolso.core.OrdemObras
import de.arqueirover.obranobolso.core.OrganizacaoObras
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.Vazio
import de.arqueirover.obranobolso.ui.theme.FormaBotao

/**
 * Obras arquivadas: ficam 15 dias antes de irem para a Lixeira.
 * Mesmos filtrar, agrupar, ordenar e selecionar da lista principal; cada obra tem Desarquivar e Lixeira.
 * Segurar uma obra liga a seleção (como na lista principal).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArquivoScreen(
    obras: List<ObraEntity>,
    diasNaLista: Long?,
    onDesarquivar: (List<ObraEntity>) -> Unit,
    onLixeira: (List<ObraEntity>) -> Unit,
) {
    var filtro by remember { mutableStateOf(FiltroListaObras.TODAS) }
    var agrupamento by remember { mutableStateOf(AgrupamentoObras.DATA) }
    var ordem by remember { mutableStateOf(OrdemObras.DATA_ASC) }
    var modoSelecao by remember { mutableStateOf(false) }
    var selecionadasIds by remember { mutableStateOf(setOf<String>()) }
    var pedidoDesarquivar by remember { mutableStateOf<List<ObraEntity>?>(null) }
    var pedidoLixeira by remember { mutableStateOf<List<ObraEntity>?>(null) }

    val locale = LocalConfiguration.current.locales[0]
    val rotulos = rotulosOrganizacaoObras()
    val grupos = remember(obras, filtro, agrupamento, ordem, locale, rotulos) {
        OrganizacaoObras.organizar(obras = obras, busca = "", filtro = filtro, agrupamento = agrupamento, ordem = ordem, locale = locale, rotulos = rotulos)
    }
    val visiveisIds = remember(grupos) { grupos.flatMap { it.itens }.map { it.id }.toSet() }
    val marcadas = obras.filter { it.id in selecionadasIds && it.id in visiveisIds }
    val todasMarcadas = visiveisIds.isNotEmpty() && visiveisIds.all { it in selecionadasIds }

    fun limparSelecao() {
        selecionadasIds = emptySet()
        modoSelecao = false
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.arquivo_titulo), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.arquivo_explicacao), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (obras.isEmpty()) {
            Vazio(Icons.Rounded.Archive, stringResource(R.string.arquivo_vazio), Modifier.weight(1f))
            return@Column
        }
        BarraOrganizarObras(
            filtro = filtro,
            onFiltro = { filtro = it },
            agrupamento = agrupamento,
            onAgrupamento = { agrupamento = it },
            ordem = ordem,
            onOrdem = { ordem = it },
            modoSelecao = modoSelecao,
            habilitada = true,
            onAlternarSelecao = { if (modoSelecao) limparSelecao() else modoSelecao = true },
        )
        if (modoSelecao) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { selecionadasIds = if (todasMarcadas) emptySet() else visiveisIds },
                    shape = FormaBotao,
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                ) {
                    Icon(if (todasMarcadas) Icons.Rounded.Close else Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(if (todasMarcadas) R.string.fotos_limpar_selecao else R.string.fotos_selecionar_todas))
                }
                Spacer(Modifier.weight(1f))
                if (marcadas.isNotEmpty()) {
                    IconButton(onClick = { pedidoDesarquivar = marcadas }) {
                        Icon(Icons.Rounded.Unarchive, contentDescription = stringResource(R.string.arquivo_desarquivar_n).replace("{n}", "${marcadas.size}"))
                    }
                    Button(
                        onClick = { pedidoLixeira = marcadas },
                        shape = FormaBotao,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("${marcadas.size}")
                    }
                }
            }
        }
        if (visiveisIds.isEmpty()) {
            Vazio(Icons.Rounded.Archive, stringResource(R.string.lista_vazio), Modifier.weight(1f))
            return@Column
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            grupos.forEach { grupo ->
                if (grupo.titulo.isNotBlank()) {
                    item(key = "hdr_${grupo.chave}") {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(grupo.titulo, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("${grupo.itens.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(grupo.itens, key = { it.id }) { obra ->
                    val marcada = modoSelecao && obra.id in selecionadasIds
                    val alternar = { selecionadasIds = if (obra.id in selecionadasIds) selecionadasIds - obra.id else selecionadasIds + obra.id }
                    Card(
                        border = BorderStroke(if (marcada) 2.dp else 1.dp, if (marcada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = { if (modoSelecao) alternar() },
                            onLongClick = {
                                modoSelecao = true
                                alternar()
                            },
                        ),
                    ) {
                        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (modoSelecao) {
                                Icon(
                                    if (marcada) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (marcada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(obra.nome, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.arquivo_vai_para_lixeira, RegrasLocal.diasAteLixeira(obra.cicloEm, diasNaLista = diasNaLista, arquivadaEm = obra.arquivadaEm).toInt()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!modoSelecao) {
                                IconButton(onClick = { pedidoDesarquivar = listOf(obra) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.Unarchive, contentDescription = stringResource(R.string.arquivo_desarquivar))
                                }
                                IconButton(onClick = { pedidoLixeira = listOf(obra) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.retificacao_mover_lixeira), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pedidoDesarquivar?.let { alvo ->
        Confirmacao(
            pergunta = if (alvo.size == 1) stringResource(R.string.arquivo_confirmar, alvo[0].nome)
            else stringResource(R.string.arquivo_confirmar_n).replace("{n}", "${alvo.size}"),
            onConfirmar = {
                onDesarquivar(alvo)
                limparSelecao()
            },
            onFechar = { pedidoDesarquivar = null },
        )
    }
    pedidoLixeira?.let { alvo ->
        DuplaConfirmacao(
            pergunta = if (alvo.size == 1) "${stringResource(R.string.retificacao_confirmar_lixeira)} (${alvo[0].nome})"
            else stringResource(R.string.arquivo_confirmar_lixeira_n).replace("{n}", "${alvo.size}"),
            onConfirmar = {
                onLixeira(alvo)
                limparSelecao()
                pedidoLixeira = null
            },
            onFechar = { pedidoLixeira = null },
        )
    }
}

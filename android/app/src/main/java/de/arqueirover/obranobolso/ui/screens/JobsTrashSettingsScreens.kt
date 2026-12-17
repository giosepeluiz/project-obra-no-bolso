package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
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
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import de.arqueirover.obranobolso.ui.common.LogotipoOu
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.ItemLixeiraEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.core.AgrupamentoObras
import de.arqueirover.obranobolso.core.FiltroListaObras
import de.arqueirover.obranobolso.core.OrdemObras
import de.arqueirover.obranobolso.core.OrganizacaoObras
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.core.RotulosOrganizacaoObras
import de.arqueirover.obranobolso.ui.theme.AzulJeans
import de.arqueirover.obranobolso.ui.theme.SpaceGroteskFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.HomeWork
import de.arqueirover.obranobolso.ui.common.SeloDrive
import de.arqueirover.obranobolso.ui.common.Vazio
import de.arqueirover.obranobolso.ui.common.dataLegivel
import de.arqueirover.obranobolso.ui.common.estadoDriveDeObra

@Composable
fun ListaObrasScreen(
    obras: List<ObraEntity>,
    config: ConfigUsuario,
    obrasComPendencia: Set<String> = emptySet(),
    obrasEnviando: Set<String> = emptySet(),
    sincronizandoDrive: Boolean = false,
    erroSyncDrive: String? = null,
    onSincronizarAgora: () -> Unit = {},
    onAbrirObra: (String) -> Unit,
    onEditarObra: (ObraEntity) -> Unit = {},
    onExcluirObras: (List<ObraEntity>) -> Unit = {},
) {
    val driveLigado = !config.contaGoogleEmail.isNullOrBlank()
    var busca by remember { mutableStateOf("") }
    var filtro by remember { mutableStateOf(FiltroListaObras.TODAS) }
    var agrupamento by remember { mutableStateOf(AgrupamentoObras.DATA) }
    var ordem by remember { mutableStateOf(OrdemObras.DATA_ASC) }
    var menuFiltro by remember { mutableStateOf(false) }
    var menuAgrupar by remember { mutableStateOf(false) }
    var menuOrdem by remember { mutableStateOf(false) }
    var modoSelecao by remember { mutableStateOf(false) }
    var selecionadasIds by remember { mutableStateOf(setOf<String>()) }
    var confirmarExcluirLote by remember { mutableStateOf<List<ObraEntity>?>(null) }

    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val rotulosOrg = RotulosOrganizacaoObras(
        hoje = stringResource(R.string.lista_grupo_hoje),
        semData = stringResource(R.string.lista_grupo_sem_data),
        anteriores = stringResource(R.string.lista_grupo_anteriores),
        planilha = stringResource(R.string.lista_filtro_planilha),
        preparada = stringResource(R.string.retificacao_estado_preparada),
        emObra = stringResource(R.string.retificacao_estado_em_obra),
        concluida = stringResource(R.string.retificacao_estado_concluida),
    )
    val grupos = remember(obras, busca, filtro, agrupamento, ordem, locale, rotulosOrg) {
        OrganizacaoObras.organizar(
            obras = obras,
            busca = busca,
            filtro = filtro,
            agrupamento = agrupamento,
            ordem = ordem,
            locale = locale,
            rotulos = rotulosOrg,
        )
    }

    val visiveisIds = remember(grupos) { grupos.flatMap { it.itens }.map { it.id }.toSet() }
    val todasSelecionadas = visiveisIds.isNotEmpty() && visiveisIds.all { it in selecionadasIds }
    val selecionadas = remember(obras, selecionadasIds) { obras.filter { it.id in selecionadasIds } }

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
            if (driveLigado) {
                IconButton(
                    enabled = !sincronizandoDrive,
                    onClick = onSincronizarAgora,
                ) {
                    if (sincronizandoDrive) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = stringResource(R.string.drive_sincronizar_agora),
                        )
                    }
                }
            }
        }

        if (driveLigado && erroSyncDrive != null) {
            Text(
                text = erroSyncDrive,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            placeholder = { Text(stringResource(R.string.lista_buscar_placeholder)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                val filtroAtivo = filtro != FiltroListaObras.TODAS
                Surface(
                    shape = FormaBotao,
                    color = if (filtroAtivo) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (filtroAtivo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(44.dp).clickable { menuFiltro = true },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = stringResource(R.string.lista_filtrar),
                            tint = if (filtroAtivo) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(expanded = menuFiltro, onDismissRequest = { menuFiltro = false }) {
                    listOf(
                        FiltroListaObras.TODAS to R.string.lista_filtro_todas,
                        FiltroListaObras.HOJE to R.string.lista_agenda_hoje,
                        FiltroListaObras.FUTURAS to R.string.lista_filtro_futuras,
                        FiltroListaObras.PLANILHA to R.string.lista_filtro_planilha,
                        FiltroListaObras.PREPARADA to R.string.lista_filtro_preparada,
                        FiltroListaObras.EM_OBRA to R.string.lista_filtro_em_obra,
                        FiltroListaObras.CONCLUIDA to R.string.lista_filtro_concluida,
                        FiltroListaObras.PREDIO to R.string.lista_filtro_predio,
                    ).forEach { (op, resId) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(resId)) },
                            trailingIcon = if (filtro == op) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { filtro = op; menuFiltro = false },
                        )
                    }
                }
            }
            Box {
                val agruparAtivo = agrupamento != AgrupamentoObras.DATA
                Surface(
                    shape = FormaBotao,
                    color = if (agruparAtivo) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (agruparAtivo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(44.dp).clickable { menuAgrupar = true },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ViewAgenda,
                            contentDescription = stringResource(R.string.lista_agrupar),
                            tint = if (agruparAtivo) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(expanded = menuAgrupar, onDismissRequest = { menuAgrupar = false }) {
                    listOf(
                        AgrupamentoObras.DATA to R.string.lista_agrupar_data,
                        AgrupamentoObras.ESTADO to R.string.lista_agrupar_estado,
                        AgrupamentoObras.NENHUM to R.string.lista_agrupar_nenhum,
                    ).forEach { (op, resId) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(resId)) },
                            trailingIcon = if (agrupamento == op) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { agrupamento = op; menuAgrupar = false },
                        )
                    }
                }
            }
            Box {
                val ordemAtiva = ordem != OrdemObras.DATA_ASC
                Surface(
                    shape = FormaBotao,
                    color = if (ordemAtiva) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (ordemAtiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(44.dp).clickable { menuOrdem = true },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.lista_ordenar),
                            tint = if (ordemAtiva) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(expanded = menuOrdem, onDismissRequest = { menuOrdem = false }) {
                    listOf(
                        OrdemObras.DATA_ASC to R.string.lista_ordenar_data_asc,
                        OrdemObras.DATA_DESC to R.string.lista_ordenar_data_desc,
                        OrdemObras.NOME_ASC to R.string.lista_ordenar_nome_asc,
                        OrdemObras.NOME_DESC to R.string.lista_ordenar_nome_desc,
                        OrdemObras.RECENTE to R.string.lista_ordenar_recente,
                    ).forEach { (op, resId) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(resId)) },
                            trailingIcon = if (ordem == op) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { ordem = op; menuOrdem = false },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Surface(
                shape = FormaBotao,
                color = if (modoSelecao) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (modoSelecao) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(44.dp).clickable(enabled = obras.isNotEmpty()) {
                    modoSelecao = !modoSelecao
                    if (!modoSelecao) selecionadasIds = emptySet()
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Checklist,
                        contentDescription = stringResource(R.string.galeria_selecionar),
                        tint = if (modoSelecao) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (modoSelecao) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        selecionadasIds = if (todasSelecionadas) {
                            selecionadasIds - visiveisIds
                        } else {
                            selecionadasIds + visiveisIds
                        }
                    },
                    shape = FormaBotao,
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                ) {
                    Icon(
                        imageVector = if (todasSelecionadas) Icons.Rounded.Close else Icons.Rounded.DoneAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(if (todasSelecionadas) R.string.fotos_limpar_selecao else R.string.fotos_selecionar_todas))
                }
                Spacer(modifier = Modifier.weight(1f))
                if (selecionadas.isNotEmpty()) {
                    Button(
                        onClick = { confirmarExcluirLote = selecionadas },
                        shape = FormaBotao,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("${stringResource(R.string.comum_excluir)} (${selecionadas.size})")
                    }
                }
            }
        }

        if (grupos.isEmpty()) {
            Vazio(Icons.Rounded.HomeWork, stringResource(R.string.lista_vazio), Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                grupos.forEach { grupo ->
                    if (grupo.titulo.isNotBlank()) {
                        item(key = "hdr_${grupo.chave}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = grupo.titulo,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "${grupo.itens.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(grupo.itens, key = { it.id }) { obra ->
                        val selecionada = modoSelecao && obra.id in selecionadasIds
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                if (selecionada) 2.dp else 1.dp,
                                if (selecionada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 64.dp)
                                .clickable {
                                    if (modoSelecao) {
                                        selecionadasIds = if (obra.id in selecionadasIds) {
                                            selecionadasIds - obra.id
                                        } else {
                                            selecionadasIds + obra.id
                                        }
                                    } else {
                                        onAbrirObra(obra.id)
                                    }
                                },
                        ) {
                            Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (modoSelecao) {
                                        Icon(
                                            imageVector = if (selecionada) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = if (selecionada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Text(
                                        text = obra.nome,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (driveLigado || obra.soPlanilha) {
                                        SeloDrive(
                                            estadoDriveDeObra(
                                                driveObraJsonId = obra.driveObraJsonId,
                                                sincronizadaVersao = obra.sincronizadaVersao,
                                                versao = obra.versao,
                                                temPendenciaMidia = obra.id in obrasComPendencia,
                                                enviandoAgora = obra.id in obrasEnviando,
                                                soPlanilha = obra.soPlanilha,
                                            ),
                                        )
                                    }
                                    if (!modoSelecao) {
                                        IconButton(
                                            onClick = { onEditarObra(obra) },
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = stringResource(R.string.lista_editar_obra),
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = listOf(
                                        if (config.rotuloCodigo == de.arqueirover.obranobolso.core.CodigoObra.PADRAO) obra.fo
                                        else de.arqueirover.obranobolso.core.CodigoObra.comRotulo(obra.fo, config.rotuloCodigo),
                                        obra.cliente, estadoLegivel(obra.estado),
                                    )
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

    confirmarExcluirLote?.let { alvo ->
        DuplaConfirmacao(
            pergunta = if (alvo.size == 1) {
                stringResource(R.string.retificacao_confirmar_lixeira)
            } else {
                "${stringResource(R.string.retificacao_confirmar_lixeira)} (${alvo.size})"
            },
            onConfirmar = {
                onExcluirObras(alvo)
                selecionadasIds = emptySet()
                modoSelecao = false
                confirmarExcluirLote = null
            },
            onFechar = { confirmarExcluirLote = null },
        )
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
            Button(
                onClick = { onConfirmar(); onFechar() },
                shape = FormaBotao,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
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
                shape = FormaBotao,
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
                    shape = FormaBotao,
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

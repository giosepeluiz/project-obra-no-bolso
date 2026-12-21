package de.arqueirover.obranobolso.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.BaseEncastres
import de.arqueirover.obranobolso.core.Catalogo
import de.arqueirover.obranobolso.core.ItemCatalogo
import de.arqueirover.obranobolso.core.Midia
import de.arqueirover.obranobolso.core.ObraRepository
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.core.RegrasObraNova
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Tela dedicada para adicionar ou editar um equipamento (sem modal espremido nem câmera em Dialog). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaFormularioEquipamento(
    obraId: String,
    inicial: String?,
    editando: EquipamentoEntity?,
    categorias: List<Pair<String, String>>,
    fotosObra: List<FotoEntity>,
    notasObra: List<NotaEntity>,
    usarJxl: Boolean,
    repository: ObraRepository,
    onVoltar: () -> Unit,
    onIrInicio: () -> Unit,
    onAbrirCameraEquipamento: (equipamentoId: String?) -> Unit,
    onAbrirGaleriaFiltrada: (categoriaId: String) -> Unit,
    onExcluir: () -> Unit,
    onConfirmar: (
        categoriaId: String,
        rotulo: String,
        marca: String,
        modelo: String,
        medida: String,
        instalacao: String,
        referencia: String,
        observacao: String,
        fornecido: Boolean,
        notaId: String?,
        textoNota: String,
        fotoIds: List<String>,
        docIds: List<String>,
    ) -> Unit,
) {
    BackHandler(onBack = onVoltar)

    var escolhida by rememberSaveable(editando?.id) { mutableStateOf(editando?.categoriaId ?: inicial) }
    var fornecido by rememberSaveable(editando?.id) { mutableStateOf(editando?.origem == "fornecido") }
    var marca by rememberSaveable(editando?.id) { mutableStateOf(editando?.marca.orEmpty()) }
    var modelo by rememberSaveable(editando?.id) { mutableStateOf(editando?.modelo.orEmpty()) }
    val nomeInicial = remember(editando?.id) {
        if (editando != null) {
            Catalogo.nomeCompleto(
                editando.marca,
                editando.modelo,
                editando.medidaCorteCm,
                editando.referencia,
                editando.categoriaId,
            ).ifBlank { editando.modelo }
        } else {
            ""
        }
    }
    var nomeLivre by rememberSaveable(editando?.id) { mutableStateOf(nomeInicial) }
    var medida by rememberSaveable(editando?.id) { mutableStateOf(editando?.medidaCorteCm.orEmpty()) }
    var instalacao by rememberSaveable(editando?.id) { mutableStateOf(editando?.instalacao.orEmpty()) }
    var referencia by rememberSaveable(editando?.id) { mutableStateOf(editando?.referencia.orEmpty()) }
    var notaIdAtual by rememberSaveable(editando?.id) { mutableStateOf(editando?.notaId) }
    val notaVinculada = remember(notasObra, notaIdAtual) {
        notasObra.firstOrNull { it.id == notaIdAtual && it.excluidoEm == null }
    }
    var textoNota by rememberSaveable(editando?.id) {
        mutableStateOf(notaVinculada?.texto ?: editando?.observacao.orEmpty())
    }
    LaunchedEffect(notaVinculada?.texto) {
        val t = notaVinculada?.texto
        if (!t.isNullOrBlank() && textoNota.isBlank()) {
            textoNota = t
        }
    }

    var editandoNotaDialog by remember { mutableStateOf(false) }
    var rascunhoNota by remember { mutableStateOf("") }
    var infoExpandida by rememberSaveable(editando?.id) { mutableStateOf(false) }
    var confirmarEdicao by remember { mutableStateOf(false) }
    var confirmarExclusao by remember { mutableStateOf(false) }
    var escrevendo by remember { mutableStateOf("") }
    var procurar by rememberSaveable { mutableStateOf(false) }

    val categoria = categorias.firstOrNull { it.first == escolhida }
    val catAtual = categoria?.first.orEmpty()
    val instalacoesPermitidas = Catalogo.instalacoesDaCategoria(catAtual)
    val instalacaoOpcoes = stringArrayResource(R.array.instalacao_opcoes)

    @Composable
    fun rotuloInstLocal(valor: String, cat: String): String {
        if (valor == "À FACE" && Catalogo.usaRotuloFlush(cat)) {
            return stringResource(R.string.instalacao_opcao3_flush)
        }
        return instalacaoOpcoes.getOrNull(RegrasObraNova.INSTALACOES.indexOf(valor)) ?: valor
    }

    val opcoesInstalacao = buildList {
        if (instalacao.isNotEmpty() && instalacao !in instalacoesPermitidas) {
            add(instalacao to rotuloInstLocal(instalacao, catAtual))
        }
        instalacoesPermitidas.forEach { valor ->
            add(valor to rotuloInstLocal(valor, catAtual))
        }
    }

    val contexto = LocalContext.current
    val base by produceState(emptyList<ItemCatalogo>()) {
        value = withContext(Dispatchers.IO) {
            if (BaseEncastres.ler(contexto).isEmpty()) runCatching { BaseEncastres.atualizar(contexto, false) }
            BaseEncastres.ler(contexto)
        }
    }

    // Equipamento novo: as fotos tiradas enquanto este formulário está aberto ainda não têm dono.
    // Elas ficam guardadas como "soltas" e, ao adicionar, passam a pertencer ao equipamento criado
    // (e não a outro item que por acaso seja da mesma categoria).
    val abertoEm = rememberSaveable(editando?.id) { RegrasLocal.agoraIsoUtc() }
    val fotosEquipamento = remember(fotosObra, editando?.id, abertoEm) {
        if (editando == null) {
            fotosObra.filter {
                it.contexto == "equipamento" && it.equipamentoId == null && it.excluidoEm == null && it.capturadaEm >= abertoEm
            }
        } else {
            fotosObra.filter { it.equipamentoId == editando.id }
        }
    }
    // PDFs digitalizados neste formulário: num equipamento já salvo ficam logo dele; num novo,
    // os ids ficam guardados e passam a ser dele ao adicionar (como as fotos).
    var docsNovos by rememberSaveable(editando?.id) { mutableStateOf(listOf<String>()) }
    val docsDao = remember { de.arqueirover.obranobolso.data.AppDatabase.obter(contexto).documentoDao() }
    val docsObra by remember(obraId) { docsDao.observar(obraId) }.collectAsState(initial = emptyList())
    val docsEquipamento = docsObra.filter { d ->
        if (editando != null) d.equipamentoId == editando.id else d.id in docsNovos
    }

    // Categoria do último item preenchido pelo catálogo: se a pessoa trocar o tipo na mão, os
    // dados vindos do catálogo (de outro tipo) saem, para não ficar lava-loiça escrita em placa.
    var categoriaDoCatalogo by rememberSaveable(editando?.id) { mutableStateOf<String?>(null) }

    fun preencher(item: ItemCatalogo) {
        marca = item.marca
        modelo = item.modelo
        referencia = item.referencia
        medida = item.medida
        instalacao = Catalogo.instalacaoDe(item.tipo)
        if (textoNota.isBlank() && item.info.isNotBlank()) textoNota = item.info
        nomeLivre = item.nome
        Catalogo.CATEGORIA_APP[item.categoria]?.let { id -> if (categorias.any { it.first == id }) escolhida = id }
        categoriaDoCatalogo = escolhida
        escrevendo = ""
    }

    /** Algum campo do equipamento já salvo foi alterado? */
    fun mudouAlgo(): Boolean {
        val e = editando ?: return true
        val modeloFinal = modelo.ifBlank { nomeLivre.removePrefix(marca).trim() }
        return escolhida != e.categoriaId || fornecido != (e.origem == "fornecido") || marca.trim() != e.marca ||
            modeloFinal.trim() != e.modelo || medida.trim() != e.medidaCorteCm || instalacao != e.instalacao ||
            referencia.trim() != e.referencia || textoNota.trim() != (notaVinculada?.texto ?: e.observacao).trim()
    }

    fun concluir() {
        val (id, rotulo) = categoria ?: return
        val modeloFinal = modelo.ifBlank { nomeLivre.removePrefix(marca).trim() }
        onConfirmar(
            id,
            rotulo,
            marca,
            modeloFinal,
            medida,
            instalacao,
            referencia.trim(),
            textoNota.trim(),
            fornecido,
            notaIdAtual,
            textoNota.trim(),
            if (editando == null) fotosEquipamento.map { it.id } else emptyList(),
            if (editando == null) docsNovos else emptyList(),
        )
    }

    if (confirmarEdicao) {
        DuplaConfirmacao(
            pergunta = stringResource(R.string.equip_confirmar_edicao).replace("{nome}", nomeLivre.ifBlank { categoria?.second.orEmpty() }),
            onConfirmar = { confirmarEdicao = false; concluir() },
            onFechar = { confirmarEdicao = false },
            icone = Icons.Rounded.Edit,
        )
    }

    if (confirmarExclusao) {
        DuplaConfirmacao(
            pergunta = stringResource(R.string.equipamentos_confirmar_excluir),
            onConfirmar = { confirmarExclusao = false; onExcluir() },
            onFechar = { confirmarExclusao = false },
        )
    }

    if (editandoNotaDialog) {
        AlertDialog(
            onDismissRequest = { editandoNotaDialog = false },
            title = { Text(stringResource(R.string.notas_tipo_nota)) },
            text = {
                OutlinedTextField(
                    value = rascunhoNota,
                    onValueChange = { rascunhoNota = it.take(1000) },
                    minLines = 3,
                    label = { Text(stringResource(R.string.notas_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    shape = FormaBotao,
                    onClick = {
                        textoNota = rascunhoNota.trim()
                        editandoNotaDialog = false
                    },
                ) { Text(stringResource(R.string.comum_confirmar)) }
            },
            dismissButton = {
                TextButton(onClick = { editandoNotaDialog = false }) {
                    Text(stringResource(R.string.comum_cancelar))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.comum_voltar))
                    }
                },
                title = {
                    Text(
                        stringResource(if (editando != null) R.string.comum_editar else R.string.equipamentos_novo),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (editando != null) {
                        IconButton(onClick = { confirmarExclusao = true }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.equipamentos_excluir),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    IconButton(onClick = onIrInicio) {
                        Icon(Icons.Rounded.Home, contentDescription = stringResource(R.string.comum_inicio))
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BotaoAnexar(
                        onAbrirCamera = { onAbrirCameraEquipamento(editando?.id) },
                        onDocumento = { uri ->
                            val id = repository.guardarDocumento(obraId, uri, equipamentoId = editando?.id)
                            if (editando == null) docsNovos = docsNovos + id
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onVoltar) {
                        Text(stringResource(R.string.comum_cancelar))
                    }
                    Button(
                        shape = FormaBotao,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        enabled = categoria != null && (nomeLivre.isNotBlank() || marca.isNotBlank() || modelo.isNotBlank()),
                        onClick = {
                            when {
                                editando == null -> concluir()
                                // Nada mudou (ex.: só digitalizou ou tirou foto): fecha sem perguntar.
                                !mudouAlgo() -> onVoltar()
                                else -> confirmarEdicao = true
                            }
                        },
                    ) {
                        Text(stringResource(if (editando != null) R.string.comum_confirmar else R.string.comum_adicionar))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CampoEscolha(
                rotulo = stringResource(R.string.equip_tipo),
                valor = categoria?.first.orEmpty(),
                opcoes = categorias,
                onEscolher = { novaCat ->
                    val doCatalogo = categoriaDoCatalogo
                    if (doCatalogo != null && doCatalogo != novaCat) {
                        marca = ""
                        modelo = ""
                        referencia = ""
                        medida = ""
                        nomeLivre = ""
                        instalacao = ""
                        categoriaDoCatalogo = null
                    }
                    escolhida = novaCat
                    if (instalacao.isNotEmpty() && instalacao !in Catalogo.instalacoesDaCategoria(novaCat)) {
                        instalacao = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                comVazio = false,
            )

            CampoEquipamento(
                nome = nomeLivre.ifEmpty {
                    Catalogo.nomeCompleto(marca, modelo, medida, referencia, catAtual)
                },
                onNomeLido = { nomeLivre = it },
                onReconhecido = ::preencher,
                onFoto = { file ->
                    repository.registrarFotoJpeg(
                        obraId = obraId,
                        contexto = "equipamento",
                        arquivoJpegTemp = file,
                        usarJxl = usarJxl,
                        equipamentoId = editando?.id,
                    )
                },
                onProcurar = { procurar = true },
            )

            // Seção colapsável: Marca, Modelo e Referência
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    val resumoInfo = listOf(marca, modelo, referencia)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { infoExpandida = !infoExpandida }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.equipamentos_adicionar_informacoes),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (!infoExpandida && resumoInfo.isNotBlank()) {
                                Text(
                                    resumoInfo,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(
                            if (infoExpandida) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                        )
                    }
                    AnimatedVisibility(visible = infoExpandida) {
                        Column(
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = marca,
                                onValueChange = { marca = it; escrevendo = "marca" },
                                label = { Text(stringResource(R.string.equipamentos_marca)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (escrevendo == "marca") {
                                Sugestoes(Catalogo.marcas(base).filter { it != marca && Catalogo.comecaPor(it, marca) }, { it }) {
                                    marca = it
                                    escrevendo = ""
                                }
                            }
                            OutlinedTextField(
                                value = modelo,
                                onValueChange = { modelo = it; escrevendo = "modelo" },
                                label = { Text(stringResource(R.string.equipamentos_modelo)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (escrevendo == "modelo" && (modelo.isNotBlank() || marca.isNotBlank())) {
                                Sugestoes(
                                    Catalogo.filtrar(base, modelo, marca),
                                    { it.modelo },
                                    { listOf(it.marca, it.medida).filter(String::isNotEmpty).joinToString(" · ") },
                                    ::preencher,
                                )
                            }
                            OutlinedTextField(
                                value = referencia,
                                onValueChange = { referencia = it; escrevendo = "referencia" },
                                label = { Text(stringResource(R.string.equipamentos_referencia)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (escrevendo == "referencia" && referencia.isNotBlank()) {
                                Sugestoes(
                                    Catalogo.filtrar(base, referencia).filter { it.referencia.isNotEmpty() },
                                    { it.referencia },
                                    { it.nome },
                                    ::preencher,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = medida,
                onValueChange = { medida = it },
                label = { Text(stringResource(R.string.equipamentos_medida_corte_cm)) },
                modifier = Modifier.fillMaxWidth(),
            )

            CampoEscolha(
                rotulo = stringResource(R.string.campo_instalacao),
                valor = instalacao,
                opcoes = opcoesInstalacao,
                onEscolher = { instalacao = it },
                modifier = Modifier.fillMaxWidth(),
            )

            // Nota vinculada ao equipamento (substitui Observação e grava na aba Notas)
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            rascunhoNota = textoNota
                            editandoNotaDialog = true
                        }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.NoteAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(R.string.notas_tipo_nota),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.comum_editar),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        textoNota.ifBlank { stringResource(R.string.notas_placeholder) },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (textoNota.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Text(stringResource(R.string.equipamentos_quem_fornece), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to R.string.equipamentos_fornece_cliente, true to R.string.equipamentos_fornece_nos).forEach { (nos, texto) ->
                    FilterChip(
                        selected = fornecido == nos,
                        onClick = { fornecido = nos },
                        shape = FormaBotao,
                        label = { Text(stringResource(texto)) },
                    )
                }
            }

            // Fotos e PDFs do equipamento, lado a lado como fotos (4ª mostra +N quando passa de 4).
            if (editando != null || docsEquipamento.isNotEmpty() || fotosEquipamento.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            rotuloAnexosEquipamento(fotosEquipamento.size, docsEquipamento.size),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (fotosEquipamento.isNotEmpty() && catAtual.isNotEmpty()) {
                                TextButton(onClick = { onAbrirGaleriaFiltrada(catAtual) }) {
                                    Text(stringResource(R.string.equipamentos_ver_fotos))
                                }
                            }
                            if (editando != null) OutlinedButton(
                                shape = FormaBotao,
                                onClick = { onAbrirCameraEquipamento(editando.id) },
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(stringResource(R.string.anexo_tirar_fotos))
                            }
                        }
                    }
                    // PDFs primeiro (são poucos e abrem direto), depois as fotos.
                    val itens: List<Any> = docsEquipamento + fotosEquipamento
                    if (itens.isNotEmpty()) {
                        val visiveis = itens.take(4)
                        val excedentes = (itens.size - 3).coerceAtLeast(0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            visiveis.forEachIndexed { idx, item ->
                                val mostrarMais = idx == 3 && itens.size > 4
                                when {
                                    mostrarMais || item is FotoEntity -> MiniaturaFotoEquipamento(
                                        foto = item as? FotoEntity ?: fotosEquipamento.firstOrNull() ?: return@forEachIndexed,
                                        badgeExtra = if (mostrarMais) "+$excedentes" else null,
                                        modifier = Modifier.weight(1f),
                                        onClick = { if (catAtual.isNotEmpty()) onAbrirGaleriaFiltrada(catAtual) },
                                    )
                                    item is de.arqueirover.obranobolso.data.DocumentoEntity -> MiniaturaDocumento(
                                        d = item,
                                        rotulo = "PDF ${idx + 1}",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            repeat(4 - visiveis.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (procurar) {
        JanelaCatalogo(
            lista = base,
            categorias = categorias,
            onEscolher = { preencher(it); procurar = false },
            onFechar = { procurar = false },
        )
    }
}

@Composable
private fun MiniaturaFotoEquipamento(
    foto: FotoEntity,
    badgeExtra: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var bmp by remember(foto.id, foto.caminhoLocal) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(foto.id, foto.caminhoLocal) {
        bmp = withContext(Dispatchers.IO) { Midia.miniatura(context, foto) }
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        bmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = stringResource(R.string.equipamentos_ver_fotos),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        if (badgeExtra != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    badgeExtra,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

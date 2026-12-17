package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.core.BaseEncastres
import de.arqueirover.obranobolso.core.SincronizadorDrive
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.ui.common.OpcaoBalao
import de.arqueirover.obranobolso.ui.common.entrada
import de.arqueirover.obranobolso.core.ItemCatalogo
import de.arqueirover.obranobolso.core.Catalogo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Signpost
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.core.Compartilhar
import de.arqueirover.obranobolso.core.Midia
import de.arqueirover.obranobolso.core.ObraRepository
import de.arqueirover.obranobolso.core.RegrasObraNova
import androidx.compose.ui.res.stringArrayResource
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.ui.common.AcaoCentral
import de.arqueirover.obranobolso.ui.common.BarraInferior
import de.arqueirover.obranobolso.ui.common.BotaoWhatsApp
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.ItemBarra
import de.arqueirover.obranobolso.ui.common.LinhaInterruptor
import de.arqueirover.obranobolso.ui.common.ToastBus
import de.arqueirover.obranobolso.ui.common.SeloDrive
import de.arqueirover.obranobolso.ui.common.Vazio
import de.arqueirover.obranobolso.ui.common.dataLegivel
import de.arqueirover.obranobolso.ui.common.estadoDriveDeEquipamento
import de.arqueirover.obranobolso.ui.common.estadoDriveDeObra
import de.arqueirover.obranobolso.ui.common.estadoDrivePorStatus
import kotlinx.coroutines.launch
import java.io.File

/** Uma opção dos menus "+ Adicionar nota" e "+ Informação". */
@Composable
private fun Opcao(icone: androidx.compose.ui.graphics.vector.ImageVector, texto: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        leadingIcon = { Icon(icone, contentDescription = null) },
        text = { Text(stringResource(texto)) },
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetalheObraScreen(
    obraId: String,
    db: AppDatabase,
    repository: ObraRepository,
    onVoltar: () -> Unit,
    onAbrirCamera: (contextoFoto: String) -> Unit,
    usarJxl: Boolean,
    visaoGaleria: String,
    onVisaoGaleria: (String) -> Unit,
    driveLigado: Boolean = false,
    obrasEnviando: Set<String> = emptySet(),
    obrasComPendencia: Set<String> = emptySet(),
) {
    val scope = rememberCoroutineScope()
    val appCtx = LocalContext.current.applicationContext

    val obras by db.obraDao().observarAtivas().collectAsState(initial = emptyList())
    val obra = obras.firstOrNull { it.id == obraId }
    val fotos by db.obraDao().observarFotos(obraId).collectAsState(initial = emptyList())
    val videos by db.obraDao().observarVideos(obraId).collectAsState(initial = emptyList())
    val notas by db.obraDao().observarNotas(obraId).collectAsState(initial = emptyList())
    val equipamentos by db.obraDao().observarEquipamentos(obraId).collectAsState(initial = emptyList())
    val categorias by db.categoriaDao().observarAtivas().collectAsState(initial = emptyList())
    val itensChecklist by db.itemChecklistDao().observarTodos().collectAsState(initial = emptyList())
    val apartamentos by db.obraDao().observarApartamentos(obraId).collectAsState(initial = emptyList())

    var secao by rememberSaveable(obraId) { mutableStateOf("conferencia") }
    var menuTopo by remember { mutableStateOf(false) }
    var menuAdicionar by remember { mutableStateOf(false) }
    var excluirObra by remember { mutableStateOf(false) }
    var abrirItens by remember { mutableStateOf(false) }
    var abrirCategorias by remember { mutableStateOf(false) }
    var textoNovo by rememberSaveable { mutableStateOf<String?>(null) } // "obra" | "acesso"
    var desenhar by rememberSaveable { mutableStateOf(false) }
    var novoEquipamento by rememberSaveable { mutableStateOf(false) }
    var equipamentoEditando by remember { mutableStateOf<EquipamentoEntity?>(null) }
    var tipoInicial by rememberSaveable { mutableStateOf<String?>(null) }
    val maisUsadas by db.obraDao().observarCategoriasMaisUsadas().collectAsState(initial = emptyList())
    var novoVideo by rememberSaveable { mutableStateOf(false) }
    var novoApartamento by rememberSaveable { mutableStateOf(false) }
    var gravar by remember { mutableStateOf<String?>(null) }
    var acaoDesenho by remember { mutableStateOf<String?>(null) }
    val msgNotaSalva = stringResource(R.string.notas_salva_notificacao)
    val msgNotaExcluida = stringResource(R.string.toast_nota_excluida)
    val msgNotaAtualizada = stringResource(R.string.toast_nota_salva)
    val msgFotoExcluida = stringResource(R.string.toast_foto_excluida)
    val msgObraConcluida = stringResource(R.string.toast_obra_concluida)
    val msgObraLixeira = stringResource(R.string.toast_obra_lixeira)
    val msgEquipSalvo = stringResource(R.string.toast_equipamento_salvo)
    val msgLocSalva = stringResource(R.string.toast_localizacao_salva)
    fun notificarSeForaDeNotas() {
        ToastBus.sucesso(if (secao != "notas") msgNotaSalva else msgNotaAtualizada)
    }
    val qtdFotosNota = fotos.count { it.contexto == "nota" }
    var anteriorFotosNota by remember(obraId) { mutableIntStateOf(-1) }
    LaunchedEffect(qtdFotosNota) {
        if (anteriorFotosNota >= 0 && qtdFotosNota > anteriorFotosNota && secao != "notas") {
            ToastBus.sucesso(msgNotaSalva)
        }
        anteriorFotosNota = qtdFotosNota
    }

    BackHandler { if (secao == "predio") secao = "conferencia" else onVoltar() }

    if (obra == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.comum_carregando))
        }
        return
    }

    val nomes = remember(fotos, obra.nome, obra.cliente) { Midia.nomes(fotos, obra.nome, obra.cliente) }
    val galeria = AcoesGaleria(
        visao = visaoGaleria,
        onVisao = onVisaoGaleria,
        onExcluir = { lista ->
            scope.launch {
                lista.forEach { repository.moverFotoParaLixeira(it, obra.nome) }
                if (lista.isNotEmpty()) ToastBus.sucesso(msgFotoExcluida)
            }
        },
        onLegenda = { foto, legenda -> scope.launch { repository.atualizarLegenda(foto.id, legenda) } },
        driveLigado = driveLigado,
    )
    val onResponder: (String, de.arqueirover.obranobolso.data.Resposta) -> Unit =
        { id, r -> scope.launch { repository.responderItem(obra.id, id, r) } }

    fun destino(id: String, icone: androidx.compose.ui.graphics.vector.ImageVector, rotulo: String) =
        ItemBarra(icone, rotulo, secao == id) { secao = id }

    val criadaNoPc = obra.origem == "pc" || (obra.origem.isBlank() && obra.estado == "preparada")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(obra.nome, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                        Icon(
                            imageVector = if (criadaNoPc) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                            contentDescription = stringResource(if (criadaNoPc) R.string.obra_origem_pc else R.string.obra_origem_android),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.comum_voltar))
                    }
                },
                actions = {
                    IconButton(onClick = { secao = "conferencia" }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.FactCheck,
                            contentDescription = stringResource(R.string.aba_conferencia),
                            tint = if (secao == "conferencia") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box {
                        IconButton(onClick = { menuTopo = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.comum_mais))
                        }
                        DropdownMenu(expanded = menuTopo, onDismissRequest = { menuTopo = false }) {
                            if (obra.tipo == "predio") {
                                Opcao(Icons.Rounded.Apartment, R.string.aba_predio) { menuTopo = false; secao = "predio" }
                            }
                            if (obra.estado != "concluida") {
                                Opcao(Icons.Rounded.TaskAlt, R.string.retificacao_concluir) {
                                    menuTopo = false
                                    scope.launch {
                                        db.obraDao().salvar(
                                            obra.copy(
                                                estado = "concluida",
                                                soPlanilha = false,
                                                concluidaEm = RegrasLocal.agoraIsoUtc(),
                                                atualizadoEm = RegrasLocal.agoraIsoUtc(),
                                                versao = obra.versao + 1L,
                                            )
                                        )
                                        SincronizadorDrive.agendarAgora(appCtx)
                                        ToastBus.sucesso(msgObraConcluida)
                                    }
                                }
                            }
                            Opcao(Icons.Rounded.Delete, R.string.retificacao_mover_lixeira) { menuTopo = false; excluirObra = true }
                        }
                    }
                },
            )
        },
        bottomBar = {
            val central = when (secao) {
                "fotos" -> AcaoCentral(
                    icone = Icons.Rounded.CameraAlt,
                    rotulo = stringResource(R.string.camera_fotografar),
                    comMais = true,
                ) { onAbrirCamera("obra") }
                "desenho_tecnico" -> AcaoCentral(
                    icone = Icons.Rounded.AttachFile,
                    rotulo = stringResource(R.string.anexo_anexar),
                    comMais = true,
                    menuBalao = listOf(
                        OpcaoBalao(Icons.Rounded.PhotoLibrary, stringResource(R.string.desenho_tecnico_enviar_fotos)) { acaoDesenho = "enviar" },
                        OpcaoBalao(Icons.Rounded.PhotoCamera, stringResource(R.string.desenho_tecnico_digitalizar_camera)) { acaoDesenho = "digitalizar" },
                    ),
                )
                "acesso" -> AcaoCentral(
                    icone = Icons.Rounded.Signpost,
                    rotulo = stringResource(R.string.acesso_informacao),
                    comMais = true,
                    menuBalao = listOf(
                        OpcaoBalao(Icons.Rounded.NoteAlt, stringResource(R.string.acesso_nota)) { textoNovo = "acesso" },
                        OpcaoBalao(Icons.Rounded.PhotoCamera, stringResource(R.string.notas_tipo_foto)) { onAbrirCamera("acesso_obra") },
                        OpcaoBalao(Icons.Rounded.Videocam, stringResource(R.string.notas_gravacao_video)) { novoVideo = true },
                    ),
                )
                "notas", "bancada" -> AcaoCentral(
                    icone = Icons.Rounded.Notes,
                    rotulo = stringResource(R.string.notas_adicionar_curto),
                    comMais = true,
                    menuBalao = listOf(
                        OpcaoBalao(Icons.Rounded.NoteAlt, stringResource(R.string.notas_tipo_texto)) { textoNovo = "obra" },
                        OpcaoBalao(Icons.Rounded.Draw, stringResource(R.string.aba_desenho)) { desenhar = true },
                        OpcaoBalao(Icons.Rounded.Mic, stringResource(R.string.notas_gravacao_audio)) { gravar = "audio" },
                        OpcaoBalao(Icons.Rounded.Videocam, stringResource(R.string.notas_gravacao_video)) { gravar = "video" },
                        OpcaoBalao(Icons.Rounded.PhotoCamera, stringResource(R.string.notas_tipo_foto)) { onAbrirCamera("nota") },
                    ),
                )
                "equipamentos" -> AcaoCentral(
                    icone = Icons.Rounded.Kitchen,
                    rotulo = stringResource(R.string.equipamentos_novo),
                    comMais = true,
                ) {
                    tipoInicial = null
                    equipamentoEditando = null
                    novoEquipamento = true
                }
                "predio" -> AcaoCentral(
                    icone = Icons.Rounded.Apartment,
                    rotulo = stringResource(R.string.predio_apartamento_placeholder),
                    comMais = true,
                ) { novoApartamento = true }
                else -> null
            }
            BarraInferior(
                itens = listOf(
                    ItemBarra(
                        icone = Icons.Rounded.AttachFile,
                        rotulo = stringResource(R.string.aba_anexos),
                        selecionado = secao == "fotos" || secao == "desenho_tecnico",
                        menuBalao = listOf(
                            OpcaoBalao(Icons.Rounded.PhotoLibrary, stringResource(R.string.aba_fotos)) { secao = "fotos" },
                            OpcaoBalao(Icons.Rounded.Architecture, stringResource(R.string.desenho_tecnico_titulo)) { secao = "desenho_tecnico" },
                        ),
                    ),
                    ItemBarra(
                        icone = Icons.Rounded.Info,
                        rotulo = stringResource(R.string.aba_informacoes),
                        selecionado = secao == "acesso" || secao == "notas",
                        menuBalao = listOf(
                            OpcaoBalao(Icons.Rounded.Signpost, stringResource(R.string.aba_acesso_obra)) { secao = "acesso" },
                            OpcaoBalao(Icons.Rounded.Notes, stringResource(R.string.aba_notas)) { secao = "notas" },
                        ),
                    ),
                    destino("bancada", Icons.Rounded.Checklist, stringResource(R.string.aba_detalhes)),
                    destino("equipamentos", Icons.Rounded.Kitchen, stringResource(R.string.aba_equipamentos_curto)),
                ),
                central = central,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .entrada(secao),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (secao) {
                "fotos" -> {
                    ListaDocumentos(obra.id)
                    val daObra = fotos.filter { it.contexto != "acesso_obra" && it.contexto != "nota" && it.contexto != "desenho_tecnico" }
                    if (daObra.isEmpty()) {
                        Vazio(Icons.Rounded.PhotoLibrary, stringResource(R.string.fotos_vazio))
                    } else {
                        Galeria(daObra, nomes, galeria)
                    }
                }

                "desenho_tecnico" -> {
                    DesenhoTecnico(
                        fotos = fotos.filter { it.contexto == "desenho_tecnico" },
                        nomes = nomes,
                        acoes = galeria,
                        acaoExterna = acaoDesenho,
                        onAcaoConsumida = { acaoDesenho = null },
                    ) {
                        repository.registrarFotoJpeg(obra.id, "desenho_tecnico", it, usarJxl)
                    }
                }

                "acesso" -> {
                    CartaoLocalizacao(
                        obra = obra,
                        onGps = { lat, lon ->
                            scope.launch {
                                repository.atualizarLocalizacaoGps(obra, lat, lon)
                                ToastBus.sucesso(msgLocSalva)
                            }
                        },
                        onLink = {
                            scope.launch {
                                repository.atualizarLocalizacao(obra, it)
                                ToastBus.sucesso(msgLocSalva)
                            }
                        },
                        onLimpar = { scope.launch { repository.limparLocalizacao(obra) } },
                    )
                    val doAcesso = notas.filter { it.origem == "acesso_obra" }
                    val fotosAcesso = fotos.filter { it.contexto == "acesso_obra" }
                    if (doAcesso.isNotEmpty() || fotosAcesso.isNotEmpty()) {
                        NotasAba(
                            notas = doAcesso,
                            fotos = fotosAcesso,
                            nomes = nomes,
                            acoes = galeria,
                            onEditarTexto = { id, texto ->
                                scope.launch {
                                    repository.editarNota(id, texto)
                                    ToastBus.sucesso(msgNotaAtualizada)
                                }
                            },
                            onEditarDesenho = { nota, tit, bytes, quad ->
                                scope.launch {
                                    repository.editarNotaDesenho(nota, tit, bytes, quad)
                                    ToastBus.sucesso(msgNotaAtualizada)
                                }
                            },
                            onExcluirNotas = { lista ->
                                scope.launch {
                                    lista.forEach { repository.moverNotaParaLixeira(it.id, obra.nome) }
                                    if (lista.isNotEmpty()) ToastBus.sucesso(msgNotaExcluida)
                                }
                            },
                        )
                    }
                    videos.forEach { v ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "${dataLegivel(v.criadoEm)} · ${v.bytes / 1024} KB" +
                                            if (v.audioMutado) " · ${stringResource(R.string.acesso_sem_audio)}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (driveLigado) {
                                        SeloDrive(estadoDrivePorStatus(v.estadoEnvio))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { TocadorNota("video", v.caminhoLocal) }
                                    BotaoWhatsApp {
                                        listOfNotNull(Compartilhar.copiaDeArquivo(it, v.caminhoLocal, Midia.nomeBase(obra.nome, obra.cliente, v.criadoEm)))
                                    }
                                }
                            }
                        }
                    }
                    ItensObraAba(
                        itens = ItensObra(obra.itensJson),
                        lista = itensChecklist,
                        onResponder = onResponder,
                        onGerenciar = { abrirItens = true },
                        grupos = listOf("logistica"),
                        notas = notas,
                        onAdicionarNota = { texto, comoAcesso ->
                            scope.launch {
                                repository.adicionarNota(obra.id, "nota", texto, comoAcesso)
                                ToastBus.sucesso(msgNotaAtualizada)
                            }
                        },
                        onEditarNota = { id, texto ->
                            scope.launch {
                                repository.editarNota(id, texto)
                                ToastBus.sucesso(msgNotaAtualizada)
                            }
                        },
                        onExcluirNota = { id ->
                            scope.launch {
                                repository.moverNotaParaLixeira(id, obra.nome)
                                ToastBus.sucesso(msgNotaExcluida)
                            }
                        },
                    )
                }

                "notas" -> NotasAba(
                    notas = notas,
                    fotos = fotos.filter { it.contexto == "nota" },
                    nomes = nomes,
                    acoes = galeria,
                    onEditarTexto = { id, texto ->
                        scope.launch {
                            repository.editarNota(id, texto)
                            ToastBus.sucesso(msgNotaAtualizada)
                        }
                    },
                    onEditarDesenho = { nota, tit, bytes, quad ->
                        scope.launch {
                            repository.editarNotaDesenho(nota, tit, bytes, quad)
                            ToastBus.sucesso(msgNotaAtualizada)
                        }
                    },
                    onExcluirNotas = { lista ->
                        scope.launch {
                            lista.forEach { repository.moverNotaParaLixeira(it.id, obra.nome) }
                            if (lista.isNotEmpty()) ToastBus.sucesso(msgNotaExcluida)
                        }
                    },
                )

                "equipamentos" -> {
                    ListaDocumentos(obra.id)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = { abrirCategorias = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.equipamentos_gerenciar_categorias))
                        }
                    }
                    val atalhos = maisUsadas.mapNotNull { id -> categorias.firstOrNull { it.id == id }?.let { it.id to it.rotulo } }
                    if (atalhos.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            atalhos.forEach { (id, rotulo) ->
                                FilterChip(selected = false, onClick = { tipoInicial = id; novoEquipamento = true }, label = { Text("+ $rotulo") })
                            }
                        }
                    }
                    if (equipamentos.isEmpty()) Vazio(Icons.Rounded.Kitchen, stringResource(R.string.equipamentos_vazio))
                    equipamentos.forEach { eq ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(eq.rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    IconButton(
                                        onClick = {
                                            equipamentoEditando = eq
                                            tipoInicial = eq.categoriaId
                                            novoEquipamento = true
                                        },
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.comum_editar))
                                    }
                                }
                                Text(Catalogo.nomeCompleto(eq.marca, eq.modelo, eq.medidaCorteCm, eq.referencia, eq.categoriaId), fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(if (eq.origem == "fornecido") R.string.equipamentos_fornecido_nos else R.string.equipamentos_fornecido_cliente),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (eq.observacao.isNotBlank()) Text(eq.observacao, style = MaterialTheme.typography.bodySmall)
                                if (eq.instalacao.isNotEmpty()) {
                                    Text(rotuloInstalacao(eq.instalacao, eq.categoriaId))
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(dataLegivel(eq.criadoEm), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                    if (driveLigado) {
                                        SeloDrive(estadoDriveDeEquipamento(eq.sincronizadaVersao, eq.versao))
                                    }
                                }
                            }
                        }
                    }
                }

                "bancada" -> ItensObraAba(
                    itens = ItensObra(obra.itensJson),
                    lista = itensChecklist,
                    onResponder = onResponder,
                    onGerenciar = { abrirItens = true },
                    tomadaAdicionada = equipamentos.any { it.categoriaId == "tomada-bancada" },
                    notas = notas,
                    onAdicionarTomada = {
                        equipamentoEditando = null
                        tipoInicial = "tomada-bancada"
                        novoEquipamento = true
                    },
                    onAdicionarNota = { texto, comoAcesso ->
                        scope.launch {
                            repository.adicionarNota(obra.id, "nota", texto, comoAcesso)
                            notificarSeForaDeNotas()
                        }
                    },
                    onEditarNota = { id, texto ->
                        scope.launch { repository.editarNota(id, texto) }
                    },
                    onExcluirNota = { id ->
                        scope.launch { repository.moverNotaParaLixeira(id, obra.nome) }
                    },
                )

                "conferencia" -> {
                    ConferenciaAba(obra = obra, equipamentos = equipamentos) { novo ->
                        scope.launch {
                            db.obraDao().salvar(novo.copy(soPlanilha = false, versao = maxOf(novo.versao, obra.versao + 1L)))
                            SincronizadorDrive.agendarAgora(appCtx)
                        }
                    }
                }

                "predio" -> {
                    if (apartamentos.isEmpty()) Vazio(Icons.Rounded.Apartment, stringResource(R.string.predio_vazio))
                    apartamentos
                        .sortedWith(
                            compareBy(
                                { RegrasLocal.chaveOrdemApartamento(it.nome).first },
                                { RegrasLocal.chaveOrdemApartamento(it.nome).second },
                                { RegrasLocal.chaveOrdemApartamento(it.nome).third },
                            )
                        )
                        .forEach { apt ->
                            Card(Modifier.fillMaxWidth()) {
                                Text(apt.nome, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
                            }
                        }
                }
            }
            // O texto da nota de áudio pode ser escrito depois; o gravador só aparece enquanto grava.
            GravadorNota(obra.id, gravar, { gravar = null }) { tipo, arquivo ->
                scope.launch {
                    repository.salvarNotaMidia(obra.id, tipo, "", arquivo)
                    notificarSeForaDeNotas()
                }
            }
            Spacer(Modifier.height(72.dp)) // o botão flutuante não cobre o último item
        }
    }

    if (excluirObra) {
        DuplaConfirmacao(
            pergunta = stringResource(R.string.retificacao_confirmar_lixeira),
            onConfirmar = {
                scope.launch {
                    repository.moverObraParaLixeira(obra)
                    ToastBus.sucesso(msgObraLixeira)
                    onVoltar()
                }
            },
            onFechar = { excluirObra = false },
        )
    }

    textoNovo?.let { onde ->
        DialogoTexto(
            titulo = if (onde == "acesso") R.string.acesso_nota else R.string.notas_tipo_nota,
            dica = R.string.notas_placeholder,
            onAdicionar = {
                scope.launch {
                    repository.adicionarNota(obra.id, "nota", it, onde == "acesso")
                    if (onde == "obra") notificarSeForaDeNotas()
                }
            },
            onFechar = { textoNovo = null },
            confirmaDescarte = true,
        )
    }

    if (novoApartamento) {
        DialogoTexto(
            titulo = R.string.aba_predio,
            dica = R.string.predio_apartamento_placeholder,
            onAdicionar = { scope.launch { repository.adicionarApartamento(obra.id, it) } },
            onFechar = { novoApartamento = false },
        )
    }

    if (desenhar) {
        var alterado by remember { mutableStateOf(false) }
        var descartar by remember { mutableStateOf(false) }
        val fechar = { if (alterado) descartar = true else desenhar = false }
        if (descartar) DialogoDescartar({ descartar = false }) { desenhar = false }
        Dialog(onDismissRequest = fechar) {
            Card {
                Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                    CanvasDesenhoAndroid(
                        onAlterado = { alterado = it },
                        onSalvar = { titulo, bytes, quad ->
                            scope.launch {
                                repository.salvarNotaDesenho(obra.id, titulo, bytes, quad)
                                notificarSeForaDeNotas()
                            }
                            desenhar = false
                        }
                    )
                    TextButton(onClick = fechar) { Text(stringResource(R.string.comum_cancelar)) }
                }
            }
        }
    }

    if (novoVideo) DialogoVideo(obra.id, repository) { novoVideo = false }

    if (novoEquipamento) {
        val alvoEdicao = equipamentoEditando
        val categoriasDialogo = if (tipoInicial == "tomada-bancada" && categorias.none { it.id == "tomada-bancada" }) {
            categorias.map { it.id to it.rotulo } + ("tomada-bancada" to stringResource(R.string.itens_f_tomada_bancada))
        } else {
            categorias.map { it.id to it.rotulo }
        }
        DialogoEquipamento(
            inicial = tipoInicial,
            editando = alvoEdicao,
            categorias = categoriasDialogo,
            onFoto = { repository.registrarFotoJpeg(obra.id, "equipamento", it, usarJxl) },
            anexar = { BotaoAnexar(obra.id, usarJxl, repository) { repository.guardarDocumento(obra.id, it) } },
            onAdicionar = { cat, rotulo, marca, modelo, medida, instalacao, referencia, observacao, fornecido ->
                scope.launch {
                    if (alvoEdicao != null) {
                        repository.atualizarEquipamento(alvoEdicao, cat, rotulo, marca, modelo, medida, fornecido, observacao, instalacao, referencia)
                    } else {
                        repository.salvarEquipamento(obra.id, cat, rotulo, marca, modelo, medida, fornecido, observacao, instalacao, referencia)
                    }
                    ToastBus.sucesso(msgEquipSalvo)
                }
            },
            onFechar = {
                novoEquipamento = false
                equipamentoEditando = null
            },
        )
    }

    if (abrirItens) {
        val linhas = itensChecklist.filter { it.excluidoEm == null }
            .map { LinhaGerenciador(it.id, nomeDoItem(it), it.grupo) }
        GerenciarCategoriasSheet(
            categorias = linhas,
            onFechar = { abrirItens = false },
            onAdicionar = { r, g, t -> scope.launch { repository.adicionarItem(r, g, t) } },
            onEditar = { id, r, g ->
                val atual = linhas.firstOrNull { it.id == id }?.rotulo.orEmpty()
                scope.launch { repository.editarItem(id, atual, r, g) }
            },
            onExcluir = { id -> scope.launch { repository.excluirItem(id) } },
            onRestaurarPadroes = { scope.launch { repository.restaurarItensPadrao() } },
            titulo = R.string.itens_gerenciar,
            rotuloNovo = R.string.itens_novo,
            rotuloRestaurar = R.string.itens_restaurar,
            tituloEditar = R.string.itens_editar,
            tituloExcluir = R.string.itens_excluir,
            perguntaExcluir = R.string.itens_confirmar_excluir,
            grupos = listOf(
                "bancada" to stringResource(R.string.itens_bancada),
                "logistica" to stringResource(R.string.itens_logistica),
            ),
            tipos = listOf(
                "simNao" to stringResource(R.string.itens_tipo_simNao),
                "lado" to stringResource(R.string.itens_tipo_lado),
                "nivel" to stringResource(R.string.itens_tipo_nivel),
            ),
        )
    }

    if (abrirCategorias) {
        GerenciarCategoriasSheet(
            categorias = categorias.map { LinhaGerenciador(it.id, it.rotulo, it.grupo) },
            onFechar = { abrirCategorias = false },
            onAdicionar = { r, g, _ -> scope.launch { repository.adicionarCategoria(r, g) } },
            onEditar = { id, r, g -> scope.launch { repository.editarCategoria(id, r, g) } },
            onExcluir = { id -> scope.launch { repository.excluirCategoria(id) } },
            onRestaurarPadroes = { scope.launch { repository.restaurarCategoriasPadrao() } },
        )
    }
}

@Composable
private fun DialogoTexto(titulo: Int, dica: Int, onAdicionar: (String) -> Unit, onFechar: () -> Unit, confirmaDescarte: Boolean = false) {
    var texto by rememberSaveable { mutableStateOf("") }
    var descartar by rememberSaveable { mutableStateOf(false) }
    val fechar = { if (confirmaDescarte && texto.isNotBlank()) descartar = true else onFechar() }
    if (descartar) DialogoDescartar({ descartar = false }, onFechar)
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text(stringResource(titulo)) },
        text = {
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it },
                label = { Text(stringResource(dica)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(enabled = texto.isNotBlank(), onClick = { onAdicionar(texto); onFechar() }) {
                Text(stringResource(R.string.comum_adicionar))
            }
        },
        dismissButton = { TextButton(onClick = fechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}

@Composable
private fun DialogoDescartar(onContinuar: () -> Unit, onDescartar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onContinuar,
        text = { Text(stringResource(R.string.comum_descartar_pergunta)) },
        confirmButton = { Button(onClick = onContinuar) { Text(stringResource(R.string.comum_continuar_editando)) } },
        dismissButton = { TextButton(onClick = onDescartar) { Text(stringResource(R.string.comum_fechar_sem_salvar)) } },
    )
}

/** Vídeo de acesso: gravar agora ou escolher um; em ambos os casos é comprimido. */
@Composable
private fun DialogoVideo(obraId: String, repository: ObraRepository, onFechar: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mutar by rememberSaveable { mutableStateOf(true) }
    var progresso by remember { mutableIntStateOf(-1) }
    var gravando by rememberSaveable { mutableStateOf<String?>(null) }

    fun anexar(uri: Uri, temporario: File? = null) {
        scope.launch {
            progresso = 0
            runCatching { repository.anexarVideoAcessoComprimido(obraId, uri, mutar) { progresso = it } }
                .onSuccess { temporario?.delete() } // se falhar, a gravação original fica guardada
            onFechar()
        }
    }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { anexar(it) } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { _ ->
        val arquivo = gravando?.let(::File)
        gravando = null
        if (arquivo != null && arquivo.length() > 0) {
            anexar(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo), arquivo)
        }
    }
    fun gravarAgora() {
        val pasta = File(context.filesDir, "midia/$obraId").apply { mkdirs() }
        val destino = File(pasta, "bruto_${System.currentTimeMillis()}.mp4")
        gravando = destino.absolutePath
        runCatching { camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destino)) }
    }
    val pedirCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) gravarAgora() }

    AlertDialog(
        onDismissRequest = { if (progresso < 0) onFechar() },
        title = { Text(stringResource(R.string.acesso_videos)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (progresso >= 0) {
                    LinearProgressIndicator(progress = { progresso / 100f }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinhaInterruptor(stringResource(R.string.acesso_mutar_audio), mutar, { mutar = it })
                    Button(
                        onClick = {
                            val ok = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (ok) gravarAgora() else pedirCamera.launch(android.Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null)
                        Text(" ${stringResource(R.string.notas_gravar_video)}")
                    }
                    OutlinedButton(onClick = { escolher.launch("video/*") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                        Text(" ${stringResource(R.string.acesso_escolher_video)}")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            if (progresso < 0) TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) }
        },
    )
}

@Composable
private fun rotuloInstalacao(valor: String, categoriaId: String): String {
    if (valor == "À FACE" && Catalogo.usaRotuloFlush(categoriaId)) {
        return stringResource(R.string.instalacao_opcao3_flush)
    }
    val nomes = stringArrayResource(R.array.instalacao_opcoes)
    return nomes.getOrNull(RegrasObraNova.INSTALACOES.indexOf(valor)) ?: valor
}

@Composable
private fun DialogoEquipamento(
    inicial: String?,
    editando: EquipamentoEntity? = null,
    categorias: List<Pair<String, String>>,
    onFoto: suspend (File) -> Unit,
    anexar: @Composable () -> Unit,
    onAdicionar: (categoriaId: String, rotulo: String, marca: String, modelo: String, medida: String, instalacao: String, referencia: String, observacao: String, fornecido: Boolean) -> Unit,
    onFechar: () -> Unit,
) {
    var escolhida by rememberSaveable(editando?.id) { mutableStateOf(editando?.categoriaId ?: inicial) }
    var fornecido by rememberSaveable(editando?.id) { mutableStateOf(editando?.origem == "fornecido") }
    var marca by rememberSaveable(editando?.id) { mutableStateOf(editando?.marca.orEmpty()) }
    var modelo by rememberSaveable(editando?.id) { mutableStateOf(editando?.modelo.orEmpty()) }
    var nome by rememberSaveable(editando?.id) { mutableStateOf("") }
    var medida by rememberSaveable(editando?.id) { mutableStateOf(editando?.medidaCorteCm.orEmpty()) }
    var instalacao by rememberSaveable(editando?.id) { mutableStateOf(editando?.instalacao.orEmpty()) }
    var referencia by rememberSaveable(editando?.id) { mutableStateOf(editando?.referencia.orEmpty()) }
    var observacao by rememberSaveable(editando?.id) { mutableStateOf(editando?.observacao.orEmpty()) }
    var confirmarEdicao by remember { mutableStateOf(false) }
    // As sugestões só aparecem no campo que a pessoa está a escrever.
    var escrevendo by remember { mutableStateOf("") }
    val categoria = categorias.firstOrNull { it.first == escolhida }
    val catAtual = categoria?.first.orEmpty()
    val instalacoesPermitidas = Catalogo.instalacoesDaCategoria(catAtual)
    val opcoesInstalacao = buildList {
        if (instalacao.isNotEmpty() && instalacao !in instalacoesPermitidas) {
            add(instalacao to rotuloInstalacao(instalacao, catAtual))
        }
        instalacoesPermitidas.forEach { valor ->
            add(valor to rotuloInstalacao(valor, catAtual))
        }
    }
    var procurar by rememberSaveable { mutableStateOf(false) }
    // Lida uma vez ao abrir; escrever só filtra o que já está em memória.
    val contexto = LocalContext.current
    val base by produceState(emptyList<ItemCatalogo>()) {
        value = withContext(Dispatchers.IO) {
            if (BaseEncastres.ler(contexto).isEmpty()) runCatching { BaseEncastres.atualizar(contexto, false) }
            BaseEncastres.ler(contexto)
        }
    }

    fun preencher(item: ItemCatalogo) {
        marca = item.marca
        modelo = item.modelo
        referencia = item.referencia
        medida = item.medida
        instalacao = Catalogo.instalacaoDe(item.tipo)
        observacao = item.info
        Catalogo.CATEGORIA_APP[item.categoria]?.let { id -> if (categorias.any { it.first == id }) escolhida = id }
        escrevendo = ""
    }

    fun concluir() {
        val (id, rotulo) = categoria ?: return
        // Texto livre fora da lista não se perde: vira o modelo.
        onAdicionar(id, rotulo, marca, modelo.ifBlank { nome.removePrefix(marca).trim() }, medida, instalacao, referencia.trim(), observacao, fornecido)
        onFechar()
    }

    if (confirmarEdicao) {
        DuplaConfirmacao(
            pergunta = "${stringResource(R.string.comum_editar)}?",
            onConfirmar = { confirmarEdicao = false; concluir() },
            onFechar = { confirmarEdicao = false },
        )
    }

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(stringResource(if (editando != null) R.string.comum_editar else R.string.equipamentos_novo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoEscolha(
                    stringResource(R.string.equip_tipo),
                    categoria?.first.orEmpty(),
                    categorias,
                    { novaCat ->
                        escolhida = novaCat
                        if (instalacao.isNotEmpty() && instalacao !in Catalogo.instalacoesDaCategoria(novaCat)) {
                            instalacao = ""
                        }
                    },
                    Modifier.fillMaxWidth(),
                    comVazio = false,
                )
                // O que a pessoa escreve em marca e modelo aparece aqui; sem isso, o texto lido.
                CampoEquipamento(
                    nome = Catalogo.nomeCompleto(marca, modelo, medida, referencia, categoria?.first.orEmpty()).ifEmpty { nome },
                    onNomeLido = { nome = it },
                    onReconhecido = { if (marca.isBlank() && modelo.isBlank()) preencher(it) },
                    onFoto = onFoto,
                    onProcurar = { procurar = true },
                )
                OutlinedTextField(value = marca, onValueChange = { marca = it; escrevendo = "marca" }, label = { Text(stringResource(R.string.equipamentos_marca)) }, modifier = Modifier.fillMaxWidth())
                if (escrevendo == "marca") {
                    Sugestoes(Catalogo.marcas(base).filter { it != marca && Catalogo.comecaPor(it, marca) }, { it }) { marca = it; escrevendo = "" }
                }
                OutlinedTextField(value = modelo, onValueChange = { modelo = it; escrevendo = "modelo" }, label = { Text(stringResource(R.string.equipamentos_modelo)) }, modifier = Modifier.fillMaxWidth())
                if (escrevendo == "modelo" && (modelo.isNotBlank() || marca.isNotBlank())) {
                    Sugestoes(Catalogo.filtrar(base, modelo, marca), { it.modelo }, { listOf(it.marca, it.medida).filter(String::isNotEmpty).joinToString(" · ") }, ::preencher)
                }
                OutlinedTextField(value = referencia, onValueChange = { referencia = it; escrevendo = "referencia" }, label = { Text(stringResource(R.string.equipamentos_referencia)) }, modifier = Modifier.fillMaxWidth())
                if (escrevendo == "referencia" && referencia.isNotBlank()) {
                    Sugestoes(Catalogo.filtrar(base, referencia).filter { it.referencia.isNotEmpty() }, { it.referencia }, { it.nome }, ::preencher)
                }
                OutlinedTextField(value = medida, onValueChange = { medida = it }, label = { Text(stringResource(R.string.equipamentos_medida_corte_cm)) }, modifier = Modifier.fillMaxWidth())
                CampoEscolha(
                    stringResource(R.string.campo_instalacao),
                    instalacao,
                    opcoesInstalacao,
                    { instalacao = it },
                    Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = observacao, onValueChange = { observacao = it.take(1000) }, label = { Text(stringResource(R.string.equipamentos_observacao)) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.equipamentos_quem_fornece), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to R.string.equipamentos_fornece_cliente, true to R.string.equipamentos_fornece_nos).forEach { (nos, texto) ->
                        FilterChip(selected = fornecido == nos, onClick = { fornecido = nos }, shape = FormaBotao, label = { Text(stringResource(texto)) })
                    }
                }
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            anexar()
            Button(
                shape = FormaBotao,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                enabled = categoria != null && (nome.isNotBlank() || marca.isNotBlank() || modelo.isNotBlank()),
                onClick = { if (editando != null) confirmarEdicao = true else concluir() },
            ) { Text(stringResource(if (editando != null) R.string.comum_confirmar else R.string.comum_adicionar)) }
            }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
    if (procurar) JanelaCatalogo(base, categorias, { preencher(it); procurar = false }, { procurar = false })
}

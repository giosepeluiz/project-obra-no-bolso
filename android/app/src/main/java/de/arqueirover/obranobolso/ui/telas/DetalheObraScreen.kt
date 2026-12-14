package de.arqueirover.obranobolso.ui.telas

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Signpost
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.ItensObra
import de.arqueirover.obranobolso.dados.ObraEntity
import de.arqueirover.obranobolso.nucleo.Compartilhar
import de.arqueirover.obranobolso.nucleo.Midia
import de.arqueirover.obranobolso.nucleo.ObraRepository
import de.arqueirover.obranobolso.nucleo.RegrasObraNova
import androidx.compose.ui.res.stringArrayResource
import de.arqueirover.obranobolso.nucleo.RegrasLocal
import de.arqueirover.obranobolso.ui.comum.AcaoCentral
import de.arqueirover.obranobolso.ui.comum.BarraInferior
import de.arqueirover.obranobolso.ui.comum.BotaoWhatsApp
import de.arqueirover.obranobolso.ui.comum.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.comum.ItemBarra
import de.arqueirover.obranobolso.ui.comum.LinhaInterruptor
import de.arqueirover.obranobolso.ui.comum.Vazio
import de.arqueirover.obranobolso.ui.comum.dataLegivel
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
) {
    val scope = rememberCoroutineScope()

    val obras by db.obraDao().observarAtivas().collectAsState(initial = emptyList())
    val obra = obras.firstOrNull { it.id == obraId }
    val fotos by db.obraDao().observarFotos(obraId).collectAsState(initial = emptyList())
    val videos by db.obraDao().observarVideos(obraId).collectAsState(initial = emptyList())
    val notas by db.obraDao().observarNotas(obraId).collectAsState(initial = emptyList())
    val equipamentos by db.obraDao().observarEquipamentos(obraId).collectAsState(initial = emptyList())
    val categorias by db.categoriaDao().observarAtivas().collectAsState(initial = emptyList())
    val itensChecklist by db.itemChecklistDao().observarTodos().collectAsState(initial = emptyList())
    val apartamentos by db.obraDao().observarApartamentos(obraId).collectAsState(initial = emptyList())

    var secao by rememberSaveable(obraId) { mutableStateOf("fotos") }
    var menuTopo by remember { mutableStateOf(false) }
    var menuAdicionar by remember { mutableStateOf(false) }
    var excluirObra by remember { mutableStateOf(false) }
    var abrirItens by remember { mutableStateOf(false) }
    var abrirCategorias by remember { mutableStateOf(false) }
    var textoNovo by rememberSaveable { mutableStateOf<String?>(null) } // "obra" | "acesso"
    var desenhar by rememberSaveable { mutableStateOf(false) }
    var novoEquipamento by rememberSaveable { mutableStateOf(false) }
    var novoVideo by rememberSaveable { mutableStateOf(false) }
    var novoApartamento by rememberSaveable { mutableStateOf(false) }
    var gravar by remember { mutableStateOf<String?>(null) }

    BackHandler { if (secao in listOf("bancada", "conferencia", "predio")) secao = "fotos" else onVoltar() }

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
        onExcluir = { lista -> scope.launch { lista.forEach { repository.moverFotoParaLixeira(it, obra.nome) } } },
        onLegenda = { foto, legenda -> scope.launch { repository.atualizarLegenda(foto.id, legenda) } },
    )
    val onResponder: (String, de.arqueirover.obranobolso.dados.Resposta) -> Unit =
        { id, r -> scope.launch { repository.responderItem(obra.id, id, r) } }

    fun destino(id: String, icone: androidx.compose.ui.graphics.vector.ImageVector, rotulo: String) =
        ItemBarra(icone, rotulo, secao == id) { secao = id }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(obra.nome, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.comum_voltar))
                    }
                },
                actions = {
                    IconButton(onClick = { secao = "bancada" }) {
                        Icon(
                            Icons.Rounded.Checklist,
                            contentDescription = stringResource(R.string.aba_itens),
                            tint = if (secao == "bancada") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box {
                        IconButton(onClick = { menuTopo = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.comum_mais))
                        }
                        DropdownMenu(expanded = menuTopo, onDismissRequest = { menuTopo = false }) {
                            Opcao(Icons.Rounded.FactCheck, R.string.aba_conferencia) { menuTopo = false; secao = "conferencia" }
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
                                                concluidaEm = RegrasLocal.agoraIsoUtc(),
                                                atualizadoEm = RegrasLocal.agoraIsoUtc(),
                                            )
                                        )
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
                "fotos" -> AcaoCentral(Icons.Rounded.CameraAlt, stringResource(R.string.camera_fotografar)) { onAbrirCamera("obra") }
                "equipamentos" -> AcaoCentral(Icons.Rounded.Add, stringResource(R.string.equipamentos_novo)) { novoEquipamento = true }
                "predio" -> AcaoCentral(Icons.Rounded.Add, stringResource(R.string.predio_apartamento_placeholder)) { novoApartamento = true }
                else -> null // Notas e Acesso usam o botão flutuante com o nome.
            }
            BarraInferior(
                itens = listOf(
                    destino("fotos", Icons.Rounded.PhotoLibrary, stringResource(R.string.aba_fotos)),
                    destino("acesso", Icons.Rounded.Signpost, stringResource(R.string.aba_acesso_curto)),
                    destino("notas", Icons.Rounded.Notes, stringResource(R.string.aba_notas)),
                    destino("equipamentos", Icons.Rounded.Kitchen, stringResource(R.string.aba_equipamentos_curto)),
                ),
                central = central,
            )
        },
        floatingActionButton = {
            if (secao != "notas" && secao != "acesso") return@Scaffold
            Box {
                ExtendedFloatingActionButton(
                    onClick = { menuAdicionar = true },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(if (secao == "notas") R.string.notas_adicionar_curto else R.string.acesso_informacao)) },
                )
                DropdownMenu(expanded = menuAdicionar, onDismissRequest = { menuAdicionar = false }) {
                    if (secao == "notas") {
                        Opcao(Icons.Rounded.NoteAlt, R.string.notas_tipo_texto) { menuAdicionar = false; textoNovo = "obra" }
                        Opcao(Icons.Rounded.Draw, R.string.aba_desenho) { menuAdicionar = false; desenhar = true }
                        Opcao(Icons.Rounded.Mic, R.string.notas_gravacao_audio) { menuAdicionar = false; gravar = "audio" }
                        Opcao(Icons.Rounded.Videocam, R.string.notas_gravacao_video) { menuAdicionar = false; gravar = "video" }
                        Opcao(Icons.Rounded.PhotoCamera, R.string.notas_tipo_foto) { menuAdicionar = false; onAbrirCamera("nota") }
                    } else {
                        Opcao(Icons.Rounded.NoteAlt, R.string.acesso_nota) { menuAdicionar = false; textoNovo = "acesso" }
                        Opcao(Icons.Rounded.PhotoCamera, R.string.notas_tipo_foto) { menuAdicionar = false; onAbrirCamera("acesso_obra") }
                        Opcao(Icons.Rounded.Videocam, R.string.notas_gravacao_video) { menuAdicionar = false; novoVideo = true }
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
            when (secao) {
                "fotos" -> {
                    ListaDocumentos(obra.id)
                    val daObra = fotos.filter { it.contexto != "acesso_obra" && it.contexto != "nota" }
                    if (daObra.isEmpty()) {
                        Vazio(Icons.Rounded.PhotoLibrary, stringResource(R.string.fotos_vazio))
                    } else {
                        Galeria(daObra, nomes, galeria)
                    }
                }

                "acesso" -> {
                    CartaoLocalizacao(
                        obra = obra,
                        onGps = { lat, lon -> scope.launch { repository.atualizarLocalizacaoGps(obra, lat, lon) } },
                        onLink = { scope.launch { repository.atualizarLocalizacao(obra, it) } },
                    )
                    val doAcesso = notas.filter { it.origem == "acesso_obra" }
                    val fotosAcesso = fotos.filter { it.contexto == "acesso_obra" }
                    if (doAcesso.isNotEmpty() || fotosAcesso.isNotEmpty()) NotasAba(doAcesso, fotosAcesso, nomes, galeria)
                    videos.forEach { v ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "${dataLegivel(v.criadoEm)} · ${v.bytes / 1024} KB" +
                                        if (v.audioMutado) " · ${stringResource(R.string.acesso_sem_audio)}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                )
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
                    )
                }

                "notas" -> NotasAba(notas, fotos.filter { it.contexto == "nota" }, nomes, galeria)

                "equipamentos" -> {
                    ListaDocumentos(obra.id)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = { abrirCategorias = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.equipamentos_gerenciar_categorias))
                        }
                    }
                    if (equipamentos.isEmpty()) Vazio(Icons.Rounded.Kitchen, stringResource(R.string.equipamentos_vazio))
                    equipamentos.forEach { eq ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(eq.rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("${eq.marca} ${eq.modelo}".trim(), fontWeight = FontWeight.SemiBold)
                                if (eq.medidaCorteCm.isNotBlank()) Text("${eq.medidaCorteCm} cm")
                                if (eq.instalacao.isNotEmpty()) {
                                    val nomes = stringArrayResource(R.array.instalacao_opcoes)
                                    Text(nomes.getOrNull(RegrasObraNova.INSTALACOES.indexOf(eq.instalacao)) ?: eq.instalacao)
                                }
                                Text(dataLegivel(eq.criadoEm), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                "bancada" -> ItensObraAba(
                    itens = ItensObra(obra.itensJson),
                    lista = itensChecklist,
                    onResponder = onResponder,
                    onGerenciar = { abrirItens = true },
                    tomada = equipamentos.firstOrNull { it.categoriaId == "tomada-bancada" },
                    fotos = fotos.filter { it.contexto == "equipamento" },
                    onModelo = { eq, modelo -> scope.launch { repository.atualizarModeloEquipamento(eq.id, modelo) } },
                    onFotografar = { onAbrirCamera("equipamento") },
                )

                "conferencia" -> Conferencia(obra) { novo -> scope.launch { db.obraDao().salvar(novo) } }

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
                scope.launch { repository.salvarNotaMidia(obra.id, tipo, "", arquivo) }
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
            onAdicionar = { scope.launch { repository.adicionarNota(obra.id, "nota", it, onde == "acesso") } },
            onFechar = { textoNovo = null },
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
        Dialog(onDismissRequest = { desenhar = false }) {
            Card {
                Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                    CanvasDesenhoAndroid(
                        onSalvar = { titulo, bytes, quad ->
                            scope.launch { repository.salvarNotaDesenho(obra.id, titulo, bytes, quad) }
                            desenhar = false
                        }
                    )
                    TextButton(onClick = { desenhar = false }) { Text(stringResource(R.string.comum_cancelar)) }
                }
            }
        }
    }

    if (novoVideo) DialogoVideo(obra.id, repository) { novoVideo = false }

    if (novoEquipamento) {
        DialogoEquipamento(
            categorias = categorias.map { it.id to it.rotulo },
            onFoto = { repository.registrarFotoJpeg(obra.id, "equipamento", it, usarJxl) },
            onDocumento = { repository.guardarDocumento(obra.id, it) },
            onAdicionar = { cat, rotulo, marca, modelo, medida, instalacao ->
                scope.launch { repository.salvarEquipamento(obra.id, cat, rotulo, marca, modelo, medida, false, "", instalacao) }
            },
            onFechar = { novoEquipamento = false },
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

/** Conferência antes de sair: um interruptor por ponto. */
@Composable
private fun Conferencia(obra: ObraEntity, onSalvar: (ObraEntity) -> Unit) {
    Text(stringResource(R.string.conferencia_titulo), style = MaterialTheme.typography.titleMedium)
    val pontos: List<Triple<Int, String?, ObraEntity.(String) -> ObraEntity>> = listOf(
        Triple(R.string.conferencia_regua, obra.conferenciaRegua) { v -> copy(conferenciaRegua = v) },
        Triple(R.string.conferencia_centros, obra.conferenciaCentros) { v -> copy(conferenciaCentros = v) },
        Triple(R.string.conferencia_rt_forra, obra.conferenciaRtForra) { v -> copy(conferenciaRtForra = v) },
        Triple(R.string.conferencia_equipamentos, obra.conferenciaEquipamentos) { v -> copy(conferenciaEquipamentos = v) },
        Triple(R.string.conferencia_acesso, obra.conferenciaAcesso) { v -> copy(conferenciaAcesso = v) },
        Triple(R.string.conferencia_solicitar, obra.conferenciaSolicitar) { v -> copy(conferenciaSolicitar = v) },
    )
    pontos.forEach { (nome, valor, aplicar) ->
        LinhaInterruptor(
            rotulo = stringResource(nome),
            ligado = valor == "sim",
            apoio = if (valor == "na") stringResource(R.string.conferencia_na) else null,
            onMudar = { onSalvar(obra.aplicar(if (it) "sim" else "falta").copy(atualizadoEm = RegrasLocal.agoraIsoUtc())) },
        )
    }
}

@Composable
private fun DialogoTexto(titulo: Int, dica: Int, onAdicionar: (String) -> Unit, onFechar: () -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onFechar,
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
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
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
private fun DialogoEquipamento(
    categorias: List<Pair<String, String>>,
    onFoto: suspend (File) -> Unit,
    onDocumento: suspend (android.net.Uri) -> Unit,
    onAdicionar: (categoriaId: String, rotulo: String, marca: String, modelo: String, medida: String, instalacao: String) -> Unit,
    onFechar: () -> Unit,
) {
    var escolhida by rememberSaveable { mutableStateOf<String?>(null) }
    var marca by rememberSaveable { mutableStateOf("") }
    var modelo by rememberSaveable { mutableStateOf("") }
    var nome by rememberSaveable { mutableStateOf("") }
    var medida by rememberSaveable { mutableStateOf("") }
    var instalacao by rememberSaveable { mutableStateOf("") }
    val categoria = categorias.firstOrNull { it.first == escolhida } ?: categorias.firstOrNull()

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(stringResource(R.string.equipamentos_novo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoEscolha(
                    stringResource(R.string.equip_tipo),
                    categoria?.first.orEmpty(),
                    categorias,
                    { escolhida = it },
                    Modifier.fillMaxWidth(),
                    comVazio = false,
                )
                // O que a pessoa escreve em marca e modelo aparece aqui; sem isso, o texto lido.
                CampoEquipamento(
                    nome = "$marca $modelo".trim().ifEmpty { nome },
                    onNomeLido = { nome = it },
                    onReconhecido = {
                        if (marca.isBlank()) marca = it.marca
                        if (modelo.isBlank()) modelo = it.modelo
                    },
                    onFoto = onFoto,
                    onDocumento = onDocumento,
                )
                OutlinedTextField(value = marca, onValueChange = { marca = it }, label = { Text(stringResource(R.string.equipamentos_marca)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = modelo, onValueChange = { modelo = it }, label = { Text(stringResource(R.string.equipamentos_modelo)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = medida, onValueChange = { medida = it }, label = { Text(stringResource(R.string.equipamentos_medida_corte_cm)) }, modifier = Modifier.fillMaxWidth())
                CampoEscolha(
                    stringResource(R.string.campo_instalacao),
                    instalacao,
                    RegrasObraNova.INSTALACOES.zip(stringArrayResource(R.array.instalacao_opcoes).toList()),
                    { instalacao = it },
                    Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = categoria != null && (nome.isNotBlank() || marca.isNotBlank() || modelo.isNotBlank()),
                onClick = {
                    val (id, rotulo) = categoria ?: return@Button
                    // Texto livre fora da lista não se perde: vira o modelo.
                    onAdicionar(id, rotulo, marca, modelo.ifBlank { nome.removePrefix(marca).trim() }, medida, instalacao)
                    onFechar()
                },
            ) { Text(stringResource(R.string.comum_adicionar)) }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}

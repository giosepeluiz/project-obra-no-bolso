package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.MenuSuspenso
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
import de.arqueirover.obranobolso.core.TextoRico
import androidx.compose.ui.semantics.clearAndSetSemantics
import de.arqueirover.obranobolso.core.Catalogo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import de.arqueirover.obranobolso.core.EquipamentoNoApartamento
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.core.RegrasPredio
import de.arqueirover.obranobolso.ui.common.AcaoCentral
import de.arqueirover.obranobolso.ui.common.BandejaInferior
import de.arqueirover.obranobolso.ui.common.BotaoFlutuante
import de.arqueirover.obranobolso.ui.common.CamadaMenuRadial
import de.arqueirover.obranobolso.ui.common.rememberCamadaRadial
import de.arqueirover.obranobolso.ui.common.desfocadoPor
import de.arqueirover.obranobolso.core.Bandeja
import de.arqueirover.obranobolso.ui.common.BotaoWhatsApp
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.ItemBandeja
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

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DetalheObraScreen(
    obraId: String,
    db: AppDatabase,
    repository: ObraRepository,
    onVoltar: () -> Unit,
    /** Lista de obras (de um apartamento, voltar leva ao prédio). */
    onInicio: () -> Unit = onVoltar,
    onAbrirObra: (String) -> Unit = {},
    onEditarObra: (ObraEntity) -> Unit = {},
    onAbrirCamera: (contextoFoto: String, equipamentoId: String?) -> Unit,
    /** Câmera para um apartamento, a partir da galeria do prédio. */
    onAbrirCameraDe: (obraId: String) -> Unit = {},
    usarJxl: Boolean,
    visaoGaleria: String,
    onVisaoGaleria: (String) -> Unit,
    driveLigado: Boolean = false,
    obrasEnviando: Set<String> = emptySet(),
    obrasComPendencia: Set<String> = emptySet(),
    bandeja: String = "",
    ordemApartamentos: String = RegrasPredio.CRESCENTE,
    onOrdemApartamentos: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val appCtx = LocalContext.current.applicationContext

    val obras by db.obraDao().observarAtivas().collectAsState(initial = emptyList())
    val obra = obras.firstOrNull { it.id == obraId }
    val fotos by db.obraDao().observarFotos(obraId).collectAsState(initial = emptyList())
    val videos by db.obraDao().observarVideos(obraId).collectAsState(initial = emptyList())
    val notas by db.obraDao().observarNotas(obraId).collectAsState(initial = emptyList())
    val equipamentos by db.obraDao().observarEquipamentos(obraId).collectAsState(initial = emptyList())
    val documentos by remember(obraId) { db.documentoDao().observar(obraId) }.collectAsState(initial = emptyList())
    val categorias by db.categoriaDao().observarAtivas().collectAsState(initial = emptyList())
    val itensChecklist by db.itemChecklistDao().observarTodos().collectAsState(initial = emptyList())
    // Prédio e apartamentos: no apartamento mostra-se o que vale (o próprio por cima do que vem do prédio),
    // mas quem se grava é sempre `obra`, só com o que é dele.
    val medicoes by remember(obraId) { db.obraDao().observarPrimeiraMedicao(obraId) }.collectAsState(initial = emptyList())
    val apartamentos = remember(obras, obraId, ordemApartamentos, medicoes) {
        RegrasPredio.ordenar(RegrasPredio.apartamentosDe(obras, obraId), ordemApartamentos, medicoes.associate { it.obraId to it.em })
    }
    val predio = RegrasPredio.predioDe(obra, obras)
    val predioId = predio?.id.orEmpty()
    val equipDoPredio by remember(predioId) { db.obraDao().observarEquipamentos(predioId) }.collectAsState(initial = emptyList())
    val fotosDoPredio by remember(predioId) { db.obraDao().observarFotos(predioId) }.collectAsState(initial = emptyList())
    val notasDoPredio by remember(predioId) { db.obraDao().observarNotas(predioId) }.collectAsState(initial = emptyList())
    val docsDoPredio by remember(predioId) { db.documentoDao().observar(predioId) }.collectAsState(initial = emptyList())
    val equipDosApartamentos by remember(obraId) { db.obraDao().observarEquipamentosDosApartamentos(obraId) }.collectAsState(initial = emptyList())
    val fotosDosApartamentos by remember(obraId) { db.obraDao().observarFotosDosApartamentos(obraId) }.collectAsState(initial = emptyList())
    val videosDosApartamentos by remember(obraId) { db.obraDao().observarVideosDosApartamentos(obraId) }.collectAsState(initial = emptyList())
    // Galeria do prédio: "todos", "predio" (só as dele) ou o id de um apartamento.
    var aptoGaleria by rememberSaveable(obraId) { mutableStateOf("todos") }
    val aptoEscolhido = apartamentos.firstOrNull { it.id == aptoGaleria }
    val equipEfetivos = if (obra != null && predio != null) RegrasPredio.equipamentosDoApartamento(obra, equipamentos, equipDoPredio) else equipamentos

    var secaoEscolhida by rememberSaveable(obraId) { mutableStateOf<String?>(null) }
    // Um prédio abre nos apartamentos; as outras obras, na conferência.
    val secao = secaoEscolhida ?: if (obra?.tipo == "predio") "predio" else "conferencia"
    val historicoSecoes = remember(obraId) { mutableStateListOf<String>() }
    var filtroGaleria by rememberSaveable(obraId) { mutableStateOf("todas") }
    fun irParaSecao(nova: String) {
        if (nova != secao) {
            if (historicoSecoes.lastOrNull() != secao) historicoSecoes.add(secao)
            secaoEscolhida = nova
        }
    }
    fun voltarSecao() {
        if (historicoSecoes.isNotEmpty()) {
            secaoEscolhida = historicoSecoes.removeAt(historicoSecoes.lastIndex)
        } else {
            onVoltar()
        }
    }
    var menuTopo by remember { mutableStateOf(false) }
    var menuAdicionar by remember { mutableStateOf(false) }
    var excluirObra by remember { mutableStateOf(false) }
    var abrirItens by remember { mutableStateOf(false) }
    var abrirCategorias by remember { mutableStateOf(false) }
    var textoNovo by rememberSaveable { mutableStateOf<String?>(null) } // "obra" | "acesso"
    var desenhar by rememberSaveable { mutableStateOf(false) }
    var editandoNota by rememberSaveable { mutableStateOf<String?>(null) }
    var enviarObra by rememberSaveable { mutableStateOf(false) }
    var novoEquipamento by rememberSaveable { mutableStateOf(false) }
    // Só o id fica guardado (sobrevive à câmara e ao digitalizador, que podem recriar a tela);
    // sem isto, voltar da câmara abria o formulário como equipamento novo e duplicava.
    var equipamentoEditandoId by rememberSaveable { mutableStateOf<String?>(null) }
    val equipamentoEditando = equipamentoEditandoId?.let { id -> equipamentos.firstOrNull { it.id == id } }
    var tipoInicial by rememberSaveable { mutableStateOf<String?>(null) }
    val maisUsadas by db.obraDao().observarCategoriasMaisUsadas().collectAsState(initial = emptyList())
    var novoVideo by rememberSaveable { mutableStateOf(false) }
    var novoApartamento by rememberSaveable { mutableStateOf(false) }
    var gravar by remember { mutableStateOf<String?>(null) }
    var acaoDesenho by remember { mutableStateOf<String?>(null) }
    var acaoProjeto by remember { mutableStateOf<String?>(null) }
    val msgNotaSalva = stringResource(R.string.notas_salva_notificacao)
    val msgNotaExcluida = stringResource(R.string.toast_nota_excluida)
    val msgNotaAtualizada = stringResource(R.string.toast_nota_salva)
    val msgFotoExcluida = stringResource(R.string.toast_foto_excluida)
    val msgObraConcluida = stringResource(R.string.toast_obra_concluida)
    val msgObraLixeira = stringResource(R.string.toast_obra_lixeira)
    val msgEquipSalvo = stringResource(R.string.toast_equipamento_salvo)
    val msgEquipExcluido = stringResource(R.string.toast_equipamento_excluido)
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

    BackHandler { voltarSecao() }

    if (obra == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.comum_carregando))
        }
        return
    }

    val efetiva = remember(obra, predio) { predio?.let { RegrasPredio.obraEfetiva(obra, it) } ?: obra }
    val nomeCompleto = predio?.let { "${it.nome} ${obra.nome}" } ?: obra.nome
    val itensProprios = remember(obra, predio) { if (predio == null) emptySet() else ItensObra(obra.itensJson).respondidos().toSet() }

    if (enviarObra) {
        TelaEnviarObra(db, obra, efetiva, equipEfetivos, apartamentos) { enviarObra = false }
        return
    }
    if (novoEquipamento) {
        val alvoEdicao = equipamentoEditando
        // Voltando da câmara a lista ainda está a carregar: esperar, para não abrir como equipamento novo.
        if (equipamentoEditandoId != null && alvoEdicao == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.comum_carregando))
            }
            return
        }
        val categoriasForm = if (tipoInicial == "tomada-bancada" && categorias.none { it.id == "tomada-bancada" }) {
            categorias.map { it.id to it.rotulo } + ("tomada-bancada" to stringResource(R.string.itens_f_tomada_bancada))
        } else {
            categorias.map { it.id to it.rotulo }
        }
        TelaFormularioEquipamento(
            obraId = obra.id,
            inicial = tipoInicial,
            editando = alvoEdicao,
            categorias = categoriasForm,
            fotosObra = fotos,
            notasObra = notas,
            usarJxl = usarJxl,
            repository = repository,
            onVoltar = {
                novoEquipamento = false
                equipamentoEditandoId = null
            },
            onIrInicio = {
                novoEquipamento = false
                equipamentoEditandoId = null
                onInicio()
            },
            onAbrirCameraEquipamento = { eqId -> onAbrirCamera("equipamento", eqId) },
            onExcluir = {
                alvoEdicao?.let { alvo ->
                    scope.launch {
                        repository.excluirEquipamento(alvo)
                        novoEquipamento = false
                        equipamentoEditandoId = null
                        ToastBus.sucesso(msgEquipExcluido)
                    }
                }
            },
            onAbrirGaleriaFiltrada = { catId ->
                filtroGaleria = "eq:$catId"
                novoEquipamento = false
                equipamentoEditandoId = null
                irParaSecao("fotos")
            },
            onConfirmar = { cat, rotulo, marca, modelo, medida, instalacao, referencia, observacao, fornecido, notaIdExistente, textoNota, fotoIds, docIds ->
                scope.launch {
                    val notaIdFinal = if (textoNota.isNotBlank()) {
                        val notaAtual = notaIdExistente?.let { nid -> notas.firstOrNull { it.id == nid } }
                        if (notaAtual != null) {
                            if (TextoRico.semFormato(notaAtual.texto).trim() != textoNota.trim()) {
                                repository.editarNota(notaAtual.id, textoNota)
                            }
                            notaAtual.id
                        } else {
                            repository.adicionarNota(obra.id, "nota", textoNota, false)
                        }
                    } else {
                        notaIdExistente
                    }
                    if (alvoEdicao != null) {
                        repository.atualizarEquipamento(
                            existente = alvoEdicao,
                            categoriaId = cat,
                            rotulo = rotulo,
                            marca = marca,
                            modelo = modelo,
                            medidaCorte = medida,
                            fornecido = fornecido,
                            observacao = observacao,
                            instalacao = instalacao,
                            referencia = referencia,
                            notaId = notaIdFinal,
                        )
                    } else {
                        repository.salvarEquipamento(
                            obraId = obra.id,
                            categoriaId = cat,
                            rotulo = rotulo,
                            marca = marca,
                            modelo = modelo,
                            medidaCorte = medida,
                            fornecido = fornecido,
                            observacao = observacao,
                            instalacao = instalacao,
                            referencia = referencia,
                            notaId = notaIdFinal,
                            fotoIds = fotoIds,
                            docIds = docIds,
                        )
                    }
                    novoEquipamento = false
                    equipamentoEditandoId = null
                    ToastBus.sucesso(msgEquipSalvo)
                }
            },
        )
        return
    }

    val nomes = remember(fotos, fotosDosApartamentos, apartamentos, nomeCompleto, efetiva.cliente) {
        val porObra = fotosDosApartamentos.groupBy { it.obraId }
        apartamentos.fold(Midia.nomes(fotos, nomeCompleto, efetiva.cliente)) { mapa, a ->
            mapa + Midia.nomes(porObra[a.id].orEmpty(), "${obra.nome} ${a.nome}", a.cliente.ifBlank { obra.cliente })
        }
    }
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


    val criadaNoPc = obra.origem == "pc" || (obra.origem.isBlank() && obra.estado == "preparada")

    // Ação principal de cada seção, no botão flutuante do canto.
    val central = when (secao) {
        "fotos" -> AcaoCentral(
            icone = Icones.Camera,
            rotulo = stringResource(R.string.camera_fotografar),
            comMais = true,
        // Com um apartamento escolhido na galeria do prédio, a foto vai para ele.
        ) { aptoEscolhido?.let { onAbrirCameraDe(it.id) } ?: onAbrirCamera("obra", null) }
        "desenho_tecnico" -> AcaoCentral(
            icone = Icones.Clipe,
            rotulo = stringResource(R.string.anexo_anexar),
            comMais = true,
            menuBalao = listOf(
                OpcaoBalao(Icones.Galeria, stringResource(R.string.desenho_tecnico_enviar_fotos)) { acaoDesenho = "enviar" },
                OpcaoBalao(Icones.Camera, stringResource(R.string.desenho_tecnico_digitalizar_camera)) { acaoDesenho = "digitalizar" },
            ),
        )
        "projeto" -> AcaoCentral(
            icone = Icones.Digitalizar,
            rotulo = stringResource(R.string.projeto_obra_digitalizar),
            comMais = true,
        ) { acaoProjeto = "digitalizar" }
        "acesso" -> AcaoCentral(
            icone = Icones.Porta,
            rotulo = stringResource(R.string.acesso_informacao),
            comMais = true,
            menuBalao = listOf(
                OpcaoBalao(Icones.Nota, stringResource(R.string.acesso_nota)) { textoNovo = "acesso" },
                OpcaoBalao(Icones.Camera, stringResource(R.string.notas_tipo_foto)) { onAbrirCamera("acesso_obra", null) },
                OpcaoBalao(Icones.Video, stringResource(R.string.notas_gravacao_video)) { novoVideo = true },
            ),
        )
        "notas", "bancada" -> AcaoCentral(
            icone = Icones.Notas,
            rotulo = stringResource(R.string.notas_adicionar_curto),
            comMais = true,
            menuBalao = listOf(
                OpcaoBalao(Icones.Nota, stringResource(R.string.notas_tipo_texto)) { textoNovo = "obra" },
                OpcaoBalao(Icones.Desenho, stringResource(R.string.aba_desenho)) { desenhar = true },
                OpcaoBalao(Icones.Mic, stringResource(R.string.notas_gravacao_audio)) { gravar = "audio" },
                OpcaoBalao(Icones.Video, stringResource(R.string.notas_gravacao_video)) { gravar = "video" },
                OpcaoBalao(Icones.Camera, stringResource(R.string.notas_tipo_foto)) { onAbrirCamera("nota", null) },
            ),
        )
        "equipamentos" -> AcaoCentral(
            icone = Icones.BancadaEquip,
            rotulo = stringResource(R.string.equipamentos_novo),
            comMais = true,
        ) {
            tipoInicial = null
            equipamentoEditandoId = null
            novoEquipamento = true
        }
        "predio" -> AcaoCentral(
            icone = Icones.Predio,
            rotulo = stringResource(R.string.predio_adicionar),
            comMais = true,
        ) { novoApartamento = true }
        else -> null
    }
    val camadaRadial = rememberCamadaRadial()
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.desfocadoPor(camadaRadial)
                .then(if (desenhar || textoNovo != null || editandoNota != null) Modifier.clearAndSetSemantics { } else Modifier),
            topBar = {
                TopAppBar(
                    // Título limpo: o nome da obra com a largura toda. Origem (PC ou celular) e estado do
                    // Drive ficam numa linha pequena embaixo, em vez de ícones soltos ao lado do nome.
                    title = {
                        Column {
                            Text(
                                obra.nome,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = if (criadaNoPc) Icones.Monitor else Icones.Celular,
                                    contentDescription = stringResource(if (criadaNoPc) R.string.obra_origem_pc else R.string.obra_origem_android),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                predio?.let {
                                    Text(
                                        it.nome,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }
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
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = ::voltarSecao) {
                            Icon(Icones.Esq, contentDescription = stringResource(R.string.comum_voltar))
                        }
                    },
                    // Início sempre à vista; o resto fica no menu ⋮.
                    actions = {
                        IconButton(onClick = onInicio) {
                            Icon(Icones.Casa, contentDescription = stringResource(R.string.comum_inicio))
                        }
                        Box {
                            IconButton(onClick = { menuTopo = true }) {
                                Icon(Icones.Pontos, contentDescription = stringResource(R.string.comum_mais))
                            }
                            MenuSuspenso(expanded = menuTopo, onDismissRequest = { menuTopo = false }) {
                                Opcao(Icones.Prancheta, R.string.aba_conferencia) { menuTopo = false; irParaSecao("conferencia") }
                                Opcao(Icones.Lapis, R.string.lista_editar_obra) { menuTopo = false; onEditarObra(obra) }
                                Opcao(Icones.Mandar, R.string.envio_titulo) { menuTopo = false; enviarObra = true }
                                predio?.let { p ->
                                    Opcao(Icones.Predio, R.string.predio_voltar_predio) { menuTopo = false; onAbrirObra(p.id) }
                                }
                                if (obra.tipo == "predio") {
                                    Opcao(Icones.Predio, R.string.aba_predio) { menuTopo = false; irParaSecao("predio") }
                                }
                                if (obra.estado != "concluida") {
                                    Opcao(Icones.CertoCirc, R.string.retificacao_concluir) {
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
                                Opcao(Icones.Lixo, R.string.retificacao_mover_lixeira) { menuTopo = false; excluirObra = true }
                            }
                        }
                    },
                )
            },
            floatingActionButton = { central?.let { BotaoFlutuante(it, camadaRadial) } },
            bottomBar = {
                // Bandeja: seções na ordem que a pessoa escolheu (Ajustes → Personalizar).
                val conf = Bandeja.ler(bandeja)
                val todos = mapOf(
                    "fotos" to ItemBandeja("fotos", Icones.Galeria, stringResource(R.string.bandeja_fotos), secao == "fotos") { filtroGaleria = "todas"; irParaSecao("fotos") },
                    "equipamentos" to ItemBandeja("equipamentos", Icones.BancadaEquip, stringResource(R.string.aba_equipamentos_curto), secao == "equipamentos") { irParaSecao("equipamentos") },
                    "bancada" to ItemBandeja("bancada", Icones.Bancada, stringResource(R.string.bandeja_checklist), secao == "bancada") { irParaSecao("bancada") },
                    "notas" to ItemBandeja("notas", Icones.Notas, stringResource(R.string.aba_notas), secao == "notas") { irParaSecao("notas") },
                    "acesso" to ItemBandeja("acesso", Icones.Porta, stringResource(R.string.bandeja_acesso), secao == "acesso") { irParaSecao("acesso") },
                    "desenho_tecnico" to ItemBandeja("desenho_tecnico", Icones.Esquadro, stringResource(R.string.bandeja_desenho), secao == "desenho_tecnico") { irParaSecao("desenho_tecnico") },
                    "projeto" to ItemBandeja("projeto", Icones.Planta, stringResource(R.string.bandeja_projeto), secao == "projeto") { irParaSecao("projeto") },
                    "conferencia" to ItemBandeja("conferencia", Icones.Prancheta, stringResource(R.string.aba_conferencia), secao == "conferencia") { irParaSecao("conferencia") },
                    "predio" to ItemBandeja("predio", Icones.Predio, stringResource(R.string.aba_predio), secao == "predio") { irParaSecao("predio") },
                )
                BandejaInferior(
                    // Num prédio, os apartamentos vêm sempre primeiro, mesmo se a pessoa escondeu a seção.
                    itens = ((if (obra.tipo == "predio") listOf("predio") else emptyList()) + conf.itens.filter { it != "predio" }).mapNotNull { todos[it] },
                    umaLinha = conf.umaLinha,
                    chaveEstado = "bandeja-obra",
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    // Embaixo sobra espaço para o botão flutuante não tapar o último item.
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp)
                    .entrada(secao),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (secao) {
                    "fotos" -> {
                        // Documentos da obra; os de um equipamento apagado voltam a aparecer aqui.
                        val idsEquip = equipamentos.map { it.id }.toSet()
                        val doPredio = apartamentos.isNotEmpty()
                        val todos = doPredio && aptoEscolhido == null && aptoGaleria != "predio"
                        fun daGaleria(lista: List<de.arqueirover.obranobolso.data.FotoEntity>) =
                            lista.filter { it.contexto != "nota" && it.contexto != "desenho_tecnico" }
                        val seletorApto: (@Composable (Modifier) -> Unit)? = if (!doPredio) null else { m ->
                            val porApto = daGaleria(fotosDosApartamentos).groupingBy { it.obraId }.eachCount()
                            val opcoes = listOf(
                                "todos" to stringResource(R.string.predio_galeria_todos),
                                "predio" to "${stringResource(R.string.predio_galeria_so_predio)} (${daGaleria(fotos).size})",
                            ) + apartamentos.map { it.id to "${it.nome} (${porApto[it.id] ?: 0})" }
                            val chave = aptoEscolhido?.id ?: if (todos) "todos" else "predio"
                            SeletorSuspenso(opcoes.first { it.first == chave }.second, opcoes, m, stringResource(R.string.predio_galeria_de)) {
                                aptoGaleria = it
                                filtroGaleria = "todas"
                            }
                        }
                        // Num prédio os documentos vêm depois, para os filtros ficarem no topo.
                        if (!doPredio) ListaDocumentos(obra.id) { it.tipo.isEmpty() && (it.equipamentoId == null || it.equipamentoId !in idsEquip) }
                        val daObra = daGaleria(
                            when {
                                todos -> (fotos + fotosDosApartamentos).sortedByDescending { it.capturadaEm }
                                aptoEscolhido != null -> fotosDosApartamentos.filter { it.obraId == aptoEscolhido.id }
                                else -> fotos
                            },
                        )
                        val videosDaObra = when {
                            todos -> videos + videosDosApartamentos
                            aptoEscolhido != null -> videosDosApartamentos.filter { it.obraId == aptoEscolhido.id }
                            else -> videos
                        }
                        if (daObra.isEmpty() && videosDaObra.isEmpty()) {
                            seletorApto?.invoke(Modifier)
                            Vazio(Icones.Galeria, stringResource(if (doPredio) R.string.predio_galeria_vazia else R.string.fotos_vazio))
                        } else {
                            Galeria(
                                fotos = daObra,
                                nomes = nomes,
                                acoes = galeria,
                                videos = videosDaObra,
                                equipamentos = when {
                                    todos -> equipEfetivos + equipDosApartamentos
                                    aptoEscolhido != null -> equipDosApartamentos.filter { it.obraId == aptoEscolhido.id }
                                    else -> equipEfetivos
                                },
                                etiquetas = if (!todos) emptyMap() else {
                                    val nomeDe = apartamentos.associate { it.id to it.nome }
                                    daObra.mapNotNull { f -> nomeDe[f.obraId]?.let { f.id to it } }.toMap()
                                },
                                categorias = categorias,
                                filtroInicial = filtroGaleria,
                                onFiltroMudou = { filtroGaleria = it },
                                mostrarFiltro = true,
                                outroFiltro = seletorApto,
                            )
                        }
                        if (aptoEscolhido != null) {
                            ListaDocumentos(aptoEscolhido.id)
                            TextButton(onClick = { onAbrirObra(aptoEscolhido.id) }) {
                                Icon(Icones.Predio, contentDescription = null)
                                Text(" ${stringResource(R.string.predio_galeria_abrir)}")
                            }
                        } else if (doPredio) {
                            ListaDocumentos(obra.id) { it.tipo.isEmpty() && (it.equipamentoId == null || it.equipamentoId !in idsEquip) }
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

                    "projeto" -> ProjetoEmObra(
                        obraId = obra.id,
                        linkPastaDrive = efetiva.linkPastaPlanilha,
                        repository = repository,
                        acaoExterna = acaoProjeto,
                        onAcaoConsumida = { acaoProjeto = null },
                    )

                    "acesso" -> {
                        CartaoLocalizacao(
                            obra = efetiva,
                            doPredio = predio != null && obra.localizacaoLink.isNullOrBlank() && !efetiva.localizacaoLink.isNullOrBlank(),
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
                                onEditar = { editandoNota = it.id },
                                onExcluirNotas = { lista ->
                                    scope.launch {
                                        lista.forEach { repository.moverNotaParaLixeira(it.id, obra.nome) }
                                        if (lista.isNotEmpty()) ToastBus.sucesso(msgNotaExcluida)
                                    }
                                },
                                onReordenar = { ids -> scope.launch { repository.reordenarNotas(obra.id, ids) } },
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
                                            listOfNotNull(Compartilhar.copiaDeArquivo(it, v.caminhoLocal, Midia.nomeBase(nomeCompleto, efetiva.cliente, v.criadoEm)))
                                        }
                                    }
                                }
                            }
                        }
                        ItensObraAba(
                            itens = ItensObra(efetiva.itensJson),
                        proprios = itensProprios,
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
                        onEditar = { editandoNota = it.id },
                        onExcluirNotas = { lista ->
                            scope.launch {
                                lista.forEach { repository.moverNotaParaLixeira(it.id, obra.nome) }
                                if (lista.isNotEmpty()) ToastBus.sucesso(msgNotaExcluida)
                            }
                        },
                        onReordenar = { ids -> scope.launch { repository.reordenarNotas(obra.id, ids) } },
                    )

                    "equipamentos" -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { abrirCategorias = true }) {
                                Icon(Icones.Controles, contentDescription = stringResource(R.string.equipamentos_gerenciar_categorias))
                            }
                        }
                        val atalhos = maisUsadas.mapNotNull { id -> categorias.firstOrNull { it.id == id }?.let { it.id to it.rotulo } }
                        if (atalhos.isNotEmpty()) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                atalhos.forEach { (id, rotulo) ->
                                    FilterChip(selected = false, onClick = { tipoInicial = id; novoEquipamento = true }, label = { Text("+ $rotulo") }, leadingIcon = {
                                        Icon(Icones.deEquipamento(id) ?: Icones.BancadaEquip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    })
                                }
                            }
                        }
                        if (obra.tipo == "predio") DicaHeranca(R.string.predio_vale_todos)
                        if (predio != null) DicaHeranca(R.string.predio_segue)
                        if (equipEfetivos.isEmpty()) Vazio(Icones.BancadaEquip, stringResource(R.string.equipamentos_vazio))
                        fun marcar(eqId: String, modo: EquipamentoNoApartamento) {
                            scope.launch {
                                val proprio = repository.marcarEquipamentoNoApartamento(obra.id, eqId, modo)
                                // "Diferente" copia o do prédio e já abre a cópia para editar.
                                if (proprio != null) {
                                    equipamentoEditandoId = proprio
                                    tipoInicial = equipDoPredio.firstOrNull { it.id == eqId }?.categoriaId
                                    novoEquipamento = true
                                }
                            }
                        }
                        val ocultos = if (predio == null) emptyList() else RegrasPredio.ocultos(obra)
                        equipDoPredio.filter { it.id in ocultos }.forEach { eq ->
                            key("sem_${eq.id}") { CartaoSemEquipamento(eq) { marcar(eq.id, EquipamentoNoApartamento.IGUAL) } }
                        }
                        equipEfetivos.forEach { eq -> key(eq.id) {
                            // Do prédio, sem nada próprio aqui: só se vê, até ser marcado como diferente.
                            val herdado = predio != null && eq.obraId != obra.id
                            val trocaDoPredio = eq.substituiId?.takeIf { id -> equipDoPredio.any { it.id == id } }
                            var voltarIgual by remember(eq.id) { mutableStateOf(false) }
                            if (voltarIgual && trocaDoPredio != null) {
                                DuplaConfirmacao(
                                    pergunta = stringResource(R.string.predio_confirmar_igual),
                                    onConfirmar = {
                                        voltarIgual = false
                                        marcar(trocaDoPredio, EquipamentoNoApartamento.IGUAL)
                                    },
                                    onFechar = { voltarIgual = false },
                                )
                            }
                            var menuEquip by remember(eq.id) { mutableStateOf(false) }
                            var excluirEquip by remember(eq.id) { mutableStateOf(false) }
                            if (excluirEquip) {
                                DuplaConfirmacao(
                                    pergunta = stringResource(R.string.equipamentos_confirmar_excluir),
                                    onConfirmar = {
                                        excluirEquip = false
                                        scope.launch {
                                            repository.excluirEquipamento(eq)
                                            ToastBus.sucesso(msgEquipExcluido)
                                        }
                                    },
                                    onFechar = { excluirEquip = false },
                                )
                            }
                            Card(
                                Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(onClick = {}, onLongClick = { if (!herdado) menuEquip = true }),
                            ) {
                                // Segurar o item abre o menu com Editar e Excluir.
                                MenuSuspenso(expanded = menuEquip, onDismissRequest = { menuEquip = false }) {
                                    Opcao(Icones.Lapis, R.string.comum_editar) {
                                        menuEquip = false
                                        equipamentoEditandoId = eq.id
                                        tipoInicial = eq.categoriaId
                                        novoEquipamento = true
                                    }
                                    Opcao(Icones.Lixo, R.string.equipamentos_excluir) {
                                        menuEquip = false
                                        excluirEquip = true
                                    }
                                }
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icones.deEquipamento(eq.categoriaId) ?: Icones.BancadaEquip,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(end = 10.dp).size(24.dp),
                                        )
                                        Text(eq.rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                        if (predio != null) {
                                            SeloHeranca(
                                                when {
                                                    herdado -> R.string.predio_igual
                                                    trocaDoPredio != null -> R.string.predio_diferente
                                                    else -> R.string.predio_so_aqui
                                                },
                                                destaque = !herdado,
                                            )
                                        }
                                        if (!herdado) IconButton(
                                            onClick = {
                                                equipamentoEditandoId = eq.id
                                                tipoInicial = eq.categoriaId
                                                novoEquipamento = true
                                            },
                                        ) {
                                            Icon(Icones.Lapis, contentDescription = stringResource(R.string.comum_editar))
                                        }
                                    }
                                    Text(Catalogo.nomeCompleto(eq.marca, eq.modelo, eq.medidaCorteCm, eq.referencia, eq.categoriaId), fontWeight = FontWeight.SemiBold)
                                    Text(
                                        stringResource(if (eq.origem == "fornecido") R.string.equipamentos_fornecido_nos else R.string.equipamentos_fornecido_cliente),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    // Fotos, PDFs e nota do que é herdado estão no prédio.
                                    val qtdFotosEq = (if (herdado) fotosDoPredio else fotos).count { it.equipamentoId == eq.id }
                                    val qtdDocsEq = (if (herdado) docsDoPredio else documentos).count { it.equipamentoId == eq.id }
                                    val notaVinculada = eq.notaId?.let { nid -> (if (herdado) notasDoPredio else notas).firstOrNull { it.id == nid && it.excluidoEm == null } }
                                    val textoNotaEq = notaVinculada?.texto?.ifBlank { null } ?: eq.observacao.takeIf { it.isNotBlank() }
                                    textoNotaEq?.let { TextoFormatado(it, estilo = MaterialTheme.typography.bodySmall) }
                                    if (eq.instalacao.isNotEmpty()) {
                                        Text(rotuloInstalacao(eq.instalacao, eq.categoriaId))
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(dataLegivel(eq.criadoEm), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                        if (qtdFotosEq + qtdDocsEq > 0) {
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    // Com PDF, abre o próprio equipamento (fotos e PDFs juntos); só fotos, a galeria.
                                                    if (herdado) {
                                                        onAbrirObra(eq.obraId)
                                                    } else if (qtdDocsEq > 0) {
                                                        equipamentoEditandoId = eq.id
                                                        tipoInicial = eq.categoriaId
                                                        novoEquipamento = true
                                                    } else {
                                                        filtroGaleria = "eq:${eq.categoriaId}"
                                                        irParaSecao("fotos")
                                                    }
                                                },
                                                shape = FormaBotao,
                                                leadingIcon = {
                                                    Icon(
                                                        if (qtdDocsEq > 0) Icones.Clipe else Icones.Galeria,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                                label = { Text(rotuloAnexosEquipamento(qtdFotosEq, qtdDocsEq)) },
                                            )
                                        }
                                        if (driveLigado) {
                                            SeloDrive(estadoDriveDeEquipamento(eq.sincronizadaVersao, eq.versao))
                                        }
                                    }
                                    if (herdado) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { marcar(eq.id, EquipamentoNoApartamento.DIFERENTE) },
                                                shape = FormaBotao,
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                            ) { Text(stringResource(R.string.predio_marcar_diferente)) }
                                            TextButton(
                                                onClick = { marcar(eq.id, EquipamentoNoApartamento.SEM_ELE) },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                            ) { Text(stringResource(R.string.predio_nao_tem)) }
                                        }
                                    }
                                    if (trocaDoPredio != null) BotaoVoltarIgual { voltarIgual = true }
                                }
                            }
                        } }
                    }

                    "bancada" -> {
                        if (obra.tipo == "predio") DicaHeranca(R.string.predio_vale_todos)
                        if (predio != null) DicaHeranca(R.string.predio_segue)
                        ItensObraAba(
                        itens = ItensObra(efetiva.itensJson),
                        proprios = itensProprios,
                        lista = itensChecklist,
                        onResponder = onResponder,
                        onGerenciar = { abrirItens = true },
                        tomadaAdicionada = equipEfetivos.any { it.categoriaId == "tomada-bancada" },
                        notas = notas,
                        qtdEquipamentos = equipEfetivos.size,
                        onIrEquipamentos = { irParaSecao("equipamentos") },
                        onAdicionarTomada = {
                            equipamentoEditandoId = null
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
                    }

                    "conferencia" -> {
                        ConferenciaAba(obra = obra, equipamentos = equipEfetivos, paraLegenda = efetiva) { novo ->
                            scope.launch {
                                db.obraDao().salvar(novo.copy(soPlanilha = false, versao = maxOf(novo.versao, obra.versao + 1L)))
                                SincronizadorDrive.agendarAgora(appCtx)
                            }
                        }
                    }

                    "predio" -> PredioAba(
                        apartamentos = apartamentos,
                        equipamentosDoPredio = equipamentos,
                        equipamentosDosApartamentos = equipDosApartamentos,
                        itens = itensChecklist,
                        ordem = ordemApartamentos,
                        onOrdem = onOrdemApartamentos,
                        onAbrir = onAbrirObra,
                        onAdicionar = { novoApartamento = true },
                    )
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
        CamadaMenuRadial(camadaRadial)

        // Os editores ocupam a tela inteira, por cima: ao fechar, a lista está onde a pessoa a deixou.
        val notaAberta = editandoNota?.let { id -> notas.firstOrNull { it.id == id } }
        when {
            desenhar || notaAberta?.tipo == "desenho" -> TelaDesenho(
                obraId = obra.id,
                nota = notaAberta,
                fotos = fotos,
                onSalvar = { titulo, bytes, quad ->
                    if (notaAberta == null) {
                        repository.salvarNotaDesenho(obra.id, titulo, bytes, quad)
                        notificarSeForaDeNotas()
                    } else {
                        repository.editarNotaDesenho(notaAberta, titulo, bytes, quad)
                        ToastBus.sucesso(msgNotaAtualizada)
                    }
                },
                onFechar = { desenhar = false; editandoNota = null },
            )
            textoNovo != null || notaAberta != null -> TelaNotaTexto(
                chave = "nota_${obra.id}_${notaAberta?.id ?: textoNovo}",
                inicial = notaAberta?.texto.orEmpty(),
                rotulo = stringResource(R.string.notas_placeholder),
                confirmar = notaAberta?.let { stringResource(R.string.notas_confirmar_editar) },
                onSalvar = { texto ->
                    if (notaAberta == null) {
                        repository.adicionarNota(obra.id, "nota", texto, textoNovo == "acesso")
                        if (textoNovo == "obra") notificarSeForaDeNotas()
                    } else {
                        repository.editarNota(notaAberta.id, texto)
                        ToastBus.sucesso(msgNotaAtualizada)
                    }
                },
                onFechar = { textoNovo = null; editandoNota = null },
            )
        }
    }

    if (excluirObra) {
        DuplaConfirmacao(
            pergunta = stringResource(
                when {
                    obra.predioId != null -> R.string.predio_confirmar_lixeira_apto
                    apartamentos.isNotEmpty() -> R.string.predio_confirmar_lixeira
                    else -> R.string.retificacao_confirmar_lixeira
                },
            ),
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

    if (novoApartamento) {
        val msgAdicionados = stringResource(R.string.predio_adicionados)
        NovosApartamentosDialog(
            onAdicionar = { nomes ->
                val novos = repository.adicionarApartamentos(obra.id, nomes)
                ToastBus.sucesso(msgAdicionados.replace("{n}", "${novos.size}"))
            },
            onFechar = { novoApartamento = false },
            existentes = apartamentos.map { it.nome },
        )
    }

    if (novoVideo) DialogoVideo(obra.id, repository) { novoVideo = false }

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
internal fun DialogoDescartar(onContinuar: () -> Unit, onDescartar: () -> Unit) {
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
                        Icon(Icones.Video, contentDescription = null)
                        Text(" ${stringResource(R.string.notas_gravar_video)}")
                    }
                    OutlinedButton(onClick = { escolher.launch("video/*") }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icones.Videos, contentDescription = null)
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

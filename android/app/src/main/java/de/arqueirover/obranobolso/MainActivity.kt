package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.entrada
import de.arqueirover.obranobolso.ui.common.EscalaMovimento
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import de.arqueirover.obranobolso.core.BaseEncastres
import de.arqueirover.obranobolso.core.IntervaloSincronia
import de.arqueirover.obranobolso.core.AtualizadorApp
import de.arqueirover.obranobolso.core.PlanilhasSync
import de.arqueirover.obranobolso.core.SincronizadorDrive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import de.arqueirover.obranobolso.ui.screens.ArquivoScreen
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.core.RegrasPredio
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import de.arqueirover.obranobolso.ui.common.AcaoCentral
import de.arqueirover.obranobolso.ui.common.BandejaInferior
import de.arqueirover.obranobolso.ui.common.BotaoFlutuante
import de.arqueirover.obranobolso.ui.common.CamadaMenuRadial
import de.arqueirover.obranobolso.ui.common.rememberCamadaRadial
import de.arqueirover.obranobolso.ui.common.desfocadoPor
import de.arqueirover.obranobolso.ui.common.ItemBandeja
import de.arqueirover.obranobolso.ui.screens.GerenciarCategoriasSheet
import de.arqueirover.obranobolso.ui.screens.LinhaGerenciador
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.arqueirover.obranobolso.ui.common.ToastBus
import de.arqueirover.obranobolso.ui.common.ToastOverlay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.core.ObraRepository
import de.arqueirover.obranobolso.core.RegistroFalhas
import de.arqueirover.obranobolso.ui.screens.TelaFalha
import de.arqueirover.obranobolso.ui.screens.CameraSequenciaScreen
import de.arqueirover.obranobolso.ui.screens.ConfiguracoesScreen
import de.arqueirover.obranobolso.ui.screens.DetalheObraScreen
import de.arqueirover.obranobolso.ui.screens.EditarObraDialog
import de.arqueirover.obranobolso.ui.screens.ListaObrasScreen
import de.arqueirover.obranobolso.ui.screens.LixeiraScreen
import de.arqueirover.obranobolso.ui.screens.NovaObraDialog
import de.arqueirover.obranobolso.ui.common.AvisoDadosMoveis
import de.arqueirover.obranobolso.ui.theme.ObraNoBolsoTheme
import de.arqueirover.obranobolso.ui.theme.contextoComIdioma
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Aplica o idioma salvo na própria Activity (sem substituir o LocalContext do Compose). */
    override fun attachBaseContext(newBase: android.content.Context) {
        val idioma = runCatching {
            val prefs = newBase.getSharedPreferences("idioma_boot", android.content.Context.MODE_PRIVATE)
            prefs.getString("idioma", "pt-BR") ?: "pt-BR"
        }.getOrDefault("pt-BR")
        super.attachBaseContext(contextoComIdioma(newBase, idioma))
    }

    @OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        RegistroFalhas.instalar(this)
        val falha = RegistroFalhas.ler(this)
        if (falha != null) {
            setContent {
                ObraNoBolsoTheme(tema = "sistema", fonte = "normal") {
                    TelaFalha(falha) {
                        RegistroFalhas.marcarVisto(this)
                        recreate()
                    }
                }
            }
            return
        }

        val db = AppDatabase.obter(applicationContext)
        // Todas as animações do Compose passam a respeitar a opção de acessibilidade.
        WindowRecomposerPolicy.setFactory { it.createLifecycleAwareWindowRecomposer(EscalaMovimento) }
        val prefs = PreferenciasStore(applicationContext)
        val repository = ObraRepository(applicationContext, db)

        setContent {
            val config by prefs.configFlow.collectAsState(initial = ConfigUsuario())
            LaunchedEffect(config.animacoes) {
                EscalaMovimento.fator =
                    if (config.animacoes) Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) else 0f
            }
            val obras by db.obraDao().observarAtivas().collectAsState(initial = emptyList())
            val obrasComPendenciaLista by db.obraDao().observarObrasComPendenciaMidia().collectAsState(initial = emptyList())
            val obrasComPendencia = remember(obrasComPendenciaLista) { obrasComPendenciaLista.toSet() }
            val estadoSyncDrive by SincronizadorDrive.estado.collectAsState()
            val driveLigado = !config.contaGoogleEmail.isNullOrBlank()
            val lixeira by db.lixeiraDao().observarTodos().collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                runCatching { repository.garantirCategoriasIniciais() }
                runCatching { repository.converterApartamentosAntigos() }
            }

            // Intervalo escolhido em Personalizar: ausente = automático (o de sempre), 0 = só manual,
            // 1440 = uma vez por dia ao abrir, outro valor = de N em N minutos.
            val relogioSync = remember { applicationContext.getSharedPreferences("sync_auto", MODE_PRIVATE) }
            LaunchedEffect(config.contaGoogleEmail, config.intervaloSincMin) {
                SincronizadorDrive.intervaloMin = config.intervaloSincMin
                if (config.contaGoogleEmail.isNullOrBlank()) return@LaunchedEffect
                when (val min = config.intervaloSincMin) {
                    IntervaloSincronia.AUTOMATICO -> while (true) {
                        SincronizadorDrive.agendarAgora(applicationContext)
                        delay(60_000)
                    }
                    IntervaloSincronia.MANUAL -> Unit
                    IntervaloSincronia.UMA_VEZ_POR_DIA -> {
                        val hoje = java.time.LocalDate.now().toString()
                        if (relogioSync.getString("dia", "") != hoje) {
                            relogioSync.edit().putString("dia", hoje).apply()
                            SincronizadorDrive.agendarAgora(applicationContext, forcar = true)
                        }
                    }
                    else -> while (true) {
                        val agora = System.currentTimeMillis()
                        if (agora - relogioSync.getLong("ultima", 0L) >= min * 60_000L) {
                            relogioSync.edit().putLong("ultima", agora).apply()
                            SincronizadorDrive.agendarAgora(applicationContext, forcar = true)
                        }
                        delay(60_000)
                    }
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, config.contaGoogleEmail, config.intervaloSincMin) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME && !config.contaGoogleEmail.isNullOrBlank() &&
                        config.intervaloSincMin == IntervaloSincronia.AUTOMATICO
                    ) {
                        SincronizadorDrive.agendarAgora(applicationContext)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Prazos do Arquivo e da Lixeira: ao abrir e de hora a hora.
            var relogio by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                // Base de encastres: sempre que o app abre (os prazos de Personalizar valem depois).
                runCatching { BaseEncastres.atualizar(applicationContext, true) }
                while (true) {
                    runCatching { repository.aplicarCiclo(RegrasLocal.diasNaLista(prefs.configFlow.first().diasArquivo)) }
                    val min = prefs.configFlow.first().intervaloBaseMin
                    if (min > 0) runCatching { BaseEncastres.atualizar(applicationContext, false, min * 60_000L) }
                    delay(3_600_000)
                    relogio++
                }
            }

            // Guarda o idioma escolhido para aplicar no próximo início (attachBaseContext).
            val ctxApp = LocalContext.current
            LaunchedEffect(config.idioma) {
                ctxApp.getSharedPreferences("idioma_boot", android.content.Context.MODE_PRIVATE)
                    .edit().putString("idioma", config.idioma).apply()
            }

            var abaPrincipal by remember { mutableIntStateOf(0) }
            var obraAbertaId by remember { mutableStateOf<String?>(null) }
            // Leitura da planilha pelo botão de atualizar da tela inicial.
            var lendoPlanilhaInicio by remember { mutableStateOf(false) }

            // Sempre que o app abre: procura atualização do app, o Google Drive e a planilha
            // (a base de encastres fica no bloco dos prazos, acima). Cada um falha em silêncio.
            LaunchedEffect(Unit) {
                launch {
                    runCatching { AtualizadorApp.verificarAgora(BuildConfig.VERSION_NAME) }
                        .onSuccess { res ->
                            val nova = res.versaoNova
                            if (res.disponivel && nova != null) {
                                ToastBus.info(
                                    ctxApp.getString(R.string.atualizacao_aviso_nova_android).replace("{v}", nova),
                                    12_000L,
                                )
                            }
                        }
                }
                if (prefs.configFlow.first().contaGoogleEmail.isNullOrBlank()) return@LaunchedEffect
                runCatching { SincronizadorDrive.sincronizarAgora(applicationContext) }
                lendoPlanilhaInicio = true
                runCatching { PlanilhasSync.relerTodas(applicationContext) }
                lendoPlanilhaInicio = false
            }
            var cameraContexto by remember { mutableStateOf<String?>(null) }
            var cameraEquipamentoId by remember { mutableStateOf<String?>(null) }
            var cameraObraId by remember { mutableStateOf<String?>(null) }
            var mostrarNovaObra by remember { mutableStateOf(false) }
            var obraEditando by remember { mutableStateOf<de.arqueirover.obranobolso.data.ObraEntity?>(null) }
            var gerirCategorias by remember { mutableStateOf(false) }

            run {
                ObraNoBolsoTheme(tema = config.tema, fonte = config.fonte) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.fillMaxSize()) {
                    val estadoTelas = rememberSaveableStateHolder()
                    val camCtx = cameraContexto
                    val obraIdAtual = obraAbertaId

                    if (camCtx != null && obraIdAtual != null) {
                        CameraSequenciaScreen(
                            obraId = cameraObraId ?: obraIdAtual,
                            contextoFoto = camCtx,
                            equipamentoId = cameraEquipamentoId,
                            usarJxl = config.usarJpegXl,
                            repository = repository,
                            onVoltar = {
                                cameraContexto = null
                                cameraEquipamentoId = null
                                cameraObraId = null
                            },
                        )
                    } else if (obraIdAtual != null) {
                        // Voltar de um apartamento leva ao prédio dele.
                        val predioId = obras.firstOrNull { it.id == obraIdAtual }?.predioId?.takeIf { id -> obras.any { it.id == id } }
                        estadoTelas.SaveableStateProvider(obraIdAtual) {
                            DetalheObraScreen(
                                obraId = obraIdAtual,
                                bandeja = config.bandeja,
                                ordemApartamentos = config.ordemApartamentos,
                                onOrdemApartamentos = { scope.launch { prefs.atualizarOrdemApartamentos(it) } },
                                db = db,
                                repository = repository,
                                onVoltar = { obraAbertaId = predioId },
                                onInicio = { obraAbertaId = null },
                                onAbrirObra = { obraAbertaId = it },
                                onEditarObra = { obraEditando = it },
                                onAbrirCamera = { ctx, eqId ->
                                    cameraEquipamentoId = eqId
                                    cameraContexto = ctx
                                },
                                onAbrirCameraDe = { id ->
                                    cameraObraId = id
                                    cameraContexto = "obra"
                                },
                                usarJxl = config.usarJpegXl,
                                visaoGaleria = config.visaoGaleria,
                                onVisaoGaleria = { scope.launch { prefs.atualizarVisaoGaleria(it) } },
                                driveLigado = driveLigado,
                                obrasEnviando = estadoSyncDrive.obrasEnviando,
                                obrasComPendencia = obrasComPendencia,
                            )
                        }
                    } else {
                        BackHandler(enabled = abaPrincipal != 0) { abaPrincipal = 0 }
                        val (arquivadas, naLista) = remember(obras, relogio, config.diasArquivo) {
                            val dias = RegrasLocal.diasNaLista(config.diasArquivo)
                            RegrasPredio.obrasSoltas(obras).partition { RegrasLocal.arquivada(it.cicloEm, diasNaLista = dias, arquivadaEm = it.arquivadaEm) }
                        }
                        val apartamentos = remember(obras) { obras.filter { it.predioId != null }.groupBy { it.predioId!! } }
                        val camadaRadial = rememberCamadaRadial()
                        Box(Modifier.fillMaxSize()) {
                            Scaffold(
                                modifier = Modifier.desfocadoPor(camadaRadial),
                                // Nova obra no botão flutuante (só na lista); a bandeja leva às 4 áreas do app.
                                floatingActionButton = {
                                    if (abaPrincipal == 0) {
                                        BotaoFlutuante(AcaoCentral(Icones.Mais, stringResource(R.string.lista_adicionar_retificacao)) {
                                            mostrarNovaObra = true
                                        }, camadaRadial)
                                    }
                                },
                                bottomBar = {
                                    fun destino(i: Int, id: String, icone: androidx.compose.ui.graphics.vector.ImageVector, rotulo: String, contador: Int = 0) =
                                        ItemBandeja(id, icone, rotulo, abaPrincipal == i, contador) { abaPrincipal = i }
                                    BandejaInferior(
                                        itens = listOf(
                                            destino(0, "obras", Icones.CasaPredio, stringResource(R.string.lista_titulo)),
                                            destino(1, "arquivo", Icones.Arquivo, stringResource(R.string.arquivo_titulo), arquivadas.size),
                                            destino(2, "lixeira", Icones.Lixo, stringResource(R.string.lixeira_titulo), lixeira.size),
                                            destino(3, "ajustes", Icones.Ajustes, stringResource(R.string.config_titulo_curto)),
                                        ),
                                        umaLinha = false,
                                        chaveEstado = "bandeja-inicio",
                                    )
                                }
                            ) { padding ->
                                Box(modifier = Modifier.padding(padding).entrada(abaPrincipal)) {
                                    when (abaPrincipal) {
                                        0 -> ListaObrasScreen(
                                            obras = naLista,
                                            apartamentos = apartamentos,
                                            config = config,
                                            obrasComPendencia = obrasComPendencia,
                                            obrasEnviando = estadoSyncDrive.obrasEnviando,
                                            sincronizandoDrive = estadoSyncDrive.sincronizando || lendoPlanilhaInicio,
                                            erroSyncDrive = estadoSyncDrive.ultimoErro,
                                            onSincronizarAgora = {
                                                scope.launch {
                                                    val ok = SincronizadorDrive.sincronizarAgora(applicationContext)
                                                    if (ok) {
                                                        ToastBus.sucesso(ctxApp.getString(R.string.toast_sync_concluida))
                                                    } else {
                                                        SincronizadorDrive.estado.value.ultimoErro?.let { ToastBus.erro(it) }
                                                    }
                                                    // Depois do Drive, relê a planilha vinculada (se houver).
                                                    lendoPlanilhaInicio = true
                                                    runCatching { PlanilhasSync.relerTodas(applicationContext) }
                                                        .onSuccess { res -> if (res != null) ToastBus.sucesso(ctxApp.getString(R.string.toast_planilha_importada)) }
                                                        .onFailure { ToastBus.erro(it.message ?: it.javaClass.simpleName) }
                                                    lendoPlanilhaInicio = false
                                                }
                                            },
                                            onAbrirObra = { obraAbertaId = it },
                                            onEditarObra = { obraEditando = it },
                                            onExcluirObras = { lista ->
                                                scope.launch {
                                                    lista.forEach { repository.moverObraParaLixeira(it) }
                                                    if (lista.isNotEmpty()) {
                                                        ToastBus.sucesso(ctxApp.getString(R.string.toast_obra_lixeira))
                                                    }
                                                }
                                            },
                                        )
                                        1 -> ArquivoScreen(
                                            obras = arquivadas,
                                            diasNaLista = RegrasLocal.diasNaLista(config.diasArquivo),
                                            onDesarquivar = { lista ->
                                                scope.launch {
                                                    lista.forEach { repository.desarquivar(it.id) }
                                                    ToastBus.sucesso(
                                                        if (lista.size == 1) ctxApp.getString(R.string.toast_obra_desarquivada)
                                                        else ctxApp.getString(R.string.toast_obras_desarquivadas).replace("{n}", "${lista.size}"),
                                                    )
                                                }
                                            },
                                            onLixeira = { lista ->
                                                scope.launch {
                                                    lista.forEach { repository.moverObraParaLixeira(it) }
                                                    ToastBus.sucesso(
                                                        if (lista.size == 1) ctxApp.getString(R.string.toast_obra_lixeira)
                                                        else ctxApp.getString(R.string.toast_obras_lixeira).replace("{n}", "${lista.size}"),
                                                    )
                                                }
                                            },
                                        )
                                        2 -> LixeiraScreen(
                                            itens = lixeira,
                                            tamanho = repository::tamanhoNaLixeira,
                                            onRestaurar = { lista ->
                                                scope.launch {
                                                    lista.forEach { repository.restaurarItemLixeira(it) }
                                                    if (lista.isNotEmpty()) ToastBus.sucesso(ctxApp.getString(R.string.toast_lixeira_restaurada))
                                                }
                                            },
                                            onApagar = { lista ->
                                                scope.launch {
                                                    if (repository.apagarDaLixeira(lista, RegrasLocal.CONFIRMACAO_LIMPAR)) {
                                                        ToastBus.sucesso(ctxApp.getString(R.string.toast_lixeira_limpa))
                                                    }
                                                }
                                            },
                                            onLimparTudo = { conf ->
                                                scope.launch {
                                                    if (repository.limparLixeiraDefinitivo(conf)) {
                                                        ToastBus.sucesso(ctxApp.getString(R.string.toast_lixeira_limpa))
                                                    }
                                                }
                                            },
                                        )
                                        else -> ConfiguracoesScreen(
                                            config = config,
                                            prefs = prefs,
                                            scope = scope,
                                            db = db,
                                            repository = repository,
                                            onAbrirGerenciarCategorias = { gerirCategorias = true },
                                        )
                                    }
                                }
                            }
                            CamadaMenuRadial(camadaRadial)
                        }
                        if (gerirCategorias) {
                            val categorias by db.categoriaDao().observarAtivas().collectAsState(initial = emptyList())
                            GerenciarCategoriasSheet(
                                categorias = categorias.map { LinhaGerenciador(it.id, it.rotulo, it.grupo) },
                                onFechar = { gerirCategorias = false },
                                onAdicionar = { r, g, _ -> scope.launch { repository.adicionarCategoria(r, g) } },
                                onEditar = { id, r, g -> scope.launch { repository.editarCategoria(id, r, g) } },
                                onExcluir = { id -> scope.launch { repository.excluirCategoria(id) } },
                                onRestaurarPadroes = { scope.launch { repository.restaurarCategoriasPadrao() } },
                            )
                        }
                    }

                    AvisoDadosMoveis(config, prefs)

                    if (mostrarNovaObra) {
                        NovaObraDialog(
                            onFechar = { mostrarNovaObra = false },
                            onCriar = { dados ->
                                mostrarNovaObra = false
                                scope.launch {
                                    val criada = repository.criarObra(dados)
                                    obraAbertaId = criada.id
                                    ToastBus.sucesso(ctxApp.getString(R.string.toast_obra_criada))
                                }
                            },
                        )
                    }

                    obraEditando?.let { alvo ->
                        EditarObraDialog(
                            obra = alvo,
                            predio = RegrasPredio.predioDe(alvo, obras),
                            irmaos = alvo.predioId?.let { id -> RegrasPredio.apartamentosDe(obras, id) }.orEmpty().filter { it.id != alvo.id }.map { it.nome },
                            temApartamentos = obras.any { it.predioId == alvo.id },
                            onFechar = { obraEditando = null },
                            onSalvar = { dados ->
                                obraEditando = null
                                scope.launch {
                                    repository.atualizarDadosObra(alvo, dados)
                                    ToastBus.sucesso(ctxApp.getString(R.string.toast_obra_atualizada))
                                }
                            },
                        )
                    }
                    ToastOverlay(modifier = Modifier.align(Alignment.BottomCenter))
                    }
                    }
                }
            }
        }
    }
}

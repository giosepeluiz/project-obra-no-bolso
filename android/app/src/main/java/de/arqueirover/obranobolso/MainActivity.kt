package de.arqueirover.obranobolso

import kotlinx.coroutines.delay
import de.arqueirover.obranobolso.ui.telas.ArquivoScreen
import de.arqueirover.obranobolso.nucleo.RegrasLocal
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import de.arqueirover.obranobolso.ui.comum.AcaoCentral
import de.arqueirover.obranobolso.ui.comum.BarraInferior
import de.arqueirover.obranobolso.ui.comum.ItemBarra
import de.arqueirover.obranobolso.ui.telas.GerenciarCategoriasSheet
import de.arqueirover.obranobolso.ui.telas.LinhaGerenciador
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.ConfigUsuario
import de.arqueirover.obranobolso.dados.PreferenciasStore
import de.arqueirover.obranobolso.nucleo.ObraRepository
import de.arqueirover.obranobolso.nucleo.RegistroFalhas
import de.arqueirover.obranobolso.ui.telas.TelaFalha
import de.arqueirover.obranobolso.ui.telas.CameraSequenciaScreen
import de.arqueirover.obranobolso.ui.telas.ConfiguracoesScreen
import de.arqueirover.obranobolso.ui.telas.DetalheObraScreen
import de.arqueirover.obranobolso.ui.telas.ListaObrasScreen
import de.arqueirover.obranobolso.ui.telas.LixeiraScreen
import de.arqueirover.obranobolso.ui.telas.NovaObraDialog
import de.arqueirover.obranobolso.ui.comum.AvisoDadosMoveis
import de.arqueirover.obranobolso.ui.tema.ObraNoBolsoTheme
import de.arqueirover.obranobolso.ui.tema.contextoComIdioma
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
        val prefs = PreferenciasStore(applicationContext)
        val repository = ObraRepository(applicationContext, db)

        setContent {
            val config by prefs.configFlow.collectAsState(initial = ConfigUsuario())
            val obras by db.obraDao().observarAtivas().collectAsState(initial = emptyList())
            val lixeira by db.lixeiraDao().observarTodos().collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                runCatching { repository.garantirCategoriasIniciais() }
            }

            // Prazos do Arquivo e da Lixeira: ao abrir e de hora a hora.
            var relogio by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) {
                while (true) {
                    runCatching { repository.aplicarCiclo() }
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
            var cameraContexto by remember { mutableStateOf<String?>(null) }
            var mostrarNovaObra by remember { mutableStateOf(false) }
            var gerirCategorias by remember { mutableStateOf(false) }

            run {
                ObraNoBolsoTheme(tema = config.tema, fonte = config.fonte) {
                    val estadoTelas = rememberSaveableStateHolder()
                    val camCtx = cameraContexto
                    val obraIdAtual = obraAbertaId

                    if (camCtx != null && obraIdAtual != null) {
                        CameraSequenciaScreen(
                            obraId = obraIdAtual,
                            contextoFoto = camCtx,
                            usarJxl = config.usarJpegXl,
                            repository = repository,
                            onVoltar = { cameraContexto = null },
                        )
                    } else if (obraIdAtual != null) {
                        estadoTelas.SaveableStateProvider(obraIdAtual) {
                            DetalheObraScreen(
                                obraId = obraIdAtual,
                                db = db,
                                repository = repository,
                                onVoltar = { obraAbertaId = null },
                                onAbrirCamera = { ctx -> cameraContexto = ctx },
                                usarJxl = config.usarJpegXl,
                                visaoGaleria = config.visaoGaleria,
                                onVisaoGaleria = { scope.launch { prefs.atualizarVisaoGaleria(it) } },
                            )
                        }
                    } else {
                        BackHandler(enabled = abaPrincipal != 0) { abaPrincipal = 0 }
                        val (arquivadas, naLista) = remember(obras, relogio) { obras.partition { RegrasLocal.arquivada(it.cicloEm) } }
                        Scaffold(
                            bottomBar = {
                                fun destino(i: Int, icone: androidx.compose.ui.graphics.vector.ImageVector, rotulo: String, contador: Int = 0) =
                                    ItemBarra(icone, rotulo, abaPrincipal == i, contador) { abaPrincipal = i }
                                BarraInferior(
                                    itens = listOf(
                                        destino(0, Icons.Rounded.HomeWork, stringResource(R.string.lista_titulo)),
                                        destino(1, Icons.Rounded.Archive, stringResource(R.string.arquivo_titulo), arquivadas.size),
                                        destino(2, Icons.Rounded.Delete, stringResource(R.string.lixeira_titulo), lixeira.size),
                                        destino(3, Icons.Rounded.Settings, stringResource(R.string.config_titulo_curto)),
                                    ),
                                    central = AcaoCentral(Icons.Rounded.Add, stringResource(R.string.lista_adicionar_retificacao)) {
                                        mostrarNovaObra = true
                                    },
                                )
                            }
                        ) { padding ->
                            Box(modifier = Modifier.padding(padding)) {
                                when (abaPrincipal) {
                                    0 -> ListaObrasScreen(obras = naLista, config = config, onAbrirObra = { obraAbertaId = it })
                                    1 -> ArquivoScreen(arquivadas) { obra -> scope.launch { repository.desarquivar(obra.id) } }
                                    2 -> LixeiraScreen(
                                        itens = lixeira,
                                        tamanho = repository::tamanhoNaLixeira,
                                        onRestaurar = { lista -> scope.launch { lista.forEach { repository.restaurarItemLixeira(it) } } },
                                        onApagar = { lista -> scope.launch { repository.apagarDaLixeira(lista, "LIMPAR") } },
                                        onLimparTudo = { conf -> scope.launch { repository.limparLixeiraDefinitivo(conf) } },
                                    )
                                    else -> ConfiguracoesScreen(
                                        config = config,
                                        prefs = prefs,
                                        scope = scope,
                                        onAbrirGerenciarCategorias = { gerirCategorias = true },
                                    )
                                }
                            }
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
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

package de.arqueirover.obranobolso

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
                        Scaffold { padding ->
                            Box(modifier = Modifier.padding(padding)) {
                                estadoTelas.SaveableStateProvider(obraIdAtual) {
                                    DetalheObraScreen(
                                        obraId = obraIdAtual,
                                        db = db,
                                        repository = repository,
                                        onVoltar = { obraAbertaId = null },
                                        onAbrirCamera = { ctx -> cameraContexto = ctx },
                                        usarJxl = config.usarJpegXl,
                                    )
                                }
                            }
                        }
                    } else {
                        Scaffold(
                            bottomBar = {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = abaPrincipal == 0,
                                        onClick = { abaPrincipal = 0 },
                                        icon = { Icon(Icons.Rounded.HomeWork, contentDescription = null) },
                                        label = { Text(stringResource(R.string.lista_titulo)) },
                                    )
                                    NavigationBarItem(
                                        selected = abaPrincipal == 1,
                                        onClick = { abaPrincipal = 1 },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (lixeira.isNotEmpty()) {
                                                        Badge { Text("${lixeira.size}") }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = null)
                                            }
                                        },
                                        label = { Text(stringResource(R.string.lixeira_titulo)) },
                                    )
                                    NavigationBarItem(
                                        selected = abaPrincipal == 2,
                                        onClick = { abaPrincipal = 2 },
                                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                        label = { Text(stringResource(R.string.config_titulo)) },
                                    )
                                }
                            }
                        ) { padding ->
                            Box(modifier = Modifier.padding(padding)) {
                                when (abaPrincipal) {
                                    0 -> ListaObrasScreen(
                                        obras = obras,
                                        config = config,
                                        onAbrirObra = { obraAbertaId = it },
                                        onNovaObra = { mostrarNovaObra = true },
                                    )
                                    1 -> LixeiraScreen(
                                        itens = lixeira,
                                        onRestaurar = { item -> scope.launch { repository.restaurarItemLixeira(item) } },
                                        onLimparTudo = { conf -> scope.launch { repository.limparLixeiraDefinitivo(conf) } },
                                    )
                                    else -> ConfiguracoesScreen(
                                        config = config,
                                        prefs = prefs,
                                        scope = scope,
                                        onAbrirGerenciarCategorias = {
                                            if (obras.isNotEmpty()) {
                                                obraAbertaId = obras.first().id
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (mostrarNovaObra) {
                        NovaObraDialog(
                            onFechar = { mostrarNovaObra = false },
                            onCriar = { nome, fo, cli, mor, data, predio, coord ->
                                mostrarNovaObra = false
                                scope.launch {
                                    val criada = repository.criarObra(nome, fo, cli, mor, data, predio, coord)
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

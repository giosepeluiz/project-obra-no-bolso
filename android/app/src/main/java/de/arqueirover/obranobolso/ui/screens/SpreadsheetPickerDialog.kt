package de.arqueirover.obranobolso.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.GoogleDriveAuth
import de.arqueirover.obranobolso.core.GoogleDrivePicker
import de.arqueirover.obranobolso.core.RetornoLoopbackPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** Ponte JavaScript pública e nomeada para receber a seleção do Google Picker na WebView Android. */
class PontePickerAndroid(
    private val aoSelecionar: (String, String) -> Unit,
    private val aoCancelar: () -> Unit,
) {
    @JavascriptInterface
    fun onSelected(id: String, name: String) {
        aoSelecionar(id, name)
    }

    @JavascriptInterface
    fun onCancel() {
        aoCancelar()
    }
}

/**
 * Abre o Google Picker oficial dentro do próprio app usando WebView em diálogo de tela cheia,
 * com ponte JS direta + fallback HTTP loopback e opção de navegador externo na barra superior.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogoPickerPlanilha(
    accessToken: String,
    onSelecionada: (GoogleDriveAuth.PlanilhaDriveAndroid) -> Unit,
    onCancelar: () -> Unit,
    onErro: (String) -> Unit,
) {
    val context = LocalContext.current
    val onSelecionadaAtual by rememberUpdatedState(onSelecionada)
    val onCancelarAtual by rememberUpdatedState(onCancelar)
    val onErroAtual by rememberUpdatedState(onErro)

    val sessao = remember(accessToken) {
        runCatching { GoogleDrivePicker.iniciarSessaoLocal(accessToken) }
            .onFailure { onErroAtual(it.message ?: it.javaClass.simpleName) }
            .getOrNull()
    }
    if (sessao == null) return

    var carregando by remember { mutableStateOf(true) }
    val concluido = remember(sessao) { AtomicBoolean(false) }

    fun entregarSelecao(planilha: GoogleDriveAuth.PlanilhaDriveAndroid) {
        if (concluido.compareAndSet(false, true)) {
            onSelecionadaAtual(planilha)
        }
    }

    fun entregarCancelamento() {
        if (concluido.compareAndSet(false, true)) {
            onCancelarAtual()
        }
    }

    LaunchedEffect(sessao) {
        val ret = withContext(Dispatchers.IO) { sessao.aguardarEvento(180_000L) }
        when (ret) {
            is RetornoLoopbackPicker.Selecionada -> entregarSelecao(ret.planilha)
            RetornoLoopbackPicker.Cancelada, RetornoLoopbackPicker.Erro, null -> entregarCancelamento()
        }
    }

    DisposableEffect(sessao) {
        onDispose { sessao.close() }
    }

    Dialog(
        onDismissRequest = ::entregarCancelamento,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.planilha_picker_titulo)) },
                    navigationIcon = {
                        IconButton(onClick = ::entregarCancelamento) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.comum_fechar))
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(sessao.urlAbertura)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.planilha_abrir_navegador),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                if (carregando) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    @SuppressLint("SetJavaScriptEnabled")
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.setSupportMultipleWindows(false)
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        carregando = false
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean = false
                                }
                                val ponte = PontePickerAndroid(
                                    aoSelecionar = { id, name ->
                                        post {
                                            val idLimpo = id.trim()
                                            if (idLimpo.isNotEmpty()) {
                                                entregarSelecao(
                                                    GoogleDriveAuth.PlanilhaDriveAndroid(
                                                        id = idLimpo,
                                                        nome = name.trim().ifEmpty { idLimpo },
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                    aoCancelar = {
                                        post { entregarCancelamento() }
                                    },
                                )
                                addJavascriptInterface(ponte, "ObraPickerBridge")
                                loadUrl(sessao.urlAbertura)
                            }
                        },
                    )
                }
            }
        }
    }
}

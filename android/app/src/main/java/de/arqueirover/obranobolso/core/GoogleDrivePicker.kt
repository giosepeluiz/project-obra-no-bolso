package de.arqueirover.obranobolso.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.arqueirover.obranobolso.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Resultado da seleção ou erro no servidor loopback do Google Picker. */
internal sealed interface RetornoLoopbackPicker {
    data class Selecionada(val planilha: GoogleDriveAuth.PlanilhaDriveAndroid) : RetornoLoopbackPicker
    data object Cancelada : RetornoLoopbackPicker
    data object Erro : RetornoLoopbackPicker
}

/**
 * Servidor HTTP efêmero em `127.0.0.1` com uma thread por conexão, evitando que sockets
 * especulativos/ociosos causem `Read timed out` tanto na WebView interna quanto no navegador.
 */
class SessaoPickerLocal internal constructor(
    private val server: ServerSocket,
    val origem: String,
    val urlAbertura: String,
    val state: String,
    private val htmlPagina: String,
) : Closeable {
    private val encerrado = AtomicBoolean(false)
    private val filaResultados = LinkedBlockingQueue<RetornoLoopbackPicker>()

    init {
        thread(isDaemon = true, name = "picker-loopback-accept") {
            while (!encerrado.get() && !server.isClosed) {
                val sock = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Throwable) {
                    break
                }
                thread(isDaemon = true, name = "picker-loopback-conn") {
                    atenderSocket(sock)
                }
            }
        }
    }

    private fun atenderSocket(sock: Socket) {
        sock.use { s ->
            runCatching {
                s.soTimeout = 5_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine().orEmpty()
                if (requestLine.isBlank()) return
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val h = reader.readLine() ?: break
                    if (h.isEmpty()) break
                    val idx = h.indexOf(':')
                    if (idx > 0) {
                        headers[h.substring(0, idx).trim().lowercase()] = h.substring(idx + 1).trim()
                    }
                }
                val partes = requestLine.split(" ")
                val metodo = partes.getOrNull(0).orEmpty()
                val caminho = partes.getOrNull(1).orEmpty()

                when {
                    metodo == "OPTIONS" -> {
                        val cab = buildString {
                            append("HTTP/1.1 204 No Content\r\n")
                            append("Access-Control-Allow-Origin: $origem\r\n")
                            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
                            append("Access-Control-Allow-Headers: Content-Type\r\n")
                            append("Content-Length: 0\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        s.getOutputStream().write(cab.toByteArray(Charsets.UTF_8))
                        s.getOutputStream().flush()
                    }
                    metodo == "GET" && caminho.startsWith("/picker") -> {
                        val stateQuery = extrairQueryParam(caminho, "state")
                        if (stateQuery != state) {
                            responderHttp(s, "403 Forbidden", "text/plain; charset=utf-8", "State inválido.", origem)
                        } else {
                            responderHttp(s, "200 OK", "text/html; charset=utf-8", htmlPagina, origem)
                        }
                    }
                    metodo == "POST" && caminho.startsWith("/selecao") -> {
                        val len = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
                        val buf = CharArray(len)
                        var lido = 0
                        while (lido < len) {
                            val r = reader.read(buf, lido, len - lido)
                            if (r < 0) break
                            lido += r
                        }
                        val corpo = String(buf, 0, lido)
                        val ret = GoogleDrivePicker.interpretarPayloadSelecao(corpo, state)
                        responderHttp(s, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}", origem)
                        if (ret !is RetornoLoopbackPicker.Erro) {
                            filaResultados.offer(ret)
                        }
                    }
                    else -> {
                        responderHttp(s, "404 Not Found", "text/plain; charset=utf-8", "Not found", origem)
                    }
                }
            }
        }
    }

    internal fun aguardarEvento(timeoutMs: Long): RetornoLoopbackPicker? =
        filaResultados.poll(timeoutMs, TimeUnit.MILLISECONDS)

    internal fun aguardarResultado(timeoutMs: Long): GoogleDriveAuth.PlanilhaDriveAndroid? {
        return when (val r = aguardarEvento(timeoutMs)) {
            is RetornoLoopbackPicker.Selecionada -> r.planilha
            RetornoLoopbackPicker.Cancelada, RetornoLoopbackPicker.Erro, null -> null
        }
    }

    override fun close() {
        encerrado.set(true)
        runCatching { server.close() }
    }

    private fun extrairQueryParam(caminho: String, chave: String): String {
        val query = caminho.substringAfter('?', "")
        if (query.isEmpty()) return ""
        return query.split('&')
            .firstOrNull { it.startsWith("$chave=") }
            ?.substringAfter('=')
            .orEmpty()
    }

    private fun responderHttp(
        sock: Socket,
        status: String,
        contentType: String,
        corpo: String,
        origem: String,
    ) {
        val bytes = corpo.toByteArray(Charsets.UTF_8)
        val cabecalho = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Access-Control-Allow-Origin: $origem\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = sock.getOutputStream()
        out.write(cabecalho.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }
}

/**
 * Abre o Google Picker oficial (WebView interna no app ou navegador do sistema via loopback `127.0.0.1`)
 * respeitando estritamente o escopo `drive.file`.
 */
object GoogleDrivePicker {
    private const val TIMEOUT_MS = 180_000L

    fun resolverAppIdNumerico(appId: String, clientId: String): String {
        val limpo = appId.trim()
        if (limpo.isNotEmpty() && limpo.all { it in '0'..'9' }) return limpo
        val prefixo = clientId.trim().substringBefore('-').trim()
        if (prefixo.isNotEmpty() && prefixo.all { it in '0'..'9' }) return prefixo
        return ""
    }

    fun possuiChavePicker(): Boolean =
        BuildConfig.GOOGLE_PICKER_API_KEY.isNotBlank() &&
            resolverAppIdNumerico(BuildConfig.GOOGLE_APP_ID, BuildConfig.GOOGLE_ANDROID_CLIENT_ID).isNotBlank()

    fun iniciarSessaoLocal(accessToken: String): SessaoPickerLocal {
        val appId = resolverAppIdNumerico(BuildConfig.GOOGLE_APP_ID, BuildConfig.GOOGLE_ANDROID_CLIENT_ID)
        if (BuildConfig.GOOGLE_PICKER_API_KEY.isBlank() || appId.isBlank()) {
            error(
                "Configure a chave do Google Picker e o número do projeto em config/google.local.toml " +
                    "para navegar nos arquivos do Drive.",
            )
        }
        val nonce = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce)
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).apply {
            soTimeout = 1_000
        }
        val porta = server.localPort
        val origem = "http://127.0.0.1:$porta"
        val urlAbertura = "$origem/picker?state=$state"
        val htmlPagina = construirHtmlPicker(
            accessToken = accessToken,
            apiKey = BuildConfig.GOOGLE_PICKER_API_KEY,
            appId = appId,
            state = state,
            origem = origem,
        )
        return SessaoPickerLocal(server, origem, urlAbertura, state, htmlPagina)
    }

    suspend fun escolherPlanilha(context: Context, accessToken: String): GoogleDriveAuth.PlanilhaDriveAndroid? =
        withContext(Dispatchers.IO) {
            val sessao = iniciarSessaoLocal(accessToken)
            try {
                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(sessao.urlAbertura)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
                sessao.aguardarResultado(TIMEOUT_MS)
            } finally {
                sessao.close()
            }
        }

    internal fun interpretarPayloadSelecao(corpoJson: String, stateEsperado: String): RetornoLoopbackPicker {
        val state = extrairStringJson(corpoJson, "state") ?: return RetornoLoopbackPicker.Erro
        if (state != stateEsperado) return RetornoLoopbackPicker.Erro
        if (extrairBoolJson(corpoJson, "cancelado") == true) return RetornoLoopbackPicker.Cancelada
        val id = extrairStringJson(corpoJson, "id")?.trim().orEmpty()
        val nome = extrairStringJson(corpoJson, "name")?.trim().orEmpty()
        if (id.isEmpty()) return RetornoLoopbackPicker.Erro
        return RetornoLoopbackPicker.Selecionada(
            GoogleDriveAuth.PlanilhaDriveAndroid(
                id = id,
                nome = nome.ifEmpty { id },
            ),
        )
    }

    private fun extrairBoolJson(json: String, chave: String): Boolean? {
        val m = Regex(""""${Regex.escape(chave)}"\s*:\s*(true|false)""").find(json) ?: return null
        return m.groupValues[1] == "true"
    }

    private fun extrairStringJson(json: String, chave: String): String? {
        val m = Regex(""""${Regex.escape(chave)}"\s*:\s*"((?:\\.|[^"\\])*)"""").find(json) ?: return null
        val bruto = m.groupValues[1]
        val sb = StringBuilder(bruto.length)
        var i = 0
        while (i < bruto.length) {
            val c = bruto[i]
            if (c == '\\' && i + 1 < bruto.length) {
                when (val prox = bruto[i + 1]) {
                    '"', '\\', '/' -> { sb.append(prox); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> if (i + 5 < bruto.length) {
                        bruto.substring(i + 2, i + 6).toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        i += 6
                    } else {
                        sb.append(c); i++
                    }
                    else -> { sb.append(prox); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun escJs(s: String): String = buildString(s.length + 2) {
        append('"')
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003c")
                '>' -> append("\\u003e")
                '/' -> append("\\/")
                else -> append(c)
            }
        }
        append('"')
    }

    internal fun construirHtmlPicker(
        accessToken: String,
        apiKey: String,
        appId: String,
        state: String,
        origem: String,
    ): String = """<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Obra no Bolso · Selecionar planilha</title>
<style>
  html, body { height: 100%; margin: 0; padding: 0; overflow: hidden; background: #f8fafc; color: #0f172a; font-family: system-ui, -apple-system, sans-serif; }
  .card { max-width: 520px; margin: 24px auto; background: #fff; border: 1px solid #cbd5e1; border-radius: 10px; padding: 20px; }
  h1 { margin: 0 0 8px; font-size: 18px; }
  p { margin: 0 0 12px; color: #475569; font-size: 14px; line-height: 1.5; }
  .err { color: #b91c1c; font-weight: 600; }
  button { background: #1d4ed8; color: #fff; border: 0; border-radius: 8px; padding: 10px 16px; font-size: 14px; font-weight: 600; cursor: pointer; }
  .picker-dialog-bg { display: none !important; }
  .picker-dialog { top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; border: 0 !important; box-shadow: none !important; margin: 0 !important; border-radius: 0 !important; }
  .picker-dialog-content { width: 100% !important; height: 100% !important; padding: 0 !important; }
</style>
</head>
<body>
<div class="card">
  <h1>Selecionar planilha no Google Drive</h1>
  <p id="status">Abrindo o seletor do Google Drive…</p>
  <p id="erro" class="err" style="display:none"></p>
  <button id="btn" type="button" style="display:none" onclick="abrirPicker()">Abrir seletor</button>
</div>
<script>
const TOKEN = ${escJs(accessToken)};
const API_KEY = ${escJs(apiKey)};
const APP_ID = ${escJs(appId)};
const STATE = ${escJs(state)};
const ORIGEM = ${escJs(origem)};
let jaEnviou = false;

function mostrarErro(msg) {
  const el = document.getElementById('erro');
  el.textContent = msg;
  el.style.display = 'block';
}

async function enviar(payload) {
  if (jaEnviou) return;
  jaEnviou = true;
  if (window.ObraPickerBridge) {
    try {
      if (payload.cancelado) {
        window.ObraPickerBridge.onCancel();
      } else if (payload.id) {
        window.ObraPickerBridge.onSelected(payload.id, payload.name || '');
      }
    } catch (_) {}
  }
  try {
    await fetch(ORIGEM + '/selecao', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      keepalive: true,
      body: JSON.stringify({ ...payload, state: STATE })
    });
  } catch (e) {
    if (!window.ObraPickerBridge) {
      jaEnviou = false;
      mostrarErro('Falha ao retornar seleção: ' + (e && e.message ? e.message : String(e)));
    }
  }
}

function abrirPicker() {
  try {
    if (!window.google || !google.picker) {
      mostrarErro('API do Google Picker não carregada.');
      return;
    }
    const viewMinhas = new google.picker.DocsView(google.picker.ViewId.SPREADSHEETS)
      .setMimeTypes('application/vnd.google-apps.spreadsheet')
      .setIncludeFolders(false)
      .setSelectFolderEnabled(false)
      .setMode(google.picker.DocsViewMode.LIST);
    const viewCompartilhadas = new google.picker.DocsView(google.picker.ViewId.SPREADSHEETS)
      .setMimeTypes('application/vnd.google-apps.spreadsheet')
      .setOwnedByMe(false)
      .setIncludeFolders(false)
      .setSelectFolderEnabled(false)
      .setMode(google.picker.DocsViewMode.LIST);

    const w = Math.max(320, document.documentElement.clientWidth || window.innerWidth || 360);
    const h = Math.max(420, document.documentElement.clientHeight || window.innerHeight || 560);

    let pickerRef = null;
    const picker = new google.picker.PickerBuilder()
      .setOrigin(ORIGEM)
      .setSize(w, h)
      .setOAuthToken(TOKEN)
      .setDeveloperKey(API_KEY)
      .setAppId(APP_ID)
      .enableFeature(google.picker.Feature.SUPPORT_DRIVES)
      .enableFeature(google.picker.Feature.SIMPLE_UPLOAD_DISABLED)
      .addView(viewMinhas)
      .addView(viewCompartilhadas)
      .setCallback(async (data) => {
        if (data.action === google.picker.Action.PICKED && data.docs && data.docs.length > 0) {
          const doc = data.docs[0];
          const id = doc[google.picker.Document.ID] || doc.id || '';
          const name = doc[google.picker.Document.NAME] || doc.name || '';
          document.getElementById('status').textContent = 'Planilha selecionada: ' + (name || id);
          if (pickerRef) { try { pickerRef.setVisible(false); } catch (_) {} }
          await enviar({ id, name });
        } else if (data.action === google.picker.Action.CANCEL) {
          document.getElementById('status').textContent = 'Seleção cancelada.';
          if (pickerRef) { try { pickerRef.setVisible(false); } catch (_) {} }
          await enviar({ cancelado: true });
        }
      })
      .build();
    pickerRef = picker;
    picker.setVisible(true);
  } catch (e) {
    mostrarErro('Erro ao abrir seletor: ' + (e && e.message ? e.message : String(e)));
  }
}

function onApiLoad() {
  gapi.load('picker', {
    callback: () => {
      document.getElementById('btn').style.display = 'inline-block';
      abrirPicker();
    },
    onerror: () => mostrarErro('Não foi possível carregar o Google Picker. Confira a Google Picker API e a chave.')
  });
}
</script>
<script async defer src="https://apis.google.com/js/api.js" onload="onApiLoad()" onerror="mostrarErro('Sem ligação ao Google Picker (apis.google.com).')"></script>
</body>
</html>"""
}

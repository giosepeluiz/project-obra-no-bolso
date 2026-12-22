package de.arqueirover.obranobolso.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Compartilhar
import de.arqueirover.obranobolso.core.DadosEnvio
import de.arqueirover.obranobolso.core.EnvioObra
import de.arqueirover.obranobolso.core.PassoEnvio
import de.arqueirover.obranobolso.core.RotulosEnvio
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.ToastBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val NOMES = mapOf("desenho" to R.string.envio_desenho, "equipamentos" to R.string.envio_equipamentos, "fotos" to R.string.envio_fotos, "acesso" to R.string.envio_acesso)
private val ICONES = mapOf("desenho" to Icones.Planta, "equipamentos" to Icones.BancadaEquip, "fotos" to Icones.Galeria, "acesso" to Icones.Porta)

/** Envio da obra inteira pelo WhatsApp, um passo de cada vez, com o anel que mostra quantos já foram. */
@Composable
fun TelaEnviarObra(
    db: AppDatabase,
    obra: ObraEntity,
    efetiva: ObraEntity,
    equipamentos: List<EquipamentoEntity>,
    apartamentos: List<ObraEntity>,
    onFechar: () -> Unit,
) {
    val context = LocalContext.current
    val rotulos = RotulosEnvio(
        "", stringResource(R.string.envio_item), stringResource(R.string.envio_corte),
        NOMES.mapValues { stringResource(it.value) },
    )
    val passos by produceState<List<PassoEnvio>?>(null, obra.id) {
        value = withContext(Dispatchers.IO) {
            val codigo = PreferenciasStore(context).configFlow.first().rotuloCodigo
            EnvioObra.passos(
                DadosEnvio.ler(db, obra), efetiva, equipamentos, apartamentos.map { DadosEnvio.ler(db, it) },
                RotulosEnvio(codigo, rotulos.item, rotulos.corte, rotulos.titulos),
            )
        }
    }
    ConteudoEnvio(passos, obra.id, onFechar) { arquivos, texto ->
        val copias = withContext(Dispatchers.IO) { EnvioObra.preparar(context, arquivos) }
        if (copias.isEmpty() && texto.isBlank()) null
        else if (Compartilhar.enviar(context, copias, texto)) arquivos.size - copias.size else null
    }
}

/** [enviar] devolve quantos arquivos ficaram de fora, ou nulo se o WhatsApp não abriu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConteudoEnvio(
    passos: List<PassoEnvio>?,
    chave: String,
    onFechar: () -> Unit,
    enviar: suspend (List<de.arqueirover.obranobolso.core.ArquivoEnvio>, String) -> Int?,
) {
    val scope = rememberCoroutineScope()
    val copiador = LocalClipboardManager.current
    // Quantas partes de cada passo já foram; guardado porque o Android pode fechar o app enquanto se está no WhatsApp.
    var idas by rememberSaveable(chave) { mutableStateOf(arrayListOf(0, 0, 0, 0)) }
    var ocupado by remember { mutableStateOf<String?>(null) }
    val msgErro = stringResource(R.string.envio_erro)
    val msgFaltando = stringResource(R.string.envio_faltando)
    val msgCopiada = stringResource(R.string.envio_mensagem_copiada)
    fun idasDe(p: PassoEnvio) = idas[EnvioObra.PASSOS.indexOf(p.id)]
    fun feito(p: PassoEnvio) = idasDe(p) >= p.partes
    val validos = passos.orEmpty().filter { it.existe }
    val feitos = validos.count(::feito)
    val proximo = validos.firstOrNull { !feito(it) }
    BackHandler(onBack = onFechar)

    fun mandar(p: PassoEnvio) {
        if (ocupado != null) return
        val parte = if (feito(p)) 0 else idasDe(p)
        ocupado = p.id
        scope.launch {
            try {
                val texto = if (parte == 0) p.texto else ""
                // Com vários arquivos, o WhatsApp às vezes ignora a mensagem: fica pronta para colar.
                if (texto.isNotEmpty()) copiador.setText(AnnotatedString(texto))
                val fora = runCatching { enviar(p.parte(parte), texto) }.getOrNull()
                if (fora == null) {
                    ToastBus.aviso(msgErro)
                    return@launch
                }
                idas = ArrayList(idas).also { it[EnvioObra.PASSOS.indexOf(p.id)] = parte + 1 }
                if (fora > 0) ToastBus.aviso(msgFaltando.replace("{n}", "$fora"))
                else if (texto.isNotEmpty() && p.arquivos.isNotEmpty()) ToastBus.mostrar(msgCopiada)
            } finally {
                ocupado = null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.envio_titulo), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onFechar) { Icon(Icones.Esq, stringResource(R.string.comum_voltar)) } },
            )
        },
    ) { margem ->
        Column(
            Modifier.fillMaxSize().padding(margem).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (passos == null) {
                Text(stringResource(R.string.comum_carregando))
                return@Column
            }
            CartaoProgresso(
                feitos, validos.size,
                rotulo = "WhatsApp",
                titulo = when {
                    validos.isEmpty() -> stringResource(R.string.envio_nada)
                    proximo != null -> stringResource(R.string.envio_passo).replace("{n}", "${feitos + 1}").replace("{t}", "${validos.size}")
                    else -> stringResource(R.string.envio_tudo)
                },
                detalhe = stringResource(R.string.envio_explica),
            )
            passos.forEach { p -> LinhaPassoEnvio(p, idasDe(p), p.existe && feito(p), p === proximo, ocupado) { mandar(p) } }
        }
    }
}

@Composable
private fun LinhaPassoEnvio(p: PassoEnvio, ida: Int, feito: Boolean, proximo: Boolean, ocupado: String?, onEnviar: () -> Unit) {
    val nome = stringResource(NOMES.getValue(p.id))
    Surface(
        Modifier.fillMaxWidth().alpha(if (p.existe) 1f else 0.45f),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (proximo) 2.dp else 1.dp, if (proximo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (feito) Icones.Certo else ICONES.getValue(p.id), null, Modifier.size(24.dp), tint = if (feito) VERDE else MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(nome, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val quantos = when {
                        !p.existe -> stringResource(R.string.envio_nao_tem)
                        p.arquivos.isEmpty() -> stringResource(R.string.envio_so_texto)
                        p.arquivos.size == 1 -> stringResource(R.string.envio_um_arquivo)
                        else -> stringResource(R.string.envio_n_arquivos).replace("{n}", "${p.arquivos.size}")
                    }
                    Text(
                        if (feito) "$quantos · ${stringResource(R.string.envio_enviado)}" else quantos,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (p.existe) {
                val rotulo = when {
                    ocupado == p.id -> stringResource(R.string.envio_preparando)
                    feito -> stringResource(R.string.envio_de_novo)
                    p.partes > 1 -> stringResource(R.string.envio_enviar_parte).replace("{n}", "${ida + 1}").replace("{t}", "${p.partes}")
                    else -> stringResource(R.string.envio_enviar)
                }
                val conteudo: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    if (ocupado == p.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icones.Mandar, null, Modifier.size(18.dp))
                    Text(rotulo, Modifier.padding(start = 8.dp))
                }
                val m = Modifier.fillMaxWidth().semantics { contentDescription = "$rotulo: $nome" }
                if (proximo) Button(onEnviar, m, enabled = ocupado == null, content = conteudo)
                else OutlinedButton(onEnviar, m, enabled = ocupado == null, content = conteudo)
            }
        }
    }
}

package de.arqueirover.obranobolso.ui.telas

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.BuildConfig
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.ui.tema.AzulJeans
import de.arqueirover.obranobolso.ui.tema.SpaceGroteskFamily

@Composable
fun SobreScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copiado by remember { mutableStateOf(false) }

    val ehBeta = BuildConfig.VERSION_NAME.startsWith("0.")
    val versaoLinha = if (ehBeta) {
        stringResource(R.string.app_versao_beta_fmt).replace("{versao}", BuildConfig.VERSION_NAME)
    } else {
        stringResource(R.string.app_versao_fmt).replace("{versao}", BuildConfig.VERSION_NAME)
    }

    val infoTecnicas = remember {
        """
        ${BuildConfig.APPLICATION_ID} · $versaoLinha
        Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        ${Build.MANUFACTURER} ${Build.MODEL}
        Licença: MIT
        """.trimIndent()
    }

    fun abrirUrlSegura(url: String) {
        if (!url.startsWith("https://") && !url.startsWith("mailto:")) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Cabeçalho padrão (PADROES §6.3)
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.android_foreground),
                contentDescription = stringResource(R.string.app_nome),
                modifier = Modifier
                    .size(64.dp)
                    .background(AzulJeans, RoundedCornerShape(14.dp))
                    .padding(4.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Obra ") }
                            withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append("no ") }
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Bolso") }
                        },
                        fontFamily = SpaceGroteskFamily,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (ehBeta) {
                        Box(
                            modifier = Modifier
                                .background(AzulJeans.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                .border(1.dp, AzulJeans.copy(alpha = 0.30f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.app_beta),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = versaoLinha,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.sobre_descricao),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // Autoria e 4 cartões de contato em 1 coluna (PADROES §6.4 / §6.2)
        Text(
            text = stringResource(R.string.sobre_autoria),
            style = MaterialTheme.typography.bodyMedium,
        )

        val contatos = listOf(
            Triple(stringResource(R.string.sobre_contato_instagram), "@giosepeluiz", "https://instagram.com/giosepeluiz"),
            Triple(stringResource(R.string.sobre_contato_github), "giosepeluiz", "https://github.com/giosepeluiz"),
            Triple(stringResource(R.string.sobre_contato_facebook), "giosepeluiz", "https://facebook.com/giosepeluiz"),
            Triple(stringResource(R.string.sobre_contato_email), "contato@arqueirover.de", "mailto:contato@arqueirover.de"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            contatos.forEachIndexed { idx, (rotulo, valor, url) ->
                Surface(
                    onClick = { abrirUrlSegura(url) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconeContatoVetorial(indice = idx, cor = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = rotulo,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = valor,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // Serviços usados (etiquetas SEMPRE)
        Text(
            text = stringResource(R.string.sobre_servicos),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val servicos = listOf(
            "Google Drive API (drive.file)" to stringResource(R.string.sobre_servico_drive_desc),
            "Google Sheets API (readonly)" to stringResource(R.string.sobre_servico_sheets_desc),
            "Google Picker" to stringResource(R.string.sobre_servico_picker_desc),
            "OpenStreetMap / Nominatim" to stringResource(R.string.sobre_servico_osm_desc),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            servicos.forEach { (nome, desc) ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(nome, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .background(AzulJeans.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                .border(1.dp, AzulJeans.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.sobre_servicos_sempre),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Privacidade
        Text(
            text = stringResource(R.string.sobre_privacidade),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.privacidade_resumo),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
            )
        }

        // Informações técnicas + botão copiar (>= 48 dp)
        Text(
            text = stringResource(R.string.sobre_info_tecnicas),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = infoTecnicas,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(infoTecnicas))
                copiado = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            colors = ButtonDefaults.outlinedButtonColors(),
        ) {
            Text(
                text = if (copiado) {
                    stringResource(R.string.comum_copiado)
                } else {
                    stringResource(R.string.sobre_copiar_tecnicas)
                }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun IconeContatoVetorial(indice: Int, cor: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val stroke = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        when (indice) {
            0 -> {
                // Instagram
                drawRoundRect(
                    color = cor,
                    topLeft = Offset(w * 0.12f, h * 0.12f),
                    size = Size(w * 0.76f, h * 0.76f),
                    cornerRadius = CornerRadius(w * 0.2f, h * 0.2f),
                    style = stroke,
                )
                drawCircle(color = cor, radius = w * 0.18f, style = stroke)
            }
            1 -> {
                // GitHub
                drawCircle(color = cor, radius = w * 0.36f, style = stroke)
                drawLine(cor, Offset(w * 0.35f, h * 0.78f), Offset(w * 0.35f, h * 0.52f), strokeWidth = 3f)
                drawLine(cor, Offset(w * 0.65f, h * 0.78f), Offset(w * 0.65f, h * 0.52f), strokeWidth = 3f)
            }
            2 -> {
                // Facebook
                val p = Path().apply {
                    moveTo(w * 0.65f, h * 0.15f)
                    lineTo(w * 0.50f, h * 0.15f)
                    lineTo(w * 0.50f, h * 0.85f)
                    moveTo(w * 0.34f, h * 0.48f)
                    lineTo(w * 0.68f, h * 0.48f)
                }
                drawPath(p, color = cor, style = stroke)
            }
            else -> {
                // E-mail
                drawRoundRect(
                    color = cor,
                    topLeft = Offset(w * 0.08f, h * 0.2f),
                    size = Size(w * 0.84f, h * 0.6f),
                    cornerRadius = CornerRadius(w * 0.08f, h * 0.08f),
                    style = stroke,
                )
                val p = Path().apply {
                    moveTo(w * 0.1f, h * 0.24f)
                    lineTo(w * 0.5f, h * 0.55f)
                    lineTo(w * 0.9f, h * 0.24f)
                }
                drawPath(p, color = cor, style = stroke)
            }
        }
    }
}

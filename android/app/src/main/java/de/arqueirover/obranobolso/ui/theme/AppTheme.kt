package de.arqueirover.obranobolso.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.arqueirover.obranobolso.R
import java.util.Locale

val AzulJeans = Color(0xFF1F3A5F)
val AzulJeansClaro = Color(0xFF7BA4D9)
val AmareloObra = Color(0xFFF2B705)
val BegeFundo = Color(0xFFF4F1EA)
val GrafiteFundo = Color(0xFF181B20)
val GrafiteSuperficie = Color(0xFF22262D)
val TintaEscura = Color(0xFF15191E)
val VerdeOk = Color(0xFF1E7A46)
val VermelhoErro = Color(0xFFB42318)

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

private val EsquemaClaro = lightColorScheme(
    primary = AzulJeans,
    onPrimary = Color.White,
    secondary = AmareloObra,
    onSecondary = TintaEscura,
    // Chips e seleções: o azul claro do PC (--status-info-bg), nunca o roxo padrão do Material.
    secondaryContainer = Color(0xFFE8EEF6),
    onSecondaryContainer = AzulJeans,
    primaryContainer = Color(0xFFE8EEF6),
    onPrimaryContainer = AzulJeans,
    tertiary = AzulJeans,
    background = BegeFundo,
    onBackground = TintaEscura,
    surface = Color.White,
    onSurface = TintaEscura,
    surfaceVariant = Color(0xFFECE9E1),
    onSurfaceVariant = Color(0xFF525A66),
    outline = Color(0xFFD7D3C9),
    outlineVariant = Color(0xFFC9C3B6),
    error = VermelhoErro,
    // Camadas elevadas (menus, diálogos, folhas): sempre distintas do fundo bege e dos cartões.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF6),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    // Cartões (Card) usam esta cor: branco para se destacar do fundo bege.
    surfaceContainerHighest = Color.White,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE6E2D8),
)

private val EsquemaEscuro = darkColorScheme(
    primary = AzulJeansClaro,
    onPrimary = Color(0xFF0F1722),
    secondary = AmareloObra,
    onSecondary = TintaEscura,
    secondaryContainer = Color(0xFF1D2C3F),
    onSecondaryContainer = AzulJeansClaro,
    primaryContainer = Color(0xFF1D2C3F),
    onPrimaryContainer = AzulJeansClaro,
    tertiary = AzulJeansClaro,
    background = GrafiteFundo,
    onBackground = Color(0xFFF0F2F5),
    surface = GrafiteSuperficie,
    onSurface = Color(0xFFF0F2F5),
    surfaceVariant = Color(0xFF2B3039),
    onSurfaceVariant = Color(0xFFA9B2C0),
    outline = Color(0xFF353B45),
    outlineVariant = Color(0xFF4A5260),
    error = Color(0xFFF97066),
    // No escuro, cada camada acima fica um pouco mais clara, para menus não sumirem na tela.
    surfaceContainerLowest = Color(0xFF14171B),
    surfaceContainerLow = Color(0xFF1E2228),
    surfaceContainer = Color(0xFF282C34),
    surfaceContainerHigh = Color(0xFF30353E),
    surfaceContainerHighest = Color(0xFF383E48),
    surfaceBright = Color(0xFF383E48),
    surfaceDim = Color(0xFF14171B),
)

fun fatorFonte(chave: String): Float = when (chave) {
    "pequeno" -> 0.875f
    "grande" -> 1.15f
    "muito_grande" -> 1.30f
    else -> 1.0f
}

private fun tipografiaEscalada(fator: Float): Typography {
    val base = Typography()
    return base.copy(
        titleLarge = base.titleLarge.copy(fontSize = (20 * fator).sp),
        titleMedium = base.titleMedium.copy(fontSize = (16 * fator).sp),
        bodyLarge = base.bodyLarge.copy(fontSize = (15 * fator).sp),
        bodyMedium = base.bodyMedium.copy(fontSize = (14 * fator).sp),
        bodySmall = base.bodySmall.copy(fontSize = (12 * fator).sp),
        labelLarge = base.labelLarge.copy(fontSize = (14 * fator).sp),
        labelMedium = base.labelMedium.copy(fontSize = (12 * fator).sp),
    )
}

/** Raio único para botões, botões de ícone e chips — evita misturar pílula/bola com cantos retos. */
val FormaBotao = RoundedCornerShape(10.dp)

private val FormasObra = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = FormaBotao,
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

@Composable
fun ObraNoBolsoTheme(
    tema: String,
    fonte: String,
    content: @Composable () -> Unit,
) {
    val escuro = when (tema) {
        "escuro" -> true
        "claro" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (escuro) EsquemaEscuro else EsquemaClaro,
        typography = tipografiaEscalada(fatorFonte(fonte)),
        shapes = FormasObra,
        content = content,
    )
}

fun contextoComIdioma(base: Context, codigo: String): Context {
    val locale = when (codigo) {
        "pt-PT" -> Locale("pt", "PT")
        "en-GB" -> Locale("en", "GB")
        "es-ES" -> Locale("es", "ES")
        else -> Locale("pt", "BR")
    }
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    return base.createConfigurationContext(config)
}

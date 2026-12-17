package de.arqueirover.obranobolso.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Velocidade de todas as animações da app; zero desliga-as. */
object EscalaMovimento : MotionDurationScale {
    @Volatile
    var fator = 1f
    override val scaleFactor get() = fator
}

/** O conteúdo entra a subir e a clarear sempre que [chave] muda. */
@Composable
fun Modifier.entrada(chave: Any): Modifier {
    val progresso = remember(chave) { Animatable(0f) }
    LaunchedEffect(chave) { progresso.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        alpha = progresso.value
        translationY = (1f - progresso.value) * 12.dp.toPx()
    }
}

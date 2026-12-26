package pt.umaia.nutridespensa.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.ui.theme.Nd
import kotlin.math.sin

/** Tempo mínimo do ecrã de arranque: o suficiente para a leitura do código de barras acabar. */
const val SPLASH_MILLIS = 1200L

/**
 * Arranque da app: página branca com a logo. A logo está no mesmo sítio e tamanho do ecrã de abertura
 * do Android, por isso não salta. Uma linha “lê” o código de barras do frasco e aparece o nome.
 */
@Composable
fun SplashScreen(note: String? = null) {
    val scan = remember { Animatable(0f) }
    val name = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { name.animateTo(1f, tween(300, delayMillis = 250)) }
        scan.animateTo(1f, tween(750, delayMillis = 250, easing = FastOutSlowInEasing))
    }
    Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.ic_logo), contentDescription = null,
            modifier = Modifier.size(288.dp).drawWithContent {
                drawContent()
                val p = scan.value
                if (p > 0f && p < 1f) {
                    // Medidas da logo, que tem 108 de lado: o frasco vai de 45 a 83 na vertical.
                    val u = size.width / 108f
                    val y = (43f + 42f * p) * u
                    drawLine(Nd.Orange, Offset(30f * u, y), Offset(78f * u, y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                        alpha = sin(p * Math.PI).toFloat())
                }
            },
        )
        Column(Modifier.offset(y = 118.dp).graphicsLayer { alpha = name.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NutriDespensa", style = MaterialTheme.typography.headlineMedium)
            Text("A tua despensa, as tuas metas", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Nd.Muted, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 64.dp))
    }
}

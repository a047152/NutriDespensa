package pt.umaia.nutridespensa.ui.screens

import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.umaia.nutridespensa.R
import pt.umaia.nutridespensa.ui.theme.Nd

/** Tempo mínimo do ecrã de arranque: o suficiente para se ver a logo e ler o nome. */
const val SPLASH_MILLIS = 1200L

/**
 * Arranque da app: página branca com a logo. A logo está no mesmo sítio e tamanho do ecrã de abertura
 * do Android, por isso não salta. A seguir aparece o nome.
 */
@Composable
fun SplashScreen(note: String? = null) {
    val name = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        name.animateTo(1f, tween(300, delayMillis = 250))
    }
    Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.ic_logo), contentDescription = null,
            modifier = Modifier.size(150.dp),
        )
        Column(Modifier.offset(y = 104.dp).graphicsLayer { alpha = name.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NutriDespensa", style = MaterialTheme.typography.headlineMedium)
            Text("A tua despensa, as tuas metas", style = MaterialTheme.typography.bodySmall, color = Nd.Muted)
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Nd.Muted, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 64.dp))
    }
}

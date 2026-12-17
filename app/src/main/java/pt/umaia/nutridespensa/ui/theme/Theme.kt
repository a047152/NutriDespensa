package pt.umaia.nutridespensa.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Tema da NutriDespensa, com as cores do documento de design.
 * Não usa as cores dinâmicas do Android (Material You), para a app ter sempre o aspeto planeado,
 * e só existe em modo claro, como no desenho.
 */
private val Colors = lightColorScheme(
    primary = Nd.Green,
    onPrimary = Color.White,
    primaryContainer = Nd.GreenSoft,
    onPrimaryContainer = Nd.GreenDark,
    secondary = Nd.GreenDark,
    onSecondary = Color.White,
    secondaryContainer = Nd.GreenSoft,
    onSecondaryContainer = Nd.GreenDark,
    tertiary = Nd.Muted,
    background = Color.White,
    onBackground = Nd.Ink,
    surface = Color.White,
    onSurface = Nd.Ink,
    surfaceVariant = Nd.Box,
    onSurfaceVariant = Nd.Muted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Nd.Page,
    surfaceContainerHighest = Nd.Box,
    outline = Nd.Border,
    outlineVariant = Nd.Divider,
    error = Nd.Orange,
    onError = Color.White,
    errorContainer = Nd.OrangeBg,
    onErrorContainer = Nd.OrangeText,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun NutriDespensaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Typography, shapes = AppShapes, content = content)
}

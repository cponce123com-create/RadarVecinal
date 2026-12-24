package pe.miradar.vecinal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Rojo reservado para emergencias: no se usa en ningún otro botón. */
val PanicRed = Color(0xFFD32029)

private val Navy = Color(0xFF0C1F4C)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5FE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE8FF),
    onPrimaryContainer = Navy,
    secondaryContainer = Color(0xFFDDE8FF),
    onSecondaryContainer = Navy,
    background = Color(0xFFF4F6FB),
    onBackground = Navy,
    surface = Color(0xFFF4F6FB),
    onSurface = Navy,
    surfaceVariant = Color(0xFFE6EAF3),
    onSurfaceVariant = Color(0xFF4B5876),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE6EAF3),
    outline = Color(0xFF7A86A1),
    outlineVariant = Color(0xFFD3DAE8),
    error = PanicRed,
    errorContainer = Color(0xFFFFE1E0),
    onErrorContainer = Color(0xFF6B0D12),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FB2FF),
    onPrimary = Color(0xFF07225F),
    primaryContainer = Color(0xFF1C3B80),
    onPrimaryContainer = Color(0xFFDDE8FF),
    secondaryContainer = Color(0xFF1C3B80),
    onSecondaryContainer = Color(0xFFDDE8FF),
    background = Color(0xFF0A0F1C),
    onBackground = Color(0xFFE6EAF5),
    surface = Color(0xFF0A0F1C),
    onSurface = Color(0xFFE6EAF5),
    surfaceVariant = Color(0xFF1E2740),
    onSurfaceVariant = Color(0xFFAAB5CF),
    surfaceContainerLowest = Color(0xFF070B15),
    surfaceContainerLow = Color(0xFF121A2D),
    surfaceContainer = Color(0xFF121A2D),
    surfaceContainerHigh = Color(0xFF19233A),
    surfaceContainerHighest = Color(0xFF1E2740),
    outline = Color(0xFF7D89A6),
    outlineVariant = Color(0xFF2A3552),
    error = Color(0xFFFF8A86),
    errorContainer = Color(0xFF5C1418),
    onErrorContainer = Color(0xFFFFE1E0),
)

@Composable
fun RadarTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
    shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp),
    ),
    content = content,
)

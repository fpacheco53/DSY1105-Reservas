package com.example.dsy1105_reservas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Turquesa80,
    onPrimary = Color(0xFF00363D),
    primaryContainer = TurquesaContenedor80,
    onPrimaryContainer = TurquesaSobreContenedor80,
    secondary = Marino80,
    onSecondary = Color(0xFF122660),
    secondaryContainer = MarinoContenedor80,
    onSecondaryContainer = MarinoSobreContenedor80,
    tertiary = Ambar80,
    onTertiary = Color(0xFF402D00),
    tertiaryContainer = AmbarContenedor80,
    onTertiaryContainer = AmbarSobreContenedor80,
    background = Fondo80,
    onBackground = Color(0xFFDEE3E5),
    surface = Fondo80,
    onSurface = Color(0xFFDEE3E5),
    surfaceVariant = SuperficieVariante80,
    onSurfaceVariant = Color(0xFFBFC8CA),
    outline = Contorno80,
    surfaceContainerLowest = Color(0xFF090F10),
    surfaceContainerLow = Color(0xFF161D1E),
    surfaceContainer = Color(0xFF1A2122),
    surfaceContainerHigh = Color(0xFF252B2D),
    surfaceContainerHighest = Color(0xFF303638)
)

private val LightColorScheme = lightColorScheme(
    primary = Turquesa40,
    onPrimary = Color.White,
    primaryContainer = TurquesaContenedor40,
    onPrimaryContainer = TurquesaSobreContenedor40,
    secondary = Marino40,
    onSecondary = Color.White,
    secondaryContainer = MarinoContenedor40,
    onSecondaryContainer = MarinoSobreContenedor40,
    tertiary = Ambar40,
    onTertiary = Color.White,
    tertiaryContainer = AmbarContenedor40,
    onTertiaryContainer = AmbarSobreContenedor40,
    background = Fondo40,
    onBackground = Color(0xFF171D1E),
    surface = Fondo40,
    onSurface = Color(0xFF171D1E),
    surfaceVariant = SuperficieVariante40,
    onSurfaceVariant = Color(0xFF3F484A),
    outline = Contorno40,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEFF5F6),
    surfaceContainer = Color(0xFFE9EFF0),
    surfaceContainerHigh = Color(0xFFE3E9EA),
    surfaceContainerHighest = Color(0xFFDEE3E5)
)

@Composable
fun MpazTicketTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Se desactiva el color dinámico para mantener la identidad visual del colegio.
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}

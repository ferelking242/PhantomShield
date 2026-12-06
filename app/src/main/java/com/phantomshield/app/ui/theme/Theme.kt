package com.phantomshield.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkScheme = darkColorScheme(
    primary = Indigo,
    onPrimary = Color(0xFF14092B),
    primaryContainer = IndigoDeep,
    onPrimaryContainer = Color(0xFFEDE7FF),
    secondary = Indigo,
    onSecondary = Color(0xFF120A2E),
    secondaryContainer = Color(0xFF1E1B2E),
    onSecondaryContainer = Color(0xFFE7E3FF),
    tertiary = Color(0xFF9A9AA8),
    onTertiary = Color(0xFF14141A),
    background = Ink,
    onBackground = TextPrimaryDark,
    surface = InkElevated,
    onSurface = TextPrimaryDark,
    surfaceVariant = InkSurface,
    onSurfaceVariant = TextSecondaryDark,
    outline = InkOutline,
    outlineVariant = Color(0xFF241E3F),
    error = Coral,
    onError = Color(0xFF2A0808),
    errorContainer = Color(0xFF5A1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceTint = Indigo
)

private val LightScheme = lightColorScheme(
    primary = IndigoDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4DBFF),
    onPrimaryContainer = Color(0xFF1B0B4D),
    secondary = IndigoDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7E3FF),
    onSecondaryContainer = Color(0xFF1B1340),
    tertiary = Color(0xFF5A5A66),
    onTertiary = Color.White,
    background = Paper,
    onBackground = TextPrimaryLight,
    surface = PaperElevated,
    onSurface = TextPrimaryLight,
    surfaceVariant = PaperSurface,
    onSurfaceVariant = TextSecondaryLight,
    outline = PaperOutline,
    error = Color(0xFFB3261E),
    onError = Color.White,
    surfaceTint = IndigoDeep
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PhantomShieldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkScheme
        else -> LightScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}

package com.calc3d.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Orange = Color(0xFFE65100)
val Positive = Color(0xFF2E7D32)
val PositiveDark = Color(0xFF81C784)

private val Light = lightColorScheme(
    primary = Orange, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC8), onPrimaryContainer = Color(0xFF341100),
    secondary = Color(0xFF765848), secondaryContainer = Color(0xFFFFDBC8),
    tertiary = Color(0xFF00696E), tertiaryContainer = Color(0xFF6FF6FE),
    background = Color(0xFFFFFBF8), surface = Color(0xFFFFFBF8),
)

// Fundo preto puro: economiza bateria no AMOLED do S25 Ultra
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB68E), onPrimary = Color(0xFF552000),
    primaryContainer = Color(0xFF793000), onPrimaryContainer = Color(0xFFFFDBC8),
    secondary = Color(0xFFE6BEAA), tertiary = Color(0xFF4CD9E2),
    background = Color.Black, surface = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF111111),
    surfaceContainer = Color(0xFF171717), surfaceContainerHigh = Color(0xFF1F1F1F),
    surfaceContainerHighest = Color(0xFF2A2A2A),
)

private val Base = Typography()
private val AppTypography = Typography(
    displaySmall = Base.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
)

val HeroNumber = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold)

@Composable
fun Calc3DTheme(themeMode: Int, dynamic: Boolean, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> {
            val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (dark) d.copy(background = Color.Black, surface = Color.Black) else d
        }
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
}

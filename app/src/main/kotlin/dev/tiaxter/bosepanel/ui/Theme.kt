package dev.tiaxter.bosepanel.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.tiaxter.bosepanel.R

/** Material 3 Expressive con i colori dinamici del telefono. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    MaterialExpressiveTheme(
        colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
        motionScheme = MotionScheme.expressive(),
        typography = PanelTypography,
        content = content,
    )
}

/** Sfondo della schermata e dei pannelli. */
val pageColor: Color
    @Composable get() = with(MaterialTheme.colorScheme) { if (isSystemInDarkTheme()) surface else surfaceContainer }

/** Schede appoggiate sullo sfondo. */
val cardColor: Color
    @Composable get() = with(MaterialTheme.colorScheme) { if (isSystemInDarkTheme()) surfaceContainer else surfaceBright }

/**
 * Sfondo e testo dello stato "connesse". Verde fisso e freddo: con i colori dinamici cambierebbe
 * significato, e con una palette verde si confonderebbe con i pulsanti.
 */
val connectedColors: Pair<Color, Color>
    @Composable get() =
        if (isSystemInDarkTheme()) Pair(Color(0xFF16382B), Color(0xFF9DDBB9)) else Pair(Color(0xFFC3EFD3), Color(0xFF0B5132))

private val GoogleSans = FontFamily(
    Font(R.font.google_sans_flex_regular, FontWeight.Normal),
    Font(R.font.google_sans_flex_medium, FontWeight.Medium),
    Font(R.font.google_sans_flex_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, spacing: Int = 0) = TextStyle(
    fontFamily = GoogleSans,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
)

private val PanelTypography = Typography(
    displayMedium = style(45, 52, spacing = -1),
    headlineLarge = style(36, 44),
    headlineMedium = style(28, 34),
    headlineSmall = style(24, 32),
    titleLarge = style(20, 24),
    titleMedium = style(16, 24),
    bodyLarge = style(16, 24),
    bodyMedium = style(14, 20),
    bodySmall = style(12, 16),
    labelLarge = style(14, 20),
)

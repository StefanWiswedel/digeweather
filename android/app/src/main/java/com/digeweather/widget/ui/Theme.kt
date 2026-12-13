package com.digeweather.widget.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.digeweather.widget.R

/** Colours from the web dashboard's CSS variables. */
object Pal {
    val bgBase = Color(0xFF1A1714)
    val bgSurface = Color(0xFF211E19)
    val bgRaised = Color(0xFF2A2620)
    val bgOverlay = Color(0xFF332E27)

    val borderDim = Color(0x0FD2BEA0)
    val borderSubtle = Color(0x1AD2BEA0)
    val grid = Color(0x08D2BEA0)

    val textPrimary = Color(0xFFEDE6DB)
    val textSecondary = Color(0xFFA89F93)
    val textTertiary = Color(0xFF7A7168)
    val textGhost = Color(0xFF514A42)

    val accent = Color(0xFFC8A46E)
    val temp = accent
    val humidity = Color(0xFF8AABB5)
    val wind = Color(0xFF9AB07D)
    val rain = Color(0xFF7E9EB5)
    val gust = Color(0xFFB5A08A)

    val ok = Color(0xFF8AAB7D)
    val err = Color(0xFFC47A6E)
    val warn = accent
}

val Fraunces = FontFamily(
    Font(R.font.fraunces_light, FontWeight.Light),
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
    Font(R.font.fraunces_display, FontWeight.Bold),
)

val Newsreader = FontFamily(
    Font(R.font.newsreader_light, FontWeight.Light),
    Font(R.font.newsreader_regular, FontWeight.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium),
    Font(R.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic),
)

fun display(size: TextUnit, weight: FontWeight = FontWeight.Medium, color: Color = Pal.textPrimary) =
    TextStyle(fontFamily = Fraunces, fontWeight = weight, fontSize = size, color = color)

fun body(size: TextUnit, color: Color = Pal.textTertiary, weight: FontWeight = FontWeight.Normal, italic: Boolean = false) =
    TextStyle(
        fontFamily = Newsreader, fontWeight = weight, fontSize = size, color = color,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        lineHeight = size * 1.35f,
    )

@Composable
fun DigeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Pal.accent,
            onPrimary = Pal.bgBase,
            secondary = Pal.accent,
            background = Pal.bgBase,
            onBackground = Pal.textPrimary,
            surface = Pal.bgSurface,
            onSurface = Pal.textPrimary,
            surfaceVariant = Pal.bgRaised,
            onSurfaceVariant = Pal.textSecondary,
            surfaceContainer = Pal.bgSurface,
            outline = Pal.borderSubtle,
        ),
        typography = MaterialTheme.typography.copy(
            bodyLarge = body(16.sp, Pal.textPrimary),
            bodyMedium = body(14.sp, Pal.textPrimary),
            labelMedium = body(12.sp, Pal.textSecondary),
        ),
        content = content,
    )
}

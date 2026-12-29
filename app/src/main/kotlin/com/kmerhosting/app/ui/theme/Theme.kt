package com.kmerhosting.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.kmerhosting.shared.account.Tone

/** Colors of the KmerHosting design system. Names follow the approved screens. */
@Immutable
data class KhColors(
    val dark: Boolean,
    val bg: Color,
    /** Panels. */
    val l1: Color,
    /** Fields and rows inside a panel. */
    val l2: Color,
    val t1: Color,
    val t2: Color,
    val t3: Color,
    val line: Color,
    val field: Color,
    val brand: Color,
    val link: Color,
    val tint: Color,
    /** Text on [tint]. */
    val onTint: Color,
    val ok: Color,
    val warn: Color,
    val err: Color,
    /** Red for text. */
    val errText: Color,
    /** Destructive button. */
    val danger: Color,
    val off: Color,
    val skeleton: Color,
    val shine: Color,
    val track: Color,
    val toast: Color,
    val myMessage: Color,
    val socialFill: Color,
    val socialLine: Color,
    val socialText: Color,
) {
    fun of(tone: Tone): Color = when (tone) {
        Tone.Ok -> ok
        Tone.Info -> link
        Tone.Warn -> warn
        Tone.Error -> err
        Tone.Off -> off
    }
}

val LightColors = KhColors(
    dark = false,
    bg = Color(0xFFFFFFFF), l1 = Color(0xFFF4F4F4), l2 = Color(0xFFFFFFFF),
    t1 = Color(0xFF161616), t2 = Color(0xFF525252), t3 = Color(0xFF6F6F6F),
    line = Color(0xFFE0E0E0), field = Color(0xFFC6C6C6),
    brand = Color(0xFF1A73E8), link = Color(0xFF1A73E8), tint = Color(0xFFE8F0FE), onTint = Color(0xFF1A73E8),
    ok = Color(0xFF24A148), warn = Color(0xFFF1C21B), err = Color(0xFFDA1E28), errText = Color(0xFFDA1E28), danger = Color(0xFFDA1E28), off = Color(0xFF8D8D8D),
    skeleton = Color(0xFFE0E0E0), shine = Color(0x8CFFFFFF), track = Color(0x1F161616), toast = Color(0xFFFFFFFF), myMessage = Color(0xFFE8F0FE),
    socialFill = Color(0xFFFFFFFF), socialLine = Color(0xFF747775), socialText = Color(0xFF1F1F1F),
)

val DarkColors = KhColors(
    dark = true,
    bg = Color(0xFF161616), l1 = Color(0xFF262626), l2 = Color(0xFF393939),
    t1 = Color(0xFFF4F4F4), t2 = Color(0xFFC6C6C6), t3 = Color(0xFFA8A8A8),
    line = Color(0xFF393939), field = Color(0xFF525252),
    brand = Color(0xFF1A73E8), link = Color(0xFF8AB4F8), tint = Color(0xFF174EA6), onTint = Color(0xFFD2E3FC),
    ok = Color(0xFF42BE65), warn = Color(0xFFF1C21B), err = Color(0xFFFA4D56), errText = Color(0xFFFF8389), danger = Color(0xFFDA1E28), off = Color(0xFF8D8D8D),
    skeleton = Color(0xFF393939), shine = Color(0x73161616), track = Color(0x1FF4F4F4), toast = Color(0xFF393939), myMessage = Color(0xFF1F3A66),
    socialFill = Color(0xFF131314), socialLine = Color(0xFF8E918F), socialText = Color(0xFFE3E3E3),
)

@Immutable
data class KhFonts(val sans: FontFamily, val mono: FontFamily)

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalFonts = staticCompositionLocalOf { KhFonts(FontFamily.SansSerif, FontFamily.Monospace) }

/** Background of the fields: the page, or the page color inside a panel or a sheet. */
val kh: KhColors
    @Composable @ReadOnlyComposable get() = LocalColors.current

@Composable
fun KhTheme(dark: Boolean, fonts: KhFonts, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalColors provides if (dark) DarkColors else LightColors, LocalFonts provides fonts, content = content)
}

/** Always dark, for the terminal. */
@Composable
fun DarkSurface(content: @Composable () -> Unit) = CompositionLocalProvider(LocalColors provides DarkColors, content = content)

package app.ammusic.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Immutable
data class Accent(val light: Color, val dark: Color) {
    fun on(dark: Boolean): Color = if (dark) this.dark else light
}

val AccentChoices = listOf(
    Accent(Color(0xFFFA2D48), Color(0xFFFF375F)),
    Accent(Color(0xFFFF9500), Color(0xFFFF9F0A)),
    Accent(Color(0xFFE8A900), Color(0xFFFFD60A)),
    Accent(Color(0xFF34C759), Color(0xFF30D158)),
    Accent(Color(0xFF007AFF), Color(0xFF0A84FF)),
    Accent(Color(0xFFAF52DE), Color(0xFFBF5AF2)),
)

@Immutable
data class AmColors(
    val background: Color,
    val sidebar: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val glass: Color,
    val hover: Color,
    val selection: Color,
    val isDark: Boolean,
)

object AmGround {
    val Dark = Color(0xFF1C1C1E)
    val Light = Color(0xFFFCFCFD)
    val DarkInk = Color(0xFFF5F5F7)
    val LightInk = Color(0xFF1D1D1F)
}

private fun readableOn(accent: Color): Color = if (accent.luminance() > 0.55f) AmGround.LightInk else Color(0xFFFEFEFE)

private fun darkColors(accent: Color) = AmColors(
    background = AmGround.Dark,
    sidebar = Color(0xFF262628),
    surface = Color(0xFF2C2C2E),
    surfaceHigh = Color(0xFF3A3A3C),
    text = AmGround.DarkInk,
    textSecondary = Color(0xFFA1A1A6),
    textTertiary = Color(0xFF7C7C81),
    hairline = Color(0x1CFFFFFF),
    accent = accent,
    onAccent = readableOn(accent),
    glass = Color(0xFF242426),
    hover = Color(0x0FFFFFFF),
    selection = Color(0x21FFFFFF),
    isDark = true,
)

private fun lightColors(accent: Color) = AmColors(
    background = AmGround.Light,
    sidebar = Color(0xFFF0F0F3),
    surface = Color(0xFFF2F2F5),
    surfaceHigh = Color(0xFFE5E5EA),
    text = AmGround.LightInk,
    textSecondary = Color(0xFF6E6E73),
    textTertiary = Color(0xFF8A8A8E),
    hairline = Color(0x1A000000),
    accent = accent,
    onAccent = readableOn(accent),
    glass = Color(0xFFF7F7F9),
    hover = Color(0x0A000000),
    selection = Color(0x14000000),
    isDark = false,
)

private fun inter(opticalSize: Float) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            resource = "fonts/Inter.ttf",
            weight = weight,
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.Setting("opsz", opticalSize)),
        )
    },
)

private val Display = inter(32f)
private val Title = inter(26f)
private val Section = inter(21f)
private val Reading = inter(15f)
private val Small = inter(14f)

@Immutable
data class AmType(
    val hero: TextStyle,
    val largeTitle: TextStyle,
    val title: TextStyle,
    val section: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val subhead: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle,
    val label: TextStyle,
)

private val Type = AmType(
    hero = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-0.022).em),
    largeTitle = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.014).em),
    title = TextStyle(fontFamily = Title, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-0.011).em),
    section = TextStyle(fontFamily = Section, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.008).em),
    headline = TextStyle(fontFamily = Reading, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.011).em),
    body = TextStyle(fontFamily = Reading, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = (-0.011).em),
    subhead = TextStyle(fontFamily = Small, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = (-0.006).em),
    footnote = TextStyle(fontFamily = Small, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = (-0.002).em),
    caption = TextStyle(fontFamily = Small, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.004.em),
    label = TextStyle(fontFamily = Small, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.012.em),
)

object AmShape {
    val nav = 8.dp
    val control = 8.dp
    val art = 10.dp
    val card = 14.dp
    val hero = 16.dp
    val sheet = 18.dp
    val panel = 14.dp
}

private val LocalColors = staticCompositionLocalOf { darkColors(AccentChoices.first().dark) }

object AmTheme {
    val colors: AmColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: AmType get() = Type
}

@Composable
private fun animated(target: Color): Color {
    val value by animateColorAsState(target, spring(stiffness = 220f), label = "themeColor")
    return value
}

@Composable
fun AmTheme(dark: Boolean, accent: Accent, content: @Composable () -> Unit) {
    val target = if (dark) darkColors(accent.dark) else lightColors(accent.light)
    val colors = AmColors(
        background = animated(target.background),
        sidebar = animated(target.sidebar),
        surface = animated(target.surface),
        surfaceHigh = animated(target.surfaceHigh),
        text = animated(target.text),
        textSecondary = animated(target.textSecondary),
        textTertiary = animated(target.textTertiary),
        hairline = animated(target.hairline),
        accent = animated(target.accent),
        onAccent = animated(target.onAccent),
        glass = animated(target.glass),
        hover = animated(target.hover),
        selection = animated(target.selection),
        isDark = dark,
    )
    CompositionLocalProvider(LocalColors provides colors, content = content)
}

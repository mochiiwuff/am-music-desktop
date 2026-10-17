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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val AccentChoices = listOf(
    Color(0xFFFF3B5C),
    Color(0xFFFF7A3D),
    Color(0xFFF2B63C),
    Color(0xFF3DD68C),
    Color(0xFF4C9BFF),
    Color(0xFFA67BFF),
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
    val glass: Color,
    val hover: Color,
    val selection: Color,
    val isDark: Boolean,
)

private fun darkColors(accent: Color) = AmColors(
    background = Color(0xFF0C0C0E),
    sidebar = Color(0xFF141416),
    surface = Color(0xFF1C1C1E),
    surfaceHigh = Color(0xFF2C2C2E),
    text = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFAEAEB2),
    textTertiary = Color(0xFF6E6E73),
    hairline = Color(0x1AFFFFFF),
    accent = accent,
    glass = Color(0xFF161618),
    hover = Color(0x14FFFFFF),
    selection = Color(0x24FFFFFF),
    isDark = true,
)

private fun lightColors(accent: Color) = AmColors(
    background = Color(0xFFFBFAFA),
    sidebar = Color(0xFFF2F0F1),
    surface = Color(0xFFF1EFF0),
    surfaceHigh = Color(0xFFE6E3E6),
    text = Color(0xFF151316),
    textSecondary = Color(0xFF6A656D),
    textTertiary = Color(0xFF9C97A0),
    hairline = Color(0x17000000),
    accent = accent,
    glass = Color(0xFFF8F6F7),
    hover = Color(0x0A000000),
    selection = Color(0x14000000),
    isDark = false,
)

private fun inter(opticalSize: Float) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map { weight ->
        Font(
            resource = "fonts/Inter.ttf",
            weight = weight,
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.Setting("opsz", opticalSize)),
        )
    },
)

private val InterDisplay = inter(32f)
private val InterText = inter(14f)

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
    hero = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.ExtraBold, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-0.045).em),
    largeTitle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-0.038).em),
    title = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.032).em),
    section = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.026).em),
    headline = TextStyle(fontFamily = InterText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.014).em),
    body = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = (-0.011).em),
    subhead = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = (-0.008).em),
    footnote = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.em),
    caption = TextStyle(fontFamily = InterText, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.01.em),
    label = TextStyle(fontFamily = InterText, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.08.em),
)

object AmShape {
    val nav = 10.dp
    val control = 12.dp
    val art = 14.dp
    val card = 16.dp
    val hero = 20.dp
    val sheet = 22.dp
}

private val LocalColors = staticCompositionLocalOf { darkColors(AccentChoices.first()) }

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
fun AmTheme(dark: Boolean, accent: Color, content: @Composable () -> Unit) {
    val target = if (dark) darkColors(accent) else lightColors(accent)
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
        glass = animated(target.glass),
        hover = animated(target.hover),
        selection = animated(target.selection),
        isDark = dark,
    )
    CompositionLocalProvider(LocalColors provides colors, content = content)
}

package tw.edu.pu.csim.CHUNG.voice2melody.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.settings.AppSettings
import tw.edu.pu.csim.CHUNG.voice2melody.settings.FontChoice
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ThemeChoice

/** 一個彩色區塊：面的顏色、按鈕下緣的深色（立體感）、上面文字的顏色。 */
data class Block(val face: Color, val edge: Color, val content: Color)

data class Palette(
    val background: Color,
    val pattern: Color,
    val surface: Color,
    val surfaceEdge: Color,
    val ink: Color,
    val inkSoft: Color,
    val outline: Color,
    /** 主要動作 */
    val primary: Block,
    /** 次要動作 */
    val secondary: Block,
    /** 強調色 */
    val accent: Block,
    /** 已選取項目的底色 */
    val selected: Color,
) {
    val isDark: Boolean get() = background.luminance() < 0.5f

    /** 一般白色（或黑色）按鈕 */
    val plain: Block get() = Block(surface, surfaceEdge, ink)
}

fun paletteOf(theme: ThemeChoice): Palette = when (theme) {
    ThemeChoice.SUNNY -> Palette(
        background = Color(0xFFFFF1C9),
        pattern = Color(0xFFFFE39A),
        surface = Color.White,
        surfaceEdge = Color(0xFF3A3550),
        ink = Color(0xFF1F1B33),
        inkSoft = Color(0xFF47425C),
        outline = Color(0xFF3A3550),
        primary = Block(Color(0xFFCF1F17), Color(0xFF7C0F0A), Color.White),
        secondary = Block(Color(0xFF1257C9), Color(0xFF0A3274), Color.White),
        accent = Block(Color(0xFFFFCB2B), Color(0xFF9A6F00), Color(0xFF1F1B33)),
        selected = Color(0xFFFFE0DC),
    )

    ThemeChoice.OCEAN -> Palette(
        background = Color(0xFFDDF2FF),
        pattern = Color(0xFFC4E7FF),
        surface = Color.White,
        surfaceEdge = Color(0xFF123B52),
        ink = Color(0xFF08283B),
        inkSoft = Color(0xFF2C4B5E),
        outline = Color(0xFF123B52),
        primary = Block(Color(0xFF00628F), Color(0xFF003852), Color.White),
        secondary = Block(Color(0xFF00695C), Color(0xFF003D35), Color.White),
        accent = Block(Color(0xFFFFD54F), Color(0xFF9A7500), Color(0xFF08283B)),
        selected = Color(0xFFCDEBFF),
    )

    ThemeChoice.FOREST -> Palette(
        background = Color(0xFFE9F5DC),
        pattern = Color(0xFFD7ECC2),
        surface = Color.White,
        surfaceEdge = Color(0xFF274019),
        ink = Color(0xFF17260E),
        inkSoft = Color(0xFF3A4C2F),
        outline = Color(0xFF274019),
        primary = Block(Color(0xFF2E6B22), Color(0xFF173B10), Color.White),
        secondary = Block(Color(0xFF7A4A12), Color(0xFF452806), Color.White),
        accent = Block(Color(0xFFFFCF4D), Color(0xFF946D00), Color(0xFF17260E)),
        selected = Color(0xFFD9F0C8),
    )

    ThemeChoice.NIGHT -> Palette(
        background = Color(0xFF12141F),
        pattern = Color(0xFF1B1E2D),
        surface = Color(0xFF23273A),
        surfaceEdge = Color(0xFF8C93B5),
        ink = Color(0xFFF5F6FC),
        inkSoft = Color(0xFFC9CDE0),
        outline = Color(0xFF8C93B5),
        primary = Block(Color(0xFFFF8A80), Color(0xFFB0453D), Color(0xFF2A0300)),
        secondary = Block(Color(0xFF8AB4FF), Color(0xFF4A6FB0), Color(0xFF001A40)),
        accent = Block(Color(0xFFFFD54F), Color(0xFFA8870F), Color(0xFF221A00)),
        selected = Color(0xFF45324A),
    )

    ThemeChoice.BLACK_YELLOW -> Palette(
        background = Color.Black,
        pattern = Color(0xFF141400),
        surface = Color.Black,
        surfaceEdge = Color(0xFFFFFF00),
        ink = Color(0xFFFFFF00),
        inkSoft = Color(0xFFFFFF00),
        outline = Color(0xFFFFFF00),
        primary = Block(Color(0xFFFFFF00), Color(0xFF8A8A00), Color.Black),
        secondary = Block(Color(0xFF00FFFF), Color(0xFF008A8A), Color.Black),
        accent = Block(Color.White, Color(0xFF8A8A8A), Color.Black),
        selected = Color(0xFF3D3D00),
    )

    ThemeChoice.WHITE_BLACK -> Palette(
        background = Color.White,
        pattern = Color(0xFFF0F0F0),
        surface = Color.White,
        surfaceEdge = Color.Black,
        ink = Color.Black,
        inkSoft = Color.Black,
        outline = Color.Black,
        primary = Block(Color.Black, Color(0xFF6B6B6B), Color.White),
        secondary = Block(Color(0xFF00267F), Color(0xFF000F33), Color.White),
        accent = Block(Color.White, Color.Black, Color.Black),
        selected = Color(0xFFD6E4FF),
    )
}

val LocalPalette = staticCompositionLocalOf { paletteOf(ThemeChoice.SUNNY) }
val LocalSettings = staticCompositionLocalOf { AppSettings() }

/** 按下任何按鈕時的震動／朗讀。 */
val LocalPress = staticCompositionLocalOf<(String) -> Unit> { {} }

// jf open 粉圓（SIL OFL 1.1）
private val RoundFont = FontFamily(Font(R.font.open_huninn))

private fun typography(settings: AppSettings, factor: Float): Typography {
    val family = if (settings.font == FontChoice.ROUND) RoundFont else FontFamily.Default
    // 粉圓只有一種字重，粗體由系統合成
    fun style(size: Int, bold: Boolean) = TextStyle(
        fontFamily = family,
        fontSize = (size * factor).sp,
        lineHeight = (size * factor * 1.4f).sp,
        fontWeight = if (bold || settings.boldText) FontWeight.Bold else FontWeight.Normal,
    )
    return Typography(
        displaySmall = style(40, true),
        headlineMedium = style(30, true),
        titleLarge = style(24, true),
        titleMedium = style(20, true),
        titleSmall = style(18, true),
        bodyLarge = style(18, false),
        bodyMedium = style(16, false),
        bodySmall = style(14, false),
        labelLarge = style(18, true),
        labelMedium = style(15, true),
        labelSmall = style(13, true),
    )
}

@Composable
fun Voice2MelodyTheme(settings: AppSettings, press: (String) -> Unit, content: @Composable () -> Unit) {
    val palette = paletteOf(settings.theme)
    val base = if (palette.isDark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = palette.primary.face,
        onPrimary = palette.primary.content,
        primaryContainer = palette.selected,
        onPrimaryContainer = palette.ink,
        secondary = palette.secondary.face,
        onSecondary = palette.secondary.content,
        secondaryContainer = palette.selected,
        onSecondaryContainer = palette.ink,
        background = palette.background,
        onBackground = palette.ink,
        surface = palette.surface,
        onSurface = palette.ink,
        surfaceVariant = palette.selected,
        onSurfaceVariant = palette.inkSoft,
        surfaceContainerHighest = palette.selected,
        outline = palette.outline,
    )

    // 在系統字型大小之上再放大，但總倍率上限 2.4，避免版面爆掉
    val systemScale = LocalDensity.current.fontScale
    val factor = settings.textScale.factor.coerceAtMost(maxOf(1f, 2.4f / systemScale))

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalSettings provides settings,
        LocalPress provides press,
    ) {
        MaterialTheme(colorScheme = colors, typography = typography(settings, factor), content = content)
    }
}

/** 系統字型倍率 × App 內的字體大小，用來決定要不要把並排按鈕改成直排。 */
@Composable
fun effectiveTextScale(): Float = LocalDensity.current.fontScale * LocalSettings.current.textScale.factor

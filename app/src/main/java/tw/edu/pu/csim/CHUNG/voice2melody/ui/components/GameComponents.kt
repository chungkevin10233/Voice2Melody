package tw.edu.pu.csim.CHUNG.voice2melody.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.settings.BackgroundChoice
import tw.edu.pu.csim.CHUNG.voice2melody.settings.ThemeChoice
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.Block
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPalette
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalPress
import tw.edu.pu.csim.CHUNG.voice2melody.ui.theme.LocalSettings

/** 立體按鈕下緣的厚度 */
private val Depth = 5.dp

/**
 * 全 App 共用的立體按鈕：上層是按鈕面，下層是深色底座，按下時面會沉下去。
 * [label] 是 TalkBack 朗讀、按下時語音唸出的文字。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameSurface(
    label: String,
    block: Block,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    faceModifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    enabled: Boolean = true,
    role: Role = Role.Button,
    selectedState: Boolean? = null,
    minHeight: Dp? = null,
    borderWidth: Dp = 3.dp,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val settings = LocalSettings.current
    val press = LocalPress.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val drop by animateDpAsState(
        targetValue = if (pressed) Depth - 1.dp else 0.dp,
        animationSpec = if (settings.reduceMotion) snap() else tween(70),
        label = "press",
    )

    Box(
        // 外框尺寸由內容決定；propagateMinConstraints 讓按鈕面填滿指定的寬高
        modifier = modifier
            .semantics(mergeDescendants = true) {
                contentDescription = label
                if (selectedState != null) selected = selectedState
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = role,
                onLongClickLabel = longClickLabel,
                onLongClick = onLongClick,
                onClick = {
                    press(label)
                    onClick()
                },
            ),
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .padding(top = Depth)
                .background(block.edge, shape),
        )
        Column(
            modifier = faceModifier
                .padding(bottom = Depth)
                .offset { IntOffset(0, drop.roundToPx()) }
                .heightIn(min = minHeight ?: settings.buttonSize.minHeightDp.dp)
                .background(block.face, shape)
                .border(borderWidth, block.edge, shape)
                .padding(horizontal = 10.dp, vertical = 7.dp)
                // 已用 label 說明，避免重複朗讀
                .clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides block.content) { content() }
        }
    }
}

/** 一般文字按鈕，可加圖示。 */
@Composable
fun GameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    block: Block = LocalPalette.current.primary,
    icon: ImageVector? = null,
    label: String = text,
    enabled: Boolean = true,
    minHeight: Dp? = null,
) {
    GameSurface(
        label = label,
        block = block,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, Modifier.size(28.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** 有粗框與底座的區塊面板。 */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    block: Block = LocalPalette.current.plain,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(modifier, propagateMinConstraints = true) {
        Box(
            Modifier
                .matchParentSize()
                .padding(top = Depth)
                .background(block.edge, shape),
        )
        Column(
            modifier = Modifier
                .padding(bottom = Depth)
                .fillMaxWidth()
                .background(block.face, shape)
                .border(3.dp, block.edge, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides block.content) { content() }
        }
    }
}

/** 區塊標題：彩色小牌子。 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    val block = LocalPalette.current.secondary
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = block.content,
        modifier = modifier
            .semantics { heading() }
            .background(block.face, RoundedCornerShape(50))
            .border(3.dp, block.edge, RoundedCornerShape(50))
            .padding(horizontal = 18.dp, vertical = 6.dp),
    )
}

/** 插圖（純裝飾）；設定關閉圖片時不顯示。 */
@Composable
fun Picture(@DrawableRes id: Int, size: Dp, modifier: Modifier = Modifier) {
    if (!LocalSettings.current.showPictures) return
    Image(
        painter = painterResource(id),
        contentDescription = null,
        modifier = modifier.size(size),
    )
}

/** 畫面背景：開源插圖（Kenney，CC0）、圓點或素色。高對比配色一律素色。 */
@Composable
fun Modifier.appBackground(): Modifier {
    val palette = LocalPalette.current
    val settings = LocalSettings.current
    val highContrast = settings.theme == ThemeChoice.BLACK_YELLOW || settings.theme == ThemeChoice.WHITE_BLACK
    val choice = if (highContrast) BackgroundChoice.PLAIN else settings.background
    val art = when (choice) {
        BackgroundChoice.GRASS -> R.drawable.bg_grass
        BackgroundChoice.FOREST -> R.drawable.bg_forest
        BackgroundChoice.FALL -> R.drawable.bg_fall
        BackgroundChoice.DESERT -> R.drawable.bg_desert
        BackgroundChoice.CASTLE -> R.drawable.bg_castle
        BackgroundChoice.DOTS, BackgroundChoice.PLAIN -> null
    }
    if (art != null) return picture(ImageBitmap.imageResource(art), dim = palette.isDark)
    return background(palette.background).drawBehind {
        if (choice != BackgroundChoice.DOTS) return@drawBehind
        val gap = 36.dp.toPx()
        val radius = 7.dp.toPx()
        var row = 0
        var y = gap / 2
        while (y < size.height) {
            var x = if (row % 2 == 0) gap / 2 else gap
            while (x < size.width) {
                drawCircle(palette.pattern, radius, Offset(x, y))
                x += gap
            }
            y += gap
            row++
        }
    }
}

/** 插圖貼齊底部、左右重複鋪滿；上面空出來的地方用插圖的天空色補滿。夜晚配色壓暗。 */
@Composable
private fun Modifier.picture(image: ImageBitmap, dim: Boolean): Modifier {
    val sky = remember(image) { image.toPixelMap(width = 1, height = 1)[0, 0] }
    return drawBehind {
        drawRect(sky)
        val side = minOf(size.width, size.height).toInt().coerceAtLeast(1)
        var x = 0
        while (x < size.width) {
            drawImage(
                image,
                dstOffset = IntOffset(x, size.height.toInt() - side),
                dstSize = IntSize(side, side),
            )
            x += side
        }
        if (dim) drawRect(Color.Black, alpha = 0.72f)
    }
}

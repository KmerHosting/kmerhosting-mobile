package com.kmerhosting.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.ServiceState
import com.kmerhosting.app.ui.i18n.t

/** False in the workbench: moving parts are drawn still, like on the approved screens. */
val LocalMotion = staticCompositionLocalOf { true }

/** Touch: no ripple, a light veil while pressed. */
fun Modifier.tap(enabled: Boolean = true, shape: Shape = RectangleShape, label: String? = null, role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val veil = kh.t1.copy(alpha = if (kh.dark) .08f else .06f)
    clip(shape)
        .drawWithContent {
            drawContent()
            if (pressed) drawRect(veil)
        }
        .clickable(source, null, enabled, label, role, onClick)
}

/** [flip]: arrows turn around in Arabic, Persian and Urdu. [label]: what a screen reader says; null when the text beside it is enough. */
@Composable
fun Icon(icon: ImageVector, size: Dp = 20.dp, color: Color = kh.t1, modifier: Modifier = Modifier, flip: Boolean = false, label: String? = null) {
    val mirrored = flip && LocalLayoutDirection.current == LayoutDirection.Rtl
    Image(
        rememberVectorPainter(icon), label,
        modifier.size(size).then(if (mirrored) Modifier.graphicsLayer(scaleX = -1f) else Modifier),
        colorFilter = ColorFilter.tint(color),
    )
}

/** Round 40 dp touch area with an icon, for the title bars. */
@Composable
fun IconButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 22.dp, color: Color = kh.t1, flip: Boolean = false, badge: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.size(40.dp), Alignment.Center) {
        Box(Modifier.size(40.dp).tap(enabled, CircleShape, onClick = onClick), Alignment.Center) { Icon(icon, size, color, flip = flip, label = label) }
        if (badge) {
            // On the right of the bell in every language, like on the approved screens.
            Box(Modifier.align(AbsoluteAlignment.TopRight).absolutePadding(top = 8.dp, right = 8.dp).size(13.dp).background(kh.bg, CircleShape), Alignment.Center) {
                Box(Modifier.size(9.dp).background(kh.err, CircleShape))
            }
        }
    }
}

@Composable
fun Logo(width: Dp, modifier: Modifier = Modifier) = Image(
    LocalPlatform.current.image("logo_mark"), "KmerHosting", modifier.size(width, width * 230 / 246),
    contentScale = ContentScale.Fit, colorFilter = if (kh.dark) ColorFilter.tint(Color.White) else null,
)

@Composable
fun StackedLogo(width: Dp, modifier: Modifier = Modifier) = Image(
    LocalPlatform.current.image("logo_stacked"), "KmerHosting", modifier.size(width, width * 490 / 600),
    contentScale = ContentScale.Fit, colorFilter = if (kh.dark) ColorFilter.tint(Color.White) else null,
)

@Composable
fun GoogleLogo(size: Dp = 20.dp) = Image(LocalPlatform.current.image("google_g"), null, Modifier.size(size), contentScale = ContentScale.Fit)

@Composable
fun Flag(country: String, size: Dp = 24.dp) {
    val painter = LocalPlatform.current.flag(country)
    Box(Modifier.size(size).clip(CircleShape).background(kh.line).drawWithContent {
        drawContent()
        drawCircle(Color(0x14000000), style = Stroke(2.dp.toPx()))
    }) { if (painter != null) Image(painter, null, Modifier.size(size), contentScale = ContentScale.Crop) }
}

/** Round photo, or initials. */
@Composable
fun Avatar(initials: String, size: Dp = 36.dp, photo: String? = null, textSize: Number = 13, modifier: Modifier = Modifier) {
    val picture = LocalPlatform.current.remoteImage(photo)
    Box(modifier.size(size).clip(CircleShape).background(kh.tint), Alignment.Center) {
        if (picture != null) Image(picture, null, Modifier.size(size), contentScale = ContentScale.Crop)
        else {
            // The circle keeps its size, so its letters do too, whatever the size of the characters.
            val fixed = textSize.toFloat() / LocalDensity.current.fontScale
            Txt(initials, size = fixed, line = fixed * 1.4f, weight = 600, color = kh.onTint, maxLines = 1)
        }
    }
}

/** "Aïcha Nguemo" gives "AN". */
fun initials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return (words.take(1) + if (words.size > 1) words.takeLast(1) else emptyList()).joinToString("") { it.first().uppercase() }
}

/** A colored dot and a word: the only way a status is shown. */
@Composable
fun Status(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Txt(text, size = 13, line = 18, maxLines = 1)
    }
}

@Composable
fun Status(state: ServiceState, modifier: Modifier = Modifier) = Status(t(state.word), kh.of(state.tone), modifier)

/** Turning circle, in the color of the text beside it. */
@Composable
fun Spinner(size: Dp = 18.dp, color: Color = kh.link, modifier: Modifier = Modifier) {
    val turn = if (LocalMotion.current) {
        rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing))).value
    } else 0f
    Canvas(modifier.size(size)) {
        val stroke = Stroke(2.dp.toPx())
        val inset = stroke.width / 2
        val box = Size(this.size.width - stroke.width, this.size.height - stroke.width)
        drawArc(color.copy(alpha = .3f), 0f, 360f, false, Offset(inset, inset), box, style = stroke)
        drawArc(color, turn - 135f, 90f, false, Offset(inset, inset), box, style = stroke)
    }
}

/** Thin bar that moves while the app opens. */
@Composable
fun LoadingBar(modifier: Modifier = Modifier) {
    val at = if (LocalMotion.current) {
        rememberInfiniteTransition().animateFloat(-.4f, 1f, infiniteRepeatable(tween(1_100), RepeatMode.Restart)).value
    } else .34f
    val color = kh.link
    Canvas(modifier.size(128.dp, 4.dp).clip(CircleShape)) {
        drawRect(color.copy(alpha = .2f))
        drawRoundRect(color, Offset(size.width * at, 0f), Size(size.width * .4f, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
    }
}

/** Part of a quota, 0 to 1. */
@Composable
fun Meter(part: Float, modifier: Modifier = Modifier, color: Color = kh.link) {
    val track = kh.track
    Canvas(modifier.fillMaxWidth().height(4.dp).clip(CircleShape)) {
        drawRect(track)
        val width = size.width * part.coerceIn(0f, 1f)
        val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
        drawRoundRect(color, Offset(start, 0f), Size(width, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2))
    }
}

/** Gray shape in place of a content that is coming, with a light passing over it. */
@Composable
fun Skeleton(modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) {
    val shine = kh.shine
    val at = if (LocalMotion.current) {
        rememberInfiniteTransition().animateFloat(-1f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing))).value
    } else -.1f
    Box(modifier.clip(shape).background(kh.skeleton).drawWithContent {
        val start = size.width * at
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, shine, Color.Transparent), start, start + size.width))
    })
}

/** Skeleton of [Item]: same height as the real row. [first] and [second] are the widths of the two lines, 0 to 1. */
@Composable
fun SkeletonItem(first: Float, second: Float, end: Boolean = true, icon: Boolean = true) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon) {
            Skeleton(Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Skeleton(Modifier.fillMaxWidth(first).height(14.dp))
            Spacer(Modifier.height(9.dp))
            Skeleton(Modifier.fillMaxWidth(second).height(11.dp))
        }
        if (end) {
            Spacer(Modifier.width(12.dp))
            Skeleton(Modifier.size(56.dp, 12.dp))
        }
    }
}

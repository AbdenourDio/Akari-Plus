package moe.antimony.hoshi.ui

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import moe.antimony.hoshi.ui.theme.LocalHoshiEInkMode
import moe.antimony.hoshi.ui.theme.hoshiAccent

/** Elements arrive quickly and settle softly. */
internal val HoshiSettleEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** The app's name is the same in every language. */
internal const val AppName = "Akari Plus"

/** The four-pointed star that marks the app and every AI action. */
internal val HoshiStarIcon: ImageVector by lazy {
    ImageVector.Builder("HoshiStar", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 1.5f)
            curveToRelative(0.6f, 5.6f, 4.9f, 9.9f, 10.5f, 10.5f)
            curveToRelative(-5.6f, 0.6f, -9.9f, 4.9f, -10.5f, 10.5f)
            curveTo(11.4f, 16.9f, 7.1f, 12.6f, 1.5f, 12f)
            curveTo(7.1f, 11.4f, 11.4f, 7.1f, 12f, 1.5f)
            close()
        }
    }.build()
}

/** False on E-ink and when the user turned animations off in Android's settings. */
@Composable
internal fun hoshiMotionEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val systemMotion = remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    return systemMotion && !LocalHoshiEInkMode.current
}

@Composable
internal fun HoshiWordmark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(HoshiStarIcon, null, Modifier.size(20.dp), tint = hoshiAccent.ink)
        Text(AppName, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
    }
}

private data class SkyStar(val x: Float, val y: Float, val radius: Float, val phase: Float)

private val Sky = listOf(
    SkyStar(0.50f, 0.46f, 0.150f, 0.00f),
    SkyStar(0.24f, 0.30f, 0.050f, 0.35f),
    SkyStar(0.78f, 0.24f, 0.062f, 0.60f),
    SkyStar(0.84f, 0.66f, 0.040f, 0.15f),
    SkyStar(0.18f, 0.70f, 0.046f, 0.80f),
    SkyStar(0.60f, 0.84f, 0.032f, 0.50f),
)

/** A small night sky for empty states. */
@Composable
internal fun HoshiStarSky(modifier: Modifier = Modifier) {
    val clock: State<Float> = if (hoshiMotionEnabled()) {
        rememberInfiniteTransition(label = "sky").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "twinkle",
        )
    } else remember { mutableFloatStateOf(0f) }
    val color = hoshiAccent.ink
    val path = remember { Path() }
    Canvas(modifier) {
        Sky.forEachIndexed { index, star ->
            val wave = kotlin.math.sin((clock.value + star.phase) * 2f * Math.PI.toFloat())
            // The lead star breathes; the others twinkle.
            val alpha = if (index == 0) 1f else 0.55f + 0.35f * wave
            val scale = if (index == 0) 1f + 0.05f * wave else 1f
            drawStar(path, Offset(size.width * star.x, size.height * star.y), size.minDimension * star.radius * scale, color, alpha)
        }
    }
}

private fun DrawScope.drawStar(path: Path, center: Offset, radius: Float, color: Color, alpha: Float) {
    val near = radius * 0.057f
    val far = radius * 0.467f
    path.rewind()
    path.moveTo(0f, -radius)
    path.cubicTo(near, -far, far, -near, radius, 0f)
    path.cubicTo(far, near, near, far, 0f, radius)
    path.cubicTo(-near, far, -far, near, -radius, 0f)
    path.cubicTo(-far, -near, -near, -far, 0f, -radius)
    path.close()
    translate(center.x, center.y) { drawPath(path, color, alpha) }
}

/** What belongs on an empty screen, and the one thing to do about it. */
@Composable
internal fun HoshiEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HoshiStarSky(Modifier.size(width = 200.dp, height = 140.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = actions,
        )
    }
}

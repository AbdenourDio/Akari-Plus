package moe.antimony.hoshi.features.bookshelf

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.antimony.hoshi.ui.HoshiSettleEasing
import kotlin.math.roundToInt

internal data class CoverFlight(val bookId: String, val cover: BookCoverSource, val from: Rect)

/**
 * Connects a tapped cover to the reader that opens from it. A tap only prepares the flight:
 * a cloud book may download first, or fail to open, and then nothing should fly.
 */
@Stable
internal class CoverFlights(private val now: () -> Long = SystemClock::uptimeMillis) {
    private var prepared: CoverFlight? = null
    private var preparedAt = 0L

    var current by mutableStateOf<CoverFlight?>(null)
        private set

    fun prepare(bookId: String, cover: BookCoverSource?, from: Rect?) {
        prepared = if (cover == null || from == null || from.isEmpty) null else CoverFlight(bookId, cover, from)
        preparedAt = now()
    }

    fun start(bookId: String, motion: Boolean) {
        val flight = prepared
        prepared = null
        current = flight?.takeIf { motion && it.bookId == bookId && now() - preparedAt <= PreparedLifetimeMillis }
    }

    fun finish(flight: CoverFlight) {
        if (current === flight) current = null
    }

    internal companion object {
        const val PreparedLifetimeMillis = 1_500L
    }
}

internal val LocalCoverFlights = staticCompositionLocalOf<CoverFlights?> { null }

/** Remembers where a cover is, without recomposing while its grid scrolls. */
@Stable
internal class CoverPosition {
    private var coordinates: LayoutCoordinates? = null
    val modifier: Modifier = Modifier.onPlaced { coordinates = it }
    fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInRoot()
}

/** Drawn above the shell. The reader loads underneath and appears as the cover fades. */
@Composable
internal fun CoverFlightOverlay(flights: CoverFlights) {
    val flight = flights.current ?: return
    key(flight) {
        val travel = remember { Animatable(0f) }
        val cover = remember { Animatable(1f) }
        LaunchedEffect(Unit) {
            travel.animateTo(1f, tween(FlightMillis, easing = HoshiSettleEasing))
            cover.animateTo(0f, tween(RevealMillis, easing = LinearEasing))
            flights.finish(flight)
        }
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = flight.cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val screen = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                        val frame = lerp(flight.from, screen, travel.value)
                        val placeable = measurable.measure(
                            Constraints.fixed(
                                frame.width.roundToInt().coerceAtLeast(1),
                                frame.height.roundToInt().coerceAtLeast(1),
                            ),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(frame.left.roundToInt(), frame.top.roundToInt())
                        }
                    }
                    .graphicsLayer {
                        alpha = cover.value
                        clip = true
                        shape = RoundedCornerShape((10f * (1f - travel.value)).dp)
                    },
            )
        }
    }
}

private const val FlightMillis = 520
private const val RevealMillis = 260

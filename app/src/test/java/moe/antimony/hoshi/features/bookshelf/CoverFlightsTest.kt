package moe.antimony.hoshi.features.bookshelf

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CoverFlightsTest {
    private var now = 0L
    private val flights = CoverFlights { now }
    private val cover = BookCoverSource("cover.jpg", "1")
    private val bounds = Rect(10f, 20f, 110f, 170f)

    @Test
    fun coverFliesOnlyWhenTheTappedBookOpensSoon() {
        flights.prepare("a", cover, bounds)
        assertNull(flights.current)
        flights.start("a", motion = true)
        assertEquals(CoverFlight("a", cover, bounds), flights.current)

        flights.finish(checkNotNull(flights.current))
        assertNull(flights.current)
        // One tap is one flight, so reopening from a link does not repeat it.
        flights.start("a", motion = true)
        assertNull(flights.current)
    }

    @Test
    fun anotherBookALateOpenOrDisabledMotionDoesNotFly() {
        flights.prepare("a", cover, bounds)
        flights.start("b", motion = true)
        assertNull(flights.current)

        flights.prepare("a", cover, bounds)
        now += CoverFlights.PreparedLifetimeMillis + 1
        flights.start("a", motion = true)
        assertNull(flights.current)

        flights.prepare("a", cover, bounds)
        flights.start("a", motion = false)
        assertNull(flights.current)
    }

    @Test
    fun missingOrHiddenCoverHasNothingToFly() {
        for ((source, from) in listOf(null to bounds, cover to null, cover to Rect.Zero)) {
            flights.prepare("a", source, from)
            flights.start("a", motion = true)
            assertNull(flights.current)
        }
    }

    @Test
    fun finishingAnOlderFlightKeepsTheNewOne() {
        flights.prepare("a", cover, bounds)
        flights.start("a", motion = true)
        val old = checkNotNull(flights.current)
        flights.prepare("b", cover, bounds)
        flights.start("b", motion = true)
        flights.finish(old)
        assertNotNull(flights.current)
    }
}

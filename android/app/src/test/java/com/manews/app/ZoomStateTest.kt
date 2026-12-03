package com.manews.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.manews.app.ui.common.MAX_ZOOM
import com.manews.app.ui.common.ZoomState
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomStateTest {
    // A 2:1 photo in a tall phone viewport: fitted 1000 x 500
    private val viewport = Size(1000f, 2000f)
    private val image = Size(1200f, 600f)
    private val centre = Offset(500f, 1000f)

    private fun ZoomState.gesture(zoom: Float = 1f, centroid: Offset = centre, pan: Offset = Offset.Zero) =
        transform(centroid, pan, zoom, viewport, image)

    @Test
    fun scaleStaysWithinLimits() {
        assertEquals(1f, ZoomState().gesture(zoom = 0.2f).scale, 0.001f)
        assertEquals(MAX_ZOOM, ZoomState().gesture(zoom = 100f).scale, 0.001f)
    }

    @Test
    fun fittedPhotoCannotBeDragged() {
        assertEquals(Offset.Zero, ZoomState().gesture(pan = Offset(300f, 300f)).offset)
    }

    @Test
    fun zoomKeepsPointUnderFingers() {
        val zoomed = ZoomState().gesture(zoom = 2f, centroid = Offset(750f, 1000f))
        assertEquals(-250f, zoomed.offset.x, 0.001f)
    }

    @Test
    fun dragStopsAtPhotoEdges() {
        // At 3x the photo is 3000 x 1500: it overflows sideways only
        val dragged = ZoomState().gesture(zoom = 3f).gesture(pan = Offset(5000f, 5000f))
        assertEquals(1000f, dragged.offset.x, 0.001f)
        assertEquals(0f, dragged.offset.y, 0.001f)
    }

    @Test
    fun zoomingOutRecentres() {
        val back = ZoomState().gesture(zoom = 4f, pan = Offset(900f, 0f)).gesture(zoom = 0.25f)
        assertEquals(ZoomState(), back)
    }
}

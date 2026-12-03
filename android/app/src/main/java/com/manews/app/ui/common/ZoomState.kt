package com.manews.app.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp

const val MIN_ZOOM = 1f
const val MAX_ZOOM = 5f

/** Zoom of a photo fitted into a viewport. [offset] is the shift of the photo's centre from the viewport's. */
data class ZoomState(val scale: Float = MIN_ZOOM, val offset: Offset = Offset.Zero) {

    /** Applies a gesture; the point of the photo under [centroid] stays under the fingers. */
    fun transform(centroid: Offset, pan: Offset, zoom: Float, viewport: Size, image: Size): ZoomState {
        val newScale = (scale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val fromCentre = centroid - Offset(viewport.width / 2f, viewport.height / 2f)
        val moved = fromCentre - (fromCentre - offset) * (newScale / scale) + pan

        // The photo can only be dragged as far as it overflows the viewport, so no edge leaves a gap
        val fitted = fittedSize(image, viewport)
        val maxX = ((fitted.width * newScale - viewport.width) / 2f).coerceAtLeast(0f)
        val maxY = ((fitted.height * newScale - viewport.height) / 2f).coerceAtLeast(0f)
        return ZoomState(newScale, Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY)))
    }

    fun lerpTo(target: ZoomState, fraction: Float): ZoomState =
        ZoomState(lerp(scale, target.scale, fraction), lerp(offset, target.offset, fraction))
}

/** Size of [image] drawn with ContentScale.Fit; the whole viewport while the photo's size is unknown. */
private fun fittedSize(image: Size, viewport: Size): Size {
    if (!image.isSpecified || image.width <= 0f || image.height <= 0f) return viewport
    val ratio = minOf(viewport.width / image.width, viewport.height / image.height)
    return Size(image.width * ratio, image.height * ratio)
}

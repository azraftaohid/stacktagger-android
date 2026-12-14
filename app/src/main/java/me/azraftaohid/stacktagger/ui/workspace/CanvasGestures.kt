package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.max

/** Zoom above which one finger pans the photo and the photo pager stops paging. */
internal const val ZOOM_PAN_THRESHOLD = 1.01f

/** What one canvas gesture has done so far. */
private class CanvasGesture(val downPos: Offset) {
    var maxPointers = 1

    /** The farthest the first pointer got from [downPos]. */
    var maxMove = 0f
    var isTransforming = false

    /** Whether the gesture stayed a single, unmoved pointer that changed neither zoom nor pan. */
    fun isTap(touchSlop: Float): Boolean =
        maxPointers == 1 && !isTransforming && maxMove < touchSlop
}

/**
 * Canvas gesture loop. Refinement 2: one awaitEachGesture loop tracks maxPointers and
 * touchSlop so a 2-finger pinch-zoom never misfires as a single-tap tag drop. [onTap] gets
 * the down position of a gesture that stayed a single, unmoved pointer, unless the photo pager
 * [isPagerScrolling]. Once a gesture had two pointers, every move is consumed until all lift,
 * so the finger left after a pinch never pages the photo pager.
 */
internal suspend fun PointerInputScope.detectCanvasGestures(
    zoomScale: () -> Float,
    panOffset: () -> Offset,
    isPagerScrolling: () -> Boolean,
    onTransform: (newScale: Float, newPan: Offset) -> Unit,
    onTap: (Offset) -> Unit
) {
    awaitEachGesture {
        val gesture = CanvasGesture(awaitFirstDown(requireUnconsumed = true).position)
        do {
            val event = awaitPointerEvent()
            // If any child overlay (e.g. a Tag badge drag) consumed the event, abort canvas gesture
            if (event.changes.any { it.isConsumed }) {
                gesture.maxPointers = 99
                break
            }
            trackCanvasEvent(event, gesture, zoomScale(), panOffset(), onTransform)
        } while (event.changes.any { it.pressed })

        // Place tag ONLY if strictly 1 pointer, never transformed, and moved less than touchSlop
        if (gesture.isTap(viewConfiguration.touchSlop) && !isPagerScrolling()) {
            onTap(gesture.downPos)
        }
    }
}

/** Applies one pointer event of [gesture]: a pinch, a one-finger pan, or neither. */
private fun PointerInputScope.trackCanvasEvent(
    event: PointerEvent,
    gesture: CanvasGesture,
    zoom: Float,
    pan: Offset,
    onTransform: (newScale: Float, newPan: Offset) -> Unit
) {
    val activePointers = event.changes.count { it.pressed }
    gesture.maxPointers = max(gesture.maxPointers, activePointers)
    if (activePointers >= 2) {
        if (handlePinch(event, zoom, pan, onTransform)) {
            gesture.isTransforming = true
        }
    } else if (activePointers == 1 && gesture.maxPointers == 1) {
        val change = event.changes.firstOrNull() ?: return
        gesture.maxMove = max(gesture.maxMove, (change.position - gesture.downPos).getDistance())
        val panned = gesture.maxMove > viewConfiguration.touchSlop &&
            handleSingleFingerPan(event, change, zoom, pan, onTransform)
        if (panned) {
            gesture.isTransforming = true
        }
    } else if (gesture.maxPointers >= 2) {
        event.consumePositionChanges()
    }
}

/**
 * Applies a multi-pointer pinch/pan step and consumes every moved change. Returns true when
 * the event changed zoom or pan.
 */
private fun PointerInputScope.handlePinch(
    event: PointerEvent,
    oldScale: Float,
    oldPan: Offset,
    onTransform: (newScale: Float, newPan: Offset) -> Unit
): Boolean {
    val zoomChange = event.calculateZoom()
    val panChange = event.calculatePan()
    val transformed = zoomChange != 1f || panChange != Offset.Zero
    if (transformed) {
        val centroid = event.calculateCentroid(useCurrent = false)
        val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
        val actualZoomRatio = newScale / oldScale
        val viewportCenter = Offset(size.width / 2f, size.height / 2f)

        // Zoom around pinch centroid while keeping TransformOrigin.Center math consistent
        val centroidFromCenter = centroid - viewportCenter
        val updatedPan = (oldPan + panChange) * actualZoomRatio +
            centroidFromCenter * (1f - actualZoomRatio)

        onTransform(newScale, clampPanOffset(updatedPan, newScale, size))
    }
    event.consumePositionChanges()
    return transformed
}

private fun PointerEvent.consumePositionChanges() {
    changes.forEach {
        if (it.positionChanged()) it.consume()
    }
}

/** Pans with one finger while zoomed in; returns true when it panned. */
private fun PointerInputScope.handleSingleFingerPan(
    event: PointerEvent,
    change: PointerInputChange,
    zoom: Float,
    pan: Offset,
    onTransform: (newScale: Float, newPan: Offset) -> Unit
): Boolean {
    if (zoom <= ZOOM_PAN_THRESHOLD) return false
    val panDelta = event.calculatePan()
    onTransform(zoom, clampPanOffset(pan + panDelta, zoom, size))
    if (change.positionChanged()) {
        change.consume()
    }
    return true
}

private fun clampPanOffset(offset: Offset, scale: Float, viewportSize: IntSize): Offset {
    if (scale <= 1f) return Offset.Zero
    val maxPanX = (viewportSize.width * (scale - 1f)) / 2f
    val maxPanY = (viewportSize.height * (scale - 1f)) / 2f
    return Offset(
        x = offset.x.coerceIn(-maxPanX, maxPanX),
        y = offset.y.coerceIn(-maxPanY, maxPanY)
    )
}

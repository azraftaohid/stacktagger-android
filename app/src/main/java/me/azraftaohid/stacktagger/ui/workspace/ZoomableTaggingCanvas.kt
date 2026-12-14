package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import me.azraftaohid.stacktagger.domain.logic.TagMetricsCalculator
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.ui.theme.CanvasDeep
import me.azraftaohid.stacktagger.ui.theme.FrostedOverlay
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

/**
 * The zoomable photo with its tags. [photoOverlayLabel] (e.g. `1 / 3 · North Rack`) floats
 * top-left while not zoomed in; while the photo has no tags and [showEmptyWhisper] is true, a
 * whisper offers [nextTagLabel].
 *
 * Inside the workspace photo pager, [isActivePage] tells whether this page shows the selected
 * photo: a page that stops being active fits its photo again, and only the active page carries
 * the canvas test tags. [onPagerLockChanged] reports whether the active page needs the pager to
 * stop paging (zoomed in or dragging a tag), and no tap places a tag while [isPagerScrolling].
 */
@Composable
fun ZoomableTaggingCanvas(
    activeImage: StackImage,
    tags: List<TagItem>,
    onPlaceTagAtNormalized: (Float, Float) -> Unit,
    onTagClicked: (TagItem) -> Unit,
    onTagMoved: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    photoOverlayLabel: String? = null,
    nextTagLabel: String? = null,
    showEmptyWhisper: Boolean = true,
    isActivePage: Boolean = true,
    onPagerLockChanged: (Boolean) -> Unit = {},
    isPagerScrolling: () -> Boolean = { false }
) {
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    // Zoom and pan are read only in graphicsLayer/offset lambdas and gesture handlers, so a
    // pinch or pan re-places and redraws the tags without recomposing them.
    var zoomScale by rememberSaveable(activeImage.id) { mutableFloatStateOf(1f) }
    var panOffset by rememberSaveable(activeImage.id, stateSaver = OffsetSaver) {
        mutableStateOf(Offset.Zero)
    }
    val isZoomedIn by remember(activeImage.id) {
        derivedStateOf { zoomScale > ZOOM_PAN_THRESHOLD }
    }

    // Transient 60fps drag coordinates map (tagId -> normalized Offset)
    val transientDragNormalized = remember(activeImage.id) {
        mutableStateMapOf<String, Offset>()
    }
    var draggingTagId by remember(activeImage.id) { mutableStateOf<String?>(null) }

    PagerPageEffects(
        isActivePage = isActivePage,
        wouldLockPager = isZoomedIn || draggingTagId != null,
        onPagerLockChanged = onPagerLockChanged,
        onLeavePage = {
            zoomScale = 1f
            panOffset = Offset.Zero
            draggingTagId = null
        }
    )

    // Clear transient drag entries once Room updates arrive
    LaunchedEffect(tags) {
        val currentIds = tags.map { it.id }.toSet()
        transientDragNormalized.keys.retainAll(currentIds)
    }

    val imageRect =
        remember(viewportSize, activeImage.intrinsicWidth, activeImage.intrinsicHeight) {
            calculateAspectFitRect(
                viewportWidth = viewportSize.width.toFloat(),
                viewportHeight = viewportSize.height.toFloat(),
                imageWidth = activeImage.intrinsicWidth.toFloat(),
                imageHeight = activeImage.intrinsicHeight.toFloat()
            )
        }

    val currentOnPlaceTag by rememberUpdatedState(onPlaceTagAtNormalized)
    val currentImageRect by rememberUpdatedState(imageRect)
    val currentIsPagerScrolling by rememberUpdatedState(isPagerScrolling)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasDeep)
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .testTag(
                if (isActivePage) "tagging_canvas_box" else "tagging_canvas_box_${activeImage.id}"
            )
            .pointerInput(activeImage.id) {
                detectCanvasGestures(
                    zoomScale = { zoomScale },
                    panOffset = { panOffset },
                    isPagerScrolling = { currentIsPagerScrolling() },
                    onTransform = { newScale, newPan ->
                        zoomScale = newScale
                        panOffset = newPan
                    },
                    onTap = { downPos ->
                        tapToNormalized(downPos, size, panOffset, zoomScale, currentImageRect)
                            ?.let { currentOnPlaceTag(it.x, it.y) }
                    }
                )
            }
    ) {
        // 1. Rendered Source Image with Zoom & Pan applied around TransformOrigin.Center
        AsyncImage(
            model = File(activeImage.localPath),
            contentDescription = activeImage.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin.Center
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        )

        // 2. Render each TagItem at its zoomed screen coordinate WITHOUT giant badge scaling (Refinement 4)
        if (imageRect.width > 1f && imageRect.height > 1f) {
            for (tag in tags) {
                key(tag.id) {
                    CanvasTag(
                        tag = tag,
                        imageRect = imageRect,
                        viewportSize = { viewportSize },
                        zoomScale = { zoomScale },
                        panOffset = { panOffset },
                        transientDragNormalized = transientDragNormalized,
                        isBeingDragged = draggingTagId == tag.id,
                        onDraggingTagChanged = { draggingTagId = it },
                        onTagClicked = onTagClicked,
                        onTagMoved = onTagMoved
                    )
                }
            }
        }

        // 3. Top-left photo indicator; hidden while zoomed in so it never covers detail.
        AnimatedVisibility(
            visible = !photoOverlayLabel.isNullOrBlank() && !isZoomedIn,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            HudPill(
                text = { photoOverlayLabel.orEmpty() },
                modifier = Modifier.activePageTestTag("canvas_photo_indicator", isActivePage)
            )
        }

        // 4. Top-right zoom level; tapping it fits the photo again.
        AnimatedVisibility(
            visible = isZoomedIn,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            HudPill(
                text = { "${String.format(Locale.ROOT, "%.1f", zoomScale)}× · Fit" },
                textStyle = MonoTypography.small,
                icon = Icons.Outlined.CenterFocusStrong,
                iconDescription = "Reset Zoom",
                onClick = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                },
                modifier = Modifier.activePageTestTag("reset_zoom_button", isActivePage)
            )
        }

        // 5. Bottom-centre whisper: drag feedback, or how to start on an untagged photo.
        val draggingLabel = draggingTagId?.let { id -> tags.firstOrNull { it.id == id }?.label }
        if (draggingLabel != null) {
            HudPill(
                text = { "Dragging $draggingLabel · Release to drop" },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .activePageTestTag("canvas_drag_whisper", isActivePage)
            )
        } else if (showEmptyWhisper && tags.isEmpty() && !nextTagLabel.isNullOrBlank()) {
            HudPill(
                text = { "Tap anywhere to place $nextTagLabel" },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .activePageTestTag("canvas_empty_whisper", isActivePage)
            )
        }
    }
}

/**
 * Pager duties of a canvas page: reports through [onPagerLockChanged] whether the active page
 * stops the pager ([wouldLockPager]: zoomed in or dragging a tag), and calls [onLeavePage] when
 * the page stops being active, so the photo is fitted again when it comes back. Nothing is reset
 * on the first composition of the active page, so a restored zoom survives activity recreation.
 */
@Composable
private fun PagerPageEffects(
    isActivePage: Boolean,
    wouldLockPager: Boolean,
    onPagerLockChanged: (Boolean) -> Unit,
    onLeavePage: () -> Unit
) {
    val currentOnLeavePage by rememberUpdatedState(onLeavePage)
    LaunchedEffect(isActivePage) {
        if (!isActivePage) currentOnLeavePage()
    }
    val currentOnPagerLockChanged by rememberUpdatedState(onPagerLockChanged)
    val locksPager = isActivePage && wouldLockPager
    LaunchedEffect(locksPager) { currentOnPagerLockChanged(locksPager) }
}

/**
 * One tag badge on the canvas. Zoom, pan and viewport size are read only inside the
 * offset/graphicsLayer lambdas, so a pinch or pan re-places the badge without recomposing it.
 */
@Composable
private fun CanvasTag(
    tag: TagItem,
    imageRect: Rect,
    viewportSize: () -> IntSize,
    zoomScale: () -> Float,
    panOffset: () -> Offset,
    transientDragNormalized: MutableMap<String, Offset>,
    isBeingDragged: Boolean,
    onDraggingTagChanged: (String?) -> Unit,
    onTagClicked: (TagItem) -> Unit,
    onTagMoved: (String, Float, Float) -> Unit
) {
    val metrics = remember(imageRect.width, imageRect.height, tag.style) {
        TagMetricsCalculator.compute(
            imageWidthPx = imageRect.width,
            imageHeightPx = imageRect.height,
            style = tag.style
        )
    }
    val measured = rememberMeasuredTag(tag.label, tag.style, metrics)
    // Refinement 6: PIN_MARKER anchors its bottom tip at the tag point; all other
    // shapes center on it. The zoom scale below keeps that point fixed.
    val isPin = tag.style.shapeStyle == TagShapeStyle.PIN_MARKER
    val currentTag by rememberUpdatedState(tag)
    val currentImageRect by rememberUpdatedState(imageRect)

    Box(
        modifier = Modifier
            .offset {
                val norm = transientDragNormalized[tag.id]
                    ?: Offset(tag.normalizedX, tag.normalizedY)
                val size = viewportSize()
                val zoom = zoomScale()
                val pan = panOffset()
                val center = Offset(size.width / 2f, size.height / 2f)
                // normalized (0..1) -> unzoomed imageRect -> zoomed screen anchor
                val anchorX = (
                    imageRect.left + norm.x * imageRect.width -
                        center.x
                    ) * zoom + center.x + pan.x
                val anchorY = (
                    imageRect.top + norm.y * imageRect.height -
                        center.y
                    ) * zoom + center.y + pan.y
                val topLeftY = if (isPin) {
                    anchorY - measured.totalHeightPx
                } else {
                    anchorY - measured.badgeHeightPx / 2f
                }
                IntOffset(
                    x = (anchorX - measured.badgeWidthPx / 2f).roundToInt(),
                    y = topLeftY.roundToInt()
                )
            }
            .graphicsLayer {
                // Gently grow badges (1.0x..1.22x) so zooming into dense
                // clusters separates tags.
                val badgeScale = badgeZoomMultiplier(zoomScale())
                scaleX = badgeScale
                scaleY = badgeScale
                transformOrigin = if (isPin) {
                    TransformOrigin(0.5f, 1f)
                } else {
                    TransformOrigin.Center
                }
            }
            .testTag("tag_item_${tag.label}")
            .pointerInput(tag.id) {
                detectTapGestures(
                    onTap = {
                        onTagClicked(currentTag)
                    }
                )
            }
            .pointerInput(tag.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        onDraggingTagChanged(currentTag.id)
                        transientDragNormalized[currentTag.id] = Offset(
                            currentTag.normalizedX,
                            currentTag.normalizedY
                        )
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val rect = currentImageRect
                        if (rect.width > 1f && rect.height > 1f) {
                            val prev = transientDragNormalized[currentTag.id]
                                ?: Offset(
                                    currentTag.normalizedX,
                                    currentTag.normalizedY
                                )
                            val zoom = zoomScale()
                            val deltaNormX = dragAmount.x / (rect.width * zoom)
                            val deltaNormY = dragAmount.y / (rect.height * zoom)
                            transientDragNormalized[currentTag.id] = Offset(
                                x = (prev.x + deltaNormX).coerceIn(0f, 1f),
                                y = (prev.y + deltaNormY).coerceIn(0f, 1f)
                            )
                        }
                    },
                    onDragEnd = {
                        val finalNorm = transientDragNormalized[currentTag.id]
                        onDraggingTagChanged(null)
                        if (finalNorm != null) {
                            onTagMoved(currentTag.id, finalNorm.x, finalNorm.y)
                        }
                    },
                    onDragCancel = {
                        transientDragNormalized.remove(currentTag.id)
                        onDraggingTagChanged(null)
                    }
                )
            }
    ) {
        TagBadgeVisual(
            measured = measured,
            style = tag.style,
            metrics = metrics,
            isBeingDragged = isBeingDragged
        )
    }
}

/**
 * Maps a tap at [downPos] on the zoomed/panned viewport back to normalized (0..1) image
 * coordinates, or null when the tap falls outside the image or the image has no size yet.
 */
private fun tapToNormalized(
    downPos: Offset,
    viewportSize: IntSize,
    panOffset: Offset,
    zoomScale: Float,
    rect: Rect
): Offset? {
    val viewportCenter = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
    val unzoomedX = (downPos.x - viewportCenter.x - panOffset.x) / zoomScale + viewportCenter.x
    val unzoomedY = (downPos.y - viewportCenter.y - panOffset.y) / zoomScale + viewportCenter.y
    val hasSize = rect.width > 1f && rect.height > 1f
    if (!hasSize || !rect.contains(Offset(unzoomedX, unzoomedY))) return null
    return Offset(
        x = ((unzoomedX - rect.left) / rect.width).coerceIn(0f, 1f),
        y = ((unzoomedY - rect.top) / rect.height).coerceIn(0f, 1f)
    )
}

private fun calculateAspectFitRect(
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float
): Rect {
    if (listOf(viewportWidth, viewportHeight, imageWidth, imageHeight).any { it <= 0f }) {
        return Rect.Zero
    }
    val scale = min(viewportWidth / imageWidth, viewportHeight / imageHeight)
    val fittedWidth = imageWidth * scale
    val fittedHeight = imageHeight * scale
    val left = (viewportWidth - fittedWidth) / 2f
    val top = (viewportHeight - fittedHeight) / 2f
    return Rect(left, top, left + fittedWidth, top + fittedHeight)
}

/**
 * A frosted dark pill floating over the photo. [text] is read here, so a changing value (the
 * zoom level during a pinch) recomposes only this pill. With [onClick] it is a button whose touch
 * target is at least 48 dp tall around the slim visual pill; [modifier] applies to that target.
 */
@Composable
private fun HudPill(
    text: () -> String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.labelMedium,
    icon: ImageVector? = null,
    iconDescription: String? = null,
    onClick: (() -> Unit)? = null
) {
    val targetModifier = if (onClick != null) {
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            // One announcement per pill.
            .semantics(mergeDescendants = true) {}
            .then(targetModifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(FrostedOverlay)
                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                .padding(horizontal = 12.dp, vertical = if (onClick != null) 8.dp else 6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = iconDescription,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = text(),
                style = textStyle,
                color = Color(0xFFE6E9ED),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Tags [tag] only on the active pager page, so neighbouring pages never duplicate it. */
private fun Modifier.activePageTestTag(tag: String, isActivePage: Boolean): Modifier =
    if (isActivePage) testTag(tag) else this

/** Badge growth with zoom, clamped to 1.0x..1.22x. */
private fun badgeZoomMultiplier(zoomScale: Float): Float =
    (1f + (zoomScale - 1f) * 0.12f).coerceIn(1f, 1.22f)

/** Saves a pan [Offset] across configuration changes and process death. */
private val OffsetSaver = listSaver<Offset, Float>(
    save = { listOf(it.x, it.y) },
    restore = { Offset(it[0], it[1]) }
)

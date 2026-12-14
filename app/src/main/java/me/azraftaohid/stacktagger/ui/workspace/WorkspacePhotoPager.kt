package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.ui.theme.CanvasDeep

/** What the photo pager remembers between its two sync directions. */
private class PhotoPagerSync(var lastActiveImageId: String) {
    /** Scrolls the pager runs to follow the selection; pages they settle on are not reported. */
    var followScrolls = 0
}

/**
 * The stack's photos side by side, each with its own tags: a horizontal swipe on the canvas
 * slides the neighbouring photo in and selects it through [onSelectImage]. The selection in the
 * ViewModel stays the authority, so an outside change (filmstrip, undo, a new or removed photo)
 * moves the pager, and paging never touches the stack's counter. Paging stops while the active
 * photo is zoomed in or a tag is being dragged, and no tag is placed while the pager moves.
 */
@Composable
internal fun WorkspacePhotoPager(
    stack: ImageStack,
    activeImage: StackImage,
    activeImageTags: List<TagItem>,
    tagsByImageId: Map<String, List<TagItem>>,
    showEmptyWhisper: Boolean,
    onSelectImage: (String) -> Unit,
    onPlaceTagAtNormalized: (Float, Float) -> Unit,
    onTagClicked: (TagItem) -> Unit,
    onTagMoved: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val images = stack.images
    val activeIndex = images.indexOfFirst { it.id == activeImage.id }
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceAtLeast(0),
        pageCount = { images.size }
    )
    // The photo whose page asked the pager to stop paging; keyed by photo, so leaving a zoomed
    // photo through the filmstrip or undo pages freely on the next one.
    var lockedImageId by remember { mutableStateOf<String?>(null) }

    SyncPagerWithSelection(pagerState, images, activeImage.id, activeIndex, onSelectImage)

    HorizontalPager(
        state = pagerState,
        modifier = modifier
            .background(CanvasDeep)
            .testTag("workspace_photo_pager"),
        pageSpacing = 12.dp,
        userScrollEnabled = lockedImageId != activeImage.id && images.size > 1,
        key = { page -> images[page].id }
    ) { page ->
        val pageImage = images[page]
        val isActivePage = pageImage.id == activeImage.id
        val pageTags = tagsByImageId[pageImage.id]
            ?: if (isActivePage) activeImageTags else emptyList()
        ZoomableTaggingCanvas(
            activeImage = pageImage,
            tags = pageTags,
            onPlaceTagAtNormalized = { x, y ->
                if (isActivePage && !pagerState.isScrollInProgress) onPlaceTagAtNormalized(x, y)
            },
            onTagClicked = onTagClicked,
            onTagMoved = onTagMoved,
            photoOverlayLabel = "${page + 1} / ${images.size} · ${pageImage.title}",
            nextTagLabel = stack.nextFormattedLabel,
            showEmptyWhisper = showEmptyWhisper,
            isActivePage = isActivePage,
            onPagerLockChanged = { locked ->
                if (locked) {
                    lockedImageId = pageImage.id
                } else if (lockedImageId == pageImage.id) {
                    lockedImageId = null
                }
            },
            isPagerScrolling = { pagerState.isScrollInProgress },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Keeps [pagerState] and the selected photo in step. The selection in the ViewModel stays the
 * authority: [activeImageId] at [activeIndex] of [images] moves the pager, and a page the user
 * settles on is selected through [onSelectImage].
 */
@Composable
private fun SyncPagerWithSelection(
    pagerState: PagerState,
    images: List<StackImage>,
    activeImageId: String,
    activeIndex: Int,
    onSelectImage: (String) -> Unit
) {
    val sync = remember { PhotoPagerSync(activeImageId) }

    // ViewModel -> pager. The same photo at a new index (a photo before it was added or
    // removed) snaps there so it stays put; a newly selected photo slides in. A swipe started
    // meanwhile cancels the scroll, and the page it settles on is selected instead.
    LaunchedEffect(activeImageId, activeIndex) {
        val isNewPhoto = sync.lastActiveImageId != activeImageId
        sync.lastActiveImageId = activeImageId
        val isOffPage = pagerState.currentPage != activeIndex ||
            pagerState.currentPageOffsetFraction != 0f
        if (activeIndex in images.indices && isOffPage) {
            sync.followScrolls++
            try {
                if (isNewPhoto) {
                    pagerState.animateScrollToPage(activeIndex)
                } else {
                    pagerState.scrollToPage(activeIndex)
                }
            } finally {
                sync.followScrolls--
            }
        }
    }

    // Pager -> ViewModel, for a page the user swiped or paged to (also with accessibility page
    // actions); never for a page a follow scroll passes through. A page that only moved
    // index (a photo before it was added or removed) still shows the selected photo.
    val currentImages by rememberUpdatedState(images)
    val currentActiveImageId by rememberUpdatedState(activeImageId)
    val currentOnSelectImage by rememberUpdatedState(onSelectImage)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val settled = currentImages.getOrNull(page)
                val isFollowing = sync.followScrolls > 0
                if (!isFollowing && settled != null && settled.id != currentActiveImageId) {
                    currentOnSelectImage(settled.id)
                }
            }
    }
}

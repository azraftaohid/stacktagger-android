package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.ui.components.StudioSegmentedToggle
import me.azraftaohid.stacktagger.ui.countOf

private const val SCOPE_CURRENT = 0
private const val SCOPE_ALL = 1
private const val PRIMARY_BORDER_ALPHA = 0.35f
private const val DISABLED_ALPHA = 0.45f

/**
 * Export actions for one stack, scoped to the current photo or all photos. [keepPhotoMetadata]
 * is the live app setting, so the gallery card states whether EXIF goes with the files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    stack: ImageStack,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSaveCurrentImageToGallery: () -> Unit,
    onSaveEntireStackToGallery: () -> Unit,
    onShareCurrentImage: () -> Unit,
    onShareEntireStack: () -> Unit,
    onExportCsvSummary: () -> Unit,
    keepPhotoMetadata: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ExportHeader(stackName = stack.name)
            if (isBusy) {
                BusyCard()
            } else {
                ExportActions(
                    stack = stack,
                    keepPhotoMetadata = keepPhotoMetadata,
                    onSaveCurrentImageToGallery = onSaveCurrentImageToGallery,
                    onSaveEntireStackToGallery = onSaveEntireStackToGallery,
                    onShareCurrentImage = onShareCurrentImage,
                    onShareEntireStack = onShareEntireStack,
                    onExportCsvSummary = onExportCsvSummary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ExportHeader(stackName: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Export",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(max = 200.dp)
        ) {
            Text(
                text = stackName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun BusyCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            modifier = Modifier.padding(vertical = 28.dp, horizontal = 20.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            Text(
                text = "Rendering export…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ExportActions(
    stack: ImageStack,
    keepPhotoMetadata: Boolean,
    onSaveCurrentImageToGallery: () -> Unit,
    onSaveEntireStackToGallery: () -> Unit,
    onShareCurrentImage: () -> Unit,
    onShareEntireStack: () -> Unit,
    onExportCsvSummary: () -> Unit
) {
    val photoCount = stack.images.size
    var scope by rememberSaveable(stack.id) {
        mutableIntStateOf(if (photoCount > 1) SCOPE_ALL else SCOPE_CURRENT)
    }
    val isAll = scope == SCOPE_ALL

    StudioSegmentedToggle(
        options = listOf("Current Photo (1)", "All Photos ($photoCount)"),
        selectedIndex = scope,
        onSelect = { scope = it },
        optionTestTags = listOf("export_scope_current", "export_scope_all")
    )

    ExportSectionLabel("Annotated images")
    val jpegCount = if (isAll) "$photoCount annotated JPEGs" else "1 annotated JPEG"
    val metadata = if (keepPhotoMetadata) "Includes EXIF" else "Metadata stripped"
    ExportActionCard(
        icon = Icons.Outlined.Download,
        title = "Save to Gallery",
        subtitle = "$jpegCount · $metadata",
        emphasized = true,
        onClick = if (isAll) onSaveEntireStackToGallery else onSaveCurrentImageToGallery,
        modifier = Modifier.testTag(
            if (isAll) "btn_export_gallery_all" else "btn_export_gallery_current"
        )
    )
    ExportActionCard(
        icon = Icons.Outlined.IosShare,
        title = if (isAll) "Share Photos" else "Share Photo",
        subtitle = "Send via Messages, Mail, or Files",
        onClick = if (isAll) onShareEntireStack else onShareCurrentImage,
        modifier = Modifier.testTag(
            if (isAll) "btn_share_entire_stack" else "btn_share_current_image"
        )
    )

    ExportSectionLabel("Report")
    ExportActionCard(
        icon = Icons.Outlined.Description,
        title = "Export CSV Summary",
        subtitle = "${countOf(stack.tags.size, "tag")} across " +
            "${countOf(photoCount, "photo")} · Spreadsheet-ready",
        onClick = onExportCsvSummary,
        // A report with no tags would be a header-only file.
        enabled = stack.tags.isNotEmpty(),
        modifier = Modifier.testTag("btn_export_csv_report")
    )
}

@Composable
private fun ExportSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

/**
 * A full-width tappable card: icon badge, title, subtitle and chevron. [emphasized] tints it
 * with the primary container; a disabled card fades and ignores taps.
 */
@Composable
private fun ExportActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (emphasized) colors.primaryContainer else colors.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (emphasized) {
                colors.primary.copy(
                    alpha = PRIMARY_BORDER_ALPHA
                )
            } else {
                colors.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = if (emphasized) colors.primary else colors.surfaceContainerHighest,
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (emphasized) colors.onPrimary else colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant
            )
        }
    }
}

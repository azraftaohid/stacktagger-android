package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.model.ImageStack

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
    onExportCsvSummary: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Export",
                style = MaterialTheme.typography.headlineSmall
            )

            if (isBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 16.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Rendering…")
                }
            } else {
                Button(
                    onClick = onSaveCurrentImageToGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_export_gallery_current")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Current Photo")
                }
                OutlinedButton(
                    onClick = onSaveEntireStackToGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_export_gallery_all")
                ) {
                    Icon(Icons.Outlined.Collections, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save All Photos (${stack.images.size})")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                OutlinedButton(
                    onClick = onShareCurrentImage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_share_current_image")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Current Photo")
                }
                OutlinedButton(
                    onClick = onShareEntireStack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_share_entire_stack")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share All Photos")
                }
                OutlinedButton(
                    onClick = onExportCsvSummary,
                    // A report with no tags would be a header-only file.
                    enabled = stack.tags.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_export_csv_report")
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export CSV (${stack.tags.size})")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

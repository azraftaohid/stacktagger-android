package me.azraftaohid.stacktagger.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.ui.components.StudioSectionOverline
import me.azraftaohid.stacktagger.ui.components.StudioSnackbarHost
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

private const val SELECTED_ROW_ALPHA = 0.45f
private const val DISABLED_ROW_ALPHA = 0.38f

/**
 * The `settings` destination: binds [SettingsScreen] and the backup dialogs to [viewModel].
 * The caller owns the document pickers, so their results survive process death; it hands the
 * picked URIs to [viewModel] itself.
 */
@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onPickBackupExportDestination: () -> Unit,
    onPickBackupImportSource: () -> Unit,
    showMessage: (String) -> Unit,
    snackbarHostState: SnackbarHostState? = null
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is SettingsEvent.ShowMessage -> showMessage(event.message)
                }
            }
        }
    }
    SettingsScreen(
        settings = settings,
        versionName = viewModel.versionName,
        maxImportDimensionOptions = viewModel.maxImportDimensionOptions,
        onKeepPhotoMetadataChange = viewModel::setKeepPhotoMetadata,
        onMaxImportDimensionChange = viewModel::setMaxImportDimension,
        backupBusy = backupState != BackupTransferState.Idle,
        onExportBackup = onPickBackupExportDestination,
        onImportBackup = onPickBackupImportSource,
        onBack = onBack,
        snackbarHostState = snackbarHostState
    )
    BackupTransferDialogs(
        state = backupState,
        onConfirmImport = viewModel::confirmImport,
        onDismissImport = viewModel::dismissImportConfirmation,
        onCancelTransfer = viewModel::cancelActiveTransfer
    )
}

/**
 * App settings, with an app name and [versionName] footer below the last section. Shows only
 * the top bar until [settings] has been read. The backup rows are disabled while [backupBusy].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings?,
    versionName: String,
    maxImportDimensionOptions: List<Int>,
    onKeepPhotoMetadataChange: (Boolean) -> Unit,
    onMaxImportDimensionChange: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backupBusy: Boolean = false,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { StudioSnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("btn_settings_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    },
                    title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    ) { innerPadding ->
        if (settings == null) return@Scaffold
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                SettingsSection("Export & Privacy") {
                    KeepPhotoMetadataRow(
                        checked = settings.keepPhotoMetadata,
                        onCheckedChange = onKeepPhotoMetadataChange
                    )
                }
                SettingsSection("Import Resolution") {
                    ImportSizeGroup(
                        selected = settings.maxImportDimension,
                        options = maxImportDimensionOptions,
                        onSelect = onMaxImportDimensionChange
                    )
                }
                SettingsSection("Backup & Transfer") {
                    Column {
                        BackupActionRow(
                            icon = Icons.Outlined.Archive,
                            title = "Export app backup",
                            description = "Save settings, stacks, photos (with original EXIF), " +
                                "and tags to a .zip file.",
                            enabled = !backupBusy,
                            onClick = onExportBackup,
                            tag = "btn_export_backup"
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        BackupActionRow(
                            icon = Icons.Outlined.Unarchive,
                            title = "Import app backup",
                            description = "Merge into current data or replace everything " +
                                "from a .zip backup.",
                            enabled = !backupBusy,
                            onClick = onImportBackup,
                            tag = "btn_import_backup"
                        )
                    }
                }
                AppVersionFooter(versionName = versionName)
            }
        }
    }
}

/** A [StudioSectionOverline] label above one grouped, hairline-bordered card. */
@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionOverline(text = title, modifier = Modifier.padding(horizontal = 4.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}

/** A quiet, centered sign-off: the app name over its monospaced version, read as one node. */
@Composable
private fun AppVersionFooter(versionName: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("text_app_version")
    ) {
        Text(
            text = "StackTagger",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Version $versionName",
            style = MonoTypography.small,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun KeepPhotoMetadataRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(16.dp)
            .testTag("switch_keep_photo_metadata")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Outlined.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Keep photo metadata on export",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = "Preserve original date, camera and location EXIF on exported JPEGs. " +
                    "Applies to all photos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A tappable action with an icon badge, a title, a description and a chevron. */
@Composable
private fun BackupActionRow(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DISABLED_ROW_ALPHA)
            .padding(16.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun ImportSizeGroup(selected: Int, options: List<Int>, onSelect: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Max long-edge size for newly imported photos.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { index, option ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                ImportSizeRow(
                    option = option,
                    selected = option == selected,
                    onClick = { onSelect(option) }
                )
            }
        }
    }
}

@Composable
private fun ImportSizeRow(option: Int, selected: Boolean, onClick: () -> Unit) {
    val highlight = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = SELECTED_ROW_ALPHA)
    } else {
        Color.Transparent
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(highlight)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("radio_import_size_$option")
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$option px",
                    style = MonoTypography.large
                )
                if (option == AppSettings.DEFAULT_MAX_IMPORT_DIMENSION) {
                    Spacer(modifier = Modifier.width(8.dp))
                    DefaultPill()
                }
            }
            importSizeDescription(option)?.let { description ->
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = if (selected) {
                Icons.Filled.CheckCircle
            } else {
                Icons.Outlined.RadioButtonUnchecked
            },
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun DefaultPill() {
    Text(
        text = "Default",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

private fun importSizeDescription(option: Int): String? = when (option) {
    2048 -> "Compact · Smaller storage"
    3072 -> "Balanced · Sharp detail & fast export"
    4096 -> "Maximum · Best for dense wide shots"
    else -> null
}

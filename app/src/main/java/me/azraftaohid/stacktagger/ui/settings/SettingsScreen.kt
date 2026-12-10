package me.azraftaohid.stacktagger.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.azraftaohid.stacktagger.domain.model.AppSettings

/** The `settings` destination: binds [SettingsScreen] to [viewModel]. */
@Composable
fun SettingsRoute(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsScreen(
        settings = settings,
        maxImportDimensionOptions = viewModel.maxImportDimensionOptions,
        onKeepPhotoMetadataChange = viewModel::setKeepPhotoMetadata,
        onMaxImportDimensionChange = viewModel::setMaxImportDimension,
        onBack = onBack
    )
}

/** App settings. Shows only the top bar until [settings] has been read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings?,
    maxImportDimensionOptions: List<Int>,
    onKeepPhotoMetadataChange: (Boolean) -> Unit,
    onMaxImportDimensionChange: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("btn_settings_back")) {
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
        }
    ) { innerPadding ->
        if (settings == null) return@Scaffold
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .widthIn(max = 680.dp)
                .padding(vertical = 8.dp)
        ) {
            SectionHeader("Export")
            KeepPhotoMetadataRow(
                checked = settings.keepPhotoMetadata,
                onCheckedChange = onKeepPhotoMetadataChange
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SectionHeader("Import")
            ImportSizeGroup(
                selected = settings.maxImportDimension,
                options = maxImportDimensionOptions,
                onSelect = onMaxImportDimensionChange
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun KeepPhotoMetadataRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("switch_keep_photo_metadata")
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Keep photo metadata on export", style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "Exported photos keep their original details, such as date, camera " +
                    "and location. Applies to every photo, including ones already imported.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ImportSizeGroup(selected: Int, options: List<Int>, onSelect: (Int) -> Unit) {
    Text(
        text = "Largest photo size. Applies to future imports; photos already in a stack " +
            "keep their size.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .selectableGroup()
    ) {
        options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = option == selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) }
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("radio_import_size_$option")
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = if (option == AppSettings.DEFAULT_MAX_IMPORT_DIMENSION) {
                        "$option px (default)"
                    } else {
                        "$option px"
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

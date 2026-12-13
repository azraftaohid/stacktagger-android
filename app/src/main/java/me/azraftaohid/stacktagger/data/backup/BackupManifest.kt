package me.azraftaohid.stacktagger.data.backup

import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagStyle

/** The `manifest.json` entry of a backup archive: everything except the photo bytes. */
internal data class BackupManifest(
    val formatVersion: Int,
    val appVersion: String,
    val exportedAtMillis: Long,
    val settings: AppSettings,
    val stacks: List<BackupStackRecord>
) {
    fun toSummary(): BackupSummary = BackupSummary(
        formatVersion = formatVersion,
        appVersion = appVersion,
        exportedAtMillis = exportedAtMillis,
        stackCount = stacks.size,
        photoCount = stacks.sumOf { it.images.size },
        tagCount = stacks.sumOf { it.tags.size },
        settings = settings
    )
}

/** One stack: the columns of `ImageStackEntity` plus its photos and tags. */
internal data class BackupStackRecord(
    val id: String,
    val name: String,
    val createdAt: Long,
    val incrementConfig: IncrementConfig,
    val currentDefaultStyle: TagStyle,
    val currentCounterValue: Int,
    val retroactiveStylePreference: RetroactiveStylePreference,
    val retroactiveSequencePreference: RetroactiveStylePreference,
    val images: List<BackupImageRecord>,
    val tags: List<BackupTagRecord>
)

/** One photo; [archivePath] names its JPEG entry in the archive (`photos/<stack>/<file>.jpg`). */
internal data class BackupImageRecord(
    val id: String,
    val archivePath: String,
    val displayOrder: Int,
    val intrinsicWidth: Int,
    val intrinsicHeight: Int,
    val title: String
)

/** One tag: the columns of `TagItemEntity`; its stack is the enclosing [BackupStackRecord]. */
internal data class BackupTagRecord(
    val id: String,
    val imageId: String,
    val label: String,
    val sequenceNumber: Int,
    val normalizedX: Float,
    val normalizedY: Float,
    val style: TagStyle,
    val incrementConfigSnapshot: IncrementConfig,
    val isCustomLabel: Boolean,
    val createdAt: Long,
    val placementOrder: Long
)

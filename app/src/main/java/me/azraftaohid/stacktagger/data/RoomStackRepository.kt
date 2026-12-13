package me.azraftaohid.stacktagger.data

import android.util.Log
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackDao
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.db.TagItemEntity
import me.azraftaohid.stacktagger.data.db.toDomain
import me.azraftaohid.stacktagger.data.demo.DemoContent
import me.azraftaohid.stacktagger.data.demo.DemoStackSeed
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.data.files.ImportBatch
import me.azraftaohid.stacktagger.data.files.ImportedImage
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.StackRepository
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.CreatedStack
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle

/**
 * Room-backed [StackRepository]. Counter changes run as DAO transactions that read the counter
 * from the database; photo files are written and deleted only through [ImageFileStore], and
 * deleted only after the database change commits.
 */
class RoomStackRepository(
    private val stackDao: StackDao,
    private val fileStore: ImageFileStore,
    private val settingsRepository: SettingsRepository,
    private val demoContent: DemoContent = DemoContent()
) : StackRepository {
    /**
     * Built once by `AppContainer` in `Application.onCreate`, so this is the process start:
     * files written before it belong to an earlier process; later ones may be in flight.
     */
    private val processStartMillis = System.currentTimeMillis()
    private val pruneStarted = AtomicBoolean(false)

    override fun observeStackSummaries(): Flow<List<StackSummary>> =
        stackDao.observeStackSummaries().map { rows ->
            rows.map { it.toDomain(fileStore::resolve) }
        }

    override fun observeStack(stackId: String): Flow<ImageStack?> =
        stackDao.observeStack(stackId).map { it?.toDomain(fileStore::resolve) }

    override suspend fun createStack(
        name: String,
        incrementConfig: IncrementConfig,
        defaultStyle: TagStyle,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit
    ): CreatedStack {
        val stackId = UUID.randomUUID().toString()
        val batch = importBatch(stackId, sourceUris, onProgress)
        if (batch.images.isEmpty()) {
            fileStore.deleteStackDirectory(stackId)
            return CreatedStack(stackId = null, importResult = batch.result)
        }
        val stackEntity = ImageStackEntity(
            id = stackId,
            name = name.ifBlank { "Untitled Stack" },
            createdAt = System.currentTimeMillis(),
            incrementConfig = incrementConfig,
            currentDefaultStyle = defaultStyle,
            currentCounterValue = incrementConfig.startValue,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )
        insertOrDeleteFiles(batch) {
            stackDao.insertStackWithImagesAndTags(
                stack = stackEntity,
                images = batch.images.mapIndexed { index, image -> image.toEntity(stackId, index) }
            )
        }
        return CreatedStack(stackId = stackId, importResult = batch.result)
    }

    override suspend fun appendImages(
        stackId: String,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit
    ): ImportResult {
        val details = stackDao.getStackWithDetails(stackId)
            ?: return ImportResult(imported = 0, failed = sourceUris.size)
        val firstOrder = (details.images.maxOfOrNull { it.displayOrder } ?: -1) + 1
        val batch = importBatch(stackId, sourceUris, onProgress)
        if (batch.images.isNotEmpty()) {
            insertOrDeleteFiles(batch) {
                stackDao.insertImages(
                    batch.images.mapIndexed { index, image ->
                        image.toEntity(stackId, firstOrder + index)
                    }
                )
            }
        }
        return batch.result
    }

    override suspend fun loadDemoStack(name: String?): String? {
        if (!DemoContent.isAvailable) return null
        val stackId = UUID.randomUUID().toString()
        val seed = demoContent.generateDemoStack()
        val batch = fileStore.storeGeneratedImages(stackId, seed.photos.map { it.bitmap })
        return if (batch.failed > 0) {
            fileStore.deleteStackDirectory(stackId)
            null
        } else {
            insertDemoStack(stackId, name, seed, batch)
        }
    }

    private suspend fun insertDemoStack(
        stackId: String,
        name: String?,
        seed: DemoStackSeed,
        batch: ImportBatch
    ): String {
        val now = System.currentTimeMillis()
        val config = IncrementConfig(
            prefix = seed.prefix,
            suffix = "",
            startValue = seed.startValue,
            stepValue = seed.stepValue
        )
        val style = TagStyle(
            sizeScale = 1.0f,
            backgroundColorArgb = 0xFFFF6B2CL,
            backgroundAlpha = 0.94f,
            textColorArgb = 0xFFFFFFFFL,
            borderColorArgb = 0xFFFFFFFFL,
            shapeStyle = TagShapeStyle.PILL_BADGE
        )
        val images = batch.images.mapIndexed { index, image ->
            image.toEntity(stackId, index, seed.photos[index].title)
        }
        val tags = mutableListOf<TagItemEntity>()
        var nextCounter = config.startValue
        seed.sampleTagSeeds.forEachIndexed { idx, tagSeed ->
            val targetImage = images.getOrNull(tagSeed.imageIndex) ?: return@forEachIndexed
            tags.add(
                TagItemEntity(
                    id = UUID.randomUUID().toString(),
                    imageId = targetImage.id,
                    stackId = stackId,
                    label = SequenceFormatter.format(nextCounter, config),
                    sequenceNumber = nextCounter,
                    normalizedX = tagSeed.normalizedX,
                    normalizedY = tagSeed.normalizedY,
                    style = style,
                    incrementConfigSnapshot = config,
                    isCustomLabel = false,
                    createdAt = now + idx * SAMPLE_TAG_TIME_STEP_MS,
                    placementOrder = idx + 1L
                )
            )
            nextCounter += config.stepValue
        }
        val stackEntity = ImageStackEntity(
            id = stackId,
            name = name?.takeIf { it.isNotBlank() } ?: seed.defaultName,
            createdAt = now,
            incrementConfig = config,
            currentDefaultStyle = style,
            currentCounterValue = nextCounter,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )
        insertOrDeleteFiles(batch) {
            stackDao.insertStackWithImagesAndTags(stack = stackEntity, images = images, tags = tags)
        }
        return stackId
    }

    override suspend fun appendSamplePhoto(stackId: String): StackImage? {
        val details = stackDao.getStackWithDetails(stackId)
        if (!DemoContent.isAvailable || details == null) return null
        val nextOrder = (details.images.maxOfOrNull { it.displayOrder } ?: -1) + 1
        val photo = demoContent.generateSinglePhoto(nextOrder)
        val batch = fileStore.storeGeneratedImages(stackId, listOf(photo.bitmap))
        return batch.images.singleOrNull()?.let { stored ->
            val chosen = stored.toEntity(stackId, nextOrder, photo.title)
            insertOrDeleteFiles(batch) { stackDao.insertImages(listOf(chosen)) }
            chosen.toDomain(fileStore::resolve)
        }
    }

    override suspend fun deleteStack(stackId: String) {
        stackDao.deleteStackById(stackId)
        fileStore.deleteStackDirectory(stackId)
    }

    override suspend fun removeImage(
        stackId: String,
        imageId: String,
        renumberSubsequent: Boolean
    ): Boolean {
        val removedPath = stackDao.removeImage(stackId, imageId, renumberSubsequent)
        if (removedPath != null) fileStore.deleteFiles(listOf(removedPath))
        return removedPath != null
    }

    override suspend fun placeTag(
        stackId: String,
        imageId: String,
        normalizedX: Float,
        normalizedY: Float
    ): TagItem? = stackDao.placeTag(
        stackId = stackId,
        imageId = imageId,
        normalizedX = normalizedX,
        normalizedY = normalizedY,
        now = System.currentTimeMillis()
    )?.toDomain()

    override suspend fun undoLastTag(stackId: String): TagItem? =
        stackDao.undoLastTag(stackId)?.toDomain()

    override suspend fun adjustCounterByStep(stackId: String, deltaSteps: Int) {
        stackDao.adjustCounterByStep(stackId, deltaSteps)
    }

    override suspend fun setCounter(stackId: String, value: Int) {
        stackDao.setCounter(stackId, value)
    }

    override suspend fun clearAllTags(stackId: String, resetCounterToStart: Boolean) {
        stackDao.clearAllTags(stackId, resetCounterToStart)
    }

    override suspend fun deleteTag(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean,
        deleteAllMatching: Boolean
    ): Int = stackDao.deleteTag(stackId, tagId, renumberSubsequent, deleteAllMatching)

    override suspend fun moveTag(tagId: String, normalizedX: Float, normalizedY: Float) {
        stackDao.moveTag(tagId, normalizedX.coerceIn(0f, 1f), normalizedY.coerceIn(0f, 1f))
    }

    override suspend fun editTag(tagId: String, label: String, style: TagStyle) {
        stackDao.editTag(tagId, label.trim().ifEmpty { null }, style)
    }

    override suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) {
        stackDao.applyStyleChanges(stackId, newStyle, applyToAllExisting, newPreference)
    }

    override suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int = stackDao.applySequenceChanges(
        stackId = stackId,
        newConfig = newConfig,
        newCounterValue = newCounterValue,
        selectedVariationsToUpdate = selectedVariationsToUpdate,
        newPreference = newPreference
    )

    override suspend fun updateStackSettings(
        stackId: String,
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    ) {
        stackDao.updateStackSettings(
            stackId = stackId,
            name = newName.takeIf { it.isNotBlank() },
            stylePreference = retroactiveStylePreference,
            sequencePreference = retroactiveSequencePreference
        )
    }

    override suspend fun pruneOrphanedFiles() {
        if (!pruneStarted.compareAndSet(false, true)) return
        // Paths first: a file is only deleted when no row names it at the time of this read.
        val knownPaths = stackDao.getAllImagePaths().toSet()
        val knownStackIds = stackDao.getAllStackIds().toSet()
        val deleted = fileStore.deleteOrphanedFiles(
            knownStackIds = knownStackIds,
            knownPaths = knownPaths,
            olderThanMillis = processStartMillis - MTIME_SLACK_MS
        )
        if (deleted > 0) Log.i(TAG, "Deleted $deleted orphaned photo files")
    }

    /** Imports with the import cap the user chose, read at import time. */
    private suspend fun importBatch(
        stackId: String,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit
    ): ImportBatch = fileStore.importImages(
        stackId = stackId,
        sourceUris = sourceUris,
        maxDimension = settingsRepository.settings.first().maxImportDimension,
        onProgress = onProgress
    )

    /** Runs [insert]; if it fails or is cancelled, deletes the files the import wrote. */
    private suspend fun insertOrDeleteFiles(batch: ImportBatch, insert: suspend () -> Unit) {
        var committed = false
        try {
            insert()
            committed = true
        } finally {
            if (!committed) {
                withContext(NonCancellable) {
                    fileStore.deleteFiles(batch.images.map { it.relativePath })
                }
            }
        }
    }

    private fun ImportedImage.toEntity(
        stackId: String,
        displayOrder: Int,
        title: String = "Photo ${displayOrder + 1}"
    ) = StackImageEntity(
        id = id,
        stackId = stackId,
        relativePath = relativePath,
        displayOrder = displayOrder,
        intrinsicWidth = width,
        intrinsicHeight = height,
        title = title
    )

    private companion object {
        const val TAG = "RoomStackRepository"
        const val SAMPLE_TAG_TIME_STEP_MS = 10L

        /** File timestamps can be truncated (to the second on some file systems). */
        const val MTIME_SLACK_MS = 2_000L
    }
}

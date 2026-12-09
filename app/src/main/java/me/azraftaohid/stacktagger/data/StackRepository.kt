package me.azraftaohid.stacktagger.data

import android.content.Context
import android.net.Uri
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackDao
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.db.TagItemEntity
import me.azraftaohid.stacktagger.data.db.toDomain
import me.azraftaohid.stacktagger.data.db.toEntity
import me.azraftaohid.stacktagger.data.demo.DemoContent
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.data.files.ImportBatch
import me.azraftaohid.stacktagger.data.files.ImportedImage
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.CreatedStack
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle

class StackRepository(
    private val stackDao: StackDao,
    private val fileStore: ImageFileStore,
    private val appContext: Context
) {
    val allStacks: Flow<List<ImageStack>> = stackDao.observeAllStacks().map { list ->
        list.map { details -> details.toDomain(fileStore::resolve) }
    }

    /**
     * Imports gallery images with progress updates BEFORE inserting the stack and images
     * together in a single Room transaction so an empty 0-image stack never appears in the list.
     */
    suspend fun createStackFromGallery(
        name: String,
        uris: List<Uri>,
        incrementConfig: IncrementConfig,
        defaultStyle: TagStyle,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): CreatedStack {
        val stackId = UUID.randomUUID().toString()
        val batch = fileStore.importImages(
            stackId = stackId,
            sourceUris = uris.map(Uri::toString),
            maxDimension = AppSettings.DEFAULT_MAX_IMPORT_DIMENSION,
            onProgress = onProgress
        )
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

    suspend fun loadDemoStack(customName: String? = null): String? = withContext(Dispatchers.IO) {
        if (!DemoContent.isAvailable) return@withContext null
        val stackId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val seed = DemoContent.generateDemoStack(appContext, stackId)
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
        val images = seed.images.map { img ->
            StackImageEntity(
                id = img.id,
                stackId = img.stackId,
                relativePath = fileStore.relativePathOf(img.filePath),
                displayOrder = img.displayOrder,
                intrinsicWidth = img.intrinsicWidth,
                intrinsicHeight = img.intrinsicHeight,
                title = img.title
            )
        }
        val tags = mutableListOf<TagItemEntity>()
        var nextCounter = config.startValue
        seed.sampleTagSeeds.forEachIndexed { idx, tagSeed ->
            val targetImage = images.getOrNull(tagSeed.imageIndex) ?: return@forEachIndexed
            val seq = nextCounter
            tags.add(
                TagItemEntity(
                    id = UUID.randomUUID().toString(),
                    imageId = targetImage.id,
                    stackId = stackId,
                    label = SequenceFormatter.format(seq, config),
                    sequenceNumber = seq,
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
            name = customName?.takeIf { it.isNotBlank() } ?: seed.defaultName,
            createdAt = now,
            incrementConfig = config,
            currentDefaultStyle = style,
            currentCounterValue = nextCounter,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )

        stackDao.insertStackWithImagesAndTags(
            stack = stackEntity,
            images = images,
            tags = tags
        )
        stackId
    }

    suspend fun appendGalleryImages(
        stackId: String,
        uris: List<Uri>,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): ImportResult {
        val details = stackDao.getStackWithDetails(stackId)
            ?: return ImportResult(imported = 0, failed = uris.size)
        val currentMaxOrder = details.images.maxOfOrNull { it.displayOrder } ?: -1
        val batch = fileStore.importImages(
            stackId = stackId,
            sourceUris = uris.map(Uri::toString),
            maxDimension = AppSettings.DEFAULT_MAX_IMPORT_DIMENSION,
            onProgress = onProgress
        )
        if (batch.images.isNotEmpty()) {
            insertOrDeleteFiles(batch) {
                stackDao.insertImages(
                    batch.images.mapIndexed { index, image ->
                        image.toEntity(stackId, currentMaxOrder + 1 + index)
                    }
                )
            }
        }
        return batch.result
    }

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

    private fun ImportedImage.toEntity(stackId: String, displayOrder: Int) = StackImageEntity(
        id = id,
        stackId = stackId,
        relativePath = relativePath,
        displayOrder = displayOrder,
        intrinsicWidth = width,
        intrinsicHeight = height,
        title = "Photo ${displayOrder + 1}"
    )

    suspend fun appendSamplePhoto(stackId: String): StackImage? = withContext(Dispatchers.IO) {
        if (!DemoContent.isAvailable) return@withContext null
        val details = stackDao.getStackWithDetails(stackId) ?: return@withContext null
        val nextOrder = (details.images.maxOfOrNull { it.displayOrder } ?: -1) + 1
        val generated = DemoContent.generateSinglePhoto(appContext, stackId, nextOrder)
        val chosen = StackImageEntity(
            id = generated.id,
            stackId = generated.stackId,
            relativePath = fileStore.relativePathOf(generated.filePath),
            displayOrder = generated.displayOrder,
            intrinsicWidth = generated.intrinsicWidth,
            intrinsicHeight = generated.intrinsicHeight,
            title = generated.title
        )
        stackDao.insertImages(listOf(chosen))
        chosen.toDomain(fileStore::resolve)
    }

    suspend fun placeTag(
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

    suspend fun undoLastTag(stackId: String): TagItem? = stackDao.undoLastTag(stackId)?.toDomain()

    suspend fun updateTag(tag: TagItem) {
        stackDao.updateTag(tag.toEntity())
    }

    suspend fun deleteTag(stackId: String, tagId: String, renumberSubsequent: Boolean) {
        stackDao.deleteTag(stackId, tagId, renumberSubsequent)
    }

    suspend fun applySequenceChanges(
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

    suspend fun adjustCounterByStep(stackId: String, deltaSteps: Int) {
        stackDao.adjustCounterByStep(stackId, deltaSteps)
    }

    suspend fun setCounter(stackId: String, value: Int) {
        stackDao.setCounter(stackId, value)
    }

    suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) {
        stackDao.applyStyleChanges(stackId, newStyle, applyToAllExisting, newPreference)
    }

    suspend fun updateStackSettings(
        stackId: String,
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    ) {
        val details = stackDao.getStackWithDetails(stackId) ?: return
        stackDao.updateStack(
            details.stack.copy(
                name = newName.ifBlank { details.stack.name },
                retroactiveStylePreference = retroactiveStylePreference,
                retroactiveSequencePreference = retroactiveSequencePreference
            )
        )
    }

    suspend fun clearAllTags(stackId: String, resetCounterToStart: Boolean) {
        stackDao.clearAllTags(stackId, resetCounterToStart)
    }

    suspend fun deleteStack(stackId: String) {
        stackDao.deleteStackById(stackId)
        fileStore.deleteStackDirectory(stackId)
    }

    companion object {
        private const val SAMPLE_TAG_TIME_STEP_MS = 10L
    }
}

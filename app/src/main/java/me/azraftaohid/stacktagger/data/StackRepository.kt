package me.azraftaohid.stacktagger.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.model.ImageStack
import me.azraftaohid.stacktagger.model.IncrementConfig
import me.azraftaohid.stacktagger.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.model.SequenceFormatter
import me.azraftaohid.stacktagger.model.StackImage
import me.azraftaohid.stacktagger.model.TagItem
import me.azraftaohid.stacktagger.model.TagShapeStyle
import me.azraftaohid.stacktagger.model.TagStyle

class StackRepository(private val stackDao: StackDao, private val appContext: Context) {
    val allStacks: Flow<List<ImageStack>> = stackDao.observeAllStacks().map { list ->
        list.map { it.toDomainModel() }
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
    ): String = withContext(Dispatchers.IO) {
        val stackId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val total = uris.size

        val importedImages = uris.mapIndexedNotNull { index, uri ->
            onProgress(index + 1, total)
            LocalImageStorage.importGalleryImage(
                context = appContext,
                stackId = stackId,
                sourceUri = uri,
                displayOrder = index
            )
        }

        val finalImages = importedImages.ifEmpty {
            LocalImageStorage.generateDemoStackImages(appContext, stackId)
        }

        val stackEntity = ImageStackEntity(
            id = stackId,
            name = name.ifBlank { "Untitled Stack" },
            createdAt = now,
            incrementConfig = incrementConfig,
            currentDefaultStyle = defaultStyle,
            currentCounterValue = incrementConfig.startValue,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )

        stackDao.insertStackWithImagesAndTags(
            stack = stackEntity,
            images = finalImages.map { it.toEntity() }
        )
        stackId
    }

    suspend fun createDemoStack(
        customName: String? = null,
        prepopulateSampleTags: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val stackId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val config = IncrementConfig(
            prefix = "bag-",
            suffix = "",
            startValue = 1,
            stepValue = 1
        )
        val style = TagStyle(
            sizeScale = 1.0f,
            backgroundColorArgb = 0xFFFF6B2CL,
            backgroundAlpha = 0.94f,
            textColorArgb = 0xFFFFFFFFL,
            borderColorArgb = 0xFFFFFFFFL,
            shapeStyle = TagShapeStyle.PILL_BADGE
        )

        val demoImages = LocalImageStorage.generateDemoStackImages(appContext, stackId)
        val sampleTags = mutableListOf<TagItemEntity>()
        var nextCounter = config.startValue

        if (prepopulateSampleTags && demoImages.size >= 2) {
            val angle1Positions = listOf(
                0.25f to 0.36f,
                0.52f to 0.34f,
                0.77f to 0.36f
            )
            angle1Positions.forEachIndexed { idx, (nx, ny) ->
                val seq = nextCounter
                sampleTags.add(
                    TagItemEntity(
                        id = UUID.randomUUID().toString(),
                        imageId = demoImages[0].id,
                        stackId = stackId,
                        label = SequenceFormatter.format(seq, config),
                        sequenceNumber = seq,
                        normalizedX = nx,
                        normalizedY = ny,
                        style = style,
                        incrementConfigSnapshot = config,
                        isCustomLabel = false,
                        createdAt = now + idx * 10L
                    )
                )
                nextCounter += config.stepValue
            }

            val angle2Positions = listOf(
                0.25f to 0.35f,
                0.50f to 0.72f
            )
            angle2Positions.forEachIndexed { idx, (nx, ny) ->
                val seq = nextCounter
                sampleTags.add(
                    TagItemEntity(
                        id = UUID.randomUUID().toString(),
                        imageId = demoImages[1].id,
                        stackId = stackId,
                        label = SequenceFormatter.format(seq, config),
                        sequenceNumber = seq,
                        normalizedX = nx,
                        normalizedY = ny,
                        style = style,
                        incrementConfigSnapshot = config,
                        isCustomLabel = false,
                        createdAt = now + 100L + idx * 10L
                    )
                )
                nextCounter += config.stepValue
            }
        }

        val stackEntity = ImageStackEntity(
            id = stackId,
            name = customName?.takeIf { it.isNotBlank() } ?: "Terminal B • Luggage Audit",
            createdAt = now,
            incrementConfig = config,
            currentDefaultStyle = style,
            currentCounterValue = nextCounter,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )

        stackDao.insertStackWithImagesAndTags(
            stack = stackEntity,
            images = demoImages.map { it.toEntity() },
            tags = sampleTags
        )
        stackId
    }

    suspend fun appendGalleryImages(
        stackId: String,
        uris: List<Uri>,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val details = stackDao.getStackWithDetails(stackId) ?: return@withContext 0
        val currentMaxOrder = details.images.maxOfOrNull { it.displayOrder } ?: -1
        val total = uris.size
        val added = uris.mapIndexedNotNull { idx, uri ->
            onProgress(idx + 1, total)
            LocalImageStorage.importGalleryImage(
                context = appContext,
                stackId = stackId,
                sourceUri = uri,
                displayOrder = currentMaxOrder + 1 + idx
            )
        }
        if (added.isNotEmpty()) {
            stackDao.insertImages(added.map { it.toEntity() })
        }
        added.size
    }

    suspend fun appendDemoImage(stackId: String): StackImage? = withContext(Dispatchers.IO) {
        val details = stackDao.getStackWithDetails(stackId) ?: return@withContext null
        val nextOrder = (details.images.maxOfOrNull { it.displayOrder } ?: -1) + 1
        val generated = LocalImageStorage.generateDemoStackImages(appContext, stackId)
        val chosen = generated.getOrElse(nextOrder % generated.size) { generated.first() }
            .copy(
                id = UUID.randomUUID().toString(),
                displayOrder = nextOrder,
                title = "Angle ${nextOrder + 1} • Extra Bay"
            )
        stackDao.insertImages(listOf(chosen.toEntity()))
        chosen
    }

    suspend fun placeTagAndIncrement(tag: TagItem, nextCounterValue: Int) {
        stackDao.placeTagAndIncrement(tag.toEntity(), nextCounterValue)
    }

    suspend fun undoLastTagInStack(stackId: String): TagItemEntity? =
        stackDao.undoLastTagInStack(stackId)

    suspend fun updateTag(tag: TagItem) {
        stackDao.updateTag(tag.toEntity())
    }

    suspend fun deleteTagWithOptionalRenumber(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean
    ) {
        stackDao.deleteTagWithOptionalRenumber(stackId, tagId, renumberSubsequent)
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

    suspend fun updateCounterValue(stackId: String, newCounterValue: Int) {
        val details = stackDao.getStackWithDetails(stackId) ?: return
        stackDao.updateStack(details.stack.copy(currentCounterValue = newCounterValue))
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

    suspend fun clearAllTagsInStack(stackId: String, resetCounterToStart: Boolean) {
        val details = stackDao.getStackWithDetails(stackId) ?: return
        details.tags.forEach { stackDao.deleteTagById(it.id) }
        if (resetCounterToStart) {
            stackDao.updateStack(
                details.stack.copy(currentCounterValue = details.stack.incrementConfig.startValue)
            )
        }
    }

    suspend fun deleteStack(stackId: String) = withContext(Dispatchers.IO) {
        stackDao.deleteStackById(stackId)
        File(appContext.filesDir, "stacks/$stackId").deleteRecursively()
    }
}

private fun StackImage.toEntity(): StackImageEntity = StackImageEntity(
    id = id,
    stackId = stackId,
    imageUri = imageUri,
    displayOrder = displayOrder,
    intrinsicWidth = intrinsicWidth,
    intrinsicHeight = intrinsicHeight,
    title = title
)

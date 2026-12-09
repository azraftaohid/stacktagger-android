package me.azraftaohid.stacktagger.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlin.math.max
import kotlinx.coroutines.flow.Flow
import me.azraftaohid.stacktagger.model.ImageStack
import me.azraftaohid.stacktagger.model.IncrementConfig
import me.azraftaohid.stacktagger.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.model.SequenceFormatter
import me.azraftaohid.stacktagger.model.StackImage
import me.azraftaohid.stacktagger.model.TagItem
import me.azraftaohid.stacktagger.model.TagStyle

@Entity(tableName = "image_stacks")
data class ImageStackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    @Embedded(prefix = "inc_") val incrementConfig: IncrementConfig,
    @Embedded(prefix = "style_") val currentDefaultStyle: TagStyle,
    val currentCounterValue: Int,
    val retroactiveStylePreference: RetroactiveStylePreference,
    val retroactiveSequencePreference: RetroactiveStylePreference =
        RetroactiveStylePreference.ASK_ALWAYS
)

@Entity(
    tableName = "stack_images",
    foreignKeys = [
        ForeignKey(
            entity = ImageStackEntity::class,
            parentColumns = ["id"],
            childColumns = ["stackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("stackId")]
)
data class StackImageEntity(
    @PrimaryKey val id: String,
    val stackId: String,
    val imageUri: String,
    val displayOrder: Int,
    val intrinsicWidth: Int,
    val intrinsicHeight: Int,
    val title: String
)

@Entity(
    tableName = "tag_items",
    foreignKeys = [
        ForeignKey(
            entity = ImageStackEntity::class,
            parentColumns = ["id"],
            childColumns = ["stackId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StackImageEntity::class,
            parentColumns = ["id"],
            childColumns = ["imageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("stackId"), Index("imageId")]
)
data class TagItemEntity(
    @PrimaryKey val id: String,
    val imageId: String,
    val stackId: String,
    val label: String,
    val sequenceNumber: Int,
    val normalizedX: Float,
    val normalizedY: Float,
    @Embedded(prefix = "tag_style_") val style: TagStyle,
    @Embedded(prefix = "snap_inc_") val incrementConfigSnapshot: IncrementConfig,
    val isCustomLabel: Boolean,
    val createdAt: Long
)

data class StackWithDetails(
    @Embedded val stack: ImageStackEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "stackId"
    )
    val images: List<StackImageEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "stackId"
    )
    val tags: List<TagItemEntity>
) {
    fun toDomainModel(): ImageStack = ImageStack(
        id = stack.id,
        name = stack.name,
        createdAt = stack.createdAt,
        images = images.sortedBy { it.displayOrder }.map {
            StackImage(
                id = it.id,
                stackId = it.stackId,
                imageUri = it.imageUri,
                displayOrder = it.displayOrder,
                intrinsicWidth = it.intrinsicWidth,
                intrinsicHeight = it.intrinsicHeight,
                title = it.title
            )
        },
        tags = tags.sortedWith(
            compareBy<TagItemEntity> {
                it.createdAt
            }.thenBy { it.sequenceNumber }
        ).map {
            TagItem(
                id = it.id,
                imageId = it.imageId,
                stackId = it.stackId,
                label = it.label,
                sequenceNumber = it.sequenceNumber,
                normalizedX = it.normalizedX,
                normalizedY = it.normalizedY,
                style = it.style,
                incrementConfigSnapshot = it.incrementConfigSnapshot,
                isCustomLabel = it.isCustomLabel,
                createdAt = it.createdAt
            )
        },
        incrementConfig = stack.incrementConfig,
        currentDefaultStyle = stack.currentDefaultStyle,
        currentCounterValue = stack.currentCounterValue,
        retroactiveStylePreference = stack.retroactiveStylePreference,
        retroactiveSequencePreference = stack.retroactiveSequencePreference
    )
}

fun TagItem.toEntity(): TagItemEntity = TagItemEntity(
    id = id,
    imageId = imageId,
    stackId = stackId,
    label = label,
    sequenceNumber = sequenceNumber,
    normalizedX = normalizedX,
    normalizedY = normalizedY,
    style = style,
    incrementConfigSnapshot = incrementConfigSnapshot,
    isCustomLabel = isCustomLabel,
    createdAt = createdAt
)

@Dao
interface StackDao {
    @Transaction
    @Query("SELECT * FROM image_stacks ORDER BY createdAt DESC")
    fun observeAllStacks(): Flow<List<StackWithDetails>>

    @Transaction
    @Query("SELECT * FROM image_stacks WHERE id = :stackId LIMIT 1")
    suspend fun getStackWithDetails(stackId: String): StackWithDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStack(stack: ImageStackEntity)

    @Update
    suspend fun updateStack(stack: ImageStackEntity)

    @Query("DELETE FROM image_stacks WHERE id = :stackId")
    suspend fun deleteStackById(stackId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImages(images: List<StackImageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTag(tag: TagItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(tags: List<TagItemEntity>)

    @Update
    suspend fun updateTag(tag: TagItemEntity)

    @Update
    suspend fun updateTags(tags: List<TagItemEntity>)

    @Query("DELETE FROM tag_items WHERE id = :tagId")
    suspend fun deleteTagById(tagId: String)

    @Query("SELECT * FROM tag_items WHERE stackId = :stackId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLastPlacedTagInStack(stackId: String): TagItemEntity?

    @Query("SELECT * FROM tag_items WHERE stackId = :stackId ORDER BY createdAt ASC")
    suspend fun getTagsForStackOrdered(stackId: String): List<TagItemEntity>

    @Transaction
    suspend fun insertStackWithImagesAndTags(
        stack: ImageStackEntity,
        images: List<StackImageEntity>,
        tags: List<TagItemEntity> = emptyList()
    ) {
        insertStack(stack)
        if (images.isNotEmpty()) {
            insertImages(images)
        }
        if (tags.isNotEmpty()) {
            insertTags(tags)
        }
    }

    @Transaction
    suspend fun placeTagAndIncrement(tag: TagItemEntity, nextCounterValue: Int) {
        insertTag(tag)
        val details = getStackWithDetails(tag.stackId) ?: return
        updateStack(details.stack.copy(currentCounterValue = nextCounterValue))
    }

    @Transaction
    suspend fun undoLastTagInStack(stackId: String): TagItemEntity? {
        val lastTag = getLastPlacedTagInStack(stackId) ?: return null
        deleteTagById(lastTag.id)
        val details = getStackWithDetails(stackId)
        if (details != null) {
            updateStack(details.stack.copy(currentCounterValue = lastTag.sequenceNumber))
        }
        return lastTag
    }

    @Transaction
    suspend fun deleteTagWithOptionalRenumber(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean
    ) {
        val allTags = getTagsForStackOrdered(stackId)
        val targetIndex = allTags.indexOfFirst { it.id == tagId }
        if (targetIndex == -1) return
        val deletedTag = allTags[targetIndex]
        deleteTagById(tagId)

        if (!renumberSubsequent) return

        val subsequent = allTags.drop(targetIndex + 1)
        if (subsequent.isNotEmpty()) {
            val updatedSubsequent = subsequent.map { tag ->
                val step = max(1, tag.incrementConfigSnapshot.stepValue)
                val newSeq = max(0, tag.sequenceNumber - step)
                val newLabel = if (tag.isCustomLabel) {
                    tag.label
                } else {
                    SequenceFormatter.format(newSeq, tag.incrementConfigSnapshot)
                }
                tag.copy(
                    sequenceNumber = newSeq,
                    label = newLabel
                )
            }
            updateTags(updatedSubsequent)
        }

        val details = getStackWithDetails(stackId) ?: return
        val step = max(1, deletedTag.incrementConfigSnapshot.stepValue)
        val newCounter = max(
            details.stack.incrementConfig.startValue,
            details.stack.currentCounterValue - step
        )
        updateStack(details.stack.copy(currentCounterValue = newCounter))
    }

    @Transaction
    suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) {
        val details = getStackWithDetails(stackId) ?: return
        val updatedStack = details.stack.copy(
            currentDefaultStyle = newStyle,
            retroactiveStylePreference = newPreference ?: details.stack.retroactiveStylePreference
        )
        updateStack(updatedStack)
        if (applyToAllExisting && details.tags.isNotEmpty()) {
            val updatedTags = details.tags.map { it.copy(style = newStyle) }
            updateTags(updatedTags)
        }
    }

    @Transaction
    suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int {
        val details = getStackWithDetails(stackId) ?: return 0
        val updatedStack = details.stack.copy(
            incrementConfig = newConfig,
            currentCounterValue = newCounterValue,
            retroactiveSequencePreference =
                newPreference ?: details.stack.retroactiveSequencePreference
        )
        updateStack(updatedStack)

        if (selectedVariationsToUpdate.isEmpty() || details.tags.isEmpty()) {
            return 0
        }

        val matchingTags = details.tags.filter { tag ->
            !tag.isCustomLabel && SequenceFormatVariation(
                prefix = tag.incrementConfigSnapshot.prefix,
                suffix = tag.incrementConfigSnapshot.suffix,
                strategy = tag.incrementConfigSnapshot.strategy
            ) in selectedVariationsToUpdate
        }

        if (matchingTags.isNotEmpty()) {
            val updatedTags = matchingTags.map { tag ->
                val updatedSnapshot = tag.incrementConfigSnapshot.copy(
                    prefix = newConfig.prefix,
                    suffix = newConfig.suffix,
                    strategy = newConfig.strategy
                )
                val newLabel = SequenceFormatter.format(tag.sequenceNumber, updatedSnapshot)
                tag.copy(
                    label = newLabel,
                    incrementConfigSnapshot = updatedSnapshot
                )
            }
            updateTags(updatedTags)
        }
        return matchingTags.size
    }
}

@Database(
    entities = [
        ImageStackEntity::class,
        StackImageEntity::class,
        TagItemEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class StackDatabase : RoomDatabase() {
    abstract fun stackDao(): StackDao

    companion object {
        @Volatile
        private var instance: StackDatabase? = null

        fun getInstance(context: Context): StackDatabase = instance ?: synchronized(this) {
            val created = Room.databaseBuilder(
                context.applicationContext,
                StackDatabase::class.java,
                "stack_tagger_db"
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
            instance = created
            created
        }
    }
}

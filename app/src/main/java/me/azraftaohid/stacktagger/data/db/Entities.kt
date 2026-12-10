package me.azraftaohid.stacktagger.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagStyle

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
    /** `stacks/<stackId>/<file>.jpg`, relative to `filesDir`. Never an absolute path. */
    val relativePath: String,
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
    indices = [
        Index("imageId"),
        Index(value = ["stackId", "placementOrder"], unique = true)
    ]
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
    val createdAt: Long,
    /** Per-stack `COALESCE(MAX(placementOrder), 0) + 1`, assigned when the tag is placed. */
    val placementOrder: Long
)

/** The style columns of one tag, for [StackDao.updateTagStyle]'s partial-entity update. */
data class TagStyleRow(val id: String, @Embedded(prefix = "tag_style_") val style: TagStyle)

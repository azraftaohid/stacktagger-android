package me.azraftaohid.stacktagger.data.db

import androidx.room.Embedded
import androidx.room.Relation

data class StackWithDetails(
    @Embedded val stack: ImageStackEntity,
    @Relation(parentColumn = "id", entityColumn = "stackId")
    val images: List<StackImageEntity>,
    @Relation(parentColumn = "id", entityColumn = "stackId")
    val tags: List<TagItemEntity>
)

package me.azraftaohid.stacktagger.domain

import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.ImageStack

/** Annotated image and CSV export. [targetImageId] null means every photo in the stack. */
interface StackExporter {
    suspend fun saveToGallery(stack: ImageStack, targetImageId: String?): ExportResult

    suspend fun shareImages(stack: ImageStack, targetImageId: String?): ExportResult

    suspend fun exportCsv(stack: ImageStack): ExportResult
}

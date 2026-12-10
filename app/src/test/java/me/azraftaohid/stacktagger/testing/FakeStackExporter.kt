package me.azraftaohid.stacktagger.testing

import me.azraftaohid.stacktagger.domain.StackExporter
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.ImageStack

/** [StackExporter] for ViewModel tests; returns [result] and records each call. */
class FakeStackExporter : StackExporter {
    var result: ExportResult = ExportResult.SavedToGallery(count = 1)
    val calls = mutableListOf<String>()

    override suspend fun saveToGallery(stack: ImageStack, targetImageId: String?): ExportResult {
        calls += "gallery:$targetImageId"
        return result
    }

    override suspend fun shareImages(stack: ImageStack, targetImageId: String?): ExportResult {
        calls += "share:$targetImageId"
        return result
    }

    override suspend fun exportCsv(stack: ImageStack): ExportResult {
        calls += "csv"
        return result
    }
}

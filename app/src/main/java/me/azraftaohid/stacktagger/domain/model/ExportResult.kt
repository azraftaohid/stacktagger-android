package me.azraftaohid.stacktagger.domain.model

/** Outcome of an export. Messages are fixed English text, never exception messages. */
sealed class ExportResult {
    data class SavedToGallery(val count: Int) : ExportResult()

    /**
     * Files are ready to share. The UI wraps [contentUris] in a chooser intent that grants
     * read permission.
     */
    data class ReadyToShare(
        val contentUris: List<String>,
        val mimeType: String,
        val subject: String,
        val chooserTitle: String
    ) : ExportResult()

    data class Failure(val message: String) : ExportResult()
}

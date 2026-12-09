package me.azraftaohid.stacktagger.domain.model

/** All app-wide settings, stored together so they can be exported as one unit later. */
data class AppSettings(
    /** When true, exported JPEGs carry the internal copy's EXIF. Read at export time. */
    val keepPhotoMetadata: Boolean = false,
    /** Long-edge cap in pixels for future imports; one of [MAX_IMPORT_DIMENSION_OPTIONS]. */
    val maxImportDimension: Int = DEFAULT_MAX_IMPORT_DIMENSION
) {
    companion object {
        const val DEFAULT_MAX_IMPORT_DIMENSION = 3072
        val MAX_IMPORT_DIMENSION_OPTIONS = listOf(2048, DEFAULT_MAX_IMPORT_DIMENSION, 4096)
    }
}

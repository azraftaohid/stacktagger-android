package me.azraftaohid.stacktagger.domain.model

/** One Home row, built by aggregate SQL instead of loading every image and tag. */
data class StackSummary(
    val id: String,
    val name: String,
    val createdAt: Long,
    val imageCount: Int,
    val tagCount: Int,
    /** Resolved local paths of up to [MAX_COVER_IMAGES] images, in display order. */
    val coverImagePaths: List<String>
) {
    companion object {
        const val MAX_COVER_IMAGES = 4
    }
}

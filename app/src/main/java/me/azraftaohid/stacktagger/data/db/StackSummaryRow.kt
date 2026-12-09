package me.azraftaohid.stacktagger.data.db

/** Aggregate Home row; [coverPaths] holds up to 4 relative paths joined by [COVER_SEPARATOR]. */
data class StackSummaryRow(
    val id: String,
    val name: String,
    val createdAt: Long,
    val imageCount: Int,
    val tagCount: Int,
    val coverPaths: String?
) {
    companion object {
        const val COVER_SEPARATOR = "|"
    }
}

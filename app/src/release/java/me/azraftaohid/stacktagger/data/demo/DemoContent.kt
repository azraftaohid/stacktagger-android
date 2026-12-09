package me.azraftaohid.stacktagger.data.demo

import android.content.Context

data class DemoGeneratedImage(
    val id: String,
    val stackId: String,
    val filePath: String,
    val displayOrder: Int,
    val intrinsicWidth: Int,
    val intrinsicHeight: Int,
    val title: String
)

data class DemoTagSeed(val imageIndex: Int, val normalizedX: Float, val normalizedY: Float)

data class DemoStackSeed(
    val defaultName: String,
    val prefix: String,
    val startValue: Int,
    val stepValue: Int,
    val images: List<DemoGeneratedImage>,
    val sampleTagSeeds: List<DemoTagSeed>
)

object DemoContent {
    val isAvailable: Boolean = false

    suspend fun generateDemoStack(context: Context, stackId: String): DemoStackSeed =
        throw UnsupportedOperationException("Demo content is not available in release builds.")

    suspend fun generateSinglePhoto(
        context: Context,
        stackId: String,
        displayOrder: Int
    ): DemoGeneratedImage =
        throw UnsupportedOperationException("Demo content is not available in release builds.")
}

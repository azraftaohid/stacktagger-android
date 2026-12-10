package me.azraftaohid.stacktagger.data.demo

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One rendered sample photo; the caller stores it and owns (recycles) [bitmap]. */
data class DemoPhoto(val bitmap: Bitmap, val title: String)

data class DemoTagSeed(val imageIndex: Int, val normalizedX: Float, val normalizedY: Float)

data class DemoStackSeed(
    val defaultName: String,
    val prefix: String,
    val startValue: Int,
    val stepValue: Int,
    val photos: List<DemoPhoto>,
    val sampleTagSeeds: List<DemoTagSeed>
)

/** Release stub: sample content is debug-only, so the generators always throw. */
class DemoContent(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
    suspend fun generateDemoStack(): DemoStackSeed = withContext(ioDispatcher) {
        throw UnsupportedOperationException("Demo content is not available in release builds.")
    }

    suspend fun generateSinglePhoto(displayOrder: Int): DemoPhoto = withContext(ioDispatcher) {
        throw UnsupportedOperationException(
            "Sample photo $displayOrder is not available in release builds."
        )
    }

    companion object {
        val isAvailable: Boolean = false
    }
}

package me.azraftaohid.stacktagger.data.files

import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UprightMatrixTest {
    private fun blockColor(x: Int, y: Int): Int = Color.rgb(40 + x * 70, 40 + y * 150, 200)

    /** A [COLS] x [ROWS] grid of [BLOCK]-pixel blocks, each block a unique colour. */
    private fun source(): Bitmap {
        val bitmap = Bitmap.createBitmap(COLS * BLOCK, ROWS * BLOCK, Bitmap.Config.ARGB_8888)
        for (px in 0 until bitmap.width) {
            for (py in 0 until bitmap.height) {
                bitmap.setPixel(px, py, blockColor(px / BLOCK, py / BLOCK))
            }
        }
        return bitmap
    }

    /**
     * Applies [orientation] and checks that output block (x, y) shows source block
     * [expectedSource] (x, y).
     */
    private fun assertOrientation(orientation: Int, expectedSource: (Int, Int) -> Pair<Int, Int>) {
        val src = source()
        val swapsAxes = orientation >= ExifInterface.ORIENTATION_TRANSPOSE
        val outCols = if (swapsAxes) ROWS else COLS
        val outRows = if (swapsAxes) COLS else ROWS
        val out = Bitmap.createBitmap(
            src,
            0,
            0,
            src.width,
            src.height,
            uprightMatrix(orientation, src.width, src.height, 4096),
            true
        )
        assertEquals("width for $orientation", outCols * BLOCK, out.width)
        assertEquals("height for $orientation", outRows * BLOCK, out.height)
        for (x in 0 until outCols) {
            for (y in 0 until outRows) {
                val (sx, sy) = expectedSource(x, y)
                assertEquals(
                    "orientation $orientation block ($x, $y) should show source ($sx, $sy)",
                    blockColor(sx, sy),
                    out.getPixel(x * BLOCK + BLOCK / 2, y * BLOCK + BLOCK / 2)
                )
            }
        }
    }

    @Test
    fun `normal keeps every block in place`() =
        assertOrientation(ExifInterface.ORIENTATION_NORMAL) { x, y -> x to y }

    @Test
    fun `flip horizontal mirrors columns`() =
        assertOrientation(ExifInterface.ORIENTATION_FLIP_HORIZONTAL) { x, y -> COLS - 1 - x to y }

    @Test
    fun `rotate 180 mirrors both axes`() =
        assertOrientation(ExifInterface.ORIENTATION_ROTATE_180) { x, y ->
            COLS - 1 - x to ROWS - 1 - y
        }

    @Test
    fun `flip vertical mirrors rows`() =
        assertOrientation(ExifInterface.ORIENTATION_FLIP_VERTICAL) { x, y -> x to ROWS - 1 - y }

    @Test
    fun `transpose swaps axes`() =
        assertOrientation(ExifInterface.ORIENTATION_TRANSPOSE) { x, y -> y to x }

    @Test
    fun `rotate 90 turns clockwise`() =
        assertOrientation(ExifInterface.ORIENTATION_ROTATE_90) { x, y -> y to ROWS - 1 - x }

    @Test
    fun `transverse swaps and mirrors both axes`() =
        assertOrientation(ExifInterface.ORIENTATION_TRANSVERSE) { x, y ->
            COLS - 1 - y to ROWS - 1 - x
        }

    @Test
    fun `rotate 270 turns counter clockwise`() =
        assertOrientation(ExifInterface.ORIENTATION_ROTATE_270) { x, y -> COLS - 1 - y to x }

    private companion object {
        const val COLS = 3
        const val ROWS = 2
        const val BLOCK = 10
    }
}

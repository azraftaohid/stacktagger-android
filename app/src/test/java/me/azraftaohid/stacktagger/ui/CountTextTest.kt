package me.azraftaohid.stacktagger.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CountTextTest {
    @Test
    fun `one takes the singular, every other count the plural`() {
        assertEquals("0 tags", countOf(0, "tag"))
        assertEquals("1 photo", countOf(1, "photo"))
        assertEquals("2 photos", countOf(2, "photo"))
    }
}

package me.azraftaohid.stacktagger.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainContractModelsTest {
    @Test
    fun `app settings defaults strip metadata and cap imports at 3072`() {
        val defaults = AppSettings()
        assertFalse(defaults.keepPhotoMetadata)
        assertEquals(3072, defaults.maxImportDimension)
        assertEquals(listOf(2048, 3072, 4096), AppSettings.MAX_IMPORT_DIMENSION_OPTIONS)
    }

    @Test
    fun `import result reports all failed only when nothing was imported`() {
        assertTrue(ImportResult(imported = 0, failed = 3).allFailed)
        assertFalse(ImportResult(imported = 2, failed = 1).allFailed)
        assertFalse(ImportResult(imported = 0, failed = 0).allFailed)
        assertEquals(3, ImportResult(imported = 2, failed = 1).total)
    }
}

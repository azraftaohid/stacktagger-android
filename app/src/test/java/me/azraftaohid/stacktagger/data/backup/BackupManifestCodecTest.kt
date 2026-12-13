package me.azraftaohid.stacktagger.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupManifestCodecTest {

    // region round trip

    @Test
    fun `round trip keeps every field of a multi-stack backup`() {
        val manifest = fullManifest()

        val restored = roundTrip(manifest)

        assertEquals(manifest, restored)
        assertEquals(IncrementStrategy.entries.toSet(), usedStrategies(restored))
        assertEquals(TagShapeStyle.entries.toSet(), usedShapes(restored))
        assertEquals(RetroactiveStylePreference.entries.toSet(), usedPreferences(restored))
        assertTrue(restored.stacks.flatMap { it.tags }.any { it.isCustomLabel })
        assertTrue(restored.stacks.flatMap { it.tags }.any { !it.isCustomLabel })
    }

    @Test
    fun `round trip keeps an empty backup`() {
        val manifest = manifest(stacks = emptyList())

        assertEquals(manifest, roundTrip(manifest))
    }

    @Test
    fun `round trip is locale independent`() {
        val original = Locale.getDefault()
        try {
            for (tag in listOf("tr-TR", "de-DE")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                val manifest = fullManifest()
                val json = encode(manifest)

                assertFalse("$tag wrote a decimal comma", json.contains("0,25"))
                assertEquals(manifest, decode(json))
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `summary counts stacks photos and tags`() {
        val manifest = fullManifest()

        val summary = manifest.toSummary()

        assertEquals(BackupManifestCodec.CURRENT_FORMAT_VERSION, summary.formatVersion)
        assertEquals(APP_VERSION, summary.appVersion)
        assertEquals(EXPORTED_AT, summary.exportedAtMillis)
        assertEquals(IncrementStrategy.entries.size, summary.stackCount)
        assertEquals(manifest.stacks.sumOf { it.images.size }, summary.photoCount)
        assertEquals(manifest.stacks.sumOf { it.tags.size }, summary.tagCount)
        assertEquals(manifest.settings, summary.settings)
    }

    @Test
    fun `write flushes without closing the caller's zip stream`() {
        val bytes = ByteArrayOutputStream()
        var closed = false
        val tracking = object : FilterOutputStream(bytes) {
            override fun close() {
                closed = true
                super.close()
            }
        }
        val manifest = fullManifest()
        ZipOutputStream(tracking).let { zip ->
            zip.putNextEntry(ZipEntry(BackupManifestCodec.MANIFEST_ENTRY_NAME))
            BackupManifestCodec.write(manifest, zip)
            assertFalse(closed)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("photos/after/manifest.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
            zip.close()
        }

        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            assertEquals(BackupManifestCodec.MANIFEST_ENTRY_NAME, zip.nextEntry?.name)
            assertEquals(manifest, BackupManifestCodec.readAndValidate(zip))
            assertEquals("photos/after/manifest.jpg", zip.nextEntry?.name)
        }
    }

    @Test
    fun `unknown keys are skipped at every level`() {
        val json = encode(fullManifest())
            .replaceFirst("{", "{\"futureTop\":{\"nested\":[1,\"x\",null]},")
            .replace("\"title\":", "\"futureImage\":[true],\"title\":")
            .replace("\"label\":", "\"futureTag\":7.5,\"label\":")
            .replace("\"keepPhotoMetadata\":", "\"futureSetting\":\"x\",\"keepPhotoMetadata\":")

        assertEquals(fullManifest(), decode(json))
    }

    @Test
    fun `missing settings fall back to defaults`() {
        val json = encode(fullManifest()).replace(SETTINGS_JSON, "")

        assertEquals(AppSettings(), decode(json).settings)
    }

    // endregion

    // region format version and JSON shape

    @Test
    fun `corrupt json is rejected`() {
        assertInvalid("{\"formatVersion\":1,")
        assertInvalid("not json")
        assertInvalid("")
        assertInvalid("[]")
        assertInvalid(encode(fullManifest()) + "{}")
    }

    @Test
    fun `missing or non-positive format version is rejected`() {
        val json = encode(fullManifest())

        assertInvalid(json.replace("\"formatVersion\":1,", ""))
        assertInvalid(json.replace("\"formatVersion\":1", "\"formatVersion\":0"))
        assertInvalid(json.replace("\"formatVersion\":1", "\"formatVersion\":\"one\""))
    }

    @Test
    fun `newer format version is rejected with its own message`() {
        val json = encode(fullManifest()).replace("\"formatVersion\":1", "\"formatVersion\":2")

        assertRejected(BackupManifestCodec.MESSAGE_NEWER_VERSION, json)
    }

    @Test
    fun `missing required field is rejected`() {
        assertInvalid(encode(fullManifest()).replace("\"label\":\"bag-01\",", ""))
    }

    @Test
    fun `wrong value type is rejected`() {
        assertInvalid(
            encode(
                fullManifest()
            ).replaceFirst("\"intrinsicWidth\":", "\"intrinsicWidth\":\"w\",\"x\":")
        )
    }

    @Test
    fun `unknown enum names are rejected as unsupported`() {
        val json = encode(fullManifest())
        val unsupported = BackupManifestCodec.MESSAGE_UNSUPPORTED

        assertRejected(unsupported, json.replaceFirst("\"NUMERIC_PADDED_2\"", "\"ROMAN\""))
        assertRejected(unsupported, json.replaceFirst("\"PILL_BADGE\"", "\"STAR\""))
        assertRejected(unsupported, json.replaceFirst("\"ASK_ALWAYS\"", "\"SOMETIMES\""))
        assertRejected(unsupported, json.replaceFirst("\"CIRCLE\"", "\"circle\""))
    }

    // endregion

    // region validation

    @Test
    fun `unsafe archive paths are rejected`() {
        val unsafe = listOf(
            "../evil.jpg",
            "/abs/path.jpg",
            "photos/a/../b.jpg",
            "photos/../evil.jpg",
            "photos/./a.jpg",
            "photos\\a\\b.jpg",
            "photos/a/b.png",
            "photos/a/b/c.jpg",
            "photos/a/.jpg",
            "other/a/b.jpg"
        )
        for (path in unsafe) {
            assertInvalid(withFirstImage { it.copy(archivePath = path) }, path)
        }
    }

    @Test
    fun `duplicate archive path across stacks is rejected`() {
        val manifest = fullManifest()
        val duplicated = manifest.stacks[0].images[0].archivePath
        val second = manifest.stacks[1]
        val stacks = manifest.stacks.toMutableList()
        stacks[1] = second.copy(
            images = listOf(second.images[0].copy(archivePath = duplicated)) + second.images.drop(1)
        )

        assertInvalid(manifest.copy(stacks = stacks))
    }

    @Test
    fun `stack without images is rejected`() {
        val manifest = fullManifest()
        val stacks = listOf(manifest.stacks[0].copy(images = emptyList(), tags = emptyList()))

        assertInvalid(manifest.copy(stacks = stacks))
    }

    @Test
    fun `blank or duplicate ids are rejected`() {
        val manifest = fullManifest()
        val first = manifest.stacks[0]

        assertInvalid(withFirstStack { it.copy(id = " ") })
        val sameIdStack = first.copy(
            images = first.images.map {
                it.copy(id = "${it.id}-b", archivePath = "photos/b/${it.id}.jpg")
            },
            tags = emptyList()
        )
        assertInvalid(manifest.copy(stacks = manifest.stacks + sameIdStack))
        assertEquals(
            manifest.stacks.size + 1,
            roundTrip(
                manifest.copy(
                    stacks =
                        manifest.stacks + sameIdStack.copy(id = "other")
                )
            ).stacks.size
        )
        assertInvalid(withFirstImage { it.copy(id = "") })
        assertInvalid(
            withFirstStack { stack ->
                stack.copy(
                    images = stack.images + stack.images[0].copy(archivePath = "photos/x/y.jpg")
                )
            }
        )
        assertInvalid(
            withFirstStack {
                it.copy(tags = it.tags + it.tags[0].copy(placementOrder = 99))
            }
        )
        assertInvalid(
            withFirstStack {
                it.copy(
                    tags =
                        it.tags + it.tags[0].copy(id = "", placementOrder = 99)
                )
            }
        )
    }

    @Test
    fun `tag pointing at a photo outside its stack is rejected`() {
        val otherStackImage = fullManifest().stacks[1].images[0].id

        assertInvalid(withFirstTag { it.copy(imageId = otherStackImage) })
        assertInvalid(withFirstTag { it.copy(imageId = "missing") })
    }

    @Test
    fun `duplicate placement order in one stack is rejected`() {
        val manifest = withFirstStack { stack ->
            stack.copy(tags = stack.tags + stack.tags[0].copy(id = "tag-extra"))
        }

        assertInvalid(manifest)
    }

    @Test
    fun `same placement order in different stacks is accepted`() {
        val manifest = fullManifest()

        assertEquals(
            manifest.stacks[0].tags[0].placementOrder,
            manifest.stacks[1].tags[0].placementOrder
        )
        assertEquals(manifest, roundTrip(manifest))
    }

    @Test
    fun `non-positive image dimensions are rejected`() {
        assertInvalid(withFirstImage { it.copy(intrinsicWidth = 0) })
        assertInvalid(withFirstImage { it.copy(intrinsicHeight = -1) })
    }

    @Test
    fun `non-finite coordinates are rejected`() {
        val json = encode(withFirstTag { it.copy(normalizedX = 0.375f) })

        assertInvalid(json.replace("\"normalizedX\":0.375", "\"normalizedX\":1e300"))
        assertInvalid(json.replace("\"normalizedX\":0.375", "\"normalizedX\":NaN"))
    }

    // endregion

    // region normalization

    @Test
    fun `out of range coordinates are clamped`() {
        val restored = roundTrip(withFirstTag { it.copy(normalizedX = -0.5f, normalizedY = 1.7f) })

        val tag = restored.stacks[0].tags[0]
        assertEquals(0f, tag.normalizedX)
        assertEquals(1f, tag.normalizedY)
    }

    @Test
    fun `counter is clamped to the floor of its strategy`() {
        val manifest = fullManifest()
        val stacks = manifest.stacks.map { it.copy(currentCounterValue = -5) }

        val restored = roundTrip(manifest.copy(stacks = stacks))

        for (stack in restored.stacks) {
            val expected = when (stack.incrementConfig.strategy) {
                IncrementStrategy.ALPHABETIC_UPPER, IncrementStrategy.ALPHABETIC_LOWER -> 1
                else -> 0
            }
            assertEquals(stack.incrementConfig.strategy.name, expected, stack.currentCounterValue)
        }
    }

    @Test
    fun `step values below one become one`() {
        val restored = roundTrip(
            withFirstStack { stack ->
                stack.copy(
                    incrementConfig = stack.incrementConfig.copy(stepValue = 0),
                    tags = stack.tags.map {
                        it.copy(
                            incrementConfigSnapshot = it.incrementConfigSnapshot.copy(
                                stepValue = -3
                            )
                        )
                    }
                )
            }
        )

        val stack = restored.stacks[0]
        assertEquals(1, stack.incrementConfig.stepValue)
        assertTrue(stack.tags.all { it.incrementConfigSnapshot.stepValue == 1 })
    }

    @Test
    fun `style scale and alpha are clamped`() {
        val restored = roundTrip(
            withFirstStack { stack ->
                stack.copy(
                    currentDefaultStyle = stack.currentDefaultStyle.copy(
                        sizeScale = 0.1f,
                        backgroundAlpha = -1f
                    ),
                    tags = listOf(
                        stack.tags[0].copy(
                            style = stack.tags[0].style.copy(sizeScale = 9f, backgroundAlpha = 3f)
                        )
                    )
                )
            }
        )

        val stack = restored.stacks[0]
        assertEquals(0.6f, stack.currentDefaultStyle.sizeScale)
        assertEquals(0f, stack.currentDefaultStyle.backgroundAlpha)
        assertEquals(2.0f, stack.tags[0].style.sizeScale)
        assertEquals(1f, stack.tags[0].style.backgroundAlpha)
    }

    @Test
    fun `unsupported import dimension falls back to the default`() {
        val manifest = fullManifest().copy(settings = AppSettings(maxImportDimension = 9999))

        assertEquals(
            AppSettings.DEFAULT_MAX_IMPORT_DIMENSION,
            roundTrip(manifest).settings.maxImportDimension
        )
        for (option in AppSettings.MAX_IMPORT_DIMENSION_OPTIONS) {
            val supported = fullManifest().copy(settings = AppSettings(maxImportDimension = option))
            assertEquals(option, roundTrip(supported).settings.maxImportDimension)
        }
    }

    // endregion

    // region helpers

    private fun encode(manifest: BackupManifest): String {
        val output = ByteArrayOutputStream()
        BackupManifestCodec.write(manifest, output)
        return output.toString(Charsets.UTF_8.name())
    }

    private fun decode(json: String): BackupManifest =
        BackupManifestCodec.readAndValidate(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))

    private fun roundTrip(manifest: BackupManifest): BackupManifest = decode(encode(manifest))

    private fun assertInvalid(json: String) =
        assertRejected(BackupManifestCodec.MESSAGE_INVALID, json)

    private fun assertInvalid(manifest: BackupManifest, label: String = "") {
        val error = assertThrows(label, InvalidBackupException::class.java) { roundTrip(manifest) }
        assertEquals(label, BackupManifestCodec.MESSAGE_INVALID, error.userMessage)
    }

    private fun assertRejected(message: String, json: String) {
        val error = assertThrows(json, InvalidBackupException::class.java) { decode(json) }
        assertEquals(message, error.userMessage)
    }

    private fun withFirstStack(
        transform: (BackupStackRecord) -> BackupStackRecord
    ): BackupManifest {
        val manifest = fullManifest()
        return manifest.copy(
            stacks =
                listOf(transform(manifest.stacks[0])) + manifest.stacks.drop(1)
        )
    }

    private fun withFirstImage(transform: (BackupImageRecord) -> BackupImageRecord) =
        withFirstStack { stack ->
            stack.copy(images = listOf(transform(stack.images[0])) + stack.images.drop(1))
        }

    private fun withFirstTag(transform: (BackupTagRecord) -> BackupTagRecord) =
        withFirstStack { stack ->
            stack.copy(tags = listOf(transform(stack.tags[0])) + stack.tags.drop(1))
        }

    // endregion
}

private const val APP_VERSION = "0.1.1-beta.1"
private const val EXPORTED_AT = 1_765_000_000_000L
private const val SETTINGS_JSON =
    "\"settings\":{\"keepPhotoMetadata\":true,\"maxImportDimension\":4096},"

private fun usedStrategies(manifest: BackupManifest) = manifest.stacks.flatMap { stack ->
    listOf(stack.incrementConfig.strategy) +
        stack.tags.map { it.incrementConfigSnapshot.strategy }
}.toSet()

private fun usedShapes(manifest: BackupManifest) = manifest.stacks.flatMap { stack ->
    listOf(stack.currentDefaultStyle.shapeStyle) + stack.tags.map { it.style.shapeStyle }
}.toSet()

private fun usedPreferences(manifest: BackupManifest) = manifest.stacks.flatMap {
    listOf(it.retroactiveStylePreference, it.retroactiveSequencePreference)
}.toSet()

private fun manifest(stacks: List<BackupStackRecord>) = BackupManifest(
    formatVersion = BackupManifestCodec.CURRENT_FORMAT_VERSION,
    appVersion = APP_VERSION,
    exportedAtMillis = EXPORTED_AT,
    settings = AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096),
    stacks = stacks
)

/** One stack per [IncrementStrategy], cycling through every shape and preference. */
private fun fullManifest(): BackupManifest {
    val strategies = IncrementStrategy.entries
    val shapes = TagShapeStyle.entries
    val preferences = RetroactiveStylePreference.entries
    val stacks = strategies.mapIndexed { index, strategy ->
        stackRecord(
            index = index,
            config = IncrementConfig(
                prefix = "p$index-",
                suffix = if (index % 2 == 0) "" else "-s",
                startValue = index + 1,
                stepValue = index + 1,
                strategy = strategy
            ),
            shape = shapes[index % shapes.size],
            stylePreference = preferences[index % preferences.size],
            sequencePreference = preferences[(index + 1) % preferences.size]
        )
    }
    return manifest(stacks)
}

private fun stackRecord(
    index: Int,
    config: IncrementConfig,
    shape: TagShapeStyle,
    stylePreference: RetroactiveStylePreference,
    sequencePreference: RetroactiveStylePreference
): BackupStackRecord {
    val stackId = "stack-$index"
    val images = (0 until 2).map { order ->
        BackupImageRecord(
            id = "$stackId-image-$order",
            archivePath = "photos/$stackId/image_$order.jpg",
            displayOrder = order,
            intrinsicWidth = 1200 + order,
            intrinsicHeight = 900 + index,
            title = "Photo ${order + 1} “ünïcödé”"
        )
    }
    val style = TagStyle(
        sizeScale = 1.25f,
        backgroundColorArgb = 0xFF00AA11L + index,
        backgroundAlpha = 0.25f,
        textColorArgb = 0xFF000000L,
        borderColorArgb = 0x80FFFFFFL,
        shapeStyle = shape
    )
    val numbered = BackupTagRecord(
        id = "$stackId-tag-0",
        imageId = images[0].id,
        label = "bag-01",
        sequenceNumber = 1,
        normalizedX = 0.125f,
        normalizedY = 0.9f,
        style = style,
        incrementConfigSnapshot = IncrementConfig(),
        isCustomLabel = false,
        createdAt = 1_700_000_000_123L,
        placementOrder = 1L
    )
    val custom = numbered.copy(
        id = "$stackId-tag-1",
        imageId = images[1].id,
        label = "Fragile, \"handle\" with care\n= ok",
        sequenceNumber = 2,
        normalizedX = 1f,
        normalizedY = 0f,
        style = style.copy(
            shapeStyle = TagShapeStyle.entries[
                (index + 1) %
                    TagShapeStyle.entries.size
            ]
        ),
        incrementConfigSnapshot = config,
        isCustomLabel = true,
        placementOrder = 2L
    )
    return BackupStackRecord(
        id = stackId,
        name = "Stack $index",
        createdAt = 1_690_000_000_000L + index,
        incrementConfig = config,
        currentDefaultStyle = style,
        currentCounterValue = 3 + index,
        retroactiveStylePreference = stylePreference,
        retroactiveSequencePreference = sequencePreference,
        images = images,
        tags = listOf(numbered, custom)
    )
}

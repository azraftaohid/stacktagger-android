package me.azraftaohid.stacktagger.data.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.MalformedJsonException
import java.io.BufferedWriter
import java.io.EOFException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import kotlin.math.max
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle

/** A backup file that cannot be restored; [userMessage] is a fixed English sentence. */
internal class InvalidBackupException(val userMessage: String, cause: Throwable? = null) :
    Exception(userMessage, cause)

/**
 * Streams [BackupManifest] to and from UTF-8 JSON. Reading also validates the manifest and
 * normalizes out-of-range values, so a returned manifest is always safe to restore.
 */
internal object BackupManifestCodec {
    const val CURRENT_FORMAT_VERSION = 1
    const val MANIFEST_ENTRY_NAME = "manifest.json"

    const val MESSAGE_INVALID = "This file is not a valid StackTagger backup."
    const val MESSAGE_NEWER_VERSION = "This backup was created by a newer version of StackTagger."
    const val MESSAGE_UNSUPPORTED = "This backup contains unsupported settings or tag styles."

    /** Writes [manifest] to [output] and flushes it, leaving [output] open for the caller. */
    fun write(manifest: BackupManifest, output: OutputStream) {
        val writer = JsonWriter(BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8)))
        ManifestJsonWriter(writer).writeManifest(manifest)
        writer.flush()
    }

    /**
     * Reads one manifest from [input] without closing it.
     *
     * @throws InvalidBackupException when the JSON is malformed, truncated, of an unsupported
     *   format version, or breaks a validation rule.
     * @throws java.io.IOException when [input] itself fails to read.
     */
    fun readAndValidate(input: InputStream): BackupManifest {
        val reader = JsonReader(InputStreamReader(input, Charsets.UTF_8))
        val parsed = try {
            ManifestJsonReader(reader).readDocument()
        } catch (e: MalformedJsonException) {
            invalid(e)
        } catch (e: EOFException) {
            invalid(e)
        } catch (e: IllegalStateException) {
            invalid(e)
        } catch (e: NumberFormatException) {
            invalid(e)
        }
        return ManifestValidator().validate(parsed)
    }

    /** Wrong JSON tokens, bad numbers and truncation all mean the same thing to the user. */
    private fun invalid(cause: Exception): Nothing =
        throw InvalidBackupException(MESSAGE_INVALID, cause)
}

private const val KEY_FORMAT_VERSION = "formatVersion"
private const val KEY_APP_VERSION = "appVersion"
private const val KEY_EXPORTED_AT = "exportedAtMillis"
private const val KEY_SETTINGS = "settings"
private const val KEY_STACKS = "stacks"
private const val KEY_KEEP_METADATA = "keepPhotoMetadata"
private const val KEY_MAX_IMPORT_DIMENSION = "maxImportDimension"
private const val KEY_ID = "id"
private const val KEY_NAME = "name"
private const val KEY_CREATED_AT = "createdAt"
private const val KEY_INCREMENT_CONFIG = "incrementConfig"
private const val KEY_DEFAULT_STYLE = "currentDefaultStyle"
private const val KEY_COUNTER = "currentCounterValue"
private const val KEY_RETRO_STYLE = "retroactiveStylePreference"
private const val KEY_RETRO_SEQUENCE = "retroactiveSequencePreference"
private const val KEY_IMAGES = "images"
private const val KEY_TAGS = "tags"
private const val KEY_ARCHIVE_PATH = "archivePath"
private const val KEY_DISPLAY_ORDER = "displayOrder"
private const val KEY_WIDTH = "intrinsicWidth"
private const val KEY_HEIGHT = "intrinsicHeight"
private const val KEY_TITLE = "title"
private const val KEY_IMAGE_ID = "imageId"
private const val KEY_LABEL = "label"
private const val KEY_SEQUENCE_NUMBER = "sequenceNumber"
private const val KEY_X = "normalizedX"
private const val KEY_Y = "normalizedY"
private const val KEY_STYLE = "style"
private const val KEY_SNAPSHOT = "incrementConfigSnapshot"
private const val KEY_IS_CUSTOM = "isCustomLabel"
private const val KEY_PLACEMENT_ORDER = "placementOrder"
private const val KEY_PREFIX = "prefix"
private const val KEY_SUFFIX = "suffix"
private const val KEY_START_VALUE = "startValue"
private const val KEY_STEP_VALUE = "stepValue"
private const val KEY_STRATEGY = "strategy"
private const val KEY_SIZE_SCALE = "sizeScale"
private const val KEY_BACKGROUND_COLOR = "backgroundColorArgb"
private const val KEY_BACKGROUND_ALPHA = "backgroundAlpha"
private const val KEY_TEXT_COLOR = "textColorArgb"
private const val KEY_BORDER_COLOR = "borderColorArgb"
private const val KEY_SHAPE = "shapeStyle"

private const val MIN_FORMAT_VERSION = 1
private const val MIN_STEP_VALUE = 1
private const val MIN_NORMALIZED_COORDINATE = 0f
private const val MAX_NORMALIZED_COORDINATE = 1f

/** Bounds of `TagMetricsCalculator`, which clamps the scale the same way when rendering. */
private const val MIN_SIZE_SCALE = 0.6f
private const val MAX_SIZE_SCALE = 2.0f
private const val MIN_ALPHA = 0f
private const val MAX_ALPHA = 1f

private val ARCHIVE_PATH_PATTERN = Regex("^photos/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\\.jpg$")
private val DOT_SEGMENTS = setOf(".", "..")

private class ManifestJsonWriter(private val writer: JsonWriter) {
    fun writeManifest(manifest: BackupManifest) {
        writer.beginObject()
        writer.name(KEY_FORMAT_VERSION).value(manifest.formatVersion)
        writer.name(KEY_APP_VERSION).value(manifest.appVersion)
        writer.name(KEY_EXPORTED_AT).value(manifest.exportedAtMillis)
        writer.name(KEY_SETTINGS).beginObject()
        writer.name(KEY_KEEP_METADATA).value(manifest.settings.keepPhotoMetadata)
        writer.name(KEY_MAX_IMPORT_DIMENSION).value(manifest.settings.maxImportDimension)
        writer.endObject()
        writer.name(KEY_STACKS).beginArray()
        manifest.stacks.forEach(::writeStack)
        writer.endArray()
        writer.endObject()
    }

    private fun writeStack(stack: BackupStackRecord) {
        writer.beginObject()
        writer.name(KEY_ID).value(stack.id)
        writer.name(KEY_NAME).value(stack.name)
        writer.name(KEY_CREATED_AT).value(stack.createdAt)
        writer.name(KEY_INCREMENT_CONFIG)
        writeIncrementConfig(stack.incrementConfig)
        writer.name(KEY_DEFAULT_STYLE)
        writeStyle(stack.currentDefaultStyle)
        writer.name(KEY_COUNTER).value(stack.currentCounterValue)
        writer.name(KEY_RETRO_STYLE).value(stack.retroactiveStylePreference.name)
        writer.name(KEY_RETRO_SEQUENCE).value(stack.retroactiveSequencePreference.name)
        writer.name(KEY_IMAGES).beginArray()
        stack.images.forEach(::writeImage)
        writer.endArray()
        writer.name(KEY_TAGS).beginArray()
        stack.tags.forEach(::writeTag)
        writer.endArray()
        writer.endObject()
    }

    private fun writeImage(image: BackupImageRecord) {
        writer.beginObject()
        writer.name(KEY_ID).value(image.id)
        writer.name(KEY_ARCHIVE_PATH).value(image.archivePath)
        writer.name(KEY_DISPLAY_ORDER).value(image.displayOrder)
        writer.name(KEY_WIDTH).value(image.intrinsicWidth)
        writer.name(KEY_HEIGHT).value(image.intrinsicHeight)
        writer.name(KEY_TITLE).value(image.title)
        writer.endObject()
    }

    private fun writeTag(tag: BackupTagRecord) {
        writer.beginObject()
        writer.name(KEY_ID).value(tag.id)
        writer.name(KEY_IMAGE_ID).value(tag.imageId)
        writer.name(KEY_LABEL).value(tag.label)
        writer.name(KEY_SEQUENCE_NUMBER).value(tag.sequenceNumber)
        writer.name(KEY_X).value(tag.normalizedX)
        writer.name(KEY_Y).value(tag.normalizedY)
        writer.name(KEY_STYLE)
        writeStyle(tag.style)
        writer.name(KEY_SNAPSHOT)
        writeIncrementConfig(tag.incrementConfigSnapshot)
        writer.name(KEY_IS_CUSTOM).value(tag.isCustomLabel)
        writer.name(KEY_CREATED_AT).value(tag.createdAt)
        writer.name(KEY_PLACEMENT_ORDER).value(tag.placementOrder)
        writer.endObject()
    }

    private fun writeIncrementConfig(config: IncrementConfig) {
        writer.beginObject()
        writer.name(KEY_PREFIX).value(config.prefix)
        writer.name(KEY_SUFFIX).value(config.suffix)
        writer.name(KEY_START_VALUE).value(config.startValue)
        writer.name(KEY_STEP_VALUE).value(config.stepValue)
        writer.name(KEY_STRATEGY).value(config.strategy.name)
        writer.endObject()
    }

    private fun writeStyle(style: TagStyle) {
        writer.beginObject()
        writer.name(KEY_SIZE_SCALE).value(style.sizeScale)
        writer.name(KEY_BACKGROUND_COLOR).value(style.backgroundColorArgb)
        writer.name(KEY_BACKGROUND_ALPHA).value(style.backgroundAlpha)
        writer.name(KEY_TEXT_COLOR).value(style.textColorArgb)
        writer.name(KEY_BORDER_COLOR).value(style.borderColorArgb)
        writer.name(KEY_SHAPE).value(style.shapeStyle.name)
        writer.endObject()
    }
}

/**
 * Parses the JSON shape only: required fields and enum names. Unknown keys are skipped.
 * Cross-record rules live in [ManifestValidator].
 */
private class ManifestJsonReader(private val reader: JsonReader) {
    fun readDocument(): BackupManifest {
        var formatVersion: Int? = null
        var appVersion: String? = null
        var exportedAt: Long? = null
        var settings = AppSettings()
        var stacks: List<BackupStackRecord>? = null
        readFields(
            mapOf(
                KEY_FORMAT_VERSION to { formatVersion = readFormatVersion() },
                KEY_APP_VERSION to { appVersion = reader.nextString() },
                KEY_EXPORTED_AT to { exportedAt = reader.nextLong() },
                KEY_SETTINGS to { settings = readSettings() },
                KEY_STACKS to { stacks = readArray(::readStack) }
            )
        )
        ensureValid(reader.peek() == JsonToken.END_DOCUMENT)
        return BackupManifest(
            formatVersion = required(formatVersion),
            appVersion = required(appVersion),
            exportedAtMillis = required(exportedAt),
            settings = settings,
            stacks = required(stacks)
        )
    }

    private fun readFormatVersion(): Int {
        val version = reader.nextInt()
        ensure(version <= BackupManifestCodec.CURRENT_FORMAT_VERSION) {
            BackupManifestCodec.MESSAGE_NEWER_VERSION
        }
        ensureValid(version >= MIN_FORMAT_VERSION)
        return version
    }

    private fun readSettings(): AppSettings {
        var settings = AppSettings()
        readFields(
            mapOf(
                KEY_KEEP_METADATA to {
                    settings = settings.copy(keepPhotoMetadata = reader.nextBoolean())
                },
                KEY_MAX_IMPORT_DIMENSION to {
                    settings = settings.copy(maxImportDimension = reader.nextInt())
                }
            )
        )
        return settings
    }

    private fun readStack(): BackupStackRecord {
        var id: String? = null
        var name: String? = null
        var createdAt: Long? = null
        var config: IncrementConfig? = null
        var style: TagStyle? = null
        var counter: Int? = null
        var retroStyle: RetroactiveStylePreference? = null
        var retroSequence: RetroactiveStylePreference? = null
        var images: List<BackupImageRecord>? = null
        var tags: List<BackupTagRecord>? = null
        readFields(
            mapOf(
                KEY_ID to { id = reader.nextString() },
                KEY_NAME to { name = reader.nextString() },
                KEY_CREATED_AT to { createdAt = reader.nextLong() },
                KEY_INCREMENT_CONFIG to { config = readIncrementConfig() },
                KEY_DEFAULT_STYLE to { style = readStyle() },
                KEY_COUNTER to { counter = reader.nextInt() },
                KEY_RETRO_STYLE to { retroStyle = readEnum<RetroactiveStylePreference>() },
                KEY_RETRO_SEQUENCE to { retroSequence = readEnum<RetroactiveStylePreference>() },
                KEY_IMAGES to { images = readArray(::readImage) },
                KEY_TAGS to { tags = readArray(::readTag) }
            )
        )
        return BackupStackRecord(
            id = required(id),
            name = required(name),
            createdAt = required(createdAt),
            incrementConfig = required(config),
            currentDefaultStyle = required(style),
            currentCounterValue = required(counter),
            retroactiveStylePreference = required(retroStyle),
            retroactiveSequencePreference = required(retroSequence),
            images = required(images),
            tags = required(tags)
        )
    }

    private fun readImage(): BackupImageRecord {
        var id: String? = null
        var archivePath: String? = null
        var displayOrder: Int? = null
        var width: Int? = null
        var height: Int? = null
        var title: String? = null
        readFields(
            mapOf(
                KEY_ID to { id = reader.nextString() },
                KEY_ARCHIVE_PATH to { archivePath = reader.nextString() },
                KEY_DISPLAY_ORDER to { displayOrder = reader.nextInt() },
                KEY_WIDTH to { width = reader.nextInt() },
                KEY_HEIGHT to { height = reader.nextInt() },
                KEY_TITLE to { title = reader.nextString() }
            )
        )
        return BackupImageRecord(
            id = required(id),
            archivePath = required(archivePath),
            displayOrder = required(displayOrder),
            intrinsicWidth = required(width),
            intrinsicHeight = required(height),
            title = required(title)
        )
    }

    private fun readTag(): BackupTagRecord {
        var id: String? = null
        var imageId: String? = null
        var label: String? = null
        var sequenceNumber: Int? = null
        var x: Float? = null
        var y: Float? = null
        var style: TagStyle? = null
        var snapshot: IncrementConfig? = null
        var isCustom: Boolean? = null
        var createdAt: Long? = null
        var placementOrder: Long? = null
        readFields(
            mapOf(
                KEY_ID to { id = reader.nextString() },
                KEY_IMAGE_ID to { imageId = reader.nextString() },
                KEY_LABEL to { label = reader.nextString() },
                KEY_SEQUENCE_NUMBER to { sequenceNumber = reader.nextInt() },
                KEY_X to { x = readFloat() },
                KEY_Y to { y = readFloat() },
                KEY_STYLE to { style = readStyle() },
                KEY_SNAPSHOT to { snapshot = readIncrementConfig() },
                KEY_IS_CUSTOM to { isCustom = reader.nextBoolean() },
                KEY_CREATED_AT to { createdAt = reader.nextLong() },
                KEY_PLACEMENT_ORDER to { placementOrder = reader.nextLong() }
            )
        )
        return BackupTagRecord(
            id = required(id),
            imageId = required(imageId),
            label = required(label),
            sequenceNumber = required(sequenceNumber),
            normalizedX = required(x),
            normalizedY = required(y),
            style = required(style),
            incrementConfigSnapshot = required(snapshot),
            isCustomLabel = required(isCustom),
            createdAt = required(createdAt),
            placementOrder = required(placementOrder)
        )
    }

    private fun readIncrementConfig(): IncrementConfig {
        var prefix: String? = null
        var suffix: String? = null
        var startValue: Int? = null
        var stepValue: Int? = null
        var strategy: IncrementStrategy? = null
        readFields(
            mapOf(
                KEY_PREFIX to { prefix = reader.nextString() },
                KEY_SUFFIX to { suffix = reader.nextString() },
                KEY_START_VALUE to { startValue = reader.nextInt() },
                KEY_STEP_VALUE to { stepValue = reader.nextInt() },
                KEY_STRATEGY to { strategy = readEnum<IncrementStrategy>() }
            )
        )
        return IncrementConfig(
            prefix = required(prefix),
            suffix = required(suffix),
            startValue = required(startValue),
            stepValue = required(stepValue),
            strategy = required(strategy)
        )
    }

    private fun readStyle(): TagStyle {
        var sizeScale: Float? = null
        var backgroundColor: Long? = null
        var backgroundAlpha: Float? = null
        var textColor: Long? = null
        var borderColor: Long? = null
        var shape: TagShapeStyle? = null
        readFields(
            mapOf(
                KEY_SIZE_SCALE to { sizeScale = readFloat() },
                KEY_BACKGROUND_COLOR to { backgroundColor = reader.nextLong() },
                KEY_BACKGROUND_ALPHA to { backgroundAlpha = readFloat() },
                KEY_TEXT_COLOR to { textColor = reader.nextLong() },
                KEY_BORDER_COLOR to { borderColor = reader.nextLong() },
                KEY_SHAPE to { shape = readEnum<TagShapeStyle>() }
            )
        )
        return TagStyle(
            sizeScale = required(sizeScale),
            backgroundColorArgb = required(backgroundColor),
            backgroundAlpha = required(backgroundAlpha),
            textColorArgb = required(textColor),
            borderColorArgb = required(borderColor),
            shapeStyle = required(shape)
        )
    }

    /** Reads one object, running the handler of each known key and skipping unknown keys. */
    private fun readFields(handlers: Map<String, () -> Unit>) {
        reader.beginObject()
        while (reader.hasNext()) {
            val handler = handlers[reader.nextName()]
            if (handler == null) reader.skipValue() else handler()
        }
        reader.endObject()
    }

    private fun <T> readArray(readItem: () -> T): List<T> {
        val items = mutableListOf<T>()
        reader.beginArray()
        while (reader.hasNext()) {
            items += readItem()
        }
        reader.endArray()
        return items
    }

    private fun readFloat(): Float = reader.nextDouble().toFloat()

    private inline fun <reified T : Enum<T>> readEnum(): T {
        val name = reader.nextString()
        return enumValues<T>().firstOrNull { it.name == name }
            ?: throw InvalidBackupException(BackupManifestCodec.MESSAGE_UNSUPPORTED)
    }

    private fun <T : Any> required(value: T?): T =
        value ?: throw InvalidBackupException(BackupManifestCodec.MESSAGE_INVALID)
}

/**
 * Cross-record rules: unique IDs and archive paths, tags that point at their own stack's photos,
 * unique placement order per stack. Normalizes numbers that are merely out of range.
 */
private class ManifestValidator {
    private val stackIds = HashSet<String>()
    private val imageIds = HashSet<String>()
    private val tagIds = HashSet<String>()
    private val archivePaths = HashSet<String>()

    fun validate(manifest: BackupManifest): BackupManifest = manifest.copy(
        settings = normalizeSettings(manifest.settings),
        stacks = manifest.stacks.map(::validateStack)
    )

    private fun normalizeSettings(settings: AppSettings): AppSettings {
        val dimension = settings.maxImportDimension
        return if (dimension in AppSettings.MAX_IMPORT_DIMENSION_OPTIONS) {
            settings
        } else {
            settings.copy(maxImportDimension = AppSettings.DEFAULT_MAX_IMPORT_DIMENSION)
        }
    }

    private fun validateStack(stack: BackupStackRecord): BackupStackRecord {
        ensureValid(stack.id.isNotBlank() && stackIds.add(stack.id))
        ensureValid(stack.images.isNotEmpty())
        stack.images.forEach(::validateImage)
        val stackImageIds = stack.images.mapTo(HashSet()) { it.id }
        val placementOrders = HashSet<Long>()
        val tags = stack.tags.map { tag ->
            ensureValid(tag.id.isNotBlank() && tagIds.add(tag.id))
            ensureValid(tag.imageId in stackImageIds)
            ensureValid(placementOrders.add(tag.placementOrder))
            tag.copy(
                normalizedX = clampFinite(
                    tag.normalizedX,
                    MIN_NORMALIZED_COORDINATE,
                    MAX_NORMALIZED_COORDINATE
                ),
                normalizedY = clampFinite(
                    tag.normalizedY,
                    MIN_NORMALIZED_COORDINATE,
                    MAX_NORMALIZED_COORDINATE
                ),
                style = normalizeStyle(tag.style),
                incrementConfigSnapshot = normalizeConfig(tag.incrementConfigSnapshot)
            )
        }
        val config = normalizeConfig(stack.incrementConfig)
        return stack.copy(
            incrementConfig = config,
            currentDefaultStyle = normalizeStyle(stack.currentDefaultStyle),
            currentCounterValue = SequenceFormatter.clampCounter(
                stack.currentCounterValue,
                config.strategy
            ),
            tags = tags
        )
    }

    private fun validateImage(image: BackupImageRecord) {
        ensureValid(image.id.isNotBlank() && imageIds.add(image.id))
        ensureValid(image.intrinsicWidth > 0 && image.intrinsicHeight > 0)
        ensureValid(isSafeArchivePath(image.archivePath) && archivePaths.add(image.archivePath))
    }

    private fun isSafeArchivePath(path: String): Boolean =
        ARCHIVE_PATH_PATTERN.matches(path) && path.split('/').none { it in DOT_SEGMENTS }

    private fun normalizeConfig(config: IncrementConfig): IncrementConfig = config.copy(
        startValue = SequenceFormatter.clampCounter(config.startValue, config.strategy),
        stepValue = max(MIN_STEP_VALUE, config.stepValue)
    )

    private fun normalizeStyle(style: TagStyle): TagStyle = style.copy(
        sizeScale = clampFinite(style.sizeScale, MIN_SIZE_SCALE, MAX_SIZE_SCALE),
        backgroundAlpha = clampFinite(style.backgroundAlpha, MIN_ALPHA, MAX_ALPHA)
    )

    private fun clampFinite(value: Float, min: Float, max: Float): Float {
        ensureValid(value.isFinite())
        return value.coerceIn(min, max)
    }
}

private fun ensureValid(condition: Boolean) {
    ensure(condition) { BackupManifestCodec.MESSAGE_INVALID }
}

private inline fun ensure(condition: Boolean, message: () -> String) {
    if (!condition) throw InvalidBackupException(message())
}

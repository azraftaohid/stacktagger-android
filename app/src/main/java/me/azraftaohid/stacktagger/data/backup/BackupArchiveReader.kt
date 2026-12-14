package me.azraftaohid.stacktagger.data.backup

import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

/** Most entries one archive may hold. */
internal const val MAX_ARCHIVE_ENTRIES = 10_000

/** Most uncompressed bytes of `manifest.json`. */
internal const val MAX_MANIFEST_BYTES = 16L * 1024 * 1024

/** Most uncompressed bytes of any other entry, a photo included. */
internal const val MAX_PHOTO_BYTES = 50L * 1024 * 1024

/** Most uncompressed bytes read from all entries of one archive together. */
internal const val MAX_TOTAL_EXTRACT_BYTES = 2L * 1024 * 1024 * 1024

private const val MAX_ENTRY_NAME_LENGTH = 512
private const val READ_BUFFER_BYTES = 64 * 1024
private const val BYTE_MASK = 0xFF

/** Fixed English messages for archives that cannot be restored, safe to show to the user. */
internal object BackupArchiveMessages {
    const val TOO_LARGE = "This backup is too large to restore."
    const val INCOMPLETE = "This backup is incomplete: some photos are missing."
    const val NOT_ENOUGH_SPACE = "There is not enough free storage to restore this backup."
    const val DAMAGED_PHOTO = "This backup contains a damaged or unsupported photo."
}

/**
 * Reads a backup archive entry by entry. It refuses unsafe entry names (Zip Slip), duplicate
 * names, more than [MAX_ARCHIVE_ENTRIES] entries, and entries that inflate past their limit or
 * past [MAX_TOTAL_EXTRACT_BYTES] in all (zip bombs), by throwing [InvalidBackupException].
 * Byte counts are of the bytes actually inflated, never of the sizes an entry header claims.
 * [job], when given, is checked before each entry and while skipping one.
 */
internal class BackupArchiveReader(input: InputStream, private val job: Job?) {
    private val zip = ZipInputStream(input.buffered())
    private val names = HashSet<String>()
    private var currentName: String? = null

    /** Uncompressed bytes read so far from every entry. */
    var totalBytes = 0L
        private set

    /** Moves to the next entry and returns its validated name, or null at the end. */
    fun nextEntryName(): String? {
        job?.ensureActive()
        val name = zip.nextEntry?.name
        if (name != null) {
            ensureArchive(names.size < MAX_ARCHIVE_ENTRIES, BackupArchiveMessages.TOO_LARGE)
            ensureArchive(
                isSafeEntryName(name) && names.add(name),
                BackupManifestCodec.MESSAGE_INVALID
            )
        }
        currentName = name
        return name
    }

    /**
     * The current entry's bytes. Reading fails once the entry passes [limit] or the archive
     * passes [MAX_TOTAL_EXTRACT_BYTES]; closing the stream leaves the archive open.
     */
    fun entryStream(limit: Long): EntryStream = EntryStream(limit)

    /** Reads the rest of the current entry within its limit and returns its full size. */
    fun skipEntry(): Long {
        val limit = if (currentName == BackupManifestCodec.MANIFEST_ENTRY_NAME) {
            MAX_MANIFEST_BYTES
        } else {
            MAX_PHOTO_BYTES
        }
        return entryStream(limit).drain()
    }

    inner class EntryStream(private val limit: Long) : InputStream() {
        /** Bytes of the current entry read through this stream. */
        var bytesRead = 0L
            private set

        override fun read(): Int {
            val single = ByteArray(1)
            return if (read(single, 0, 1) < 0) -1 else single[0].toInt() and BYTE_MASK
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = zip.read(b, off, len)
            if (count > 0) {
                bytesRead += count
                totalBytes += count
                ensureArchive(
                    bytesRead <= limit && totalBytes <= MAX_TOTAL_EXTRACT_BYTES,
                    BackupArchiveMessages.TOO_LARGE
                )
            }
            return count
        }

        /** Leaves the archive open for its next entry. */
        override fun close() = Unit

        /** Reads to the end of the entry; returns [bytesRead]. */
        fun drain(): Long {
            val buffer = ByteArray(READ_BUFFER_BYTES)
            while (read(buffer) >= 0) {
                job?.ensureActive()
            }
            return bytesRead
        }
    }
}

/** A validated manifest whose photos are all present, and their uncompressed size in total. */
internal class ScannedArchive(val manifest: BackupManifest, val photoBytes: Long)

/**
 * Pass 1 over an archive: validates every entry name and limit, reads `manifest.json` in any
 * position, and checks that every photo the manifest names is present.
 *
 * @throws InvalidBackupException when the archive breaks any rule.
 * @throws java.io.IOException when [input] fails to read or is not a well-formed ZIP.
 */
internal fun scanBackupArchive(input: InputStream, job: Job?): ScannedArchive {
    val reader = BackupArchiveReader(input, job)
    var manifest: BackupManifest? = null
    val sizes = HashMap<String, Long>()
    var name = reader.nextEntryName()
    while (name != null) {
        sizes[name] = if (name == BackupManifestCodec.MANIFEST_ENTRY_NAME) {
            val stream = reader.entryStream(MAX_MANIFEST_BYTES)
            manifest = BackupManifestCodec.readAndValidate(stream)
            stream.drain()
        } else {
            reader.skipEntry()
        }
        name = reader.nextEntryName()
    }
    val found = manifest ?: throw InvalidBackupException(BackupManifestCodec.MESSAGE_INVALID)
    val photoPaths = found.stacks.flatMap { stack -> stack.images.map { it.archivePath } }
    ensureArchive(photoPaths.all { it in sizes }, BackupArchiveMessages.INCOMPLETE)
    return ScannedArchive(found, photoPaths.sumOf { sizes.getValue(it) })
}

/**
 * True for a relative entry name that cannot escape the extraction root: no leading `/`, no
 * `\`, no control characters, and no `.` or `..` segment.
 */
internal fun isSafeEntryName(name: String): Boolean = name.isNotEmpty() &&
    name.length <= MAX_ENTRY_NAME_LENGTH &&
    !name.startsWith('/') &&
    '\\' !in name &&
    name.none { it.isISOControl() } &&
    name.split('/').none { it == "." || it == ".." }

private fun ensureArchive(condition: Boolean, message: String) {
    if (!condition) throw InvalidBackupException(message)
}

package ai.antigem.data.engineering.project

/**
 * Pure zip-safety gate for staged source imports (spec §5.3.1, §15, §50.2, AUD-005's companion hardening): path
 * traversal, absolute paths, NUL/backslash tricks, symlink entries, decompression bombs, entry-count and size caps —
 * all rejected **before** a single entry is extracted, and every rejection names the offending entry.
 */
object ArchiveSafetyValidator {

    /** Conservative defaults for phone-hosted workspaces; callers may tighten per project. */
    data class Limits(
        val maxTotalBytes: Long = 2L * 1024 * 1024 * 1024,
        val maxEntries: Int = 20_000,
        /** uncompressed/compressed ratio cap; zip entries under [minCompressedBytes] are exempt (tiny files ratio noisily). */
        val maxBombRatio: Double = 100.0,
        val minCompressedBytes: Long = 512,
        val maxFileBytes: Long = 512L * 1024 * 1024
    )

    /** The neutralized per-entry facts the validator needs (zip and tar alike). */
    data class Entry(
        val name: String,
        val isDirectory: Boolean,
        val uncompressedSize: Long,
        val compressedSize: Long,
        /** Unix mode bits when the format carries them (zip external attributes >> 16); 0 when unknown. */
        val unixMode: Int = 0
    )

    sealed class Verdict {
        object Ok : Verdict()
        data class Unsafe(val why: String, val entry: String) : Verdict()
    }

    private const val S_IFMT = 0xF000
    private const val S_IFLNK = 0xA000

    fun validate(entries: List<Entry>, limits: Limits = Limits()): Verdict {
        if (entries.size > limits.maxEntries) return Verdict.Unsafe("too many entries (${entries.size} > ${limits.maxEntries})", "(archive)")
        var total = 0L
        entries.forEach { e ->
            val why = whyUnsafe(e, limits)
            if (why != null) return Verdict.Unsafe(why, e.name)
            if (!e.isDirectory) {
                total += e.uncompressedSize
                if (total > limits.maxTotalBytes) return Verdict.Unsafe("archive expands past the total-size cap", e.name)
            }
        }
        return Verdict.Ok
    }

    private fun whyUnsafe(e: Entry, limits: Limits): String? {
        val n = e.name
        if (n.isEmpty()) return "empty entry name"
        if ('\u0000' in n) return "NUL byte in entry name"
        if (n.startsWith("/") || n.startsWith("\\") || ":" in n.take(2)) return "absolute path"
        if (e.unixMode != 0 && (e.unixMode and S_IFMT) == S_IFLNK) return "symlink entry"
        var segments = n.split('/', '\\')
        if (n.endsWith('/') || n.endsWith('\\')) segments = segments.dropLast(1) // directory marker
        if (segments.any { it == ".." }) return "path traversal (..)"
        if (segments.any { it == "." }) return "dot path segment"
        if (segments.any { it.isEmpty() }) return "empty path segment"
        if (e.isDirectory) return null
        if (e.uncompressedSize > limits.maxFileBytes) return "file past the per-file cap"
        if (e.compressedSize > limits.minCompressedBytes &&
            e.uncompressedSize > 0 &&
            e.uncompressedSize.toDouble() / e.compressedSize.toDouble() > limits.maxBombRatio
        ) return "decompression-bomb ratio"
        return null
    }

    /**
     * Collects neutralized [Entry] facts from a [java.util.zip.ZipFile] without extracting anything.
     *
     * `unixMode` is 0 (unknown) here: the JDK `ZipEntry` API does not expose the zip external attributes, so the JDK
     * zip path cannot see symlink entries through this collector — sources that can supply mode bits (tar, custom
     * parsers) pass them through. Compensation for the JDK zip path: extraction always writes **regular** files
     * through an output stream (a hostile "symlink entry" merely becomes a regular file with target text), and the
     * importer enforces a canonical-path containment check on every entry it writes.
     */
    fun zipEntries(zip: java.util.zip.ZipFile): List<Entry> =
        zip.entries().asSequence().map { ze ->
            Entry(
                name = ze.name,
                isDirectory = ze.isDirectory,
                uncompressedSize = ze.size,
                compressedSize = ze.compressedSize,
                unixMode = 0
            )
        }.toList()
}

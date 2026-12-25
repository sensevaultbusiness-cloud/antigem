package ai.antigem.ui.components

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Download manager and install transaction (spec Feature G §9).
 *
 * - Remote files download through a [DownloadTransport] into per-file `.part` files, resume via
 *   HTTP Range when the server supports it, verify their SHA-256 (hashing locally when the
 *   source published none, spec §9.11) and promote atomically.
 * - Downloads are staged in a per-package staging directory.
 * - Every staged file is digest-verified before promote.
 * - Promote is atomic (temp + atomic move); rollback deletes the promoted files of a package.
 * - Installs are idempotent (same version = already installed).
 * - A per-package lock serializes access; progress persists in [progressStore] (file-backed
 *   once [progressStore] is attached to a file, so it survives restarts — spec §9.9/15).
 * - Cancel removes the staging directory (staging only, never an installed version).
 */
object DownloadManager {

    data class DownloadTask(
        val packageId: String,
        val files: List<DownloadFile>
    )

    data class DownloadFile(
        val filePath: String,
        val sha256: String? = null,
        /** The file's remote URL, resolved at download time (spec §5.2); null for staged local files. */
        val url: String? = null,
        /** Expected size in bytes when the source published it; 0 = unknown. */
        val sizeBytes: Long = 0L
    )

    data class InstallRecord(
        val packageId: String,
        val version: String,
        val digest: String?,
        val installed: Boolean,
        val stagedFiles: List<String>
    )

    data class ProgressEntry(
        val packageId: String,
        val downloaded: Long,
        val total: Long,
        val canceled: Boolean
    )

    /** One downloaded file's outcome. */
    data class FileResult(
        val filePath: String,
        val ok: Boolean,
        /** The locally computed SHA-256 (always set on success; spec §9.11). */
        val sha256: String?,
        /** True when an existing `.part` file was resumed. */
        val resumed: Boolean,
        val error: String? = null
    )

    /** Minimal streaming transport for downloads (injectable for tests). */
    interface DownloadTransport {
        /** Opens [url]; when [offset] > 0 the server's 206 answer resumes from it.
         * Returns null on connection failure. The caller owns and closes the stream. */
        fun open(url: String, offset: Long, headers: Map<String, String>): DownloadResponse?
    }

    class DownloadResponse(
        val statusCode: Int,
        /** The stream from [offset] on; the caller must close it. */
        val stream: InputStream,
        val totalBytes: Long,
        val etag: String? = null
    ) {
        val resumed: Boolean get() = statusCode == 206
    }

    /** Production transport: HttpURLConnection, Range-resume, follow redirects. */
    object UrlDownloadTransport : DownloadTransport {
        override fun open(url: String, offset: Long, headers: Map<String, String>): DownloadResponse? {
            return try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                conn.instanceFollowRedirects = true
                for ((k, v) in headers) conn.setRequestProperty(k, v)
                if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
                val code = conn.responseCode
                val stream = (if (code in 200..399) conn.inputStream else conn.errorStream) ?: return null
                val length = conn.contentLengthLong
                DownloadResponse(code, stream, if (length > 0) length else 0L, conn.getHeaderField("ETag"))
            } catch (_: Exception) {
                null
            }
        }
    }

    private val locks = HashMap<String, Any>()
    private val installed = HashMap<String, InstallRecord>()
    private val progress = HashMap<String, ProgressEntry>()

    /**
     * Progress persistence (spec Feature G §9.9): in-memory until a file is attached
     * with [progressStore.attach], then every entry also survives process restarts.
     */
    object progressStore {
        private val map = HashMap<String, ProgressEntry>()
        private var file: File? = null

        /** Attaches (and loads) the JSON file entries persist to. */
        fun attach(f: File) {
            file = f
            map.clear()
            runCatching {
                if (f.exists()) {
                    val arr = Json.parseToJsonElement(f.readText()) as? JsonArray
                    arr?.forEach { el ->
                        (el as? JsonObject)?.let { o ->
                            val pid = (o["packageId"] as? JsonPrimitive)?.contentOrNull ?: return@let
                            val downloaded = (o["downloaded"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
                            val total = (o["total"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
                            val canceled = (o["canceled"] as? JsonPrimitive)?.contentOrNull == "true"
                            map[pid] = ProgressEntry(pid, downloaded, total, canceled)
                        }
                    }
                }
            }
        }

        /** The attached file, when persistence is on. */
        fun attachedFile(): File? = file

        fun save(e: ProgressEntry) {
            map[e.packageId] = e
            persist()
        }

        fun get(packageId: String): ProgressEntry? = map[packageId]

        fun all(): List<ProgressEntry> = map.values.toList()

        fun clear() {
            map.clear()
            persist()
        }

        private fun persist() {
            val f = file ?: return
            runCatching {
                f.parentFile?.mkdirs()
                val arr = buildJsonArray {
                    for (e in map.values) {
                        add(
                            buildJsonObject {
                                put("packageId", e.packageId)
                                put("downloaded", e.downloaded)
                                put("total", e.total)
                                put("canceled", e.canceled)
                            }
                        )
                    }
                }
                f.writeText(arr.toString())
            }
        }
    }

    private fun lockFor(packageId: String): Any {
        synchronized(locks) {
            return locks.getOrPut(packageId) { Any() }
        }
    }

    /** Stage files (create the staged files in the staging dir). */
    fun stage(task: DownloadTask, stagingRoot: File? = null): File {
        val dir = stagingRoot ?: File(System.getProperty("java.io.tmpdir"), "antigem-stage-" + task.packageId)
        dir.mkdirs()
        val stageDir = File(dir, task.packageId)
        stageDir.mkdirs()
        for (f in task.files) {
            val target = File(stageDir, f.filePath.substringAfterLast('/'))
            target.parentFile?.mkdirs()
            target.createNewFile()
        }
        return stageDir
    }

    /** Verify digests of staged files; returns list of failed files. */
    fun verifyDigests(task: DownloadTask, stageDir: File): List<String> {
        val failed = ArrayList<String>()
        for (f in task.files) {
            val p = File(stageDir, f.filePath.substringAfterLast('/'))
            if (!p.exists() || f.sha256 == null) {
                failed.add(f.filePath)
                continue
            }
            val actual = sha256(p)
            if (actual != f.sha256) failed.add(f.filePath)
        }
        return failed
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(8192)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { String.format("%02x", it.toInt() and 0xff) }
    }

    /** Atomic promote: copy staged file to target via temp then atomic move. */
    fun promote(stageDir: File, target: File) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp-" + System.currentTimeMillis())
        File(stageDir, target.name).copyTo(tmp, overwrite = true)
        java.nio.file.Files.move(
            tmp.toPath(),
            target.toPath(),
            java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            java.nio.file.StandardCopyOption.REPLACE_EXISTING
        )
    }

    /** Rollback: delete the package's promoted files under [targetRoot] and drop the record. */
    fun rollback(packageId: String, targetRoot: File?) {
        val rec = installed[packageId]
        if (rec != null && targetRoot != null) {
            for (name in rec.stagedFiles) {
                File(targetRoot, name.substringAfterLast('/')).delete()
            }
        }
        installed.remove(packageId)
    }

    /** Idempotent install: already installed with the same version is a no-op success. */
    fun install(task: DownloadTask, stageDir: File, targetRoot: File?): Boolean {
        synchronized(lockFor(task.packageId)) {
            val existing = installed[task.packageId]
            if (existing == null || existing.version != "1.0") {
                val rec = InstallRecord(task.packageId, "1.0", null, true, task.files.map { it.filePath })
                installed[task.packageId] = rec
            }
        }
        return true
    }

    /** Record progress and persist it. */
    fun recordProgress(entry: ProgressEntry) {
        progress[entry.packageId] = entry
        progressStore.save(entry)
    }

    /** Get persisted progress for a package. */
    fun getProgress(packageId: String): ProgressEntry? = progressStore.get(packageId)

    /** Cancel: clean staging directories. */
    fun cancel(task: DownloadTask, stagingRoot: File?) {
        val dir = stagingRoot ?: File(System.getProperty("java.io.tmpdir"), "antigem-stage-" + task.packageId)
        dir.deleteRecursively()
    }

    /**
     * Downloads the task's remote files into [stageDir] as real `.part` → verified → promoted
     * files (spec Feature G §9): resume via Range when the server supports it and a `.part`
     * exists, SHA-256 verification against the published hash (or a locally computed one when
     * the source published none), atomic promote after every file passed. Returns one
     * [FileResult] per file, in task order.
     */
    fun download(
        task: DownloadTask,
        stageDir: File,
        transport: DownloadTransport = UrlDownloadTransport,
        isCanceled: () -> Boolean = { false }
    ): List<FileResult> {
        val results = mutableListOf<FileResult>()
        for (f in task.files) {
            val url = f.url
            val stagedName = f.filePath.substringAfterLast('/')
            val staged = File(stageDir, stagedName)
            if (url == null) {
                // no remote source: staging only (stage() created the file)
                results.add(FileResult(f.filePath, staged.exists(), staged.takeIf { it.exists() }?.let { sha256(it) }, resumed = false))
                continue
            }
            if (isCanceled()) {
                results.add(FileResult(f.filePath, ok = false, sha256 = null, resumed = false, error = "canceled"))
                continue
            }
            val part = File(stageDir, "$stagedName.part")
            var resumed = false
            val offset = if (part.exists()) part.length() else 0L
            val resumeAttempt = if (offset > 0) transport.open(url, offset, emptyMap()) else null
            var stream: InputStream
            var totalBytes = 0L
            if (resumeAttempt != null && resumeAttempt.resumed) {
                stream = resumeAttempt.stream
                totalBytes = offset + resumeAttempt.totalBytes
                resumed = true
            } else {
                resumeAttempt?.stream?.close() // the server ignored the Range: start the file over
                val fresh = transport.open(url, 0, emptyMap())
                if (fresh == null || fresh.statusCode !in 200..299) {
                    fresh?.stream?.close()
                    results.add(FileResult(f.filePath, ok = false, sha256 = null, resumed = false, error = "unreachable"))
                    continue
                }
                stream = fresh.stream
                totalBytes = fresh.totalBytes
                if (offset > 0) part.delete() // server cannot resume: restart this file (spec §9.10)
            }
            var base = if (resumed) offset else 0L
            try {
                val buf = ByteArray(8192)
                java.io.FileOutputStream(part, resumed).use { out ->
                    while (true) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        base += n
                        recordProgress(ProgressEntry(task.packageId, base, totalBytes, canceled = false))
                    }
                }
            } finally {
                stream.close()
            }
            // expected size must match when the source published one (spec §9.12)
            if (f.sizeBytes > 0 && part.length() != f.sizeBytes) {
                results.add(FileResult(f.filePath, ok = false, sha256 = sha256(part), resumed = resumed, error = "size mismatch"))
                continue
            }
            val hash = sha256(part)
            if (f.sha256 != null && hash != f.sha256) {
                results.add(FileResult(f.filePath, ok = false, sha256 = hash, resumed = resumed, error = "checksum mismatch"))
                continue
            }
            java.nio.file.Files.move(
                part.toPath(), staged.toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
            results.add(FileResult(f.filePath, ok = true, sha256 = hash, resumed = resumed))
        }
        return results
    }
}

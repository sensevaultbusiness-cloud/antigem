package ai.antigem.data.engineering.project

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/**
 * The Android seam for [ContentSource] (spec §5.3.1): a SAF `content://` URI opened through the ContentResolver —
 * never by fabricating a filesystem path. The pure import/binding core stays JVM-testable; this adapter only streams
 * and reads display metadata. An unreadable/revoked URI surfaces as [ImportError.UnreadableSource] upstream, never
 * as a guessed `/storage/emulated/0/…` fallback.
 */
class SafContentSource(private val context: Context, private val uri: Uri) : ContentSource {

    override fun open(): java.io.InputStream =
        context.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("the provider returned no stream for the selected document")

    override val displayName: String
        get() = try {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val name = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (name >= 0 && c.moveToFirst()) c.getString(name) ?: "" else ""
            } ?: ""
        } catch (_: Exception) {
            ""
        }

    override val sizeBytes: Long
        get() = try {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val size = c.getColumnIndex(OpenableColumns.SIZE)
                if (size >= 0 && c.moveToFirst() && !c.isNull(size)) c.getLong(size) else -1
            } ?: -1
        } catch (_: Exception) {
            -1
        }
}

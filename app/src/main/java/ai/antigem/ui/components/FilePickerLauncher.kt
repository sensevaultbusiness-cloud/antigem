package ai.antigem.ui.components

import ai.antigem.i18n.L
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val pickerResultContract = ActivityResultContracts.StartActivityForResult()

@Composable
internal fun <I, O> rememberFilePickerLauncher(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit
): FilePickerLauncher<I, O> {
    val launcher = rememberLauncherForActivityResult(pickerResultContract) { result ->
        onResult(contract.parseResult(result.resultCode, result.data))
    }
    return FilePickerLauncher(LocalContext.current, contract, launcher, onResult)
}

internal fun <I, O> ComponentActivity.registerFilePickerLauncher(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit
): FilePickerLauncher<I, O> {
    val launcher = registerForActivityResult(pickerResultContract) { result ->
        onResult(contract.parseResult(result.resultCode, result.data))
    }
    return FilePickerLauncher(this, contract, launcher, onResult)
}

internal class FilePickerLauncher<I, O> internal constructor(
    private val context: Context,
    private val contract: ActivityResultContract<I, O>,
    private val launcher: ActivityResultLauncher<Intent>,
    private val onResult: (O) -> Unit
) {
    fun launch(input: I) {
        if (launcher.tryLaunchFilePicker(contract.createIntent(context, input))) return
        showFilePickerUnavailable(context)
        // The picker never opened. Let callers release pending state as they do on cancellation.
        onResult(contract.parseResult(Activity.RESULT_CANCELED, null))
    }
}

internal fun showFilePickerUnavailable(context: Context) {
    Toast.makeText(context, L.common.noFilePickerAvailable, Toast.LENGTH_LONG).show()
}

/** Alternate intents apply to file reads. Creating a document and opening a folder require their own actions. */
internal fun ActivityResultLauncher<Intent>.tryLaunchFilePicker(intent: Intent): Boolean {
    if (launchIfAvailable(intent)) return true

    val fallback = when (intent.action) {
        Intent.ACTION_GET_CONTENT -> Intent(intent).setAction(Intent.ACTION_OPEN_DOCUMENT)
        Intent.ACTION_OPEN_DOCUMENT -> Intent(intent).apply {
            action = Intent.ACTION_GET_CONTENT
            addCategory(Intent.CATEGORY_OPENABLE)
            getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.singleOrNull()?.let { type = it }
        }
        MediaStore.ACTION_PICK_IMAGES, ActivityResultContracts.PickVisualMedia.ACTION_SYSTEM_FALLBACK_PICK_IMAGES ->
            intent.type?.let { Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(it) }
        else -> null
    }
    return fallback != null && launchIfAvailable(fallback)
}

private fun ActivityResultLauncher<Intent>.launchIfAvailable(intent: Intent): Boolean = try {
    launch(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

// ------------------------------------------------------------------ persistable SAF grants (spec §3.8, §50.2, AUD-005)

/**
 * Takes the persistable read/write grant for a picked document or tree, so AntiGem keeps access across restarts
 * (spec §3.8/§50.2; the audit found no `takePersistableUriPermission` call anywhere before this). Returns the exact
 * persisted mode: "rw", "r", or "" when the provider gave no persistable flags — the caller records that as
 * [ai.antigem.data.engineering.model.SpecDocumentRef.grantPersisted] false and asks for re-selection after restart.
 */
fun Context.takePersistableGrant(uri: Uri?, intent: Intent?): String {
    if (uri == null) return ""
    val flags = (intent?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    val wanted = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
    return try {
        contentResolver.takePersistableUriPermission(uri, wanted)
        if (flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0) "rw" else "r"
    } catch (_: SecurityException) {
        // non-persistable grant (GET_CONTENT fall-back, third-party providers): readable now, not durable
        ""
    } catch (_: IllegalArgumentException) {
        ""
    }
}

/** True while the persisted grant for [uri] is still held (a moved/deleted document or a revoke turns this false). */
fun Context.holdsPersistableGrant(uri: Uri?): Boolean {
    if (uri == null) return false
    return try {
        contentResolver.persistedUriPermissions.any { it.uri == uri }
    } catch (_: Exception) {
        false
    }
}

/** Releases a previously persisted grant (profile deleted / "forget project", spec §5.5). */
fun Context.releasePersistableGrant(uri: Uri?) {
    if (uri == null) return
    try {
        contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    } catch (_: Exception) {
        // already gone: releasing again is not an error
    }
}

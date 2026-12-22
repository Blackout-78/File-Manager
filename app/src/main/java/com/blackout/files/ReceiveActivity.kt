package com.blackout.files

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.IntentCompat
import java.io.File

/** Receives files shared from another app (like Gallery) and saves them in the Download folder. */
class ReceiveActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
            else -> emptyList()
        }
        val allowed = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (uris.isEmpty()) {
            toast("Nothing to save")
        } else if (!allowed) {
            toast("Open File Manager and allow file access first")
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val saved = uris.mapNotNull { copy(it, dir) }
            if (saved.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(this, saved.map { it.path }.toTypedArray(), null, null)
            }
            toast(if (saved.isEmpty()) "Couldn't save the file" else "Saved ${saved.size} to Download")
        }
        finish()
    }

    private fun copy(uri: Uri, dir: File): File? = try {
        // Keep only the file name the sender gave, never a path.
        val given = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment
        val name = File(given ?: "shared").name.ifBlank { "shared" }
        val dest = FileOps.uniqueDest(dir, name)
        contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
            ?.let { dest }
    } catch (e: Exception) {
        null
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
}

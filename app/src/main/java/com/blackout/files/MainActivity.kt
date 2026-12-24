package com.blackout.files

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

private const val GALLERY = "com.blackout.gallery"

class MainActivity : ComponentActivity() {
    private var access by mutableStateOf(false)

    private val legacyPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { access = hasAccess() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        val state = UiState(Prefs(this))
        access = hasAccess()
        setContent {
            FilesApp(
                st = state,
                access = access,
                onAsk = { askAccess() },
                onOpen = { openFile(it) },
                onShare = { shareFile(it) },
                onShareMany = { shareFiles(it) }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        access = hasAccess()
    }

    private fun hasAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun askAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            val i = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(i)
        } else {
            legacyPermission.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun uriFor(f: File): Uri =
        FileProvider.getUriForFile(this, "$packageName.fileprovider", f)

    private fun openFile(f: File) {
        val mime = FileOps.mime(f)
        if (mime.startsWith("image/") || mime.startsWith("video/")) {
            // Gallery opens the exact photo only from a media address, so find (or make) one first.
            val known = mediaUri(f)
            if (known != null) { launchView(known, mime); return }
            android.media.MediaScannerConnection.scanFile(this, arrayOf(f.path), arrayOf(mime)) { _, uri ->
                runOnUiThread { launchView(uri ?: uriFor(f), mime) }
            }
            return
        }
        launchView(uriFor(f), mime)
    }

    private fun launchView(uri: Uri, mime: String) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            // Photos go straight to Gallery with no app picker; any other app opens it if Gallery is not installed.
            if (mime.startsWith("image/")) {
                try { startActivity(Intent(view).setPackage(GALLERY)); return } catch (e: android.content.ActivityNotFoundException) { }
            }
            startActivity(view)
        } catch (e: Exception) {
            Toast.makeText(this, "No app can open this file", Toast.LENGTH_SHORT).show()
        }
    }

    /** The Android media-library address of a picture or video, or null when it is not listed yet. */
    private fun mediaUri(f: File): Uri? = try {
        val base = android.provider.MediaStore.Files.getContentUri("external")
        contentResolver.query(base, arrayOf(android.provider.MediaStore.Files.FileColumns._ID),
            android.provider.MediaStore.Files.FileColumns.DATA + "=?", arrayOf(f.path), null)?.use { c ->
            if (c.moveToFirst()) android.content.ContentUris.withAppendedId(base, c.getLong(0)) else null
        }
    } catch (e: Exception) { null }

    private fun shareFile(f: File) = shareFiles(listOf(f))

    private fun shareFiles(files: List<File>) {
        if (files.none { ShareZip.needsZip(it) }) { send(files); return }
        Toast.makeText(this, "Making ZIP…", Toast.LENGTH_SHORT).show()
        kotlin.concurrent.thread {
            val ready = runCatching { ShareZip.prepare(files, File(cacheDir, "share")) }.getOrNull()
            runOnUiThread {
                if (ready == null) Toast.makeText(this, "Couldn't make the ZIP", Toast.LENGTH_SHORT).show()
                else if (!isDestroyed) send(ready)
            }
        }
    }

    private fun send(files: List<File>) {
        try {
            val uris = ArrayList(files.map { uriFor(it) })
            val mime = files.map { FileOps.mime(it) }.distinct().singleOrNull() ?: "*/*"
            val i = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            i.setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // The clip carries the read permission for every file, not only the first.
            val clip = android.content.ClipData.newRawUri("", uris[0])
            uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
            i.clipData = clip
            startActivity(Intent.createChooser(i, "Share"))
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't share", Toast.LENGTH_SHORT).show()
        }
    }
}

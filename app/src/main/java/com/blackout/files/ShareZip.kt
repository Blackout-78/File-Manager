package com.blackout.files

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Many chat apps refuse app files, so those are wrapped in a ZIP before sharing. */
object ShareZip {
    private val APP_TYPES = setOf("apk", "xapk", "apks")
    private const val KEEP_MS = 86_400_000L

    fun needsZip(f: File) = f.extension.lowercase() in APP_TYPES

    /** Returns what to share: app files as name.apk.zip inside [cache], everything else unchanged. */
    fun prepare(files: List<File>, cache: File, now: Long = System.currentTimeMillis()): List<File> {
        // Old copies go after a day, so an upload still running is left alone.
        cache.listFiles()?.filter { now - it.lastModified() > KEEP_MS }?.forEach { it.deleteRecursively() }
        return files.mapIndexed { i, f ->
            if (!needsZip(f)) return@mapIndexed f
            // A folder per file keeps two apps with the same name apart.
            val dir = File(cache, "$now-$i").apply { mkdirs() }
            val out = File(dir, f.name + ".zip")
            ZipOutputStream(out.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            out
        }
    }
}

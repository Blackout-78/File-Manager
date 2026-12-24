package com.blackout.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class ShareZipTest {
    private val tmp: File = Files.createTempDirectory("share").toFile()
    private val cache = File(tmp, "cache")
    private fun file(path: String, text: String) =
        File(tmp, path).apply { parentFile!!.mkdirs(); writeText(text) }

    @Test fun appIsZippedAndOpensBackTheSame() {
        val out = ShareZip.prepare(listOf(file("Gallery.apk", "APPDATA")), cache).single()
        assertEquals("Gallery.apk.zip", out.name)
        ZipFile(out).use { z ->
            assertEquals("APPDATA", z.getInputStream(z.getEntry("Gallery.apk")).reader().readText())
        }
    }

    @Test fun otherFilesAreUnchanged() {
        val note = file("note.txt", "hi")
        assertEquals(listOf(note), ShareZip.prepare(listOf(note), cache))
    }

    @Test fun sameNameDoesNotOverwrite() {
        val out = ShareZip.prepare(listOf(file("a/x.APK", "1"), file("b/x.APK", "2")), cache)
        assertNotEquals(out[0].path, out[1].path)
    }

    @Test fun onlyOldCopiesAreRemoved() {
        val old = File(cache, "old").apply { mkdirs(); setLastModified(1000) }
        val recent = File(cache, "recent").apply { mkdirs() }
        ShareZip.prepare(emptyList(), cache)
        assertEquals(false, old.exists())
        assertEquals(true, recent.exists())
    }
}

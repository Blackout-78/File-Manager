package com.blackout.files

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SearchTest {
    private fun tree(): File {
        val root = Files.createTempDirectory("fm").toFile()
        listOf("Download/a.apk", "Download/Apps/b.APK", "Download/note.txt",
            ".hidden/c.apk", ".FilesTrash/old.apk").forEach {
            File(root, it).apply { parentFile!!.mkdirs(); writeText("x") }
        }
        return root
    }

    private fun names(l: List<File>) = l.map { it.name }.sorted()

    @Test fun findsFilesInsideSubfolders() =
        assertEquals(listOf("a.apk", "b.APK"), names(Search.find(tree(), "apk", false)))

    @Test fun hiddenShownOnlyWhenAskedAndTrashNever() =
        assertEquals(listOf("a.apk", "b.APK", "c.apk"), names(Search.find(tree(), "apk", true)))

    @Test fun noMatchIsEmpty() =
        assertEquals(emptyList<String>(), names(Search.find(tree(), "zzz", false)))

    @Test fun stopsAtLimit() =
        assertEquals(1, Search.find(tree(), "apk", false, 1).size)
}

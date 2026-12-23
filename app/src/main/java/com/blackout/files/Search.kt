package com.blackout.files

import java.io.File

object Search {
    private const val TRASH = ".FilesTrash"

    /** Everything under [dir] whose name contains [query]. The trash is never searched. */
    fun find(dir: File, query: String, showHidden: Boolean, limit: Int = 500): List<File> =
        dir.walkTopDown()
            .onEnter { d -> d == dir || (d.name != TRASH && (showHidden || !d.name.startsWith("."))) }
            .filter { it != dir && (showHidden || !it.name.startsWith(".")) }
            .filter { it.name.contains(query, ignoreCase = true) }
            .take(limit)
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
            .toList()
}

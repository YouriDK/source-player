package com.source.player.data.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {

    @Test fun freeNameIsKept() =
        assertEquals("song.flac", FileNames.uniqueName("song.flac", setOf("other.flac"), isDirectory = false))

    @Test fun clashGetsSuffixBeforeExtension() =
        assertEquals("song (1).flac", FileNames.uniqueName("song.flac", setOf("song.flac"), isDirectory = false))

    @Test fun suffixSkipsTakenNumbers() =
        assertEquals(
            "song (3).flac",
            FileNames.uniqueName("song.flac", setOf("song.flac", "song (1).flac", "song (2).flac"), isDirectory = false),
        )

    @Test fun clashIsCaseInsensitive() =
        assertEquals("Song (1).MP3", FileNames.uniqueName("Song.MP3", setOf("song.mp3"), isDirectory = false))

    @Test fun folderNameKeepsItsDots() =
        assertEquals("Vol. 2 (1)", FileNames.uniqueName("Vol. 2", setOf("Vol. 2"), isDirectory = true))

    @Test fun dotFileIsNotSplit() =
        assertEquals(".hidden (1)", FileNames.uniqueName(".hidden", setOf(".hidden"), isDirectory = false))

    @Test fun nameWithoutExtension() =
        assertEquals("README (1)", FileNames.uniqueName("README", setOf("README"), isDirectory = false))

    @Test fun trashKeepsNamesNotInTrash() =
        assertEquals(
            listOf("a.mp3", "b.mp3"),
            FileNames.trashNames(
                listOf("a.mp3" to false, "b.mp3" to false),
                trashNames = setOf("c.mp3"),
                siblingNames = setOf("a.mp3", "b.mp3"),
            ),
        )

    @Test fun trashClashAvoidsTrashAndSiblings() =
        // "a (1).mp3" exists next to the file, "a.mp3" in the trash → "a (2).mp3".
        assertEquals(
            listOf("a (2).mp3"),
            FileNames.trashNames(
                listOf("a.mp3" to false),
                trashNames = setOf("a.mp3"),
                siblingNames = setOf("a.mp3", "a (1).mp3"),
            ),
        )

    @Test fun trashBatchNamesNeverCollide() {
        val names = FileNames.trashNames(
            listOf("Album" to true, "album" to true),
            trashNames = setOf("Album"),
            siblingNames = setOf("Album", "album"),
        )
        assertEquals(2, names.map { it.lowercase() }.toSet().size)
        assertTrue(names.none { it.equals("Album", ignoreCase = true) })
    }

    @Test fun plainFolderNameIsAccepted() {
        assertNull(FileNames.folderNameProblem("Nouveautés 2026"))
        assertNull(FileNames.folderNameProblem("Vol. 2 (live)"))
    }

    @Test fun blankFolderNameIsRefused() = assertNotNull(FileNames.folderNameProblem("  "))

    @Test fun folderNameWithSeparatorIsRefused() {
        assertNotNull(FileNames.folderNameProblem("a/b"))
        assertNotNull(FileNames.folderNameProblem("a\\b"))
        assertNotNull(FileNames.folderNameProblem("what?"))
        assertNotNull(FileNames.folderNameProblem("tab\there"))
    }

    @Test fun dotFolderNamesAreRefused() {
        assertNotNull(FileNames.folderNameProblem(".corbeille"))
        assertNotNull(FileNames.folderNameProblem(".."))
        assertNotNull(FileNames.folderNameProblem("etc."))
    }

    @Test fun overlongFolderNameIsRefused() {
        assertNull(FileNames.folderNameProblem("a".repeat(255)))
        assertNotNull(FileNames.folderNameProblem("a".repeat(256)))
        // 255 bytes, not characters: "é" takes two.
        assertNotNull(FileNames.folderNameProblem("é".repeat(128)))
    }

    @Test fun extensionIsSplitFromAFileName() {
        assertEquals("song" to ".flac", FileNames.splitExtension("song.flac", isDirectory = false))
        assertEquals("01. Intro" to ".mp3", FileNames.splitExtension("01. Intro.mp3", isDirectory = false))
    }

    @Test fun foldersAndDotEdgesHaveNoExtension() {
        assertEquals("Vol. 2" to "", FileNames.splitExtension("Vol. 2", isDirectory = true))
        assertEquals(".hidden" to "", FileNames.splitExtension(".hidden", isDirectory = false))
        assertEquals("noext" to "", FileNames.splitExtension("noext", isDirectory = false))
        assertEquals("trailing." to "", FileNames.splitExtension("trailing.", isDirectory = false))
    }
}

package com.source.player.data.freebox.library

import com.source.player.data.db.entity.SOURCE_FREEBOX
import com.source.player.data.db.entity.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderTracksTest {

    private val root = "fbx://Home Cloud/MUSIQUE"

    private fun song(path: String) = SongEntity(
        id = FreeboxIds.song("$root/$path"), title = "t", artist = "a", album = "al", albumId = 1, artistId = 2,
        duration = 1000, path = "$root/$path", trackNumber = 1, year = 0, genre = "", dateAdded = 0,
        albumArtUri = null, folderPath = "$root/$path".substringBeforeLast('/'), size = 10,
        source = SOURCE_FREEBOX,
    )

    private fun below(folder: String, vararg paths: String) =
        songsInSubfolders(paths.map(::song), folder, String.CASE_INSENSITIVE_ORDER)
            .map { it.path.removePrefix("$root/") }

    @Test fun takesEveryDepthFolderByFolder() = assertEquals(
        listOf("Rap/A/1.mp3", "Rap/A/2.mp3", "Rap/B/Live/1.mp3"),
        below("$root/Rap", "Rap/B/Live/1.mp3", "Rap/A/2.mp3", "Rap/A/1.mp3"),
    )

    @Test fun leavesOutTheFoldersOwnFiles() =
        assertEquals(listOf("Rap/A/1.mp3"), below("$root/Rap", "Rap/direct.mp3", "Rap/A/1.mp3"))

    @Test fun ignoresSiblingsWithTheSamePrefix() =
        assertEquals(emptyList<String>(), below("$root/Rap", "Rap US/A/1.mp3", "Rock/1.mp3"))

    @Test fun worksFromTheMusicFolderItself() =
        assertEquals(listOf("Rap/A/1.mp3"), below(root, "1.mp3", "Rap/A/1.mp3"))
}

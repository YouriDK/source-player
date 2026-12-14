package com.source.player.data.freebox.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistTest {
    private val folder = "fbx://Home Cloud/MUSIQUE/Playlists"

    @Test
    fun entriesSkipCommentsBlankLinesAndBom() {
        val text = "﻿#EXTM3U\n#EXTINF:200,Chris Brown - Forever\n../US/Chris Brown/Forever.mp3\r\n\n  ../Local/Admiral T/Gangsta.mkv  \n"
        assertEquals(
            listOf("../US/Chris Brown/Forever.mp3", "../Local/Admiral T/Gangsta.mkv"),
            M3uPlaylist.entries(text),
        )
    }

    @Test
    fun resolvesRelativeToThePlaylistFolder() {
        assertEquals(
            "fbx://Home Cloud/MUSIQUE/US/Chris Brown/Forever.mp3",
            M3uPlaylist.resolve("../US/Chris Brown/Forever.mp3", folder),
        )
        assertEquals("fbx://Home Cloud/MUSIQUE/Playlists/a.mp3", M3uPlaylist.resolve("./a.mp3", folder))
        assertEquals("fbx://Home Cloud/MUSIQUE/US/b.mp3", M3uPlaylist.resolve("..\\US\\b.mp3", folder))
    }

    @Test
    fun absoluteAndInvalidEntries() {
        assertEquals("fbx://Home Cloud/MUSIQUE/x.mp3", M3uPlaylist.resolve("/Home Cloud/MUSIQUE/x.mp3", folder))
        assertNull(M3uPlaylist.resolve("https://example.com/x.mp3", folder))
        assertNull(M3uPlaylist.resolve("../../../../x.mp3", folder))
    }

    @Test
    fun namesAndExtensions() {
        assertTrue(M3uPlaylist.isPlaylistFile("Local.m3u8"))
        assertTrue(M3uPlaylist.isPlaylistFile("Old.M3U"))
        assertFalse(M3uPlaylist.isPlaylistFile("song.mp3"))
        assertEquals("Titres likés", M3uPlaylist.displayName("Titres likés.m3u8"))
    }
}

package com.source.player.data.freebox.library

import com.source.player.data.freebox.FreeboxPaths

/**
 * Reads `.m3u` / `.m3u8` playlists stored in the music folder. Each non-comment line is a
 * path relative to the playlist file (`../US/Artist/Song.mp3`), the standard form written by
 * the Dell's playlist tools; backslashes and absolute display paths are accepted too.
 */
object M3uPlaylist {
    val EXTENSIONS = setOf("m3u", "m3u8")

    fun isPlaylistFile(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in EXTENSIONS

    /** Playlist name shown in the app: the file name without its extension. */
    fun displayName(fileName: String): String = fileName.substringBeforeLast('.').ifBlank { fileName }

    /** Entry lines of [text], in order: comments (`#…`) and blank lines dropped. */
    fun entries(text: String): List<String> =
        text.removePrefix("﻿")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

    /**
     * `fbx://` url of [entry], resolved against the folder holding the playlist
     * ([playlistFolderUrl]). Null when the entry is a web address or climbs above the
     * disks root.
     */
    fun resolve(entry: String, playlistFolderUrl: String): String? {
        val clean = entry.replace('\\', '/')
        if ("://" in clean) return null
        val parts = ArrayDeque<String>()
        if (!clean.startsWith("/")) {
            FreeboxPaths.toDisplayPath(playlistFolderUrl).split('/').filter { it.isNotEmpty() }.forEach(parts::addLast)
        }
        for (segment in clean.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isEmpty()) return null else parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        if (parts.isEmpty()) return null
        return FreeboxPaths.toUrl(parts.joinToString("/"))
    }
}

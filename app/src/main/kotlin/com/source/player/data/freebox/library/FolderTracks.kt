package com.source.player.data.freebox.library

import com.source.player.data.db.entity.SongEntity
import com.source.player.data.freebox.FreeboxPaths

/**
 * Indexed songs lying in the sub-folders of [folderUrl], at any depth, ordered folder by
 * folder then by file name. The folder's own files are left out: the live browser already
 * lists them, fresher than the index.
 */
fun songsInSubfolders(
        songs: List<SongEntity>,
        folderUrl: String,
        nameOrder: Comparator<String>,
): List<SongEntity> {
    val folder = FreeboxPaths.toDisplayPath(folderUrl)
    return songs
            .filter {
                FreeboxPaths.isSameOrUnder(it.folderPath, folderUrl) &&
                        FreeboxPaths.toDisplayPath(it.folderPath) != folder
            }
            .sortedWith(compareBy<SongEntity, String>(nameOrder) { it.folderPath }.thenBy(nameOrder) { it.path })
}

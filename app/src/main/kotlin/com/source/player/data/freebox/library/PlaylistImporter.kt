package com.source.player.data.freebox.library

import android.util.Log
import com.source.player.data.db.dao.PlaylistDao
import com.source.player.data.db.dao.SongDao
import com.source.player.data.db.entity.PlaylistEntity
import com.source.player.data.db.entity.SOURCE_FREEBOX
import com.source.player.data.freebox.FreeboxClient
import com.source.player.data.freebox.FreeboxFolder
import com.source.player.data.freebox.FreeboxPaths
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

/**
 * Stream mode: turns the `.m3u` / `.m3u8` files of the `Playlists` folder (at the root of the
 * music folder) into playlists, after each library scan.
 *
 * - One playlist per file, named after it, kept in step with the file: a changed file
 *   replaces the playlist's content, a removed file removes the playlist.
 * - A file is read again only when its size or date changed, or when some of its songs
 *   were not in the library yet (they may arrive with the next scan).
 * - Playlists made in the app are never touched.
 */
@Singleton
class PlaylistImporter @Inject constructor(
    private val client: FreeboxClient,
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao,
) {
    data class Result(val imported: Int, val removed: Int, val missingSongs: Int)

    suspend fun run(root: FreeboxFolder, requireLan: Boolean): Result {
        val folderUrl = FreeboxPaths.child(root.url, FOLDER)
        val files = try {
            client.list(folderUrl, requireLan = requireLan).filter { !it.isDirectory && M3uPlaylist.isPlaylistFile(it.name) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            emptyList()
        } catch (e: Exception) {
            // Listing failed for another reason: keep everything as it is.
            Log.w(TAG, "playlists folder unreadable: ${e.javaClass.simpleName}: ${e.message}")
            return Result(0, 0, 0)
        }

        val existing = playlistDao.getImported(SOURCE_FREEBOX).associateBy { it.importPath!! }
        var imported = 0
        var missing = 0
        for (file in files) {
            val stamp = file.lastModified * 31 + file.size
            val current = existing[file.url]
            if (current != null && current.importStamp == stamp) continue
            try {
                if (file.size > MAX_BYTES) {
                    Log.w(TAG, "${file.name}: too large, skipped")
                    continue
                }
                val text = client.readRange(file.url, 0, file.size.toInt() + 1, requireLan = requireLan)
                    .toString(Charsets.UTF_8)
                val urls = M3uPlaylist.entries(text).mapNotNull { M3uPlaylist.resolve(it, folderUrl) }
                val known = urls.distinct().chunked(CHUNK).flatMap { chunk ->
                    songDao.getByIds(chunk.map(FreeboxIds::song))
                }.associateBy { it.id }
                val ids = urls.map(FreeboxIds::song).filter { it in known }.distinct()
                val notFound = urls.distinct().size - ids.size
                missing += notFound
                val complete = if (notFound == 0) stamp else 0L
                val name = M3uPlaylist.displayName(file.name)
                val playlistId = if (current == null) {
                    playlistDao.insert(
                        PlaylistEntity(name = name, source = SOURCE_FREEBOX, importPath = file.url, importStamp = complete)
                    )
                } else {
                    playlistDao.update(current.copy(name = name, importStamp = complete))
                    current.id
                }
                playlistDao.replaceSongs(playlistId, ids)
                imported++
                Log.i(TAG, "${file.name}: ${ids.size} songs, $notFound not in the library")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "${file.name}: ${e.javaClass.simpleName}: ${e.message}")
            }
        }

        val present = files.map { it.url }.toSet()
        val gone = existing.values.filter { it.importPath !in present }
        gone.forEach { playlistDao.deleteWithEntries(it) }
        return Result(imported, gone.size, missing)
    }

    companion object {
        /** Folder of the music folder holding the playlist files. */
        const val FOLDER = "Playlists"
        private const val MAX_BYTES = 4L * 1024 * 1024
        private const val CHUNK = 500
        private const val TAG = "PlaylistImport"
    }
}

package com.source.player.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.source.player.data.freebox.api.ApiUrls
import com.source.player.data.freebox.api.ApiVersionDto
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("source_prefs")

@Singleton
class AppPreferences @Inject constructor(@ApplicationContext private val ctx: Context) {

  private object Keys {
    val DARK_MODE = booleanPreferencesKey("dark_mode")
    val ACCENT_COLOR = intPreferencesKey("accent_color") // legacy, migrated to ACCENT_HUE
    val ACCENT_HUE = floatPreferencesKey("accent_hue")
    val GAPLESS = booleanPreferencesKey("gapless")
    val AUDIO_DUCKING = booleanPreferencesKey("audio_ducking")
    val RESTORE_STATE = booleanPreferencesKey("restore_state")
    val LASTFM_USER = stringPreferencesKey("lastfm_user")
    val LASTFM_TOKEN = stringPreferencesKey("lastfm_token")
    val SCROBBLING = booleanPreferencesKey("scrobbling")
    val ART_DOWNLOAD = stringPreferencesKey("art_download") // NEVER | WIFI | ALWAYS
    val SEARCH_BAR_BOTTOM = booleanPreferencesKey("search_bar_bottom")
    val REMEMBER_LAST_TAB = booleanPreferencesKey("remember_last_tab")
    val LAST_LIBRARY_TAB = intPreferencesKey("last_library_tab")
    val LAST_FOLDER_PATH = stringPreferencesKey("last_folder_path")
    val QUEUE_JSON = stringPreferencesKey("queue_json")
    val QUEUE_INDEX = intPreferencesKey("queue_index")
    val QUEUE_POSITION = longPreferencesKey("queue_position_ms")
    val LAST_ROUTE = stringPreferencesKey("last_route") // screen to reopen, see StartDestinationViewModel
    val FONT_FAMILY = stringPreferencesKey("font_family")
    val SONOS_ACTIVE_ID = stringPreferencesKey("sonos_active_id")
    val DELL_OUTPUT = booleanPreferencesKey("dell_output")
    // MediaStore change-detection stamps — see MediaScanner.scanIfStale()
    val MEDIASTORE_VERSION = stringPreferencesKey("mediastore_version")
    val MEDIASTORE_GENERATION = longPreferencesKey("mediastore_generation")
    val LAST_SCAN_AT = longPreferencesKey("last_scan_at")
    // Freebox OS API browser — see FreeboxSettings / data.freebox
    val FBX_API_DOMAIN = stringPreferencesKey("fbx_api_domain")
    val FBX_HTTPS_PORT = intPreferencesKey("fbx_https_port")
    val FBX_API_BASE_URL = stringPreferencesKey("fbx_api_base_url")
    val FBX_API_VERSION = stringPreferencesKey("fbx_api_version")
    val FBX_MANUAL_HOST = stringPreferencesKey("fbx_manual_host")
    val FBX_BOX_NAME = stringPreferencesKey("fbx_box_name")
    val FBX_START_FOLDER_B64 = stringPreferencesKey("fbx_start_folder_b64")
    val FBX_START_FOLDER_DISPLAY = stringPreferencesKey("fbx_start_folder_display")
    // Freebox library index — see FreeboxLibrarySync
    val FBX_INDEXED_ROOT = stringPreferencesKey("fbx_indexed_root")
    val FBX_LAST_SCAN_AT = longPreferencesKey("fbx_last_scan_at")
    // Library mode (Local / Stream) — see LibraryMode
    val LIBRARY_MODE = stringPreferencesKey("library_mode")
    // Library tab layouts — see LibraryLayout
    val LAYOUT_SONGS = stringPreferencesKey("library_layout_songs")
    val LAYOUT_ALBUMS = stringPreferencesKey("library_layout_albums")
    val LAYOUT_ARTISTS = stringPreferencesKey("library_layout_artists")
    val LAYOUT_PLAYLISTS = stringPreferencesKey("library_layout_playlists")
    val GALLERY_COLUMNS = intPreferencesKey("gallery_columns")
  }

  val isDarkMode: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.DARK_MODE] ?: true }
  /**
   * Vinyl accent hue in degrees (0..360). On first read after upgrading from
   * the old `accent_color` RGB-int storage, the hue is extracted from the
   * stored RGB and persisted, then the legacy key is dropped.
   */
  val accentHue: Flow<Float> =
          ctx.dataStore.data.map { prefs ->
            prefs[Keys.ACCENT_HUE]
                    ?: prefs[Keys.ACCENT_COLOR]?.let { rgb -> hueFromRgbInt(rgb) }
                    ?: DEFAULT_ACCENT_HUE
          }
  val gapless: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.GAPLESS] ?: false }
  val audioDucking: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.AUDIO_DUCKING] ?: true }
  val restoreState: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.RESTORE_STATE] ?: true }
  val lastFmUser: Flow<String?> = ctx.dataStore.data.map { it[Keys.LASTFM_USER] }
  val lastFmToken: Flow<String?> = ctx.dataStore.data.map { it[Keys.LASTFM_TOKEN] }
  val scrobbling: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.SCROBBLING] ?: false }
  val artDownloadPolicy: Flow<String> = ctx.dataStore.data.map { it[Keys.ART_DOWNLOAD] ?: "WIFI" }
  val searchBarAtBottom: Flow<Boolean> =
          ctx.dataStore.data.map { it[Keys.SEARCH_BAR_BOTTOM] ?: false }
  val rememberLastTab: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.REMEMBER_LAST_TAB] ?: true }
  val lastLibraryTab: Flow<Int> = ctx.dataStore.data.map { it[Keys.LAST_LIBRARY_TAB] ?: 0 }
  val lastFolderPath: Flow<String?> = ctx.dataStore.data.map { it[Keys.LAST_FOLDER_PATH] }
  val savedQueueJson: Flow<String?> = ctx.dataStore.data.map { it[Keys.QUEUE_JSON] }
  val savedQueueIndex: Flow<Int> = ctx.dataStore.data.map { it[Keys.QUEUE_INDEX] ?: 0 }
  val savedQueuePosition: Flow<Long> = ctx.dataStore.data.map { it[Keys.QUEUE_POSITION] ?: 0L }
  /** Concrete route of the screen the user was last on (e.g. "album/42"), null if never saved. */
  val lastRoute: Flow<String?> = ctx.dataStore.data.map { it[Keys.LAST_ROUTE] }
  val fontFamily: Flow<String> =
          ctx.dataStore.data.map { it[Keys.FONT_FAMILY] ?: "PlusJakartaSans" }
  val sonosActiveId: Flow<String?> = ctx.dataStore.data.map { it[Keys.SONOS_ACTIVE_ID] }

  /** The music was last sent to the home server's speaker: pick it up again on next start. */
  val dellOutput: Flow<Boolean> = ctx.dataStore.data.map { it[Keys.DELL_OUTPUT] ?: false }

  suspend fun setDellOutput(on: Boolean) = ctx.dataStore.edit { it[Keys.DELL_OUTPUT] = on }

  /** Which library the app shows: on-device files (default) or the Freebox music folder. */
  val libraryMode: Flow<LibraryMode> =
          ctx.dataStore.data.map { LibraryMode.fromKey(it[Keys.LIBRARY_MODE]) }.distinctUntilChanged()

  suspend fun setLibraryMode(mode: LibraryMode) =
          ctx.dataStore.edit { it[Keys.LIBRARY_MODE] = mode.name }

  /** Layout of the Songs / Albums / Artists / Playlists tabs and the gallery column count (2 or 3). */
  val libraryLayouts: Flow<LibraryLayoutSettings> =
          ctx.dataStore.data
                  .map { prefs ->
                    val d = LibraryLayoutSettings()
                    LibraryLayoutSettings(
                            songs = LibraryLayout.fromKey(prefs[Keys.LAYOUT_SONGS], d.songs),
                            albums = LibraryLayout.fromKey(prefs[Keys.LAYOUT_ALBUMS], d.albums),
                            artists = LibraryLayout.fromKey(prefs[Keys.LAYOUT_ARTISTS], d.artists),
                            playlists = LibraryLayout.fromKey(prefs[Keys.LAYOUT_PLAYLISTS], d.playlists),
                            galleryColumns =
                                    (prefs[Keys.GALLERY_COLUMNS] ?: d.galleryColumns).coerceIn(2, 3),
                    )
                  }
                  .distinctUntilChanged()

  suspend fun setSongsLayout(v: LibraryLayout) = ctx.dataStore.edit { it[Keys.LAYOUT_SONGS] = v.name }
  suspend fun setAlbumsLayout(v: LibraryLayout) = ctx.dataStore.edit { it[Keys.LAYOUT_ALBUMS] = v.name }
  suspend fun setArtistsLayout(v: LibraryLayout) = ctx.dataStore.edit { it[Keys.LAYOUT_ARTISTS] = v.name }
  suspend fun setPlaylistsLayout(v: LibraryLayout) = ctx.dataStore.edit { it[Keys.LAYOUT_PLAYLISTS] = v.name }
  suspend fun setGalleryColumns(v: Int) =
          ctx.dataStore.edit { it[Keys.GALLERY_COLUMNS] = v.coerceIn(2, 3) }

  /**
   * Non-secret Freebox connection metadata (refreshed by every LAN discovery) and
   * the optional browser start folder. The app_token lives in AppTokenStore, never here.
   */
  val freeboxSettings: Flow<FreeboxSettings> =
          ctx.dataStore.data
                  .map { prefs ->
                    FreeboxSettings(
                            apiDomain = prefs[Keys.FBX_API_DOMAIN],
                            httpsPort = prefs[Keys.FBX_HTTPS_PORT],
                            apiBaseUrl = prefs[Keys.FBX_API_BASE_URL],
                            apiVersion = prefs[Keys.FBX_API_VERSION],
                            manualHost = prefs[Keys.FBX_MANUAL_HOST],
                            boxName = prefs[Keys.FBX_BOX_NAME],
                            startFolderB64 = prefs[Keys.FBX_START_FOLDER_B64],
                            startFolderDisplay = prefs[Keys.FBX_START_FOLDER_DISPLAY],
                    )
                  }
                  .distinctUntilChanged()

  suspend fun saveFreeboxDiscovery(dto: ApiVersionDto) =
          ctx.dataStore.edit { prefs ->
            dto.apiDomain?.let { prefs[Keys.FBX_API_DOMAIN] = it } ?: prefs.remove(Keys.FBX_API_DOMAIN)
            dto.httpsPort?.let { prefs[Keys.FBX_HTTPS_PORT] = it } ?: prefs.remove(Keys.FBX_HTTPS_PORT)
            prefs[Keys.FBX_API_BASE_URL] = dto.apiBaseUrl
            prefs[Keys.FBX_API_VERSION] = dto.apiVersion
            dto.deviceName?.let { prefs[Keys.FBX_BOX_NAME] = it }
          }

  /**
   * "host" or "host:port" (a pasted scheme or path is cleaned up). Null, blank, the
   * gateway's default address or the former Freebox name clears the override.
   */
  suspend fun saveFreeboxManualHost(host: String?) =
          ctx.dataStore.edit { prefs ->
            if (ApiUrls.isDefaultHost(host)) {
              prefs.remove(Keys.FBX_MANUAL_HOST)
            } else {
              prefs[Keys.FBX_MANUAL_HOST] = ApiUrls.normalizeHost(host)!!
            }
          }

  /** Optional start folder of the Freebox browser; null [b64] clears it (both fields). */
  suspend fun saveFreeboxStartFolder(b64: String?, display: String?) =
          ctx.dataStore.edit { prefs ->
            if (b64 == null) {
              prefs.remove(Keys.FBX_START_FOLDER_B64)
              prefs.remove(Keys.FBX_START_FOLDER_DISPLAY)
            } else {
              prefs[Keys.FBX_START_FOLDER_B64] = b64
              if (display == null) prefs.remove(Keys.FBX_START_FOLDER_DISPLAY)
              else prefs[Keys.FBX_START_FOLDER_DISPLAY] = display
            }
          }

  /**
   * fbx url of the music folder whose content is in the library tables (null = none).
   * Differs from the music folder right after the user picks another one, until
   * FreeboxLibrarySync has purged the old index.
   */
  val freeboxIndexedRoot: Flow<String?> =
          ctx.dataStore.data.map { it[Keys.FBX_INDEXED_ROOT] }.distinctUntilChanged()

  /** Wall-clock ms of the last COMPLETE Freebox scan of [freeboxIndexedRoot]; 0 = never. */
  val freeboxLastScanAt: Flow<Long> =
          ctx.dataStore.data.map { it[Keys.FBX_LAST_SCAN_AT] ?: 0L }.distinctUntilChanged()

  /** Sets the indexed root and forgets the last scan time (it was the old root's). */
  suspend fun setFreeboxIndexedRoot(url: String?) =
          ctx.dataStore.edit {
            if (url == null) it.remove(Keys.FBX_INDEXED_ROOT) else it[Keys.FBX_INDEXED_ROOT] = url
            it.remove(Keys.FBX_LAST_SCAN_AT)
          }

  suspend fun setFreeboxLastScanAt(at: Long) =
          ctx.dataStore.edit { it[Keys.FBX_LAST_SCAN_AT] = at }

  /**
   * Forget every Freebox setting: endpoint metadata, box name, start folder, index state. Stream mode
   * makes no sense without a paired box, so the library mode falls back to Local in the
   * same edit (unpairing while in Stream brings the local library back).
   */
  suspend fun clearFreeboxSettings() =
          ctx.dataStore.edit {
            it.remove(Keys.LIBRARY_MODE)
            it.remove(Keys.FBX_API_DOMAIN)
            it.remove(Keys.FBX_HTTPS_PORT)
            it.remove(Keys.FBX_API_BASE_URL)
            it.remove(Keys.FBX_API_VERSION)
            it.remove(Keys.FBX_MANUAL_HOST)
            it.remove(Keys.FBX_BOX_NAME)
            it.remove(Keys.FBX_START_FOLDER_B64)
            it.remove(Keys.FBX_START_FOLDER_DISPLAY)
            it.remove(Keys.FBX_INDEXED_ROOT)
            it.remove(Keys.FBX_LAST_SCAN_AT)
          }

  /**
   * Stamp of the MediaStore state at the end of the last successful scan:
   * (version, generation, wall-clock). [MediaScanner.scanIfStale] compares the
   * live values against it to decide whether a rescan is worth running.
   */
  suspend fun mediaStoreStamp(): Triple<String?, Long, Long> {
    val prefs = ctx.dataStore.data.first()
    return Triple(
            prefs[Keys.MEDIASTORE_VERSION],
            prefs[Keys.MEDIASTORE_GENERATION] ?: -1L,
            prefs[Keys.LAST_SCAN_AT] ?: 0L,
    )
  }

  suspend fun setMediaStoreStamp(version: String, generation: Long, scannedAt: Long) =
          ctx.dataStore.edit {
            it[Keys.MEDIASTORE_VERSION] = version
            it[Keys.MEDIASTORE_GENERATION] = generation
            it[Keys.LAST_SCAN_AT] = scannedAt
          }

  suspend fun setDarkMode(v: Boolean) = ctx.dataStore.edit { it[Keys.DARK_MODE] = v }
  suspend fun setAccentHue(v: Float) =
          ctx.dataStore.edit {
            it[Keys.ACCENT_HUE] = ((v % 360f) + 360f) % 360f
            it.remove(Keys.ACCENT_COLOR)
          }
  suspend fun setGapless(v: Boolean) = ctx.dataStore.edit { it[Keys.GAPLESS] = v }
  suspend fun setAudioDucking(v: Boolean) = ctx.dataStore.edit { it[Keys.AUDIO_DUCKING] = v }
  suspend fun setRestoreState(v: Boolean) = ctx.dataStore.edit { it[Keys.RESTORE_STATE] = v }
  suspend fun setLastFmCredentials(user: String, token: String) =
          ctx.dataStore.edit {
            it[Keys.LASTFM_USER] = user
            it[Keys.LASTFM_TOKEN] = token
          }
  suspend fun setScrobbling(v: Boolean) = ctx.dataStore.edit { it[Keys.SCROBBLING] = v }
  suspend fun setArtDownloadPolicy(v: String) = ctx.dataStore.edit { it[Keys.ART_DOWNLOAD] = v }
  suspend fun setSearchBarAtBottom(v: Boolean) =
          ctx.dataStore.edit { it[Keys.SEARCH_BAR_BOTTOM] = v }
  suspend fun setRememberLastTab(v: Boolean) = ctx.dataStore.edit { it[Keys.REMEMBER_LAST_TAB] = v }
  suspend fun setLastLibraryTab(v: Int) = ctx.dataStore.edit { it[Keys.LAST_LIBRARY_TAB] = v }
  suspend fun setLastFolderPath(path: String?) =
      ctx.dataStore.edit {
        if (path == null) it.remove(Keys.LAST_FOLDER_PATH) else it[Keys.LAST_FOLDER_PATH] = path
      }
  suspend fun setFontFamily(v: String) = ctx.dataStore.edit { it[Keys.FONT_FAMILY] = v }
  suspend fun setSonosActiveId(v: String?) =
          ctx.dataStore.edit {
            if (v == null) it.remove(Keys.SONOS_ACTIVE_ID) else it[Keys.SONOS_ACTIVE_ID] = v
          }
  suspend fun saveQueueState(json: String, index: Int, positionMs: Long) =
          ctx.dataStore.edit {
            it[Keys.QUEUE_JSON] = json
            it[Keys.QUEUE_INDEX] = index
            it[Keys.QUEUE_POSITION] = positionMs
          }
  suspend fun setLastRoute(route: String?) =
          ctx.dataStore.edit {
            if (route == null) it.remove(Keys.LAST_ROUTE) else it[Keys.LAST_ROUTE] = route
          }

  /**
   * Drop the persisted queue entirely. Used when the user dismisses playback:
   * without this the next launch would restore the queue they just swiped away.
   */
  suspend fun clearQueueState() =
          ctx.dataStore.edit {
            it.remove(Keys.QUEUE_JSON)
            it.remove(Keys.QUEUE_INDEX)
            it.remove(Keys.QUEUE_POSITION)
          }

  companion object {
    const val DEFAULT_ACCENT_HUE = 60f // Amber
  }
}

/** Snapshot of the persisted Freebox connection settings. */
data class FreeboxSettings(
        val apiDomain: String?,
        val httpsPort: Int?,
        val apiBaseUrl: String?,
        val apiVersion: String?,
        val manualHost: String?,
        val boxName: String?,
        val startFolderB64: String?,
        val startFolderDisplay: String?,
) {
  /** Remote API base announced by the server, or null when it exposes no remote access. */
  fun remoteBase(): String? {
    if (apiDomain == null || httpsPort == null || apiBaseUrl == null || apiVersion == null) return null
    return ApiUrls.apiBase("https", apiDomain, httpsPort, apiBaseUrl, apiVersion)
  }
}

/**
 * Extract the HSL hue (0..360) from a packed RGB int. Used once to migrate the
 * legacy `accent_color` stored value into the new hue-based setting.
 */
private fun hueFromRgbInt(rgb: Int): Float {
  val r = ((rgb shr 16) and 0xFF) / 255f
  val g = ((rgb shr 8) and 0xFF) / 255f
  val b = (rgb and 0xFF) / 255f
  val max = maxOf(r, g, b)
  val min = minOf(r, g, b)
  val delta = max - min
  if (delta == 0f) return AppPreferences.DEFAULT_ACCENT_HUE
  val h =
          when (max) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
          }
  return ((h % 360f) + 360f) % 360f
}

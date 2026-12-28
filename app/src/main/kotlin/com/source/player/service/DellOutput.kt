package com.source.player.service

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.source.player.data.db.dao.SongDao
import com.source.player.data.freebox.FbxResult
import com.source.player.data.freebox.DellLink
import com.source.player.data.freebox.FreeboxError
import com.source.player.data.freebox.FreeboxPaths
import com.source.player.data.freebox.api.DellMessageDto
import com.source.player.data.freebox.api.DellStateDto
import com.source.player.data.freebox.api.DellTrackDto
import com.source.player.data.preferences.AppPreferences
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The home server (the Dell) as an audio output: it reads the music from its own disk and
 * plays it on a Bluetooth speaker, so the phone's audio stays free. The queue lives on the
 * server — music goes on when the app is closed. This class holds the link: last known
 * state, commands, and whether playback is currently routed there ([route]).
 * [DellPlayer] exposes it to the MediaSession.
 */
@Singleton
class DellOutput
@Inject
constructor(
        private val client: DellLink,
        private val songDao: SongDao,
        private val prefs: AppPreferences,
) {
    /**
     * Where playback goes. [carry]: take the queue along — phone → Dell when turning on,
     * Dell → phone (playing on) when turning off.
     */
    data class Route(val onDell: Boolean, val carry: Boolean)

    data class Track(val uid: Int, val item: MediaItem)

    data class Snapshot(val dto: DellStateDto, val queue: List<Track>, val receivedAt: Long) {
        val currentIndex: Int = queue.indexOfFirst { it.uid == dto.currentUid }.coerceAtLeast(0)
        val isPlaying: Boolean
            get() = dto.playWhenReady && dto.phase == DellStateDto.PHASE_READY

        /** The server only reports changes: while playing, the position runs with the clock. */
        fun positionMs(now: Long = SystemClock.elapsedRealtime()): Long {
            val position = dto.positionMs + if (isPlaying) now - receivedAt else 0L
            return dto.durationMs?.let { position.coerceAtMost(it) } ?: position
        }
    }

    /** What to do with a failed command: tell the player UI, the output picker, or nobody. */
    enum class Report { PLAYER, PICKER, NONE }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _route = MutableStateFlow(Route(onDell = false, carry = false))
    val route: StateFlow<Route> = _route.asStateFlow()
    val isActive: Boolean
        get() = _route.value.onDell

    private val _state = MutableStateFlow<Snapshot?>(null)
    val state: StateFlow<Snapshot?> = _state.asStateFlow()

    /** One-off messages for the player UI. */
    private val _messages =
            MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Last problem, shown inside the output picker. */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** Address of the speaker being connected or paired. */
    private val _busySpeaker = MutableStateFlow<String?>(null)
    val busySpeaker: StateFlow<String?> = _busySpeaker.asStateFlow()

    val isAvailable: Flow<Boolean> = client.isPaired

    private val pickerOpen = MutableStateFlow(false)
    private val commandMutex = Mutex()
    private val publishMutex = Mutex()

    /** Items already seen, by url: keeps covers and tags without asking the database again. */
    private val knownItems = HashMap<String, MediaItem>()
    private var lastMessage: Int? = null

    init {
        scope.launch {
            // Playback may still be running over there from an earlier session: follow it,
            // without pushing the phone's queue.
            if (prefs.dellOutput.first() && _route.value == Route(onDell = false, carry = false)) {
                _route.value = Route(onDell = true, carry = false)
            }
        }
        scope.launch {
            combine(_route, pickerOpen) { route, open -> route.onDell || open }
                    .distinctUntilChanged()
                    .collectLatest { if (it) follow() }
        }
    }

    // ---- Output selection ----

    fun setPickerOpen(open: Boolean) {
        pickerOpen.value = open
        if (open) _notice.value = null
    }

    /** Connects [address] and moves playback there, queue and position included. */
    fun playOn(address: String) {
        onSpeaker(address) { connectAndRoute(address) }
    }

    fun pairAndPlayOn(address: String) {
        onSpeaker(address) {
            if (send("associer", Report.PICKER) { put("adresse", address) }) connectAndRoute(address)
        }
    }

    private suspend fun connectAndRoute(address: String) {
        if (!send("connecter", Report.PICKER) { put("adresse", address) }) return
        if (!isActive) switchRoute(Route(onDell = true, carry = true))
    }

    /** Frees the speaker (for another device); playback comes back to the phone, paused. */
    fun disconnect(address: String) {
        onSpeaker(address) { releaseSpeaker("deconnecter", address) }
    }

    fun forget(address: String) {
        onSpeaker(address) { releaseSpeaker("oublier", address) }
    }

    private suspend fun releaseSpeaker(action: String, address: String) {
        val wasOutput = _state.value?.dto?.output == address
        if (send(action, Report.PICKER) { put("adresse", address) } && wasOutput && isActive) {
            switchRoute(Route(onDell = false, carry = false))
        }
    }

    fun search() {
        scope.launch { send("chercher", Report.PICKER) }
    }

    /** Back to the phone, which goes on from the same place. */
    fun leave() {
        if (isActive) scope.launch { switchRoute(Route(onDell = false, carry = true)) }
    }

    /** Stops the Dell and leaves the queue on the phone, paused: another output takes over. */
    suspend fun handOver() {
        if (!isActive) return
        send("arret", Report.NONE)
        switchRoute(Route(onDell = false, carry = false))
    }

    private suspend fun switchRoute(route: Route) {
        _route.value = route
        prefs.setDellOutput(route.onDell)
    }

    private fun onSpeaker(address: String, block: suspend () -> Unit) {
        if (_busySpeaker.value != null) return
        _busySpeaker.value = address
        scope.launch {
            try {
                block()
            } finally {
                _busySpeaker.value = null
            }
        }
    }

    // ---- Commands ----

    /**
     * Sends a command; commands run strictly one after the other. [fill] runs off the main
     * thread once the previous command is done, so it sees up-to-date uids in the snapshot;
     * returning without the needed fields is not possible — throw [Skip] to give up quietly.
     */
    suspend fun send(
            action: String,
            report: Report = Report.PLAYER,
            fill: JsonObjectBuilder.(Snapshot?) -> Unit = {},
    ): Boolean = commandMutex.withLock {
        val known = _state.value
        val body: JsonObject = try {
            withContext(Dispatchers.Default) {
                buildJsonObject {
                    put("action", action)
                    known?.let { put("file_connue", it.dto.queueRev) }
                    fill(known)
                }
            }
        } catch (_: Skip) {
            return@withLock true
        }
        if (report == Report.PICKER) _notice.value = null
        when (val result = client.playerCommand(body)) {
            is FbxResult.Ok -> {
                publish(result.value)
                true
            }
            is FbxResult.Err -> {
                when (report) {
                    Report.PLAYER -> _messages.tryEmit(describe(result.error))
                    Report.PICKER -> _notice.value = describe(result.error)
                    Report.NONE -> Unit
                }
                false
            }
        }
    }

    class Skip : RuntimeException()

    fun tell(message: String) {
        _messages.tryEmit(message)
    }

    fun setVolume(level: Int) {
        scope.launch { send("volume") { put("niveau", level.coerceIn(0, 100)) } }
    }

    /** Remembers [items] so they come back from the server with their cover, and writes them out. */
    fun remember(items: List<MediaItem>) {
        for (item in items) item.url()?.let { knownItems[it] = item }
    }

    // ---- State ----

    private suspend fun follow() {
        var rev: Long? = null // null = answer at once
        var failures = 0
        while (true) {
            when (val result = client.playerState(rev, _state.value?.dto?.queueRev)) {
                is FbxResult.Ok -> {
                    failures = 0
                    publish(result.value)
                    rev = result.value.rev
                }
                is FbxResult.Err -> {
                    if (pickerOpen.value) _notice.value = describe(result.error)
                    if (isActive && isAway(result.error)) {
                        // Left home: the Dell plays on by itself, the phone gets its sound back.
                        tell("Away from home: sound is back on this phone")
                        switchRoute(Route(onDell = false, carry = false))
                    }
                    rev = null
                    delay(minOf(2_000L shl failures.coerceAtMost(4), 30_000L))
                    failures++
                }
            }
        }
    }

    private suspend fun publish(dto: DellStateDto) = publishMutex.withLock {
        val previous = _state.value
        // A slow answer overtaken by a newer one. Revisions keep growing across server restarts.
        if (previous != null && dto.rev < previous.dto.rev) return@withLock
        val receivedAt = SystemClock.elapsedRealtime()
        val queue = dto.queue?.let { resolve(it) } ?: previous?.queue ?: emptyList()
        _state.value = Snapshot(dto.copy(queue = null), queue, receivedAt)
        val message = dto.message
        if (message != null && lastMessage != null && message.n > lastMessage!!) {
            tell(describe(message))
        }
        lastMessage = message?.n ?: 0
    }

    private suspend fun resolve(tracks: List<DellTrackDto>): List<Track> {
        val unknown = tracks.filter { it.url() !in knownItems }
        if (unknown.isNotEmpty()) {
            val songs = withContext(Dispatchers.IO) {
                unknown.mapNotNull { it.id?.toLongOrNull() }
                        .distinct()
                        .chunked(DB_CHUNK)
                        .flatMap { songDao.getByIds(it) }
                        .associateBy { it.path }
            }
            for (track in unknown) {
                val url = track.url()
                knownItems[url] = songs[url]?.toMediaItem() ?: track.toMediaItem()
            }
        }
        return tracks.map { Track(it.uid, knownItems.getValue(it.url())) }
    }

    private fun isAway(error: FreeboxError) = error is FreeboxError.Api && error.code == "lan_only"

    private fun describe(message: DellMessageDto): String = when (message.code) {
        "speaker_lost" -> "Speaker disconnected: music paused"
        "track_unreadable" -> "The Dell can't play \"${message.detail}\""
        else -> "The Dell's player stopped"
    }

    private fun describe(error: FreeboxError): String = when (error) {
        is FreeboxError.Api -> when (error.code) {
            "speaker_unreachable" -> "Speaker out of reach: is it on, and free from your phone?"
            "bluetooth_error" -> "The speaker did not answer: put it in pairing mode and try again"
            "no_speaker" -> "Choose a speaker in Audio output first"
            "lan_only" -> "The Dell's speaker can only be used on the home Wi-Fi"
            "insufficient_rights" -> "Source is not allowed to use the Dell's speaker"
            else -> "The Dell's player is not available"
        }
        FreeboxError.NotPaired -> "Source is not paired with the home server"
        else -> "Home server unreachable"
    }

    private companion object {
        const val DB_CHUNK = 500
    }
}

/** fbx:// url of an item the Dell can play (Stream library), null for a file of the phone. */
internal fun MediaItem.url(): String? =
        localConfiguration?.uri?.toString()?.takeIf { FreeboxPaths.isFreeboxUrl(it) }

private fun DellTrackDto.url(): String = FreeboxPaths.toUrl(path)

private fun DellTrackDto.toMediaItem(): MediaItem =
        MediaItem.Builder()
                .setMediaId(url())
                .setUri(url())
                .setMediaMetadata(
                        MediaMetadata.Builder()
                                .setTitle(title ?: FreeboxPaths.name(url()))
                                .setArtist(artist)
                                .setAlbumTitle(album)
                                .build()
                )
                .build()

/** Writes [items] as the server expects them; files of the phone are left out. */
internal fun JsonObjectBuilder.putTracks(items: List<MediaItem>) {
    putJsonArray("morceaux") { for (item in items) trackJson(item)?.let { add(it) } }
}

internal fun trackJson(item: MediaItem): JsonObject? {
    val url = item.url() ?: return null
    return buildJsonObject {
        put("chemin", "/" + FreeboxPaths.toDisplayPath(url))
        put("id", item.mediaId)
        item.mediaMetadata.title?.let { put("titre", it.toString()) }
        item.mediaMetadata.artist?.let { put("artiste", it.toString()) }
        item.mediaMetadata.albumTitle?.let { put("album", it.toString()) }
    }
}

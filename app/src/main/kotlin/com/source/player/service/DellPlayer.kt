package com.source.player.service

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.source.player.data.freebox.api.DellStateDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The Dell's player seen as a media3 [Player]: put in the MediaSession, it makes the whole
 * app (screens, queue sheet, notification, hardware volume keys) drive the server without
 * knowing about it. It produces no sound on the phone and never takes audio focus.
 *
 * Releasing it only drops the remote control: the music goes on.
 */
@OptIn(UnstableApi::class)
class DellPlayer(
        private val output: DellOutput,
        private val scope: CoroutineScope,
) : SimpleBasePlayer(Looper.getMainLooper()) {

    /** Playlist built for the last queue seen (thousands of entries: not rebuilt on every event). */
    private var builtFrom: List<DellOutput.Track>? = null
    private var built: List<MediaItemData> = emptyList()

    private val stateJob = scope.launch { output.state.collect { invalidateState() } }

    override fun getState(): State {
        val snapshot = output.state.value
        val builder = State.Builder().setAvailableCommands(COMMANDS).setDeviceInfo(DEVICE_INFO)
        if (snapshot == null) return builder.build()

        val dto = snapshot.dto
        builder.setShuffleModeEnabled(dto.shuffle)
                .setRepeatMode(
                        when (dto.repeat) {
                            DellStateDto.REPEAT_ALL -> Player.REPEAT_MODE_ALL
                            DellStateDto.REPEAT_ONE -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                )
                .setDeviceVolume(dto.volume ?: 0)
                .setPlayWhenReady(dto.playWhenReady, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        if (snapshot.queue.isEmpty()) return builder.build()

        val position = snapshot.positionMs()
        return builder.setPlaylist(playlist(snapshot))
                .setCurrentMediaItemIndex(snapshot.currentIndex)
                .setPlaybackState(
                        when (dto.phase) {
                            DellStateDto.PHASE_CONNECTING -> Player.STATE_BUFFERING
                            DellStateDto.PHASE_ENDED -> Player.STATE_ENDED
                            else -> Player.STATE_READY
                        }
                )
                .setContentPositionMs(
                        if (snapshot.isPlaying) PositionSupplier.getExtrapolating(position, 1f)
                        else PositionSupplier.getConstant(position)
                )
                .build()
    }

    private fun playlist(snapshot: DellOutput.Snapshot): List<MediaItemData> {
        if (builtFrom !== snapshot.queue) {
            built = snapshot.queue.map { itemData(it, C.TIME_UNSET) }
            builtFrom = snapshot.queue
        }
        val durationMs = snapshot.dto.durationMs ?: return built
        val index = snapshot.currentIndex
        return built.toMutableList().also { it[index] = itemData(snapshot.queue[index], durationMs * 1000) }
    }

    private fun itemData(track: DellOutput.Track, durationUs: Long): MediaItemData =
            MediaItemData.Builder(track.uid)
                    .setMediaItem(track.item)
                    .setDurationUs(durationUs)
                    .setIsSeekable(true)
                    .build()

    // ---- Commands ----

    /** The future completes once the server answered, with the new state already in [output]. */
    private fun command(
            action: String,
            report: DellOutput.Report = DellOutput.Report.PLAYER,
            fill: JsonObjectBuilder.(DellOutput.Snapshot?) -> Unit = {},
    ): ListenableFuture<*> {
        val done = SettableFuture.create<Unit>()
        scope.launch {
            try {
                output.send(action, report, fill)
            } finally {
                done.set(Unit)
            }
        }
        return done
    }

    private fun DellOutput.Snapshot?.uidAt(index: Int): Int =
            this?.queue?.getOrNull(index)?.uid ?: throw DellOutput.Skip()

    /** Keeps what the Dell can read; says so when that leaves nothing. */
    private fun playable(items: List<MediaItem>): List<MediaItem>? {
        val kept = items.filter { it.url() != null }
        if (kept.isEmpty() && items.isNotEmpty()) {
            output.tell(STREAM_ONLY)
            return null
        }
        output.remember(kept)
        return kept
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> =
            command(if (playWhenReady) "lecture" else "pause")

    override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleStop(): ListenableFuture<*> = command("arret", DellOutput.Report.NONE)

    override fun handleRelease(): ListenableFuture<*> {
        stateJob.cancel()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (mediaItemIndex == C.INDEX_UNSET) return Futures.immediateVoidFuture()
        return command("aller") { known ->
            put("uid", known.uidAt(mediaItemIndex))
            put("position_ms", if (positionMs == C.TIME_UNSET) 0L else positionMs)
        }
    }

    override fun handleSetMediaItems(
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
    ): ListenableFuture<*> {
        val kept = playable(mediaItems) ?: return Futures.immediateVoidFuture()
        val start = mediaItems.getOrNull(startIndex)
        val index = if (kept.size == mediaItems.size) startIndex else kept.indexOf(start)
        return command("file") {
            putTracks(kept)
            put("index", index.coerceAtLeast(0))
            put("position_ms", if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs)
        }
    }

    override fun handleAddMediaItems(index: Int, mediaItems: List<MediaItem>): ListenableFuture<*> {
        val kept = playable(mediaItems) ?: return Futures.immediateVoidFuture()
        return command("inserer") {
            put("position", index)
            putTracks(kept)
        }
    }

    override fun handleMoveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int): ListenableFuture<*> {
        if (toIndex != fromIndex + 1) return Futures.immediateVoidFuture() // the app moves one at a time
        return command("deplacer") { known ->
            put("uid", known.uidAt(fromIndex))
            put("vers", newIndex)
        }
    }

    override fun handleReplaceMediaItems(
            fromIndex: Int,
            toIndex: Int,
            mediaItems: List<MediaItem>,
    ): ListenableFuture<*> {
        val item = mediaItems.singleOrNull()
        val track = item?.let { trackJson(it) }
        if (track == null || toIndex != fromIndex + 1) return Futures.immediateVoidFuture()
        output.remember(listOf(item))
        return command("modifier") { known ->
            put("uid", known.uidAt(fromIndex))
            put("morceau", track)
        }
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int): ListenableFuture<*> =
            command("retirer") { known ->
                val uids = known?.queue.orEmpty().drop(fromIndex).take(toIndex - fromIndex).map { it.uid }
                if (uids.isEmpty()) throw DellOutput.Skip()
                putJsonArray("uids") { uids.forEach { add(it) } }
            }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> =
            command("aleatoire") { put("actif", shuffleModeEnabled) }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> =
            command("repetition") {
                put(
                        "mode",
                        when (repeatMode) {
                            Player.REPEAT_MODE_ALL -> DellStateDto.REPEAT_ALL
                            Player.REPEAT_MODE_ONE -> DellStateDto.REPEAT_ONE
                            else -> DellStateDto.REPEAT_OFF
                        },
                )
            }

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int): ListenableFuture<*> =
            command("volume") { put("niveau", deviceVolume.coerceIn(0, 100)) }

    override fun handleIncreaseDeviceVolume(flags: Int): ListenableFuture<*> = adjustVolume(VOLUME_STEP)

    override fun handleDecreaseDeviceVolume(flags: Int): ListenableFuture<*> = adjustVolume(-VOLUME_STEP)

    private fun adjustVolume(delta: Int): ListenableFuture<*> =
            command("volume") { known ->
                val volume = known?.dto?.volume ?: throw DellOutput.Skip()
                put("niveau", (volume + delta).coerceIn(0, 100))
            }

    override fun handleSetDeviceMuted(muted: Boolean, flags: Int): ListenableFuture<*> =
            if (muted) command("volume") { put("niveau", 0) } else Futures.immediateVoidFuture()

    companion object {
        const val STREAM_ONLY = "The Dell can only play Stream tracks"
        private const val VOLUME_STEP = 4
        private val DEVICE_INFO = DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMaxVolume(100).build()
        private val COMMANDS =
                Player.Commands.Builder()
                        .addAll(
                                Player.COMMAND_PLAY_PAUSE,
                                Player.COMMAND_PREPARE,
                                Player.COMMAND_STOP,
                                Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                                Player.COMMAND_SEEK_TO_PREVIOUS,
                                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                                Player.COMMAND_SEEK_TO_NEXT,
                                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                                Player.COMMAND_SEEK_BACK,
                                Player.COMMAND_SEEK_FORWARD,
                                Player.COMMAND_SET_SHUFFLE_MODE,
                                Player.COMMAND_SET_REPEAT_MODE,
                                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                                Player.COMMAND_GET_TIMELINE,
                                Player.COMMAND_GET_METADATA,
                                Player.COMMAND_SET_MEDIA_ITEM,
                                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                                Player.COMMAND_GET_DEVICE_VOLUME,
                                Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
                                Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
                                Player.COMMAND_RELEASE,
                        )
                        .build()
    }
}

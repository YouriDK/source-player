package com.source.player.service

import android.app.Application
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.source.player.data.db.dao.SongDao
import com.source.player.data.freebox.DellLink
import com.source.player.data.freebox.FbxResult
import com.source.player.data.freebox.FreeboxError
import com.source.player.data.freebox.api.DellSpeakerDto
import com.source.player.data.freebox.api.DellStateDto
import com.source.player.data.freebox.api.DellTrackDto
import com.source.player.data.preferences.AppPreferences
import java.lang.reflect.Proxy
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Dell's player through media3, against a small stand-in for the server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DellPlayerTest {

    private class FakeDell : DellLink {
        override val isPaired = flowOf(true)
        val sent = mutableListOf<JsonObject>()
        var error: FreeboxError? = null
        private var uid = 0
        private var changed = CompletableDeferred<Unit>()
        var now = DellStateDto(rev = 100, queueRev = 100, speakers = listOf(DellSpeakerDto(X10, "X10", true, false)))
        var tracks = listOf<DellTrackDto>()

        fun change(queue: Boolean = false, edit: DellStateDto.() -> DellStateDto) {
            now = now.edit().let { it.copy(rev = it.rev + 1, queueRev = it.queueRev + if (queue) 1 else 0) }
            changed.complete(Unit)
            changed = CompletableDeferred()
        }

        private fun answer(known: Long?) =
                FbxResult.Ok(if (known == now.queueRev) now else now.copy(queue = tracks))

        override suspend fun playerState(rev: Long?, queueRev: Long?): FbxResult<DellStateDto> {
            error?.let { return FbxResult.Err(it) }
            if (rev == now.rev) changed.await()
            error?.let { return FbxResult.Err(it) }
            return answer(queueRev)
        }

        fun fail(e: FreeboxError) {
            error = e
            changed.complete(Unit)
        }

        override suspend fun playerCommand(body: JsonObject): FbxResult<DellStateDto> {
            sent += body
            error?.let { return FbxResult.Err(it) }
            fun JsonObject.text(k: String) = this[k]?.jsonPrimitive?.content
            fun read(o: JsonObject) = DellTrackDto(++uid, o.text("chemin")!!, o.text("id"), o.text("titre"))
            when (body.text("action")) {
                "connecter" -> change { copy(output = X10, volume = 40, speakers = speakers.map { it.copy(connected = true) }) }
                "deconnecter" -> change { copy(output = null, volume = null, playWhenReady = false, speakers = speakers.map { it.copy(connected = false) }) }
                "file" -> {
                    tracks = body["morceaux"]!!.jsonArray.map { read(it.jsonObject) }
                    val i = body["index"]!!.jsonPrimitive.int
                    change(true) { copy(currentUid = tracks[i].uid, phase = "pret", positionMs = body["position_ms"]!!.jsonPrimitive.long, durationMs = 200_000) }
                }
                "inserer" -> {
                    val at = body["position"]!!.jsonPrimitive.int
                    tracks = tracks.toMutableList().apply { addAll(at, body["morceaux"]!!.jsonArray.map { read(it.jsonObject) }) }
                    change(true) { this }
                }
                "retirer" -> {
                    val gone = body["uids"]!!.jsonArray.map { it.jsonPrimitive.int }
                    tracks = tracks.filter { it.uid !in gone }
                    change(true) { if (tracks.isEmpty()) copy(currentUid = null, phase = "vide") else this }
                }
                "aller" -> change { copy(currentUid = body["uid"]!!.jsonPrimitive.int, positionMs = body["position_ms"]!!.jsonPrimitive.long) }
                "lecture" -> change { copy(playWhenReady = true) }
                "pause", "arret" -> change { copy(playWhenReady = false) }
                "volume" -> change { copy(volume = body["niveau"]!!.jsonPrimitive.int) }
                "repetition" -> change { copy(repeat = body.text("mode")!!) }
                "aleatoire" -> change { copy(shuffle = body["actif"]!!.jsonPrimitive.boolean) }
            }
            return answer(body["file_connue"]?.jsonPrimitive?.long)
        }

        fun actions() = sent.map { it["action"]!!.jsonPrimitive.content }
    }

    private val dell = FakeDell()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var output: DellOutput
    private lateinit var prefs: AppPreferences
    private lateinit var player: DellPlayer
    private val messages = mutableListOf<String>()

    @Before fun setUp() {
        val songs = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SongDao::class.java)) { _, _, _ -> emptyList<Any>() } as SongDao
        prefs = AppPreferences(RuntimeEnvironment.getApplication())
        // The preferences file outlives a test: without this, one ending on the Dell is resumed by the next.
        runBlocking { prefs.setDellOutput(false) }
        output = DellOutput(dell, songs, prefs)
        player = DellPlayer(output, scope)
        scope.launch { output.messages.collect { messages += it } }
        settle()
    }

    @After fun tearDown() = scope.cancel()

    /** Lets background dispatchers finish, then runs what they posted on the main looper. */
    private fun settle() = repeat(25) {
        Thread.sleep(4)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun item(name: String) =
            MediaItem.Builder().setMediaId(name).setUri("fbx://Home Cloud/MUSIQUE/$name.flac")
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build()).build()

    private fun start(vararg names: String, index: Int = 0, position: Long = 0) {
        output.playOn(X10)
        settle()
        player.setMediaItems(names.map { item(it) }, index, position)
        player.prepare()
        player.play()
        settle()
    }

    private fun titles() = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaMetadata.title }

    @Test fun beforeAnyAnswerItIsAnEmptyPlayer() {
        assertEquals(Player.STATE_IDLE, player.playbackState)
        assertEquals(0, player.mediaItemCount)
        assertFalse(output.isActive)
    }

    @Test fun playsAQueueOnTheSpeaker() {
        start("a", "b", "c", index = 1, position = 5_000)
        assertTrue(output.route.value == DellOutput.Route(onDell = true, carry = true))
        assertEquals(listOf("connecter", "file", "lecture"), dell.actions())
        assertTrue(player.isPlaying)
        assertEquals(listOf("a", "b", "c"), titles())
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(200_000L, player.duration)
        assertEquals("fbx://Home Cloud/MUSIQUE/b.flac", player.currentMediaItem!!.localConfiguration!!.uri.toString())
        assertEquals("/Home Cloud/MUSIQUE/a.flac", dell.tracks[0].path)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        assertTrue(player.currentPosition in 7_900..9_500)
    }

    @Test fun nextTracksChangedByTheServerReachTheApp() {
        start("a", "b")
        var transitions = 0
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { transitions++ }
        })
        dell.change { copy(currentUid = dell.tracks[1].uid, positionMs = 0) }
        settle()
        assertEquals("b", player.currentMediaItem!!.mediaMetadata.title)
        assertEquals(1, transitions)
        dell.change { copy(phase = "fini", playWhenReady = false, positionMs = 0) }
        settle()
        assertEquals(Player.STATE_ENDED, player.playbackState)
        dell.change { copy(phase = "attente") }
        settle()
        assertEquals(Player.STATE_BUFFERING, player.playbackState)
    }

    @Test fun editsSkipsAndModes() {
        start("a", "b", "c")
        player.seekToNextMediaItem()
        player.addMediaItem(2, item("x"))
        settle()
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(listOf("a", "b", "x", "c"), titles())
        player.removeMediaItem(0)
        player.repeatMode = Player.REPEAT_MODE_ALL
        player.shuffleModeEnabled = true
        settle()
        assertEquals(listOf("b", "x", "c"), titles())
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertTrue(player.shuffleModeEnabled)
        player.setDeviceVolume(70, 0)
        player.decreaseDeviceVolume(0)
        settle()
        assertEquals(66, player.deviceVolume)
        player.stop()
        player.clearMediaItems()
        settle()
        assertEquals(0, player.mediaItemCount)
        assertNull(player.currentMediaItem)
    }

    @Test fun phoneFilesAreRefused() {
        start("a")
        player.setMediaItem(MediaItem.fromUri("file:///sdcard/x.mp3"))
        settle()
        assertEquals(listOf("a"), titles())
        assertEquals(listOf(DellPlayer.STREAM_ONLY), messages)
    }

    @Test fun lostSpeakerIsToldOnce() {
        start("a")
        dell.change { copy(playWhenReady = false, message = com.source.player.data.freebox.api.DellMessageDto(1, "speaker_lost")) }
        settle()
        dell.change { this }
        settle()
        assertFalse(player.isPlaying)
        assertEquals(listOf("Speaker disconnected: music paused"), messages)
        assertTrue(output.isActive)
    }

    @Test fun aRestartedAppPicksUpTheMusicWithoutTouchingIt() {
        start("a", "b", index = 1)
        dell.sent.clear()
        val songs = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SongDao::class.java)) { _, _, _ -> emptyList<Any>() } as SongDao
        val restarted = DellOutput(dell, songs, prefs)
        val remote = DellPlayer(restarted, scope)
        settle()
        assertEquals(DellOutput.Route(onDell = true, carry = false), restarted.route.value)
        assertTrue(remote.isPlaying)
        assertEquals("b", remote.currentMediaItem!!.mediaMetadata.title)
        // Not in this phone's library: identified by its path, never by a stale database id.
        assertEquals("fbx://Home Cloud/MUSIQUE/b.flac", remote.currentMediaItem!!.mediaId)
        assertEquals(emptyList<String>(), dell.actions())
    }

    @Test fun disconnectingBringsThePhoneBackPaused() {
        start("a")
        output.disconnect(X10)
        settle()
        assertEquals(DellOutput.Route(onDell = false, carry = false), output.route.value)
    }

    @Test fun leavingHomeBringsThePhoneBackAndLeavesTheDellAlone() {
        start("a")
        dell.sent.clear()
        dell.fail(FreeboxError.Api("lan_only"))
        settle()
        assertFalse(output.isActive)
        assertEquals(emptyList<String>(), dell.actions())
        assertEquals(1, messages.size)
    }

    @Test fun unreachableSpeakerStaysOnThePhone() {
        dell.error = FreeboxError.Api("speaker_unreachable")
        output.playOn(X10)
        settle()
        assertFalse(output.isActive)
        assertTrue(output.notice.value!!.startsWith("Speaker out of reach"))
        assertNull(output.busySpeaker.value)
    }

    private companion object {
        const val X10 = "F4:4E:FD:36:C1:F4"
    }
}

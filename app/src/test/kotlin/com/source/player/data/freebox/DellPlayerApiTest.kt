package com.source.player.data.freebox

import com.source.player.data.freebox.api.DellStateDto
import com.source.player.data.freebox.api.FreeboxApiClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DellPlayerApiTest {

    private val base = "https://192.168.1.145:20097/api/v16"
    private var seen: HttpRequestData? = null

    private fun api(answer: String, status: HttpStatusCode = HttpStatusCode.OK) =
        FreeboxApiClient(
            HttpClient(MockEngine { request -> seen = request; respond(answer, status) }) { install(HttpTimeout) },
            Json { ignoreUnknownKeys = true },
        )

    /** Captured from the real service on the Dell. */
    private val playing = """{"success": true, "result": {"rev": 1798470012, "file_rev": 1798470003, "uid": 2,
        "lecture": true, "etat": "pret", "position_ms": 3768, "duree_ms": 182465, "aleatoire": false,
        "repetition": "non", "volume": 20, "sortie": "F4:4E:FD:36:C1:F4",
        "enceintes": [{"adresse": "F4:4E:FD:36:C1:F4", "nom": "X10", "associee": true, "connectee": true}],
        "recherche": false, "message": {"n": 1, "code": "speaker_lost", "detail": ""},
        "file": [{"chemin": "/Home Cloud/MUSIQUE/a.flac", "uid": 1},
                 {"chemin": "/Home Cloud/MUSIQUE/é b.flac", "id": "42", "titre": "B", "uid": 2}]}}"""

    @Test fun readsTheState() = runBlocking {
        val state = (api(playing).playerState(base, "s", null, null) as FbxResult.Ok).value
        assertEquals(1798470012L, state.rev)
        assertEquals(DellStateDto.PHASE_READY, state.phase)
        assertEquals(listOf(1, 2), state.queue!!.map { it.uid })
        assertEquals("fbx://Home Cloud/MUSIQUE/é b.flac", FreeboxPaths.toUrl(state.queue!![1].path))
        assertEquals("X10", state.speakers.single().name)
        assertEquals("speaker_lost", state.message!!.code)
        assertTrue(seen!!.url.parameters.isEmpty())
    }

    @Test fun waitsFromAKnownRevisionAndLeavesTheQueueOut() = runBlocking {
        val answer = """{"success": true, "result": {"rev": 9, "file_rev": 4, "uid": null, "etat": "vide",
            "duree_ms": null, "volume": null, "sortie": null, "message": null}}"""
        val state = (api(answer).playerState(base, "s", 8, 4) as FbxResult.Ok).value
        assertNull(state.queue)
        assertNull(state.output)
        assertEquals("8", seen!!.url.parameters["rev"])
        assertEquals("4", seen!!.url.parameters["file"])
    }

    @Test fun sendsACommandAndKeepsTheErrorCode() = runBlocking {
        val api = api("""{"success": false, "error_code": "lan_only", "msg": "x"}""", HttpStatusCode.Conflict)
        val result = api.playerCommand(base, "s", buildJsonObject { put("action", "lecture") })
        assertEquals(FreeboxError.Api("lan_only", "x"), (result as FbxResult.Err).error)
        assertEquals("$base/lecteur/commande", seen!!.url.toString())
        assertEquals("s", seen!!.headers[FreeboxApiClient.X_FBX_APP_AUTH])
        assertEquals("""{"action":"lecture"}""", seen!!.body.toByteArray().decodeToString())
    }
}

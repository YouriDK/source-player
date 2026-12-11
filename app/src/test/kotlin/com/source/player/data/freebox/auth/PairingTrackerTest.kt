package com.source.player.data.freebox.auth

import com.source.player.data.freebox.FbxResult
import com.source.player.data.freebox.FreeboxError
import com.source.player.data.freebox.api.AuthorizeRequestDto
import com.source.player.data.freebox.api.FreeboxApiClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** The server side of the pairing, as the gateway behaves: statuses, one request per address. */
private class FakeServer {
    var status: String = "pending"
    var failNext = 0
    var authorizeCalls = 0
    var statusCalls = 0
    private var nextTrack = 41

    val http = HttpClient(
        MockEngine { request ->
            val path = request.url.encodedPath
            if (request.method == HttpMethod.Post && path.endsWith("/login/authorize/")) {
                authorizeCalls++
                nextTrack++
                respondJson("""{"success":true,"result":{"app_token":"token-$nextTrack","track_id":$nextTrack}}""")
            } else {
                statusCalls++
                if (failNext > 0) {
                    failNext--
                    throw IOException("network unreachable")
                }
                respondJson("""{"success":true,"result":{"status":"$status","challenge":"c"}}""")
            }
        },
    ) {
        expectSuccess = false
        install(HttpTimeout)
    }

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.respondJson(body: String) =
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
}

private class FakeStore : PairingStore {
    var tokenWrites = 0
    override var appToken: String? = null
        set(value) {
            tokenWrites++
            field = value
        }
    override var pending: PendingPairing? = null
}

class PairingTrackerTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val request = AuthorizeRequestDto("app", "App", "1", "phone")
    private val base = "https://192.168.1.2:20097/api/v16"

    private fun TestScope.tracker(server: FakeServer, store: FakeStore, status: PairingStatus = PairingStatus()) =
        PairingTracker(FreeboxApiClient(server.http, json), store, status) { START_MS + currentTime }

    private suspend fun PairingTracker.begin() =
        (beginOrReuse(request) { FbxResult.Ok(base) } as FbxResult.Ok).value

    @Test
    fun `the request is saved apart from the active token as soon as the server answers`() = runTest {
        val server = FakeServer()
        val store = FakeStore().apply { appToken = "old" }
        val pending = tracker(server, store).begin()
        assertEquals(PendingPairing(42, "token-42", base, START_MS), pending)
        assertEquals(pending, store.pending)
        assertEquals("old", store.appToken)
    }

    @Test
    fun `restart with a request approved meanwhile adopts its token`() = runTest {
        val server = FakeServer()
        val store = FakeStore().apply { appToken = "old" }
        tracker(server, store).begin()
        // The app was killed while the user approved in Telegram: a new tracker, same storage.
        server.status = "granted"
        val status = PairingStatus().also { it.markRejected("old") }
        val afterRestart = tracker(server, store, status)

        assertTrue(afterRestart.adoptIfGranted())

        assertEquals("token-42", store.appToken)
        assertNull(store.pending)
        assertFalse(status.isRejected("token-42"))
    }

    @Test
    fun `restart with the request still pending waits on the same request until it is approved`() = runTest {
        val server = FakeServer()
        val store = FakeStore()
        tracker(server, store).begin()
        val afterRestart = tracker(server, store)

        val resumed = afterRestart.current()!!
        val waiting = async { afterRestart.await(resumed) }
        testScheduler.advanceTimeBy(20_000)
        assertFalse(waiting.isCompleted)
        server.status = "granted"

        assertEquals(PairingTracker.Outcome.Granted, waiting.await())
        assertEquals("token-42", store.appToken)
        assertEquals(1, server.authorizeCalls)
    }

    @Test
    fun `a refused, expired or forgotten request is cleared`() = runTest {
        for ((serverStatus, expected) in listOf(
            "denied" to FreeboxError.PairingDenied,
            "timeout" to FreeboxError.PairingTimeout,
        )) {
            val server = FakeServer().apply { status = serverStatus }
            val store = FakeStore().apply { appToken = "old" }
            val tracker = tracker(server, store)
            val outcome = tracker.await(tracker.begin())
            assertEquals(PairingTracker.Outcome.Failed(expected), outcome)
            assertNull(store.pending)
            assertEquals("old", store.appToken)
        }
        val server = FakeServer().apply { status = "unknown" }
        val store = FakeStore()
        val tracker = tracker(server, store)
        val outcome = tracker.await(tracker.begin())
        assertTrue(outcome is PairingTracker.Outcome.Failed)
        assertNull(store.pending)
        assertNull(store.appToken)
    }

    @Test
    fun `adoptIfGranted leaves a pending request alone and clears a refused one`() = runTest {
        val server = FakeServer()
        val store = FakeStore()
        val tracker = tracker(server, store)
        tracker.begin()
        assertFalse(tracker.adoptIfGranted())
        assertNotNull(store.pending)
        server.status = "denied"
        assertFalse(tracker.adoptIfGranted())
        assertNull(store.pending)
        assertNull(store.appToken)
    }

    @Test
    fun `network errors while waiting are ridden out`() = runTest {
        val server = FakeServer()
        val store = FakeStore()
        val tracker = tracker(server, store)
        val pending = tracker.begin()
        server.failNext = 6
        val waiting = async { tracker.await(pending) }
        // The HTTP engine answers on its own thread: let virtual time and it take turns.
        repeat(200) {
            if (server.statusCalls > 6) return@repeat
            testScheduler.advanceTimeBy(1_000)
            Thread.sleep(5)
        }
        assertFalse(waiting.isCompleted)
        assertTrue(server.statusCalls > 6)
        server.status = "granted"
        assertEquals(PairingTracker.Outcome.Granted, waiting.await())
        assertEquals("token-42", store.appToken)
    }

    @Test
    fun `errors until the request expires end as a timeout and clear it`() = runTest {
        val server = FakeServer().apply { failNext = Int.MAX_VALUE }
        val store = FakeStore()
        val tracker = tracker(server, store)
        val outcome = tracker.await(tracker.begin())
        assertEquals(PairingTracker.Outcome.Failed(FreeboxError.PairingTimeout), outcome)
        assertNull(store.pending)
        assertTrue(currentTime >= PairingTracker.VALIDITY_MS)
    }

    @Test
    fun `a grant seen only after the expiry is still taken`() = runTest {
        val server = FakeServer()
        val store = FakeStore()
        val tracker = tracker(server, store)
        val pending = tracker.begin()
        testScheduler.advanceTimeBy(PairingTracker.VALIDITY_MS + 10_000)
        server.status = "granted"
        assertEquals(PairingTracker.Outcome.Granted, tracker.await(pending))
        assertEquals("token-42", store.appToken)
    }

    @Test
    fun `a request too old is forgotten without asking the server`() = runTest {
        val server = FakeServer().apply { status = "granted" }
        val store = FakeStore().apply { pending = PendingPairing(7, "tok", base, START_MS - 10 * 60_000) }
        val tracker = tracker(server, store)
        assertNull(tracker.current())
        assertFalse(tracker.adoptIfGranted())
        assertNull(store.pending)
        assertEquals(0, server.statusCalls)
        assertNull(store.appToken)
    }

    @Test
    fun `no second request while one is valid, a new one after starting over`() = runTest {
        val server = FakeServer()
        val store = FakeStore()
        val tracker = tracker(server, store)
        val first = tracker.begin()
        val again = tracker.begin()
        val afterRestart = tracker(server, store).begin()
        assertEquals(first, again)
        assertEquals(first, afterRestart)
        assertEquals(1, server.authorizeCalls)

        tracker.abandon()
        val second = tracker.begin()
        assertEquals(2, server.authorizeCalls)
        assertEquals(43, second.trackId)
    }

    @Test
    fun `a new request is made once the old one is decided`() = runTest {
        val server = FakeServer().apply { status = "denied" }
        val store = FakeStore()
        val tracker = tracker(server, store)
        tracker.await(tracker.begin())
        tracker.begin()
        assertEquals(2, server.authorizeCalls)
    }

    @Test
    fun `the token is adopted once however many find the grant`() = runTest {
        val server = FakeServer()
        val store = FakeStore()
        val status = PairingStatus()
        val tracker = tracker(server, store, status)
        val pending = tracker.begin()
        server.status = "granted"
        val results = listOf(
            async { tracker.await(pending) },
            async { tracker.await(pending) },
            async { tracker.adoptIfGranted() },
        )
        assertEquals(PairingTracker.Outcome.Granted, results[0].await())
        assertEquals(PairingTracker.Outcome.Granted, results[1].await())
        results[2].await() // true or false depending on who got there first: never a second adoption
        assertEquals(1, store.tokenWrites)
        assertEquals("token-42", store.appToken)
        assertEquals(1, status.revision.value)
    }

    @Test
    fun `a request abandoned while the answer was coming is not adopted`() = runTest {
        val server = FakeServer().apply { status = "granted" }
        val store = FakeStore().apply { appToken = "old" }
        val tracker = tracker(server, store)
        val pending = tracker.begin()
        tracker.abandon()
        assertTrue(tracker.await(pending) is PairingTracker.Outcome.Failed)
        assertEquals("old", store.appToken)
    }

    @Test
    fun `an error that is not the network's keeps the request`() = runTest {
        val http = HttpClient(
            MockEngine { request ->
                if (request.method == HttpMethod.Post) {
                    respond(
                        """{"success":true,"result":{"app_token":"t","track_id":5}}""",
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                } else {
                    respond(
                        """{"success":false,"error_code":"denied_from_external_ip","msg":"x"}""",
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            },
        ) { install(HttpTimeout) }
        val store = FakeStore()
        val tracker = PairingTracker(FreeboxApiClient(http, json), store, PairingStatus()) { START_MS + testScheduler.currentTime }
        val outcome = tracker.await(tracker.begin())
        assertTrue(outcome is PairingTracker.Outcome.Failed)
        assertNotNull(store.pending)
    }

    private companion object {
        const val START_MS = 1_800_000_000_000L
    }
}

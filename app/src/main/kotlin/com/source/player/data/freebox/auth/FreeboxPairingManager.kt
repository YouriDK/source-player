package com.source.player.data.freebox.auth

import com.source.player.data.freebox.EndpointResolver
import com.source.player.data.freebox.FbxResult
import com.source.player.data.freebox.FreeboxError
import com.source.player.data.freebox.api.AuthorizeRequestDto
import com.source.player.data.preferences.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * Pairing: authorize on the server (the request is approved from Telegram, so the user
 * leaves the app and comes back), wait for the decision, then adopt the app_token. Must
 * run on the home network — the API answers denied_from_external_ip otherwise, which
 * is surfaced as-is. Also used to pair again after the server refused the old token:
 * only the token changes, the music folder, the mode and the library are kept.
 *
 * The request in progress is kept by [PairingTracker], so the wait survives the app going
 * to the background, a network hiccup, or the app being killed: [pair] and [resume] pick
 * up the SAME request instead of making a new one.
 */
class FreeboxPairingManager @Inject constructor(
    private val tracker: PairingTracker,
    private val prefs: AppPreferences,
    private val resolver: EndpointResolver,
) {

    sealed interface PairingEvent {
        data object Discovering : PairingEvent
        data object AwaitingValidation : PairingEvent
        data object Granted : PairingEvent
        data class Failed(val error: FreeboxError) : PairingEvent
    }

    /** True while a request waits for its decision (the screen then resumes it, not restarts). */
    suspend fun hasPending(): Boolean = tracker.hasPending()

    /** The user gave up or starts over: the next [pair] makes a new request. */
    suspend fun abandon() = tracker.abandon()

    /** Starts pairing, or carries on with the request already in progress. */
    fun pair(manualHost: String?): Flow<PairingEvent> = flow {
        emit(PairingEvent.Discovering)
        prefs.saveFreeboxManualHost(manualHost)

        val request = AuthorizeRequestDto(
            appId = FreeboxAppIdentity.APP_ID,
            appName = FreeboxAppIdentity.APP_NAME,
            appVersion = FreeboxAppIdentity.APP_VERSION,
            deviceName = FreeboxAppIdentity.DEVICE_NAME,
        )
        // A request still valid is carried on, never doubled.
        val begun = tracker.beginOrReuse(request) {
            resolver.resolve(forceProbe = true).map { it.base }
        }
        when (begun) {
            is FbxResult.Ok -> emitAll(follow(begun.value))
            is FbxResult.Err -> emit(PairingEvent.Failed(begun.error))
        }
    }

    /** Back in front, or the app starting: carries on with the request in progress, if any. */
    fun resume(): Flow<PairingEvent> = flow {
        tracker.current()?.let { emitAll(follow(it)) }
    }

    private fun follow(pending: PendingPairing): Flow<PairingEvent> = flow {
        emit(PairingEvent.AwaitingValidation)
        when (val outcome = tracker.await(pending)) {
            PairingTracker.Outcome.Granted -> emit(PairingEvent.Granted)
            is PairingTracker.Outcome.Failed -> emit(PairingEvent.Failed(outcome.error))
        }
    }
}

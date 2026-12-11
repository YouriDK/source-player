package com.source.player.data.freebox.auth

import com.source.player.data.freebox.FbxResult
import com.source.player.data.freebox.FreeboxError
import com.source.player.data.freebox.api.AuthorizeRequestDto
import com.source.player.data.freebox.api.FreeboxApiClient
import com.source.player.data.freebox.api.TrackAuthorizationResultDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The pairing request in progress, kept on the phone from the moment the server answers
 * `login/authorize` until it is decided.
 *
 * The request is approved elsewhere (in Telegram, on the server's side) and the user leaves
 * the app to do it, so the wait must not depend on the app staying in front: the track id,
 * the app_token the server handed out, the host and the time are saved at once, apart from
 * the active token. Whoever finds the request later (the pairing screen coming back, the
 * app starting again, a login refused with `invalid_token`) asks the server about it: if it
 * was granted the token is adopted, if it is still pending the wait goes on for THIS
 * request. A second request is only made when none is valid, or when the user starts over.
 *
 * What the server does (passerelle): a request is valid for 300 s; the same address has one
 * request in progress, a new one cancels the old one (`denied`); a granted request keeps
 * answering `granted` for at least an hour after its expiry, so asking late is safe.
 */
@Singleton
class PairingTracker internal constructor(
    private val api: FreeboxApiClient,
    private val store: PairingStore,
    private val status: PairingStatus,
    private val clock: () -> Long,
) {
    @Inject
    constructor(
        api: FreeboxApiClient,
        store: AppTokenStore,
        status: PairingStatus,
    ) : this(api, store, status, System::currentTimeMillis)

    /** How a wait ended. */
    sealed interface Outcome {
        data object Granted : Outcome
        data class Failed(val error: FreeboxError) : Outcome
    }

    private enum class Adoption { ADOPTED, ALREADY, GONE }

    private val adoptMutex = Mutex()

    /** The request in progress if it can still be decided; an older one is forgotten. */
    suspend fun current(): PendingPairing? = withContext(Dispatchers.IO) {
        val pending = store.pending ?: return@withContext null
        if (age(pending) > VALIDITY_MS + GRACE_MS) {
            store.pending = null
            null
        } else {
            pending
        }
    }

    suspend fun hasPending(): Boolean = current() != null

    /**
     * The request in progress when there is a valid one (no second request is ever made
     * while one can still be approved); otherwise a new one, sent to the base URL that
     * [resolveBase] finds.
     */
    suspend fun beginOrReuse(
        request: AuthorizeRequestDto,
        resolveBase: suspend () -> FbxResult<String>,
    ): FbxResult<PendingPairing> {
        current()?.let { return FbxResult.Ok(it) }
        return when (val base = resolveBase()) {
            is FbxResult.Err -> base
            is FbxResult.Ok -> begin(base.value, request)
        }
    }

    /** Sends a new request and saves it before anything else can happen to the app. */
    private suspend fun begin(base: String, request: AuthorizeRequestDto): FbxResult<PendingPairing> =
        when (val outcome = api.authorize(base, request)) {
            is FbxResult.Err -> outcome
            is FbxResult.Ok -> {
                val pending = PendingPairing(outcome.value.trackId, outcome.value.appToken, base, clock())
                // Not cancellable: the server knows the request now, so it must be saved.
                withContext(NonCancellable + Dispatchers.IO) { store.pending = pending }
                FbxResult.Ok(pending)
            }
        }

    /** The user starts over or gives up: the request in progress is forgotten. */
    suspend fun abandon() {
        withContext(NonCancellable + Dispatchers.IO) { store.pending = null }
    }

    /**
     * Waits for the decision on [pending]. Transient network errors are ridden out with a
     * small back-off until the request expires; a request the server refused, or forgot, is
     * cleared. A final check is made after the expiry so a late `granted` is not missed.
     */
    suspend fun await(pending: PendingPairing): Outcome {
        var failures = 0
        while (true) {
            when (val check = check(pending)) {
                is Check.Granted -> return finishGranted(pending)
                is Check.Refused -> {
                    clearIfCurrent(pending)
                    return Outcome.Failed(check.error)
                }
                // Not the network's fault, not the request's either (e.g. away from the home
                // network): the request is kept, it may still be approved.
                is Check.Blocked -> return Outcome.Failed(check.error)
                is Check.Pending, is Check.Unreachable -> {
                    failures = if (check is Check.Unreachable) failures + 1 else 0
                    if (age(pending) > VALIDITY_MS) {
                        clearIfCurrent(pending)
                        return Outcome.Failed(FreeboxError.PairingTimeout)
                    }
                    delay(if (failures == 0) POLL_INTERVAL_MS else backoff(failures))
                }
            }
        }
    }

    /**
     * One question to the server about the request in progress, for the moments the app
     * cannot wait (a login refused with `invalid_token`, no token at all): true when it was
     * granted and its token is now the active one.
     */
    suspend fun adoptIfGranted(): Boolean {
        val pending = current() ?: return false
        return when (val check = check(pending)) {
            is Check.Granted -> finishGranted(pending) is Outcome.Granted
            is Check.Refused -> {
                clearIfCurrent(pending)
                false
            }
            else -> false
        }
    }

    private sealed interface Check {
        data object Granted : Check
        data object Pending : Check
        data class Unreachable(val error: FreeboxError) : Check
        data class Blocked(val error: FreeboxError) : Check
        data class Refused(val error: FreeboxError) : Check
    }

    private suspend fun check(pending: PendingPairing): Check =
        when (val outcome = api.trackAuthorization(pending.base, pending.trackId)) {
            is FbxResult.Err -> when (outcome.error) {
                is FreeboxError.Network, is FreeboxError.Http -> Check.Unreachable(outcome.error)
                else -> Check.Blocked(outcome.error)
            }
            is FbxResult.Ok -> when (val status = outcome.value.status) {
                TrackAuthorizationResultDto.STATUS_PENDING -> Check.Pending
                TrackAuthorizationResultDto.STATUS_GRANTED -> Check.Granted
                TrackAuthorizationResultDto.STATUS_DENIED -> Check.Refused(FreeboxError.PairingDenied)
                TrackAuthorizationResultDto.STATUS_TIMEOUT -> Check.Refused(FreeboxError.PairingTimeout)
                // `unknown` (the server forgot it) or anything new: start over.
                else -> Check.Refused(FreeboxError.Api(code = "authorize_$status"))
            }
        }

    private suspend fun finishGranted(pending: PendingPairing): Outcome = when (adopt(pending)) {
        Adoption.ADOPTED, Adoption.ALREADY -> Outcome.Granted
        // Forgotten while the answer was coming (the user started over): not ours any more.
        Adoption.GONE -> Outcome.Failed(FreeboxError.PairingDenied)
    }

    /** The token becomes the active one exactly once, whoever finds the grant first. */
    private suspend fun adopt(pending: PendingPairing): Adoption = adoptMutex.withLock {
        withContext(NonCancellable + Dispatchers.IO) {
            val saved = store.pending
            when {
                saved?.trackId == pending.trackId -> {
                    store.appToken = saved.appToken
                    store.pending = null
                    status.clear()
                    Adoption.ADOPTED
                }
                store.appToken == pending.appToken -> Adoption.ALREADY
                else -> Adoption.GONE
            }
        }
    }

    private suspend fun clearIfCurrent(pending: PendingPairing) {
        withContext(NonCancellable + Dispatchers.IO) {
            adoptMutex.withLock {
                if (store.pending?.trackId == pending.trackId) store.pending = null
            }
        }
    }

    private fun age(pending: PendingPairing): Long = clock() - pending.createdAtMs

    private fun backoff(failures: Int): Long =
        (POLL_INTERVAL_MS shl (failures - 1).coerceAtMost(3)).coerceAtMost(MAX_BACKOFF_MS)

    companion object {
        /** How long the server keeps a request pending. */
        const val VALIDITY_MS = 300_000L

        /** Margin for the two clocks and the network: a request is still asked about this long after. */
        const val GRACE_MS = 60_000L

        const val POLL_INTERVAL_MS = 1_000L
        const val MAX_BACKOFF_MS = 5_000L
    }
}

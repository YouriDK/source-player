package com.source.player.data.freebox.auth

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers, in memory only, which app token the server refused (`invalid_token` when
 * opening a session). Nothing retries a login that is known to fail: the server counts
 * failed logins per address and blocks the address after a few. The refusal is lifted
 * when a new token is granted (pairing again) or when the app is restarted.
 */
@Singleton
class PairingStatus @Inject constructor() {

    @Volatile
    private var rejectedToken: String? = null

    /** The server does not know [token]: pairing must be redone. */
    fun markRejected(token: String) {
        rejectedToken = token
    }

    fun isRejected(token: String): Boolean = rejectedToken == token

    /** A new token was granted, or the pairing was forgotten. */
    fun clear() {
        rejectedToken = null
    }
}

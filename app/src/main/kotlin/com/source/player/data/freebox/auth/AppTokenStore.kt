package com.source.player.data.freebox.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A pairing request sent to the server and not decided yet. The app_token is the one
 * the server handed out with the request: it only becomes the active token once the
 * server reports the request as granted.
 */
data class PendingPairing(
    val trackId: Int,
    val appToken: String,
    /** API base URL the request was sent to (the one to ask about it again). */
    val base: String,
    val createdAtMs: Long,
)

/** What the pairing code needs from the secure storage (a seam for the unit tests). */
interface PairingStore {
    /** The active app_token. */
    var appToken: String?

    /** The request in progress, kept apart from the active token; null when there is none. */
    var pending: PendingPairing?
}

/**
 * The app_token obtained at pairing, and the pairing request in progress, encrypted at
 * rest with a Keystore-held key. Prefs are opened lazily (first open does disk I/O) —
 * only touch this from a background dispatcher.
 */
@Singleton
class AppTokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : PairingStore {
    private val prefs: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "source_secure",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override var appToken: String?
        get() = prefs.getString(KEY_APP_TOKEN, null)
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_APP_TOKEN) else putString(KEY_APP_TOKEN, value)
            }.apply()
        }

    // Written in one edit and flushed at once (commit): the app may be killed while the
    // user is away approving the request, and the request must survive that.
    override var pending: PendingPairing?
        get() {
            val token = prefs.getString(KEY_PENDING_TOKEN, null) ?: return null
            val base = prefs.getString(KEY_PENDING_BASE, null) ?: return null
            val track = prefs.getInt(KEY_PENDING_TRACK, -1)
            val created = prefs.getLong(KEY_PENDING_CREATED, -1L)
            if (track < 0 || created < 0) return null
            return PendingPairing(track, token, base, created)
        }
        set(value) {
            prefs.edit().apply {
                if (value == null) {
                    remove(KEY_PENDING_TOKEN).remove(KEY_PENDING_BASE)
                        .remove(KEY_PENDING_TRACK).remove(KEY_PENDING_CREATED)
                } else {
                    putString(KEY_PENDING_TOKEN, value.appToken).putString(KEY_PENDING_BASE, value.base)
                        .putInt(KEY_PENDING_TRACK, value.trackId).putLong(KEY_PENDING_CREATED, value.createdAtMs)
                }
            }.commit()
        }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_APP_TOKEN = "app_token"
        const val KEY_PENDING_TOKEN = "pending_app_token"
        const val KEY_PENDING_BASE = "pending_base"
        const val KEY_PENDING_TRACK = "pending_track_id"
        const val KEY_PENDING_CREATED = "pending_created_ms"
    }
}

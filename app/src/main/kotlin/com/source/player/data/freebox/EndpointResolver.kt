package com.source.player.data.freebox

import android.util.Log
import com.source.player.BuildConfig
import com.source.player.data.freebox.api.ApiUrls
import com.source.player.data.freebox.api.FreeboxApiClient
import com.source.player.data.preferences.AppPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Picks the base URL for API calls: the home network first (quick discovery probe,
 * which also refreshes the stored endpoint metadata), the remote domain announced by
 * the server as fallback.
 *
 * Everything is HTTPS: the gateway has no cleartext port for phones. Its certificate
 * comes from a private authority that network_security_config.xml trusts for the local
 * address and for the remote name; the local address is an IP, checked against the
 * certificate's IP subject alternative names.
 */
@Singleton
class EndpointResolver @Inject constructor(
    private val api: FreeboxApiClient,
    private val prefs: AppPreferences,
) {

    data class Endpoint(val base: String, val mode: ConnectionMode)

    @Volatile
    var current: Endpoint? = null
        private set

    /** Duration of the last successful LAN discovery probe. */
    @Volatile
    var lastLatencyMs: Long? = null
        private set

    private val mutex = Mutex()

    suspend fun resolve(forceProbe: Boolean = false): FbxResult<Endpoint> = mutex.withLock {
        if (!forceProbe) current?.let { return it.ok() }

        val snapshot = prefs.freeboxSettings.first()
        val lanHost = ApiUrls.lanHost(snapshot.manualHost)

        val startedAt = System.nanoTime()
        when (val discovery = api.apiVersion(lanHost).also {
            if (it is FbxResult.Ok) lastLatencyMs = (System.nanoTime() - startedAt) / 1_000_000
        }) {
            is FbxResult.Ok -> {
                prefs.saveFreeboxDiscovery(discovery.value)
                val dto = discovery.value
                val base = ApiUrls.apiBase("https", lanHost, null, dto.apiBaseUrl, dto.apiVersion)
                log("LAN endpoint: $base (api_version=${dto.apiVersion}, https_available=${dto.httpsAvailable})")
                Endpoint(base, ConnectionMode.LAN).also { current = it }.ok()
            }
            is FbxResult.Err -> {
                val remoteBase = snapshot.remoteBase()
                if (remoteBase != null) {
                    log("LAN discovery failed (${discovery.error}), falling back to remote: $remoteBase")
                    Endpoint(remoteBase, ConnectionMode.REMOTE).also { current = it }.ok()
                } else {
                    log("LAN discovery failed (${discovery.error}) and no remote config stored")
                    FbxResult.Err(FreeboxError.BoxNotFound)
                }
            }
        }
    }

    fun invalidate() {
        current = null
    }

    private fun log(message: String) {
        if (BuildConfig.DEBUG) Log.i(TAG, message)
    }

    private companion object {
        const val TAG = "SourceFbx"
    }
}

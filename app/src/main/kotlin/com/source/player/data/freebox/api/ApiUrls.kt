package com.source.player.data.freebox.api

object ApiUrls {

    /**
     * The home server's gateway on the local network, "host:port", always over HTTPS.
     * It replaced mafreebox.freebox.fr when the disks left the Freebox.
     */
    const val LAN_HOST = "192.168.1.145:20097"

    /** What the app used before the gateway: a stored or typed value naming it means "no custom host". */
    private const val LEGACY_FREEBOX_HOST = "mafreebox.freebox.fr"

    /** "12.0" → 12. The URL only carries the major version. */
    fun majorVersion(apiVersion: String): Int =
        apiVersion.substringBefore('.').toInt()

    /**
     * Base URL of all API calls, without trailing slash, e.g.
     * "https://192.168.1.145:20097/api/v16" or "https://abcd.fbxos.fr:20097/api/v16".
     * [host] may already carry its port ("host:port"); [port] is for the remote domain.
     */
    fun apiBase(scheme: String, host: String, port: Int?, apiBaseUrl: String, apiVersion: String): String {
        val portPart = if (port != null) ":$port" else ""
        val basePath = apiBaseUrl.trim('/')
        return "$scheme://$host$portPart/$basePath/v${majorVersion(apiVersion)}"
    }

    /**
     * Cleans what a user typed in the host field: no spaces, no scheme, no path,
     * lower case. "https://Host:20097/" gives "host:20097". Null when nothing is left.
     * A host without a port is reached on the HTTPS default (443).
     */
    fun normalizeHost(input: String?): String? {
        val cleaned = input.orEmpty().trim()
            .replace(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "")
            .substringBefore('/')
            .trim()
            .lowercase()
        return cleaned.takeIf { it.isNotEmpty() && ' ' !in it }
    }

    /** The host to probe on the local network: the manual one when set, the gateway otherwise. */
    fun lanHost(manualHost: String?): String {
        val host = normalizeHost(manualHost)
        return if (host == null || host == LEGACY_FREEBOX_HOST) LAN_HOST else host
    }

    /** True when [input] is the same as the default: nothing worth storing as a manual host. */
    fun isDefaultHost(input: String?): Boolean {
        val host = normalizeHost(input)
        return host == null || host == LAN_HOST || host == LEGACY_FREEBOX_HOST
    }

    fun lanBase(discovery: ApiVersionDto, https: Boolean = true, host: String = LAN_HOST): String =
        apiBase(
            scheme = if (https) "https" else "http",
            host = host,
            port = null,
            apiBaseUrl = discovery.apiBaseUrl,
            apiVersion = discovery.apiVersion,
        )

    /** Null when the box has no remote access configured. */
    fun remoteBase(discovery: ApiVersionDto): String? {
        val domain = discovery.apiDomain ?: return null
        val port = discovery.httpsPort ?: return null
        if (!discovery.httpsAvailable) return null
        return apiBase("https", domain, port, discovery.apiBaseUrl, discovery.apiVersion)
    }

    /**
     * GET of a file's bytes, with Range support; [base] is an API base from [apiBase].
     * The base64 path goes into the URL as is (Source never percent-encodes it; the
     * gateway accepts "+", "/" and "=" there, like the Freebox does).
     */
    fun downloadUrl(base: String, pathB64: String): String = "$base/dl/$pathB64"
}

package com.source.player.data.freebox.api

import android.util.Log
import com.source.player.BuildConfig
import com.source.player.data.freebox.FbxResult
import com.source.player.data.freebox.FreeboxError
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.discard
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Thin typed wrapper over the subset of the FreeboxOS HTTP API that Source needs
 * (discovery, pairing, login, fs/ls, /dl/, and the Folders tab's file operations:
 * fs/mkdir, fs/rename, fs/mv + fs/tasks). There is deliberately no fs/rm: deleting
 * from the Folders tab moves files to the music folder's trash instead. Stateless: callers provide the
 * resolved base URL (e.g. "https://192.168.1.145:20097/api/v16") and, where needed,
 * the session token. Session lifecycle lives in FreeboxSessionManager.
 *
 * Uses the dedicated `@Named("freebox")` client (no Logging plugin, so the
 * X-Fbx-App-Auth header is never dumped to logcat). In debug builds failures are
 * logged with the URL and cause (tag SourceFbx); tokens and bodies never are.
 */
@Singleton
class FreeboxApiClient @Inject constructor(
    @Named(FREEBOX_HTTP) private val http: HttpClient,
    private val json: Json,
) {

    /** Unauthenticated discovery; also serves as the LAN reachability probe. */
    suspend fun apiVersion(
        host: String,
        https: Boolean = true,
        timeoutMillis: Long = DISCOVERY_TIMEOUT_MS,
    ): FbxResult<ApiVersionDto> {
        val scheme = if (https) "https" else "http"
        val url = "$scheme://$host/api_version"
        val response = try {
            http.get(url) {
                timeout {
                    requestTimeoutMillis = timeoutMillis
                    connectTimeoutMillis = timeoutMillis
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            return FbxResult.Err(FreeboxError.Network(e))
        }
        if (!response.status.isSuccess()) {
            logHttpFailure(url, response.status.value, null)
            return FbxResult.Err(FreeboxError.Http(response.status.value))
        }
        return try {
            FbxResult.Ok(json.decodeFromString<ApiVersionDto>(response.bodyAsText()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            FbxResult.Err(FreeboxError.Network(e))
        }
    }

    suspend fun authorize(base: String, request: AuthorizeRequestDto): FbxResult<AuthorizeResultDto> =
        envelope("$base/login/authorize/") { url ->
            http.post(url) {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(AuthorizeRequestDto.serializer(), request))
            }
        }

    suspend fun trackAuthorization(base: String, trackId: Int): FbxResult<TrackAuthorizationResultDto> =
        envelope("$base/login/authorize/$trackId") { url -> http.get(url) }

    suspend fun loginChallenge(base: String): FbxResult<LoginResultDto> =
        envelope("$base/login/") { url -> http.get(url) }

    suspend fun openSession(base: String, appId: String, password: String): FbxResult<SessionResultDto> =
        envelope("$base/login/session/") { url ->
            http.post(url) {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SessionRequestDto.serializer(), SessionRequestDto(appId, password)))
            }
        }

    suspend fun ls(
        base: String,
        sessionToken: String,
        pathB64: String,
        onlyFolder: Boolean = false,
        removeHidden: Boolean = false,
        countSubFolder: Boolean = false,
    ): FbxResult<List<FileInfoDto>> {
        val url = "$base/fs/ls/$pathB64"
        val outcome = envelopeNullable<JsonElement>(url) {
            http.get(it) {
                header(X_FBX_APP_AUTH, sessionToken)
                if (onlyFolder) parameter("onlyFolder", 1)
                if (removeHidden) parameter("removeHidden", 1)
                if (countSubFolder) parameter("countSubFolder", 1)
            }
        }
        return when (outcome) {
            is FbxResult.Ok -> try {
                FbxResult.Ok(parseFileList(outcome.value))
            } catch (e: Exception) {
                logTransportFailure(url, e)
                FbxResult.Err(FreeboxError.Network(e))
            }
            is FbxResult.Err -> outcome
        }
    }

    /**
     * fs/ls result shape depends on the firmware generation: the documented v4-era
     * form is a bare array of entries, but API v16 (Freebox Pop) wraps it as
     * {"entries": [...]}. Accept both.
     */
    private fun parseFileList(result: JsonElement?): List<FileInfoDto> = when (result) {
        null, JsonNull -> emptyList()
        is JsonArray -> json.decodeFromJsonElement(fileListSerializer, result)
        is JsonObject -> result["entries"]
            ?.takeIf { it !is JsonNull }
            ?.let { json.decodeFromJsonElement(fileListSerializer, it) }
            ?: emptyList()
        else -> throw SerializationException("Unexpected fs/ls result shape")
    }

    private val fileListSerializer = ListSerializer(FileInfoDto.serializer())

    /**
     * Creates [name] in [parentB64] (synchronous on the box). The result shape is not
     * relied upon: callers rebuild the new path from parent + name.
     */
    suspend fun mkdir(base: String, sessionToken: String, parentB64: String, name: String): FbxResult<Unit> =
        envelopeNullable<JsonElement>("$base/fs/mkdir/") { url ->
            http.post(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(MkdirRequestDto.serializer(), MkdirRequestDto(parentB64, name)))
            }
        }.map { }

    /** Renames in place (synchronous); [newName] is a bare name, not a path. */
    suspend fun rename(base: String, sessionToken: String, pathB64: String, newName: String): FbxResult<Unit> =
        envelopeNullable<JsonElement>("$base/fs/rename/") { url ->
            http.post(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(RenameRequestDto.serializer(), RenameRequestDto(pathB64, newName)))
            }
        }.map { }

    /**
     * Starts an asynchronous move of [filesB64] into the folder [destB64]; returns the
     * task to follow with [fsTask]. The box has no "fail on conflict" mode, so callers
     * check the destination first; [mode] "skip" guarantees a race never overwrites.
     */
    suspend fun mv(
        base: String,
        sessionToken: String,
        filesB64: List<String>,
        destB64: String,
        mode: String = FileOperationRequestDto.MODE_SKIP,
    ): FbxResult<FsTaskDto> =
        envelope("$base/fs/mv/") { url ->
            http.post(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        FileOperationRequestDto.serializer(),
                        FileOperationRequestDto(files = filesB64, dst = destB64, mode = mode),
                    ),
                )
            }
        }

    suspend fun fsTask(base: String, sessionToken: String, taskId: Int): FbxResult<FsTaskDto> =
        envelope("$base/fs/tasks/$taskId") { url ->
            http.get(url) { header(X_FBX_APP_AUTH, sessionToken) }
        }

    /**
     * Forgets a finished task (the box keeps every task until told otherwise). This only
     * drops the task record — it never touches files.
     */
    suspend fun deleteTask(base: String, sessionToken: String, taskId: Int): FbxResult<Unit> =
        envelopeNullable<JsonElement>("$base/fs/tasks/$taskId") { url ->
            http.delete(url) { header(X_FBX_APP_AUTH, sessionToken) }
        }.map { }

    /**
     * State of the server's own player. With [rev], the call waits (25 s at most on the
     * server) until something newer happens; without it, answers at once.
     */
    suspend fun playerState(base: String, sessionToken: String, rev: Long?, queueRev: Long?): FbxResult<DellStateDto> =
        envelope("$base/lecteur/etat") { url ->
            http.get(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                if (rev != null) parameter("rev", rev)
                if (queueRev != null) parameter("file", queueRev)
                timeout {
                    requestTimeoutMillis = PLAYER_STATE_TIMEOUT_MS
                    socketTimeoutMillis = PLAYER_STATE_TIMEOUT_MS
                }
            }
        }

    /** One player command; connecting a speaker can take half a minute. */
    suspend fun playerCommand(base: String, sessionToken: String, body: JsonObject): FbxResult<DellStateDto> =
        envelope("$base/lecteur/commande") { url ->
            http.post(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                contentType(ContentType.Application.Json)
                setBody(body.toString())
                timeout {
                    requestTimeoutMillis = PLAYER_COMMAND_TIMEOUT_MS
                    socketTimeoutMillis = PLAYER_COMMAND_TIMEOUT_MS
                }
            }
        }

    /** Raw file download via /dl/ into memory; the box honours Range requests on this endpoint. */
    suspend fun download(
        base: String,
        sessionToken: String,
        pathB64: String,
        range: LongRange? = null,
    ): FbxResult<ByteArray> {
        val url = ApiUrls.downloadUrl(base, pathB64)
        val response = try {
            http.get(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                header(HttpHeaders.AcceptEncoding, "identity")
                if (range != null) header(HttpHeaders.Range, "bytes=${range.first}-${range.last}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            return FbxResult.Err(FreeboxError.Network(e))
        }
        if (!response.status.isSuccess()) {
            return FbxResult.Err(errorFromBody(url, response))
        }
        return try {
            FbxResult.Ok(response.body())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            FbxResult.Err(FreeboxError.Network(e))
        }
    }

    /**
     * Opens `/dl/<pathB64>` and hands the live [HttpResponse] to [block] while its
     * body is still open, so a proxy can forward status, headers (Content-Range,
     * Content-Length, Content-Type) and `bodyAsChannel()` without buffering. The
     * response is released when [block] returns. [rangeHeader] is forwarded verbatim
     * (e.g. "bytes=1000-"). No overall request timeout applies (a track may stream
     * for minutes); only connect/socket timeouts do.
     *
     * Transport failures are thrown as-is (IOException & co); HTTP errors are NOT
     * mapped — the caller inspects `response.status` (403 = session expired).
     */
    suspend fun <T> openDownloadStream(
        base: String,
        sessionToken: String,
        pathB64: String,
        rangeHeader: String?,
        block: suspend (HttpResponse) -> T,
    ): T {
        val url = ApiUrls.downloadUrl(base, pathB64)
        return try {
            http.prepareGet(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                header(HttpHeaders.AcceptEncoding, "identity")
                if (rangeHeader != null) header(HttpHeaders.Range, rangeHeader)
                timeout { requestTimeoutMillis = Long.MAX_VALUE }
            }.execute { response -> block(response) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            throw e
        }
    }

    /**
     * Reads at most [length] bytes of `/dl/<pathB64>` starting at [offset], streaming
     * the body and releasing the response as soon as enough bytes were read — never
     * buffers the whole file, unlike [download].
     *
     * - 206: the body is the requested slice; a short result means [offset] + [length]
     *   is past the end of the file.
     * - 200 (Range ignored): the body starts at byte 0, so [offset] bytes are skipped
     *   first when that stays within [MAX_RANGE_SKIP_BYTES]; beyond that the call fails
     *   with `FreeboxError.Api("range_not_supported")` rather than pulling megabytes.
     * - 416: [offset] is at/after the end of the file → empty array.
     * - Other non-2xx: mapped like the API errors (403 → auth error, so
     *   FreeboxSessionManager.withSession re-logs in and retries).
     */
    suspend fun readRange(
        base: String,
        sessionToken: String,
        pathB64: String,
        offset: Long,
        length: Int,
    ): FbxResult<ByteArray> {
        require(offset >= 0) { "offset must be >= 0" }
        require(length >= 0) { "length must be >= 0" }
        if (length == 0) return FbxResult.Ok(ByteArray(0))
        val url = ApiUrls.downloadUrl(base, pathB64)
        val last = offset + length - 1
        return try {
            http.prepareGet(url) {
                header(X_FBX_APP_AUTH, sessionToken)
                header(HttpHeaders.AcceptEncoding, "identity")
                header(HttpHeaders.Range, "bytes=$offset-$last")
            }.execute { response ->
                // Leaving execute{} cancels whatever is left of the body (no full drain).
                when {
                    response.status == HttpStatusCode.PartialContent ->
                        FbxResult.Ok(response.bodyAsChannel().readUpTo(length))
                    response.status == HttpStatusCode.RequestedRangeNotSatisfiable ->
                        FbxResult.Ok(ByteArray(0))
                    response.status.isSuccess() -> {
                        if (offset > MAX_RANGE_SKIP_BYTES) {
                            logHttpFailure(url, response.status.value, "range_not_supported")
                            FbxResult.Err(FreeboxError.Api("range_not_supported"))
                        } else {
                            val channel = response.bodyAsChannel()
                            if (offset > 0) channel.discard(offset)
                            FbxResult.Ok(channel.readUpTo(length))
                        }
                    }
                    else -> FbxResult.Err(errorFromBody(url, response))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            FbxResult.Err(FreeboxError.Network(e))
        }
    }

    /** Reads until [max] bytes or end of stream; the result is trimmed to what was read. */
    private suspend fun ByteReadChannel.readUpTo(max: Int): ByteArray {
        val buffer = ByteArray(max)
        var read = 0
        while (read < max) {
            val n = readAvailable(buffer, read, max - read)
            if (n < 0) break
            read += n
        }
        return if (read == max) buffer else buffer.copyOf(read)
    }

    /** Maps a non-2xx response: Freebox envelope error_code when present, bare HTTP status otherwise. */
    private suspend fun errorFromBody(url: String, response: HttpResponse): FreeboxError {
        val status = response.status.value
        val parsed = try {
            json.decodeFromString<FreeboxResponse<JsonElement>>(response.bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val code = parsed?.takeIf { !it.success }?.errorCode
        logHttpFailure(url, status, code)
        return if (code != null) FreeboxError.Api(code, parsed.msg) else FreeboxError.Http(status)
    }

    /** Executes a request and decodes the standard {success, result, error_code, msg} envelope. */
    private suspend inline fun <reified T> envelope(
        url: String,
        crossinline request: suspend (String) -> HttpResponse,
    ): FbxResult<T> = envelopeNullable<T>(url, request).let { outcome ->
        when (outcome) {
            is FbxResult.Ok -> outcome.value
                ?.let { FbxResult.Ok(it) }
                ?: FbxResult.Err(FreeboxError.Api("missing_result"))
            is FbxResult.Err -> outcome
        }
    }

    /** Like [envelope] but tolerates success answers without a result (e.g. empty listings). */
    private suspend inline fun <reified T> envelopeNullable(
        url: String,
        crossinline request: suspend (String) -> HttpResponse,
    ): FbxResult<T?> {
        val response = try {
            request(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            return FbxResult.Err(FreeboxError.Network(e))
        }
        val body = try {
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logTransportFailure(url, e)
            return FbxResult.Err(FreeboxError.Network(e))
        }
        val parsed = try {
            json.decodeFromString<FreeboxResponse<T>>(body)
        } catch (e: Exception) {
            // Not a Freebox envelope: report the transport-level failure.
            return if (!response.status.isSuccess()) {
                logHttpFailure(url, response.status.value, null)
                FbxResult.Err(FreeboxError.Http(response.status.value))
            } else {
                logTransportFailure(url, e)
                FbxResult.Err(FreeboxError.Network(e))
            }
        }
        return if (parsed.success) {
            FbxResult.Ok(parsed.result)
        } else {
            logHttpFailure(url, response.status.value, parsed.errorCode)
            FbxResult.Err(FreeboxError.Api(parsed.errorCode ?: "unknown_error", parsed.msg))
        }
    }

    private fun logTransportFailure(url: String, cause: Exception) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "FAIL $url -> ${cause.javaClass.simpleName}: ${cause.message}")
        }
    }

    private fun logHttpFailure(url: String, status: Int, errorCode: String?) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "FAIL $url -> HTTP $status${errorCode?.let { " error_code=$it" }.orEmpty()}")
        }
    }

    companion object {
        /** Hilt qualifier of the dedicated Freebox HttpClient (see NetworkModule). */
        const val FREEBOX_HTTP = "freebox"
        const val X_FBX_APP_AUTH = "X-Fbx-App-Auth"
        const val DISCOVERY_TIMEOUT_MS = 2_500L

        /** Bytes [readRange] is willing to discard when the box ignores Range (HTTP 200). */
        const val MAX_RANGE_SKIP_BYTES = 1L shl 20
        private const val PLAYER_STATE_TIMEOUT_MS = 40_000L
        private const val PLAYER_COMMAND_TIMEOUT_MS = 65_000L
        private const val TAG = "SourceFbx"
    }
}

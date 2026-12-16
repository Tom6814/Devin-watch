package com.example.data.network

import android.os.Build
import com.example.data.model.ApiVersion
import com.example.data.model.DevinAttachment
import com.example.data.model.DevinConfig
import com.example.data.model.DevinMessage
import com.example.data.model.DevinModelMode
import com.example.data.model.DevinPlaybook
import com.example.data.model.DevinPullRequest
import com.example.data.model.DevinSession
import com.example.data.model.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.TlsVersion
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class DevinApiException(
    val code: Int,
    override val message: String
) : Exception(message)

sealed interface AttachmentFetchResult {
    data class TextPreview(
        val title: String,
        val content: String,
        val contentType: String?,
        val truncated: Boolean
    ) : AttachmentFetchResult

    data class OpenInBrowser(val reason: String? = null) : AttachmentFetchResult
}

class DevinApiClient {

    private val client: OkHttpClient = buildWatchOkHttpClient()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun listSessions(
        config: DevinConfig,
        limit: Int = 25
    ): List<DevinSession> = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val url = if (version == ApiVersion.V3) {
            "$base/v3/organizations/${encode(config.orgId)}/sessions?first=$limit"
        } else {
            "$base/v1/sessions?limit=$limit&offset=0"
        }
        val body = executeJsonRequest(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .get()
                .build()
        )
        parseSessionList(body, version)
    }

    suspend fun fetchSelfOrgId(config: DevinConfig): String? = withContext(Dispatchers.IO) {
        val key = config.apiKey.trim()
        if (key.isEmpty()) throw DevinApiException(401, "API Key not set")
        val base = config.normalizedBaseUrl()
        val body = runCatching {
            executeJsonRequest(
                Request.Builder()
                    .url("$base/v3/self")
                    .header("Authorization", "Bearer $key")
                    .get()
                    .build()
            )
        }.getOrNull()

        if (!body.isNullOrBlank()) {
            val obj = runCatching { JSONObject(body) }.getOrNull()
            if (obj != null) {
                val resolved = listOf("devin_sessions_org_id", "org_id", "primary_billing_org_id")
                    .firstNotNullOfOrNull { field ->
                        obj.optString(field).takeIf { it.isNotBlank() && it != "null" }
                    }
                if (resolved != null) return@withContext resolved
            }
        }
        extractOrgIdFromApkKey(key)
    }

    suspend fun listPlaybooks(config: DevinConfig): List<DevinPlaybook> = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val url = if (version == ApiVersion.V3) {
            "$base/v3/organizations/${encode(config.orgId)}/playbooks?first=50"
        } else {
            "$base/v1/playbooks"
        }
        val body = executeJsonRequest(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .get()
                .build()
        )
        parsePlaybooksEnvelope(body)
    }

    suspend fun getSessionDetail(
        config: DevinConfig,
        sessionId: String
    ): DevinSession = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val encodedId = encode(sessionId)

        if (version == ApiVersion.V3) {
            val orgEncoded = encode(config.orgId)
            coroutineScope {
                val detailDeferred = async {
                    executeJsonRequest(
                        Request.Builder()
                            .url("$base/v3/organizations/$orgEncoded/sessions/$encodedId")
                            .header("Authorization", "Bearer ${config.apiKey.trim()}")
                            .get()
                            .build()
                    )
                }
                val messagesDeferred = async {
                    runCatching {
                        val msgJson = executeJsonRequest(
                            Request.Builder()
                                .url("$base/v3/organizations/$orgEncoded/sessions/$encodedId/messages?first=100")
                                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                                .get()
                                .build()
                        )
                        parseMessagesEnvelope(msgJson)
                    }.getOrNull()
                }
                val attachmentsDeferred = async {
                    runCatching {
                        val attJson = executeJsonRequest(
                            Request.Builder()
                                .url("$base/v3/organizations/$orgEncoded/sessions/$encodedId/attachments")
                                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                                .get()
                                .build()
                        )
                        parseAttachmentsEnvelope(attJson)
                    }.getOrDefault(emptyList())
                }

                val session = parseSessionObject(JSONObject(detailDeferred.await()))
                session.copy(
                    messages = messagesDeferred.await() ?: session.messages,
                    attachments = attachmentsDeferred.await()
                )
            }
        } else {
            coroutineScope {
                val detailDeferred = async {
                    executeJsonRequest(
                        Request.Builder()
                            .url("$base/v1/sessions/$encodedId")
                            .header("Authorization", "Bearer ${config.apiKey.trim()}")
                            .get()
                            .build()
                    )
                }
                val attachmentsDeferred = async {
                    runCatching {
                        val attJson = executeJsonRequest(
                            Request.Builder()
                                .url("$base/v1/sessions/$encodedId/attachments")
                                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                                .get()
                                .build()
                        )
                        parseAttachmentsEnvelope(attJson)
                    }.getOrDefault(emptyList())
                }
                val session = parseSessionObject(JSONObject(detailDeferred.await()))
                session.copy(attachments = attachmentsDeferred.await())
            }
        }
    }

    suspend fun uploadAttachment(
        config: DevinConfig,
        fileName: String,
        mimeType: String?,
        bytes: ByteArray
    ): DevinAttachment = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val url = if (version == ApiVersion.V3) {
            "$base/v3/organizations/${encode(config.orgId)}/attachments"
        } else {
            "$base/v1/attachments"
        }
        val safeName = fileName.trim().ifEmpty { "watch_upload_${System.currentTimeMillis()}" }
        val mediaType = (mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream").toMediaTypeOrNull()
        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", safeName, bytes.toRequestBody(mediaType))
            .build()

        val body = executeJsonRequest(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .post(multipartBody)
                .build()
        )
        parseUploadAttachmentResponse(body, safeName)
    }

    suspend fun fetchAttachmentPreview(
        config: DevinConfig,
        url: String,
        fileNameHint: String? = null,
        contentTypeHint: String? = null
    ): AttachmentFetchResult = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext AttachmentFetchResult.OpenInBrowser("Unsupported scheme")
        }
        val title = fileNameHint?.takeIf { it.isNotBlank() }
            ?: cleanUrl.substringBefore('?').substringBefore('#').substringAfterLast('/').ifBlank { "file" }

        if (isObviouslyNonTextFile(title, contentTypeHint) ||
            isObviouslyNonTextFile(cleanUrl, contentTypeHint)
        ) {
            return@withContext AttachmentFetchResult.OpenInBrowser("Binary or media file")
        }

        val reqBuilder = Request.Builder().url(cleanUrl).get()
        if (config.apiKey.isNotBlank() && shouldAttachAuthHeader(cleanUrl, config.normalizedBaseUrl())) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        executePreviewRequest(reqBuilder.build(), title, cleanUrl)
    }

    private suspend fun executePreviewRequest(
        request: Request,
        title: String,
        url: String
    ): AttachmentFetchResult = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resume(AttachmentFetchResult.OpenInBrowser(e.localizedMessage))
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        if (cont.isActive) {
                            cont.resume(AttachmentFetchResult.OpenInBrowser("HTTP ${res.code}"))
                        }
                        return
                    }
                    val respContentType = res.header("Content-Type")
                    if (isObviouslyNonTextFile(title, respContentType) ||
                        isObviouslyNonTextFile(url, respContentType)
                    ) {
                        if (cont.isActive) {
                            cont.resume(AttachmentFetchResult.OpenInBrowser("Binary content-type"))
                        }
                        return
                    }
                    val bodyStream = res.body?.byteStream()
                    if (bodyStream == null) {
                        if (cont.isActive) {
                            cont.resume(AttachmentFetchResult.OpenInBrowser("Empty body"))
                        }
                        return
                    }
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    var total = 0
                    var truncated = false
                    bodyStream.use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            val remaining = MAX_TEXT_PREVIEW_BYTES - total
                            if (remaining <= 0) {
                                truncated = true
                                break
                            }
                            val toWrite = minOf(read, remaining)
                            out.write(buffer, 0, toWrite)
                            total += toWrite
                            if (read > remaining) {
                                truncated = true
                                break
                            }
                        }
                    }
                    val bytes = out.toByteArray()
                    if (!isReadableTextBytes(bytes)) {
                        if (cont.isActive) {
                            cont.resume(AttachmentFetchResult.OpenInBrowser("Non-text content"))
                        }
                        return
                    }
                    val text = String(bytes, Charsets.UTF_8)
                    val prefix = text.take(512)
                    if (isHtmlWebPage(respContentType, prefix)) {
                        if (cont.isActive) {
                            cont.resume(AttachmentFetchResult.OpenInBrowser("Web page"))
                        }
                        return
                    }
                    if (cont.isActive) {
                        cont.resume(
                            AttachmentFetchResult.TextPreview(
                                title = title,
                                content = text,
                                contentType = respContentType,
                                truncated = truncated
                            )
                        )
                    }
                }
            }
        })
    }

    suspend fun createSession(
        config: DevinConfig,
        prompt: String,
        title: String? = null,
        maxAcuLimit: Int? = null,
        bypassApproval: Boolean = false,
        modelMode: DevinModelMode = DevinModelMode.DEFAULT,
        customModelSlug: String = config.customModelSlug,
        playbookId: String? = null,
        repos: List<String> = emptyList(),
        attachmentUrls: List<String> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val apiMode = config.resolveApiMode(modelMode, customModelSlug)
        val cleanAttachments = attachmentUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val effectivePrompt = formatTextWithAttachments(
            text = prompt,
            attachmentUrls = cleanAttachments,
            version = version,
            defaultIfEmpty = "请查看附件"
        )

        fun buildPayload(includeMode: Boolean): JSONObject = JSONObject().apply {
            put("prompt", effectivePrompt)
            if (!title.isNullOrBlank()) put("title", title.trim())
            if (maxAcuLimit != null && maxAcuLimit > 0) put("max_acu_limit", maxAcuLimit)
            if (includeMode && apiMode != null) put("devin_mode", apiMode)
            if (!playbookId.isNullOrBlank()) put("playbook_id", playbookId.trim())
            if (version == ApiVersion.V3) {
                if (bypassApproval) put("bypass_approval", true)
                val cleanRepos = repos.map { it.trim() }.filter { it.isNotEmpty() }
                if (cleanRepos.isNotEmpty()) {
                    put("repos", JSONArray(cleanRepos))
                }
                if (cleanAttachments.isNotEmpty()) {
                    put("attachment_urls", JSONArray(cleanAttachments))
                }
            }
        }

        val url = if (version == ApiVersion.V3) {
            "$base/v3/organizations/${encode(config.orgId)}/sessions"
        } else {
            "$base/v1/sessions"
        }

        val responseBody = try {
            executeJsonRequest(
                Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer ${config.apiKey.trim()}")
                    .post(buildPayload(includeMode = apiMode != null).toString().toRequestBody(jsonMediaType))
                    .build()
            )
        } catch (err: DevinApiException) {
            // v1 OpenAPI CreateSessionParams does not declare devin_mode; if rejected with 422, retry without it
            if (version == ApiVersion.V1 && err.code == 422 && apiMode != null) {
                executeJsonRequest(
                    Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer ${config.apiKey.trim()}")
                        .post(buildPayload(includeMode = false).toString().toRequestBody(jsonMediaType))
                        .build()
                )
            } else {
                throw err
            }
        }
        val obj = JSONObject(responseBody)
        obj.optString("session_id").ifBlank { obj.optString("id") }
    }

    suspend fun sendMessage(
        config: DevinConfig,
        sessionId: String,
        message: String,
        attachmentUrls: List<String> = emptyList()
    ) = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val encodedId = encode(sessionId)
        val url = if (version == ApiVersion.V3) {
            "$base/v3/organizations/${encode(config.orgId)}/sessions/$encodedId/messages"
        } else {
            "$base/v1/sessions/$encodedId/message"
        }
        val cleanAttachments = attachmentUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val effectiveMessage = formatTextWithAttachments(
            text = message,
            attachmentUrls = cleanAttachments,
            version = version,
            defaultIfEmpty = "请查看附件"
        )
        val payload = JSONObject().apply {
            put("message", effectiveMessage)
            if (version == ApiVersion.V3 && cleanAttachments.isNotEmpty()) {
                put("attachment_urls", JSONArray(cleanAttachments))
            }
        }
        executeJsonRequest(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
        Unit
    }

    suspend fun terminateSession(
        config: DevinConfig,
        sessionId: String
    ) = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        val version = config.resolvedVersion()
        val encodedId = encode(sessionId)
        val url = if (version == ApiVersion.V3) {
            "$base/v3/organizations/${encode(config.orgId)}/sessions/$encodedId"
        } else {
            "$base/v1/sessions/$encodedId"
        }
        executeJsonRequest(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .delete()
                .build()
        )
        Unit
    }

    suspend fun archiveSession(
        config: DevinConfig,
        sessionId: String
    ) = postV3SessionAction(config, sessionId, "archive", "Archive is only supported on v3 API")

    suspend fun unarchiveSession(
        config: DevinConfig,
        sessionId: String
    ) = postV3SessionAction(config, sessionId, "unarchive", "Unarchive is only supported on v3 API")

    suspend fun sleepSession(
        config: DevinConfig,
        sessionId: String
    ) = postV3SessionAction(config, sessionId, "sleep", "Sleep is only supported on v3 API")

    private suspend fun postV3SessionAction(
        config: DevinConfig,
        sessionId: String,
        action: String,
        v1Error: String
    ) = withContext(Dispatchers.IO) {
        validateConfig(config)
        val base = config.normalizedBaseUrl()
        if (config.resolvedVersion() != ApiVersion.V3) {
            throw DevinApiException(400, v1Error)
        }
        val url =
            "$base/v3/organizations/${encode(config.orgId)}/sessions/${encode(sessionId)}/$action"
        executeJsonRequest(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
        )
        Unit
    }

    private fun validateConfig(config: DevinConfig) {
        if (config.apiKey.isBlank()) {
            throw DevinApiException(401, "API Key not set")
        }
        if (config.resolvedVersion() == ApiVersion.V3 && config.orgId.isBlank()) {
            throw DevinApiException(400, "v3 API requires Org ID")
        }
    }

    private suspend fun executeJsonRequest(request: Request): String =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resumeWithException(
                            DevinApiException(-1, e.localizedMessage ?: "Network error")
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val bodyStr = res.body?.string().orEmpty()
                        if (res.isSuccessful) {
                            if (cont.isActive) cont.resume(bodyStr)
                        } else {
                            val detail = extractErrorMessage(res.code, bodyStr)
                            if (cont.isActive) {
                                cont.resumeWithException(DevinApiException(res.code, detail))
                            }
                        }
                    }
                }
            })
        }

    private fun extractErrorMessage(code: Int, body: String): String {
        val parsed = runCatching {
            val trimmed = body.trim()
            if (!trimmed.startsWith("{")) return@runCatching null
            val obj = JSONObject(trimmed)
            val detail: Any? = obj.opt("detail")
            when (detail) {
                is String -> detail
                is JSONArray -> detail.optJSONObject(0)?.optString("msg")
                null -> obj.optString("message").ifBlank { obj.optString("error") }
                else -> obj.optString("message").ifBlank { obj.optString("error") }
            }
        }.getOrNull()

        return when {
            !parsed.isNullOrBlank() -> "$code: $parsed"
            code == 401 -> "401: Invalid API Key"
            code == 403 -> "403: Permission Denied"
            code == 404 -> "404: Not Found"
            code == 429 -> "429: Rate Limited"
            else -> "HTTP $code"
        }
    }

    private fun parseSessionList(raw: String, version: ApiVersion): List<DevinSession> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            when (version) {
                ApiVersion.V3 -> obj.optJSONArray("items") ?: obj.optJSONArray("sessions")
                else -> obj.optJSONArray("sessions") ?: obj.optJSONArray("items")
            } ?: JSONArray()
        }
        val result = ArrayList<DevinSession>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            result.add(parseSessionObject(item))
        }
        return result
    }

    internal fun parseSessionObject(obj: JSONObject): DevinSession {
        val id = obj.optString("session_id").ifBlank {
            obj.optString("devin_id").ifBlank { obj.optString("id") }
        }
        val title = obj.optString("title").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("prompt").take(40).ifBlank { id.take(12) }

        val topStatus = obj.optString("status").takeIf { it.isNotBlank() && it != "null" }
        val statusDetail = obj.optString("status_detail").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("status_enum").takeIf { it.isNotBlank() && it != "null" }

        val rawStatus = statusDetail ?: topStatus ?: "unknown"
        val statusFromDetail = statusDetail?.let { SessionStatus.fromRaw(it) }
            ?.takeIf { it != SessionStatus.UNKNOWN }
        val status = statusFromDetail ?: SessionStatus.fromRaw(topStatus)

        val url = obj.optString("url").takeIf { it.isNotBlank() && it != "null" }
            ?: if (id.isNotBlank()) "https://app.devin.ai/sessions/${id.removePrefix("devin-")}" else null

        val updatedMs = parseTimestampMs(obj.opt("updated_at") ?: obj.opt("created_at"))
        val displayTime = formatShortTime(updatedMs)

        val acus = if (obj.has("acus_consumed") && !obj.isNull("acus_consumed")) {
            obj.optDouble("acus_consumed").takeIf { !it.isNaN() }
        } else null

        val prs = mutableListOf<DevinPullRequest>()
        val prArray = obj.optJSONArray("pull_requests")
        if (prArray != null) {
            for (i in 0 until prArray.length()) {
                val prObj = prArray.optJSONObject(i) ?: continue
                val prUrl = prObj.optString("pr_url").ifBlank { prObj.optString("url") }
                if (prUrl.isNotBlank()) {
                    prs.add(DevinPullRequest(prUrl, prObj.optString("pr_state").ifBlank { null }))
                }
            }
        }
        val singlePrObj = obj.optJSONObject("pull_request")
        val singlePrUrl = singlePrObj?.optString("url")?.takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("pull_request_url").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("pr_url").takeIf { it.isNotBlank() && it != "null" }
        if (!singlePrUrl.isNullOrBlank() && prs.none { it.url == singlePrUrl }) {
            prs.add(DevinPullRequest(singlePrUrl, null))
        }

        val tags = mutableListOf<String>()
        val tagsArr = obj.optJSONArray("tags")
        if (tagsArr != null) {
            for (i in 0 until tagsArr.length()) {
                val t = tagsArr.optString(i)
                if (t.isNotBlank()) tags.add(t)
            }
        }

        val structuredOutput = if (obj.has("structured_output") && !obj.isNull("structured_output")) {
            val rawOut: Any? = obj.opt("structured_output")
            when (rawOut) {
                is JSONObject -> rawOut.toString(2)
                is JSONArray -> rawOut.toString(2)
                null -> null
                else -> rawOut.toString().takeIf { it.isNotBlank() && it != "null" }
            }
        } else null

        val rawMode = obj.optString("devin_mode").takeIf { it.isNotBlank() && it != "null" }
        val modelMode = DevinModelMode.fromApiValue(rawMode)
        val playbookId = obj.optString("playbook_id").takeIf { it.isNotBlank() && it != "null" }
        val messages = parseMessagesArray(obj.optJSONArray("messages"))

        return DevinSession(
            id = id,
            title = title,
            status = status,
            rawStatus = rawStatus,
            rawStatusDetail = statusDetail,
            modelMode = modelMode,
            rawModelMode = rawMode,
            playbookId = playbookId,
            url = url,
            updatedAtMs = updatedMs,
            displayUpdatedAt = displayTime,
            acusConsumed = acus,
            pullRequests = prs,
            tags = tags,
            structuredOutput = structuredOutput,
            messages = messages,
            isArchived = obj.optBoolean("is_archived", false)
        )
    }

    private fun parseMessagesEnvelope(raw: String): List<DevinMessage> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("items") ?: obj.optJSONArray("messages")
        }
        return parseMessagesArray(arr)
    }

    internal fun parseMessagesArray(arr: JSONArray?): List<DevinMessage> {
        if (arr == null) return emptyList()
        val list = ArrayList<DevinMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val text = m.optString("message")
                .ifBlank { m.optString("content") }
                .ifBlank { m.optString("text") }
            if (text.isBlank()) continue
            val sender = m.optString("source")
                .ifBlank { m.optString("sender") }
                .ifBlank { m.optString("type") }
                .ifBlank { m.optString("role") }
                .ifBlank { "devin" }
            val tsMs = parseTimestampMs(m.opt("timestamp") ?: m.opt("created_at"))
            val id = m.optString("event_id")
                .ifBlank { m.optString("message_id") }
                .ifBlank { m.optString("id") }
                .ifBlank { "${i}_${tsMs}_${sender}" }
            list.add(
                DevinMessage(
                    id = id,
                    sender = sender,
                    text = text,
                    timestampMs = tsMs,
                    displayTime = formatClockTime(tsMs)
                )
            )
        }
        if (list.size > 1 &&
            list.all { it.timestampMs > 0L } &&
            list.first().timestampMs > list.last().timestampMs
        ) {
            list.reverse()
        }
        return list
    }

    private fun parseAttachmentsEnvelope(raw: String): List<DevinAttachment> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("items") ?: obj.optJSONArray("attachments")
        } ?: return emptyList()

        val result = ArrayList<DevinAttachment>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (url.isBlank()) continue
            val id = item.optString("attachment_id").ifBlank { "att_$i" }
            val name = item.optString("name").ifBlank { url.substringAfterLast('/').ifBlank { "file" } }
            val contentType = item.optString("content_type").takeIf { it.isNotBlank() && it != "null" }
            val source = item.optString("source").ifBlank { "devin" }
            result.add(DevinAttachment(id = id, name = name, url = url, contentType = contentType, source = source))
        }
        return result
    }

    internal fun parseUploadAttachmentResponse(raw: String, fallbackName: String): DevinAttachment {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val url = obj.optString("url")
                .ifBlank { obj.optString("attachment_url") }
            if (url.isBlank()) {
                throw DevinApiException(500, "Upload response missing attachment URL")
            }
            val id = obj.optString("attachment_id")
                .ifBlank { obj.optString("id") }
                .ifBlank { "att_${System.currentTimeMillis()}" }
            val name = obj.optString("name")
                .takeIf { it.isNotBlank() && it != "null" }
                ?: fallbackName
            val contentType = obj.optString("content_type")
                .takeIf { it.isNotBlank() && it != "null" }
            return DevinAttachment(
                id = id,
                name = name,
                url = url,
                contentType = contentType,
                source = "user"
            )
        }
        val unquotedUrl = trimmed.removeSurrounding("\"").trim()
        if (unquotedUrl.startsWith("http://") || unquotedUrl.startsWith("https://")) {
            return DevinAttachment(
                id = "att_${System.currentTimeMillis()}",
                name = fallbackName,
                url = unquotedUrl,
                contentType = null,
                source = "user"
            )
        }
        throw DevinApiException(500, "Unexpected upload response")
    }

    internal fun formatTextWithAttachments(
        text: String,
        attachmentUrls: List<String>,
        version: ApiVersion,
        defaultIfEmpty: String = "请查看附件"
    ): String {
        val cleanUrls = attachmentUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val baseText = text.trim().ifEmpty { if (cleanUrls.isNotEmpty()) defaultIfEmpty else "" }
        if (cleanUrls.isEmpty() || version == ApiVersion.V3) {
            return baseText
        }
        val attachmentLines = cleanUrls.joinToString("\n") { url -> "ATTACHMENT:\"$url\"" }
        return if (baseText.isEmpty()) attachmentLines else "$baseText\n$attachmentLines"
    }

    internal fun shouldAttemptInAppTextPreview(
        url: String,
        fileNameHint: String? = null,
        contentTypeHint: String? = null
    ): Boolean {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val candidate = fileNameHint?.takeIf { it.isNotBlank() } ?: cleanUrl
        if (isObviouslyNonTextFile(candidate, contentTypeHint) ||
            isObviouslyNonTextFile(cleanUrl, contentTypeHint)
        ) {
            return false
        }
        val ct = contentTypeHint?.lowercase().orEmpty()
        if (ct.contains("text/html") || ct.contains("xhtml")) {
            return false
        }
        if (isKnownTextFileName(candidate) || isKnownTextFileName(cleanUrl)) {
            return true
        }
        if (ct.startsWith("text/") || ct.contains("json") || ct.contains("xml") || ct.contains("javascript")) {
            return true
        }
        if (fileNameHint != null) {
            return true
        }
        return cleanUrl.contains("/attachments/", ignoreCase = true)
    }

    internal fun isKnownTextFileName(nameOrUrl: String): Boolean {
        val cleanPath = nameOrUrl.trim().substringBefore('?').substringBefore('#')
        val lastSegment = cleanPath.substringAfterLast('/').lowercase()
        if (lastSegment in KNOWN_TEXT_FILENAMES) return true
        val ext = lastSegment.substringAfterLast('.', "")
        return ext.isNotEmpty() && ext in KNOWN_TEXT_EXTENSIONS
    }

    internal fun isObviouslyNonTextFile(nameOrUrl: String, contentType: String?): Boolean {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (ct.startsWith("image/") || ct.startsWith("video/") || ct.startsWith("audio/")) {
            return true
        }
        if (ct == "application/pdf" || ct == "application/zip" ||
            ct == "application/gzip" || ct == "application/x-tar" ||
            ct == "application/vnd.android.package-archive"
        ) {
            return true
        }
        val cleanPath = nameOrUrl.trim().substringBefore('?').substringBefore('#')
        val ext = cleanPath.substringAfterLast('/', "").substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext in KNOWN_BINARY_EXTENSIONS
    }

    internal fun isHtmlWebPage(contentType: String?, bodyPrefix: String): Boolean {
        val ct = contentType?.lowercase().orEmpty()
        if (ct.contains("text/html") || ct.contains("application/xhtml")) {
            return true
        }
        val trimmedPrefix = bodyPrefix.trimStart().lowercase()
        return trimmedPrefix.startsWith("<!doctype html") || trimmedPrefix.startsWith("<html")
    }

    internal fun isReadableTextBytes(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sampleLen = minOf(bytes.size, 4096)
        var controlCount = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F && b != 0x1B)) {
                controlCount++
            }
        }
        return controlCount * 10 <= sampleLen
    }

    internal fun shouldAttachAuthHeader(targetUrl: String, baseUrl: String): Boolean {
        return runCatching {
            val targetHost = URI(targetUrl).host?.lowercase().orEmpty()
            val baseHost = URI(baseUrl).host?.lowercase().orEmpty()
            targetHost.isNotEmpty() && (
                targetHost == baseHost ||
                    targetHost == "api.devin.ai" ||
                    targetHost.endsWith(".devin.ai")
                )
        }.getOrDefault(false)
    }

    internal fun parsePlaybooksEnvelope(raw: String): List<DevinPlaybook> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("items") ?: obj.optJSONArray("playbooks")
        } ?: return emptyList()

        val result = ArrayList<DevinPlaybook>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("playbook_id").ifBlank { item.optString("id") }
            if (id.isBlank()) continue
            val title = item.optString("title").ifBlank { id.take(12) }
            val macro = item.optString("macro").takeIf { it.isNotBlank() && it != "null" }
            val body = item.optString("body").takeIf { it != "null" }.orEmpty()
            result.add(DevinPlaybook(id = id, title = title, macro = macro, body = body))
        }
        return result
    }

    internal fun extractOrgIdFromApkKey(apiKey: String): String? {
        val trimmed = apiKey.trim()
        if (!trimmed.startsWith("apk_user_")) return null
        val encodedPart = trimmed.removePrefix("apk_user_")
        return runCatching {
            val decoded = String(decodeBase64Bytes(encodedPart), Charsets.UTF_8)
            // Format: user-<hex>_org-<hex>:<secret>
            val beforeColon = decoded.substringBefore(':')
            val orgIdx = beforeColon.indexOf("org-")
            if (orgIdx >= 0) beforeColon.substring(orgIdx).takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    private fun decodeBase64Bytes(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val clean = input.replace('-', '+').replace('_', '/').filter { it != '\n' && it != '\r' && it != ' ' }
        val out = ArrayList<Byte>((clean.length * 3) / 4)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            if (ch == '=') break
            val v = alphabet.indexOf(ch)
            if (v < 0) continue
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer ushr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    private fun parseTimestampMs(raw: Any?): Long {
        return when (raw) {
            is Number -> {
                val v = raw.toLong()
                if (v in 1L..9_999_999_999L) v * 1000L else v
            }
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty() || trimmed == "null") return 0L
                trimmed.toLongOrNull()?.let { v ->
                    return if (v in 1L..9_999_999_999L) v * 1000L else v
                }
                parseIso8601(trimmed)
            }
            else -> 0L
        }
    }

    internal fun parseIso8601(value: String): Long {
        val match = ISO_REGEX.matchEntire(value.trim()) ?: return 0L
        return runCatching {
            val year = match.groupValues[1].toInt()
            val month = match.groupValues[2].toInt() - 1
            val day = match.groupValues[3].toInt()
            val hour = match.groupValues[4].toInt()
            val minute = match.groupValues[5].toInt()
            val second = match.groupValues[6].toInt()
            val fracRaw = match.groupValues[7]
            val millis = if (fracRaw.isEmpty()) {
                0
            } else {
                fracRaw.padEnd(3, '0').take(3).toInt()
            }
            val tz = match.groupValues[8]
            val offsetMs = when {
                tz.isEmpty() || tz == "Z" || tz == "z" -> 0L
                else -> {
                    val sign = if (tz[0] == '-') -1L else 1L
                    val digits = tz.substring(1).replace(":", "")
                    val offHours = digits.take(2).toIntOrNull() ?: 0
                    val offMins = digits.drop(2).take(2).toIntOrNull() ?: 0
                    sign * ((offHours * 60L) + offMins) * 60_000L
                }
            }
            val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(year, month, day, hour, minute, second)
                set(Calendar.MILLISECOND, millis)
            }
            cal.timeInMillis - offsetMs
        }.getOrDefault(0L)
    }

    companion object {
        private const val MAX_TEXT_PREVIEW_BYTES = 262_144

        private val KNOWN_TEXT_EXTENSIONS = setOf(
            "txt", "md", "markdown", "log", "json", "jsonl", "yaml", "yml",
            "xml", "csv", "tsv", "kt", "kts", "java", "py", "ts", "tsx",
            "js", "jsx", "mjs", "cjs", "c", "cpp", "cc", "h", "hpp", "rs",
            "go", "rb", "php", "sh", "bash", "zsh", "ps1", "sql", "toml",
            "ini", "cfg", "conf", "env", "properties", "gradle", "diff",
            "patch", "css", "scss", "less", "svg", "dockerfile", "makefile"
        )

        private val KNOWN_TEXT_FILENAMES = setOf(
            "readme", "license", "changelog", "dockerfile", "makefile", ".gitignore", ".env", ".env.example"
        )

        private val KNOWN_BINARY_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "heic", "avif",
            "pdf", "zip", "tar", "gz", "tgz", "7z", "rar", "bz2", "xz",
            "apk", "aab", "jar", "so", "dex", "exe", "dll", "bin",
            "mp4", "mov", "mkv", "webm", "avi", "mp3", "wav", "ogg", "m4a", "flac",
            "woff", "woff2", "ttf", "otf", "doc", "docx", "xls", "xlsx", "ppt", "pptx"
        )

        private val ISO_REGEX = Regex(
            """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.(\d+))?(Z|z|[+-]\d{2}:?\d{2})?$"""
        )
    }

    private fun formatShortTime(tsMs: Long): String {
        if (tsMs <= 0L) return "--"
        val diffSec = ((System.currentTimeMillis() - tsMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "${diffSec}s"
            diffSec < 3600L -> "${diffSec / 60L}m"
            diffSec < 86400L -> "${diffSec / 3600L}h"
            else -> "${diffSec / 86400L}d"
        }
    }

    private fun formatClockTime(tsMs: Long): String {
        if (tsMs <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(tsMs))
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")

    private fun buildWatchOkHttpClient(): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(3, 60, TimeUnit.SECONDS))

        if (Build.VERSION.SDK_INT in 16..22) {
            runCatching {
                val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                tmf.init(null as KeyStore?)
                val trustManagers = tmf.trustManagers
                val x509 = trustManagers.firstOrNull { it is X509TrustManager } as? X509TrustManager
                    ?: return@runCatching
                val sslContext = SSLContext.getInstance("TLSv1.2")
                sslContext.init(null, arrayOf(x509), null)
                builder.sslSocketFactory(Tls12SocketFactory(sslContext.socketFactory), x509)
                val modern = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                    .tlsVersions(TlsVersion.TLS_1_2)
                    .build()
                builder.connectionSpecs(listOf(modern, ConnectionSpec.COMPATIBLE_TLS))
            }
        }
        return builder.build()
    }

    private class Tls12SocketFactory(
        private val delegate: SSLSocketFactory
    ) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
            patch(delegate.createSocket(s, host, port, autoClose))

        override fun createSocket(host: String, port: Int): Socket =
            patch(delegate.createSocket(host, port))

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            patch(delegate.createSocket(host, port, localHost, localPort))

        override fun createSocket(host: InetAddress, port: Int): Socket =
            patch(delegate.createSocket(host, port))

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            patch(delegate.createSocket(address, port, localAddress, localPort))

        private fun patch(socket: Socket): Socket {
            if (socket is SSLSocket) {
                socket.enabledProtocols = arrayOf("TLSv1.2")
            }
            return socket
        }
    }
}

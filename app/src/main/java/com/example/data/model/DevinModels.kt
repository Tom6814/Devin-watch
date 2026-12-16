package com.example.data.model

enum class ApiVersion(val label: String) {
    AUTO("Auto"),
    V3("v3"),
    V1("v1")
}

enum class DevinModelMode(
    val apiValue: String?,
    val displayName: String,
    val shortLabel: String,
    val hint: String,
    val isPreview: Boolean = false
) {
    DEFAULT(null, "默认", "默认", "沿用账号默认"),
    NORMAL("normal", "Normal", "Normal", "标准长程规划"),
    FAST("fast", "Fast", "Fast", "高速响应"),
    LITE("lite", "Lite", "Lite", "轻量省算力"),
    FUSION("fusion", "Fusion", "Fusion", "多模型协同"),
    ULTRA("ultra", "Ultra", "Ultra", "旗舰深推理"),
    FAST_ULTRA("fast-ultra", "Fast Ultra", "F-Ultra", "旗舰高速"),
    SWE_2_MEDIUM("swe-2-medium", "SWE-2 Med", "SWE-2M", "Preview 中推理", isPreview = true),
    SWE_2_HIGH("swe-2-high", "SWE-2 High", "SWE-2H", "Preview 高推理", isPreview = true),
    SWE_2_MAX("swe-2-max", "SWE-2 Max", "SWE-2X", "Preview 极限", isPreview = true),
    CUSTOM(null, "自定义", "Custom", "输入 Preview ID", isPreview = true);

    companion object {
        fun fromApiValue(raw: String?): DevinModelMode {
            val norm = raw?.trim()?.lowercase().orEmpty()
            if (norm.isEmpty()) return DEFAULT
            return entries.firstOrNull { it.apiValue == norm } ?: CUSTOM
        }

        fun fromStoredName(name: String?): DevinModelMode {
            return runCatching { valueOf(name.orEmpty()) }.getOrDefault(DEFAULT)
        }
    }
}

enum class SessionStatus {
    WORKING,
    BLOCKED,
    FINISHED,
    PAUSED,
    STOPPED,
    ERROR,
    UNKNOWN;

    val isActive: Boolean
        get() = this == WORKING || this == BLOCKED

    companion object {
        fun fromRaw(raw: String?): SessionStatus {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return when (normalized) {
                "working", "running", "new", "claimed", "initializing", "resuming",
                "resume_requested", "resume_requested_frontend", "resumed",
                "in_progress", "active" -> WORKING

                "blocked", "waiting", "waiting_for_user", "waiting_for_approval",
                "awaiting_approval", "needs_input" -> BLOCKED

                "finished", "completed", "done", "success", "exit" -> FINISHED

                "paused", "suspended", "suspend", "sleeping", "inactivity",
                "user_request", "suspend_requested", "suspend_requested_frontend" -> PAUSED

                "stopped", "terminated", "cancelled", "canceled", "expired", "archived" -> STOPPED

                "error", "failed", "failure", "usage_limit_exceeded", "out_of_credits",
                "out_of_quota", "no_quota_allocation", "payment_declined",
                "org_usage_limit_exceeded", "user_usage_limit_exceeded",
                "total_session_limit_exceeded", "contract_expired" -> ERROR

                else -> UNKNOWN
            }
        }
    }
}

data class DevinConfig(
    val apiKey: String = "",
    val orgId: String = "",
    val baseUrl: String = DEFAULT_BASE_URL,
    val apiVersion: ApiVersion = ApiVersion.AUTO,
    val pollIntervalSeconds: Int = 15,
    val fontScale: Float = 1.0f,
    val defaultModel: DevinModelMode = DevinModelMode.DEFAULT,
    val customModelSlug: String = "",
    val savedCustomModels: List<String> = emptyList()
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && (resolvedVersion() == ApiVersion.V1 || orgId.isNotBlank())

    fun resolvedVersion(): ApiVersion {
        return when (apiVersion) {
            ApiVersion.V1 -> ApiVersion.V1
            ApiVersion.V3 -> ApiVersion.V3
            ApiVersion.AUTO -> {
                val trimmed = apiKey.trim()
                when {
                    trimmed.startsWith("apk_") -> ApiVersion.V1
                    trimmed.startsWith("cog_") -> ApiVersion.V3
                    orgId.isNotBlank() -> ApiVersion.V3
                    else -> ApiVersion.V1
                }
            }
        }
    }

    fun resolveApiMode(
        mode: DevinModelMode = defaultModel,
        overrideCustomSlug: String = customModelSlug
    ): String? {
        return when (mode) {
            DevinModelMode.CUSTOM -> overrideCustomSlug.trim().takeIf { it.isNotEmpty() }
            else -> mode.apiValue
        }
    }

    fun withSavedCustomModel(slug: String): DevinConfig {
        val clean = slug.trim()
        if (clean.isEmpty()) return this
        val updated = listOf(clean) + savedCustomModels.filter { !it.equals(clean, ignoreCase = true) }
        return copy(
            defaultModel = DevinModelMode.CUSTOM,
            customModelSlug = clean,
            savedCustomModels = updated.take(12)
        )
    }

    fun withoutSavedCustomModel(slug: String): DevinConfig {
        val clean = slug.trim()
        val updated = savedCustomModels.filterNot { it.equals(clean, ignoreCase = true) }
        val nextSlug = if (customModelSlug.trim().equals(clean, ignoreCase = true)) {
            updated.firstOrNull().orEmpty()
        } else {
            customModelSlug
        }
        return copy(
            customModelSlug = nextSlug,
            savedCustomModels = updated
        )
    }

    fun normalizedBaseUrl(): String {
        val cleaned = baseUrl.trim().trimEnd('/')
        return if (cleaned.isEmpty()) DEFAULT_BASE_URL else cleaned
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.devin.ai"
    }
}

data class DevinPullRequest(
    val url: String,
    val state: String? = null
)

data class DevinAttachment(
    val id: String,
    val name: String,
    val url: String,
    val contentType: String? = null,
    val source: String = "devin"
)

data class DevinPlaybook(
    val id: String,
    val title: String,
    val macro: String? = null,
    val body: String = ""
)

data class DevinMessage(
    val id: String,
    val sender: String,
    val text: String,
    val timestampMs: Long,
    val displayTime: String
) {
    val isFromUser: Boolean
        get() {
            val s = sender.lowercase()
            return s == "user" ||
                s == "user_message" ||
                s == "initial_user_message" ||
                s == "human"
        }
}

data class DevinSession(
    val id: String,
    val title: String,
    val status: SessionStatus,
    val rawStatus: String,
    val rawStatusDetail: String? = null,
    val modelMode: DevinModelMode = DevinModelMode.DEFAULT,
    val rawModelMode: String? = null,
    val playbookId: String? = null,
    val url: String? = null,
    val updatedAtMs: Long = 0L,
    val displayUpdatedAt: String = "",
    val acusConsumed: Double? = null,
    val pullRequests: List<DevinPullRequest> = emptyList(),
    val attachments: List<DevinAttachment> = emptyList(),
    val tags: List<String> = emptyList(),
    val structuredOutput: String? = null,
    val messages: List<DevinMessage> = emptyList(),
    val isArchived: Boolean = false
) {
    val isAwaitingApproval: Boolean
        get() = rawStatusDetail.equals("waiting_for_approval", ignoreCase = true)

    fun effectiveModelLabel(): String? {
        return when {
            modelMode == DevinModelMode.CUSTOM && !rawModelMode.isNullOrBlank() -> rawModelMode
            modelMode != DevinModelMode.DEFAULT && modelMode != DevinModelMode.CUSTOM -> modelMode.shortLabel
            else -> null
        }
    }
}

package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DemoSessionProvider
import com.example.data.model.ApiVersion
import com.example.data.model.DevinConfig
import com.example.data.model.DevinMessage
import com.example.data.model.DevinModelMode
import com.example.data.model.DevinPlaybook
import com.example.data.model.DevinSession
import com.example.data.model.SessionStatus
import com.example.data.network.DevinApiClient
import com.example.data.prefs.ConfigStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface WatchScreen {
    data object Dashboard : WatchScreen
    data class SessionDetail(val sessionId: String) : WatchScreen
    data object NewTask : WatchScreen
    data object Settings : WatchScreen
}

enum class SessionFilter {
    ALL,
    ACTIVE,
    BLOCKED;

    fun next(): SessionFilter = when (this) {
        ALL -> ACTIVE
        ACTIVE -> BLOCKED
        BLOCKED -> ALL
    }
}

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val message: String) : ConnectionTestState
    data class Error(val message: String) : ConnectionTestState
}

data class WatchUiState(
    val currentScreen: WatchScreen = WatchScreen.Dashboard,
    val config: DevinConfig = DevinConfig(),
    val sessions: List<DevinSession> = emptyList(),
    val filter: SessionFilter = SessionFilter.ALL,
    val isLoadingSessions: Boolean = false,
    val errorMessage: String? = null,
    val selectedSession: DevinSession? = null,
    val isLoadingDetail: Boolean = false,
    val isSendingMessage: Boolean = false,
    val isActionInFlight: Boolean = false,
    val isCreatingSession: Boolean = false,
    val connectionTestState: ConnectionTestState = ConnectionTestState.Idle,
    val isDemoMode: Boolean = false,
    val toastMessage: String? = null,
    val playbooks: List<DevinPlaybook> = emptyList(),
    val isLoadingPlaybooks: Boolean = false,
    val isDetectingOrg: Boolean = false
) {
    val filteredSessions: List<DevinSession>
        get() = when (filter) {
            SessionFilter.ALL -> sessions
            SessionFilter.ACTIVE -> sessions.filter { it.status.isActive }
            SessionFilter.BLOCKED -> sessions.filter { it.status == SessionStatus.BLOCKED }
        }

    val activeCount: Int
        get() = sessions.count { it.status.isActive }

    val blockedCount: Int
        get() = sessions.count { it.status == SessionStatus.BLOCKED }
}

class DevinWatchViewModel(application: Application) : AndroidViewModel(application) {

    private val configStore = ConfigStore(application)
    private val apiClient = DevinApiClient()

    private val _uiState = MutableStateFlow(
        WatchUiState(config = configStore.loadConfig())
    )
    val uiState: StateFlow<WatchUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    init {
        if (_uiState.value.config.isConfigured) {
            refreshSessions()
        }
        startSmartPolling()
    }

    fun navigateTo(screen: WatchScreen) {
        _uiState.update { it.copy(currentScreen = screen, errorMessage = null) }
        when (screen) {
            WatchScreen.Dashboard -> if (_uiState.value.config.isConfigured) refreshSessions(silent = true)
            is WatchScreen.SessionDetail -> openSessionDetail(screen.sessionId)
            WatchScreen.NewTask -> loadPlaybooks()
            WatchScreen.Settings -> _uiState.update { it.copy(connectionTestState = ConnectionTestState.Idle) }
        }
    }

    fun navigateBack() {
        _uiState.update {
            it.copy(
                currentScreen = WatchScreen.Dashboard,
                selectedSession = null,
                errorMessage = null
            )
        }
        if (_uiState.value.config.isConfigured) {
            refreshSessions(silent = true)
        }
    }

    fun cycleFilter() {
        _uiState.update { it.copy(filter = it.filter.next()) }
    }

    fun selectFilter(filter: SessionFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun enterDemoMode() {
        val demo = DemoSessionProvider.sampleSessions()
        val demoPlaybooks = DemoSessionProvider.samplePlaybooks()
        _uiState.update {
            it.copy(
                isDemoMode = true,
                sessions = demo,
                playbooks = demoPlaybooks,
                errorMessage = null,
                toastMessage = "已进入模拟预览"
            )
        }
    }

    fun exitDemoMode() {
        _uiState.update {
            it.copy(
                isDemoMode = false,
                sessions = emptyList(),
                playbooks = emptyList(),
                selectedSession = null,
                currentScreen = WatchScreen.Dashboard,
                errorMessage = null
            )
        }
        if (_uiState.value.config.isConfigured) {
            refreshSessions()
        }
    }

    fun loadPlaybooks() {
        if (_uiState.value.isDemoMode) {
            _uiState.update {
                it.copy(playbooks = DemoSessionProvider.samplePlaybooks(), isLoadingPlaybooks = false)
            }
            return
        }
        val cfg = _uiState.value.config
        if (!cfg.isConfigured) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPlaybooks = true) }
            runCatching { apiClient.listPlaybooks(cfg) }
                .onSuccess { list ->
                    _uiState.update { it.copy(playbooks = list, isLoadingPlaybooks = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingPlaybooks = false) }
                }
        }
    }

    fun detectOrgId(draftConfig: DevinConfig, onSuccess: (String) -> Unit) {
        if (draftConfig.apiKey.isBlank()) {
            _uiState.update {
                it.copy(connectionTestState = ConnectionTestState.Error("请先输入 API Key"))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDetectingOrg = true) }
            runCatching { apiClient.fetchSelfOrgId(draftConfig) }
                .onSuccess { detected ->
                    _uiState.update { it.copy(isDetectingOrg = false) }
                    if (!detected.isNullOrBlank()) {
                        onSuccess(detected)
                        _uiState.update {
                            it.copy(toastMessage = "已识别 Org: ${detected.take(14)}")
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                connectionTestState = ConnectionTestState.Error(
                                    "未能自动识别 Org ID，请手动填写"
                                )
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDetectingOrg = false,
                            connectionTestState = ConnectionTestState.Error(err.message ?: "识别失败")
                        )
                    }
                }
        }
    }

    fun refreshSessions(silent: Boolean = false) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { it.copy(toastMessage = "模拟数据已刷新") }
            return
        }
        val cfg = _uiState.value.config
        if (!cfg.isConfigured) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoadingSessions = true, errorMessage = null) }
            }
            runCatching { apiClient.listSessions(cfg) }
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            sessions = list,
                            isLoadingSessions = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingSessions = false,
                            errorMessage = if (silent && it.sessions.isNotEmpty()) null else (err.message ?: "加载失败")
                        )
                    }
                }
        }
    }

    fun openSessionDetail(sessionId: String, silent: Boolean = false) {
        if (_uiState.value.isDemoMode) {
            val found = _uiState.value.sessions.find { it.id == sessionId }
            _uiState.update {
                it.copy(
                    currentScreen = WatchScreen.SessionDetail(sessionId),
                    selectedSession = found,
                    isLoadingDetail = false,
                    errorMessage = null
                )
            }
            return
        }
        val cfg = _uiState.value.config
        if (!cfg.isConfigured) return
        val cached = _uiState.value.sessions.find { it.id == sessionId }
        _uiState.update {
            it.copy(
                currentScreen = WatchScreen.SessionDetail(sessionId),
                selectedSession = it.selectedSession?.takeIf { s -> s.id == sessionId } ?: cached,
                isLoadingDetail = !silent,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            runCatching { apiClient.getSessionDetail(cfg, sessionId) }
                .onSuccess { detail ->
                    _uiState.update { state ->
                        val updatedList = state.sessions.map { if (it.id == detail.id) detail else it }
                        state.copy(
                            selectedSession = detail,
                            sessions = updatedList,
                            isLoadingDetail = false,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingDetail = false,
                            errorMessage = err.message ?: "详情加载失败"
                        )
                    }
                }
        }
    }

    fun sendMessage(sessionId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value.isDemoMode) {
            val now = System.currentTimeMillis()
            val userMsg = DevinMessage("demo_u_$now", "user_message", trimmed, now, "刚刚")
            val replyMsg = DevinMessage(
                "demo_d_${now + 1}",
                "devin_message",
                "（模拟响应）已收到指令“$trimmed”，正在继续处理当前会话任务。",
                now + 1,
                "刚刚"
            )
            _uiState.update { state ->
                val updatedSessions = state.sessions.map { s ->
                    if (s.id == sessionId) {
                        s.copy(
                            status = SessionStatus.WORKING,
                            rawStatus = "working",
                            displayUpdatedAt = "刚刚",
                            messages = s.messages + userMsg + replyMsg
                        )
                    } else s
                }
                state.copy(
                    sessions = updatedSessions,
                    selectedSession = updatedSessions.find { it.id == sessionId },
                    toastMessage = "已发送（模拟）"
                )
            }
            return
        }
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingMessage = true, errorMessage = null) }
            runCatching { apiClient.sendMessage(cfg, sessionId, trimmed) }
                .onSuccess {
                    _uiState.update { it.copy(isSendingMessage = false, toastMessage = "已发送") }
                    openSessionDetail(sessionId, silent = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSendingMessage = false,
                            errorMessage = err.message ?: "发送失败"
                        )
                    }
                }
        }
    }

    fun createSession(
        prompt: String,
        title: String?,
        maxAcuLimit: Int?,
        bypassApproval: Boolean,
        modelMode: DevinModelMode = _uiState.value.config.defaultModel,
        customModelSlug: String = _uiState.value.config.customModelSlug,
        playbookId: String? = null,
        repos: List<String> = emptyList()
    ) {
        if (prompt.isBlank()) return
        val resolvedModeLabel = if (modelMode == DevinModelMode.CUSTOM && customModelSlug.isNotBlank()) {
            customModelSlug.trim()
        } else {
            modelMode.displayName
        }
        val resolvedShort = if (modelMode == DevinModelMode.CUSTOM && customModelSlug.isNotBlank()) {
            customModelSlug.trim()
        } else {
            modelMode.shortLabel
        }
        val currentCfg = _uiState.value.config
        if (modelMode == DevinModelMode.CUSTOM && customModelSlug.isNotBlank()) {
            val updatedCfg = currentCfg.withSavedCustomModel(customModelSlug)
            configStore.saveConfig(updatedCfg)
            _uiState.update { it.copy(config = updatedCfg) }
        }
        if (_uiState.value.isDemoMode) {
            val now = System.currentTimeMillis()
            val newId = "devin-demo-${now % 100000}"
            val newSession = DevinSession(
                id = newId,
                title = title?.takeIf { it.isNotBlank() } ?: prompt.trim().take(28),
                status = SessionStatus.WORKING,
                rawStatus = "working",
                rawStatusDetail = "working",
                modelMode = modelMode,
                rawModelMode = _uiState.value.config.resolveApiMode(modelMode, customModelSlug),
                playbookId = playbookId,
                displayUpdatedAt = "刚刚",
                acusConsumed = 0.1,
                messages = listOf(
                    DevinMessage("demo_init_$now", "initial_user_message", prompt.trim(), now, "刚刚"),
                    DevinMessage(
                        "demo_ack_$now",
                        "devin",
                        "（模拟 · $resolvedModeLabel）会话已初始化，正在分析代码仓库…",
                        now + 1,
                        "刚刚"
                    )
                )
            )
            _uiState.update { state ->
                state.copy(
                    sessions = listOf(newSession) + state.sessions,
                    selectedSession = newSession,
                    currentScreen = WatchScreen.SessionDetail(newId),
                    toastMessage = "模拟任务已创建 ($resolvedShort)"
                )
            }
            return
        }
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingSession = true, errorMessage = null) }
            runCatching {
                apiClient.createSession(
                    config = cfg,
                    prompt = prompt,
                    title = title,
                    maxAcuLimit = maxAcuLimit,
                    bypassApproval = bypassApproval,
                    modelMode = modelMode,
                    customModelSlug = customModelSlug,
                    playbookId = playbookId,
                    repos = repos
                )
            }.onSuccess { newId ->
                _uiState.update { it.copy(isCreatingSession = false, toastMessage = "任务已启动") }
                if (newId.isNotBlank()) {
                    openSessionDetail(newId)
                } else {
                    navigateBack()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCreatingSession = false,
                        errorMessage = err.message ?: "创建失败"
                    )
                }
            }
        }
    }

    fun terminateSession(sessionId: String) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                state.copy(
                    sessions = state.sessions.map {
                        if (it.id == sessionId) it.copy(status = SessionStatus.STOPPED, rawStatus = "stopped") else it
                    },
                    toastMessage = "已终止（模拟）"
                )
            }
            navigateBack()
            return
        }
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInFlight = true, errorMessage = null) }
            runCatching { apiClient.terminateSession(cfg, sessionId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(isActionInFlight = false, toastMessage = "会话已终止")
                    }
                    navigateBack()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isActionInFlight = false, errorMessage = err.message ?: "终止失败")
                    }
                }
        }
    }

    fun archiveSession(sessionId: String) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                val updated = state.sessions.map {
                    if (it.id == sessionId) it.copy(isArchived = true) else it
                }
                state.copy(
                    sessions = updated,
                    selectedSession = updated.find { it.id == sessionId },
                    toastMessage = "已归档（模拟）"
                )
            }
            navigateBack()
            return
        }
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInFlight = true, errorMessage = null) }
            runCatching { apiClient.archiveSession(cfg, sessionId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(isActionInFlight = false, toastMessage = "会话已归档")
                    }
                    navigateBack()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isActionInFlight = false, errorMessage = err.message ?: "归档失败")
                    }
                }
        }
    }

    fun unarchiveSession(sessionId: String) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                val updated = state.sessions.map {
                    if (it.id == sessionId) it.copy(isArchived = false) else it
                }
                state.copy(
                    sessions = updated,
                    selectedSession = updated.find { it.id == sessionId },
                    toastMessage = "已取消归档（模拟）"
                )
            }
            return
        }
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInFlight = true, errorMessage = null) }
            runCatching { apiClient.unarchiveSession(cfg, sessionId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(isActionInFlight = false, toastMessage = "已取消归档")
                    }
                    openSessionDetail(sessionId, silent = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isActionInFlight = false, errorMessage = err.message ?: "操作失败")
                    }
                }
        }
    }

    fun sleepSession(sessionId: String) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                val updated = state.sessions.map {
                    if (it.id == sessionId) {
                        it.copy(status = SessionStatus.PAUSED, rawStatus = "suspended", rawStatusDetail = "user_request")
                    } else it
                }
                state.copy(
                    sessions = updated,
                    selectedSession = updated.find { it.id == sessionId },
                    toastMessage = "已休眠（模拟）"
                )
            }
            return
        }
        val cfg = _uiState.value.config
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInFlight = true, errorMessage = null) }
            runCatching { apiClient.sleepSession(cfg, sessionId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(isActionInFlight = false, toastMessage = "会话已休眠")
                    }
                    openSessionDetail(sessionId, silent = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isActionInFlight = false, errorMessage = err.message ?: "休眠失败")
                    }
                }
        }
    }

    fun saveCustomModel(slug: String) {
        val clean = slug.trim()
        if (clean.isEmpty()) return
        val updated = _uiState.value.config.withSavedCustomModel(clean)
        configStore.saveConfig(updated)
        _uiState.update {
            it.copy(
                config = updated,
                toastMessage = "已保存模型: $clean"
            )
        }
    }

    fun removeCustomModel(slug: String) {
        val clean = slug.trim()
        if (clean.isEmpty()) return
        val updated = _uiState.value.config.withoutSavedCustomModel(clean)
        configStore.saveConfig(updated)
        _uiState.update {
            it.copy(
                config = updated,
                toastMessage = "已移除模型: $clean"
            )
        }
    }

    private fun normalizeConfigWithSavedModel(raw: DevinConfig): DevinConfig {
        val baseSaved = _uiState.value.config.savedCustomModels
        val merged = raw.copy(
            savedCustomModels = (raw.savedCustomModels + baseSaved)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        )
        return if (merged.defaultModel == DevinModelMode.CUSTOM && merged.customModelSlug.isNotBlank()) {
            merged.withSavedCustomModel(merged.customModelSlug)
        } else {
            merged
        }
    }

    fun saveConfigOnly(newConfig: DevinConfig) {
        val finalConfig = normalizeConfigWithSavedModel(newConfig)
        configStore.saveConfig(finalConfig)
        _uiState.update {
            it.copy(
                config = finalConfig,
                isDemoMode = false,
                connectionTestState = ConnectionTestState.Idle,
                toastMessage = "配置已保存"
            )
        }
        startSmartPolling()
        if (finalConfig.isConfigured) {
            refreshSessions()
        }
        navigateBack()
    }

    fun testAndSaveConfig(newConfig: DevinConfig) {
        val normalized = normalizeConfigWithSavedModel(newConfig)
        _uiState.update {
            it.copy(
                config = normalized,
                isDemoMode = false,
                connectionTestState = ConnectionTestState.Testing
            )
        }
        viewModelScope.launch {
            val effectiveConfig = if (normalized.resolvedVersion() == ApiVersion.V3 && normalized.orgId.isBlank()) {
                val detected = runCatching { apiClient.fetchSelfOrgId(normalized) }.getOrNull()
                if (!detected.isNullOrBlank()) normalized.copy(orgId = detected) else normalized
            } else {
                normalized
            }
            configStore.saveConfig(effectiveConfig)
            _uiState.update { it.copy(config = effectiveConfig) }
            startSmartPolling()

            runCatching { apiClient.listSessions(effectiveConfig, limit = 5) }
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            sessions = list,
                            connectionTestState = ConnectionTestState.Success(
                                "连接成功 (${effectiveConfig.resolvedVersion().label}) · ${list.size} 条会话"
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            connectionTestState = ConnectionTestState.Error(
                                err.message ?: "连接失败"
                            )
                        )
                    }
                }
        }
    }

    private fun startSmartPolling() {
        pollingJob?.cancel()
        val intervalSec = _uiState.value.config.pollIntervalSeconds
        if (intervalSec <= 0) return

        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(intervalSec * 1000L)
                val state = _uiState.value
                if (!state.config.isConfigured) continue
                when (val screen = state.currentScreen) {
                    is WatchScreen.SessionDetail -> {
                        val active = state.selectedSession?.status?.isActive ?: true
                        if (active) openSessionDetail(screen.sessionId, silent = true)
                    }
                    WatchScreen.Dashboard -> {
                        if (state.activeCount > 0) refreshSessions(silent = true)
                    }
                    else -> Unit
                }
            }
        }
    }
}

package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.DevinWatchViewModel
import com.example.ui.WatchScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.NewTaskScreen
import com.example.ui.screens.SessionDetailScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.DevinWatchTheme
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurfaceHigh
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )
        setContent {
            val viewModel: DevinWatchViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            DevinWatchTheme(fontScale = state.config.fontScale) {
                DevinWatchApp(viewModel = viewModel, state = state)
            }
        }
    }
}

@Composable
fun DevinWatchApp(
    viewModel: DevinWatchViewModel,
    state: com.example.ui.WatchUiState
) {

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2000L)
            viewModel.clearToast()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val containerModifier = if (maxWidth > 440.dp) {
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxSize()
            } else {
                Modifier.fillMaxSize()
            }

            Box(modifier = containerModifier) {
                when (val screen = state.currentScreen) {
                    WatchScreen.Dashboard -> DashboardScreen(
                        state = state,
                        onRefresh = { viewModel.refreshSessions() },
                        onOpenSettings = { viewModel.navigateTo(WatchScreen.Settings) },
                        onOpenNewTask = { viewModel.navigateTo(WatchScreen.NewTask) },
                        onOpenSession = { id -> viewModel.openSessionDetail(id) },
                        onSelectFilter = { filter -> viewModel.selectFilter(filter) },
                        onEnterDemo = { viewModel.enterDemoMode() },
                        onExitDemo = { viewModel.exitDemoMode() }
                    )

                    is WatchScreen.SessionDetail -> SessionDetailScreen(
                        sessionId = screen.sessionId,
                        state = state,
                        onBack = { viewModel.navigateBack() },
                        onRefresh = { viewModel.openSessionDetail(screen.sessionId) },
                        onSendMessage = { msg -> viewModel.sendMessage(screen.sessionId, msg) },
                        onPickReplyAttachment = { uri -> viewModel.uploadAttachmentForReply(uri) },
                        onRemoveReplyAttachment = { id -> viewModel.removeReplyAttachment(id) },
                        onOpenLinkOrAttachment = { url, fileName, contentType, openBrowser ->
                            viewModel.openLinkOrAttachment(url, fileName, contentType, openBrowser)
                        },
                        onDismissFilePreview = { viewModel.dismissFilePreview() },
                        onShowToast = { msg -> viewModel.showToast(msg) },
                        onTerminate = { viewModel.terminateSession(screen.sessionId) },
                        onSleep = { viewModel.sleepSession(screen.sessionId) },
                        onArchive = { viewModel.archiveSession(screen.sessionId) },
                        onUnarchive = { viewModel.unarchiveSession(screen.sessionId) }
                    )

                    WatchScreen.NewTask -> NewTaskScreen(
                        state = state,
                        onBack = { viewModel.navigateBack() },
                        onSaveCustomModel = { slug -> viewModel.saveCustomModel(slug) },
                        onRemoveCustomModel = { slug -> viewModel.removeCustomModel(slug) },
                        onPickAttachmentUri = { uri -> viewModel.uploadAttachmentForNewTask(uri) },
                        onRemoveAttachment = { id -> viewModel.removeNewTaskAttachment(id) },
                        onLaunch = { prompt, title, maxAcu, bypass, modelMode, customSlug, playbookId, repos ->
                            viewModel.createSession(
                                prompt = prompt,
                                title = title,
                                maxAcuLimit = maxAcu,
                                bypassApproval = bypass,
                                modelMode = modelMode,
                                customModelSlug = customSlug,
                                playbookId = playbookId,
                                repos = repos
                            )
                        }
                    )

                    WatchScreen.Settings -> SettingsScreen(
                        state = state,
                        onBack = { viewModel.navigateBack() },
                        onDetectOrg = { cfg, onDetected -> viewModel.detectOrgId(cfg, onDetected) },
                        onSaveCustomModel = { slug -> viewModel.saveCustomModel(slug) },
                        onRemoveCustomModel = { slug -> viewModel.removeCustomModel(slug) },
                        onSaveOnly = { cfg -> viewModel.saveConfigOnly(cfg) },
                        onTestAndSave = { cfg -> viewModel.testAndSaveConfig(cfg) }
                    )
                }

                AnimatedVisibility(
                    visible = state.toastMessage != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CyanMuted
                    ) {
                        Text(
                            text = state.toastMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanOnContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

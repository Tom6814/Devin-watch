package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DevinModelMode
import com.example.ui.SessionFilter
import com.example.ui.WatchUiState
import com.example.ui.components.ExpressiveSegmentedChip
import com.example.ui.components.WatchErrorBanner
import com.example.ui.components.WatchSessionCard
import com.example.ui.components.WatchTopBar
import com.example.ui.liquid.LiquidGlassBottomBar
import com.example.ui.liquid.LiquidGlassBottomButton
import com.example.ui.liquid.liquidGlassBackdrop
import com.example.ui.liquid.liquidGlassScene
import com.example.ui.liquid.rememberLiquidGlassController
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExpressive
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface

@Composable
fun DashboardScreen(
    state: WatchUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNewTask: () -> Unit,
    onOpenSession: (String) -> Unit,
    onSelectFilter: (SessionFilter) -> Unit,
    onEnterDemo: () -> Unit,
    onExitDemo: () -> Unit
) {
    val isReady = state.config.isConfigured || state.isDemoMode
    val liquidGlassController = rememberLiquidGlassController()
    val activeModelLabel = if (
        state.config.defaultModel == DevinModelMode.CUSTOM &&
        state.config.customModelSlug.isNotBlank()
    ) {
        state.config.customModelSlug.trim()
    } else {
        state.config.defaultModel.shortLabel
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassScene()
    ) {
        WatchTopBar(
            title = stringResource(R.string.brand_title),
            badge = when {
                state.isDemoMode -> "DEMO"
                state.config.isConfigured -> "${state.config.resolvedVersion().label} · $activeModelLabel"
                else -> null
            },
            hasActivePulse = state.activeCount > 0,
            showClock = true,
            showPulseDot = true
        )

        if (!isReady) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassScene()
                        .liquidGlassBackdrop(liquidGlassController)
                ) {
                    UnconfiguredExpressiveCard(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                LiquidGlassBottomBar(
                    controller = liquidGlassController,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    LiquidGlassBottomButton(
                        icon = Icons.Filled.PlayArrow,
                        label = stringResource(R.string.action_demo_short),
                        contentDescription = stringResource(R.string.action_demo_preview),
                        onClick = onEnterDemo,
                        testTag = "demo_preview_button",
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassBottomButton(
                        icon = Icons.Filled.Settings,
                        label = stringResource(R.string.action_setup_now),
                        onClick = onOpenSettings,
                        testTag = "setup_now_button",
                        isPrimary = true,
                        modifier = Modifier.weight(1.25f)
                    )
                }
            }
            return@Column
        }

        if (state.isDemoMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onExitDemo)
                    .testTag("demo_mode_banner"),
                shape = RoundedCornerShape(50),
                color = AmberContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "模拟预览 · $activeModelLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberOnContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.action_exit_demo),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            WatchErrorBanner(
                message = state.errorMessage,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Top Filter & Status Overview Bar
        ExpressiveTopFilterBar(
            filter = state.filter,
            totalCount = state.sessions.size,
            activeCount = state.activeCount,
            blockedCount = state.blockedCount,
            onSelectFilter = onSelectFilter,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )

        val sessions = state.filteredSessions
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.isLoadingSessions && state.sessions.isEmpty()) {
                CircularProgressIndicator(
                    color = CyanPulse,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.Center)
                )
            } else if (sessions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(CyanMuted, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = CyanOnContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.empty_sessions_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.empty_sessions_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassScene()
                        .liquidGlassBackdrop(liquidGlassController)
                        .testTag("session_list"),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = sessions,
                        key = { it.id }
                    ) { session ->
                        WatchSessionCard(
                            session = session,
                            onClick = { onOpenSession(session.id) }
                        )
                    }
                }
            }
            LiquidGlassBottomBar(
                controller = liquidGlassController,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                LiquidGlassBottomButton(
                    icon = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                    isLoading = state.isLoadingSessions,
                    testTag = "bottom_refresh_button",
                    modifier = Modifier.weight(0.75f)
                )
                LiquidGlassBottomButton(
                    icon = Icons.Filled.Add,
                    label = stringResource(R.string.action_new_task),
                    onClick = onOpenNewTask,
                    isPrimary = true,
                    testTag = "new_task_tile",
                    modifier = Modifier.weight(1.45f)
                )
                LiquidGlassBottomButton(
                    icon = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.action_settings),
                    onClick = onOpenSettings,
                    testTag = "bottom_settings_button",
                    modifier = Modifier.weight(0.75f)
                )
            }
        }
    }
}

@Composable
private fun ExpressiveTopFilterBar(
    filter: SessionFilter,
    totalCount: Int,
    activeCount: Int,
    blockedCount: Int,
    onSelectFilter: (SessionFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ExpressiveSegmentedChip(
            label = "${stringResource(R.string.filter_all)} $totalCount",
            selected = filter == SessionFilter.ALL,
            onClick = { onSelectFilter(SessionFilter.ALL) },
            testTag = "filter_all_chip",
            isFirst = true,
            isLast = false,
            modifier = Modifier.weight(1f)
        )
        ExpressiveSegmentedChip(
            label = "${stringResource(R.string.filter_active)} $activeCount",
            selected = filter == SessionFilter.ACTIVE,
            onClick = { onSelectFilter(SessionFilter.ACTIVE) },
            testTag = "filter_active_chip",
            isFirst = false,
            isLast = false,
            modifier = Modifier.weight(1f)
        )
        ExpressiveSegmentedChip(
            label = "${stringResource(R.string.filter_blocked)} $blockedCount",
            selected = filter == SessionFilter.BLOCKED,
            onClick = { onSelectFilter(SessionFilter.BLOCKED) },
            testTag = "filter_blocked_chip",
            isFirst = false,
            isLast = true,
            selectedContainer = if (blockedCount > 0) AmberContainer else CyanMuted,
            selectedContent = if (blockedCount > 0) AmberOnContainer else CyanOnContainer,
            modifier = Modifier.weight(1.1f)
        )
    }
}

@Composable
private fun UnconfiguredExpressiveCard(
    modifier: Modifier = Modifier
) {
    val compactHeight = LocalConfiguration.current.screenHeightDp < 450
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = WatchSurface
        ) {
            Column(
                modifier = Modifier
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    CyanPulse.copy(alpha = 0.18f),
                                    VioletExpressive.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.25f),
                                radius = size.width * 0.65f
                            )
                        )
                    }
                    .padding(if (compactHeight) 12.dp else 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 7.dp else 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compactHeight) 42.dp else 54.dp)
                        .background(CyanMuted, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        tint = CyanOnContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.setup_title),
                    style = if (compactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.setup_subtitle),
                    style = if (compactHeight) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

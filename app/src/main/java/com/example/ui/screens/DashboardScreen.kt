package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DevinModelMode
import com.example.ui.SessionFilter
import com.example.ui.WatchUiState
import com.example.ui.components.WatchErrorBanner
import com.example.ui.components.WatchSessionCard
import com.example.ui.components.WatchTopBar
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletExpressive
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceHigh

@Composable
fun DashboardScreen(
    state: WatchUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNewTask: () -> Unit,
    onOpenSession: (String) -> Unit,
    onCycleFilter: () -> Unit,
    onEnterDemo: () -> Unit,
    onExitDemo: () -> Unit
) {
    val isReady = state.config.isConfigured || state.isDemoMode

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchBlack)
    ) {
        WatchTopBar(
            title = stringResource(R.string.brand_title),
            badge = when {
                state.isDemoMode -> "DEMO"
                state.config.isConfigured -> state.config.resolvedVersion().label
                else -> null
            },
            hasActivePulse = state.activeCount > 0,
            showClock = true,
            isRefreshing = state.isLoadingSessions,
            onRefresh = if (isReady) onRefresh else null,
            onSettings = onOpenSettings
        )

        if (!isReady) {
            UnconfiguredExpressiveCard(
                onOpenSettings = onOpenSettings,
                onEnterDemo = onEnterDemo,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 26.dp)
            )
            return@Column
        }

        if (state.isDemoMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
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
                        text = "模拟预览模式",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberOnContainer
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
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        val sessions = state.filteredSessions
        if (state.isLoadingSessions && state.sessions.isEmpty()) {
            ExpressiveHeroActionDeck(
                activeModel = state.config.defaultModel,
                customModelSlug = state.config.customModelSlug,
                filter = state.filter,
                totalCount = state.sessions.size,
                activeCount = state.activeCount,
                blockedCount = state.blockedCount,
                onOpenNewTask = onOpenNewTask,
                onCycleFilter = onCycleFilter,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = CyanPulse,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp)
                )
            }
        } else if (sessions.isEmpty()) {
            ExpressiveHeroActionDeck(
                activeModel = state.config.defaultModel,
                customModelSlug = state.config.customModelSlug,
                filter = state.filter,
                totalCount = state.sessions.size,
                activeCount = state.activeCount,
                blockedCount = state.blockedCount,
                onOpenNewTask = onOpenNewTask,
                onCycleFilter = onCycleFilter,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(CyanMuted, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = CyanOnContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.empty_sessions_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.empty_sessions_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("session_list"),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "hero_action_deck") {
                    ExpressiveHeroActionDeck(
                        activeModel = state.config.defaultModel,
                        customModelSlug = state.config.customModelSlug,
                        filter = state.filter,
                        totalCount = state.sessions.size,
                        activeCount = state.activeCount,
                        blockedCount = state.blockedCount,
                        onOpenNewTask = onOpenNewTask,
                        onCycleFilter = onCycleFilter,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
    }
}

@Composable
private fun ExpressiveHeroActionDeck(
    activeModel: DevinModelMode,
    customModelSlug: String,
    filter: SessionFilter,
    totalCount: Int,
    activeCount: Int,
    blockedCount: Int,
    onOpenNewTask: () -> Unit,
    onCycleFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Primary Pill-Squircle Action (Weight 1.35f)
        val newInteraction = remember { MutableInteractionSource() }
        val newPressed by newInteraction.collectIsPressedAsState()
        val newScale by animateFloatAsState(
            targetValue = if (newPressed) 0.95f else 1f,
            animationSpec = ExpressiveMotion.SpatialFloat,
            label = "new_scale"
        )
        val newRadius by animateDpAsState(
            targetValue = if (newPressed) 14.dp else 26.dp,
            animationSpec = ExpressiveMotion.SpatialDp,
            label = "new_radius"
        )

        Surface(
            modifier = Modifier
                .weight(1.35f)
                .heightIn(min = 78.dp)
                .minimumInteractiveComponentSize()
                .graphicsLayer {
                    scaleX = newScale
                    scaleY = newScale
                }
                .clip(RoundedCornerShape(newRadius))
                .clickable(
                    interactionSource = newInteraction,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onOpenNewTask
                )
                .testTag("new_task_tile"),
            shape = RoundedCornerShape(newRadius),
            color = CyanPulse
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = WatchBlack,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_new_task),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = WatchBlack,
                        maxLines = 1
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = WatchBlack.copy(alpha = 0.14f)
                ) {
                    val modelLabel = if (activeModel == DevinModelMode.CUSTOM && customModelSlug.isNotBlank()) {
                        customModelSlug.trim()
                    } else {
                        activeModel.shortLabel
                    }
                    Text(
                        text = "模型: $modelLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = WatchBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Expressive Tonal Filter Tile (Weight 1f)
        val filterInteraction = remember { MutableInteractionSource() }
        val filterPressed by filterInteraction.collectIsPressedAsState()
        val filterScale by animateFloatAsState(
            targetValue = if (filterPressed) 0.95f else 1f,
            animationSpec = ExpressiveMotion.SpatialFloat,
            label = "filter_scale"
        )
        val filterRadius by animateDpAsState(
            targetValue = when {
                filterPressed -> 12.dp
                filter != SessionFilter.ALL -> 26.dp
                else -> 18.dp
            },
            animationSpec = ExpressiveMotion.SpatialDp,
            label = "filter_radius"
        )
        val filterBg by animateColorAsState(
            targetValue = when {
                blockedCount > 0 -> AmberContainer
                filter != SessionFilter.ALL -> CyanMuted
                else -> WatchSurfaceHigh
            },
            animationSpec = ExpressiveMotion.EffectsColor,
            label = "filter_bg"
        )
        val filterFg by animateColorAsState(
            targetValue = when {
                blockedCount > 0 -> AmberOnContainer
                filter != SessionFilter.ALL -> CyanOnContainer
                else -> TextPrimary
            },
            animationSpec = ExpressiveMotion.EffectsColor,
            label = "filter_fg"
        )

        val filterLabel = when (filter) {
            SessionFilter.ALL -> "${stringResource(R.string.filter_all)} $totalCount"
            SessionFilter.ACTIVE -> "${stringResource(R.string.filter_active)} $activeCount"
            SessionFilter.BLOCKED -> "${stringResource(R.string.filter_blocked)} $blockedCount"
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 78.dp)
                .minimumInteractiveComponentSize()
                .graphicsLayer {
                    scaleX = filterScale
                    scaleY = filterScale
                }
                .clip(RoundedCornerShape(filterRadius))
                .clickable(
                    interactionSource = filterInteraction,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onCycleFilter
                )
                .testTag("filter_cycle_tile"),
            shape = RoundedCornerShape(filterRadius),
            color = filterBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = filterLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = filterFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (blockedCount > 0) "$blockedCount 个待回复" else "点按切换",
                    style = MaterialTheme.typography.labelMedium,
                    color = filterFg.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun UnconfiguredExpressiveCard(
    onOpenSettings: () -> Unit,
    onEnterDemo: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                                center = Offset(size.width * 0.5f, size.height * 0.22f),
                                radius = size.width * 0.65f
                            )
                        )
                    }
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .background(CyanMuted, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        tint = CyanOnContainer,
                        modifier = Modifier.size(25.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.setup_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.setup_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPulse,
                        contentColor = WatchBlack
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 50.dp)
                        .testTag("setup_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_setup_now),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }

                FilledTonalButton(
                    onClick = onEnterDemo,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = WatchSurfaceHigh,
                        contentColor = CyanOnContainer
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("demo_preview_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_demo_preview),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

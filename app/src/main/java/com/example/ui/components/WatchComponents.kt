package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DevinModelMode
import com.example.data.model.DevinSession
import com.example.data.model.QuestionOptionParser
import com.example.data.model.SessionStatus
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralOnContainer
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletExpressive
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceHigh
import com.example.ui.theme.WatchSurfaceHighest
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun SessionStatus.accentColor(): Color = when (this) {
    SessionStatus.WORKING -> CyanPulse
    SessionStatus.BLOCKED -> AmberSignal
    SessionStatus.FINISHED -> EmeraldMint
    SessionStatus.PAUSED -> SlateMuted
    SessionStatus.STOPPED -> SlateMuted
    SessionStatus.ERROR -> CoralAlert
    SessionStatus.UNKNOWN -> SlateMuted
}

fun SessionStatus.containerColor(): Color = when (this) {
    SessionStatus.WORKING -> CyanMuted
    SessionStatus.BLOCKED -> AmberContainer
    SessionStatus.FINISHED -> EmeraldContainer
    SessionStatus.PAUSED -> WatchSurfaceHigh
    SessionStatus.STOPPED -> WatchSurfaceHigh
    SessionStatus.ERROR -> CoralContainer
    SessionStatus.UNKNOWN -> WatchSurfaceHigh
}

fun SessionStatus.onContainerColor(): Color = when (this) {
    SessionStatus.WORKING -> CyanOnContainer
    SessionStatus.BLOCKED -> AmberOnContainer
    SessionStatus.FINISHED -> EmeraldOnContainer
    SessionStatus.PAUSED -> TextSecondary
    SessionStatus.STOPPED -> TextSecondary
    SessionStatus.ERROR -> CoralOnContainer
    SessionStatus.UNKNOWN -> TextSecondary
}

fun DevinModelMode.accentColor(): Color = when (this) {
    DevinModelMode.DEFAULT -> TextSecondary
    DevinModelMode.NORMAL -> CyanPulse
    DevinModelMode.FAST -> EmeraldMint
    DevinModelMode.LITE -> AmberSignal
    DevinModelMode.FUSION -> VioletExpressive
    DevinModelMode.ULTRA -> CyanOnContainer
    DevinModelMode.FAST_ULTRA -> VioletExpressive
    DevinModelMode.SWE_2_MEDIUM -> VioletExpressive
    DevinModelMode.SWE_2_HIGH -> VioletExpressive
    DevinModelMode.SWE_2_MAX -> AmberSignal
    DevinModelMode.CUSTOM -> CyanPulse
}

fun DevinModelMode.containerColor(): Color = when (this) {
    DevinModelMode.DEFAULT -> WatchSurfaceHigh
    DevinModelMode.NORMAL -> CyanMuted
    DevinModelMode.FAST -> EmeraldContainer
    DevinModelMode.LITE -> AmberContainer
    DevinModelMode.FUSION -> VioletContainer
    DevinModelMode.ULTRA -> CyanMuted
    DevinModelMode.FAST_ULTRA -> VioletContainer
    DevinModelMode.SWE_2_MEDIUM -> VioletContainer
    DevinModelMode.SWE_2_HIGH -> VioletContainer
    DevinModelMode.SWE_2_MAX -> AmberContainer
    DevinModelMode.CUSTOM -> CyanMuted
}

@Composable
fun SessionStatus.labelText(): String = when (this) {
    SessionStatus.WORKING -> stringResource(R.string.status_working)
    SessionStatus.BLOCKED -> stringResource(R.string.status_blocked)
    SessionStatus.FINISHED -> stringResource(R.string.status_finished)
    SessionStatus.PAUSED -> stringResource(R.string.status_paused)
    SessionStatus.STOPPED -> stringResource(R.string.status_stopped)
    SessionStatus.ERROR -> stringResource(R.string.status_error)
    SessionStatus.UNKNOWN -> stringResource(R.string.status_unknown)
}

@Composable
fun PulsingDot(
    color: Color,
    isPulsing: Boolean,
    modifier: Modifier = Modifier
) {
    val alpha = if (isPulsing) {
        val transition = rememberInfiniteTransition(label = "pulse")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )
        anim
    } else {
        1.0f
    }

    Canvas(modifier = modifier.size(9.dp)) {
        drawCircle(color = color.copy(alpha = alpha))
    }
}

@Composable
fun WatchClockPill(
    modifier: Modifier = Modifier
) {
    var timeText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            timeText = fmt.format(Date())
            val msToNextMin = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(msToNextMin.coerceIn(1000L, 60_000L))
        }
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = WatchSurfaceHigh,
        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun WatchTopBar(
    title: String,
    badge: String?,
    hasActivePulse: Boolean = false,
    showClock: Boolean = false,
    showPulseDot: Boolean = false
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 6.dp)
    ) {
        val allowClockPill = showClock && maxWidth >= 210.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showPulseDot) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (hasActivePulse) CyanMuted else WatchSurfaceHigh),
                    contentAlignment = Alignment.Center
                ) {
                    PulsingDot(
                        color = if (hasActivePulse) CyanPulse else EmeraldMint,
                        isPulsing = hasActivePulse
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (allowClockPill) {
                WatchClockPill()
            }

            if (!badge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = CyanMuted
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanOnContainer,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun WatchBottomBar(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 16.dp),
        shape = RoundedCornerShape(30.dp),
        color = WatchSurface,
        border = BorderStroke(1.dp, WatchSurfaceHighest)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

@Composable
fun WatchBottomButton(
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    label: String? = null,
    contentDescription: String = label.orEmpty(),
    isPrimary: Boolean = false,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    containerColor: Color = if (isPrimary) CyanPulse else WatchSurfaceHigh,
    contentColor: Color = if (isPrimary) WatchBlack else TextPrimary
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = ExpressiveMotion.SpatialFloat,
        label = "bottom_btn_scale"
    )
    val effectiveContainer = if (enabled) containerColor else WatchSurfaceHigh.copy(alpha = 0.65f)
    val effectiveContent = if (enabled) contentColor else TextSecondary

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag),
        shape = RoundedCornerShape(24.dp),
        color = effectiveContainer,
        border = if (isPrimary) null else BorderStroke(0.8.dp, Color.White.copy(alpha = 0.09f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = effectiveContent,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (label == null) contentDescription else null,
                    tint = effectiveContent,
                    modifier = Modifier.size(21.dp)
                )
            }
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    style = if (isPrimary) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                    fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                    color = effectiveContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (icon != null || isLoading) Modifier.padding(start = 5.dp) else Modifier
                )
            }
        }
    }
}

@Composable
fun StatusBadge(
    status: SessionStatus,
    modifier: Modifier = Modifier,
    isAwaitingApproval: Boolean = false
) {
    val accent = status.accentColor()
    val container = status.containerColor()
    val onContainer = status.onContainerColor()
    val text = if (status == SessionStatus.BLOCKED && isAwaitingApproval) {
        stringResource(R.string.status_waiting_approval)
    } else {
        status.labelText()
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PulsingDot(
                color = accent,
                isPulsing = status == SessionStatus.WORKING || status == SessionStatus.BLOCKED,
                modifier = Modifier.size(7.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = onContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ModelPillBadge(
    mode: DevinModelMode,
    modifier: Modifier = Modifier,
    rawMode: String? = null
) {
    val label = when {
        mode == DevinModelMode.CUSTOM && !rawMode.isNullOrBlank() -> rawMode
        mode != DevinModelMode.DEFAULT && mode != DevinModelMode.CUSTOM -> mode.shortLabel
        else -> return
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = mode.containerColor()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = mode.accentColor(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun WatchSessionCard(
    session: DevinSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = ExpressiveMotion.SpatialFloat,
        label = "card_scale"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) 14.dp else 22.dp,
        animationSpec = ExpressiveMotion.SpatialDp,
        label = "card_corner"
    )
    val isBlocked = session.status == SessionStatus.BLOCKED
    val cardColor by animateColorAsState(
        targetValue = if (isBlocked) Color(0xFF231908) else WatchSurface,
        animationSpec = ExpressiveMotion.EffectsColor,
        label = "card_color"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("session_card_${session.id}"),
        shape = RoundedCornerShape(cornerRadius),
        color = cardColor,
        border = if (isBlocked) {
            BorderStroke(1.5.dp, AmberSignal.copy(alpha = 0.7f))
        } else {
            BorderStroke(0.8.dp, Color.White.copy(alpha = 0.07f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(
                    status = session.status,
                    isAwaitingApproval = session.isAwaitingApproval
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModelPillBadge(
                    mode = session.modelMode,
                    rawMode = session.rawModelMode
                )

                val shortId = session.id.removePrefix("devin-").take(6)
                val acuText = session.acusConsumed?.let {
                    String.format(Locale.US, "%.1f ACU", it)
                }
                val meta = buildString {
                    append("#$shortId")
                    if (acuText != null) {
                        append(" · ")
                        append(acuText)
                    }
                    if (session.displayUpdatedAt.isNotBlank()) {
                        append(" · ")
                        append(session.displayUpdatedAt)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (session.pullRequests.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = EmeraldContainer
                    ) {
                        Text(
                            text = "PR",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (isBlocked) {
                val prompt = remember(
                    session.id,
                    session.rawStatusDetail,
                    session.messages,
                    session.structuredOutput
                ) {
                    QuestionOptionParser.extract(session)
                }
                val cueText = when {
                    session.isAwaitingApproval -> "安全模式拦截 · 需批准操作 →"
                    prompt != null && prompt.options.isNotEmpty() ->
                        "有 ${prompt.options.size} 个选项待你选择 →"
                    else -> "等待你回复后继续 →"
                }
                Text(
                    text = cueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberSignal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ExpressiveSegmentedChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    selectedContainer: Color = CyanMuted,
    selectedContent: Color = CyanOnContainer
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val outerRadius = 20.dp
    val innerRadius by animateDpAsState(
        targetValue = when {
            pressed -> 24.dp
            selected -> 22.dp
            else -> 7.dp
        },
        animationSpec = ExpressiveMotion.SpatialDp,
        label = "seg_inner"
    )
    val shape: Shape = RoundedCornerShape(
        topStart = if (isFirst || selected) outerRadius else innerRadius,
        bottomStart = if (isFirst || selected) outerRadius else innerRadius,
        topEnd = if (isLast || selected) outerRadius else innerRadius,
        bottomEnd = if (isLast || selected) outerRadius else innerRadius
    )

    val container by animateColorAsState(
        targetValue = if (selected) selectedContainer else WatchSurfaceHigh,
        animationSpec = ExpressiveMotion.EffectsColor,
        label = "seg_bg"
    )
    val content by animateColorAsState(
        targetValue = if (selected) selectedContent else TextSecondary,
        animationSpec = ExpressiveMotion.EffectsColor,
        label = "seg_fg"
    )

    Surface(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag),
        shape = shape,
        color = container,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.7.dp,
            color = if (selected) selectedContent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f)
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WatchErrorBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CoralContainer
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = CoralOnContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

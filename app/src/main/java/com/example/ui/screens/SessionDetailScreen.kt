package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ApiVersion
import com.example.data.model.DevinMessage
import com.example.data.model.DevinOption
import com.example.data.model.DevinQuestionPrompt
import com.example.data.model.QuestionOptionParser
import com.example.data.model.SessionStatus
import com.example.ui.FilePreviewState
import com.example.ui.WatchUiState
import com.example.ui.components.ModelPillBadge
import com.example.ui.components.StatusBadge
import com.example.ui.components.WatchErrorBanner
import com.example.ui.components.WatchTopBar
import com.example.ui.liquid.LiquidGlassBottomBar
import com.example.ui.liquid.LiquidGlassBottomButton
import com.example.ui.liquid.liquidGlassBackdrop
import com.example.ui.liquid.liquidGlassScene
import com.example.ui.liquid.rememberLiquidGlassController
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralOnContainer
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.CyanOnContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceHigh
import com.example.ui.theme.WatchSurfaceUserBubble
import java.util.Locale

private val QuickReplies = listOf(
    "继续",
    "确认，按此方案执行",
    "汇报当前进度",
    "请提交 PR",
    "暂停等待"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionDetailScreen(
    sessionId: String,
    state: WatchUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSendMessage: (String) -> Unit,
    onPickReplyAttachment: (Uri) -> Unit,
    onRemoveReplyAttachment: (String) -> Unit,
    onOpenLinkOrAttachment: (url: String, fileNameHint: String?, contentTypeHint: String?, onOpenBrowser: (String) -> Unit) -> Unit,
    onDismissFilePreview: () -> Unit,
    onShowToast: (String) -> Unit,
    onTerminate: () -> Unit,
    onSleep: () -> Unit,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit
) {
    BackHandler(onBack = onBack)

    val liquidGlassController = rememberLiquidGlassController()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session = state.selectedSession
    var replyText by remember { mutableStateOf("") }
    var showActionsPanel by remember { mutableStateOf(false) }
    var showAttachmentsStrip by remember { mutableStateOf(false) }
    var confirmTerminate by remember { mutableStateOf(false) }
    var showStructuredOutput by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickReplyAttachment(uri)
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickReplyAttachment(uri)
    }

    fun openInWatchBrowser(rawUrl: String) {
        val target = rawUrl.trim()
        if (!target.startsWith("http://", ignoreCase = true) &&
            !target.startsWith("https://", ignoreCase = true)
        ) {
            onShowToast("仅支持打开网页链接")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            clipboard.setText(AnnotatedString(target))
            onShowToast("未检测到浏览器，已复制链接")
        }
    }

    fun openMessageUrl(url: String) {
        val matchingAtt = session?.attachments?.firstOrNull { it.url == url }
        onOpenLinkOrAttachment(url, matchingAtt?.name, matchingAtt?.contentType, ::openInWatchBrowser)
    }

    val messages = session?.messages.orEmpty()
    val questionPrompt = remember(
        session?.id,
        session?.status,
        session?.rawStatusDetail,
        session?.messages,
        session?.structuredOutput
    ) {
        session?.let { QuestionOptionParser.extract(it) }
    }
    var selectedOptionKey by remember(sessionId, messages.size) { mutableStateOf<String?>(null) }

    val totalScrollItems = messages.size + if (questionPrompt != null && session?.status != SessionStatus.STOPPED) 1 else 0
    LaunchedEffect(totalScrollItems) {
        if (totalScrollItems > 0) {
            listState.animateScrollToItem(totalScrollItems - 1)
            listState.scroll { scrollBy(1000f) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassScene()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        WatchTopBar(
            title = session?.title ?: sessionId.take(10),
            badge = null
        )

        // Expressive Tonal Telemetry Strip (FlowRow prevents PR/Web link clipping on narrow watches)
        if (session != null) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                    StatusBadge(
                        status = session.status,
                        isAwaitingApproval = session.isAwaitingApproval
                    )
                }
                Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                    ModelPillBadge(
                        mode = session.modelMode,
                        rawMode = session.rawModelMode
                    )
                }

                val acu = session.acusConsumed?.let {
                    String.format(Locale.US, "%.2f ACU", it)
                }
                if (acu != null) {
                    Text(
                        text = acu,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }

                val firstPr = session.pullRequests.firstOrNull()
                if (firstPr != null) {
                    TonalPillButton(
                        label = stringResource(R.string.detail_open_pr),
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldOnContainer,
                        testTag = "open_pr_button",
                        iconRes = R.drawable.ic_open_in_new,
                        onClick = { openInWatchBrowser(firstPr.url) }
                    )
                }

                if (!session.url.isNullOrBlank()) {
                    TonalPillButton(
                        label = stringResource(R.string.detail_open_web),
                        containerColor = CyanMuted,
                        contentColor = CyanOnContainer,
                        testTag = "open_web_button",
                        iconRes = R.drawable.ic_open_in_new,
                        onClick = { openInWatchBrowser(session.url) }
                    )
                }

                if (session.attachments.isNotEmpty()) {
                    TonalPillButton(
                        label = "📎 ${session.attachments.size}",
                        containerColor = if (showAttachmentsStrip) CyanPulse else WatchSurfaceHigh,
                        contentColor = if (showAttachmentsStrip) WatchBlack else CyanPulse,
                        testTag = "telemetry_attachments_button",
                        onClick = { showAttachmentsStrip = !showAttachmentsStrip }
                    )
                }
            }

            if (showAttachmentsStrip && session.attachments.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    session.attachments.forEach { att ->
                        TonalPillButton(
                            label = "📎 ${att.name}",
                            containerColor = WatchSurface,
                            contentColor = CyanPulse,
                            testTag = "quick_attachment_${att.id}",
                            onClick = {
                                onOpenLinkOrAttachment(att.url, att.name, att.contentType, ::openInWatchBrowser)
                            }
                        )
                    }
                }
            }
        }

        // Collapsible Watch Actions Drawer
        if (showActionsPanel && session != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                shape = RoundedCornerShape(20.dp),
                color = WatchSurfaceHigh
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TonalPillButton(
                            label = "ID: ${session.id.take(10)}",
                            containerColor = WatchSurface,
                            contentColor = TextSecondary,
                            testTag = "copy_session_id_button",
                            onClick = {
                                clipboard.setText(AnnotatedString(session.id))
                                onShowToast("已复制会话 ID")
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (!session.url.isNullOrBlank()) {
                            TonalPillButton(
                                label = stringResource(R.string.detail_open_browser),
                                containerColor = CyanMuted,
                                contentColor = CyanOnContainer,
                                testTag = "open_browser_drawer_button",
                                iconRes = R.drawable.ic_open_in_new,
                                onClick = { openInWatchBrowser(session.url) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!session.structuredOutput.isNullOrBlank()) {
                            TonalPillButton(
                                label = stringResource(R.string.detail_structured_output),
                                containerColor = WatchSurface,
                                contentColor = CyanPulse,
                                testTag = "toggle_structured_output",
                                onClick = { showStructuredOutput = !showStructuredOutput },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.config.resolvedVersion() == ApiVersion.V3 || state.isDemoMode) {
                            if (session.status.isActive) {
                                TonalPillButton(
                                    label = stringResource(R.string.detail_sleep),
                                    containerColor = CyanMuted,
                                    contentColor = CyanOnContainer,
                                    testTag = "sleep_session_button",
                                    onClick = onSleep,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            TonalPillButton(
                                label = stringResource(
                                    if (session.isArchived) R.string.detail_unarchive else R.string.detail_archive
                                ),
                                containerColor = AmberContainer,
                                contentColor = AmberOnContainer,
                                testTag = "archive_session_button",
                                onClick = if (session.isArchived) onUnarchive else onArchive,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        TonalPillButton(
                            label = if (confirmTerminate) {
                                stringResource(R.string.detail_terminate_confirm)
                            } else {
                                stringResource(R.string.detail_terminate)
                            },
                            containerColor = CoralContainer,
                            contentColor = CoralOnContainer,
                            testTag = "terminate_session_button",
                            onClick = {
                                if (confirmTerminate) {
                                    onTerminate()
                                } else {
                                    confirmTerminate = true
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (session.attachments.isNotEmpty()) {
                        Text(
                            text = "${stringResource(R.string.detail_attachments)} (${session.attachments.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            session.attachments.take(6).forEach { att ->
                                TonalPillButton(
                                    label = "📎 ${att.name}",
                                    containerColor = WatchSurface,
                                    contentColor = CyanPulse,
                                    testTag = "attachment_${att.id}",
                                    onClick = {
                                        onOpenLinkOrAttachment(att.url, att.name, att.contentType, ::openInWatchBrowser)
                                    }
                                )
                            }
                        }
                    }

                    if (session.tags.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            session.tags.take(5).forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = WatchSurface
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val structuredOut = session?.structuredOutput
        if (showStructuredOutput && !structuredOut.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                shape = RoundedCornerShape(18.dp),
                color = WatchSurface
            ) {
                Text(
                    text = structuredOut,
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanOnContainer,
                    modifier = Modifier.padding(10.dp),
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            WatchErrorBanner(
                message = state.errorMessage,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        // Expressive Chat Message Stream
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.isLoadingDetail && messages.isEmpty()) {
                CircularProgressIndicator(
                    color = CyanPulse,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.Center)
                )
            } else if (messages.isEmpty()) {
                Text(
                    text = stringResource(R.string.detail_no_messages),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassScene()
                        .liquidGlassBackdrop(liquidGlassController)
                        .testTag("message_list"),
                    contentPadding = PaddingValues(
                        start = 8.dp,
                        end = 8.dp,
                        top = 6.dp,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = messages,
                        key = { it.id }
                    ) { msg ->
                        ExpressiveMessageBubble(
                            message = msg,
                            onLinkClick = ::openMessageUrl
                        )
                    }

                    if (questionPrompt != null && session?.status != SessionStatus.STOPPED) {
                        item(key = "decision_options_card") {
                            ExpressiveDecisionOptionsCard(
                                prompt = questionPrompt,
                                selectedKey = selectedOptionKey,
                                isSending = state.isSendingMessage,
                                onSelectOption = { option ->
                                    selectedOptionKey = option.key
                                    replyText = option.replyPayload
                                },
                                onSendImmediate = { option ->
                                    selectedOptionKey = null
                                    replyText = ""
                                    onSendMessage(option.replyPayload)
                                }
                            )
                        }
                    } else if (session?.status != SessionStatus.STOPPED) {
                        item(key = "quick_replies_row") {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(QuickReplies) { quick ->
                                    Surface(
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(50))
                                            .clickable(enabled = !state.isSendingMessage) {
                                                onSendMessage(quick)
                                            }
                                            .testTag("quick_reply_${quick.hashCode()}"),
                                        shape = RoundedCornerShape(50),
                                        color = WatchSurfaceHigh
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = quick,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CyanPulse
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LiquidGlassBottomBar(
                controller = liquidGlassController,
                modifier = Modifier.align(Alignment.BottomCenter),
                bottomPadding = 4.dp
            ) {
                LiquidGlassBottomButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                    testTag = "bottom_back_button",
                    modifier = Modifier.weight(0.95f)
                )
                LiquidGlassBottomButton(
                    icon = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                    onClick = onRefresh,
                    isLoading = state.isLoadingDetail,
                    testTag = "bottom_refresh_button",
                    modifier = Modifier.weight(0.95f)
                )
                LiquidGlassBottomButton(
                    icon = if (showActionsPanel) Icons.Filled.Close else Icons.Filled.MoreVert,
                    label = stringResource(if (showActionsPanel) R.string.detail_actions_close else R.string.detail_actions),
                    onClick = {
                        showActionsPanel = !showActionsPanel
                        confirmTerminate = false
                    },
                    isPrimary = showActionsPanel,
                    testTag = "detail_more_button",
                    modifier = Modifier.weight(1.25f)
                )
            }
        }

        // Reply Input & Watch Attachment Dock (above enlarged bottom bar)
        if (session?.status != SessionStatus.STOPPED) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !state.isUploadingAttachment && !state.isSendingMessage) {
                                pickImageLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("pick_reply_image_button"),
                        shape = RoundedCornerShape(50),
                        color = WatchSurfaceHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_image),
                                contentDescription = stringResource(R.string.detail_upload_image),
                                tint = CyanPulse,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.detail_upload_image),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !state.isUploadingAttachment && !state.isSendingMessage) {
                                pickFileLauncher.launch(arrayOf("*/*"))
                            }
                            .testTag("pick_reply_file_button"),
                        shape = RoundedCornerShape(50),
                        color = WatchSurfaceHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_attach_file),
                                contentDescription = stringResource(R.string.detail_upload_file),
                                tint = CyanPulse,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.detail_upload_file),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }

                    if (state.isUploadingAttachment) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CircularProgressIndicator(
                                color = CyanPulse,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.detail_uploading),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPulse
                            )
                        }
                    }
                }

                if (state.pendingReplyAttachments.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.pendingReplyAttachments.forEach { att ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = CyanPulse.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "📎 ${att.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = "✕",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanPulse,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { onRemoveReplyAttachment(att.id) }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("remove_reply_attachment_${att.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                val canSend = (replyText.isNotBlank() || state.pendingReplyAttachments.isNotEmpty()) &&
                    !state.isSendingMessage &&
                    !state.isUploadingAttachment

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp),
                        shape = RoundedCornerShape(25.dp),
                        color = WatchSurface,
                        border = if (selectedOptionKey != null) {
                            BorderStroke(1.2.dp, AmberSignal.copy(alpha = 0.7f))
                        } else {
                            BorderStroke(0.8.dp, Color.White.copy(alpha = 0.08f))
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (replyText.isEmpty()) {
                                Text(
                                    text = stringResource(
                                        if (questionPrompt != null) R.string.detail_custom_reply_hint
                                        else R.string.detail_reply_hint
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = replyText,
                                onValueChange = {
                                    replyText = it
                                    selectedOptionKey = null
                                },
                                maxLines = 2,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                cursorBrush = SolidColor(CyanPulse),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reply_input")
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(50.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canSend) {
                                val toSend = replyText
                                replyText = ""
                                selectedOptionKey = null
                                onSendMessage(toSend)
                            }
                            .testTag("send_reply_button"),
                        shape = CircleShape,
                        color = if (canSend) CyanPulse else WatchSurfaceHigh
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.isSendingMessage) {
                                CircularProgressIndicator(
                                    color = WatchBlack,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.detail_send),
                                    tint = if (canSend) WatchBlack else TextSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

    }

    if (state.isLoadingFilePreview) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WatchBlack.copy(alpha = 0.7f))
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = WatchSurfaceHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = CyanPulse,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.detail_preview_loading),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }

    val preview = state.filePreview
    if (preview != null) {
        WatchFilePreviewOverlay(
            preview = preview,
            onBack = onDismissFilePreview,
            onOpenInBrowser = { openInWatchBrowser(preview.url) }
        )
    }
    }
}

@Composable
private fun WatchFilePreviewOverlay(
    preview: FilePreviewState,
    onBack: () -> Unit,
    onOpenInBrowser: () -> Unit
) {
    BackHandler(onBack = onBack)
    val liquidGlassController = rememberLiquidGlassController()
    var wrapLines by remember(preview.url) { mutableStateOf(true) }
    val extBadge = preview.title.substringAfterLast('.', "").uppercase()
        .takeIf { it.isNotBlank() && it != preview.title.uppercase() && it.length <= 6 }
    val topBadge = when {
        preview.truncated -> stringResource(R.string.detail_preview_truncated)
        extBadge != null -> extBadge
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassScene()
            .testTag("file_preview_overlay")
    ) {
        WatchTopBar(
            title = preview.title,
            badge = topBadge
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .liquidGlassBackdrop(liquidGlassController),
                shape = RoundedCornerShape(22.dp),
                color = WatchSurface,
                border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.25f))
            ) {
                val vScroll = rememberScrollState()
                val hScroll = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(vScroll)
                        .let { mod -> if (wrapLines) mod else mod.horizontalScroll(hScroll) }
                        .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 86.dp)
                ) {
                    Text(
                        text = preview.content,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 16.sp
                        ),
                        color = TextPrimary,
                        softWrap = wrapLines,
                        modifier = Modifier.testTag("file_preview_content")
                    )
                }
            }

            LiquidGlassBottomBar(
                controller = liquidGlassController,
                modifier = Modifier.align(Alignment.BottomCenter),
                bottomPadding = 10.dp
            ) {
                LiquidGlassBottomButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                    testTag = "close_file_preview_button",
                    modifier = Modifier.weight(0.85f)
                )
                LiquidGlassBottomButton(
                    label = stringResource(
                        if (wrapLines) R.string.detail_preview_nowrap else R.string.detail_preview_wrap
                    ),
                    onClick = { wrapLines = !wrapLines },
                    testTag = "toggle_preview_wrap_button",
                    modifier = Modifier.weight(1.05f)
                )
                LiquidGlassBottomButton(
                    label = stringResource(R.string.detail_preview_browser),
                    onClick = onOpenInBrowser,
                    isPrimary = true,
                    testTag = "open_preview_browser_button",
                    modifier = Modifier.weight(1.1f)
                )
            }
        }
    }
}

@Composable
private fun ExpressiveDecisionOptionsCard(
    prompt: DevinQuestionPrompt,
    selectedKey: String?,
    isSending: Boolean,
    onSelectOption: (DevinOption) -> Unit,
    onSendImmediate: (DevinOption) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("decision_options_card"),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF1E1505),
        border = BorderStroke(1.2.dp, AmberSignal.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (prompt.isApprovalGate) R.string.detail_approval_title
                        else R.string.detail_decision_title
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = AmberOnContainer
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AmberContainer
                ) {
                    Text(
                        text = "${prompt.options.size} 项",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberSignal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            prompt.options.forEach { option ->
                val isSelected = selectedKey == option.key
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !isSending) { onSelectOption(option) }
                        .testTag("decision_option_${option.key}"),
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) AmberContainer else WatchSurfaceHigh,
                    border = if (isSelected) {
                        BorderStroke(1.5.dp, AmberSignal)
                    } else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(26.dp),
                            shape = CircleShape,
                            color = if (isSelected) AmberSignal else CyanMuted
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = option.key,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) WatchBlack else CyanOnContainer
                                )
                            }
                        }

                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) AmberOnContainer else TextPrimary,
                            modifier = Modifier.weight(1f)
                        )

                        if (isSelected) {
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 34.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(enabled = !isSending) { onSendImmediate(option) }
                                    .testTag("decision_send_${option.key}"),
                                shape = RoundedCornerShape(50),
                                color = CyanPulse
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.detail_option_send),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = WatchBlack
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val MESSAGE_URL_REGEX = Regex("""https?://[^\s<>"'`\])\}，。；：！？、]+""")

@Composable
private fun ExpressiveMessageBubble(
    message: DevinMessage,
    onLinkClick: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val align = if (message.isFromUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleColor = if (message.isFromUser) WatchSurfaceUserBubble else WatchSurface
    val shape = if (message.isFromUser) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    }
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val annotatedBody = remember(message.text) {
        buildMessageAnnotatedText(message.text) { url -> currentOnLinkClick(url) }
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = align
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(shape)
                .clickable { expanded = !expanded },
            shape = shape,
            color = bubbleColor
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (message.isFromUser) "YOU" else "DEVIN",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (message.isFromUser) CyanOnContainer else EmeraldMint
                    )
                    if (message.displayTime.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = message.displayTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Text(
                    text = annotatedBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = if (expanded) Int.MAX_VALUE else 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun buildMessageAnnotatedText(
    raw: String,
    onLinkClick: (String) -> Unit
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in MESSAGE_URL_REGEX.findAll(raw)) {
        val start = match.range.first
        if (start > cursor) {
            append(raw.substring(cursor, start))
        }
        val cleanUrl = match.value.trimEnd('.', ',', ';', ':', '!', '?')
        val trailingCount = match.value.length - cleanUrl.length
        if (cleanUrl.isNotEmpty()) {
            withLink(
                LinkAnnotation.Clickable(
                    tag = cleanUrl,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = CyanPulse,
                            textDecoration = TextDecoration.Underline
                        )
                    ),
                    linkInteractionListener = { onLinkClick(cleanUrl) }
                )
            ) {
                append(cleanUrl)
            }
        }
        if (trailingCount > 0) {
            append(match.value.takeLast(trailingCount))
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        append(raw.substring(cursor))
    }
}

@Composable
private fun TonalPillButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

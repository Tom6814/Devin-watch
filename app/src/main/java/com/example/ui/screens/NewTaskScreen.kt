package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ApiVersion
import com.example.data.model.DevinModelMode
import com.example.ui.WatchUiState
import com.example.ui.components.ExpressiveSegmentedChip
import com.example.ui.components.WatchErrorBanner
import com.example.ui.components.WatchTopBar
import com.example.ui.components.accentColor
import com.example.ui.liquid.LiquidGlassBottomBar
import com.example.ui.liquid.LiquidGlassBottomButton
import com.example.ui.liquid.liquidGlassBackdrop
import com.example.ui.liquid.liquidGlassScene
import com.example.ui.liquid.rememberLiquidGlassController
import com.example.ui.components.containerColor
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceHigh

private data class TaskPreset(val label: String, val template: String)

private val Presets = listOf(
    TaskPreset("修 Bug", "排查并修复以下问题："),
    TaskPreset("看 PR", "审查最新 PR 并列出潜在风险和修改建议："),
    TaskPreset("补测试", "为以下模块编写单元测试并验证通过："),
    TaskPreset("解释代码", "分析以下仓库/文件的核心逻辑："),
    TaskPreset("写脚本", "编写并测试一个自动化脚本：")
)

private val AcuOptions = listOf<Int?>(null, 2, 5, 10)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTaskScreen(
    state: WatchUiState,
    onBack: () -> Unit,
    onSaveCustomModel: (String) -> Unit,
    onRemoveCustomModel: (String) -> Unit,
    onPickAttachmentUri: (Uri) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onLaunch: (
        prompt: String,
        title: String?,
        maxAcuLimit: Int?,
        bypassApproval: Boolean,
        modelMode: DevinModelMode,
        customModelSlug: String,
        playbookId: String?,
        repos: List<String>
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    val liquidGlassController = rememberLiquidGlassController()
    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickAttachmentUri(uri)
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickAttachmentUri(uri)
    }

    var prompt by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var reposInput by remember { mutableStateOf("") }
    var selectedPlaybookId by remember { mutableStateOf<String?>(null) }
    var selectedAcu by remember { mutableStateOf<Int?>(null) }
    var selectedModel by remember(state.config.defaultModel) {
        mutableStateOf(state.config.defaultModel)
    }
    var customModelSlug by remember(state.config.customModelSlug) {
        mutableStateOf(state.config.customModelSlug)
    }
    var bypassApproval by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    val activeModelBadge = if (selectedModel == DevinModelMode.CUSTOM && customModelSlug.isNotBlank()) {
        customModelSlug.trim()
    } else {
        selectedModel.shortLabel
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassScene()
            .imePadding()
    ) {
        WatchTopBar(
            title = stringResource(R.string.new_task_title),
            badge = activeModelBadge
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassScene()
                    .liquidGlassBackdrop(liquidGlassController)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            // Expressive Model Selector Strip (including Preview modes)
            Text(
                text = stringResource(R.string.new_task_model),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_selector_row"),
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    items = state.config.savedCustomModels,
                    key = { "saved_$it" }
                ) { savedSlug ->
                    val isSelected = selectedModel == DevinModelMode.CUSTOM &&
                        customModelSlug.trim().equals(savedSlug, ignoreCase = true)
                    val corner by animateDpAsState(
                        targetValue = if (isSelected) 24.dp else 14.dp,
                        animationSpec = ExpressiveMotion.SpatialDp,
                        label = "saved_model_corner"
                    )
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(corner))
                            .clickable {
                                selectedModel = DevinModelMode.CUSTOM
                                customModelSlug = savedSlug
                            }
                            .testTag("saved_model_option_$savedSlug"),
                        shape = RoundedCornerShape(corner),
                        color = if (isSelected) DevinModelMode.CUSTOM.containerColor() else WatchSurface,
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, CyanPulse.copy(alpha = 0.8f))
                        } else null
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = savedSlug,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) CyanPulse else TextPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = CyanPulse.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.model_saved_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanPulse,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "已保存 Preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) CyanPulse.copy(alpha = 0.85f) else TextSecondary
                            )
                        }
                    }
                }

                items(
                    items = DevinModelMode.entries,
                    key = { it.name }
                ) { mode ->
                    val isSelected = selectedModel == mode && (
                        mode != DevinModelMode.CUSTOM ||
                            state.config.savedCustomModels.none { it.equals(customModelSlug.trim(), ignoreCase = true) }
                        )
                    val corner by animateDpAsState(
                        targetValue = if (isSelected) 24.dp else 14.dp,
                        animationSpec = ExpressiveMotion.SpatialDp,
                        label = "model_corner"
                    )
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) mode.containerColor() else WatchSurface,
                        animationSpec = ExpressiveMotion.EffectsColor,
                        label = "model_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) mode.accentColor() else TextSecondary,
                        animationSpec = ExpressiveMotion.EffectsColor,
                        label = "model_fg"
                    )

                    Surface(
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(corner))
                            .clickable { selectedModel = mode }
                            .testTag("model_option_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(corner),
                        color = bg,
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, mode.accentColor().copy(alpha = 0.7f))
                        } else null
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) fg else TextPrimary
                                )
                                if (mode.isPreview) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = mode.accentColor().copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.preview_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = mode.accentColor(),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = mode.hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) fg.copy(alpha = 0.85f) else TextSecondary
                            )
                        }
                    }
                }
            }

            if (selectedModel == DevinModelMode.CUSTOM) {
                val trimmedSlug = customModelSlug.trim()
                val alreadySaved = state.config.savedCustomModels.any {
                    it.equals(trimmedSlug, ignoreCase = true)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = WatchSurface,
                        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.5f))
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            if (customModelSlug.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.new_task_custom_model_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            BasicTextField(
                                value = customModelSlug,
                                onValueChange = { customModelSlug = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                                cursorBrush = SolidColor(CyanPulse),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_model_slug_input")
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = trimmedSlug.isNotEmpty() && !alreadySaved) {
                                onSaveCustomModel(trimmedSlug)
                            }
                            .testTag("save_custom_model_button"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (trimmedSlug.isNotEmpty() && !alreadySaved) CyanPulse else WatchSurfaceHigh
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (alreadySaved) stringResource(R.string.model_saved_badge)
                                else stringResource(R.string.model_save_action),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (trimmedSlug.isNotEmpty() && !alreadySaved) WatchBlack else TextSecondary
                            )
                        }
                    }
                }

                if (state.config.savedCustomModels.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.config.savedCustomModels.forEach { saved ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = WatchSurfaceHigh
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = saved,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        modifier = Modifier.clickable { customModelSlug = saved }
                                    )
                                    Text(
                                        text = "✕",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        modifier = Modifier
                                            .clickable { onRemoveCustomModel(saved) }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("remove_saved_model_$saved")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1-Tap Playbooks (Synced with devin-cli / devin-mcp !macros)
            if (state.playbooks.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.new_task_playbooks),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playbook_selector_row"),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = state.playbooks,
                        key = { it.id }
                    ) { pb ->
                        val isSelected = selectedPlaybookId == pb.id
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(if (isSelected) 22.dp else 14.dp))
                                .clickable {
                                    if (isSelected) {
                                        selectedPlaybookId = null
                                    } else {
                                        selectedPlaybookId = pb.id
                                        if (prompt.isBlank() && pb.body.isNotBlank()) {
                                            prompt = pb.body
                                        }
                                    }
                                }
                                .testTag("playbook_option_${pb.id}"),
                            shape = RoundedCornerShape(if (isSelected) 22.dp else 14.dp),
                            color = if (isSelected) CyanPulse.copy(alpha = 0.16f) else WatchSurface,
                            border = if (isSelected) BorderStroke(1.5.dp, CyanPulse) else null
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = pb.macro ?: pb.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) CyanPulse else TextPrimary
                                )
                                if (pb.macro != null) {
                                    Text(
                                        text = pb.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Watch-friendly 1-tap Prompt Templates (Expressive Pill Flow)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Presets.forEach { preset ->
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                prompt = if (prompt.isBlank()) preset.template else "$prompt\n${preset.template}"
                            }
                            .testTag("preset_${preset.label}"),
                        shape = RoundedCornerShape(50),
                        color = WatchSurfaceHigh
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanPulse
                            )
                        }
                    }
                }
            }

            // Expressive Tonal Prompt Box
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 108.dp),
                shape = RoundedCornerShape(22.dp),
                color = WatchSurface,
                border = if (prompt.isNotBlank()) {
                    BorderStroke(1.5.dp, CyanPulse.copy(alpha = 0.6f))
                } else {
                    BorderStroke(0.8.dp, TextPrimary.copy(alpha = 0.08f))
                }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    if (prompt.isEmpty()) {
                        Text(
                            text = stringResource(R.string.new_task_prompt_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    BasicTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                        cursorBrush = SolidColor(CyanPulse),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 82.dp)
                            .testTag("new_task_prompt_input")
                    )
                }
            }

            // Watch Attachment Upload (Zero-Permission Photo Picker & SAF File Picker)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !state.isUploadingAttachment) {
                            pickImageLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("pick_task_image_button"),
                    shape = RoundedCornerShape(50),
                    color = WatchSurfaceHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_image),
                            contentDescription = stringResource(R.string.detail_upload_image),
                            tint = CyanPulse,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.detail_upload_image),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !state.isUploadingAttachment) {
                            pickFileLauncher.launch(arrayOf("*/*"))
                        }
                        .testTag("pick_task_file_button"),
                    shape = RoundedCornerShape(50),
                    color = WatchSurfaceHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_attach_file),
                            contentDescription = stringResource(R.string.detail_upload_file),
                            tint = CyanPulse,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.detail_upload_file),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                if (state.isUploadingAttachment) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyanPulse,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.detail_uploading),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse
                        )
                    }
                }
            }

            if (state.pendingNewTaskAttachments.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.pendingNewTaskAttachments.forEach { att ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = CyanPulse.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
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
                                        .clickable { onRemoveAttachment(att.id) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("remove_task_attachment_${att.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Optional Advanced Toggle
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showAdvanced = !showAdvanced }
                    .testTag("toggle_advanced_options"),
                shape = RoundedCornerShape(16.dp),
                color = WatchSurface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showAdvanced) "▾ 收起高级参数" else "▸ ${stringResource(R.string.new_task_advanced_toggle)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            if (showAdvanced) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = WatchSurface
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = WatchSurfaceHigh
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                if (title.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.new_task_title_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                BasicTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                                    cursorBrush = SolidColor(CyanPulse),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_task_title_input")
                                )
                            }
                        }

                        if (state.config.resolvedVersion() == ApiVersion.V3 || state.isDemoMode) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = WatchSurfaceHigh
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    if (reposInput.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.new_task_repos_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    BasicTextField(
                                        value = reposInput,
                                        onValueChange = { reposInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                                        cursorBrush = SolidColor(CyanPulse),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("new_task_repos_input")
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.new_task_acu_limit),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            AcuOptions.forEachIndexed { idx, limit ->
                                ExpressiveSegmentedChip(
                                    label = limit?.toString() ?: "不限",
                                    selected = selectedAcu == limit,
                                    onClick = { selectedAcu = limit },
                                    testTag = "acu_limit_${limit ?: "none"}",
                                    isFirst = idx == 0,
                                    isLast = idx == AcuOptions.lastIndex,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (state.config.resolvedVersion() == ApiVersion.V3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.new_task_bypass),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary
                                )
                                Switch(
                                    checked = bypassApproval,
                                    onCheckedChange = { bypassApproval = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = WatchBlack,
                                        checkedTrackColor = CyanPulse
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                WatchErrorBanner(message = state.errorMessage)
            }
        }

            LiquidGlassBottomBar(
                controller = liquidGlassController,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                LiquidGlassBottomButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                    testTag = "bottom_back_button",
                    modifier = Modifier.weight(0.65f)
                )
                LiquidGlassBottomButton(
                    icon = Icons.Filled.PlayArrow,
                    label = if (state.isCreatingSession) {
                        stringResource(R.string.new_task_launching)
                    } else {
                        "${stringResource(R.string.new_task_launch)} · $activeModelBadge"
                    },
                    onClick = {
                        val parsedRepos = reposInput
                            .split(',', ' ', '\n')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        onLaunch(
                            prompt,
                            title.takeIf { it.isNotBlank() },
                            selectedAcu,
                            bypassApproval,
                            selectedModel,
                            customModelSlug,
                            selectedPlaybookId,
                            parsedRepos
                        )
                    },
                    enabled = (prompt.isNotBlank() || state.pendingNewTaskAttachments.isNotEmpty()) &&
                        !state.isCreatingSession &&
                        !state.isUploadingAttachment,
                    isLoading = state.isCreatingSession,
                    isPrimary = true,
                    testTag = "launch_session_button",
                    modifier = Modifier.weight(1.65f)
                )
            }
        }
    }
}

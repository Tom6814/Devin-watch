package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ApiVersion
import com.example.data.model.DevinConfig
import com.example.data.model.DevinModelMode
import com.example.ui.ConnectionTestState
import com.example.ui.WatchUiState
import com.example.ui.components.ExpressiveSegmentedChip
import com.example.ui.components.WatchTopBar
import com.example.ui.components.accentColor
import com.example.ui.liquid.LiquidGlassBottomBar
import com.example.ui.liquid.LiquidGlassBottomButton
import com.example.ui.liquid.liquidGlassBackdrop
import com.example.ui.liquid.liquidGlassScene
import com.example.ui.liquid.rememberLiquidGlassController
import com.example.ui.components.containerColor
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralOnContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WatchBlack
import com.example.ui.theme.WatchSurface
import com.example.ui.theme.WatchSurfaceHigh
import kotlin.math.abs

private val PollOptions = listOf(0, 10, 15, 30, 60)

private data class FontScaleOption(val label: String, val scale: Float)

private val FontScaleOptions = listOf(
    FontScaleOption("小", 0.9f),
    FontScaleOption("标准", 1.0f),
    FontScaleOption("大字", 1.15f)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: WatchUiState,
    onBack: () -> Unit,
    onDetectOrg: (DevinConfig, (String) -> Unit) -> Unit,
    onSaveCustomModel: (String) -> Unit,
    onRemoveCustomModel: (String) -> Unit,
    onSaveOnly: (DevinConfig) -> Unit,
    onTestAndSave: (DevinConfig) -> Unit
) {
    BackHandler(onBack = onBack)

    val liquidGlassController = rememberLiquidGlassController()
    val clipboard = LocalClipboardManager.current
    var apiKey by remember(state.config) { mutableStateOf(state.config.apiKey) }
    var orgId by remember(state.config) { mutableStateOf(state.config.orgId) }
    var baseUrl by remember(state.config) { mutableStateOf(state.config.baseUrl) }
    var apiVersion by remember(state.config) { mutableStateOf(state.config.apiVersion) }
    var pollSeconds by remember(state.config) { mutableStateOf(state.config.pollIntervalSeconds) }
    var fontScale by remember(state.config) { mutableFloatStateOf(state.config.fontScale) }
    var defaultModel by remember(state.config) { mutableStateOf(state.config.defaultModel) }
    var customModelSlug by remember(state.config) { mutableStateOf(state.config.customModelSlug) }
    var showKey by remember { mutableStateOf(false) }

    val draftConfig = DevinConfig(
        apiKey = apiKey.trim(),
        orgId = orgId.trim(),
        baseUrl = baseUrl.trim(),
        apiVersion = apiVersion,
        pollIntervalSeconds = pollSeconds,
        fontScale = fontScale,
        defaultModel = defaultModel,
        customModelSlug = customModelSlug.trim(),
        savedCustomModels = state.config.savedCustomModels
    )
    val needsOrgId = draftConfig.resolvedVersion() == ApiVersion.V3

    Column(
        modifier = Modifier
            .fillMaxSize()
            .liquidGlassScene()
            .imePadding()
    ) {
        WatchTopBar(
            title = stringResource(R.string.settings_title),
            badge = draftConfig.resolvedVersion().label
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
            // Default Model Selection (Connected Expressive Pill Strip)
            Text(
                text = stringResource(R.string.settings_default_model),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(
                    items = state.config.savedCustomModels,
                    key = { "settings_saved_$it" }
                ) { savedSlug ->
                    val isSelected = defaultModel == DevinModelMode.CUSTOM &&
                        customModelSlug.trim().equals(savedSlug, ignoreCase = true)
                    ExpressiveSegmentedChip(
                        label = savedSlug,
                        selected = isSelected,
                        onClick = {
                            defaultModel = DevinModelMode.CUSTOM
                            customModelSlug = savedSlug
                        },
                        testTag = "settings_saved_model_$savedSlug",
                        isFirst = true,
                        isLast = true,
                        selectedContainer = DevinModelMode.CUSTOM.containerColor(),
                        selectedContent = DevinModelMode.CUSTOM.accentColor()
                    )
                }

                val modes = DevinModelMode.entries
                itemsIndexed(modes) { idx, mode ->
                    val isSelected = defaultModel == mode && (
                        mode != DevinModelMode.CUSTOM ||
                            state.config.savedCustomModels.none { it.equals(customModelSlug.trim(), ignoreCase = true) }
                        )
                    ExpressiveSegmentedChip(
                        label = mode.shortLabel,
                        selected = isSelected,
                        onClick = { defaultModel = mode },
                        testTag = "settings_model_${mode.name.lowercase()}",
                        isFirst = idx == 0,
                        isLast = idx == modes.lastIndex,
                        selectedContainer = mode.containerColor(),
                        selectedContent = mode.accentColor()
                    )
                }
            }

            if (defaultModel == DevinModelMode.CUSTOM) {
                val trimmedSlug = customModelSlug.trim()
                val alreadySaved = state.config.savedCustomModels.any {
                    it.equals(trimmedSlug, ignoreCase = true)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        WatchMonoInputField(
                            value = customModelSlug,
                            onValueChange = { customModelSlug = it },
                            placeholder = stringResource(R.string.new_task_custom_model_hint),
                            testTag = "settings_custom_model_input"
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = trimmedSlug.isNotEmpty() && !alreadySaved) {
                                onSaveCustomModel(trimmedSlug)
                            }
                            .testTag("settings_save_custom_model_button"),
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
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Watch Text Scale
            Text(
                text = stringResource(R.string.settings_font_scale),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FontScaleOptions.forEachIndexed { idx, option ->
                    ExpressiveSegmentedChip(
                        label = option.label,
                        selected = abs(fontScale - option.scale) < 0.04f,
                        onClick = { fontScale = option.scale },
                        testTag = "font_scale_${option.label}",
                        isFirst = idx == 0,
                        isLast = idx == FontScaleOptions.lastIndex,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // API Version Selector
            Text(
                text = stringResource(R.string.settings_api_mode),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val versions = ApiVersion.entries
                versions.forEachIndexed { idx, version ->
                    ExpressiveSegmentedChip(
                        label = version.label,
                        selected = apiVersion == version,
                        onClick = { apiVersion = version },
                        testTag = "mode_${version.name.lowercase()}",
                        isFirst = idx == 0,
                        isLast = idx == versions.lastIndex,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // API Key Input + Paste / Show
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_api_key),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (showKey) "隐藏" else "显示",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPulse,
                        modifier = Modifier
                            .clickable { showKey = !showKey }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_paste),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPulse,
                        modifier = Modifier
                            .clickable {
                                clipboard.getText()?.text?.let { pasted ->
                                    apiKey = pasted.trim()
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("paste_key_button")
                    )
                }
            }
            WatchMonoInputField(
                value = apiKey,
                onValueChange = { apiKey = it },
                placeholder = "apk_user_... / cog_...",
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                testTag = "api_key_input"
            )

            // Org ID Input (Required for v3)
            if (needsOrgId) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_org_id),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(
                                if (state.isDetectingOrg) R.string.settings_detecting_org
                                else R.string.settings_detect_org
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (apiKey.isNotBlank() && !state.isDetectingOrg) CyanPulse else TextSecondary,
                            modifier = Modifier
                                .clickable(enabled = apiKey.isNotBlank() && !state.isDetectingOrg) {
                                    onDetectOrg(draftConfig) { detected ->
                                        orgId = detected
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("detect_org_button")
                        )
                        Text(
                            text = stringResource(R.string.settings_paste),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse,
                            modifier = Modifier
                                .clickable {
                                    clipboard.getText()?.text?.let { pasted ->
                                        orgId = pasted.trim()
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }
                WatchMonoInputField(
                    value = orgId,
                    onValueChange = { orgId = it },
                    placeholder = "org_...",
                    testTag = "org_id_input"
                )
            }

            // Battery-smart Polling Interval
            Text(
                text = stringResource(R.string.settings_poll_interval),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                PollOptions.forEachIndexed { idx, sec ->
                    ExpressiveSegmentedChip(
                        label = if (sec == 0) "关" else "${sec}s",
                        selected = pollSeconds == sec,
                        onClick = { pollSeconds = sec },
                        testTag = "poll_$sec",
                        isFirst = idx == 0,
                        isLast = idx == PollOptions.lastIndex,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Base URL
            Text(
                text = stringResource(R.string.settings_base_url),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            WatchMonoInputField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                placeholder = DevinConfig.DEFAULT_BASE_URL,
                testTag = "base_url_input"
            )

            // Connection Test Feedback
            when (val testState = state.connectionTestState) {
                ConnectionTestState.Idle -> Unit
                ConnectionTestState.Testing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CyanPulse,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "正在验证会话接口…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                is ConnectionTestState.Success -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = EmeraldContainer
                    ) {
                        Text(
                            text = testState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                is ConnectionTestState.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CoralContainer
                    ) {
                        Text(
                            text = testState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralOnContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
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
                    modifier = Modifier.weight(0.6f)
                )
                LiquidGlassBottomButton(
                    label = stringResource(R.string.settings_save_only),
                    onClick = { onSaveOnly(draftConfig) },
                    testTag = "save_only_button",
                    modifier = Modifier.weight(0.95f)
                )
                LiquidGlassBottomButton(
                    label = stringResource(R.string.settings_save_test_short),
                    onClick = { onTestAndSave(draftConfig) },
                    enabled = apiKey.isNotBlank(),
                    isLoading = state.connectionTestState is ConnectionTestState.Testing,
                    isPrimary = true,
                    testTag = "test_save_button",
                    modifier = Modifier.weight(1.25f)
                )
            }
        }
    }
}

@Composable
private fun WatchMonoInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp),
        shape = RoundedCornerShape(16.dp),
        color = WatchSurface,
        border = BorderStroke(0.8.dp, TextPrimary.copy(alpha = 0.08f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = visualTransformation,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                cursorBrush = SolidColor(CyanPulse),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            )
        }
    }
}

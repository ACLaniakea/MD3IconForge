package com.md3iconforge.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.AiPreset
import com.md3iconforge.app.data.AiProviderType
import com.md3iconforge.app.data.AppColorStyle
import com.md3iconforge.app.data.AppThemeMode
import com.md3iconforge.app.data.HookMode
import com.md3iconforge.app.data.PromptPreset
import com.md3iconforge.app.util.RootCheckState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SettingsTab(state: MainUiState, viewModel: MainViewModel) {
    val hook = state.hookConfig
    var aiDraft by remember(state.aiConfig) { mutableStateOf(state.aiConfig) }
    var editingProviderId by remember(state.activeProviderId) { mutableStateOf(state.activeProviderId) }
    var providerName by remember(state.activeProviderId, state.savedProviders) {
        val active = state.savedProviders.firstOrNull { it.id == state.activeProviderId }
        mutableStateOf(active?.name ?: "")
    }
    var showApiKey by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showSavePromptDialog by remember { mutableStateOf(false) }
    var showCrashLogDialog by remember { mutableStateOf(false) }
    var crashLogText by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    val allPromptPresets = remember(state.savedPromptPresets) {
        PromptPreset.BUILT_IN_PRESETS + state.savedPromptPresets
    }
    val activePromptObj = allPromptPresets.firstOrNull { it.id == state.activePromptPresetId }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ExpandableSectionCard(
                title = "外观与主题",
                summary = "${state.themeConfig.themeMode.displayName}，${state.themeConfig.colorStyle.displayName}",
                initiallyExpanded = false
            ) {
                Text("深色模式", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppThemeMode.entries, key = { it.id }) { mode ->
                        FilterChip(
                            selected = state.themeConfig.themeMode == mode,
                            onClick = {
                                viewModel.updateThemeConfig(state.themeConfig.copy(themeMode = mode))
                            },
                            label = { Text(mode.displayName) }
                        )
                    }
                }
                Text("色彩风格", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AppColorStyle.entries, key = { it.id }) { style ->
                        FilterChip(
                            selected = state.themeConfig.colorStyle == style,
                            onClick = {
                                viewModel.updateThemeConfig(state.themeConfig.copy(colorStyle = style))
                            },
                            label = { Text(style.displayName) }
                        )
                    }
                }
            }
        }

        item {
            ExpandableSectionCard(
                title = "Hook 与图标渲染",
                summary = "${if (hook.enabled) "已启用" else "已暂停"}，${hook.mode.displayName}，缩放 ${(hook.iconScale * 100).toInt()}%",
                initiallyExpanded = false
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("全局图标替换", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = hook.enabled,
                        onCheckedChange = { viewModel.updateHookConfig(hook.copy(enabled = it)) }
                    )
                }

                HorizontalDivider()
                Text("替换模式", style = MaterialTheme.typography.titleSmall)
                HookMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateHookConfig(hook.copy(mode = mode)) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = hook.mode == mode,
                            onClick = { viewModel.updateHookConfig(hook.copy(mode = mode)) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text(
                    "单色图标安全区缩放：${(hook.iconScale * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = hook.iconScale,
                    onValueChange = { viewModel.updateHookConfig(hook.copy(iconScale = it)) },
                    valueRange = 0.32f..0.65f
                )
                OutlinedButton(
                    onClick = { viewModel.rerenderAllSvgIcons() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("按缩放重绘 SVG")
                }
            }
        }

        item {
            val activeProvider = state.savedProviders.firstOrNull { it.id == state.activeProviderId }
            val aiSummary = if (aiDraft.apiKey.isBlank()) {
                "尚未填写 API Key（点此展开配置）"
            } else {
                "${activeProvider?.name ?: aiDraft.providerType.displayName} / ${aiDraft.model}"
            }
            ExpandableSectionCard(
                title = "AI 模型与提供商",
                summary = aiSummary,
                initiallyExpanded = aiDraft.apiKey.isBlank()
            ) {
                if (state.savedProviders.isNotEmpty()) {
                    Text("已保存提供商（点击切换）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.savedProviders, key = { it.id }) { p ->
                            FilterChip(
                                selected = p.id == state.activeProviderId,
                                onClick = {
                                    editingProviderId = p.id
                                    providerName = p.name
                                    viewModel.selectProviderProfile(p.id)
                                },
                                label = { Text("${p.name} (${p.model})") }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            AssistChip(
                                onClick = {
                                    editingProviderId = null
                                    providerName = ""
                                    aiDraft = aiDraft.copy(apiKey = "")
                                },
                                label = { Text("+ 新建提供商") }
                            )
                        }
                        val activeId = state.activeProviderId
                        if (activeId != null) {
                            item {
                                AssistChip(
                                    onClick = {
                                        viewModel.deleteProviderProfile(activeId)
                                        editingProviderId = null
                                    },
                                    label = { Text("删除当前提供商") }
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }

                OutlinedTextField(
                    value = providerName,
                    onValueChange = { providerName = it },
                    label = { Text("提供商名称（例如：主力 OpenRouter）") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text("快捷预设", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AiPreset.PRESETS, key = { it.name }) { preset ->
                        AssistChip(
                            onClick = {
                                if (providerName.isBlank()) providerName = preset.name
                                aiDraft = aiDraft.copy(
                                    providerType = preset.providerType,
                                    baseUrl = preset.baseUrl,
                                    model = preset.model
                                )
                            },
                            label = { Text(preset.name) }
                        )
                    }
                }

                Text("接口协议", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AiProviderType.entries, key = { it.id }) { provider ->
                        FilterChip(
                            selected = aiDraft.providerType == provider,
                            onClick = {
                                val (defaultUrl, defaultModel) = when (provider) {
                                    AiProviderType.GEMINI -> "https://generativelanguage.googleapis.com" to "gemini-2.5-flash"
                                    AiProviderType.ANTHROPIC -> "https://api.anthropic.com" to "claude-sonnet-4-20250514"
                                    AiProviderType.OPENAI_COMPATIBLE -> "https://api.openai.com/v1" to "gpt-4o"
                                }
                                aiDraft = aiDraft.copy(
                                    providerType = provider,
                                    baseUrl = defaultUrl,
                                    model = defaultModel
                                )
                            },
                            label = { Text(provider.displayName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = aiDraft.baseUrl,
                    onValueChange = { aiDraft = aiDraft.copy(baseUrl = it) },
                    label = { Text("Base URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = aiDraft.apiKey,
                    onValueChange = { aiDraft = aiDraft.copy(apiKey = it) },
                    label = { Text("API Key") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showApiKey = !showApiKey }) {
                            Text(if (showApiKey) "隐藏" else "显示")
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = aiDraft.model,
                        onValueChange = { aiDraft = aiDraft.copy(model = it) },
                        label = { Text("模型名称 (需支持视觉输入)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    FilledTonalButton(
                        onClick = { viewModel.fetchAvailableModels(aiDraft) },
                        enabled = !state.isFetchingModels
                    ) {
                        if (state.isFetchingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("获取模型")
                        }
                    }
                }

                if (state.availableModels.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showModelPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("从已获取列表选择模型（共 ${state.availableModels.size} 个）")
                    }
                }

                Text("批量并发数", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(1, 2, 3, 4), key = { it }) { count ->
                        FilterChip(
                            selected = aiDraft.concurrency == count,
                            onClick = { aiDraft = aiDraft.copy(concurrency = count) },
                            label = { Text("${count} 路") }
                        )
                    }
                }

                Button(
                    onClick = { viewModel.updateAiConfig(aiDraft) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("应用配置")
                }
                FilledTonalButton(
                    onClick = {
                        viewModel.updateAiConfig(aiDraft)
                        viewModel.saveProviderProfile(providerName, aiDraft, editingProviderId)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("保存提供商")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.updateAiConfig(aiDraft)
                        viewModel.testAiConnection()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("测试连接")
                }
            }
        }

        item {
            ExpandableSectionCard(
                title = "重绘提示词库",
                summary = "当前：${activePromptObj?.name ?: "自定义"}（共 ${allPromptPresets.size} 套）",
                initiallyExpanded = false
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(allPromptPresets, key = { it.id }) { preset ->
                        FilterChip(
                            selected = state.activePromptPresetId == preset.id,
                            onClick = {
                                aiDraft = aiDraft.copy(customPrompt = preset.prompt)
                                viewModel.selectPromptPreset(preset)
                            },
                            label = { Text(preset.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = aiDraft.customPrompt,
                    onValueChange = { aiDraft = aiDraft.copy(customPrompt = it) },
                    label = { Text("当前提示词内容 (Prompt)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 5
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        AssistChip(
                            onClick = { showSavePromptDialog = true },
                            label = { Text("保存为我的提示词") }
                        )
                    }
                    if (activePromptObj != null && !activePromptObj.isBuiltIn) {
                        item {
                            AssistChip(
                                onClick = { viewModel.deleteCustomPromptPreset(activePromptObj.id) },
                                label = { Text("删除此预设") }
                            )
                        }
                    }
                    item {
                        AssistChip(
                            onClick = { aiDraft = aiDraft.copy(customPrompt = AiConfig.DEFAULT_AI_PROMPT) },
                            label = { Text("恢复默认") }
                        )
                    }
                }
                Button(
                    onClick = { viewModel.updateAiConfig(aiDraft) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("应用当前提示词")
                }
            }
        }

        item {
            ExpandableSectionCard(
                title = "Token 消耗记录",
                summary = "累计 ${state.tokenStats.totalCalls} 次，${state.tokenStats.totalTokens} tokens",
                initiallyExpanded = false
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "最近 ${state.tokenHistory.take(20).size} 条调用明细",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { viewModel.resetTokenStats() },
                        enabled = state.tokenHistory.isNotEmpty() || state.tokenStats.totalCalls > 0
                    ) {
                        Text("清空记录")
                    }
                }
                if (state.tokenHistory.isEmpty()) {
                    Text(
                        "暂无 AI 生图调用记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.tokenHistory.take(20).forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${entry.appLabel} (${entry.model})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = timeFmt.format(Date(entry.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "本次消耗：${entry.totalTokens} tokens（输入 ${entry.promptTokens} / 输出 ${entry.completionTokens}）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }

        item {
            val context = LocalContext.current
            val pkgInfo = remember(context) {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            }
            val versionName = pkgInfo?.versionName ?: "1.0.0"
            val versionCode = pkgInfo?.longVersionCode ?: 1L
            val rootLabel = when (state.rootState) {
                RootCheckState.GRANTED -> "已授权"
                RootCheckState.DENIED -> "未授权"
                RootCheckState.CHECKING -> "检测中"
            }

            ExpandableSectionCard(
                title = "关于 MD3IconForge",
                summary = "v$versionName",
                initiallyExpanded = false
            ) {
                Text(
                    text = "版本：v$versionName (Build $versionCode)",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "环境：${state.currentOemName} / LSPosed ${if (state.isModuleActive) "已激活" else "未激活"} / Root $rootLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { viewModel.checkForUpdates(versionName) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("检查新版本")
                }
                OutlinedButton(
                    onClick = {
                        crashLogText = viewModel.readLastCrashLog()
                        showCrashLogDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("查看最近崩溃日志")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/ACLaniakea/MD3IconForge/blob/main/docs/USER_GUIDE.md")
                            )
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("GitHub 操作手册")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/ACLaniakea/MD3IconForge")
                            )
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("项目仓库主页")
                }
            }
        }
    }

    if (showModelPicker) {
        var modelSearch by remember { mutableStateOf("") }
        val filteredModels = remember(state.availableModels, modelSearch) {
            val q = modelSearch.trim()
            if (q.isEmpty()) state.availableModels
            else state.availableModels.filter { it.contains(q, ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { showModelPicker = false },
            title = { Text("选择模型（${filteredModels.size}）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = modelSearch,
                        onValueChange = { modelSearch = it },
                        placeholder = { Text("搜索模型名称...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(filteredModels, key = { it }) { modelId ->
                            Text(
                                text = modelId,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        aiDraft = aiDraft.copy(model = modelId)
                                        showModelPicker = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            )
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showModelPicker = false }) {
                    Text("关闭")
                }
            }
        )
    }

    if (showSavePromptDialog) {
        var newPromptName by remember { mutableStateOf("") }
        var newPromptDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePromptDialog = false },
            title = { Text("保存自定义提示词") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPromptName,
                        onValueChange = { newPromptName = it },
                        label = { Text("风格名称") },
                        placeholder = { Text("例如：粗线条极简") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPromptDesc,
                        onValueChange = { newPromptDesc = it },
                        label = { Text("简短说明（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveCustomPromptPreset(
                            name = newPromptName,
                            description = newPromptDesc,
                            prompt = aiDraft.customPrompt
                        )
                        showSavePromptDialog = false
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePromptDialog = false }) { Text("取消") }
            }
        )
    }

    if (showCrashLogDialog) {
        AlertDialog(
            onDismissRequest = { showCrashLogDialog = false },
            title = { Text("最近崩溃日志") },
            text = {
                val content = crashLogText
                if (content.isNullOrBlank()) {
                    Text("暂无崩溃记录。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(content, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                if (!crashLogText.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(crashLogText.orEmpty()))
                            showCrashLogDialog = false
                        }
                    ) { Text("复制日志") }
                } else {
                    TextButton(onClick = { showCrashLogDialog = false }) { Text("关闭") }
                }
            },
            dismissButton = {
                if (!crashLogText.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            viewModel.clearLastCrashLog()
                            crashLogText = null
                            showCrashLogDialog = false
                        }
                    ) { Text("清空") }
                }
            }
        )
    }

    val updateInfo = state.latestUpdateInfo
    if (updateInfo != null) {
        val ctx = LocalContext.current
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            title = { Text("发现新版本 ${updateInfo.first}") },
            text = { Text("GitHub 上已发布新版本 ${updateInfo.first}，是否前往下载页面查看？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.second)))
                        }
                        viewModel.dismissUpdateDialog()
                    }
                ) { Text("前往下载") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdateDialog() }) { Text("稍后") }
            }
        )
    }
}

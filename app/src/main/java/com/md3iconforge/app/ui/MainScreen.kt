package com.md3iconforge.app.ui

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.AiPreset
import com.md3iconforge.app.data.AiProviderType
import com.md3iconforge.app.data.AppEntry
import com.md3iconforge.app.data.HookMode
import com.md3iconforge.app.data.IconSource
import com.md3iconforge.app.data.InstalledIconPack
import com.md3iconforge.app.data.PendingIconResult
import com.md3iconforge.app.data.PromptPreset
import com.md3iconforge.app.data.SyncMergePolicy
import com.md3iconforge.app.data.TokenLogEntry
import com.md3iconforge.app.data.WebDavConfig
import com.md3iconforge.app.oem.OemAdapter
import com.md3iconforge.app.util.RootCheckState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onRequestZipImport: () -> Unit,
    onRequestZipExport: () -> Unit,
    onRequestAiZipExport: () -> Unit,
    onRequestSelectedZipExport: () -> Unit,
    onRequestWhitelistImport: () -> Unit,
    onRequestWhitelistExport: () -> Unit
) {
    var currentTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    var showBatchPackDialog by remember { mutableStateOf(false) }
    var showAppsMenu by remember { mutableStateOf(false) }

    val visibleFilteredPackages = remember(state.apps, state.filter, state.searchQuery) {
        state.apps.filter { app ->
            val matchFilter = when (state.filter) {
                AppFilter.UNADAPTED -> !app.hasNativeMonochrome && !app.hasCustomIcon && !app.isWhitelisted
                AppFilter.REPLACED -> app.hasCustomIcon && !app.isWhitelisted
                AppFilter.WHITELISTED -> app.isWhitelisted
                AppFilter.ALL -> true
            }
            val q = state.searchQuery.trim()
            val matchQuery = q.isEmpty() ||
                app.label.contains(q, ignoreCase = true) ||
                app.packageName.contains(q, ignoreCase = true)
            matchFilter && matchQuery
        }.map { it.packageName }
    }

    LaunchedEffect(state.statusBannerMessage) {
        val msg = state.statusBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        topBar = {
            if (state.isSelectionMode && currentTab == 0) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelectionMode() }) {
                            Icon(Icons.Default.Close, contentDescription = "退出多选")
                        }
                    },
                    title = {
                        Text("已选 ${state.selectedPackages.size} 项", fontWeight = FontWeight.SemiBold)
                    },
                    actions = {
                        TextButton(onClick = { viewModel.selectAllVisible(visibleFilteredPackages) }) {
                            Text("全选")
                        }
                        TextButton(onClick = { viewModel.clearSelectionMode() }) {
                            Text("取消")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text("MD3IconForge", fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = { viewModel.refreshAll() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新")
                        }
                        if (currentTab == 0) {
                            Box {
                                IconButton(onClick = { showAppsMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                                }
                                DropdownMenu(
                                    expanded = showAppsMenu,
                                    onDismissRequest = { showAppsMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("批量 AI 生成未适配") },
                                        onClick = {
                                            showAppsMenu = false
                                            viewModel.batchAiGenerateUnadapted()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("批量本地转换未适配") },
                                        onClick = {
                                            showAppsMenu = false
                                            viewModel.batchLocalConvertUnadapted()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("进入多选模式") },
                                        onClick = {
                                            showAppsMenu = false
                                            visibleFilteredPackages.firstOrNull()?.let {
                                                viewModel.enterSelectionMode(it)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.isSelectionMode && currentTab == 0) {
                BatchSelectionActionBar(
                    selectedCount = state.selectedPackages.size,
                    onBatchAi = { viewModel.batchAiGenerateSelected() },
                    onBatchLocal = { viewModel.batchLocalConvertSelected() },
                    onBatchApkPack = { showBatchPackDialog = true },
                    onBatchExport = onRequestSelectedZipExport,
                    onBatchAddWhitelist = { viewModel.batchSetWhitelistForSelected(true) },
                    onBatchRemoveWhitelist = { viewModel.batchSetWhitelistForSelected(false) },
                    onBatchReset = { viewModel.batchResetSelected() }
                )
            } else {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentTab == 0,
                        onClick = { currentTab = 0 },
                        icon = { Icon(Icons.Default.Apps, contentDescription = null) },
                        label = { Text("应用") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 1,
                        onClick = { currentTab = 1 },
                        icon = { Icon(Icons.Default.FolderZip, contentDescription = null) },
                        label = { Text("图标包") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 2,
                        onClick = { currentTab = 2 },
                        icon = { Icon(Icons.Default.CloudSync, contentDescription = null) },
                        label = { Text("同步") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 3,
                        onClick = { currentTab = 3 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("设置") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> AppsTab(state = state, viewModel = viewModel)
                1 -> PacksTab(
                    state = state,
                    viewModel = viewModel,
                    onImportApkPack = { viewModel.importFromApkPack(it) },
                    onImportZip = onRequestZipImport,
                    onExportZip = onRequestZipExport,
                    onExportAiZip = onRequestAiZipExport,
                    onApplyOemWhitelist = { viewModel.applyOemWhitelistPreset(it) },
                    onImportWhitelist = onRequestWhitelistImport,
                    onExportWhitelist = onRequestWhitelistExport,
                    onClearWhitelist = { viewModel.clearWhitelist() }
                )
                2 -> SyncTab(
                    config = state.webDavConfig,
                    onSaveConfig = { viewModel.updateWebDavConfig(it) },
                    onTestConnection = { viewModel.testWebDavConnection(it) },
                    onUpload = { viewModel.uploadToWebDav(it) },
                    onDownload = { viewModel.downloadFromWebDav(it) }
                )
                3 -> SettingsTab(state = state, viewModel = viewModel)
            }

            if (state.busyMessage != null) {
                BusyOverlay(
                    message = state.busyMessage,
                    progress = state.batchProgress,
                    onCancel = if (state.batchProgress != null || state.canCancelBusy) {
                        { viewModel.cancelBatch() }
                    } else null
                )
            }
        }
    }

    if (showBatchPackDialog) {
        AlertDialog(
            onDismissRequest = { showBatchPackDialog = false },
            title = { Text("为已选 ${state.selectedPackages.size} 个应用匹配图标包") },
            text = {
                if (state.iconPacks.isEmpty()) {
                    Text("未检测到已安装的第三方图标包 APK。")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(state.iconPacks, key = { it.packageName }) { pack ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBatchPackDialog = false
                                        viewModel.batchApplyApkPackToSelected(pack)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OriginalIconThumb(drawable = pack.icon, sizeDp = 36)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(pack.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(pack.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchPackDialog = false }) { Text("关闭") }
            }
        )
    }

    var editingAppForDraw by remember { mutableStateOf<AppEntry?>(null) }

    val selected = state.selectedApp
    if (selected != null) {
        val lastToken = remember(state.tokenHistory, selected.packageName) {
            state.tokenHistory.firstOrNull { it.packageName == selected.packageName }
        }
        ModalBottomSheet(onDismissRequest = { viewModel.selectApp(null) }) {
            AppDetailSheet(
                app = selected,
                globalScale = state.hookConfig.iconScale,
                lastTokenLog = lastToken,
                promptPresets = PromptPreset.BUILT_IN_PRESETS + state.savedPromptPresets,
                activePromptPresetId = state.activePromptPresetId,
                onSelectPromptPreset = { viewModel.selectPromptPreset(it) },
                onUpdatePerAppScale = { s -> viewModel.updatePerAppScale(selected, s) },
                onGenerateAi = { extra ->
                    viewModel.selectApp(null)
                    viewModel.generateWithAi(selected, extra)
                },
                onConvertLocal = {
                    viewModel.selectApp(null)
                    viewModel.convertLocally(selected)
                },
                onOpenDrawEditor = {
                    viewModel.selectApp(null)
                    editingAppForDraw = selected
                },
                onToggleWhitelist = { viewModel.toggleWhitelist(selected) },
                onReset = {
                    viewModel.selectApp(null)
                    viewModel.resetCustomIcon(selected)
                }
            )
        }
    }

    val drawTarget = editingAppForDraw
    if (drawTarget != null) {
        val initialSvg = remember(drawTarget.packageName) {
            viewModel.loadAppSvg(drawTarget.packageName)
        }
        IconDrawEditorDialog(
            app = drawTarget,
            initialSvg = initialSvg,
            onDismiss = { editingAppForDraw = null },
            onSaveStrokes = { strokes, keepBase ->
                viewModel.saveDrawnIcon(drawTarget, strokes, keepBase)
            },
            onSaveSvg = { svgCode ->
                viewModel.saveEditedSvg(drawTarget, svgCode)
            }
        )
    }

    if (state.busyMessage == null && state.pendingReviewResults.isNotEmpty()) {
        RedrawReviewDialog(
            items = state.pendingReviewResults,
            failedCount = state.lastFailedAiPackages.size,
            onToggleItem = { viewModel.togglePendingReviewItem(it) },
            onRetryItem = { viewModel.retryPendingReviewItem(it) },
            onCancelRetry = { viewModel.cancelPendingRetry(it) },
            onRetryFailed = { viewModel.retryFailedBatchAi() },
            onSelectAll = { viewModel.setAllPendingReviewSelected(true) },
            onSelectNone = { viewModel.setAllPendingReviewSelected(false) },
            onApply = { viewModel.applySelectedPendingResults() },
            onDiscard = { viewModel.discardPendingResults() }
        )
    } else if (state.busyMessage == null && state.lastFailedAiPackages.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { viewModel.discardPendingResults() },
            title = { Text("AI 重绘未成功") },
            text = {
                Text("有 ${state.lastFailedAiPackages.size} 个应用未能生成图标。请检查网络和 AI 配置后重试。")
            },
            confirmButton = {
                Button(onClick = { viewModel.retryFailedBatchAi() }) { Text("重试失败项") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.discardPendingResults() }) { Text("关闭") }
            }
        )
    }

    if (state.showFirstRunEnvCheck) {
        FirstRunEnvCheckDialog(
            isModuleActive = state.isModuleActive,
            rootState = state.rootState,
            onRecheck = { viewModel.recheckEnvironment() },
            onContinue = { viewModel.completeFirstRunEnvCheck() }
        )
    }
}

@Composable
private fun FirstRunEnvCheckDialog(
    isModuleActive: Boolean,
    rootState: RootCheckState,
    onRecheck: () -> Unit,
    onContinue: () -> Unit
) {
    val isChecking = rootState == RootCheckState.CHECKING
    val allReady = isModuleActive && rootState == RootCheckState.GRANTED
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = { Text("首次使用环境检查") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "请确认以下运行环境状态，以免图标替换或桌面刷新无法生效：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isModuleActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "LSPosed 模块：${if (isModuleActive) "已激活" else "未激活"}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (!isModuleActive) {
                            Text(
                                text = "请在 LSPosed 中启用本模块并勾选系统桌面作用域",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = when (rootState) {
                            RootCheckState.GRANTED -> MaterialTheme.colorScheme.primaryContainer
                            RootCheckState.DENIED -> MaterialTheme.colorScheme.errorContainer
                            RootCheckState.CHECKING -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val rootLabel = when (rootState) {
                            RootCheckState.CHECKING -> "检测中..."
                            RootCheckState.GRANTED -> "已授权"
                            RootCheckState.DENIED -> "未授权"
                        }
                        Text(
                            text = "Root 权限：$rootLabel",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (rootState == RootCheckState.DENIED) {
                            Text(
                                text = "用于一键清理桌面缓存并重启桌面，可在 KernelSU / Magisk 中授权",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onRecheck,
                    enabled = !isChecking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("立即重新检测")
                }
                Button(
                    onClick = onContinue,
                    enabled = !isChecking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (allReady) "检查通过，开始使用" else "已知晓，继续进入")
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun AppsTab(state: MainUiState, viewModel: MainViewModel) {
    val unadaptedCount = remember(state.apps) {
        state.apps.count { !it.hasNativeMonochrome && !it.hasCustomIcon && !it.isWhitelisted }
    }
    val replacedCount = remember(state.apps) {
        state.apps.count { it.hasCustomIcon && !it.isWhitelisted }
    }
    val filteredApps = remember(state.apps, state.filter, state.searchQuery) {
        state.apps.filter { app ->
            val matchFilter = when (state.filter) {
                AppFilter.UNADAPTED -> !app.hasNativeMonochrome && !app.hasCustomIcon && !app.isWhitelisted
                AppFilter.REPLACED -> app.hasCustomIcon && !app.isWhitelisted
                AppFilter.WHITELISTED -> app.isWhitelisted
                AppFilter.ALL -> true
            }
            val q = state.searchQuery.trim()
            val matchQuery = q.isEmpty() ||
                app.label.contains(q, ignoreCase = true) ||
                app.packageName.contains(q, ignoreCase = true)
            matchFilter && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            EnvironmentStatusCard(
                isActive = state.isModuleActive,
                enabled = state.hookConfig.enabled,
                rootState = state.rootState,
                unadaptedCount = unadaptedCount,
                replacedCount = replacedCount,
                onRestartLauncher = { viewModel.restartCurrentLauncher() },
                onRecheckRoot = { viewModel.checkRootPermission() }
            )
        }

        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索应用名称或包名") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "清除")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.setFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }
        }

        if (state.isScanning) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (filteredApps.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "当前筛选下没有应用",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredApps, key = { it.packageName }) { app ->
                val isSelected = state.selectedPackages.contains(app.packageName)
                AppRowCard(
                    app = app,
                    selectionMode = state.isSelectionMode,
                    isSelected = isSelected,
                    onClick = {
                        if (state.isSelectionMode) {
                            viewModel.toggleAppSelection(app.packageName)
                        } else {
                            viewModel.selectApp(app)
                        }
                    },
                    onLongClick = {
                        if (!state.isSelectionMode) {
                            viewModel.enterSelectionMode(app.packageName)
                        } else {
                            viewModel.toggleAppSelection(app.packageName)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun EnvironmentStatusCard(
    isActive: Boolean,
    enabled: Boolean,
    rootState: RootCheckState,
    unadaptedCount: Int,
    replacedCount: Int,
    onRestartLauncher: () -> Unit,
    onRecheckRoot: () -> Unit
) {
    val hasIssue = !isActive || rootState == RootCheckState.DENIED
    val containerColor = when {
        hasIssue -> MaterialTheme.colorScheme.errorContainer
        !enabled -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        hasIssue -> MaterialTheme.colorScheme.onErrorContainer
        !enabled -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = when {
                            !isActive -> "LSPosed 未激活"
                            !enabled -> "LSPosed 已暂停"
                            else -> "LSPosed 已激活"
                        },
                        isOk = isActive && enabled,
                        isError = !isActive,
                        isLoading = false,
                        contentColor = contentColor
                    )
                    StatusPill(
                        label = when (rootState) {
                            RootCheckState.GRANTED -> "Root 已授权"
                            RootCheckState.DENIED -> "Root 未授权"
                            RootCheckState.CHECKING -> "Root 检测中"
                        },
                        isOk = rootState == RootCheckState.GRANTED,
                        isError = rootState == RootCheckState.DENIED,
                        isLoading = rootState == RootCheckState.CHECKING,
                        contentColor = contentColor,
                        onClick = if (rootState != RootCheckState.CHECKING) onRecheckRoot else null
                    )
                }

                Text(
                    text = "未适配 $unadaptedCount，已替换 $replacedCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.85f)
                )

                val hint = when {
                    !isActive -> "请在 LSPosed 启用并勾选桌面"
                    rootState == RootCheckState.DENIED -> "请先在 Root 管理器授权"
                    else -> null
                }
                if (hint != null) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            when (rootState) {
                RootCheckState.GRANTED -> {
                    TextButton(onClick = onRestartLauncher) {
                        Text("重启桌面", color = contentColor, fontWeight = FontWeight.SemiBold)
                    }
                }
                RootCheckState.DENIED -> {
                    TextButton(onClick = onRecheckRoot) {
                        Text("检测 Root", color = contentColor, fontWeight = FontWeight.SemiBold)
                    }
                }
                RootCheckState.CHECKING -> {
                    TextButton(onClick = {}, enabled = false) {
                        Text("检测中", color = contentColor.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    isOk: Boolean,
    isError: Boolean,
    isLoading: Boolean,
    contentColor: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)? = null
) {
    val pillBg = when {
        isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
        isOk -> contentColor.copy(alpha = 0.12f)
        else -> contentColor.copy(alpha = 0.08f)
    }
    val pillFg = when {
        isError -> MaterialTheme.colorScheme.error
        else -> contentColor
    }
    Surface(
        color = pillBg,
        shape = RoundedCornerShape(50),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.8.dp,
                    color = pillFg
                )
            } else {
                Icon(
                    imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = pillFg,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = pillFg,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRowCard(
    app: AppEntry,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        colors = if (isSelected) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() }
                )
                Spacer(Modifier.width(4.dp))
            }
            OriginalIconThumb(drawable = app.originalDrawable, sizeDp = 44)

            if (app.customPreviewBitmap != null) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MonetPreviewThumb(bitmap = app.customPreviewBitmap, sizeDp = 44)
            }

            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val badge = when {
                    app.isWhitelisted -> "白名单"
                    app.customSource != null -> app.customSource.displayName
                    app.hasNativeMonochrome -> "已适配"
                    else -> "未适配"
                }
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (app.hasCustomIcon) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun BatchSelectionActionBar(
    selectedCount: Int,
    onBatchAi: () -> Unit,
    onBatchLocal: () -> Unit,
    onBatchApkPack: () -> Unit,
    onBatchExport: () -> Unit,
    onBatchAddWhitelist: () -> Unit,
    onBatchRemoveWhitelist: () -> Unit,
    onBatchReset: () -> Unit
) {
    val enabled = selectedCount > 0
    var showMoreMenu by remember { mutableStateOf(false) }

    Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BatchBarActionItem(
                icon = Icons.Default.AutoAwesome,
                label = "AI 重绘",
                enabled = enabled,
                onClick = onBatchAi,
                modifier = Modifier.weight(1f)
            )
            BatchBarActionItem(
                icon = Icons.Default.FolderZip,
                label = "图标包",
                enabled = enabled,
                onClick = onBatchApkPack,
                modifier = Modifier.weight(1f)
            )
            BatchBarActionItem(
                icon = Icons.Default.Contrast,
                label = "本地转换",
                enabled = enabled,
                onClick = onBatchLocal,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                BatchBarActionItem(
                    icon = Icons.Default.MoreVert,
                    label = "更多",
                    enabled = enabled,
                    onClick = { showMoreMenu = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.Upload, contentDescription = null) },
                        text = { Text("导出选中") },
                        onClick = {
                            showMoreMenu = false
                            onBatchExport()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                        text = { Text("加入白名单") },
                        onClick = {
                            showMoreMenu = false
                            onBatchAddWhitelist()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                        text = { Text("移出白名单") },
                        onClick = {
                            showMoreMenu = false
                            onBatchRemoveWhitelist()
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        text = { Text("恢复默认", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showMoreMenu = false
                            onBatchReset()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchBarActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun AppDetailSheet(
    app: AppEntry,
    globalScale: Float,
    lastTokenLog: TokenLogEntry?,
    promptPresets: List<PromptPreset>,
    activePromptPresetId: String?,
    onSelectPromptPreset: (PromptPreset) -> Unit,
    onUpdatePerAppScale: (Float?) -> Unit,
    onGenerateAi: (extraInstruction: String) -> Unit,
    onConvertLocal: () -> Unit,
    onOpenDrawEditor: () -> Unit,
    onToggleWhitelist: () -> Unit,
    onReset: () -> Unit
) {
    var extraInstruction by remember(app.packageName) { mutableStateOf("") }
    var scaleDraft by remember(app.packageName, app.customScale, globalScale) {
        mutableStateOf(app.customScale ?: globalScale)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OriginalIconThumb(drawable = app.originalDrawable, sizeDp = 56)
            if (app.customPreviewBitmap != null) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                MonetPreviewThumb(bitmap = app.customPreviewBitmap, sizeDp = 56)
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (lastTokenLog != null) {
            Text(
                text = "上次：${lastTokenLog.totalTokens} tokens",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleWhitelist),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("加入白名单", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = app.isWhitelisted, onCheckedChange = { onToggleWhitelist() })
        }

        HorizontalDivider()

        Text(
            "重绘风格",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(promptPresets, key = { it.id }) { preset ->
                FilterChip(
                    selected = activePromptPresetId == preset.id,
                    onClick = { onSelectPromptPreset(preset) },
                    label = { Text(preset.name) }
                )
            }
        }

        OutlinedTextField(
            value = extraInstruction,
            onValueChange = { extraInstruction = it },
            label = { Text("补充要求（可选）") },
            placeholder = { Text("如：线条更粗、只保留主体") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Button(onClick = { onGenerateAi(extraInstruction) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (app.hasCustomIcon) "AI 重绘" else "AI 生成")
        }

        FilledTonalButton(onClick = onOpenDrawEditor, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Brush, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("手绘 / SVG")
        }

        FilledTonalButton(onClick = onConvertLocal, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Contrast, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("本地转换")
        }

        if (app.hasCustomIcon) {
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val scaleLabel = if (app.customScale != null) {
                    "独立缩放：${(scaleDraft * 100).toInt()}%"
                } else {
                    "独立缩放：跟随全局（${(globalScale * 100).toInt()}%）"
                }
                Text(scaleLabel, style = MaterialTheme.typography.labelMedium)
                if (app.customScale != null) {
                    TextButton(onClick = { onUpdatePerAppScale(null) }) {
                        Text("恢复全局")
                    }
                }
            }
            Slider(
                value = scaleDraft,
                onValueChange = { scaleDraft = it },
                onValueChangeFinished = { onUpdatePerAppScale(scaleDraft) },
                valueRange = 0.30f..0.68f
            )
            OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("恢复原图标")
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
internal fun ExpandableSectionCard(
    title: String,
    summary: String,
    initiallyExpanded: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开"
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
internal fun OriginalIconThumb(drawable: Drawable?, sizeDp: Int) {
    val bmp = remember(drawable) {
        drawable?.let {
            runCatching { it.toBitmap(96, 96) }.getOrNull()
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

@Composable
internal fun MonetPreviewThumb(bitmap: Bitmap, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size((sizeDp * 0.85f).dp),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer)
        )
    }
}

@Composable
private fun BusyOverlay(
    message: String,
    progress: Pair<Int, Int>?,
    onCancel: (() -> Unit)?
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (progress != null && progress.second > 0) {
                    LinearProgressIndicator(
                        progress = { progress.first.toFloat() / progress.second.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${progress.first} / ${progress.second}", style = MaterialTheme.typography.labelMedium)
                } else {
                    CircularProgressIndicator()
                }
                Text(
                    text = message,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (onCancel != null) {
                    TextButton(onClick = onCancel) {
                        Text("取消")
                    }
                }
            }
        }
    }
}

@Composable
private fun RedrawReviewDialog(
    items: List<PendingIconResult>,
    failedCount: Int,
    onToggleItem: (String) -> Unit,
    onRetryItem: (String) -> Unit,
    onCancelRetry: (String) -> Unit,
    onRetryFailed: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onApply: () -> Unit,
    onDiscard: () -> Unit
) {
    val selectedCount = items.count { it.selected }
    val retrying = items.any { it.isRetrying }
    AlertDialog(
        onDismissRequest = { if (!retrying) onDiscard() },
        title = { Text("确认替换生成的图标（$selectedCount / ${items.size}）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSelectAll, modifier = Modifier.weight(1f)) {
                        Text("全选")
                    }
                    OutlinedButton(onClick = onSelectNone, modifier = Modifier.weight(1f)) {
                        Text("全不选")
                    }
                }
                if (failedCount > 0) {
                    FilledTonalButton(
                        onClick = onRetryFailed,
                        enabled = !retrying,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重试失败项 ($failedCount)")
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.packageName }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleItem(item.packageName) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = item.selected,
                                onCheckedChange = { onToggleItem(item.packageName) }
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                OriginalIconThumb(drawable = item.originalDrawable, sizeDp = 32)
                                Text("原图", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (item.existingPreviewBitmap != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    MonetPreviewThumb(bitmap = item.existingPreviewBitmap, sizeDp = 34)
                                    Text("当前", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                MonetPreviewThumb(bitmap = item.bitmap, sizeDp = 36)
                                Text("新版", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.appLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.source.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.source == IconSource.AI_SVG) {
                                IconButton(
                                    onClick = {
                                        if (item.isRetrying) onCancelRetry(item.packageName)
                                        else onRetryItem(item.packageName)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    if (item.isRetrying) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                        Icon(Icons.Default.Close, contentDescription = "取消重抽", modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "重抽",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onApply,
                enabled = selectedCount > 0 && !retrying
            ) {
                Text("应用选中 ($selectedCount)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDiscard, enabled = !retrying) {
                Text("放弃")
            }
        }
    )
}

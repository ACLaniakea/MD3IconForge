package com.md3iconforge.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.md3iconforge.app.ai.AiIconGenerator
import com.md3iconforge.app.data.AiConfig
import com.md3iconforge.app.data.AppEntry
import com.md3iconforge.app.data.AppThemeConfig
import com.md3iconforge.app.data.HookConfig
import com.md3iconforge.app.data.IconRepository
import com.md3iconforge.app.data.IconSource
import com.md3iconforge.app.data.InstalledIconPack
import com.md3iconforge.app.data.PendingIconResult
import com.md3iconforge.app.data.PrefsStore
import com.md3iconforge.app.data.PromptPreset
import com.md3iconforge.app.data.SavedAiProvider
import com.md3iconforge.app.data.SyncMergePolicy
import com.md3iconforge.app.data.TokenLogEntry
import com.md3iconforge.app.data.TokenStats
import com.md3iconforge.app.data.TokenUsage
import com.md3iconforge.app.data.WebDavConfig
import com.md3iconforge.app.icon.DrawStroke
import com.md3iconforge.app.icon.LocalMonochromeConverter
import com.md3iconforge.app.icon.StrokeBitmapRenderer
import com.md3iconforge.app.icon.StrokeSvgBuilder
import com.md3iconforge.app.icon.SvgRenderer
import com.md3iconforge.app.icon.SvgSanitizer
import com.md3iconforge.app.oem.OemAdapter
import com.md3iconforge.app.oem.OemRegistry
import com.md3iconforge.app.pack.ApkIconPackImporter
import com.md3iconforge.app.pack.WhitelistManager
import com.md3iconforge.app.pack.ZipIconPackManager
import com.md3iconforge.app.sync.WebDavSyncManager
import com.md3iconforge.app.util.RedrawNotificationHelper
import com.md3iconforge.app.util.RootCheckState
import com.md3iconforge.app.util.RootHelper
import com.md3iconforge.app.xposed.ModuleStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class AppFilter(val label: String) {
    UNADAPTED("未适配"),
    REPLACED("已替换"),
    WHITELISTED("白名单"),
    ALL("全部")
}

data class MainUiState(
    val isModuleActive: Boolean = false,
    val rootState: RootCheckState = RootCheckState.CHECKING,
    val isScanning: Boolean = true,
    val apps: List<AppEntry> = emptyList(),
    val filter: AppFilter = AppFilter.UNADAPTED,
    val searchQuery: String = "",
    val iconPacks: List<InstalledIconPack> = emptyList(),
    val hookConfig: HookConfig = HookConfig(),
    val aiConfig: AiConfig = AiConfig(),
    val savedProviders: List<SavedAiProvider> = emptyList(),
    val activeProviderId: String? = null,
    val availableModels: List<String> = emptyList(),
    val isFetchingModels: Boolean = false,
    val tokenStats: TokenStats = TokenStats(),
    val tokenHistory: List<TokenLogEntry> = emptyList(),
    val currentOemName: String = OemRegistry.detectCurrent().displayName,
    val presetOemAdapters: List<OemAdapter> = OemRegistry.adaptersWithWhitelistPreset(),
    val busyMessage: String? = null,
    val canCancelBusy: Boolean = false,
    val batchProgress: Pair<Int, Int>? = null,
    val statusBannerMessage: String? = null,
    val selectedApp: AppEntry? = null,
    val isSelectionMode: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
    val savedPromptPresets: List<PromptPreset> = emptyList(),
    val activePromptPresetId: String? = null,
    val webDavConfig: WebDavConfig = WebDavConfig(),
    val zipImportPolicy: SyncMergePolicy = SyncMergePolicy.OVERWRITE,
    val themeConfig: AppThemeConfig = AppThemeConfig(),
    val pendingReviewResults: List<PendingIconResult> = emptyList(),
    val showFirstRunEnvCheck: Boolean = false,
    val lastFailedAiPackages: List<String> = emptyList(),
    val latestUpdateInfo: Pair<String, String>? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsStore = PrefsStore(application)
    private val repository = IconRepository(application, prefsStore)
    private val scanner = AppScanner(application, repository)
    private val aiGenerator = AiIconGenerator(repository)
    private val apkImporter = ApkIconPackImporter(application, repository)
    private val zipManager = ZipIconPackManager(repository)
    private val webDavSyncManager = WebDavSyncManager(zipManager)
    private val notificationHelper = RedrawNotificationHelper(application)

    private val _uiState = MutableStateFlow(
        MainUiState(
            isModuleActive = ModuleStatus.isModuleActive(),
            hookConfig = prefsStore.getHookConfig(),
            aiConfig = prefsStore.getAiConfig(),
            savedProviders = prefsStore.getSavedProviders(),
            activeProviderId = prefsStore.getActiveProviderId(),
            tokenStats = prefsStore.getTokenStats(),
            tokenHistory = prefsStore.getTokenHistory(),
            savedPromptPresets = prefsStore.getSavedPromptPresets(),
            activePromptPresetId = prefsStore.getActivePromptPresetId(),
            webDavConfig = prefsStore.getWebDavConfig(),
            themeConfig = prefsStore.getThemeConfig(),
            showFirstRunEnvCheck = !prefsStore.isFirstRunEnvCheckDone()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var batchJob: Job? = null

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, rootState = RootCheckState.CHECKING) }
            try {
                val scale = _uiState.value.hookConfig.iconScale
                val rootGranted = withContext(Dispatchers.IO) {
                    runCatching {
                        repository.syncExistingIconsToPrefs(
                            iconScale = scale,
                            perAppScales = prefsStore.getAllPerAppScales()
                        )
                    }
                    RootHelper.checkRootGranted()
                }
                val apps = scanWithWhitelist()
                val packs = apkImporter.discoverIconPacks()
                _uiState.update {
                    it.copy(
                        isModuleActive = ModuleStatus.isModuleActive(),
                        rootState = if (rootGranted) RootCheckState.GRANTED else RootCheckState.DENIED,
                        isScanning = false,
                        apps = apps,
                        iconPacks = packs
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        statusBannerMessage = "初始化扫描失败: ${t.message ?: t.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    fun checkRootPermission() {
        viewModelScope.launch {
            _uiState.update { it.copy(rootState = RootCheckState.CHECKING) }
            val granted = withContext(Dispatchers.IO) { RootHelper.checkRootGranted() }
            _uiState.update {
                it.copy(
                    rootState = if (granted) RootCheckState.GRANTED else RootCheckState.DENIED,
                    statusBannerMessage = if (granted) {
                        "Root 权限已获取"
                    } else {
                        "未获取 Root 权限，请在 KernelSU / Magisk 管理器中为本应用授权"
                    }
                )
            }
        }
    }

    fun recheckEnvironment() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    rootState = RootCheckState.CHECKING,
                    isModuleActive = ModuleStatus.isModuleActive()
                )
            }
            val granted = withContext(Dispatchers.IO) { RootHelper.checkRootGranted() }
            _uiState.update {
                it.copy(
                    isModuleActive = ModuleStatus.isModuleActive(),
                    rootState = if (granted) RootCheckState.GRANTED else RootCheckState.DENIED
                )
            }
        }
    }

    fun completeFirstRunEnvCheck() {
        prefsStore.markFirstRunEnvCheckDone()
        _uiState.update { it.copy(showFirstRunEnvCheck = false) }
    }

    fun setFilter(filter: AppFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectApp(app: AppEntry?) {
        _uiState.update { it.copy(selectedApp = app) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    fun generateWithAi(app: AppEntry, extraInstruction: String = "") {
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            recyclePendingResults(_uiState.value.pendingReviewResults)
            _uiState.update {
                it.copy(
                    selectedApp = null,
                    busyMessage = "正在为 ${app.label} 生成 MD3 图标...",
                    canCancelBusy = true,
                    pendingReviewResults = emptyList()
                )
            }
            notificationHelper.showProgress(
                title = "MD3IconForge AI 重绘中",
                current = 0,
                total = 1,
                detail = "正在生成: ${app.label}"
            )
            try {
                val effectiveScale = prefsStore.getPerAppScale(app.packageName) ?: _uiState.value.hookConfig.iconScale
                val result = aiGenerator.generatePreview(
                    packageName = app.packageName,
                    appLabel = app.label,
                    originalDrawable = app.originalDrawable,
                    aiConfig = _uiState.value.aiConfig,
                    iconScale = effectiveScale,
                    extraInstruction = extraInstruction
                )
                result.onSuccess { gen ->
                    gen.usage?.let { usage ->
                        recordToken(app.label, app.packageName, _uiState.value.aiConfig.model, usage)
                    }
                    val tokenSuffix = gen.usage?.let { "（消耗 ${it.totalTokens} tokens）" }.orEmpty()
                    notificationHelper.showComplete(
                        title = "AI 重绘完成",
                        summary = "${app.label} 已生成预览，点击返回确认"
                    )
                    val pending = PendingIconResult(
                        packageName = app.packageName,
                        appLabel = app.label,
                        originalDrawable = app.originalDrawable,
                        bitmap = gen.bitmap,
                        svgContent = gen.svgContent,
                        source = IconSource.AI_SVG,
                        existingPreviewBitmap = app.customPreviewBitmap,
                        selected = true
                    )
                    _uiState.update {
                        it.copy(
                            busyMessage = null,
                            canCancelBusy = false,
                            pendingReviewResults = listOf(pending),
                            lastFailedAiPackages = emptyList(),
                            statusBannerMessage = "${app.label} 已生成预览$tokenSuffix，请确认是否替换"
                        )
                    }
                }.onFailure { err ->
                    notificationHelper.cancel()
                    _uiState.update {
                        it.copy(
                            busyMessage = null,
                            canCancelBusy = false,
                            statusBannerMessage = "AI 生成失败: ${err.message}"
                        )
                    }
                }
            } catch (_: CancellationException) {
                notificationHelper.cancel()
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        canCancelBusy = false,
                        statusBannerMessage = "已取消 ${app.label} 的 AI 生成"
                    )
                }
            }
        }
    }

    fun loadAppSvg(packageName: String): String? = repository.loadSvg(packageName)

    fun saveDrawnIcon(app: AppEntry, strokes: List<DrawStroke>, keepBaseLayer: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在保存手绘图标...") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val base = if (keepBaseLayer) app.customPreviewBitmap else null
                    val bmp = StrokeBitmapRenderer.renderStrokes(strokes, base)
                    val svg = if (!keepBaseLayer) StrokeSvgBuilder.buildSvg(strokes) else null
                    repository.saveIcon(app.packageName, bmp, IconSource.MANUAL_DRAW, svg)
                    bmp.recycle()
                }
            }
            res.onSuccess {
                reloadAppsAfterChange(app.packageName, "${app.label} 手绘图标已保存")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "保存失败: ${err.message}")
                }
            }
        }
    }

    fun saveEditedSvg(app: AppEntry, rawSvg: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在渲染并保存 SVG...") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val sanitized = SvgSanitizer.sanitize(rawSvg)
                        ?: throw IllegalArgumentException("未检测到有效的 <svg>...</svg> 代码")
                    val effectiveScale = prefsStore.getPerAppScale(app.packageName) ?: _uiState.value.hookConfig.iconScale
                    val bmp = SvgRenderer.renderToMonochromeBitmap(
                        sanitized,
                        effectiveScale
                    )
                    repository.saveIcon(app.packageName, bmp, IconSource.MANUAL_DRAW, sanitized)
                    bmp.recycle()
                }
            }
            res.onSuccess {
                reloadAppsAfterChange(app.packageName, "${app.label} SVG 图标已保存")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "SVG 保存失败: ${err.message}")
                }
            }
        }
    }

    fun convertLocally(app: AppEntry) {
        val drawable = app.originalDrawable
        if (drawable == null) {
            _uiState.update {
                it.copy(
                    selectedApp = null,
                    statusBannerMessage = "无法读取 ${app.label} 的原始图标"
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(selectedApp = null, busyMessage = "正在本地转换 ${app.label}...") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val effectiveScale = prefsStore.getPerAppScale(app.packageName) ?: _uiState.value.hookConfig.iconScale
                    val bmp = LocalMonochromeConverter.convert(
                        drawable,
                        effectiveScale
                    )
                    repository.saveIcon(app.packageName, bmp, IconSource.LOCAL_CONVERT)
                    bmp.recycle()
                }
            }
            result.onSuccess {
                reloadAppsAfterChange(app.packageName, "${app.label} 已完成本地单色转换")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "转换失败: ${err.message}")
                }
            }
        }
    }

    fun resetCustomIcon(app: AppEntry) {
        viewModelScope.launch {
            _uiState.update { it.copy(selectedApp = null) }
            withContext(Dispatchers.IO) {
                repository.deleteIcon(app.packageName)
            }
            reloadAppsAfterChange(app.packageName, "已恢复 ${app.label} 的原始图标")
        }
    }

    fun enterSelectionMode(initialPkg: String) {
        _uiState.update {
            it.copy(
                isSelectionMode = true,
                selectedPackages = it.selectedPackages + initialPkg,
                selectedApp = null
            )
        }
    }

    fun toggleAppSelection(packageName: String) {
        _uiState.update { state ->
            val next = state.selectedPackages.toMutableSet()
            if (!next.add(packageName)) {
                next.remove(packageName)
            }
            state.copy(selectedPackages = next)
        }
    }

    fun selectAllVisible(packages: List<String>) {
        _uiState.update { state ->
            state.copy(
                isSelectionMode = true,
                selectedPackages = state.selectedPackages + packages
            )
        }
    }

    fun clearSelectionMode() {
        _uiState.update {
            it.copy(isSelectionMode = false, selectedPackages = emptySet())
        }
    }

    fun batchLocalConvertUnadapted() {
        val targets = _uiState.value.apps.filter { !it.hasNativeMonochrome && !it.hasCustomIcon && !it.isWhitelisted }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "没有需要处理的未适配应用") }
            return
        }
        runBatchLocalConvert(targets, clearSelection = false)
    }

    fun batchLocalConvertSelected() {
        val selected = _uiState.value.selectedPackages
        val targets = _uiState.value.apps.filter { selected.contains(it.packageName) }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "请先选择要转换的应用") }
            return
        }
        runBatchLocalConvert(targets, clearSelection = true)
    }

    private fun runBatchLocalConvert(targets: List<AppEntry>, clearSelection: Boolean) {
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            recyclePendingResults(_uiState.value.pendingReviewResults)
            var done = 0
            val pendingList = mutableListOf<PendingIconResult>()
            _uiState.update {
                it.copy(
                    batchProgress = 0 to targets.size,
                    busyMessage = "正在批量本地转换...",
                    pendingReviewResults = emptyList()
                )
            }
            try {
                for (app in targets) {
                    notificationHelper.showProgress(
                        title = "MD3IconForge 本地转换中",
                        current = done,
                        total = targets.size,
                        detail = "${done + 1}/${targets.size}: ${app.label}"
                    )
                    val drawable = app.originalDrawable
                    if (drawable != null) {
                        val effectiveScale = prefsStore.getPerAppScale(app.packageName) ?: _uiState.value.hookConfig.iconScale
                        val bmp = withContext(Dispatchers.IO) {
                            runCatching {
                                LocalMonochromeConverter.convert(
                                    drawable,
                                    effectiveScale
                                )
                            }.getOrNull()
                        }
                        if (bmp != null) {
                            pendingList.add(
                                PendingIconResult(
                                    packageName = app.packageName,
                                    appLabel = app.label,
                                    originalDrawable = app.originalDrawable,
                                    bitmap = bmp,
                                    svgContent = null,
                                    source = IconSource.LOCAL_CONVERT,
                                    existingPreviewBitmap = app.customPreviewBitmap,
                                    selected = true
                                )
                            )
                        }
                    }
                    done++
                    _uiState.update { it.copy(batchProgress = done to targets.size) }
                }
                notificationHelper.showComplete(
                    title = "本地转换完成",
                    summary = "已生成 ${pendingList.size} 个待确认图标，点击返回应用选择替换"
                )
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        batchProgress = null,
                        isSelectionMode = if (clearSelection) false else it.isSelectionMode,
                        selectedPackages = if (clearSelection) emptySet() else it.selectedPackages,
                        pendingReviewResults = pendingList,
                        statusBannerMessage = "批量本地转换完成，请勾选要替换的图标（共 ${pendingList.size} 个）"
                    )
                }
            } catch (_: CancellationException) {
                notificationHelper.showComplete(
                    title = "已取消本地转换",
                    summary = "已完成 ${pendingList.size} 个图标预览"
                )
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        batchProgress = null,
                        pendingReviewResults = pendingList,
                        statusBannerMessage = "已取消批量转换（已生成 ${pendingList.size} 个预览）"
                    )
                }
            }
        }
    }

    fun batchAiGenerateUnadapted() {
        val targets = _uiState.value.apps.filter { !it.hasNativeMonochrome && !it.hasCustomIcon && !it.isWhitelisted }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "没有需要生成的未适配应用") }
            return
        }
        runBatchAiGenerate(targets, extraInstruction = "", clearSelection = false)
    }

    fun batchAiGenerateSelected(extraInstruction: String = "") {
        val selected = _uiState.value.selectedPackages
        val targets = _uiState.value.apps.filter { selected.contains(it.packageName) }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "请先选择要重绘的应用") }
            return
        }
        runBatchAiGenerate(targets, extraInstruction = extraInstruction, clearSelection = true)
    }

    private fun runBatchAiGenerate(
        targets: List<AppEntry>,
        extraInstruction: String,
        clearSelection: Boolean
    ) {
        val ai = _uiState.value.aiConfig
        if (ai.apiKey.isBlank()) {
            _uiState.update { it.copy(statusBannerMessage = "请先在「设置」中填写 AI API Key") }
            return
        }
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            recyclePendingResults(_uiState.value.pendingReviewResults)
            val doneCounter = AtomicInteger(0)
            val successCounter = AtomicInteger(0)
            val tokensCounter = AtomicLong(0L)
            val pendingList = Collections.synchronizedList(mutableListOf<PendingIconResult>())
            val failedList = Collections.synchronizedList(mutableListOf<String>())
            val concurrency = ai.concurrency.coerceIn(1, 4)
            val semaphore = Semaphore(concurrency)
            val globalScale = _uiState.value.hookConfig.iconScale
            val perAppScales = prefsStore.getAllPerAppScales()

            _uiState.update {
                it.copy(
                    batchProgress = 0 to targets.size,
                    busyMessage = "正在批量 AI 生成（${concurrency} 路并发）...",
                    pendingReviewResults = emptyList(),
                    lastFailedAiPackages = emptyList()
                )
            }
            try {
                coroutineScope {
                    targets.map { app ->
                        async {
                            semaphore.withPermit {
                                val effectiveScale = perAppScales[app.packageName] ?: globalScale
                                val res = aiGenerator.generatePreview(
                                    packageName = app.packageName,
                                    appLabel = app.label,
                                    originalDrawable = app.originalDrawable,
                                    aiConfig = ai,
                                    iconScale = effectiveScale,
                                    extraInstruction = extraInstruction
                                )
                                res.onSuccess { gen ->
                                    successCounter.incrementAndGet()
                                    gen.usage?.let { usage ->
                                        recordToken(app.label, app.packageName, ai.model, usage)
                                        tokensCounter.addAndGet(usage.totalTokens.toLong())
                                    }
                                    pendingList.add(
                                        PendingIconResult(
                                            packageName = app.packageName,
                                            appLabel = app.label,
                                            originalDrawable = app.originalDrawable,
                                            bitmap = gen.bitmap,
                                            svgContent = gen.svgContent,
                                            source = IconSource.AI_SVG,
                                            existingPreviewBitmap = app.customPreviewBitmap,
                                            selected = true
                                        )
                                    )
                                }.onFailure {
                                    failedList.add(app.packageName)
                                }
                                val currentDone = doneCounter.incrementAndGet()
                                notificationHelper.showProgress(
                                    title = "MD3IconForge AI 重绘中",
                                    current = currentDone,
                                    total = targets.size,
                                    detail = "$currentDone/${targets.size}: ${app.label}"
                                )
                                _uiState.update {
                                    it.copy(
                                        batchProgress = currentDone to targets.size,
                                        busyMessage = "AI 生成中 ($currentDone/${targets.size}): ${app.label}"
                                    )
                                }
                            }
                        }
                    }.awaitAll()
                }
                val success = successCounter.get()
                val batchTokens = tokensCounter.get()
                val orderedResults = pendingList.toList()
                val failedSnapshot = failedList.toList()
                val tokenSuffix = if (batchTokens > 0) "，共消耗 $batchTokens tokens" else ""
                val failedSuffix = if (failedSnapshot.isNotEmpty()) "，失败 ${failedSnapshot.size} 个" else ""
                notificationHelper.showComplete(
                    title = "AI 重绘完成",
                    summary = "成功 $success / ${targets.size}$failedSuffix$tokenSuffix，点击返回选择替换"
                )
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        batchProgress = null,
                        isSelectionMode = if (clearSelection) false else it.isSelectionMode,
                        selectedPackages = if (clearSelection) emptySet() else it.selectedPackages,
                        pendingReviewResults = orderedResults,
                        lastFailedAiPackages = failedSnapshot,
                        statusBannerMessage = if (orderedResults.isNotEmpty()) {
                            "批量 AI 生成完成：成功 $success / ${targets.size}$failedSuffix$tokenSuffix"
                        } else {
                            "批量 AI 生成失败：0 / ${targets.size} 成功"
                        }
                    )
                }
            } catch (_: CancellationException) {
                val success = successCounter.get()
                val orderedResults = pendingList.toList()
                notificationHelper.showComplete(
                    title = "已取消 AI 重绘",
                    summary = "已生成 $success 个预览，点击返回确认"
                )
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        batchProgress = null,
                        pendingReviewResults = orderedResults,
                        statusBannerMessage = "已取消批量 AI 生成（已生成 $success 个预览）"
                    )
                }
            }
        }
    }

    fun retryFailedBatchAi() {
        val failedPkgs = _uiState.value.lastFailedAiPackages.toSet()
        if (failedPkgs.isEmpty()) return
        val targets = _uiState.value.apps.filter { failedPkgs.contains(it.packageName) }
        if (targets.isEmpty()) return
        runBatchAiGenerate(targets, extraInstruction = "", clearSelection = false)
    }

    fun retryPendingReviewItem(packageName: String) {
        val target = _uiState.value.pendingReviewResults.firstOrNull { it.packageName == packageName } ?: return
        if (target.isRetrying) return
        val ai = _uiState.value.aiConfig
        if (ai.apiKey.isBlank()) {
            _uiState.update { it.copy(statusBannerMessage = "请先在「设置」中填写 AI API Key") }
            return
        }
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    pendingReviewResults = state.pendingReviewResults.map {
                        if (it.packageName == packageName) it.copy(isRetrying = true) else it
                    }
                )
            }
            val effectiveScale = prefsStore.getPerAppScale(packageName) ?: _uiState.value.hookConfig.iconScale
            val res = aiGenerator.generatePreview(
                packageName = packageName,
                appLabel = target.appLabel,
                originalDrawable = target.originalDrawable,
                aiConfig = ai,
                iconScale = effectiveScale
            )
            res.onSuccess { gen ->
                gen.usage?.let { usage ->
                    recordToken(target.appLabel, packageName, ai.model, usage)
                }
                val oldBitmap = target.bitmap
                _uiState.update { state ->
                    state.copy(
                        pendingReviewResults = state.pendingReviewResults.map {
                            if (it.packageName == packageName) {
                                it.copy(
                                    bitmap = gen.bitmap,
                                    svgContent = gen.svgContent,
                                    isRetrying = false,
                                    selected = true
                                )
                            } else {
                                it
                            }
                        },
                        statusBannerMessage = "${target.appLabel} 已重新生成预览"
                    )
                }
                runCatching { if (!oldBitmap.isRecycled) oldBitmap.recycle() }
            }.onFailure { err ->
                _uiState.update { state ->
                    state.copy(
                        pendingReviewResults = state.pendingReviewResults.map {
                            if (it.packageName == packageName) it.copy(isRetrying = false) else it
                        },
                        statusBannerMessage = "${target.appLabel} 重抽失败: ${err.message}"
                    )
                }
            }
        }
    }

    fun batchApplyApkPackToSelected(pack: InstalledIconPack) {
        val targets = _uiState.value.selectedPackages.toList()
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "请先选择要应用图标包的应用") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在为 ${targets.size} 个应用导入 ${pack.label}...") }
            val res = apkImporter.importFromPack(
                packPackageName = pack.packageName,
                targetPackages = targets,
                iconScale = _uiState.value.hookConfig.iconScale
            )
            res.onSuccess { count ->
                val refreshed = scanWithWhitelist()
                _uiState.update {
                    it.copy(
                        apps = refreshed,
                        busyMessage = null,
                        isSelectionMode = false,
                        selectedPackages = emptySet(),
                        statusBannerMessage = "已从 ${pack.label} 为选中应用匹配导入 $count 个图标"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "应用图标包失败: ${err.message}")
                }
            }
        }
    }

    fun batchSetWhitelistForSelected(whitelisted: Boolean) {
        val selected = _uiState.value.selectedPackages.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (pkg in selected) {
                    prefsStore.setWhitelisted(pkg, whitelisted)
                }
            }
            val refreshed = scanWithWhitelist()
            _uiState.update {
                it.copy(
                    apps = refreshed,
                    isSelectionMode = false,
                    selectedPackages = emptySet(),
                    statusBannerMessage = if (whitelisted) {
                        "已将 ${selected.size} 个应用加入白名单"
                    } else {
                        "已将 ${selected.size} 个应用移出白名单"
                    }
                )
            }
        }
    }

    fun batchResetSelected() {
        val selected = _uiState.value.selectedPackages.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在恢复默认图标...") }
            withContext(Dispatchers.IO) {
                for (pkg in selected) {
                    repository.deleteIcon(pkg)
                }
            }
            val refreshed = scanWithWhitelist()
            _uiState.update {
                it.copy(
                    apps = refreshed,
                    busyMessage = null,
                    isSelectionMode = false,
                    selectedPackages = emptySet(),
                    statusBannerMessage = "已清除 ${selected.size} 个应用的自定义图标"
                )
            }
        }
    }

    fun cancelBatch() {
        batchJob?.cancel()
    }

    fun importFromApkPack(pack: InstalledIconPack) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在从 ${pack.label} 导入...") }
            val targets = _uiState.value.apps
                .filter { !it.hasNativeMonochrome && !it.isWhitelisted }
                .map { it.packageName }
            val res = apkImporter.importFromPack(
                packPackageName = pack.packageName,
                targetPackages = targets,
                iconScale = _uiState.value.hookConfig.iconScale
            )
            res.onSuccess { count ->
                val refreshed = scanWithWhitelist()
                _uiState.update {
                    it.copy(
                        apps = refreshed,
                        busyMessage = null,
                        statusBannerMessage = "已从 ${pack.label} 成功导入 $count 个图标"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "导入失败: ${err.message}")
                }
            }
        }
    }

    fun setZipImportPolicy(policy: SyncMergePolicy) {
        _uiState.update { it.copy(zipImportPolicy = policy) }
    }

    fun importZipFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在导入 ZIP 图标包...") }
            val policy = _uiState.value.zipImportPolicy
            val res = runCatching {
                val resolver = getApplication<Application>().contentResolver
                resolver.openInputStream(uri)?.use { input ->
                    zipManager.importPack(
                        inputStream = input,
                        iconScale = _uiState.value.hookConfig.iconScale,
                        mergePolicy = policy,
                        onWhitelistLoaded = { incoming -> prefsStore.mergeWhitelist(incoming) },
                        onPromptsLoaded = { incoming -> prefsStore.mergePromptPresets(incoming) },
                        onSettingsLoaded = { incoming -> prefsStore.applySyncedSettings(incoming) }
                    ).getOrThrow()
                } ?: throw IllegalStateException("无法打开所选文件")
            }
            res.onSuccess { result ->
                val refreshed = scanWithWhitelist()
                val extra = buildList {
                    if (result.skippedCount > 0) add("跳过 ${result.skippedCount} 个")
                    if (result.whitelistMerged > 0) add("合并白名单 ${result.whitelistMerged} 项")
                    if (result.promptsMerged > 0) add("导入提示词 ${result.promptsMerged} 条")
                    if (result.settingsApplied) add("已同步应用设置")
                }.joinToString("，")
                val suffix = if (extra.isNotEmpty()) "（$extra）" else ""
                _uiState.update {
                    it.copy(
                        apps = refreshed,
                        hookConfig = prefsStore.getHookConfig(),
                        themeConfig = prefsStore.getThemeConfig(),
                        aiConfig = prefsStore.getAiConfig(),
                        activePromptPresetId = prefsStore.getActivePromptPresetId(),
                        savedPromptPresets = prefsStore.getSavedPromptPresets(),
                        busyMessage = null,
                        statusBannerMessage = "已从 ZIP 导入 ${result.importedCount} 个图标$suffix"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "ZIP 导入失败: ${err.message}")
                }
            }
        }
    }

    fun exportZipToUri(
        uri: Uri,
        onlyAiDrawn: Boolean = false,
        filterPackages: Set<String>? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在导出 ZIP 图标包...") }
            val res = runCatching {
                val resolver = getApplication<Application>().contentResolver
                resolver.openOutputStream(uri)?.use { out ->
                    zipManager.exportPack(
                        outputStream = out,
                        filterPackages = filterPackages,
                        onlyAiDrawn = onlyAiDrawn,
                        customPrompts = prefsStore.getSavedPromptPresets(),
                        syncedSettings = prefsStore.exportSyncedSettings()
                    ).getOrThrow()
                } ?: throw IllegalStateException("无法写入目标文件")
            }
            res.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        isSelectionMode = if (filterPackages != null) false else it.isSelectionMode,
                        selectedPackages = if (filterPackages != null) emptySet() else it.selectedPackages,
                        statusBannerMessage = "已导出 $count 个图标到 ZIP 压缩包"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "ZIP 导出失败: ${err.message}")
                }
            }
        }
    }

    fun updateHookConfig(newConfig: HookConfig) {
        prefsStore.saveHookConfig(newConfig)
        _uiState.update { it.copy(hookConfig = prefsStore.getHookConfig()) }
    }

    fun rerenderAllSvgIcons() {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在按当前缩放比例高清重绘所有 SVG 图标...") }
            val scale = _uiState.value.hookConfig.iconScale
            val count = withContext(Dispatchers.IO) {
                repository.syncExistingIconsToPrefs(
                    iconScale = scale,
                    forceRerenderSvg = true,
                    perAppScales = prefsStore.getAllPerAppScales()
                )
            }
            val refreshed = scanWithWhitelist()
            _uiState.update {
                it.copy(
                    apps = refreshed,
                    busyMessage = null,
                    statusBannerMessage = "已按 ${(scale * 100).toInt()}% 缩放高清重绘 $count 个 SVG 图标，请点「重启桌面」生效"
                )
            }
        }
    }

    fun updateAiConfig(newConfig: AiConfig) {
        prefsStore.saveAiConfig(newConfig)
        _uiState.update { it.copy(aiConfig = prefsStore.getAiConfig()) }
    }

    fun selectPromptPreset(preset: PromptPreset) {
        val nextAi = _uiState.value.aiConfig.copy(customPrompt = preset.prompt)
        prefsStore.saveAiConfig(nextAi)
        prefsStore.setActivePromptPresetId(preset.id)
        _uiState.update {
            it.copy(
                aiConfig = prefsStore.getAiConfig(),
                activePromptPresetId = preset.id,
                statusBannerMessage = "已应用提示词风格：${preset.name}"
            )
        }
    }

    fun saveCustomPromptPreset(
        name: String,
        description: String,
        prompt: String,
        editingId: String? = null
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            _uiState.update { it.copy(statusBannerMessage = "提示词内容不能为空") }
            return
        }
        val cleanName = name.trim().ifBlank { "自定义风格" }
        val targetId = editingId?.takeUnless { it.startsWith("builtin_") }
            ?: java.util.UUID.randomUUID().toString()
        val preset = PromptPreset(
            id = targetId,
            name = cleanName,
            description = description.trim(),
            prompt = cleanPrompt,
            isBuiltIn = false
        )
        prefsStore.upsertSavedPromptPreset(preset)
        val nextAi = _uiState.value.aiConfig.copy(customPrompt = cleanPrompt)
        prefsStore.saveAiConfig(nextAi)
        _uiState.update {
            it.copy(
                aiConfig = prefsStore.getAiConfig(),
                savedPromptPresets = prefsStore.getSavedPromptPresets(),
                activePromptPresetId = targetId,
                statusBannerMessage = "已保存提示词预设：$cleanName"
            )
        }
    }

    fun deleteCustomPromptPreset(id: String) {
        if (id.startsWith("builtin_")) return
        prefsStore.deleteSavedPromptPreset(id)
        _uiState.update {
            it.copy(
                savedPromptPresets = prefsStore.getSavedPromptPresets(),
                activePromptPresetId = prefsStore.getActivePromptPresetId(),
                statusBannerMessage = "已删除自定义提示词"
            )
        }
    }

    fun updateWebDavConfig(config: WebDavConfig) {
        prefsStore.saveWebDavConfig(config)
        _uiState.update {
            it.copy(
                webDavConfig = prefsStore.getWebDavConfig(),
                statusBannerMessage = "已保存 WebDAV 同步配置"
            )
        }
    }

    fun testWebDavConnection(config: WebDavConfig) {
        prefsStore.saveWebDavConfig(config)
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在测试 WebDAV 连接...", webDavConfig = prefsStore.getWebDavConfig()) }
            val res = webDavSyncManager.testConnection(prefsStore.getWebDavConfig())
            res.onSuccess { msg ->
                _uiState.update { it.copy(busyMessage = null, statusBannerMessage = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(busyMessage = null, statusBannerMessage = "WebDAV 测试失败: ${err.message}") }
            }
        }
    }

    fun updateThemeConfig(config: AppThemeConfig) {
        prefsStore.saveThemeConfig(config)
        _uiState.update {
            it.copy(
                themeConfig = prefsStore.getThemeConfig(),
                statusBannerMessage = "已切换外观：${config.themeMode.displayName} / ${config.colorStyle.displayName}"
            )
        }
    }

    fun togglePendingReviewItem(packageName: String) {
        _uiState.update { state ->
            state.copy(
                pendingReviewResults = state.pendingReviewResults.map { item ->
                    if (item.packageName == packageName) item.copy(selected = !item.selected) else item
                }
            )
        }
    }

    fun setAllPendingReviewSelected(selected: Boolean) {
        _uiState.update { state ->
            state.copy(
                pendingReviewResults = state.pendingReviewResults.map { it.copy(selected = selected) }
            )
        }
    }

    fun applySelectedPendingResults() {
        val pending = _uiState.value.pendingReviewResults
        if (pending.isEmpty()) return
        val toApply = pending.filter { it.selected }
        if (toApply.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "请至少勾选一个要替换的图标，或点击放弃") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在应用选中的 ${toApply.size} 个图标...") }
            withContext(Dispatchers.IO) {
                for (item in toApply) {
                    repository.saveIcon(
                        packageName = item.packageName,
                        bitmap = item.bitmap,
                        source = item.source,
                        svgContent = item.svgContent
                    )
                }
            }
            recyclePendingResults(pending)
            val refreshed = scanWithWhitelist()
            val selectedPkg = _uiState.value.selectedApp?.packageName
            val updatedSelected = selectedPkg?.let { pkg -> refreshed.firstOrNull { it.packageName == pkg } }
            _uiState.update {
                it.copy(
                    apps = refreshed,
                    selectedApp = updatedSelected ?: it.selectedApp,
                    pendingReviewResults = emptyList(),
                    busyMessage = null,
                    statusBannerMessage = "已应用替换 ${toApply.size} 个图标（跳过 ${pending.size - toApply.size} 个）"
                )
            }
        }
    }

    fun discardPendingResults() {
        val pending = _uiState.value.pendingReviewResults
        recyclePendingResults(pending)
        _uiState.update {
            it.copy(
                pendingReviewResults = emptyList(),
                statusBannerMessage = "已放弃本次生成的图标预览"
            )
        }
    }

    private fun recyclePendingResults(list: List<PendingIconResult>) {
        for (item in list) {
            runCatching {
                if (!item.bitmap.isRecycled) item.bitmap.recycle()
            }
        }
    }

    fun uploadToWebDav(config: WebDavConfig) {
        prefsStore.saveWebDavConfig(config)
        viewModelScope.launch {
            val savedCfg = prefsStore.getWebDavConfig()
            _uiState.update { it.copy(busyMessage = "正在打包并上传图标到 WebDAV...", webDavConfig = savedCfg) }
            val whitelist = if (savedCfg.syncWhitelist) prefsStore.getWhitelistedPackages() else null
            val prompts = if (savedCfg.syncPrompts) prefsStore.getSavedPromptPresets() else null
            val syncedSettings = if (savedCfg.syncSettings) prefsStore.exportSyncedSettings() else null
            val res = webDavSyncManager.uploadSyncBundle(savedCfg, whitelist, prompts, syncedSettings)
            res.onSuccess { count ->
                val summary = "已上传 $count 个图标"
                val updated = savedCfg.copy(lastSyncTime = System.currentTimeMillis(), lastSyncSummary = summary)
                prefsStore.saveWebDavConfig(updated)
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        webDavConfig = updated,
                        statusBannerMessage = "WebDAV 上传成功：$summary"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "WebDAV 上传失败: ${err.message}")
                }
            }
        }
    }

    fun downloadFromWebDav(config: WebDavConfig) {
        prefsStore.saveWebDavConfig(config)
        viewModelScope.launch {
            val savedCfg = prefsStore.getWebDavConfig()
            _uiState.update { it.copy(busyMessage = "正在从 WebDAV 拉取并合并图标...", webDavConfig = savedCfg) }
            val res = webDavSyncManager.downloadAndMergeSyncBundle(
                config = savedCfg,
                iconScale = _uiState.value.hookConfig.iconScale,
                onWhitelistLoaded = if (savedCfg.syncWhitelist) { incoming -> prefsStore.mergeWhitelist(incoming) } else null,
                onPromptsLoaded = if (savedCfg.syncPrompts) { incoming -> prefsStore.mergePromptPresets(incoming) } else null,
                onSettingsLoaded = if (savedCfg.syncSettings) { incoming -> prefsStore.applySyncedSettings(incoming) } else null
            )
            res.onSuccess { result ->
                val refreshed = scanWithWhitelist()
                val summary = "导入 ${result.importedCount} / 跳过 ${result.skippedCount}" +
                    (if (result.whitelistMerged > 0) "，白名单 +${result.whitelistMerged}" else "") +
                    (if (result.promptsMerged > 0) "，提示词 +${result.promptsMerged}" else "") +
                    (if (result.settingsApplied) "，已同步设置" else "")
                val updated = savedCfg.copy(lastSyncTime = System.currentTimeMillis(), lastSyncSummary = summary)
                prefsStore.saveWebDavConfig(updated)
                _uiState.update {
                    it.copy(
                        apps = refreshed,
                        hookConfig = prefsStore.getHookConfig(),
                        themeConfig = prefsStore.getThemeConfig(),
                        aiConfig = prefsStore.getAiConfig(),
                        activePromptPresetId = prefsStore.getActivePromptPresetId(),
                        savedPromptPresets = prefsStore.getSavedPromptPresets(),
                        busyMessage = null,
                        webDavConfig = updated,
                        statusBannerMessage = "WebDAV 同步完成：$summary"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "WebDAV 下载失败: ${err.message}")
                }
            }
        }
    }

    fun testAiConnection() {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在测试 AI API 连接...") }
            val cfg = _uiState.value.aiConfig
            val res = aiGenerator.testConnection(cfg)
            res.onSuccess { testResult ->
                testResult.usage?.let { usage ->
                    recordToken("连接测试", "test", cfg.model, usage)
                }
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        statusBannerMessage = testResult.message
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        busyMessage = null,
                        statusBannerMessage = "连接失败: ${err.message}"
                    )
                }
            }
        }
    }

    fun fetchAvailableModels(config: AiConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingModels = true) }
            val res = aiGenerator.fetchModels(config)
            res.onSuccess { models ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        availableModels = models,
                        statusBannerMessage = "已获取 ${models.size} 个可用模型"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        statusBannerMessage = "获取模型列表失败: ${err.message}"
                    )
                }
            }
        }
    }

    fun saveProviderProfile(name: String, config: AiConfig, existingId: String? = null) {
        val cleanName = name.trim().ifBlank { config.model.ifBlank { "自定义提供商" } }
        val id = existingId ?: java.util.UUID.randomUUID().toString()
        val provider = SavedAiProvider(
            id = id,
            name = cleanName,
            providerType = config.providerType,
            baseUrl = config.baseUrl.trim(),
            apiKey = config.apiKey.trim(),
            model = config.model.trim()
        )
        prefsStore.upsertSavedProvider(provider)
        _uiState.update {
            it.copy(
                aiConfig = prefsStore.getAiConfig(),
                savedProviders = prefsStore.getSavedProviders(),
                activeProviderId = prefsStore.getActiveProviderId(),
                statusBannerMessage = "已保存并切换到提供商：$cleanName"
            )
        }
    }

    fun selectProviderProfile(id: String) {
        val selected = prefsStore.selectSavedProvider(id) ?: return
        _uiState.update {
            it.copy(
                aiConfig = prefsStore.getAiConfig(),
                activeProviderId = selected.id,
                availableModels = emptyList(),
                statusBannerMessage = "已切换提供商：${selected.name}"
            )
        }
    }

    fun deleteProviderProfile(id: String) {
        prefsStore.deleteSavedProvider(id)
        _uiState.update {
            it.copy(
                savedProviders = prefsStore.getSavedProviders(),
                activeProviderId = prefsStore.getActiveProviderId(),
                statusBannerMessage = "已删除该模型提供商"
            )
        }
    }

    fun resetTokenStats() {
        prefsStore.clearTokenHistory()
        _uiState.update {
            it.copy(
                tokenStats = prefsStore.getTokenStats(),
                tokenHistory = emptyList(),
                statusBannerMessage = "已清空 Token 消耗记录"
            )
        }
    }

    private fun recordToken(appLabel: String, packageName: String, model: String, usage: TokenUsage) {
        prefsStore.recordTokenUsage(usage)
        prefsStore.appendTokenLog(
            TokenLogEntry(
                timestamp = System.currentTimeMillis(),
                appLabel = appLabel,
                packageName = packageName,
                model = model,
                promptTokens = usage.promptTokens,
                completionTokens = usage.completionTokens,
                totalTokens = usage.totalTokens
            )
        )
        _uiState.update {
            it.copy(
                tokenStats = prefsStore.getTokenStats(),
                tokenHistory = prefsStore.getTokenHistory()
            )
        }
    }

    fun toggleWhitelist(app: AppEntry) {
        viewModelScope.launch {
            val next = !app.isWhitelisted
            prefsStore.setWhitelisted(app.packageName, next)
            val msg = if (next) {
                "已将 ${app.label} 加入白名单（保留系统/厂商图标）"
            } else {
                "已将 ${app.label} 移出白名单"
            }
            reloadAppsAfterChange(app.packageName, msg)
        }
    }

    fun applyOemWhitelistPreset(adapter: OemAdapter) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在导入 ${adapter.displayName} 预设白名单...") }
            val preset = withContext(Dispatchers.IO) {
                WhitelistManager.loadPreset(getApplication(), adapter)
            }
            prefsStore.addWhitelistedPackages(preset)
            val refreshed = scanWithWhitelist()
            val matchedInstalled = refreshed.count { it.isWhitelisted }
            _uiState.update {
                it.copy(
                    apps = refreshed,
                    busyMessage = null,
                    statusBannerMessage = "已导入 ${adapter.displayName} 预设白名单（共 ${preset.size} 条规则，匹配本机 $matchedInstalled 个应用）"
                )
            }
        }
    }

    fun importWhitelistFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在导入白名单...") }
            val res = runCatching {
                val resolver = getApplication<Application>().contentResolver
                resolver.openInputStream(uri)?.use { input ->
                    WhitelistManager.importWhitelist(input).getOrThrow()
                } ?: throw IllegalStateException("无法打开所选文件")
            }
            res.onSuccess { pkgs ->
                prefsStore.addWhitelistedPackages(pkgs)
                val refreshed = scanWithWhitelist()
                val matched = refreshed.count { it.isWhitelisted }
                _uiState.update {
                    it.copy(
                        apps = refreshed,
                        busyMessage = null,
                        statusBannerMessage = "已导入 ${pkgs.size} 条白名单规则（匹配本机 $matched 个应用）"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "导入白名单失败: ${err.message}")
                }
            }
        }
    }

    fun exportWhitelistToUri(uri: Uri) {
        viewModelScope.launch {
            val packages = prefsStore.getWhitelistedPackages()
            if (packages.isEmpty()) {
                _uiState.update { it.copy(statusBannerMessage = "当前白名单为空，无需导出") }
                return@launch
            }
            _uiState.update { it.copy(busyMessage = "正在导出白名单...") }
            val res = runCatching {
                val resolver = getApplication<Application>().contentResolver
                resolver.openOutputStream(uri)?.use { out ->
                    WhitelistManager.exportWhitelist(out, packages).getOrThrow()
                } ?: throw IllegalStateException("无法写入目标文件")
            }
            res.onSuccess { count ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "已导出 $count 条白名单规则")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(busyMessage = null, statusBannerMessage = "导出白名单失败: ${err.message}")
                }
            }
        }
    }

    fun clearWhitelist() {
        viewModelScope.launch {
            prefsStore.clearWhitelist()
            val refreshed = scanWithWhitelist()
            _uiState.update {
                it.copy(
                    apps = refreshed,
                    statusBannerMessage = "已清空应用白名单"
                )
            }
        }
    }

    fun restartCurrentLauncher() {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在重启桌面并清理图标缓存...") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val oem = OemRegistry.detectCurrent()
                    val launcherPkg = resolveLauncherPackage(app, oem)
                        ?: throw IllegalStateException("未找到默认桌面")
                    val cmd = oem.buildRefreshLauncherCommand(launcherPkg)
                    RootHelper.runRootCommand(cmd)
                    launcherPkg
                }
            }
            res.onSuccess { pkg ->
                _uiState.update {
                    it.copy(
                        rootState = RootCheckState.GRANTED,
                        busyMessage = null,
                        statusBannerMessage = "已重启桌面 ($pkg)，图标缓存已刷新"
                    )
                }
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                val denied = msg.contains("Root 权限") || msg.contains("未检测到 Root")
                _uiState.update {
                    it.copy(
                        rootState = if (denied) RootCheckState.DENIED else it.rootState,
                        busyMessage = null,
                        statusBannerMessage = "重启桌面失败: $msg"
                    )
                }
            }
        }
    }

    private fun resolveLauncherPackage(
        app: Application,
        oem: com.md3iconforge.app.oem.OemAdapter
    ): String? {
        val homeIntent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_HOME)
        }
        val resolved = app.packageManager.resolveActivity(
            homeIntent,
            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        if (!resolved.isNullOrBlank() && resolved != "android") {
            return resolved
        }
        return oem.recommendedLauncherPackages.firstOrNull { pkg ->
            runCatching {
                app.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
        }
    }

    fun updatePerAppScale(app: AppEntry, scale: Float?) {
        viewModelScope.launch {
            prefsStore.setPerAppScale(app.packageName, scale)
            val effectiveScale = scale ?: _uiState.value.hookConfig.iconScale
            withContext(Dispatchers.IO) {
                val svg = repository.loadSvg(app.packageName)
                if (svg != null) {
                    runCatching {
                        val bmp = SvgRenderer.renderToMonochromeBitmap(svg, effectiveScale)
                        val src = repository.getIconSource(app.packageName) ?: IconSource.AI_SVG
                        repository.saveIcon(app.packageName, bmp, src, svg)
                        bmp.recycle()
                    }
                } else if (app.customSource == IconSource.LOCAL_CONVERT && app.originalDrawable != null) {
                    runCatching {
                        val bmp = LocalMonochromeConverter.convert(app.originalDrawable, effectiveScale)
                        repository.saveIcon(app.packageName, bmp, IconSource.LOCAL_CONVERT)
                        bmp.recycle()
                    }
                }
            }
            val msg = if (scale == null) {
                "${app.label} 已恢复跟随全局缩放"
            } else {
                "${app.label} 独立缩放已设为 ${(scale * 100).toInt()}%"
            }
            reloadAppsAfterChange(app.packageName, msg)
        }
    }

    fun readLastCrashLog(): String? {
        val file = File(getApplication<Application>().filesDir, "last_crash.txt")
        if (!file.exists()) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun clearLastCrashLog() {
        val file = File(getApplication<Application>().filesDir, "last_crash.txt")
        runCatching { if (file.exists()) file.delete() }
        _uiState.update { it.copy(statusBannerMessage = "已清空最近崩溃日志") }
    }

    fun checkForUpdates(currentVersionName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "正在检查 GitHub 新版本...") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL("https://api.github.com/repos/ACLaniakea/MD3IconForge/releases?per_page=5")
                        .openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "MD3IconForge/$currentVersionName")
                    }
                    try {
                        val code = conn.responseCode
                        if (code !in 200..299) {
                            throw IllegalStateException("HTTP $code")
                        }
                        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val arr = JSONArray(text)
                        if (arr.length() == 0) return@runCatching null
                        val first = arr.getJSONObject(0)
                        val tag = first.optString("tag_name", "")
                        val htmlUrl = first.optString("html_url", "https://github.com/ACLaniakea/MD3IconForge/releases")
                        tag to htmlUrl
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            res.onSuccess { latest ->
                if (latest == null) {
                    _uiState.update { it.copy(busyMessage = null, statusBannerMessage = "暂未发现已发布版本") }
                } else {
                    val remoteTag = latest.first.removePrefix("v")
                    val localTag = currentVersionName.removePrefix("v")
                    if (remoteTag.isNotEmpty() && remoteTag != localTag) {
                        _uiState.update { it.copy(busyMessage = null, latestUpdateInfo = latest) }
                    } else {
                        _uiState.update { it.copy(busyMessage = null, statusBannerMessage = "当前已是最新版本 ($currentVersionName)") }
                    }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(busyMessage = null, statusBannerMessage = "检查更新失败: ${err.message}") }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(latestUpdateInfo = null) }
    }

    private suspend fun scanWithWhitelist(): List<AppEntry> =
        scanner.scanLaunchableApps(prefsStore.getWhitelistedPackages(), prefsStore.getAllPerAppScales())

    private suspend fun reloadAppsAfterChange(targetPkg: String, message: String) {
        val refreshed = scanWithWhitelist()
        val updatedSelected = refreshed.firstOrNull { it.packageName == targetPkg }
        _uiState.update {
            it.copy(
                apps = refreshed,
                selectedApp = if (it.selectedApp?.packageName == targetPkg) updatedSelected else it.selectedApp,
                busyMessage = null,
                statusBannerMessage = message
            )
        }
    }
}

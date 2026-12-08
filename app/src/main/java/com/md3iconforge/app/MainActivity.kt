package com.md3iconforge.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.md3iconforge.app.data.AppThemeMode
import com.md3iconforge.app.ui.MainScreen
import com.md3iconforge.app.ui.MainViewModel
import com.md3iconforge.app.ui.theme.MD3IconForgeTheme

private enum class ZipExportMode {
    ALL,
    AI_ONLY,
    SELECTED
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val resolvedDark = when (state.themeConfig.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            LaunchedEffect(resolvedDark) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !resolvedDark
                controller.isAppearanceLightNavigationBars = !resolvedDark
            }

            val notifLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ -> }
            LaunchedEffect(Unit) {
                if (ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            MD3IconForgeTheme(
                themeMode = state.themeConfig.themeMode,
                colorStyle = state.themeConfig.colorStyle
            ) {
                var pendingExportMode by remember { mutableStateOf(ZipExportMode.ALL) }

                val importZipLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) viewModel.importZipFromUri(uri)
                }

                val exportZipLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/zip")
                ) { uri ->
                    if (uri != null) {
                        when (pendingExportMode) {
                            ZipExportMode.ALL -> viewModel.exportZipToUri(uri)
                            ZipExportMode.AI_ONLY -> viewModel.exportZipToUri(uri, onlyAiDrawn = true)
                            ZipExportMode.SELECTED -> viewModel.exportZipToUri(
                                uri,
                                filterPackages = state.selectedPackages
                            )
                        }
                    }
                }

                val importWhitelistLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) viewModel.importWhitelistFromUri(uri)
                }

                val exportWhitelistLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) viewModel.exportWhitelistToUri(uri)
                }

                MainScreen(
                    state = state,
                    viewModel = viewModel,
                    onRequestZipImport = {
                        importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    },
                    onRequestZipExport = {
                        pendingExportMode = ZipExportMode.ALL
                        exportZipLauncher.launch("md3_icon_forge_pack.zip")
                    },
                    onRequestAiZipExport = {
                        pendingExportMode = ZipExportMode.AI_ONLY
                        exportZipLauncher.launch("md3_icon_forge_ai_pack.zip")
                    },
                    onRequestSelectedZipExport = {
                        pendingExportMode = ZipExportMode.SELECTED
                        exportZipLauncher.launch("md3_icon_forge_selected.zip")
                    },
                    onRequestWhitelistImport = {
                        importWhitelistLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                    },
                    onRequestWhitelistExport = {
                        exportWhitelistLauncher.launch("md3_icon_forge_whitelist.json")
                    }
                )
            }
        }
    }

    private fun installCrashLogger() {
        if (crashLoggerInstalled) return
        crashLoggerInstalled = true
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        val crashFile = File(filesDir, "last_crash.txt")
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                crashFile.writeText(
                    "thread=${thread.name}\n${throwable.stackTraceToString()}",
                    Charsets.UTF_8
                )
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        @Volatile
        private var crashLoggerInstalled = false
    }
}

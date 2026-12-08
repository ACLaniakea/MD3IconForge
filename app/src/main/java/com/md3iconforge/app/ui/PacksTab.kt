package com.md3iconforge.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.md3iconforge.app.data.InstalledIconPack
import com.md3iconforge.app.data.SyncMergePolicy
import com.md3iconforge.app.oem.OemAdapter

@Composable
internal fun PacksTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onImportApkPack: (InstalledIconPack) -> Unit,
    onImportZip: () -> Unit,
    onExportZip: () -> Unit,
    onExportAiZip: () -> Unit,
    onApplyOemWhitelist: (OemAdapter) -> Unit,
    onImportWhitelist: () -> Unit,
    onExportWhitelist: () -> Unit,
    onClearWhitelist: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) }
    val subTabTitles = listOf("图标包", "ZIP 备份", "白名单")
    val whitelistedCount = remember(state.apps) {
        state.apps.count { it.isWhitelisted }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                subTabTitles.forEachIndexed { index, title ->
                    SegmentedButton(
                        selected = subTab == index,
                        onClick = { subTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = subTabTitles.size)
                    ) {
                        Text(title, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        when (subTab) {
            0 -> {
                if (state.iconPacks.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "未检测到第三方图标包 APK",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(state.iconPacks, key = { it.packageName }) { pack ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OriginalIconThumb(drawable = pack.icon, sizeDp = 42)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pack.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        pack.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(onClick = { onImportApkPack(pack) }) {
                                    Text("导入")
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "ZIP 图标包",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text("导入合并策略", style = MaterialTheme.typography.labelMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(SyncMergePolicy.entries, key = { it.id }) { policy ->
                                    FilterChip(
                                        selected = state.zipImportPolicy == policy,
                                        onClick = { viewModel.setZipImportPolicy(policy) },
                                        label = { Text(policy.displayName) }
                                    )
                                }
                            }
                            Button(onClick = onImportZip, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("导入 ZIP")
                            }
                            FilledTonalButton(onClick = onExportZip, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("导出全部")
                            }
                            OutlinedButton(onClick = onExportAiZip, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("仅导出 AI / 手绘")
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "系统白名单",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${state.currentOemName}，已匹配 $whitelistedCount 个",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            state.presetOemAdapters.forEach { adapter ->
                                Button(
                                    onClick = { onApplyOemWhitelist(adapter) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("导入 ${adapter.displayName} 预设")
                                }
                            }
                            FilledTonalButton(onClick = onImportWhitelist, modifier = Modifier.fillMaxWidth()) {
                                Text("导入白名单")
                            }
                            FilledTonalButton(onClick = onExportWhitelist, modifier = Modifier.fillMaxWidth()) {
                                Text("导出白名单")
                            }
                            OutlinedButton(onClick = onClearWhitelist, modifier = Modifier.fillMaxWidth()) {
                                Text("清空白名单")
                            }
                        }
                    }
                }
            }
        }
    }
}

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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.md3iconforge.app.data.SyncMergePolicy
import com.md3iconforge.app.data.WebDavConfig
import com.md3iconforge.app.sync.WebDavSyncManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun SyncTab(
    config: WebDavConfig,
    onSaveConfig: (WebDavConfig) -> Unit,
    onTestConnection: (WebDavConfig) -> Unit,
    onUpload: (WebDavConfig) -> Unit,
    onDownload: (WebDavConfig) -> Unit
) {
    var draft by remember(config) { mutableStateOf(config) }
    var showPass by remember { mutableStateOf(false) }
    val isConfigured = draft.serverUrl.isNotBlank()
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isConfigured) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isConfigured) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isConfigured) "WebDAV 同步就绪" else "未配置 WebDAV",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (config.lastSyncTime > 0L) {
                                    "上次：${timeFmt.format(Date(config.lastSyncTime))}（${config.lastSyncSummary}）"
                                } else if (isConfigured) {
                                    draft.remotePath
                                } else {
                                    "请在下方填写服务器信息"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Button(
                        onClick = { onUpload(draft) },
                        enabled = isConfigured,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("上传到云端")
                    }
                    FilledTonalButton(
                        onClick = { onDownload(draft) },
                        enabled = isConfigured,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("从云端拉取")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("同步选项与合并策略", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("同步白名单", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.syncWhitelist,
                            onCheckedChange = {
                                val next = draft.copy(syncWhitelist = it)
                                draft = next
                                onSaveConfig(next)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("同步自定义提示词", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.syncPrompts,
                            onCheckedChange = {
                                val next = draft.copy(syncPrompts = it)
                                draft = next
                                onSaveConfig(next)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("同步应用设置与当前提示词", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.syncSettings,
                            onCheckedChange = {
                                val next = draft.copy(syncSettings = it)
                                draft = next
                                onSaveConfig(next)
                            }
                        )
                    }
                    Text("拉取合并策略", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SyncMergePolicy.entries, key = { it.id }) { policy ->
                            FilterChip(
                                selected = draft.mergePolicy == policy,
                                onClick = {
                                    val next = draft.copy(mergePolicy = policy)
                                    draft = next
                                    onSaveConfig(next)
                                },
                                label = { Text(policy.displayName) }
                            )
                        }
                    }
                }
            }
        }

        item {
            ExpandableSectionCard(
                title = "服务器连接配置",
                summary = if (isConfigured) draft.serverUrl else "未配置",
                initiallyExpanded = !isConfigured
            ) {
                OutlinedTextField(
                    value = draft.serverUrl,
                    onValueChange = { draft = draft.copy(serverUrl = cleanSingleLineInput(it)) },
                    label = { Text("WebDAV 服务器地址") },
                    placeholder = { Text("例如：https://dav.jianguoyun.com/dav") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = draft.username,
                    onValueChange = { draft = draft.copy(username = cleanSingleLineInput(it)) },
                    label = { Text("用户名") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = draft.password,
                    onValueChange = { draft = draft.copy(password = cleanPasswordInput(it)) },
                    label = { Text("应用密码") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPass = !showPass }) {
                            Text(if (showPass) "隐藏" else "显示")
                        }
                    }
                )
                OutlinedTextField(
                    value = draft.remotePath,
                    onValueChange = { draft = draft.copy(remotePath = cleanSingleLineInput(it)) },
                    label = { Text("远端文件路径") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = { onSaveConfig(draft) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("保存配置")
                }
                OutlinedButton(
                    onClick = { onTestConnection(draft) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("测试连接")
                }
            }
        }
    }
}

private fun cleanSingleLineInput(input: String): String =
    if (input.contains('\n') || input.contains('\r')) {
        WebDavSyncManager.sanitizeSingleLine(input)
    } else {
        input
    }

private fun cleanPasswordInput(input: String): String =
    if (input.contains('\n') || input.contains('\r')) {
        WebDavSyncManager.sanitizePassword(input)
    } else {
        input
    }

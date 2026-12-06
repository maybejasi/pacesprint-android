package com.pacesprint.run.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pacesprint.run.BuildConfig
import com.pacesprint.run.data.AiPlanParser
import com.pacesprint.run.data.ParseResult
import com.pacesprint.run.model.TrainingPlan
import com.pacesprint.run.ui.theme.AccentAmber
import com.pacesprint.run.ui.theme.AccentBlue
import com.pacesprint.run.ui.theme.AccentGreen
import com.pacesprint.run.ui.theme.AccentRed
import com.pacesprint.run.ui.theme.SurfaceCard
import com.pacesprint.run.ui.theme.TextPrimary
import com.pacesprint.run.ui.theme.TextSecondary
import com.pacesprint.run.viewmodel.AppUpdateUiState
import com.pacesprint.run.viewmodel.CloudSyncUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ImportScreen(
    cloudSyncUrl: String,
    autoSyncOnLaunch: Boolean,
    lastSyncMillis: Long?,
    cloudSyncUiState: CloudSyncUiState,
    updateRepoSlug: String,
    appUpdateUiState: AppUpdateUiState,
    previewResult: ParseResult?,
    onSaveCloudConfig: (String, Boolean) -> Unit,
    onTriggerCloudSync: (String) -> Unit,
    onSaveRepoSlug: (String) -> Unit,
    onCheckAppUpdate: (String) -> Unit,
    onParsePreview: (String) -> Unit,
    onConfirmImport: (TrainingPlan) -> Unit,
    onExportActivePlanJson: () -> String,
    onShowMessage: (String) -> Unit
) {
    var syncUrlInput by remember(cloudSyncUrl) { mutableStateOf(cloudSyncUrl) }
    var autoSyncChecked by remember(autoSyncOnLaunch) { mutableStateOf(autoSyncOnLaunch) }
    var repoSlugInput by remember(updateRepoSlug) { mutableStateOf(updateRepoSlug) }
    var inputText by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                inputText = content
                onParsePreview(content)
                onShowMessage("已读取文件内容，请确认下方解析结果")
            } else {
                onShowMessage("读取文件失败，请确认文件为 UTF-8 文本或 JSON")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 卡片 1：AI 云端远程直连同步
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = AccentGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "AI 远程计划同步（免重装秒更）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "已预绑定 Google Drive 里的 PaceSprint_Plan.json，启动 App 自动同步最新训练表，也支持换成 GitHub Raw 或其他直链。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 19.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = syncUrlInput,
                        onValueChange = { syncUrlInput = it },
                        label = { Text("云端计划链接") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("启动 App 时自动拉取最新计划", color = TextPrimary, fontSize = 13.sp)
                            val lastSyncLabel = lastSyncMillis?.let {
                                "上次同步：" + SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(it))
                            } ?: "尚未云端同步"
                            Text(lastSyncLabel, color = TextSecondary, fontSize = 11.sp)
                        }
                        Switch(
                            checked = autoSyncChecked,
                            onCheckedChange = {
                                autoSyncChecked = it
                                onSaveCloudConfig(syncUrlInput, it)
                            }
                        )
                    }

                    if (!cloudSyncUiState.statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = cloudSyncUiState.statusMessage,
                            color = if (cloudSyncUiState.isError) AccentRed else AccentGreen,
                            fontSize = 12.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onSaveCloudConfig(syncUrlInput, autoSyncChecked)
                            onTriggerCloudSync(syncUrlInput)
                        },
                        enabled = !cloudSyncUiState.isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (cloudSyncUiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在云端同步...")
                        } else {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("立即拉取 AI 最新云端计划", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 卡片 2：App 远程版本更新（GitHub Releases）
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = AccentAmber)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "App 远程版本更新",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "当前 v${BuildConfig.VERSION_NAME}",
                            color = AccentAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "填入你的 GitHub 仓库（格式：用户名/仓库名），推送新版本 Tag 后 App 会自动弹窗提示下载并覆盖安装。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = repoSlugInput,
                        onValueChange = { repoSlugInput = it },
                        label = { Text("GitHub 仓库（owner/repo）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!appUpdateUiState.statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = appUpdateUiState.statusMessage,
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onSaveRepoSlug(repoSlugInput)
                            onCheckAppUpdate(repoSlugInput)
                        },
                        enabled = !appUpdateUiState.isChecking,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (appUpdateUiState.isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在检查新版本...")
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("检查 App 新版本")
                        }
                    }
                }
            }
        }

        // 卡片 2.5：锁屏防杀后台（电池优化白名单）
        item {
            val pm = context.getSystemService(PowerManager::class.java)
            var isIgnoringBattery by remember {
                mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) == true)
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = AccentBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "锁屏防杀后台设置",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = if (isIgnoringBattery) "已开启白名单" else "建议开启",
                            color = if (isIgnoringBattery) AccentGreen else AccentAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "国产手机（小米/华为/OPPO/vivo）锁屏放口袋跑步时可能冻结后台 GPS 与语音播报，建议加入电池优化白名单并将定位权限设为「始终允许」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val launched = runCatching {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }.isSuccess
                            if (!launched) {
                                runCatching {
                                    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(fallback)
                                }
                            }
                            isIgnoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isIgnoringBattery) "重新检查电池优化设置" else "一键关闭电池优化（防杀后台）",
                            color = AccentBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 卡片 3：本地粘贴 / 提示词 / 文件导入
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AccentBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "本地离线导入（粘贴文本 / 导入文件）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(AiPlanParser.AI_PROMPT_TEMPLATE))
                                onShowMessage("已复制 AI 专属提示词，直接发给 AI 即可生成标准计划")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("复制 AI 提示词", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                filePickerLauncher.launch(arrayOf("application/json", "text/plain", "text/markdown", "*/*"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("导入本地文件", fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "粘贴 AI 回复（JSON 或 Markdown 表格）",
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            fontSize = 13.sp
                        )
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                if (pasted.isNotBlank()) {
                                    inputText = pasted
                                    onParsePreview(pasted)
                                } else {
                                    onShowMessage("剪贴板为空")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("一键粘贴", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                "将 AI 给你的训练表或 ```json ... ``` 代码块直接粘贴到这里...",
                                fontSize = 13.sp
                            )
                        },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onParsePreview(inputText) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("智能解析并预览", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val exported = onExportActivePlanJson()
                                clipboard.setText(AnnotatedString(exported))
                                onShowMessage("已复制当前计划 JSON，可发给 AI 在此基础上修改")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("导出当前计划", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (previewResult != null) {
            item {
                when (previewResult) {
                    is ParseResult.Failure -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = AccentRed.copy(alpha = 0.14f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "解析未成功：${previewResult.reason}",
                                color = AccentRed,
                                modifier = Modifier.padding(14.dp),
                                fontSize = 13.sp
                            )
                        }
                    }
                    is ParseResult.Success -> {
                        val plan = previewResult.plan
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AccentGreen.copy(alpha = 0.2f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "识别成功 · ${previewResult.sourceFormat}",
                                        color = AccentGreen,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(plan.title, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 17.sp)
                                Text(
                                    "共解析出 ${plan.phases.size} 个阶段，${plan.phases.sumOf { it.sessions.size }} 节训练课",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                plan.phases.forEach { phase ->
                                    Text(
                                        text = "• ${phase.name}：${phase.sessions.joinToString(" / ") { it.title }}",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        onConfirmImport(plan)
                                        inputText = ""
                                        onShowMessage("已导入并切换为「${plan.title}」")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("确认导入并设为当前计划", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

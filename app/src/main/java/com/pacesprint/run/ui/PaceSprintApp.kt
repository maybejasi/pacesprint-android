package com.pacesprint.run.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pacesprint.run.ui.screens.HistoryScreen
import com.pacesprint.run.ui.screens.ImportScreen
import com.pacesprint.run.ui.screens.PlanScreen
import com.pacesprint.run.ui.screens.WorkoutScreen
import com.pacesprint.run.ui.theme.AccentGreen
import com.pacesprint.run.ui.theme.BgDark
import com.pacesprint.run.ui.theme.SurfaceDark
import com.pacesprint.run.ui.theme.TextPrimary
import com.pacesprint.run.ui.theme.TextSecondary
import com.pacesprint.run.viewmodel.MainViewModel
import kotlinx.coroutines.launch

private data class NavTab(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaceSprintApp(viewModel: MainViewModel) {
    val appState by viewModel.appState.collectAsState()
    val workoutState by viewModel.workoutState.collectAsState()
    val gpsState by viewModel.gpsState.collectAsState()
    val cloudSyncUiState by viewModel.cloudSyncUiState.collectAsState()
    val appUpdateUiState by viewModel.appUpdateUiState.collectAsState()
    val previewResult by viewModel.previewImportResult.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val tabs = listOf(
        NavTab("计划", Icons.Rounded.DirectionsRun),
        NavTab("开跑", Icons.Rounded.Timer),
        NavTab("AI同步", Icons.Rounded.AutoAwesome),
        NavTab("记录", Icons.Rounded.History)
    )

    // 全局新版本升级弹窗
    val release = appUpdateUiState.availableRelease
    if (appUpdateUiState.showDialog && release != null) {
        AlertDialog(
            onDismissRequest = { if (!appUpdateUiState.isDownloading) viewModel.dismissUpdateDialog() },
            title = { Text("发现新版本 v${release.versionName}") },
            text = {
                Column {
                    Text(release.releaseNotes, color = TextPrimary, fontSize = 14.sp)
                    if (appUpdateUiState.isDownloading) {
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { appUpdateUiState.downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "正在下载安装包 ${(appUpdateUiState.downloadProgress * 100).toInt()}%...",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !appUpdateUiState.isDownloading,
                    onClick = {
                        viewModel.downloadAndInstallUpdate { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                ) {
                    Text(if (appUpdateUiState.isDownloading) "下载中..." else "立即更新", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                if (!appUpdateUiState.isDownloading) {
                    TextButton(onClick = viewModel::dismissUpdateDialog) {
                        Text("稍后再说")
                    }
                }
            }
        )
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "配速冲刺 · 训练计划"
                            1 -> "配速冲刺 · GPS 训练执行"
                            2 -> "配速冲刺 · AI 云端同步"
                            else -> "配速冲刺 · 打卡记录"
                        },
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                },
                actions = {
                    if (selectedTab == 0) {
                        IconButton(
                            enabled = !cloudSyncUiState.isSyncing,
                            onClick = {
                                viewModel.syncFromCloud { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            }
                        ) {
                            if (cloudSyncUiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = AccentGreen
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.CloudSync,
                                    contentDescription = "一键云端同步最新计划",
                                    tint = AccentGreen
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> PlanScreen(
                    state = appState,
                    onSelectPhase = viewModel::selectPhase,
                    onSelectPlan = viewModel::selectActivePlan,
                    onDeletePlan = viewModel::deletePlan,
                    onStartSession = { session, phaseName, skipWarmup ->
                        viewModel.startWorkout(session, phaseName, skipWarmup)
                        selectedTab = 1
                    }
                )
                1 -> WorkoutScreen(
                    workoutState = workoutState,
                    gpsState = gpsState,
                    voiceEnabled = appState.voiceEnabled,
                    metronomeEnabled = appState.metronomeEnabled,
                    metronomeBpm = appState.metronomeBpm,
                    onToggleVoice = viewModel::toggleVoice,
                    onToggleMetronome = { viewModel.toggleMetronome(it) },
                    onUpdateBpm = viewModel::updateMetronomeBpm,
                    onToggleGpsAutoLap = viewModel::toggleGpsAutoLap,
                    onTogglePause = viewModel::togglePauseWorkout,
                    onToggleLock = viewModel::toggleScreenLock,
                    onSkipStage = viewModel::skipStage,
                    onRecordLap = viewModel::recordLapOrFinish,
                    onFinishEarly = viewModel::finishWorkoutEarly,
                    onSaveLog = { rpe, note ->
                        viewModel.saveCompletedWorkoutLog(rpe, note)
                        selectedTab = 3
                    },
                    onDiscardLog = {
                        viewModel.discardCompletedWorkout()
                        selectedTab = 0
                    },
                    onGoToPlan = { selectedTab = 0 }
                )
                2 -> ImportScreen(
                    cloudSyncUrl = appState.cloudSyncUrl,
                    autoSyncOnLaunch = appState.autoSyncOnLaunch,
                    lastSyncMillis = appState.lastSyncMillis,
                    cloudSyncUiState = cloudSyncUiState,
                    updateRepoSlug = appState.updateRepoSlug,
                    appUpdateUiState = appUpdateUiState,
                    previewResult = previewResult,
                    onSaveCloudConfig = viewModel::updateCloudSyncConfig,
                    onTriggerCloudSync = { url ->
                        viewModel.syncFromCloud(urlOverride = url) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    onSaveRepoSlug = viewModel::updateRepoSlug,
                    onCheckAppUpdate = { slug ->
                        viewModel.checkAppUpdate(repoOverride = slug) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    onParsePreview = viewModel::previewAiPlanImport,
                    onConfirmImport = { plan ->
                        viewModel.confirmImportPlan(plan)
                        selectedTab = 0
                    },
                    onExportActivePlanJson = viewModel::exportActivePlanJson,
                    onShowMessage = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
                3 -> HistoryScreen(state = appState)
            }
        }
    }
}

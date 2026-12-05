package com.pacesprint.run.ui.screens

import android.app.Activity
import android.view.WindowManager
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pacesprint.run.engine.ActiveWorkoutUiState
import com.pacesprint.run.engine.GpsUiState
import com.pacesprint.run.engine.RunnerStage
import com.pacesprint.run.model.WorkoutType
import com.pacesprint.run.model.formatSecondsToMinSec
import com.pacesprint.run.ui.theme.AccentAmber
import com.pacesprint.run.ui.theme.AccentBlue
import com.pacesprint.run.ui.theme.AccentGreen
import com.pacesprint.run.ui.theme.AccentOrange
import com.pacesprint.run.ui.theme.SurfaceCard
import com.pacesprint.run.ui.theme.TextPrimary
import com.pacesprint.run.ui.theme.TextSecondary

@Composable
fun WorkoutScreen(
    workoutState: ActiveWorkoutUiState,
    gpsState: GpsUiState,
    voiceEnabled: Boolean,
    metronomeEnabled: Boolean,
    metronomeBpm: Int,
    onToggleVoice: (Boolean) -> Unit,
    onToggleMetronome: (Boolean) -> Unit,
    onUpdateBpm: (Int) -> Unit,
    onToggleGpsAutoLap: (Boolean) -> Unit,
    onTogglePause: () -> Unit,
    onToggleLock: () -> Unit,
    onSkipStage: () -> Unit,
    onRecordLap: () -> Unit,
    onFinishEarly: () -> Unit,
    onSaveLog: (Int, String) -> Unit,
    onDiscardLog: () -> Unit,
    onGoToPlan: () -> Unit
) {
    val context = LocalContext.current
    val session = workoutState.session

    DisposableEffect(workoutState.stage) {
        val window = (context as? Activity)?.window
        if (workoutState.stage != RunnerStage.IDLE && workoutState.stage != RunnerStage.FINISHED) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    if (session == null || workoutState.stage == RunnerStage.IDLE) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "尚未开始训练",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "请在「计划」页选择今天的有氧跑、400m 间歇跑或 1000m 测验。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onGoToPlan,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                ) {
                    Text("去选择训练课", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    if (workoutState.stage == RunnerStage.FINISHED) {
        var rpe by remember { mutableIntStateOf(3) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = {},
            title = { Text("训练完成！保存本次记录") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val distKm = "%.2f km".format(gpsState.totalDistanceMeters / 1000.0)
                    Text(
                        text = "${session.title}\n总用时：${formatSecondsToMinSec(workoutState.totalElapsedSeconds)} · GPS：$distKm",
                        color = TextPrimary
                    )
                    Text("主观体感强度（RPE 1轻松 - 5极限）：", fontSize = 13.sp, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { level ->
                            FilterChip(
                                selected = rpe == level,
                                onClick = { rpe = level },
                                label = { Text("$level") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("备注（如：小腿状态、呼吸节奏）") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSaveLog(rpe, note) },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                ) {
                    Text("保存打卡", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDiscardLog) {
                    Text("不保存")
                }
            }
        )
    }

    val (stageTitle, stageColor) = when (workoutState.stage) {
        RunnerStage.WARMUP -> "热身准备" to AccentBlue
        RunnerStage.ACTIVE_RUN -> when (session.type) {
            WorkoutType.INTERVAL -> "第 ${workoutState.currentSet} / ${workoutState.totalSets} 组冲刺" to AccentOrange
            WorkoutType.AEROBIC -> "有氧耐力慢跑中" to AccentGreen
            WorkoutType.TIME_TRIAL -> "1000m 全速测验" to AccentGreen
        }
        RunnerStage.INTERVAL_REST -> "组间慢走休息（切勿立刻坐下）" to AccentBlue
        RunnerStage.COOLDOWN -> "冷身慢走与拉伸" to AccentBlue
        else -> "训练结束" to AccentGreen
    }

    val displayedSeconds = when (workoutState.stage) {
        RunnerStage.WARMUP, RunnerStage.INTERVAL_REST, RunnerStage.COOLDOWN -> {
            val target = workoutState.stageTargetSeconds ?: 0
            (target - workoutState.stageElapsedSeconds).coerceAtLeast(0)
        }
        else -> workoutState.stageElapsedSeconds
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.title, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 17.sp)
                    Text(
                        "总耗时 ${formatSecondsToMinSec(workoutState.totalElapsedSeconds)} · ${workoutState.phaseName}",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onToggleLock) {
                    Icon(
                        imageVector = if (workoutState.screenLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = "防误触锁屏",
                        tint = if (workoutState.screenLocked) AccentAmber else TextSecondary
                    )
                }
            }
        }

        // 主计时卡片
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(stageColor.copy(alpha = 0.2f))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = stageTitle,
                            color = stageColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = formatSecondsToMinSec(displayedSeconds),
                        fontSize = 68.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        letterSpacing = 2.sp
                    )

                    if (workoutState.stage == RunnerStage.ACTIVE_RUN && session.type == WorkoutType.INTERVAL) {
                        val minStr = formatSecondsToMinSec(session.targetRepMinSeconds ?: 108)
                        val maxStr = formatSecondsToMinSec(session.targetRepMaxSeconds ?: 112)
                        Text(
                            text = "目标区间 $minStr – $maxStr（第一组严禁超速）",
                            color = AccentAmber,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }

                    if (workoutState.lastFeedback.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = workoutState.lastFeedback,
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // GPS 实时距离与配速仪表盘
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (gpsState.hasFix) Icons.Rounded.GpsFixed else Icons.Rounded.GpsNotFixed,
                                contentDescription = null,
                                tint = if (gpsState.hasFix) AccentGreen else AccentAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = gpsState.statusText,
                                color = if (gpsState.hasFix) AccentGreen else AccentAmber,
                                fontSize = 12.sp
                            )
                        }
                        if (session.type != WorkoutType.AEROBIC) {
                            FilterChip(
                                selected = workoutState.gpsAutoLapEnabled,
                                onClick = { if (!workoutState.screenLocked) onToggleGpsAutoLap(!workoutState.gpsAutoLapEnabled) },
                                label = { Text("GPS自动计圈", fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val stageDistText = if (session.type == WorkoutType.AEROBIC) {
                            "%.2f km".format(gpsState.stageDistanceMeters / 1000.0)
                        } else {
                            "${gpsState.stageDistanceMeters.toInt()} m"
                        }
                        val paceText = gpsState.currentPaceSecondsPerKm?.let {
                            "${formatSecondsToMinSec(it)} /km"
                        } ?: "--:--"
                        val totalKmText = "%.2f km".format(gpsState.totalDistanceMeters / 1000.0)

                        GpsMetricBox(
                            label = if (session.type == WorkoutType.INTERVAL) "本组距离" else "当前距离",
                            value = stageDistText,
                            color = AccentGreen,
                            modifier = Modifier.weight(1f)
                        )
                        GpsMetricBox(
                            label = "实时配速",
                            value = paceText,
                            color = AccentBlue,
                            modifier = Modifier.weight(1f)
                        )
                        GpsMetricBox(
                            label = "累计总距",
                            value = totalKmText,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 语音播报 & 步频节拍器控制栏
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = voiceEnabled,
                        onClick = { if (!workoutState.screenLocked) onToggleVoice(!voiceEnabled) },
                        label = { Text(if (voiceEnabled) "语音播报开" else "语音静音") },
                        leadingIcon = {
                            Icon(
                                if (voiceEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = metronomeEnabled,
                            onClick = { if (!workoutState.screenLocked) onToggleMetronome(!metronomeEnabled) },
                            label = { Text("步频 $metronomeBpm") },
                            leadingIcon = {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        IconButton(
                            onClick = { if (!workoutState.screenLocked) onUpdateBpm(metronomeBpm - 2) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "降步频", tint = TextSecondary)
                        }
                        IconButton(
                            onClick = { if (!workoutState.screenLocked) onUpdateBpm(metronomeBpm + 2) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "升步频", tint = TextSecondary)
                        }
                    }
                }
            }
        }

        // 主操作按钮
        item {
            if (workoutState.screenLocked) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AccentAmber.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "防误触锁已开启，点击右上角锁图标即可解锁操作。",
                        color = AccentAmber,
                        modifier = Modifier.padding(14.dp),
                        fontSize = 13.sp
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (workoutState.stage == RunnerStage.ACTIVE_RUN) {
                        val primaryLabel = when (session.type) {
                            WorkoutType.INTERVAL -> "完成第 ${workoutState.currentSet} 组 400m（计圈打卡）"
                            WorkoutType.AEROBIC -> "完成本次有氧耐力跑"
                            WorkoutType.TIME_TRIAL -> when (workoutState.timeTrialLapIndex) {
                                0 -> "400m 过线计圈（第 1 圈）"
                                1 -> "800m 过线计圈（第 2 圈）"
                                else -> "1000m 冲线完成测试！"
                            }
                        }
                        Button(
                            onClick = onRecordLap,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(primaryLabel, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    } else if (workoutState.stage == RunnerStage.WARMUP ||
                        workoutState.stage == RunnerStage.INTERVAL_REST ||
                        workoutState.stage == RunnerStage.COOLDOWN
                    ) {
                        Button(
                            onClick = onSkipStage,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("跳过当前阶段，进入下一步", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTogglePause,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                if (workoutState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (workoutState.isRunning) "暂停" else "继续")
                        }
                        OutlinedButton(
                            onClick = onFinishEarly,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("提前结束训练", color = AccentAmber)
                        }
                    }
                }
            }
        }

        if (workoutState.splits.isNotEmpty()) {
            item {
                Text(
                    text = "本场分段配速记录",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            items(workoutState.splits) { split ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(split.label, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(split.verdict, color = TextSecondary, fontSize = 12.sp)
                        }
                        Text(
                            text = formatSecondsToMinSec(split.elapsedSeconds),
                            color = if (split.verdict.contains("达标") || split.verdict.contains("突破")) AccentGreen else AccentAmber,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsMetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF121B24))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 11.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

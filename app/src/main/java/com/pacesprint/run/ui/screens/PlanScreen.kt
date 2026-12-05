package com.pacesprint.run.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pacesprint.run.model.AppPersistedState
import com.pacesprint.run.model.WorkoutSession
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
fun PlanScreen(
    state: AppPersistedState,
    onSelectPhase: (Int) -> Unit,
    onSelectPlan: (String) -> Unit,
    onDeletePlan: (String) -> Unit,
    onStartSession: (WorkoutSession, String, Boolean) -> Unit
) {
    val activePlan = state.plans.firstOrNull { it.id == state.activePlanId } ?: state.plans.firstOrNull()
    if (activePlan == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("正在加载训练计划...", color = TextSecondary)
        }
        return
    }

    val safePhaseIndex = state.selectedPhaseIndex.coerceIn(0, (activePlan.phases.size - 1).coerceAtLeast(0))
    val currentPhase = activePlan.phases.getOrNull(safePhaseIndex)
    var planMenuExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 顶部计划总览卡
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePlan.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            if (activePlan.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = activePlan.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (state.plans.size > 1) {
                            Box {
                                OutlinedButton(
                                    onClick = { planMenuExpanded = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("切换计划(${state.plans.size})", fontSize = 12.sp)
                                }
                                DropdownMenu(
                                    expanded = planMenuExpanded,
                                    onDismissRequest = { planMenuExpanded = false }
                                ) {
                                    state.plans.forEach { plan ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = if (plan.id == activePlan.id) "✓ ${plan.title}" else plan.title,
                                                        maxLines = 1,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (state.plans.size > 1) {
                                                        IconButton(
                                                            onClick = {
                                                                onDeletePlan(plan.id)
                                                                planMenuExpanded = false
                                                            },
                                                            modifier = Modifier.size(28.dp)
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.Delete,
                                                                contentDescription = "删除计划",
                                                                tint = TextSecondary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            onClick = {
                                                onSelectPlan(plan.id)
                                                planMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricPill("当前底子", formatSecondsToMinSec(activePlan.currentBaselineSeconds), TextSecondary, Modifier.weight(1f))
                        MetricPill("及格线", formatSecondsToMinSec(activePlan.passLineSeconds), AccentAmber, Modifier.weight(1f))
                        MetricPill("目标稳进", formatSecondsToMinSec(activePlan.targetTimeSeconds), AccentGreen, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "训练频率：${activePlan.weeklyFrequency}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AccentBlue
                    )
                }
            }
        }

        // 阶段切换栏
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(activePlan.phases) { index, phase ->
                    val selected = index == safePhaseIndex
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPhase(index) },
                        label = {
                            Text(
                                text = phase.name,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentGreen.copy(alpha = 0.22f),
                            selectedLabelColor = AccentGreen
                        )
                    )
                }
            }
        }

        // 阶段目标与防伤提醒
        if (currentPhase != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "阶段目标",
                                style = MaterialTheme.typography.labelLarge,
                                color = AccentGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = currentPhase.goal,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )

                        if (!currentPhase.warningNote.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AccentAmber.copy(alpha = 0.14f))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = AccentAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = currentPhase.warningNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AccentAmber
                                )
                            }
                        }
                    }
                }
            }

            // 本阶段训练课列表
            items(currentPhase.sessions, key = { it.id }) { session ->
                WorkoutSessionCard(
                    session = session,
                    onStartWithWarmup = { onStartSession(session, currentPhase.name, false) },
                    onStartDirect = { onStartSession(session, currentPhase.name, true) }
                )
            }
        }

        // 防受伤、提速快要点
        if (activePlan.tips.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "防受伤与提速核心要点",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        activePlan.tips.forEachIndexed { idx, tip ->
                            Text(
                                text = "${idx + 1}. $tip",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF121B24))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, fontSize = 11.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

@Composable
private fun WorkoutSessionCard(
    session: WorkoutSession,
    onStartWithWarmup: () -> Unit,
    onStartDirect: () -> Unit
) {
    val (tagText, tagColor) = when (session.type) {
        WorkoutType.AEROBIC -> "有氧耐力" to AccentBlue
        WorkoutType.INTERVAL -> "间歇提速" to AccentOrange
        WorkoutType.TIME_TRIAL -> "1000m 测验" to AccentGreen
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(tagColor.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = tagText,
                            color = tagColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = session.frequencyLabel,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = "建议步频 ${session.recommendedCadenceBpm} BPM",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = session.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = session.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                lineHeight = 18.sp
            )

            // 关键参数条
            val paramSummary = when (session.type) {
                WorkoutType.INTERVAL -> {
                    val minStr = formatSecondsToMinSec(session.targetRepMinSeconds ?: 108)
                    val maxStr = formatSecondsToMinSec(session.targetRepMaxSeconds ?: 112)
                    val restStr = formatSecondsToMinSec(session.restSeconds ?: 180)
                    "每组 ${session.intervalDistanceMeters ?: 400}m · 目标 $minStr–$maxStr · 组间歇 $restStr"
                }
                WorkoutType.AEROBIC -> {
                    val pMin = session.paceMinSecondsPerKm?.let { formatSecondsToMinSec(it) } ?: "6:30"
                    val pMax = session.paceMaxSecondsPerKm?.let { formatSecondsToMinSec(it) } ?: "7:00"
                    "目标配速 $pMin–$pMax /公里 · 热身 ${session.warmupSeconds / 60} 分钟"
                }
                WorkoutType.TIME_TRIAL -> {
                    "全程 ${session.testDistanceMeters ?: 1000}m · 400m / 800m / 1000m 分段计圈"
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = paramSummary,
                style = MaterialTheme.typography.labelMedium,
                color = tagColor
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartDirect,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("直接开跑", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onStartWithWarmup,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.DirectionsRun, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("含热身")
                }
            }
        }
    }
}

package com.pacesprint.run.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pacesprint.run.model.AppPersistedState
import com.pacesprint.run.model.WorkoutType
import com.pacesprint.run.model.formatSecondsToMinSec
import com.pacesprint.run.ui.theme.AccentAmber
import com.pacesprint.run.ui.theme.AccentBlue
import com.pacesprint.run.ui.theme.AccentGreen
import com.pacesprint.run.ui.theme.SurfaceCard
import com.pacesprint.run.ui.theme.TextPrimary
import com.pacesprint.run.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(state: AppPersistedState) {
    val logs = state.logs
    val totalMinutes = logs.sumOf { it.totalDurationSeconds } / 60
    val best1000m = logs
        .filter { it.type == WorkoutType.TIME_TRIAL && it.splits.isNotEmpty() }
        .minOfOrNull { it.splits.sumOf { s -> s.elapsedSeconds } }

    val dateFormatter = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryBox("累计打卡", "${logs.size} 次", AccentGreen, Modifier.weight(1f))
                SummaryBox("累计训练", "$totalMinutes 分钟", AccentBlue, Modifier.weight(1f))
                SummaryBox(
                    "1000m 最佳",
                    best1000m?.let { formatSecondsToMinSec(it) } ?: "--:--",
                    AccentAmber,
                    Modifier.weight(1f)
                )
            }
        }

        if (logs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "还没有训练打卡记录，完成一次跑步后会自动出现在这里。",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            items(logs, key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = log.sessionTitle,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = dateFormatter.format(Date(log.completedAtMillis)),
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${log.phaseName} · 总用时 ${formatSecondsToMinSec(log.totalDurationSeconds)} · 体感 RPE ${log.rpe}/5",
                            color = AccentBlue,
                            fontSize = 12.sp
                        )

                        if (log.splits.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            log.splits.forEach { sp ->
                                Text(
                                    text = "  • ${sp.label}：${formatSecondsToMinSec(sp.elapsedSeconds)}（${sp.verdict}）",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (log.note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "备注：${log.note}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceCard)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 11.sp, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

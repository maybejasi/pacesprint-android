package com.pacesprint.run.model

import kotlinx.serialization.Serializable
import java.util.UUID

const val DEFAULT_CLOUD_SYNC_URL =
    "https://drive.google.com/file/d/1OYOuu6UizPJhscMKsXN1SrN-BJQY9fy8/view?usp=drivesdk"

@Serializable
enum class WorkoutType {
    AEROBIC,     // 有氧耐力跑
    INTERVAL,    // 间歇提速跑（如 400m x 4 组）
    TIME_TRIAL   // 1000m 全速测验
}

@Serializable
data class TrainingPlan(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String = "",
    val weeklyFrequency: String = "每周 3–4 练，隔天跑",
    val targetTimeSeconds: Int = 260,     // 默认 4分20秒 = 260s
    val passLineSeconds: Int = 265,       // 默认 4分25秒 = 265s
    val currentBaselineSeconds: Int = 300,// 默认 5分00秒 = 300s
    val phases: List<TrainingPhase>,
    val tips: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Serializable
data class TrainingPhase(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val weekRange: String,
    val goal: String,
    val warningNote: String? = null,
    val sessions: List<WorkoutSession>
)

@Serializable
data class WorkoutSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: WorkoutType,
    val frequencyLabel: String = "每周 1 次",
    val description: String,
    val distanceKmMin: Float? = null,
    val distanceKmMax: Float? = null,
    val paceMinSecondsPerKm: Int? = null,
    val paceMaxSecondsPerKm: Int? = null,
    val intervalDistanceMeters: Int? = null,
    val sets: Int? = null,
    val targetRepMinSeconds: Int? = null,
    val targetRepMaxSeconds: Int? = null,
    val restSeconds: Int? = null,
    val testDistanceMeters: Int? = null,
    val recommendedCadenceBpm: Int = 178,
    val warmupSeconds: Int = 300,
    val cooldownSeconds: Int = 180
)

@Serializable
data class SplitRecord(
    val label: String,
    val elapsedSeconds: Int,
    val targetMinSeconds: Int? = null,
    val targetMaxSeconds: Int? = null,
    val verdict: String = ""
)

@Serializable
data class WorkoutLog(
    val id: String = UUID.randomUUID().toString(),
    val planId: String,
    val phaseName: String,
    val sessionTitle: String,
    val type: WorkoutType,
    val completedAtMillis: Long = System.currentTimeMillis(),
    val totalDurationSeconds: Int,
    val splits: List<SplitRecord> = emptyList(),
    val rpe: Int = 3,
    val note: String = ""
)

@Serializable
data class AppPersistedState(
    val plans: List<TrainingPlan> = emptyList(),
    val activePlanId: String = "",
    val selectedPhaseIndex: Int = 0,
    val logs: List<WorkoutLog> = emptyList(),
    val voiceEnabled: Boolean = true,
    val metronomeEnabled: Boolean = false,
    val metronomeBpm: Int = 178,
    val cloudSyncUrl: String = DEFAULT_CLOUD_SYNC_URL,
    val autoSyncOnLaunch: Boolean = true,
    val lastSyncMillis: Long? = null,
    val updateRepoSlug: String = "maybejasi/pacesprint-android"
)

fun formatSecondsToMinSec(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%d:%02d".format(mins, secs)
}

fun formatSecondsToChinese(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return when {
        mins == 0 -> "${secs}秒"
        secs == 0 -> "${mins}分"
        else -> "${mins}分${secs}秒"
    }
}

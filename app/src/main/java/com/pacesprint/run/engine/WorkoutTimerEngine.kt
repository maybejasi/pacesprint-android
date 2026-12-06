package com.pacesprint.run.engine

import android.os.SystemClock
import com.pacesprint.run.model.SplitRecord
import com.pacesprint.run.model.WorkoutSession
import com.pacesprint.run.model.WorkoutType
import com.pacesprint.run.model.formatSecondsToChinese
import com.pacesprint.run.model.formatSecondsToMinSec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RunnerStage {
    IDLE,
    WARMUP,
    ACTIVE_RUN,
    INTERVAL_REST,
    COOLDOWN,
    FINISHED
}

data class ActiveWorkoutUiState(
    val session: WorkoutSession? = null,
    val phaseName: String = "",
    val stage: RunnerStage = RunnerStage.IDLE,
    val isRunning: Boolean = false,
    val totalElapsedSeconds: Int = 0,
    val stageElapsedSeconds: Int = 0,
    val stageTargetSeconds: Int? = null,
    val currentSet: Int = 1,
    val totalSets: Int = 1,
    val timeTrialLapIndex: Int = 0,
    val splits: List<SplitRecord> = emptyList(),
    val lastFeedback: String = "",
    val screenLocked: Boolean = false,
    val gpsAutoLapEnabled: Boolean = false
)

class WorkoutTimerEngine(
    private val scope: CoroutineScope,
    private val voiceCoach: VoiceCoach,
    private val onForegroundStart: (title: String, content: String) -> Unit,
    private val onForegroundTick: (state: ActiveWorkoutUiState) -> Unit,
    private val onForegroundStop: () -> Unit,
    private val onStageDistanceReset: () -> Unit
) {
    private val _state = MutableStateFlow(ActiveWorkoutUiState())
    val state: StateFlow<ActiveWorkoutUiState> = _state.asStateFlow()

    private var tickerJob: Job? = null
    private var passLineSeconds: Int = 265
    private var targetLineSeconds: Int = 260
    private var announcedAerobicKm: Int = 0
    private var lastKmTimestampSec: Int = 0

    // 硬件单调时钟基准：彻底杜绝锁屏或 CPU 降频导致的计时漂移
    private var accumulatedTotalMs: Long = 0L
    private var accumulatedStageMs: Long = 0L
    private var lastResumeRealtimeMs: Long = 0L

    private fun nowRealtimeMs(): Long = SystemClock.elapsedRealtime()

    private fun currentTotalElapsedMs(): Long {
        return if (_state.value.isRunning && lastResumeRealtimeMs > 0L) {
            accumulatedTotalMs + (nowRealtimeMs() - lastResumeRealtimeMs).coerceAtLeast(0L)
        } else {
            accumulatedTotalMs
        }
    }

    private fun currentStageElapsedMs(): Long {
        return if (_state.value.isRunning && lastResumeRealtimeMs > 0L) {
            accumulatedStageMs + (nowRealtimeMs() - lastResumeRealtimeMs).coerceAtLeast(0L)
        } else {
            accumulatedStageMs
        }
    }

    private fun resetStageClockKeepingTotal() {
        val now = nowRealtimeMs()
        if (_state.value.isRunning && lastResumeRealtimeMs > 0L) {
            accumulatedTotalMs += (now - lastResumeRealtimeMs).coerceAtLeast(0L)
        }
        accumulatedStageMs = 0L
        lastResumeRealtimeMs = if (_state.value.isRunning) now else 0L
    }

    fun startSession(
        session: WorkoutSession,
        phaseName: String,
        passSeconds: Int,
        targetSeconds: Int,
        skipWarmup: Boolean = false,
        gpsAutoLapEnabled: Boolean = false
    ) {
        stopTicker()
        passLineSeconds = passSeconds
        targetLineSeconds = targetSeconds
        announcedAerobicKm = 0
        lastKmTimestampSec = 0
        accumulatedTotalMs = 0L
        accumulatedStageMs = 0L
        lastResumeRealtimeMs = nowRealtimeMs()
        onStageDistanceReset()

        val initialStage = if (skipWarmup || session.warmupSeconds <= 0) {
            RunnerStage.ACTIVE_RUN
        } else {
            RunnerStage.WARMUP
        }

        val targetForStage = when (initialStage) {
            RunnerStage.WARMUP -> session.warmupSeconds
            RunnerStage.ACTIVE_RUN -> session.targetRepMaxSeconds
            else -> null
        }

        _state.value = ActiveWorkoutUiState(
            session = session,
            phaseName = phaseName,
            stage = initialStage,
            isRunning = true,
            totalElapsedSeconds = 0,
            stageElapsedSeconds = 0,
            stageTargetSeconds = targetForStage,
            currentSet = 1,
            totalSets = session.sets ?: 1,
            timeTrialLapIndex = 0,
            splits = emptyList(),
            gpsAutoLapEnabled = gpsAutoLapEnabled,
            lastFeedback = when (initialStage) {
                RunnerStage.WARMUP -> "先慢跑与动态热身，活动踝膝关节"
                else -> buildStartCue(session)
            }
        )

        voiceCoach.speak(
            if (initialStage == RunnerStage.WARMUP) {
                "开始热身，时长${formatSecondsToChinese(session.warmupSeconds)}，活动脚踝和膝盖，准备进入${session.title}"
            } else {
                buildStartCue(session)
            }
        )
        onForegroundStart(session.title, "GPS 与语音配速播报运行中")
        launchTicker()
    }

    fun toggleGpsAutoLap(enabled: Boolean) {
        _state.value = _state.value.copy(gpsAutoLapEnabled = enabled)
    }

    /**
     * 接收 GPS 距离与配速回调：
     * - 有氧耐力跑：每完成整公里自动语音播报公里配速，并比对目标配速区间（如 6:30–7:00）
     * - 间歇跑：若开启 GPS 自动计圈，本组跑满目标米数（如 400m）自动计圈并进入休息
     * - 1000m 测验：若开启 GPS 自动计圈，自动在 400m / 800m / 1000m 触发分段播报
     */
    fun onGpsDistanceUpdated(totalMeters: Double, stageMeters: Double, currentPaceSecPerKm: Int?) {
        val cur = _state.value
        val session = cur.session ?: return
        if (!cur.isRunning || cur.stage != RunnerStage.ACTIVE_RUN) return

        val exactStageElapsed = (currentStageElapsedMs() / 1000L).toInt()

        when (session.type) {
            WorkoutType.AEROBIC -> {
                val completedKm = (stageMeters / 1000.0).toInt()
                if (completedKm > announcedAerobicKm) {
                    announcedAerobicKm = completedKm
                    val kmDuration = (exactStageElapsed - lastKmTimestampSec).coerceAtLeast(120)
                    lastKmTimestampSec = exactStageElapsed

                    val pMin = session.paceMinSecondsPerKm
                    val pMax = session.paceMaxSecondsPerKm
                    val paceHint = when {
                        pMin != null && kmDuration < pMin - 10 -> "配速偏快，稍微压慢一点留住体力"
                        pMax != null && kmDuration > pMax + 15 -> "配速略慢，保持小步高频摆臂"
                        else -> "配速非常稳，继续保持"
                    }

                    val split = SplitRecord(
                        label = "第 $completedKm 公里",
                        elapsedSeconds = kmDuration,
                        targetMinSeconds = pMin,
                        targetMaxSeconds = pMax,
                        verdict = "配速 ${formatSecondsToMinSec(kmDuration)}/km"
                    )
                    _state.value = cur.copy(
                        splits = cur.splits + split,
                        lastFeedback = "已完成 $completedKm 公里 · 本公里配速 ${formatSecondsToMinSec(kmDuration)}（$paceHint）"
                    )
                    voiceCoach.speak("已完成第${completedKm}公里，本公里用时${formatSecondsToChinese(kmDuration)}，$paceHint。")
                }
            }
            WorkoutType.INTERVAL -> {
                if (cur.gpsAutoLapEnabled) {
                    val targetMeters = (session.intervalDistanceMeters ?: 400).toDouble()
                    if (stageMeters >= targetMeters && exactStageElapsed >= 45) {
                        recordLapOrCompleteStage()
                    }
                }
            }
            WorkoutType.TIME_TRIAL -> {
                if (cur.gpsAutoLapEnabled) {
                    val threshold = when (cur.timeTrialLapIndex) {
                        0 -> 400.0
                        1 -> 800.0
                        else -> (session.testDistanceMeters ?: 1000).toDouble()
                    }
                    if (stageMeters >= threshold && exactStageElapsed >= 40) {
                        recordLapOrCompleteStage()
                    }
                }
            }
        }
    }

    fun togglePause() {
        val cur = _state.value
        if (cur.stage == RunnerStage.IDLE || cur.stage == RunnerStage.FINISHED) return
        val nextRunning = !cur.isRunning
        if (nextRunning) {
            lastResumeRealtimeMs = nowRealtimeMs()
            _state.value = cur.copy(isRunning = true)
            voiceCoach.speak("继续训练")
            launchTicker()
        } else {
            val now = nowRealtimeMs()
            if (lastResumeRealtimeMs > 0L) {
                val delta = (now - lastResumeRealtimeMs).coerceAtLeast(0L)
                accumulatedTotalMs += delta
                accumulatedStageMs += delta
            }
            lastResumeRealtimeMs = 0L
            stopTicker()
            val pausedState = cur.copy(
                isRunning = false,
                totalElapsedSeconds = (accumulatedTotalMs / 1000L).toInt(),
                stageElapsedSeconds = (accumulatedStageMs / 1000L).toInt()
            )
            _state.value = pausedState
            onForegroundTick(pausedState)
            voiceCoach.speak("已暂停")
        }
    }

    fun toggleScreenLock() {
        val cur = _state.value
        _state.value = cur.copy(screenLocked = !cur.screenLocked)
    }

    fun skipCurrentStage() {
        val cur = _state.value
        val session = cur.session ?: return
        when (cur.stage) {
            RunnerStage.WARMUP -> {
                resetStageClockKeepingTotal()
                onStageDistanceReset()
                _state.value = cur.copy(
                    stage = RunnerStage.ACTIVE_RUN,
                    stageElapsedSeconds = 0,
                    stageTargetSeconds = session.targetRepMaxSeconds,
                    lastFeedback = buildStartCue(session)
                )
                voiceCoach.speak(buildStartCue(session))
            }
            RunnerStage.INTERVAL_REST -> {
                resetStageClockKeepingTotal()
                onStageDistanceReset()
                val nextSet = cur.currentSet + 1
                _state.value = cur.copy(
                    stage = RunnerStage.ACTIVE_RUN,
                    currentSet = nextSet,
                    stageElapsedSeconds = 0,
                    stageTargetSeconds = session.targetRepMaxSeconds,
                    lastFeedback = "开始第 $nextSet / ${cur.totalSets} 组，保持小步高频"
                )
                voiceCoach.speak("休息结束，开始第${nextSet}组${session.intervalDistanceMeters ?: 400}米，摆臂高频，稳住配速！")
            }
            RunnerStage.COOLDOWN -> finishWorkout()
            else -> Unit
        }
    }

    fun recordLapOrCompleteStage() {
        val cur = _state.value
        val session = cur.session ?: return
        if (cur.stage != RunnerStage.ACTIVE_RUN) return

        val exactStageElapsed = (currentStageElapsedMs() / 1000L).toInt()
        val exactTotalElapsed = (currentTotalElapsedMs() / 1000L).toInt()
        val syncedCur = cur.copy(
            totalElapsedSeconds = exactTotalElapsed,
            stageElapsedSeconds = exactStageElapsed
        )

        when (session.type) {
            WorkoutType.INTERVAL -> handleIntervalLap(syncedCur, session)
            WorkoutType.TIME_TRIAL -> handleTimeTrialLap(syncedCur, session)
            WorkoutType.AEROBIC -> {
                val split = SplitRecord(
                    label = "有氧耐力跑总计",
                    elapsedSeconds = exactStageElapsed,
                    verdict = "完成"
                )
                _state.value = syncedCur.copy(
                    splits = syncedCur.splits + split,
                    lastFeedback = "有氧跑完成，总计 ${formatSecondsToChinese(exactStageElapsed)}"
                )
                finishWorkout()
            }
        }
    }

    private fun handleIntervalLap(cur: ActiveWorkoutUiState, session: WorkoutSession) {
        val elapsed = cur.stageElapsedSeconds
        val minT = session.targetRepMinSeconds ?: 100
        val maxT = session.targetRepMaxSeconds ?: 105

        val (verdict, voiceMsg) = when {
            elapsed < minT - 3 && cur.currentSet == 1 -> {
                "偏快（第一组注意压速）" to
                    "第1组用时${formatSecondsToChinese(elapsed)}，偏快了！下一组千万压住节奏，别把体能提前透支。"
            }
            elapsed < minT -> {
                "偏快" to "第${cur.currentSet}组用时${formatSecondsToChinese(elapsed)}，略快于目标区间，注意稳住呼吸。"
            }
            elapsed <= maxT -> {
                "完美达标" to "第${cur.currentSet}组用时${formatSecondsToChinese(elapsed)}，精准卡在目标配速内，非常稳！"
            }
            else -> {
                "略慢 ${elapsed - maxT} 秒" to "第${cur.currentSet}组用时${formatSecondsToChinese(elapsed)}，略慢${elapsed - maxT}秒，下一组加快摆臂步频。"
            }
        }

        val record = SplitRecord(
            label = "第 ${cur.currentSet} 组 ${session.intervalDistanceMeters ?: 400}m",
            elapsedSeconds = elapsed,
            targetMinSeconds = minT,
            targetMaxSeconds = maxT,
            verdict = verdict
        )
        val updatedSplits = cur.splits + record
        resetStageClockKeepingTotal()
        onStageDistanceReset()

        if (cur.currentSet >= cur.totalSets) {
            _state.value = cur.copy(
                splits = updatedSplits,
                stage = RunnerStage.COOLDOWN,
                stageElapsedSeconds = 0,
                stageTargetSeconds = session.cooldownSeconds,
                lastFeedback = "全部 ${cur.totalSets} 组间歇完成！进入慢走冷身与拉伸"
            )
            voiceCoach.speak("$voiceMsg 全部${cur.totalSets}组间歇完成，开始慢走冷身放松小腿。")
        } else {
            val restSec = session.restSeconds ?: 180
            _state.value = cur.copy(
                splits = updatedSplits,
                stage = RunnerStage.INTERVAL_REST,
                stageElapsedSeconds = 0,
                stageTargetSeconds = restSec,
                lastFeedback = "$verdict · 慢走休息 ${formatSecondsToChinese(restSec)}"
            )
            voiceCoach.speak("$voiceMsg 现在慢走休息${formatSecondsToChinese(restSec)}，不要立刻坐下。")
        }
    }

    private fun handleTimeTrialLap(cur: ActiveWorkoutUiState, session: WorkoutSession) {
        val elapsedTotal = cur.stageElapsedSeconds
        val prevElapsed = cur.splits.sumOf { it.elapsedSeconds }
        val lapSeconds = (elapsedTotal - prevElapsed).coerceAtLeast(1)

        when (cur.timeTrialLapIndex) {
            0 -> {
                val projected = (elapsedTotal * 2.5f).toInt()
                val split = SplitRecord(
                    label = "400m（第 1 圈）",
                    elapsedSeconds = lapSeconds,
                    verdict = "预计完赛 ${formatSecondsToChinese(projected)}"
                )
                _state.value = cur.copy(
                    timeTrialLapIndex = 1,
                    splits = cur.splits + split,
                    lastFeedback = "400m 用时 ${formatSecondsToChinese(lapSeconds)} · 预计完赛 ${formatSecondsToChinese(projected)}"
                )
                voiceCoach.speak("第一圈400米用时${formatSecondsToChinese(lapSeconds)}，按当前配速预计完赛${formatSecondsToChinese(projected)}，稳住步频！")
            }
            1 -> {
                val split = SplitRecord(
                    label = "800m（第 2 圈）",
                    elapsedSeconds = lapSeconds,
                    verdict = "累计 ${formatSecondsToChinese(elapsedTotal)}"
                )
                _state.value = cur.copy(
                    timeTrialLapIndex = 2,
                    splits = cur.splits + split,
                    lastFeedback = "800m 累计 ${formatSecondsToChinese(elapsedTotal)} · 最后 200 米顶住摆臂冲刺！"
                )
                voiceCoach.speak("800米累计${formatSecondsToChinese(elapsedTotal)}，还剩最后200米，加快摆臂冲刺！")
            }
            else -> {
                val verdict = when {
                    elapsedTotal <= targetLineSeconds -> "突破目标线（≤${formatSecondsToChinese(targetLineSeconds)}）"
                    elapsedTotal <= passLineSeconds -> "达到及格线（≤${formatSecondsToChinese(passLineSeconds)}）"
                    else -> "距及格线差 ${elapsedTotal - passLineSeconds} 秒"
                }
                val split = SplitRecord(
                    label = "1000m 冲线（末 200m）",
                    elapsedSeconds = lapSeconds,
                    verdict = verdict
                )
                _state.value = cur.copy(
                    splits = cur.splits + split,
                    lastFeedback = "1000m 完赛 ${formatSecondsToChinese(elapsedTotal)} · $verdict"
                )
                voiceCoach.speak("1000米测试完成！总成绩${formatSecondsToChinese(elapsedTotal)}，$verdict！")
                finishWorkout()
            }
        }
    }

    fun finishWorkout() {
        val exactTotal = (currentTotalElapsedMs() / 1000L).toInt()
        val exactStage = (currentStageElapsedMs() / 1000L).toInt()
        stopTicker()
        onForegroundStop()
        val cur = _state.value
        if (cur.session != null) {
            _state.value = cur.copy(
                stage = RunnerStage.FINISHED,
                isRunning = false,
                totalElapsedSeconds = exactTotal,
                stageElapsedSeconds = exactStage
            )
        }
    }

    fun reset() {
        stopTicker()
        onForegroundStop()
        accumulatedTotalMs = 0L
        accumulatedStageMs = 0L
        lastResumeRealtimeMs = 0L
        _state.value = ActiveWorkoutUiState()
    }

    private fun launchTicker() {
        stopTicker()
        tickerJob = scope.launch {
            while (isActive) {
                delay(500L)
                onTick()
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun crossed(prev: Int, curr: Int, threshold: Int): Boolean {
        return prev < threshold && curr >= threshold
    }

    private fun onTick() {
        val cur = _state.value
        val session = cur.session ?: return
        if (!cur.isRunning) return

        val nextTotal = (currentTotalElapsedMs() / 1000L).toInt()
        val nextStageElapsed = (currentStageElapsedMs() / 1000L).toInt()
        if (nextTotal == cur.totalElapsedSeconds && nextStageElapsed == cur.stageElapsedSeconds) {
            return
        }

        val prevStageElapsed = cur.stageElapsedSeconds
        var updated = cur.copy(
            totalElapsedSeconds = nextTotal,
            stageElapsedSeconds = nextStageElapsed
        )

        when (cur.stage) {
            RunnerStage.WARMUP -> {
                val target = session.warmupSeconds
                if (crossed(prevStageElapsed, nextStageElapsed, target - 10) && target > 10) {
                    voiceCoach.speak("热身还剩10秒，准备起跑")
                }
                if (nextStageElapsed >= target) {
                    resetStageClockKeepingTotal()
                    onStageDistanceReset()
                    updated = updated.copy(
                        stage = RunnerStage.ACTIVE_RUN,
                        stageElapsedSeconds = 0,
                        stageTargetSeconds = session.targetRepMaxSeconds,
                        lastFeedback = buildStartCue(session)
                    )
                    voiceCoach.speak(buildStartCue(session))
                }
            }
            RunnerStage.ACTIVE_RUN -> {
                when (session.type) {
                    WorkoutType.INTERVAL -> {
                        val maxT = session.targetRepMaxSeconds ?: 110
                        val half = maxT / 2
                        if (crossed(prevStageElapsed, nextStageElapsed, half)) {
                            voiceCoach.speak("过半程了，保持小步高频，摆臂别松")
                        } else if (crossed(prevStageElapsed, nextStageElapsed, maxT - 15)) {
                            voiceCoach.speak("距目标圈速还剩15秒")
                        } else if (crossed(prevStageElapsed, nextStageElapsed, maxT)) {
                            voiceCoach.speak("已到目标上限时间${formatSecondsToChinese(maxT)}")
                        }
                    }
                    WorkoutType.AEROBIC -> {
                        if (announcedAerobicKm == 0 && nextStageElapsed >= 300 && (prevStageElapsed / 300) < (nextStageElapsed / 300)) {
                            val mins = (nextStageElapsed / 300) * 5
                            voiceCoach.speak("已慢跑${mins}分钟，保持轻松呼吸和小步高频，不要硬跨大步")
                        }
                    }
                    WorkoutType.TIME_TRIAL -> {
                        if (crossed(prevStageElapsed, nextStageElapsed, 60)) voiceCoach.speak("已用时1分钟，稳住节奏")
                        if (crossed(prevStageElapsed, nextStageElapsed, 120)) voiceCoach.speak("已用时2分钟，注意摆臂和呼吸")
                        if (crossed(prevStageElapsed, nextStageElapsed, 180)) voiceCoach.speak("已用时3分钟，顶住600到800米极点")
                        if (crossed(prevStageElapsed, nextStageElapsed, 240)) voiceCoach.speak("已用时4分钟，全力冲刺！")
                    }
                }
            }
            RunnerStage.INTERVAL_REST -> {
                val restTarget = session.restSeconds ?: 180
                if (crossed(prevStageElapsed, nextStageElapsed, restTarget - 30) && restTarget > 30) {
                    voiceCoach.speak("休息还剩30秒，准备下一组")
                }
                if (crossed(prevStageElapsed, nextStageElapsed, restTarget - 10) && restTarget > 10) {
                    voiceCoach.speak("倒计时10秒，回到起跑线")
                }
                for (secLeft in 3 downTo 1) {
                    if (crossed(prevStageElapsed, nextStageElapsed, restTarget - secLeft)) {
                        voiceCoach.speak("$secLeft")
                    }
                }
                if (nextStageElapsed >= restTarget) {
                    resetStageClockKeepingTotal()
                    onStageDistanceReset()
                    val nextSet = cur.currentSet + 1
                    updated = updated.copy(
                        stage = RunnerStage.ACTIVE_RUN,
                        currentSet = nextSet,
                        stageElapsedSeconds = 0,
                        stageTargetSeconds = session.targetRepMaxSeconds,
                        lastFeedback = "开始第 $nextSet / ${cur.totalSets} 组"
                    )
                    voiceCoach.speak("出发！开始第${nextSet}组，压住节奏，小步高频！")
                }
            }
            RunnerStage.COOLDOWN -> {
                val coolTarget = session.cooldownSeconds
                if (nextStageElapsed >= coolTarget) {
                    voiceCoach.speak("冷身完成，记得拉伸小腿和大腿前侧，本次训练辛苦了！")
                    _state.value = updated.copy(stage = RunnerStage.FINISHED, isRunning = false)
                    stopTicker()
                    onForegroundStop()
                    return
                }
            }
            else -> Unit
        }

        _state.value = updated
        onForegroundTick(updated)
    }

    private fun buildStartCue(session: WorkoutSession): String {
        return when (session.type) {
            WorkoutType.INTERVAL -> {
                val minT = formatSecondsToChinese(session.targetRepMinSeconds ?: 108)
                val maxT = formatSecondsToChinese(session.targetRepMaxSeconds ?: 112)
                "开始第1组${session.intervalDistanceMeters ?: 400}米，目标${minT}到${maxT}，第一组切忌超速！"
            }
            WorkoutType.AEROBIC -> "开始有氧耐力慢跑，GPS已启动，每公里自动播报配速。"
            WorkoutType.TIME_TRIAL -> "1000米全速测验开始！每过400米点击计圈，祝你跑出好成绩！"
        }
    }
}

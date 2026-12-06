package com.pacesprint.run.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pacesprint.run.data.AiPlanParser
import com.pacesprint.run.data.AppUpdater
import com.pacesprint.run.data.CloudSyncClient
import com.pacesprint.run.data.CloudSyncResult
import com.pacesprint.run.data.ParseResult
import com.pacesprint.run.data.PlanRepository
import com.pacesprint.run.data.ReleaseInfo
import com.pacesprint.run.data.UpdateCheckResult
import com.pacesprint.run.engine.ActiveWorkoutUiState
import com.pacesprint.run.engine.CadenceMetronome
import com.pacesprint.run.engine.GpsTracker
import com.pacesprint.run.engine.GpsUiState
import com.pacesprint.run.engine.RunnerStage
import com.pacesprint.run.engine.VoiceCoach
import com.pacesprint.run.engine.WorkoutForegroundService
import com.pacesprint.run.engine.WorkoutTimerEngine
import com.pacesprint.run.model.AppPersistedState
import com.pacesprint.run.model.TrainingPlan
import com.pacesprint.run.model.WorkoutLog
import com.pacesprint.run.model.WorkoutSession
import com.pacesprint.run.model.formatSecondsToMinSec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CloudSyncUiState(
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class AppUpdateUiState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val availableRelease: ReleaseInfo? = null,
    val showDialog: Boolean = false,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PlanRepository(application)
    private val voiceCoach = VoiceCoach(application)
    private val metronome = CadenceMetronome()
    private val gpsTracker = GpsTracker(application)

    val appState: StateFlow<AppPersistedState> = repository.stateFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppPersistedState()
        )

    val gpsState: StateFlow<GpsUiState> = gpsTracker.state

    private val _cloudSyncUiState = MutableStateFlow(CloudSyncUiState())
    val cloudSyncUiState: StateFlow<CloudSyncUiState> = _cloudSyncUiState.asStateFlow()

    private val _appUpdateUiState = MutableStateFlow(AppUpdateUiState())
    val appUpdateUiState: StateFlow<AppUpdateUiState> = _appUpdateUiState.asStateFlow()

    private val timerEngine = WorkoutTimerEngine(
        scope = viewModelScope,
        voiceCoach = voiceCoach,
        onForegroundStart = { title, content ->
            WorkoutForegroundService.start(application, title, content)
        },
        onForegroundTick = { ws ->
            val session = ws.session ?: return@WorkoutTimerEngine
            val gps = gpsTracker.state.value
            val stageLabel = when (ws.stage) {
                RunnerStage.WARMUP -> "热身中"
                RunnerStage.ACTIVE_RUN -> if (ws.totalSets > 1) "第${ws.currentSet}/${ws.totalSets}组" else "跑步中"
                RunnerStage.INTERVAL_REST -> "组间休息"
                RunnerStage.COOLDOWN -> "冷身放松"
                else -> "训练中"
            }
            val pauseTag = if (ws.isRunning) "" else "（已暂停）"
            val distText = "%.2f km".format(gps.totalDistanceMeters / 1000.0)
            val paceText = gps.currentPaceSecondsPerKm?.let { " · 配速 ${formatSecondsToMinSec(it)}/km" } ?: ""
            val content = "$stageLabel$pauseTag · 用时 ${formatSecondsToMinSec(ws.totalElapsedSeconds)} · $distText$paceText"
            WorkoutForegroundService.updateNotification(application, session.title, content)
        },
        onForegroundStop = {
            WorkoutForegroundService.stop(application)
            metronome.stop()
            gpsTracker.stop()
        },
        onStageDistanceReset = {
            gpsTracker.resetStageDistance()
        }
    )

    val workoutState: StateFlow<ActiveWorkoutUiState> = timerEngine.state

    private val _previewImportResult = MutableStateFlow<ParseResult?>(null)
    val previewImportResult: StateFlow<ParseResult?> = _previewImportResult.asStateFlow()

    init {
        viewModelScope.launch {
            appState.collect { st ->
                voiceCoach.enabled = st.voiceEnabled
            }
        }
        // 启动时静默同步训练计划 + 检查 App 新版本
        viewModelScope.launch {
            val initial = repository.stateFlow.first()
            if (initial.autoSyncOnLaunch && initial.cloudSyncUrl.isNotBlank()) {
                syncFromCloud(initial.cloudSyncUrl, silent = true)
            }
            if (initial.updateRepoSlug.isNotBlank()) {
                checkAppUpdate(initial.updateRepoSlug, silent = true)
            }
        }
    }

    fun onLocationPermissionResult() {
        gpsTracker.refreshPermission()
    }

    fun getActivePlan(state: AppPersistedState = appState.value): TrainingPlan? {
        return state.plans.firstOrNull { it.id == state.activePlanId } ?: state.plans.firstOrNull()
    }

    fun selectPhase(index: Int) {
        updateState { it.copy(selectedPhaseIndex = index.coerceAtLeast(0)) }
    }

    fun selectActivePlan(planId: String) {
        updateState { it.copy(activePlanId = planId, selectedPhaseIndex = 0) }
    }

    fun deletePlan(planId: String) {
        updateState { cur ->
            if (cur.plans.size <= 1) return@updateState cur
            val remaining = cur.plans.filterNot { it.id == planId }
            val nextActive = if (cur.activePlanId == planId) remaining.first().id else cur.activePlanId
            cur.copy(plans = remaining, activePlanId = nextActive, selectedPhaseIndex = 0)
        }
    }

    fun updateCloudSyncConfig(url: String, autoSync: Boolean) {
        updateState { it.copy(cloudSyncUrl = url.trim(), autoSyncOnLaunch = autoSync) }
    }

    fun updateRepoSlug(slug: String) {
        updateState { it.copy(updateRepoSlug = slug.trim()) }
    }

    fun checkAppUpdate(
        repoOverride: String? = null,
        silent: Boolean = false,
        onMessage: ((String) -> Unit)? = null
    ) {
        val slug = (repoOverride ?: appState.value.updateRepoSlug).trim()
        if (slug.isBlank()) return

        viewModelScope.launch {
            _appUpdateUiState.value = _appUpdateUiState.value.copy(
                isChecking = true,
                statusMessage = if (silent) null else "正在检查 GitHub 最新版本..."
            )
            when (val res = AppUpdater.checkLatestRelease(slug)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _appUpdateUiState.value = AppUpdateUiState(
                        isChecking = false,
                        availableRelease = res.release,
                        showDialog = true,
                        statusMessage = "发现新版本 v${res.release.versionName}"
                    )
                    if (!silent) onMessage?.invoke("发现新版本 v${res.release.versionName}")
                }
                is UpdateCheckResult.UpToDate -> {
                    val msg = "当前已是最新版本（v${res.currentVersion}）"
                    _appUpdateUiState.value = AppUpdateUiState(
                        isChecking = false,
                        statusMessage = if (silent) null else msg
                    )
                    if (!silent) onMessage?.invoke(msg)
                }
                is UpdateCheckResult.Error -> {
                    _appUpdateUiState.value = AppUpdateUiState(
                        isChecking = false,
                        statusMessage = if (silent) null else res.message
                    )
                    if (!silent) onMessage?.invoke(res.message)
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _appUpdateUiState.value = _appUpdateUiState.value.copy(showDialog = false)
    }

    fun downloadAndInstallUpdate(onMessage: (String) -> Unit) {
        val release = _appUpdateUiState.value.availableRelease ?: return
        viewModelScope.launch {
            _appUpdateUiState.value = _appUpdateUiState.value.copy(
                isDownloading = true,
                downloadProgress = 0f,
                statusMessage = "正在下载 v${release.versionName}..."
            )
            val result = AppUpdater.downloadApk(getApplication(), release.apkDownloadUrl) { progress ->
                _appUpdateUiState.value = _appUpdateUiState.value.copy(downloadProgress = progress)
            }
            result.onSuccess { file ->
                _appUpdateUiState.value = _appUpdateUiState.value.copy(
                    isDownloading = false,
                    showDialog = false,
                    statusMessage = "下载完成，正在调起安装"
                )
                val started = AppUpdater.launchApkInstall(getApplication(), file)
                if (!started) {
                    onMessage("请先在系统设置中允许「安装未知应用」，然后再次点击更新")
                }
            }.onFailure { ex ->
                val msg = "下载失败：${ex.localizedMessage ?: "请检查网络"}"
                _appUpdateUiState.value = _appUpdateUiState.value.copy(
                    isDownloading = false,
                    statusMessage = msg
                )
                onMessage(msg)
            }
        }
    }

    fun syncFromCloud(
        urlOverride: String? = null,
        silent: Boolean = false,
        onFinishedMessage: ((String) -> Unit)? = null
    ) {
        val targetUrl = (urlOverride ?: appState.value.cloudSyncUrl).trim()
        if (targetUrl.isBlank()) {
            val msg = "请先填写云端计划同步链接"
            _cloudSyncUiState.value = CloudSyncUiState(isSyncing = false, statusMessage = msg, isError = true)
            onFinishedMessage?.invoke(msg)
            return
        }

        viewModelScope.launch {
            _cloudSyncUiState.value = CloudSyncUiState(isSyncing = true, statusMessage = "正在从云端拉取最新训练计划...")
            when (val res = CloudSyncClient.fetchPlan(targetUrl)) {
                is CloudSyncResult.Success -> {
                    val syncedPlan = res.plan
                    repository.updateState { cur ->
                        val existingIdx = cur.plans.indexOfFirst {
                            it.id == syncedPlan.id || it.title == syncedPlan.title
                        }
                        val mergedPlans = if (existingIdx >= 0) {
                            cur.plans.toMutableList().apply { this[existingIdx] = syncedPlan }
                        } else {
                            listOf(syncedPlan) + cur.plans
                        }
                        val nextPhaseIdx = cur.selectedPhaseIndex.coerceIn(0, (syncedPlan.phases.size - 1).coerceAtLeast(0))
                        cur.copy(
                            plans = mergedPlans,
                            activePlanId = syncedPlan.id,
                            selectedPhaseIndex = nextPhaseIdx,
                            cloudSyncUrl = targetUrl,
                            lastSyncMillis = System.currentTimeMillis()
                        )
                    }
                    val msg = "云端同步成功：已更新「${syncedPlan.title}」"
                    _cloudSyncUiState.value = CloudSyncUiState(isSyncing = false, statusMessage = msg, isError = false)
                    if (!silent) onFinishedMessage?.invoke(msg)
                }
                is CloudSyncResult.Error -> {
                    _cloudSyncUiState.value = CloudSyncUiState(
                        isSyncing = false,
                        statusMessage = res.message,
                        isError = true
                    )
                    if (!silent) onFinishedMessage?.invoke(res.message)
                }
            }
        }
    }

    fun toggleVoice(enabled: Boolean) {
        voiceCoach.enabled = enabled
        updateState { it.copy(voiceEnabled = enabled) }
        if (enabled) voiceCoach.speak("语音配速播报已开启")
    }

    fun toggleMetronome(enabled: Boolean, bpm: Int = appState.value.metronomeBpm) {
        updateState { it.copy(metronomeEnabled = enabled, metronomeBpm = bpm) }
        if (enabled) {
            metronome.start(viewModelScope, bpm)
        } else {
            metronome.stop()
        }
    }

    fun updateMetronomeBpm(bpm: Int) {
        val safe = bpm.coerceIn(155, 200)
        updateState { it.copy(metronomeBpm = safe) }
        if (appState.value.metronomeEnabled) {
            metronome.start(viewModelScope, safe)
        }
    }

    fun toggleGpsAutoLap(enabled: Boolean) {
        timerEngine.toggleGpsAutoLap(enabled)
    }

    fun startWorkout(session: WorkoutSession, phaseName: String, skipWarmup: Boolean = false) {
        val plan = getActivePlan()
        gpsTracker.start { totalMeters, stageMeters, paceSecPerKm ->
            timerEngine.onGpsDistanceUpdated(totalMeters, stageMeters, paceSecPerKm)
        }
        timerEngine.startSession(
            session = session,
            phaseName = phaseName,
            passSeconds = plan?.passLineSeconds ?: 265,
            targetSeconds = plan?.targetTimeSeconds ?: 260,
            skipWarmup = skipWarmup
        )
        if (appState.value.metronomeEnabled) {
            updateState { it.copy(metronomeBpm = session.recommendedCadenceBpm) }
            metronome.start(viewModelScope, session.recommendedCadenceBpm)
        }
    }

    fun togglePauseWorkout() {
        timerEngine.togglePause()
        val running = workoutState.value.isRunning
        gpsTracker.setPaused(!running)
        if (running && appState.value.metronomeEnabled) {
            metronome.start(viewModelScope, appState.value.metronomeBpm)
        } else if (!running) {
            metronome.stop()
        }
    }
    fun toggleScreenLock() = timerEngine.toggleScreenLock()
    fun skipStage() = timerEngine.skipCurrentStage()
    fun recordLapOrFinish() = timerEngine.recordLapOrCompleteStage()
    fun finishWorkoutEarly() = timerEngine.finishWorkout()

    fun saveCompletedWorkoutLog(rpe: Int, note: String) {
        val ws = workoutState.value
        val session = ws.session ?: return
        val planId = getActivePlan()?.id ?: ""
        val gpsDistKm = "%.2f km".format(gpsState.value.totalDistanceMeters / 1000.0)
        val mergedNote = listOfNotNull(
            if (gpsState.value.totalDistanceMeters >= 50.0) "GPS 距离 $gpsDistKm" else null,
            note.trim().takeIf { it.isNotBlank() }
        ).joinToString(" · ")

        val log = WorkoutLog(
            planId = planId,
            phaseName = ws.phaseName,
            sessionTitle = session.title,
            type = session.type,
            totalDurationSeconds = ws.totalElapsedSeconds,
            splits = ws.splits,
            rpe = rpe,
            note = mergedNote
        )
        updateState { it.copy(logs = listOf(log) + it.logs) }
        timerEngine.reset()
        metronome.stop()
        gpsTracker.stop()
    }

    fun discardCompletedWorkout() {
        timerEngine.reset()
        metronome.stop()
        gpsTracker.stop()
    }

    fun previewAiPlanImport(rawText: String) {
        _previewImportResult.value = AiPlanParser.parse(rawText)
    }

    fun confirmImportPlan(plan: TrainingPlan) {
        updateState { cur ->
            cur.copy(
                plans = listOf(plan) + cur.plans,
                activePlanId = plan.id,
                selectedPhaseIndex = 0
            )
        }
        _previewImportResult.value = null
    }

    fun exportActivePlanJson(): String = repository.exportPlanJson(appState.value)

    private fun updateState(transform: (AppPersistedState) -> AppPersistedState) {
        viewModelScope.launch {
            repository.updateState(transform)
        }
    }

    override fun onCleared() {
        super.onCleared()
        metronome.stop()
        gpsTracker.stop()
        voiceCoach.release()
        WorkoutForegroundService.stop(getApplication())
    }
}

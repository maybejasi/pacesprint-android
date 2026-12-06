package com.pacesprint.run.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GpsUiState(
    val hasPermission: Boolean = false,
    val isTracking: Boolean = false,
    val hasFix: Boolean = false,
    val accuracyMeters: Float? = null,
    val totalDistanceMeters: Double = 0.0,
    val stageDistanceMeters: Double = 0.0,
    val currentPaceSecondsPerKm: Int? = null,
    val lastSpeedMps: Float = 0f,
    val statusText: String = "未开启定位"
)

private data class TimedPoint(val timeMs: Long, val distanceDeltaMeters: Double)

/**
 * 原生 GPS 追踪器（基于 Android LocationManager，不依赖谷歌框架，兼容国内所有安卓机型）。
 * 内置精度过滤、漂移去噪与 15 秒滑动窗口实时配速计算。
 */
class GpsTracker(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _state = MutableStateFlow(GpsUiState(hasPermission = checkPermission()))
    val state: StateFlow<GpsUiState> = _state.asStateFlow()

    private var lastValidLocation: Location? = null
    private val recentWindow = ArrayDeque<TimedPoint>()
    private var distanceUpdateCallback: ((totalMeters: Double, stageMeters: Double, paceSecPerKm: Int?) -> Unit)? = null
    @Volatile
    private var isPaused: Boolean = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocation(location)
        }

        @Deprecated("Deprecated in API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) {
            _state.value = _state.value.copy(statusText = "GPS 已开启，正在搜星...")
        }

        override fun onProviderDisabled(provider: String) {
            _state.value = _state.value.copy(hasFix = false, statusText = "请打开手机系统定位(GPS)开关")
        }
    }

    fun checkPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun refreshPermission() {
        val granted = checkPermission()
        _state.value = _state.value.copy(
            hasPermission = granted,
            statusText = if (granted) "定位权限已就绪" else "需授予定位权限以启用 GPS 配速"
        )
    }

    @SuppressLint("MissingPermission")
    fun start(onDistanceUpdate: (totalMeters: Double, stageMeters: Double, paceSecPerKm: Int?) -> Unit) {
        distanceUpdateCallback = onDistanceUpdate
        isPaused = false
        lastValidLocation = null
        recentWindow.clear()

        val granted = checkPermission()
        if (!granted) {
            _state.value = GpsUiState(
                hasPermission = false,
                isTracking = false,
                statusText = "未授予定位权限，仅计时模式运行"
            )
            return
        }

        val gpsEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        _state.value = GpsUiState(
            hasPermission = true,
            isTracking = true,
            hasFix = false,
            statusText = if (gpsEnabled) "正在室外搜星..." else "系统 GPS 未开启，请在下拉栏打开定位"
        )

        runCatching {
            if (gpsEnabled) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    1.0f,
                    listener,
                    Looper.getMainLooper()
                )
            }
        }
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        if (paused) {
            lastValidLocation = null
            recentWindow.clear()
        }
    }

    fun resetStageDistance() {
        _state.value = _state.value.copy(stageDistanceMeters = 0.0)
        recentWindow.clear()
    }

    fun stop() {
        runCatching { locationManager.removeUpdates(listener) }
        lastValidLocation = null
        recentWindow.clear()
        distanceUpdateCallback = null
        _state.value = _state.value.copy(isTracking = false)
    }

    private fun handleLocation(loc: Location) {
        if (isPaused) return
        // 仅采信纯卫星定位，彻底杜绝基站/Wi-Fi 定位导致的瞬移跳点
        if (loc.provider != null && loc.provider != LocationManager.GPS_PROVIDER) return

        val accuracy = loc.accuracy
        // 严格过滤弱信号与高楼多路径漂移点（阈值收紧至 18m）
        if (accuracy <= 0f || accuracy > 18f) {
            _state.value = _state.value.copy(
                accuracyMeters = accuracy,
                statusText = "GPS 信号较弱（精度 ±${accuracy.toInt()}m），建议移步空旷处"
            )
            return
        }

        val prev = lastValidLocation
        // 轻度指数坐标平滑，抑制楼宇/树荫下的锯齿虚高里程
        val smoothedLoc = if (prev != null) {
            Location(loc).apply {
                val alpha = 0.72
                latitude = prev.latitude * (1.0 - alpha) + loc.latitude * alpha
                longitude = prev.longitude * (1.0 - alpha) + loc.longitude * alpha
            }
        } else {
            loc
        }

        var addedMeters = 0.0
        if (prev != null) {
            val dtSec = ((smoothedLoc.time - prev.time).coerceAtLeast(1000L)) / 1000.0
            val dist = prev.distanceTo(smoothedLoc).toDouble()
            val speed = dist / dtSec
            val stationaryByDoppler = loc.hasSpeed() && loc.speed < 0.5f && dist < 4.0
            // 过滤静止微抖动 (<1.5m 或多普勒判定静止) 和瞬时飞点 (>10.5m/s 或单次跳点 >45m)
            if (!stationaryByDoppler && dist >= 1.5 && dist <= 45.0 && speed <= 10.5) {
                addedMeters = dist
                recentWindow.addLast(TimedPoint(smoothedLoc.time, dist))
                lastValidLocation = smoothedLoc
            } else if (dist > 45.0) {
                // 遇到极大异常跳点时丢弃，不更新参考点，避免下一秒二次拉偏
                return
            }
        } else {
            lastValidLocation = smoothedLoc
        }

        // 维持 18 秒滑动窗口计算平滑实时配速
        val cutoff = smoothedLoc.time - 18_000L
        while (recentWindow.isNotEmpty() && recentWindow.first().timeMs < cutoff) {
            recentWindow.removeFirst()
        }

        val windowDist = recentWindow.sumOf { it.distanceDeltaMeters }
        val windowDurationSec = if (recentWindow.size >= 2) {
            ((recentWindow.last().timeMs - recentWindow.first().timeMs) / 1000.0).coerceAtLeast(4.0)
        } else {
            0.0
        }

        val smoothedSpeedMps = when {
            windowDist >= 12.0 && windowDurationSec >= 4.0 -> (windowDist / windowDurationSec).toFloat()
            loc.hasSpeed() && loc.speed >= 0.8f -> loc.speed
            else -> 0f
        }

        val paceSecPerKm = if (smoothedSpeedMps >= 1.0f) {
            (1000f / smoothedSpeedMps).toInt().coerceIn(150, 900)
        } else {
            null
        }

        val nextTotal = _state.value.totalDistanceMeters + addedMeters
        val nextStage = _state.value.stageDistanceMeters + addedMeters

        _state.value = _state.value.copy(
            hasFix = true,
            accuracyMeters = accuracy,
            totalDistanceMeters = nextTotal,
            stageDistanceMeters = nextStage,
            currentPaceSecondsPerKm = paceSecPerKm,
            lastSpeedMps = smoothedSpeedMps,
            statusText = "纯 GPS 已锁定（精度 ±${accuracy.toInt()}m）"
        )

        if (addedMeters > 0.0) {
            distanceUpdateCallback?.invoke(nextTotal, nextStage, paceSecPerKm)
        }
    }
}

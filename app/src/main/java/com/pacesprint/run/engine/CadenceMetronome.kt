package com.pacesprint.run.engine

import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 轻量步频节拍器：帮助跑者保持 176–184 步/分钟的小步高频，避免硬跨大步震伤膝盖与小腿前侧。
 */
class CadenceMetronome {
    private var toneGenerator: ToneGenerator? = null
    private var job: Job? = null

    fun start(scope: CoroutineScope, bpm: Int) {
        stop()
        val safeBpm = bpm.coerceIn(150, 210)
        val intervalMs = (60_000L / safeBpm).coerceAtLeast(250L)
        toneGenerator = runCatching {
            ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        }.getOrNull()

        job = scope.launch {
            while (isActive) {
                runCatching {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 28)
                }
                delay(intervalMs)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}

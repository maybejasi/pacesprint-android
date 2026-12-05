package com.pacesprint.run.data

import com.pacesprint.run.model.TrainingPhase
import com.pacesprint.run.model.TrainingPlan
import com.pacesprint.run.model.WorkoutSession
import com.pacesprint.run.model.WorkoutType

object DefaultPlans {

    const val DEFAULT_PLAN_ID = "plan_1000m_500_to_420"

    fun createProvincialExam1000mPlan(): TrainingPlan {
        return TrainingPlan(
            id = DEFAULT_PLAN_ID,
            title = "5:00 → 4:20 省考 1000 米进阶计划",
            subtitle = "分阶段压速 6–8 周，稳进 4 分 20 秒以内（及格线 4 分 25 秒）",
            weeklyFrequency = "每周 3–4 练，隔天跑",
            targetTimeSeconds = 260,      // 4:20
            passLineSeconds = 265,        // 4:25
            currentBaselineSeconds = 300, // 5:00
            phases = listOf(
                TrainingPhase(
                    id = "phase_1_base",
                    name = "第 1–3 周（打底期）",
                    weekRange = "第 1–3 周",
                    goal = "适应比 5 分钟略快的节奏，消除 600 米后的“断电感”",
                    warningNote = "前 3 周别频繁全速测 1000 米，防止胫骨骨膜炎（小腿迎面骨疼），第 3 周末测一次即可。",
                    sessions = listOf(
                        WorkoutSession(
                            id = "p1_aerobic",
                            title = "有氧耐力慢跑（3–4 公里）",
                            type = WorkoutType.AEROBIC,
                            frequencyLabel = "每周 2 次",
                            description = "慢跑 3–4 公里，配速控制在 6:30–7:00，不求快，专注小步高频与呼吸节奏。",
                            distanceKmMin = 3.0f,
                            distanceKmMax = 4.0f,
                            paceMinSecondsPerKm = 390,
                            paceMaxSecondsPerKm = 420,
                            recommendedCadenceBpm = 176,
                            warmupSeconds = 300,
                            cooldownSeconds = 180
                        ),
                        WorkoutSession(
                            id = "p1_interval",
                            title = "间歇提速跑（400m × 4 组）",
                            type = WorkoutType.INTERVAL,
                            frequencyLabel = "每周 1 次",
                            description = "每组 1 分 48 秒–1 分 52 秒，组间慢走歇 3 分钟。第一组严格控速，切勿超速！",
                            intervalDistanceMeters = 400,
                            sets = 4,
                            targetRepMinSeconds = 108,
                            targetRepMaxSeconds = 112,
                            restSeconds = 180,
                            recommendedCadenceBpm = 180,
                            warmupSeconds = 300,
                            cooldownSeconds = 180
                        ),
                        WorkoutSession(
                            id = "p1_test",
                            title = "第 3 周末摸底测验（1000m）",
                            type = WorkoutType.TIME_TRIAL,
                            frequencyLabel = "第 3 周末仅测 1 次",
                            description = "打底期结束前测一次 1000 米验收进步，前 3 周其余时间不要频繁全速测。",
                            testDistanceMeters = 1000,
                            recommendedCadenceBpm = 182,
                            warmupSeconds = 420,
                            cooldownSeconds = 240
                        )
                    )
                ),
                TrainingPhase(
                    id = "phase_2_speed",
                    name = "第 4–6 周（提速期）",
                    weekRange = "第 4–6 周",
                    goal = "彻底踩进 4 分 25 秒的达标配速，提升抗乳酸能力",
                    warningNote = "间歇跑进入 1:40–1:44 区间，摆臂带动步频，避免后程步幅僵硬拉伤。",
                    sessions = listOf(
                        WorkoutSession(
                            id = "p2_aerobic",
                            title = "有氧耐力慢跑（4–5 公里）",
                            type = WorkoutType.AEROBIC,
                            frequencyLabel = "每周 2 次",
                            description = "慢跑 4–5 公里，配速 6:00–6:30，稳步扩大有氧底座。",
                            distanceKmMin = 4.0f,
                            distanceKmMax = 5.0f,
                            paceMinSecondsPerKm = 360,
                            paceMaxSecondsPerKm = 390,
                            recommendedCadenceBpm = 178,
                            warmupSeconds = 300,
                            cooldownSeconds = 180
                        ),
                        WorkoutSession(
                            id = "p2_interval",
                            title = "间歇提速跑（400m × 4 组）",
                            type = WorkoutType.INTERVAL,
                            frequencyLabel = "每周 1 次",
                            description = "每组 1 分 40 秒–1 分 44 秒，组间慢走歇 2.5–3 分钟（默认 2 分 45 秒）。",
                            intervalDistanceMeters = 400,
                            sets = 4,
                            targetRepMinSeconds = 100,
                            targetRepMaxSeconds = 104,
                            restSeconds = 165,
                            recommendedCadenceBpm = 182,
                            warmupSeconds = 300,
                            cooldownSeconds = 180
                        )
                    )
                ),
                TrainingPhase(
                    id = "phase_3_consolidate",
                    name = "第 7 周起（巩固期）",
                    weekRange = "第 7 周起",
                    goal = "把 1000 米稳在 4 分 15 秒–4 分 20 秒，留出容错空间",
                    warningNote = "赛前保持节奏与轻松感，测试间隔至少两周，保证充分恢复。",
                    sessions = listOf(
                        WorkoutSession(
                            id = "p3_aerobic",
                            title = "有氧耐力慢跑（5 公里）",
                            type = WorkoutType.AEROBIC,
                            frequencyLabel = "每周 1–2 次",
                            description = "轻松慢跑 5 公里，保持有氧耐力与心肺恢复能力。",
                            distanceKmMin = 5.0f,
                            distanceKmMax = 5.0f,
                            paceMinSecondsPerKm = 360,
                            paceMaxSecondsPerKm = 390,
                            recommendedCadenceBpm = 178,
                            warmupSeconds = 300,
                            cooldownSeconds = 180
                        ),
                        WorkoutSession(
                            id = "p3_interval",
                            title = "间歇提速跑（400m × 4 组）",
                            type = WorkoutType.INTERVAL,
                            frequencyLabel = "每周 1 次",
                            description = "每组压进 1 分 38 秒（1:34–1:38），组间慢走歇 2 分 30 秒，固化高速巡航感。",
                            intervalDistanceMeters = 400,
                            sets = 4,
                            targetRepMinSeconds = 94,
                            targetRepMaxSeconds = 98,
                            restSeconds = 150,
                            recommendedCadenceBpm = 184,
                            warmupSeconds = 360,
                            cooldownSeconds = 180
                        ),
                        WorkoutSession(
                            id = "p3_test",
                            title = "1000 米全速掐表测试",
                            type = WorkoutType.TIME_TRIAL,
                            frequencyLabel = "每两周 1 次",
                            description = "全速测试 1000 米，目标稳在 4 分 15 秒–4 分 20 秒（每圈 400m 约 1:42–1:44）。",
                            testDistanceMeters = 1000,
                            recommendedCadenceBpm = 184,
                            warmupSeconds = 480,
                            cooldownSeconds = 240
                        )
                    )
                )
            ),
            tips = listOf(
                "先练步频，别硬跨大步：加快摆臂、小步高频最省力，强行迈大步易震伤膝盖和小腿前侧。",
                "前 3 周别频繁测 1000 米：底子未厚时频繁全速测易引发胫骨骨膜炎，第 3 周末测一次即可。",
                "严格卡圈速，第一组千万别超速：开启语音播报，第一组压住节奏，否则后面掉速太厉害就白练了。"
            )
        )
    }
}

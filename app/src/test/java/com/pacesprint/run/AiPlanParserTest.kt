package com.pacesprint.run

import com.pacesprint.run.data.AiPlanParser
import com.pacesprint.run.data.ParseResult
import com.pacesprint.run.model.WorkoutType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPlanParserTest {

    @Test
    fun parseMarkdownTableFromUserPrompt() {
        val raw = """
            5 分钟 → 4 分 20 秒 进阶训练表（每周 3–4 练，隔天跑）
            | 阶段 | 有氧耐力跑（每周 2 次） | 间歇提速跑（每周 1 次） | 阶段目标 |
            |---|---|---|---|
            | 第 1–3 周（打底期） | 慢跑 3–4 公里（配速 6:30–7:00，不求快） | 400 米 × 4 组，每组 1 分 48 秒–1 分 52 秒（组间慢走歇 3 分钟） | 适应比 5 分钟略快的节奏 |
            | 第 4–6 周（提速期） | 慢跑 4–5 公里（配速 6:00–6:30） | 400 米 × 4 组，每组 1 分 40 秒–1 分 44 秒（组间慢走歇 2.5–3 分钟） | 彻底踩进 4 分 25 秒的达标配速 |
            | 第 7 周起（巩固期） | 慢跑 5 公里（每周 1–2 次） | 400 米 × 4 组，每组压进 1 分 38 秒；每两周掐表全速测一次 1000 米 | 把 1000 米稳在 4 分 15 秒–4 分 20 秒 |
            * 先练步频，别硬跨大步：加快摆臂、小步高频。
        """.trimIndent()

        val result = AiPlanParser.parse(raw)
        assertTrue(result is ParseResult.Success)
        val plan = (result as ParseResult.Success).plan
        assertEquals(3, plan.phases.size)

        val p1Interval = plan.phases[0].sessions.first { it.type == WorkoutType.INTERVAL }
        assertEquals(400, p1Interval.intervalDistanceMeters)
        assertEquals(4, p1Interval.sets)
        assertEquals(108, p1Interval.targetRepMinSeconds)
        assertEquals(112, p1Interval.targetRepMaxSeconds)
        assertEquals(180, p1Interval.restSeconds)

        val p3HasTest = plan.phases[2].sessions.any { it.type == WorkoutType.TIME_TRIAL }
        assertTrue(p3HasTest)
    }

    @Test
    fun parseFencedJsonFromAiReply() {
        val raw = """
            好的，这是为你定制的新计划：
            ```json
            {
              "title": "3000米耐力冲刺",
              "phases": [
                {
                  "name": "第 1-2 周",
                  "weekRange": "第 1-2 周",
                  "goal": "提升有氧能力",
                  "sessions": [
                    {
                      "title": "慢跑 5 公里",
                      "type": "AEROBIC",
                      "description": "配速 6:00",
                      "distanceKmMin": 5.0,
                      "distanceKmMax": 5.0
                    }
                  ]
                }
              ]
            }
            ```
        """.trimIndent()

        val result = AiPlanParser.parse(raw)
        assertTrue(result is ParseResult.Success)
        val plan = (result as ParseResult.Success).plan
        assertEquals("3000米耐力冲刺", plan.title)
        assertEquals(1, plan.phases.size)
    }
}

package com.pacesprint.run.data

import com.pacesprint.run.model.TrainingPhase
import com.pacesprint.run.model.TrainingPlan
import com.pacesprint.run.model.WorkoutSession
import com.pacesprint.run.model.WorkoutType
import kotlinx.serialization.json.Json

sealed class ParseResult {
    data class Success(val plan: TrainingPlan, val sourceFormat: String) : ParseResult()
    data class Failure(val reason: String) : ParseResult()
}

/**
 * 智能 AI 训练计划解析器：
 * 1) 优先提取标准 JSON（兼容 AI 回复里夹带说明文字和 ```json 代码块）
 * 2) 自动降级解析 AI 常见的中文 Markdown 表格训练计划与防伤要点
 */
object AiPlanParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    const val AI_PROMPT_TEMPLATE: String = """请帮我制定一份跑步训练计划，并严格按照以下 JSON 格式输出（只输出 ```json 代码块），方便我直接导入「配速冲刺」安卓 App：

```json
{
  "title": "训练计划名称（例如：4:20 → 3:55 1000米冲刺计划）",
  "subtitle": "一句话说明周期和目标",
  "weeklyFrequency": "每周 3-4 练，隔天跑",
  "targetTimeSeconds": 260,
  "passLineSeconds": 265,
  "currentBaselineSeconds": 300,
  "phases": [
    {
      "name": "第 1–3 周（打底期）",
      "weekRange": "第 1–3 周",
      "goal": "本阶段核心目标",
      "warningNote": "本阶段防伤提醒（可选）",
      "sessions": [
        {
          "title": "有氧耐力慢跑（3-4公里）",
          "type": "AEROBIC",
          "frequencyLabel": "每周 2 次",
          "description": "配速 6:30-7:00，保持小步高频",
          "distanceKmMin": 3.0,
          "distanceKmMax": 4.0,
          "paceMinSecondsPerKm": 390,
          "paceMaxSecondsPerKm": 420,
          "recommendedCadenceBpm": 176,
          "warmupSeconds": 300,
          "cooldownSeconds": 180
        },
        {
          "title": "间歇提速跑（400m × 4 组）",
          "type": "INTERVAL",
          "frequencyLabel": "每周 1 次",
          "description": "每组 1:48-1:52，组间慢走歇 3 分钟",
          "intervalDistanceMeters": 400,
          "sets": 4,
          "targetRepMinSeconds": 108,
          "targetRepMaxSeconds": 112,
          "restSeconds": 180,
          "recommendedCadenceBpm": 180,
          "warmupSeconds": 300,
          "cooldownSeconds": 180
        }
      ]
    }
  ],
  "tips": [
    "防伤与配速执行要点 1",
    "防伤与配速执行要点 2"
  ]
}
```
说明：type 仅支持 AEROBIC（有氧跑）、INTERVAL（间歇跑）、TIME_TRIAL（全速测验）；所有时间字段单位均为秒。"""

    fun parse(rawInput: String): ParseResult {
        val text = rawInput.trim()
        if (text.isBlank()) {
            return ParseResult.Failure("请输入或粘贴 AI 给出的训练计划（支持 JSON 或 Markdown 表格）。")
        }

        // 1. 尝试提取并解析 JSON
        extractJsonCandidate(text)?.let { candidate ->
            val decoded = runCatching { json.decodeFromString<TrainingPlan>(candidate) }
            if (decoded.isSuccess) {
                val plan = decoded.getOrThrow()
                if (plan.phases.isNotEmpty()) {
                    return ParseResult.Success(plan, "标准 JSON 格式")
                }
            }
        }

        // 2. 尝试解析 Markdown 表格（直接兼容中文 AI 对话内容）
        val mdPlan = parseMarkdownTablePlan(text)
        if (mdPlan != null && mdPlan.phases.isNotEmpty()) {
            return ParseResult.Success(mdPlan, "AI Markdown 表格智能解析")
        }

        return ParseResult.Failure(
            "未能识别出训练阶段。建议直接粘贴包含 Markdown 表格（| 阶段 | ... |）的 AI 回复，或点击上方「复制 AI 提示词」让 AI 输出标准 JSON。"
        )
    }

    private fun extractJsonCandidate(text: String): String? {
        val fenceRegex = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.IGNORE_CASE)
        fenceRegex.find(text)?.groupValues?.getOrNull(1)?.let { return it.trim() }

        val firstBrace = text.indexOf('{')
        val lastBrace = text.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return text.substring(firstBrace, lastBrace + 1).trim()
        }
        return null
    }

    private fun parseMarkdownTablePlan(text: String): TrainingPlan? {
        val lines = text.lines().map { it.trim() }
        val tableLines = lines.filter { it.startsWith("|") && it.endsWith("|") && it.count { c -> c == '|' } >= 3 }
        if (tableLines.size < 3) return null

        val headerCells = splitMdRow(tableLines.first())
        val dataRows = tableLines.drop(1).filterNot { row ->
            val cleaned = row.replace("|", "").replace("-", "").replace(":", "").trim()
            cleaned.isEmpty()
        }
        if (dataRows.isEmpty()) return null

        // 提取标题与要点
        val firstTableIndex = lines.indexOfFirst { it == tableLines.first() }
        val titleCandidate = lines.take(firstTableIndex)
            .lastOrNull { it.isNotBlank() && it.length in 4..45 }
            ?.removePrefix("#")
            ?.trim()
            ?: "AI 导入跑步训练计划"

        val freqMatch = Regex("(每周\\s*\\d+[–—\\-～~]?\\d*\\s*[练次][^）)\\n]*)").find(text)?.value
            ?: "每周 3–4 练"

        val tips = lines.filter {
            it.startsWith("*") || it.startsWith("-") || it.startsWith("•")
        }.map {
            it.removePrefix("*").removePrefix("-").removePrefix("•").replace("**", "").trim()
        }.filter { it.length >= 8 && !it.startsWith("|") }

        val phases = dataRows.mapIndexedNotNull { idx, row ->
            val cells = splitMdRow(row)
            if (cells.size < 2) return@mapIndexedNotNull null

            val phaseName = cells.getOrElse(0) { "阶段 ${idx + 1}" }
            val aerobicText = cells.getOrElse(1) { "" }
            val intervalText = cells.getOrElse(2) { "" }
            val goalText = cells.getOrElse(3) { "按计划完成本阶段配速与耐力训练" }

            val sessions = mutableListOf<WorkoutSession>()

            if (aerobicText.isNotBlank()) {
                val (distMin, distMax) = parseDistanceKm(aerobicText)
                val (paceMin, paceMax) = parsePaceRange(aerobicText)
                val freq = extractFrequency(aerobicText, headerCells.getOrNull(1)) ?: "每周 2 次"
                sessions += WorkoutSession(
                    title = "有氧耐力跑（${formatDistLabel(distMin, distMax)}）",
                    type = WorkoutType.AEROBIC,
                    frequencyLabel = freq,
                    description = aerobicText,
                    distanceKmMin = distMin,
                    distanceKmMax = distMax,
                    paceMinSecondsPerKm = paceMin,
                    paceMaxSecondsPerKm = paceMax,
                    recommendedCadenceBpm = 178
                )
            }

            if (intervalText.isNotBlank()) {
                val meters = Regex("(\\d{3,4})\\s*[米mM]").find(intervalText)?.groupValues?.get(1)?.toIntOrNull() ?: 400
                val sets = Regex("[×xX*]\\s*(\\d+)\\s*组?").find(intervalText)?.groupValues?.get(1)?.toIntOrNull() ?: 4
                val (repMin, repMax) = parseRepTimeRange(intervalText)
                val restSec = parseRestSeconds(intervalText)
                val freq = extractFrequency(intervalText, headerCells.getOrNull(2)) ?: "每周 1 次"

                sessions += WorkoutSession(
                    title = "间歇提速跑（${meters}m × ${sets} 组）",
                    type = WorkoutType.INTERVAL,
                    frequencyLabel = freq,
                    description = intervalText,
                    intervalDistanceMeters = meters,
                    sets = sets,
                    targetRepMinSeconds = repMin,
                    targetRepMaxSeconds = repMax,
                    restSeconds = restSec,
                    recommendedCadenceBpm = 180
                )

                // 如果间歇列里同时提到了 1000 米测验，自动拆出独立测验卡片
                if (intervalText.contains("1000") && (intervalText.contains("测") || intervalText.contains("掐表"))) {
                    sessions += WorkoutSession(
                        title = "1000 米全速掐表测试",
                        type = WorkoutType.TIME_TRIAL,
                        frequencyLabel = "每两周 1 次",
                        description = "全速测试 1000 米，检验阶段提速成果。",
                        testDistanceMeters = 1000,
                        recommendedCadenceBpm = 184
                    )
                }
            }

            if (sessions.isEmpty()) return@mapIndexedNotNull null

            TrainingPhase(
                name = phaseName,
                weekRange = phaseName.substringBefore("（").substringBefore("(").trim(),
                goal = goalText,
                sessions = sessions
            )
        }

        if (phases.isEmpty()) return null

        val targetSec = parseNamedTime(text, listOf("稳进", "稳在", "目标")) ?: 260
        val passSec = parseNamedTime(text, listOf("及格线", "达标")) ?: 265

        return TrainingPlan(
            title = titleCandidate,
            subtitle = "由 AI 训练文本自动解析导入（共 ${phases.size} 个阶段）",
            weeklyFrequency = freqMatch,
            targetTimeSeconds = targetSec,
            passLineSeconds = passSec,
            phases = phases,
            tips = tips
        )
    }

    private fun splitMdRow(row: String): List<String> {
        return row.trim().removePrefix("|").removeSuffix("|")
            .split("|")
            .map { it.replace("**", "").trim() }
    }

    private fun parseDistanceKm(text: String): Pair<Float, Float> {
        val range = Regex("(\\d+(?:\\.\\d+)?)\\s*[–—\\-～~]\\s*(\\d+(?:\\.\\d+)?)\\s*公里").find(text)
        if (range != null) {
            return range.groupValues[1].toFloat() to range.groupValues[2].toFloat()
        }
        val single = Regex("(\\d+(?:\\.\\d+)?)\\s*公里").find(text)
        if (single != null) {
            val v = single.groupValues[1].toFloat()
            return v to v
        }
        return 3.0f to 4.0f
    }

    private fun formatDistLabel(min: Float, max: Float): String {
        val a = if (min % 1f == 0f) min.toInt().toString() else min.toString()
        val b = if (max % 1f == 0f) max.toInt().toString() else max.toString()
        return if (a == b) "${a}公里" else "${a}–${b}公里"
    }

    private fun parsePaceRange(text: String): Pair<Int?, Int?> {
        val paceRegex = Regex("(\\d+):(\\d{2})\\s*[–—\\-～~]\\s*(\\d+):(\\d{2})")
        val match = paceRegex.find(text) ?: return null to null
        val p1 = match.groupValues[1].toInt() * 60 + match.groupValues[2].toInt()
        val p2 = match.groupValues[3].toInt() * 60 + match.groupValues[4].toInt()
        return minOf(p1, p2) to maxOf(p1, p2)
    }

    private fun parseRepTimeRange(text: String): Pair<Int, Int> {
        // 匹配 "1 分 48 秒–1 分 52 秒"
        val cnRange = Regex("(\\d+)\\s*分\\s*(\\d+)\\s*秒\\s*[–—\\-～~]\\s*(\\d+)\\s*分\\s*(\\d+)\\s*秒").find(text)
        if (cnRange != null) {
            val t1 = cnRange.groupValues[1].toInt() * 60 + cnRange.groupValues[2].toInt()
            val t2 = cnRange.groupValues[3].toInt() * 60 + cnRange.groupValues[4].toInt()
            return minOf(t1, t2) to maxOf(t1, t2)
        }
        // 匹配 "1:40-1:44"
        val colonRange = Regex("(\\d+):(\\d{2})\\s*[–—\\-～~]\\s*(\\d+):(\\d{2})").find(text)
        if (colonRange != null) {
            val t1 = colonRange.groupValues[1].toInt() * 60 + colonRange.groupValues[2].toInt()
            val t2 = colonRange.groupValues[3].toInt() * 60 + colonRange.groupValues[4].toInt()
            return minOf(t1, t2) to maxOf(t1, t2)
        }
        // 匹配 "压进 1 分 38 秒"
        val cnSingle = Regex("(\\d+)\\s*分\\s*(\\d+)\\s*秒").find(text)
        if (cnSingle != null) {
            val maxSec = cnSingle.groupValues[1].toInt() * 60 + cnSingle.groupValues[2].toInt()
            return (maxSec - 4).coerceAtLeast(60) to maxSec
        }
        return 100 to 105
    }

    private fun parseRestSeconds(text: String): Int {
        val range = Regex("(?:歇|休|休息)\\s*(\\d+(?:\\.\\d+)?)\\s*[–—\\-～~]\\s*(\\d+(?:\\.\\d+)?)\\s*分钟").find(text)
        if (range != null) {
            val avgMin = (range.groupValues[1].toFloat() + range.groupValues[2].toFloat()) / 2f
            return (avgMin * 60).toInt()
        }
        val singleMin = Regex("(?:歇|休|休息)\\s*(\\d+(?:\\.\\d+)?)\\s*分钟").find(text)
        if (singleMin != null) {
            return (singleMin.groupValues[1].toFloat() * 60).toInt()
        }
        val singleSec = Regex("(?:歇|休|休息)\\s*(\\d+)\\s*秒").find(text)
        if (singleSec != null) {
            return singleSec.groupValues[1].toInt()
        }
        return 180
    }

    private fun extractFrequency(cellText: String, headerText: String?): String? {
        val regex = Regex("每周\\s*\\d+[–—\\-～~]?\\d*\\s*次")
        return regex.find(cellText)?.value ?: headerText?.let { regex.find(it)?.value }
    }

    private fun parseNamedTime(text: String, keywords: List<String>): Int? {
        for (kw in keywords) {
            val regex = Regex("$kw[^\\n]{0,10}?(\\d+)\\s*分\\s*(\\d+)\\s*秒")
            val m = regex.find(text)
            if (m != null) {
                return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            }
        }
        return null
    }
}

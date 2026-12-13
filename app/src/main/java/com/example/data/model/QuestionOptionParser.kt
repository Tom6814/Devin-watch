package com.example.data.model

data class DevinOption(
    val key: String,
    val label: String,
    val replyPayload: String
)

data class DevinQuestionPrompt(
    val options: List<DevinOption>,
    val isApprovalGate: Boolean = false
)

object QuestionOptionParser {

    private val NUMBERED_REGEX = Regex("""^\s*\[?(\d{1,2})\]?\s*[.)、:：\-]\s*(.+)$""")
    private val LETTERED_REGEX = Regex("""^\s*(?:Option\s+|选项\s*|方案\s*)?([A-Ea-e])\s*[.)、:：\-]\s*(.+)$""")
    private val PLAN_CN_REGEX = Regex("""^\s*(?:方案|选项)\s*([一二三四五1-5A-Da-d])\s*[:：.\s]\s*(.+)$""")
    private val BULLET_REGEX = Regex("""^\s*[-*•]\s*(?:\[[ xX]?\]\s*)?(.+)$""")
    private val QUESTION_CUE_REGEX = Regex(
        """([?？]$|请选择|请确认|请回复|哪种|哪个|如何处理|是否|允许|继续|choose|select|which|option|options|prefer|would you like|should i|do you want|proceed|approve)""",
        RegexOption.IGNORE_CASE
    )
    private val BINARY_QUESTION_REGEX = Regex(
        """(是否|可以吗|要继续|允许我|确认吗|是否需要|should i|would you like me to|do you want me to|shall i|may i|ready to proceed|approve\b|confirm\b)""",
        RegexOption.IGNORE_CASE
    )
    private val STRUCTURED_ARRAY_REGEX = Regex(
        """"(?:options|choices|suggested_actions|actions)"\s*:\s*\[([^\]]*)\]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val QUOTED_STR_REGEX = Regex(""""((?:[^"\\]|\\.)+)"""")
    private val OBJ_FIELD_REGEX = Regex(""""(?:label|title|text|value)"\s*:\s*"((?:[^"\\]|\\.)+)"""")

    fun extract(session: DevinSession): DevinQuestionPrompt? {
        if (session.status == SessionStatus.STOPPED ||
            session.status == SessionStatus.FINISHED
        ) {
            return null
        }

        val structuredOptions = extractFromStructuredOutput(session.structuredOutput)
        if (structuredOptions.isNotEmpty()) {
            return DevinQuestionPrompt(
                options = structuredOptions.take(6),
                isApprovalGate = session.isAwaitingApproval
            )
        }

        val latestMessage = session.messages.lastOrNull()
        val latestDevin = latestMessage?.takeIf { !it.isFromUser }
            ?: if (session.status == SessionStatus.BLOCKED) {
                session.messages.lastOrNull { !it.isFromUser }
            } else {
                null
            }

        if (latestDevin != null) {
            val parsed = parseOptionsFromText(latestDevin.text)
            if (parsed.size >= 2) {
                return DevinQuestionPrompt(
                    options = parsed.take(6),
                    isApprovalGate = session.isAwaitingApproval
                )
            }
        }

        if (session.isAwaitingApproval) {
            return DevinQuestionPrompt(
                options = listOf(
                    DevinOption("✓", "批准执行", "批准执行，继续下一步"),
                    DevinOption("✕", "暂不批准", "暂不批准此操作，请先暂停并说明原因"),
                    DevinOption("?", "说明影响", "请先说明这一步的具体修改和潜在风险")
                ),
                isApprovalGate = true
            )
        }

        if (session.status == SessionStatus.BLOCKED && latestDevin != null) {
            if (BINARY_QUESTION_REGEX.containsMatchIn(latestDevin.text) ||
                latestDevin.text.trimEnd().endsWith("?") ||
                latestDevin.text.trimEnd().endsWith("？")
            ) {
                return DevinQuestionPrompt(
                    options = listOf(
                        DevinOption("✓", "同意，按此继续", "同意，请按此方案继续执行"),
                        DevinOption("✕", "暂不，调整方案", "暂不按此方案执行，我调整一下需求：")
                    ),
                    isApprovalGate = false
                )
            }
        }

        return null
    }

    fun parseOptionsFromText(text: String): List<DevinOption> {
        val lines = text.lines()

        // 1. Prefer explicit numbered or lettered option groups
        val numbered = collectBestContiguousOptions(lines, NUMBERED_REGEX) { match ->
            val key = match.groupValues[1]
            val label = cleanMarkdown(match.groupValues[2])
            if (isLikelyOptionLabel(label)) {
                DevinOption(key = key, label = label, replyPayload = "$key. $label")
            } else null
        }
        if (numbered.size >= 2) return numbered

        val planCn = collectBestContiguousOptions(lines, PLAN_CN_REGEX) { match ->
            val key = match.groupValues[1].uppercase()
            val label = cleanMarkdown(match.groupValues[2])
            if (isLikelyOptionLabel(label)) {
                DevinOption(key = key, label = label, replyPayload = "选方案 $key：$label")
            } else null
        }
        if (planCn.size >= 2) return planCn

        val lettered = collectBestContiguousOptions(lines, LETTERED_REGEX) { match ->
            val key = match.groupValues[1].uppercase()
            val label = cleanMarkdown(match.groupValues[2])
            if (isLikelyOptionLabel(label)) {
                DevinOption(key = key, label = label, replyPayload = "$key) $label")
            } else null
        }
        if (lettered.size >= 2) return lettered

        // 2. Bulleted choices only if preceded by a question/choice cue
        val bullets = collectCuedBullets(lines)
        if (bullets.size >= 2) return bullets

        return emptyList()
    }

    private fun collectBestContiguousOptions(
        lines: List<String>,
        regex: Regex,
        mapper: (MatchResult) -> DevinOption?
    ): List<DevinOption> {
        val groups = mutableListOf<List<DevinOption>>()
        var current = mutableListOf<DevinOption>()
        var blankGap = 0
        var inCodeFence = false

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                if (current.isNotEmpty()) {
                    groups.add(current)
                    current = mutableListOf()
                }
                continue
            }
            if (inCodeFence) continue

            if (trimmed.isEmpty()) {
                blankGap++
                if (blankGap > 1 && current.isNotEmpty()) {
                    groups.add(current)
                    current = mutableListOf()
                }
                continue
            }

            val match = regex.matchEntire(rawLine)
            val option = match?.let(mapper)
            if (option != null) {
                blankGap = 0
                current.add(option)
            } else {
                if (current.isNotEmpty()) {
                    groups.add(current)
                    current = mutableListOf()
                }
                blankGap = 0
            }
        }
        if (current.isNotEmpty()) {
            groups.add(current)
        }
        return groups.lastOrNull { it.size in 2..6 }
            ?: groups.maxByOrNull { it.size }?.take(6)
            ?: emptyList()
    }

    private fun collectCuedBullets(lines: List<String>): List<DevinOption> {
        var sawCue = false
        var current = mutableListOf<DevinOption>()
        var inCodeFence = false
        val groups = mutableListOf<List<DevinOption>>()

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                continue
            }
            if (inCodeFence) continue

            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null && (sawCue || current.isNotEmpty())) {
                val label = cleanMarkdown(bulletMatch.groupValues[1])
                if (isLikelyOptionLabel(label)) {
                    val idx = (current.size + 1).toString()
                    current.add(DevinOption(key = idx, label = label, replyPayload = label))
                }
            } else {
                if (current.isNotEmpty()) {
                    groups.add(current)
                    current = mutableListOf()
                }
                if (trimmed.isNotEmpty()) {
                    sawCue = QUESTION_CUE_REGEX.containsMatchIn(trimmed)
                }
            }
        }
        if (current.isNotEmpty()) {
            groups.add(current)
        }
        return groups.lastOrNull { it.size in 2..6 } ?: emptyList()
    }

    private fun extractFromStructuredOutput(rawJson: String?): List<DevinOption> {
        val trimmed = rawJson?.trim().orEmpty()
        if (!trimmed.startsWith("{")) return emptyList()
        val arrayMatch = STRUCTURED_ARRAY_REGEX.find(trimmed) ?: return emptyList()
        val arrayInner = arrayMatch.groupValues[1].trim()
        if (arrayInner.isEmpty()) return emptyList()

        val labels = if (arrayInner.contains("{")) {
            OBJ_FIELD_REGEX.findAll(arrayInner).map { it.groupValues[1].trim() }.toList()
        } else {
            QUOTED_STR_REGEX.findAll(arrayInner).map { it.groupValues[1].trim() }.toList()
        }

        return labels
            .filter { it.isNotBlank() }
            .distinct()
            .mapIndexed { idx, label ->
                DevinOption(
                    key = (idx + 1).toString(),
                    label = label,
                    replyPayload = label
                )
            }
    }

    private fun cleanMarkdown(raw: String): String {
        return raw.trim()
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
    }

    private fun isLikelyOptionLabel(label: String): Boolean {
        if (label.length < 2 || label.length > 140) return false
        if (label.startsWith("http://") || label.startsWith("https://")) return false
        return true
    }
}

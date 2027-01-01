package com.millerfamily.bible.model

/** A personal reading plan made from a study, shared as a file. */
object PlanShare {
    const val FORMAT = "miller-family-bible-plan"

    data class Day(val label: String, val passages: List<String>)
    data class Pack(val name: String, val creator: String, val days: List<Day>)

    fun toJson(pack: Pack): String {
        val days = pack.days.joinToString(",\n") { day ->
            val passages = day.passages.joinToString(", ") { quote(it) }
            """    {"label":${quote(day.label)},"passages":[$passages]}"""
        }
        return "{\n  \"format\": \"$FORMAT\",\n  \"version\": 1,\n  \"name\": ${quote(pack.name)},\n  \"creator\": ${quote(pack.creator)},\n  \"days\": [\n$days\n  ]\n}\n"
    }

    fun parse(text: String): Pack? {
        val trimmed = text.trim().removePrefix("\uFEFF")
        if (!trimmed.contains("\"$FORMAT\"")) return null
        val name = field(trimmed, "name").ifBlank { "Shared plan" }
        val creator = field(trimmed, "creator")
        val days = mutableListOf<Day>()
        val marker = "\"days\""
        val start = trimmed.indexOf(marker)
        if (start < 0) return Pack(name, creator, emptyList())
        var i = trimmed.indexOf('[', start)
        if (i < 0) return Pack(name, creator, emptyList())
        while (true) {
            val open = trimmed.indexOf('{', i)
            if (open < 0) break
            val close = trimmed.indexOf('}', open)
            if (close < 0) break
            val obj = trimmed.substring(open, close + 1)
            val label = field(obj, "label").ifBlank { "Day ${days.size + 1}" }
            val passages = Regex("\"passages\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
                .find(obj)?.groupValues?.get(1)
                ?.let { body -> Regex("\"((?:\\\\.|[^\"\\\\])*)\"").findAll(body).map { unescape(it.groupValues[1]) }.toList() }
                .orEmpty()
            days += Day(label, passages)
            i = close + 1
        }
        return Pack(name, creator, days)
    }

    private fun field(text: String, key: String): String {
        val match = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(text) ?: return ""
        return unescape(match.groupValues[1])
    }

    private fun quote(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                else -> append(ch)
            }
        }
        append('"')
    }

    private fun unescape(value: String): String = value
        .replace("\\n", "\n")
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
}

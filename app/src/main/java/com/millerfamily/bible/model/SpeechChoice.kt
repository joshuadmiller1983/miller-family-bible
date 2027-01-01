package com.millerfamily.bible.model

/** Pure choices for speech engines and voices, so tests can cover them without a phone. */
object SpeechChoice {
    const val GOOGLE = "com.google.android.tts"
    const val SAMSUNG = "com.samsung.SMT"

    data class VoiceOption(
        val name: String,
        val language: String,
        val offline: Boolean,
        val gender: String,
    )

    fun engineOrder(installed: List<String>): List<String> {
        val google = installed.filter { it == GOOGLE }
        val rest = installed.filter { it != GOOGLE }
        return google + rest
    }

    fun genderOf(name: String): String {
        val lower = name.lowercase()
        return when {
            "female" in lower -> "female"
            "male" in lower -> "male"
            else -> ""
        }
    }

    fun pickVoice(voices: List<VoiceOption>, language: String, preference: String): VoiceOption? {
        val wantedLanguage = if (language == "he" || language == "iw") setOf("he", "iw") else setOf(language.lowercase())
        val matching = voices.filter { it.offline && it.language.lowercase() in wantedLanguage }
        if (matching.isEmpty()) return null
        if (preference.isNotBlank() && preference != "male" && preference != "female") {
            matching.firstOrNull { it.name == preference }?.let { return it }
        }
        val wanted = if (preference == "female") "female" else "male"
        return matching.firstOrNull { it.gender == wanted } ?: matching.first()
    }

    fun languageCode(original: Boolean, testament: String): String = when {
        !original -> "en"
        testament == "OT" -> "he"
        else -> "el"
    }

    fun languageName(code: String): String = when (code) {
        "he" -> "Hebrew"
        "el" -> "Greek"
        else -> "English"
    }
}

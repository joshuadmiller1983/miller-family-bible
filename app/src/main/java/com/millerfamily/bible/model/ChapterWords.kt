package com.millerfamily.bible.model

/** Spoken chapter and verse labels for the user edition lists. */
object ChapterWords {
    fun chapter(number: Int): String = "Chapter ${words(number)}"

    fun verse(number: Int): String = "Verse ${words(number)}"

    fun words(number: Int): String {
        require(number in 1..200) { "Number out of range" }
        val ones = listOf(
            "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
            "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen",
        )
        val tens = listOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")
        if (number < 20) return ones[number]
        if (number < 100) {
            val unit = number % 10
            return if (unit == 0) tens[number / 10] else "${tens[number / 10]} ${ones[unit]}"
        }
        val rest = number - 100
        return if (rest == 0) "One Hundred" else "One Hundred ${words(rest)}"
    }
}

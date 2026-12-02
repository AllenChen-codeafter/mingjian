package com.dsh.musicplayer

import java.util.Locale

/** Display-only normalization for an all-uppercase bilingual model. Never changes decoder input. */
internal object TranscriptionTextFormatter {
    private val whitespace = Regex("\\s+")
    private val asciiWord = Regex("[A-Za-z]+(?:['’][A-Za-z]+)?")
    private val acronyms = setOf(
        "BBC", "CNN", "NPR", "UK", "UN", "EU", "NATO",
        "FIFA", "NBA", "FBI", "CIA", "AI", "TV",
    )
    private val iContractions = setOf("I'M", "I'LL", "I'VE", "I'D")

    fun format(raw: String, atSentenceStart: Boolean = true): String {
        val text = raw.trim().replace(whitespace, " ")
        if (text.none { it in 'A'..'Z' } || text.any { it in 'a'..'z' }) return text

        val lower = text.lowercase(Locale.ROOT)
        val sentenceCased = buildString(lower.length) {
            var capitalize = atSentenceStart
            lower.forEachIndexed { index, char ->
                if (capitalize && char in 'a'..'z') {
                    append(char.uppercaseChar())
                    capitalize = false
                } else {
                    append(char)
                }
                if (char in ".!?" && (index == lower.lastIndex || lower[index + 1].isWhitespace())) {
                    capitalize = true
                }
            }
        }

        var previousWord = ""
        var previousEnd = 0
        var sentenceStart = atSentenceStart
        return asciiWord.replace(sentenceCased) { match ->
            val between = sentenceCased.substring(previousEnd, match.range.first)
            if (between.any { it in ".!?" }) sentenceStart = true
            val upper = match.value.uppercase(Locale.ROOT).replace('’', '\'')
            val replacement = when {
                upper == "I" || upper in acronyms -> upper
                upper in iContractions -> "I" + upper.substring(1).lowercase(Locale.ROOT)
                upper == "US" && (sentenceStart || previousWord == "THE" || previousWord == "FROM") -> "US"
                else -> match.value
            }
            previousWord = upper
            previousEnd = match.range.last + 1
            sentenceStart = false
            replacement
        }
    }

    fun isEnglish(text: String): Boolean =
        text.any { it in 'A'..'Z' || it in 'a'..'z' } && text.none(::isCjk)

    fun continuesBlock(lines: List<String>): Boolean =
        lines.lastOrNull()?.let { !isTerminated(it) } == true

    /** Endpoint output is a display block, not assumed to be a semantic sentence. */
    fun appendBlocks(existing: List<String>, addition: String): List<String> {
        if (addition.isBlank()) return existing
        val continuing = continuesBlock(existing)
        val fragments = splitSentences(addition, atSentenceStart = !continuing)
        val output = existing.toMutableList()
        fragments.forEach { fragment ->
            val previous = output.lastOrNull()
            if (previous != null && !isTerminated(previous) && previous.length + fragment.length <= 180) {
                val separator = if (previous.lastOrNull()?.let(::isCjk) == true ||
                    fragment.firstOrNull()?.let(::isCjk) == true
                ) "" else " "
                output[output.lastIndex] = previous.trimEnd() + separator + fragment.trimStart()
            } else if (fragment.isNotBlank()) {
                output += fragment
            }
        }
        return output.takeLast(8)
    }

    private fun splitSentences(raw: String, atSentenceStart: Boolean): List<String> {
        val text = capitalizeSentenceStarts(raw.trim().replace(whitespace, " "), atSentenceStart)
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var start = 0
        text.forEachIndexed { index, char ->
            val previous = text.getOrNull(index - 1)
            val next = text.getOrNull(index + 1)
            val decimal = char == '.' && previous?.isDigit() == true && next?.isDigit() == true
            val terminal = char in ".!?。！？" && !decimal
            if (terminal && (next == null || next.isWhitespace() || isCjk(next))) {
                result += text.substring(start, index + 1).trim()
                start = index + 1
            }
        }
        if (start < text.length) result += text.substring(start).trim()
        return result.filter { it.isNotEmpty() }
    }

    private fun capitalizeSentenceStarts(raw: String, atSentenceStart: Boolean): String = buildString(raw.length) {
        var capitalize = atSentenceStart
        raw.forEachIndexed { index, char ->
            if (capitalize && char in 'a'..'z') {
                append(char.uppercaseChar())
                capitalize = false
            } else {
                append(char)
                if (capitalize && char in 'A'..'Z') capitalize = false
            }
            val next = raw.getOrNull(index + 1)
            if (char in ".!?。！？" && (next == null || next.isWhitespace() || isCjk(next))) {
                capitalize = true
            }
        }
    }

    private fun isTerminated(text: String): Boolean =
        text.trimEnd().lastOrNull()?.let { it in ".!?。！？" } == true

    private fun isCjk(char: Char): Boolean = char in '\u3400'..'\u9fff'
}

package com.dsh.musicplayer

data class LyricLine(
    val startMs: Long,
    val text: String,
)

internal object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):([0-5]?\d)(?:[.,:](\d{1,3}))?\]""")
    private val offsetTag = Regex(
        """^\s*\[offset:\s*([+-]?\d+)\s*]\s*$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(raw: String): List<LyricLine> {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val offset = lines.firstNotNullOfOrNull { line ->
            offsetTag.matchEntire(line)?.groupValues?.get(1)?.toLongOrNull()
        } ?: 0L
        return lines.flatMap { line ->
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty()) return@flatMap emptyList()
            val text = line.substring(tags.last().range.last + 1).trim()
            if (text.isEmpty()) return@flatMap emptyList()
            tags.map { tag ->
                val minutes = tag.groupValues[1].toLong()
                val seconds = tag.groupValues[2].toLong()
                val fraction = tag.groupValues[3]
                val fractionMs = when (fraction.length) {
                    0 -> 0L
                    1 -> fraction.toLong() * 100L
                    2 -> fraction.toLong() * 10L
                    else -> fraction.toLong()
                }
                LyricLine(
                    startMs = (minutes * 60_000L + seconds * 1_000L + fractionMs + offset)
                        .coerceAtLeast(0L),
                    text = text,
                )
            }
        }.sortedBy { it.startMs }
    }

    fun indexAt(lines: List<LyricLine>, positionMs: Long): Int {
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val middle = (low + high).ushr(1)
            if (lines[middle].startMs <= positionMs) {
                result = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return result
    }
}

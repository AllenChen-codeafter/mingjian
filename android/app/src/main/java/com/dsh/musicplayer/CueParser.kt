package com.dsh.musicplayer

internal class CueParseException(message: String) : IllegalArgumentException(message)

internal data class ParsedCueTrack(
    val number: Int,
    val title: String,
    val performer: String,
    val startMs: Long,
)

internal fun compressedCueImageFormat(fileName: String): String? = when (
    fileName.substringAfterLast('.', "").lowercase()
) {
    "ape" -> "APE"
    "flac" -> "FLAC"
    else -> null
}

internal data class ParsedCue(
    val title: String,
    val artist: String,
    val audioFileName: String,
    val tracks: List<ParsedCueTrack>,
)

internal object CueParser {
    private val quotedFile = Regex("""^"([^"]+)"\s+(\S+)$""")
    private val plainFile = Regex("""^(.+?)\s+(\S+)$""")
    private val audioTrack = Regex("""^(\d{1,3})\s+AUDIO$""", RegexOption.IGNORE_CASE)
    private val index = Regex("""^(\d{2})\s+(\d+):(\d{2}):(\d{2})$""")

    fun parse(source: String): ParsedCue {
        var albumTitle = ""
        var albumPerformer = ""
        var currentFile: CueFile? = null
        var currentTrack: TrackBuilder? = null
        val files = linkedMapOf<String, CueFile>()
        val tracks = mutableListOf<ParsedCueTrack>()

        fun finishTrack() {
            val track = currentTrack ?: return
            val start = track.startMs
                ?: throw CueParseException("TRACK ${track.number} 缺少 INDEX 01")
            tracks += ParsedCueTrack(
                number = track.number,
                title = track.title,
                performer = track.performer,
                startMs = start,
            )
            currentTrack = null
        }

        source.removePrefix("\uFEFF").lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split(Regex("""\s+"""), limit = 2)
            val command = parts[0].uppercase()
            val value = parts.getOrElse(1) { "" }.trim()
            when (command) {
                "FILE" -> {
                    finishTrack()
                    val file = parseFile(value)
                    currentFile = file
                    files[file.name] = file
                }
                "TRACK" -> {
                    finishTrack()
                    val match = audioTrack.matchEntire(value)
                        ?: throw CueParseException("CUE 仅支持 AUDIO 音轨")
                    val file = currentFile
                        ?: throw CueParseException("TRACK 必须位于 FILE 之后")
                    currentTrack = TrackBuilder(
                        number = match.groupValues[1].toInt(),
                        fileName = file.name,
                    )
                }
                "TITLE" -> {
                    if (currentTrack == null) albumTitle = parseText(value)
                    else currentTrack?.title = parseText(value)
                }
                "PERFORMER" -> {
                    if (currentTrack == null) albumPerformer = parseText(value)
                    else currentTrack?.performer = parseText(value)
                }
                "INDEX" -> {
                    val match = index.matchEntire(value) ?: return@forEach
                    if (match.groupValues[1] != "01") return@forEach
                    val track = currentTrack ?: return@forEach
                    val minutes = match.groupValues[2].toLongOrNull() ?: return@forEach
                    val seconds = match.groupValues[3].toLongOrNull() ?: return@forEach
                    val frames = match.groupValues[4].toLongOrNull() ?: return@forEach
                    if (seconds !in 0..59 || frames !in 0..74 || minutes > 1_000_000) {
                        throw CueParseException("TRACK ${track.number} 的 INDEX 01 时间无效")
                    }
                    val totalFrames = (minutes * 60 + seconds) * 75 + frames
                    track.startMs = totalFrames * 1000 / 75
                }
            }
        }
        finishTrack()

        if (tracks.isEmpty()) throw CueParseException("CUE 中没有可播放的音轨")
        if (files.size != 1) throw CueParseException("仅支持一张 CUE 对应一个音频镜像")
        val file = files.values.single()
        if (!file.isSupportedImage) {
            throw CueParseException(
                "CUE 音频格式不受支持；需要未压缩 WAV，或与同名 WAV 配套的 APE、FLAC 镜像",
            )
        }
        if (tracks.any { it.number <= 0 }) throw CueParseException("CUE 音轨编号无效")
        if (tracks.map { it.number }.distinct().size != tracks.size) {
            throw CueParseException("CUE 音轨编号重复")
        }
        tracks.zipWithNext().forEach { (current, next) ->
            if (next.startMs <= current.startMs) {
                throw CueParseException("INDEX 01 必须按时间递增，且曲目长度不能为零")
            }
        }

        val artist = albumPerformer.ifBlank { "未知艺术家" }
        val normalizedTracks = tracks.map { track ->
            track.copy(
                title = track.title.ifBlank { "曲目 %02d".format(track.number) },
                performer = track.performer.ifBlank { artist },
            )
        }
        return ParsedCue(
            title = albumTitle.ifBlank { file.name.substringBeforeLast('.') },
            artist = artist,
            audioFileName = file.name,
            tracks = normalizedTracks,
        )
    }

    private fun parseFile(value: String): CueFile {
        val match = quotedFile.matchEntire(value) ?: plainFile.matchEntire(value)
            ?: throw CueParseException("无法解析 CUE 的 FILE 路径")
        val name = match.groupValues[1].trim()
            .replace('\\', '/')
            .substringAfterLast('/')
        if (name.isEmpty()) throw CueParseException("CUE 的 FILE 路径为空")
        return CueFile(
            name = name,
            isSupportedImage = match.groupValues[2].equals("WAVE", ignoreCase = true) ||
                CueFileMatcher.isCompressedImage(name),
        )
    }

    private fun parseText(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
            trimmed.substring(1, trimmed.lastIndex).trim()
        } else {
            trimmed
        }
    }

    private data class CueFile(val name: String, val isSupportedImage: Boolean)

    private data class TrackBuilder(
        val number: Int,
        val fileName: String,
        var title: String = "",
        var performer: String = "",
        var startMs: Long? = null,
    )
}

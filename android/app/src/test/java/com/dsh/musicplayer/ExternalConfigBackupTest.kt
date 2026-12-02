package com.dsh.musicplayer

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalConfigBackupTest {
    @Test
    fun `白名单只捕获配置且排除播放进度和备份自身状态`() {
        val snapshot = ExternalConfigBackupPolicy.capture(
            mapOf(
                "music_player_library" to mapOf(
                    "tracks" to "[{\"uri\":\"content://song\"}]",
                    "playlist_keys" to "[]",
                    "unknown" to "must-not-leave",
                ),
                "local_transcription" to mapOf("enabled" to true),
                "last_playback" to mapOf("position" to 123_456L, "source" to "RADIO"),
                "external_config_backup_state" to mapOf("auto_backup_enabled" to true),
                "playback_diagnostics" to mapOf("events" to "private"),
            ),
        )

        assertEquals(
            "[{\"uri\":\"content://song\"}]",
            snapshot.getValue("music_player_library").getValue("tracks").value,
        )
        assertEquals(true, snapshot.getValue("local_transcription").getValue("enabled").value)
        assertFalse("unknown" in snapshot.getValue("music_player_library"))
        assertFalse("last_playback" in snapshot)
        assertFalse("external_config_backup_state" in snapshot)
        assertFalse("playback_diagnostics" in snapshot)
    }

    @Test
    fun `动态 LRC key 只接受字符串且固定 key 类型不匹配会被过滤`() {
        val snapshot = ExternalConfigBackupPolicy.capture(
            mapOf(
                "synced_lyrics" to mapOf(
                    "local:song" to "[00:01]歌词",
                    "bad" to 123,
                ),
                "local_transcription" to mapOf("enabled" to "true"),
            ),
        )

        assertEquals(
            "[00:01]歌词",
            snapshot.getValue("synced_lyrics").getValue("local:song").value,
        )
        assertFalse("bad" in snapshot.getValue("synced_lyrics"))
        assertTrue(snapshot.getValue("local_transcription").isEmpty())
    }

    @Test
    fun `类型标签不会把字符串数字或小数强转成其他配置类型`() {
        assertNull(externalBackupValueOrNull(ExternalBackupValueType.BOOLEAN, "true"))
        assertNull(externalBackupValueOrNull(ExternalBackupValueType.LONG, 1.5))
        assertNull(externalBackupValueOrNull(ExternalBackupValueType.INT, Long.MAX_VALUE))
        assertNull(externalBackupValueOrNull(ExternalBackupValueType.STRING, 42))
        assertNull(
            externalBackupValueOrNull(
                ExternalBackupValueType.STRING_SET,
                setOf("valid", 1),
            ),
        )
        assertEquals(
            7L,
            externalBackupValueOrNull(ExternalBackupValueType.LONG, 7)?.value,
        )
        assertEquals(
            9,
            externalBackupValueOrNull(ExternalBackupValueType.INT, 9L)?.value,
        )
    }

    @Test
    fun `重装初始化产生的空容器和迁移默认值仍视为可恢复空配置`() {
        val emptyAfterInitialization = ExternalConfigBackupPolicy.capture(
            mapOf(
                "music_player_library" to mapOf(
                    "tracks" to "[]",
                    "playlist_keys" to "[]",
                    "stations" to "[]",
                    "cue_albums" to "[]",
                ),
                "music_player_album_customizations" to mapOf("albums" to "{}"),
                "music_player_artist_customizations" to mapOf("artists" to "{}"),
                "local_transcription" to mapOf("enabled" to false),
                "metadata_migrations" to mapOf("directory_album_tags_v3" to true),
            ),
        )

        assertTrue(shouldPreserveExternalBackupForRestore(true, emptyAfterInitialization))
        assertFalse(shouldPreserveExternalBackupForRestore(false, emptyAfterInitialization))
    }

    @Test
    fun `重装初始化产生的默认播放列表仍视为空配置`() {
        val defaultPlaylist = ExternalConfigBackupPolicy.capture(
            mapOf(
                "music_player_library" to mapOf(
                    "tracks" to "[]",
                    "playlist_keys" to "[]",
                    "playlists_v2" to
                        "[{\"id\":\"playlist-default\",\"name\":\"默认播放列表\",\"keys\":[]}]",
                    "active_playlist_id" to "playlist-default",
                ),
            ),
        )

        assertTrue(shouldPreserveExternalBackupForRestore(true, defaultPlaylist))
    }

    @Test
    fun `新建列表或已有歌曲时不再视为空配置`() {
        val customList = ExternalConfigBackupPolicy.capture(
            mapOf(
                "music_player_library" to mapOf(
                    "playlists_v2" to
                        "[{\"id\":\"playlist-abc\",\"name\":\"通勤\",\"keys\":[]}]",
                ),
            ),
        )
        val playlistWithSong = ExternalConfigBackupPolicy.capture(
            mapOf(
                "music_player_library" to mapOf(
                    "playlists_v2" to
                        "[{\"id\":\"playlist-default\",\"name\":\"默认播放列表\",\"keys\":[\"local:a\"]}]",
                ),
            ),
        )

        assertFalse(shouldPreserveExternalBackupForRestore(true, customList))
        assertFalse(shouldPreserveExternalBackupForRestore(true, playlistWithSong))
    }

    @Test
    fun `已有实际配置时允许正常自动备份`() {
        val nonEmpty = ExternalConfigBackupPolicy.capture(
            mapOf("music_player_library" to mapOf("stations" to "[{\"url\":\"https://radio\"}]")),
        )
        val withLyrics = ExternalConfigBackupPolicy.capture(
            mapOf("synced_lyrics" to mapOf("local:song" to "[00:01]歌词")),
        )

        assertFalse(shouldPreserveExternalBackupForRestore(true, nonEmpty))
        assertFalse(shouldPreserveExternalBackupForRestore(true, withLyrics))
    }

    @Test
    fun `重装 own flag 丢失时仅旧文件加空本地进入 awaiting`() {
        val emptyAfterReinstall = ExternalConfigBackupPolicy.capture(
            mapOf(
                "music_player_library" to mapOf("tracks" to "[]", "playlist_keys" to "[]"),
                "local_transcription" to mapOf("enabled" to false),
            ),
        )
        val actualLocalContent = ExternalConfigBackupPolicy.capture(
            mapOf("music_player_library" to mapOf("tracks" to "[{\"uri\":\"content://local\"}]")),
        )

        assertTrue(shouldPreserveExternalBackupForRestore(true, emptyAfterReinstall))
        assertFalse(shouldPreserveExternalBackupForRestore(true, actualLocalContent))
        assertFalse(shouldPreserveExternalBackupForRestore(false, emptyAfterReinstall))
    }

    @Test
    fun `自动备份缺省开启但用户明确关闭保持关闭`() {
        assertTrue(externalAutoBackupEnabled(null))
        assertTrue(externalAutoBackupEnabled(true))
        assertFalse(externalAutoBackupEnabled(false))
    }

    @Test
    fun `最终写入 guard 覆盖旧文件空配置与手动确认全矩阵`() {
        val empty = ExternalConfigBackupPolicy.capture(emptyMap())
        val nonEmpty = ExternalConfigBackupPolicy.capture(
            mapOf("music_player_library" to mapOf("tracks" to "[{\"uri\":\"content://song\"}]")),
        )

        for (backupExists in listOf(false, true)) {
            for ((isEmpty, snapshot) in listOf(true to empty, false to nonEmpty)) {
                for (manual in listOf(false, true)) {
                    for (confirmed in listOf(false, true)) {
                        val protected = backupExists && isEmpty
                        val expected = !protected || (manual && confirmed)
                        assertEquals(
                            "exists=$backupExists empty=$isEmpty manual=$manual confirmed=$confirmed",
                            expected,
                            canWriteExternalBackup(backupExists, snapshot, manual, confirmed),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `原子替换写入新内容且不留 tmp`() {
        val directory = Files.createTempDirectory("mingjian-backup-test").toFile()
        try {
            val target = File(directory, "library-backup.json")
            target.writeText("old")

            writeExternalBackupAtomically(target, "new-config".toByteArray())

            assertEquals("new-config", target.readText())
            assertFalse(File(directory, "library-backup.json.tmp").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `写入异常或超限不会替换旧备份`() {
        val directory = Files.createTempDirectory("mingjian-backup-test").toFile()
        try {
            val target = File(directory, "library-backup.json")
            target.writeText("old")
            File(directory, "library-backup.json.tmp").mkdirs()

            val writeFailure = runCatching {
                writeExternalBackupAtomically(target, "new".toByteArray())
            }
            assertTrue(writeFailure.isFailure)
            assertEquals("old", target.readText())

            val sizeFailure = runCatching {
                writeExternalBackupAtomically(target, "12345".toByteArray(), maxBytes = 4)
            }
            assertTrue(sizeFailure.isFailure)
            assertEquals("old", target.readText())
        } finally {
            directory.deleteRecursively()
        }
    }
}

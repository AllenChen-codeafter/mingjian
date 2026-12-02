package com.dsh.musicplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryImportPolicyTest {
    @Test
    fun `普通文件夹接受支持的音频`() {
        assertTrue(DirectoryImportPolicy.acceptsAudio("01.MP3", "audio/mpeg", isMatchedCueImage = false))
        assertTrue(DirectoryImportPolicy.acceptsAudio("02.flac", "", isMatchedCueImage = false))
        assertTrue(DirectoryImportPolicy.acceptsAudio("03.wav", "audio/wav", isMatchedCueImage = false))
    }

    @Test
    fun `CUE 文件夹不把 WAV 镜像重复导入`() {
        assertFalse(DirectoryImportPolicy.acceptsAudio("image.wav", "audio/wav", isMatchedCueImage = true))
        assertFalse(DirectoryImportPolicy.acceptsAudio("image.WAVE", "", isMatchedCueImage = true))
    }

    @Test
    fun `CUE 文件夹仍接受其他独立音频`() {
        assertTrue(DirectoryImportPolicy.acceptsAudio("bonus.mp3", "audio/mpeg", isMatchedCueImage = false))
    }

    @Test
    fun `排除封面 CUE 和 DSD 文件`() {
        assertFalse(DirectoryImportPolicy.acceptsAudio("cover.jpg", "image/jpeg", isMatchedCueImage = false))
        assertFalse(DirectoryImportPolicy.acceptsAudio("album.cue", "", isMatchedCueImage = false))
        assertFalse(DirectoryImportPolicy.acceptsAudio("track.dsf", "audio/dsf", isMatchedCueImage = false))
        assertFalse(DirectoryImportPolicy.acceptsAudio("track.dff", "", isMatchedCueImage = false))
    }
}

package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackSourcePolicyTest {
    @Test
    fun `相同CUE队列优先恢复已保存的专辑来源`() {
        assertEquals("CUE", resolve(matchesPlaylist = true, matchesCue = true, savedSource = "CUE"))
    }

    @Test
    fun `全部本地曲目相同队列优先恢复已保存的LOCAL来源`() {
        assertEquals("LOCAL", resolve(matchesPlaylist = true, matchesLocal = true, savedSource = "LOCAL"))
    }

    @Test
    fun `相同专辑队列仍可按已保存的PLAYLIST恢复`() {
        assertEquals("PLAYLIST", resolve(matchesPlaylist = true, matchesCue = true, savedSource = "PLAYLIST"))
    }

    @Test
    fun `已保存来源不再匹配时才回退到现有队列`() {
        assertEquals("PLAYLIST", resolve(matchesPlaylist = true, matchesCue = true, savedSource = "LOCAL"))
    }

    @Test
    fun `没有保存来源时保留旧版回退顺序`() {
        assertEquals("PLAYLIST", resolve(matchesPlaylist = true, matchesLocal = true, savedSource = null))
        assertEquals("RADIO", resolve(isRadio = true, savedSource = null))
    }

    @Test
    fun `没有可识别队列时返回空`() {
        assertNull(resolve(savedSource = "CUE"))
    }

    private fun resolve(
        matchesPlaylist: Boolean = false,
        matchesLocal: Boolean = false,
        matchesCue: Boolean = false,
        isRadio: Boolean = false,
        savedSource: String?,
    ) = resolvePlaybackSourceName(savedSource, matchesPlaylist, matchesLocal, matchesCue, isRadio)
}

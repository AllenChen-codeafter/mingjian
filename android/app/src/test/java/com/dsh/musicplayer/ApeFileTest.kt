package com.dsh.musicplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApeFileTest {
    @Test
    fun `识别 APE 扩展名且不误判其他音频`() {
        assertTrue(isApeFileName("album.ape"))
        assertTrue(isApeFileName("ALBUM.APE?token=1"))
        assertTrue(isApeFileName("CD.ape"))
        assertFalse(isApeFileName("album.wav"))
        assertFalse(isApeFileName("album.flac"))
        assertFalse(isApeFileName("ape"))
    }
}

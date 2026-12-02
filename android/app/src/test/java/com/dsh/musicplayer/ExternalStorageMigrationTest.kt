package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalStorageMigrationTest {
    @Test
    fun `primary 文档ID映射到共享存储路径`() {
        assertEquals(
            "/storage/emulated/0/Music/成龙精选/cover.jpg",
            absolutePathFromDocumentId(
                "primary:Music/成龙精选/cover.jpg",
                "/storage/emulated/0",
            ),
        )
    }

    @Test
    fun `home 文档ID映射到 Documents`() {
        assertEquals(
            "/storage/emulated/0/Documents/专辑/a.wav",
            absolutePathFromDocumentId("home:专辑/a.wav", "/storage/emulated/0"),
        )
    }

    @Test
    fun `非主存储卷不猜测`() {
        assertNull(absolutePathFromDocumentId("1234-ABCD:Music/a.wav", "/storage/emulated/0"))
        assertNull(absolutePathFromDocumentId("invalid", "/storage/emulated/0"))
    }

    @Test
    fun `华为Downloads provider的媒体ID可识别`() {
        assertEquals(215L, mediaStoreFileId("msf:215"))
        assertEquals(214L, mediaStoreFileId("msd:214"))
        assertNull(mediaStoreFileId("primary:Music/a.wav"))
        assertNull(mediaStoreFileId("msf:not-a-number"))
    }

    @Test
    fun `非标准提供方只要ID包含主存储路径也能恢复`() {
        assertEquals(
            "/storage/emulated/0/Music/阿杜/01.wav",
            absolutePathFromDocumentId(
                "root/storage/emulated/0/Music/阿杜/01.wav",
                "/storage/emulated/0",
            ),
        )
        assertEquals(
            "/storage/emulated/0/Music/a.wav",
            absolutePathFromDocumentId(
                "storage/emulated/0/Music/a.wav",
                "/storage/emulated/0",
            ),
        )
    }
}

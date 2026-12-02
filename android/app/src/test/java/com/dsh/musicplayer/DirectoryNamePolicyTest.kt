package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class DirectoryNamePolicyTest {
    @Test
    fun `优先使用含中文的显示名`() {
        assertEquals(
            "成龙精选",
            chooseDirectoryDisplayName("成龙精选", "primary:Music/282", "282"),
        )
    }

    @Test
    fun `显示名只有数字时改用文档ID解析出的中文目录名`() {
        assertEquals(
            "罗大佑",
            chooseDirectoryDisplayName("165", "罗大佑", "165"),
        )
    }

    @Test
    fun `都只有数字时不会丢名称`() {
        assertEquals("282", chooseDirectoryDisplayName("282", "282", "文件夹专辑"))
    }

    @Test
    fun `读取失败时使用回退值`() {
        assertEquals("文件夹专辑", chooseDirectoryDisplayName(null, null, "文件夹专辑"))
    }
}

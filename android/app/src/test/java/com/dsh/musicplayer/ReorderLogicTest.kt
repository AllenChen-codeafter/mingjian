package com.dsh.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class ReorderLogicTest {
    @Test
    fun `元素向前移动使用标准 remove 后 insert 语义`() {
        val original = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "A", "D"), original.moveElement(0, 2))
        assertEquals(listOf("A", "B", "C", "D"), original)
    }

    @Test
    fun `元素向后移动保持其他项目相对顺序`() {
        assertEquals(listOf("C", "A", "B", "D"), listOf("A", "B", "C", "D").moveElement(2, 0))
    }

    @Test
    fun `相同位置返回原列表且不产生副本`() {
        val original = listOf("A", "B")
        assertSame(original, original.moveElement(1, 1))
    }

    @Test
    fun `移动索引越界会被拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { listOf("A").moveElement(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { listOf("A").moveElement(0, 1) }
        assertThrows(IllegalArgumentException::class.java) {
            listOf("A").moveElementWithinGroup(0, 1) { _, _ -> true }
        }
    }

    @Test
    fun `专辑完整重排保留定制名和星标并写入连续顺序`() {
        val current = mapOf(
            "local:directory:one" to AlbumCustomization(title = "一", starred = true),
            "cue:cue-two" to AlbumCustomization(title = "二", starred = false),
        )
        val ids = listOf("local:directory:one", "cue:cue-two", "cue:cue-three")
        val ordered = listOf("cue:cue-three", "cue:cue-two", "local:directory:one")
        val result = withAlbumSortOrder(current, ids, ordered)!!
        assertEquals(AlbumCustomization(title = "一", starred = true, sortOrder = 2),
            result.getValue("local:directory:one"))
        assertEquals(AlbumCustomization(title = "二", starred = false, sortOrder = 1),
            result.getValue("cue:cue-two"))
        assertEquals(0, result.getValue("cue:cue-three").sortOrder)
    }

    @Test
    fun `专辑重复 ID 即使大小相同也拒绝`() {
        val ids = listOf("cue:one", "cue:two")
        assertNull(withAlbumSortOrder(emptyMap(), ids, listOf("cue:one", "cue:one")))
    }

    @Test
    fun `专辑缺失或额外 ID 都拒绝`() {
        val ids = listOf("cue:one", "cue:two")
        assertNull(withAlbumSortOrder(emptyMap(), ids, listOf("cue:one")))
        assertNull(withAlbumSortOrder(emptyMap(), ids, listOf("cue:one", "cue:two", "cue:extra")))
        assertNull(withAlbumSortOrder(emptyMap(), ids, listOf("cue:one", "cue:extra")))
    }

    @Test
    fun `旧定制缺少 sort_order 时保持 null`() {
        val old = AlbumCustomization(title = "旧名称", starred = true)
        assertNull(old.sortOrder)
        assertEquals(0, old.copy(sortOrder = 0).sortOrder)
        assertEquals("旧名称", old.copy(sortOrder = 0).title)
        assertEquals(true, old.copy(sortOrder = 0).starred)
    }

    @Test
    fun `连续拖拽始终基于最新工作顺序`() {
        val initial = listOf("A", "B", "C", "D")
        val afterFirstMove = initial.moveElement(0, 2)
        val afterSecondMove = afterFirstMove.moveElement(2, 3)
        assertEquals(listOf("B", "C", "A", "D"), afterFirstMove)
        assertEquals(listOf("B", "C", "D", "A"), afterSecondMove)
        assertEquals(listOf("A", "B", "C", "D"), initial)
    }

    @Test
    fun `第二个电台可以直接移到首位且其他顺序不变`() {
        assertEquals(
            listOf("radio:B", "radio:A", "radio:C"),
            listOf("radio:A", "radio:B", "radio:C").moveElement(1, 0),
        )
    }

    @Test
    fun `星标项目跨组目标会夹到星标组末尾`() {
        data class Row(val id: String, val starred: Boolean)
        val rows = listOf(Row("S1", true), Row("S2", true), Row("N1", false), Row("N2", false))
        val moved = rows.moveElementWithinGroup(0, 3) { left, right -> left.starred == right.starred }
        assertEquals(listOf("S2", "S1", "N1", "N2"), moved.map { it.id })
    }

    @Test
    fun `普通项目跨组目标会夹到普通组开头`() {
        data class Row(val id: String, val starred: Boolean)
        val rows = listOf(Row("S1", true), Row("S2", true), Row("N1", false), Row("N2", false))
        val moved = rows.moveElementWithinGroup(3, 0) { left, right -> left.starred == right.starred }
        assertEquals(listOf("S1", "S2", "N2", "N1"), moved.map { it.id })
    }

    @Test
    fun `同组内移动不额外限制目标`() {
        data class Row(val id: String, val starred: Boolean)
        val rows = listOf(Row("S1", true), Row("S2", true), Row("S3", true), Row("N1", false))
        val moved = rows.moveElementWithinGroup(0, 2) { left, right -> left.starred == right.starred }
        assertEquals(listOf("S2", "S3", "S1", "N1"), moved.map { it.id })
    }
}

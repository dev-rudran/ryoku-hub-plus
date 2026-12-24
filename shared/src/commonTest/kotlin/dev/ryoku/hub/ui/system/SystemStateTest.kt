package dev.ryoku.hub.ui

import kotlin.test.*

class SystemStateTest {
    private fun group(name: String, cpu: Float, memory: Long, vararg members: String) = SystemGroup(name, name, SystemKind.Apps,
        cpu, memory, members.size, "", members.mapIndexed { i, it -> SystemProcess(i + 10, 1, it, 0f, 0, "") })

    @Test fun rowsStayPutWhileHeld() {
        val before = listOf(group("a", 9f, 1), group("b", 5f, 2))
        val order = before.arranged(SystemSort.Cpu, null).map { it.key }
        val after = listOf(group("b", 80f, 2), group("new", 90f, 3), group("a", 1f, 1))
        assertEquals(listOf("a", "b", "new"), after.arranged(SystemSort.Cpu, order).map { it.key })
        assertEquals(listOf("new", "b", "a"), after.arranged(SystemSort.Memory, null).map { it.key })
    }

    @Test fun searchKeepsOnlyWhatWouldBeKilled() {
        val rows = listOf(group("Zen Browser", 1f, 1, "zen", "Web Content"), group("Files", 1f, 1, "nautilus"))
        assertEquals(2, rows.matching("zen").single().members.size)
        assertEquals(listOf("Web Content"), rows.matching("web").single().target().processes.map { rows[0].members[it.first - 10].name })
        assertTrue(rows.matching("nothing").isEmpty())
    }

    @Test fun readingsAreShort() {
        assertEquals("1.5 GB", size(3L shl 29))
        assertEquals("12 MB", size(12L shl 20))
        assertEquals("7.1%", share(7.06f))
        assertEquals("42%", share(42.7f))
        assertEquals("5h 0m", uptime(18025))
    }
}

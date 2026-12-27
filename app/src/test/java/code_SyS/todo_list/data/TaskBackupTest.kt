package code_SyS.todo_list.data

import code_SyS.todo_list.domain.Priority
import code_SyS.todo_list.domain.RepeatType
import code_SyS.todo_list.domain.Task
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TaskBackupTest {

    @Test
    fun `encode and decode keep all task fields`() {
        val task = Task(
            id = 0,
            title = "Купить цветы",
            description = "Пионы",
            date = LocalDate.of(2026, 12, 27),
            time = LocalTime.of(18, 30),
            isDone = false,
            priority = Priority.HIGH,
            sortOrder = 2f,
            repeatType = RepeatType.WEEKLY,
        )

        val decoded = TaskBackup.decode(TaskBackup.encode(listOf(task)))

        assertEquals(1, decoded.size)
        val restored = decoded.single()
        assertEquals(task.title, restored.title)
        assertEquals(task.description, restored.description)
        assertEquals(task.date, restored.date)
        assertEquals(task.time, restored.time)
        assertEquals(task.isDone, restored.isDone)
        assertEquals(task.priority, restored.priority)
        assertEquals(task.repeatType, restored.repeatType)
        assertEquals(task.sortOrder, restored.sortOrder, 0.0001f)
    }

    @Test
    fun `null time survives round-trip`() {
        val task = Task(
            id = 0,
            title = "Без времени",
            description = "",
            date = LocalDate.of(2026, 12, 28),
            time = null,
            isDone = true,
            priority = Priority.LOW,
            sortOrder = 0f,
        )

        val restored = TaskBackup.decode(TaskBackup.encode(listOf(task))).single()

        assertNull(restored.time)
    }

    @Test(expected = JSONException::class)
    fun `broken json is rejected`() {
        TaskBackup.decode("not a json")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `json without tasks array is rejected`() {
        TaskBackup.decode("""{"version":1}""")
    }
}

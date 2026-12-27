package code_SyS.todo_list

import code_SyS.todo_list.data.local.TaskEntity
import code_SyS.todo_list.domain.Priority
import code_SyS.todo_list.domain.RepeatType
import code_SyS.todo_list.domain.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TaskDomainTest {

    private val zone = ZoneId.systemDefault()

    @Test
    fun `fromEntity maps all fields correctly`() {
        val now = System.currentTimeMillis()
        val date = LocalDate.of(2026, 10, 7)
        val time = LocalTime.of(14, 30)
        val task = Task(
            id = 7L,
            title = "Test",
            description = "Description",
            date = date,
            time = time,
            isDone = true,
            priority = Priority.HIGH,
            sortOrder = 2.5f,
            repeatType = RepeatType.WEEKLY,
        )

        val entity = TaskEntity(
            id = task.id,
            title = task.title,
            description = task.description,
            dateMillis = Task.startOfDayMillis(task.date),
            timeMillis = task.time?.let { it.atDate(task.date).atZone(zone).toInstant().toEpochMilli() },
            isDone = task.isDone,
            priority = task.priority.ordinal,
            repeatType = task.repeatType.ordinal,
            sortOrder = task.sortOrder,
            createdAt = now,
            updatedAt = now,
        )

        val restored = Task.fromEntity(entity)

        assertEquals(task.id, restored.id)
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
    fun `matches finds text in title and description ignoring case`() {
        val task = sampleTask(id = 1, date = LocalDate.of(2026, 10, 1), isDone = false)
            .copy(title = "Купить ЦВЕТЫ", description = "Пионы для мамы")

        assertTrue(task.matches("цветы"))
        assertTrue(task.matches("ПИОНЫ"))
        assertTrue(task.matches("  мамы  "))
        assertFalse(task.matches("молоко"))
    }

    @Test
    fun `blank query matches every task`() {
        val task = sampleTask(id = 1, date = LocalDate.of(2026, 10, 1), isDone = false)

        assertTrue(task.matches(""))
        assertTrue(task.matches("   "))
    }

    @Test
    fun `fromEntity trims title and description`() {
        val entity = TaskEntity(
            id = 1L,
            title = "  Water flowers  ",
            description = "  Before watering  ",
            dateMillis = Task.startOfDayMillis(LocalDate.of(2026, 10, 7)),
            priority = 0,
        )

        val task = Task.fromEntity(entity)
        assertEquals("Water flowers", task.title)
        assertEquals("Before watering", task.description)
    }

    @Test
    fun `priorityFromInt returns LOW for out of range values`() {
        assertEquals(Priority.LOW, Priority.fromInt(-1))
        assertEquals(Priority.LOW, Priority.fromInt(99))
        assertEquals(Priority.LOW, Priority.fromInt(3))
    }

    @Test
    fun `priorityFromInt returns correct enum values`() {
        assertEquals(Priority.LOW, Priority.fromInt(0))
        assertEquals(Priority.MEDIUM, Priority.fromInt(1))
        assertEquals(Priority.HIGH, Priority.fromInt(2))
    }

    @Test
    fun `filterDone hides done tasks and removes empty days`() {
        val date1 = LocalDate.of(2026, 10, 1)
        val date2 = LocalDate.of(2026, 10, 2)
        val date3 = LocalDate.of(2026, 10, 3)

        val tasksByDate = mapOf(
            date1 to listOf(
                sampleTask(id = 1, date = date1, isDone = false),
                sampleTask(id = 2, date = date1, isDone = true),
            ),
            date2 to listOf(
                sampleTask(id = 3, date = date2, isDone = true),
                sampleTask(id = 4, date = date2, isDone = true),
            ),
            date3 to listOf(
                sampleTask(id = 5, date = date3, isDone = false),
            ),
        )

        val filtered = filterDone(tasksByDate, hideDone = true)
        assertEquals(2, filtered.size)
        assertTrue(filtered.containsKey(date1))
        assertTrue(filtered.containsKey(date3))
        assertFalse(filtered.containsKey(date2))
        assertEquals(1, filtered[date1]?.size)
        assertEquals(1, filtered[date3]?.size)
    }

    @Test
    fun `filterDone preserves tasks when hideDone is false`() {
        val date = LocalDate.of(2026, 10, 1)
        val dateTasks = listOf(
            sampleTask(id = 1, date = date, isDone = false),
            sampleTask(id = 2, date = date, isDone = true),
        )
        val tasksByDate = mapOf(date to dateTasks)
        val filtered = filterDone(tasksByDate, hideDone = false)
        assertEquals(tasksByDate, filtered)
    }

    private fun filterDone(
        tasksByDate: Map<LocalDate, List<Task>>,
        hideDone: Boolean,
    ): Map<LocalDate, List<Task>> {
        return if (hideDone) {
            tasksByDate
                .mapValues { (_, tasks) -> tasks.filterNot { it.isDone } }
                .filterValues { it.isNotEmpty() }
        } else {
            tasksByDate
        }
    }

    private fun sampleTask(
        id: Long,
        date: LocalDate,
        isDone: Boolean,
    ): Task = Task(
        id = id,
        title = "Task$id",
        description = "",
        date = date,
        time = null,
        isDone = isDone,
        priority = Priority.LOW,
        sortOrder = 0f,
    )
}

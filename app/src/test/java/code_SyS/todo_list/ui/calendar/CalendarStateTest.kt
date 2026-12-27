package code_SyS.todo_list.ui.calendar

import code_SyS.todo_list.domain.Priority
import code_SyS.todo_list.domain.Task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarStateTest {

    private val selectedDate = LocalDate.of(2026, 12, 15)
    private val doneOnlyDate = selectedDate.minusDays(1)

    private val state = CalendarState.Success(
        currentMonth = YearMonth.of(2026, 12),
        selectedDate = selectedDate,
        tasksByDate = mapOf(
            selectedDate to listOf(
                task(id = 1, date = selectedDate, isDone = false),
                task(id = 2, date = selectedDate, isDone = true),
            ),
            doneOnlyDate to listOf(task(id = 3, date = doneOnlyDate, isDone = true)),
        ),
        hideDone = true,
    )

    @Test
    fun `hideDone filters visible tasks but keeps done count`() {
        assertEquals(listOf(1L), state.visibleTasks(selectedDate).map { it.id })
        assertEquals(listOf(1L, 2L), state.allTasks(selectedDate).map { it.id })
        assertEquals(setOf(selectedDate), state.visibleTasksByDate.keys)
        assertEquals(1, state.selectedActive.size)
        assertEquals(1, state.selectedDone.size)
    }

    @Test
    fun `visible tasks keep everything when hideDone is off`() {
        val visible = state.copy(hideDone = false)

        assertEquals(visible.tasksByDate, visible.visibleTasksByDate)
        assertEquals(listOf(1L, 2L), visible.visibleTasks(selectedDate).map { it.id })
        assertEquals(1, visible.selectedActive.size)
        assertEquals(1, visible.selectedDone.size)
    }

    private fun task(id: Long, date: LocalDate, isDone: Boolean): Task = Task(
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

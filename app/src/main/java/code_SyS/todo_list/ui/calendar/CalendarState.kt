package code_SyS.todo_list.ui.calendar

import code_SyS.todo_list.domain.Task
import java.time.LocalDate
import java.time.YearMonth

sealed interface CalendarState {
    val hideDone: Boolean

    data class Success(
        val currentMonth: YearMonth,
        val selectedDate: LocalDate,
        /** Все дела диапазона; «скрыть выполненные» применяется в [visibleTasksByDate]. */
        val tasksByDate: Map<LocalDate, List<Task>>,
        val viewMode: ViewMode = ViewMode.MONTH,
        override val hideDone: Boolean = false,
    ) : CalendarState {
        /** Дела для сетки и списков: при [hideDone] выполненные скрыты, пустые дни убраны. */
        val visibleTasksByDate: Map<LocalDate, List<Task>> by lazy {
            if (hideDone) {
                tasksByDate
                    .mapValues { (_, tasks) -> tasks.filterNot { it.isDone } }
                    .filterValues { it.isNotEmpty() }
            } else {
                tasksByDate
            }
        }

        val selectedTasks: List<Task> get() = visibleTasks(selectedDate)
        val selectedActive: List<Task> get() = allTasks(selectedDate).filterNot { it.isDone }
        val selectedDone: List<Task> get() = allTasks(selectedDate).filter { it.isDone }

        fun allTasks(date: LocalDate): List<Task> = tasksByDate[date].orEmpty()
        fun visibleTasks(date: LocalDate): List<Task> = visibleTasksByDate[date].orEmpty()
    }

    data class Loading(override val hideDone: Boolean = false) : CalendarState
    data class Error(val message: String, override val hideDone: Boolean = false) : CalendarState
}

enum class ViewMode(val label: String) {
    DAY("День"),
    WEEK("Неделя"),
    MONTH("Месяц"),
}

sealed interface CalendarEvent {
    data class OnDateClick(val date: LocalDate) : CalendarEvent
    data class OnMonthShift(val months: Long) : CalendarEvent
    /** Сдвиг выбранной даты на [days] дней — стрелки в режимах «День» и «Неделя». */
    data class OnDateShift(val days: Long) : CalendarEvent
    data class OnViewModeSelected(val mode: ViewMode) : CalendarEvent
    data class OnSearchQueryChanged(val query: String) : CalendarEvent
    data class OnTaskClick(val task: Task) : CalendarEvent
    data class OnTaskToggle(val taskId: Long) : CalendarEvent
    data class OnTaskMove(val taskId: Long, val newDate: LocalDate) : CalendarEvent
    /** Drag & Drop: новый порядок дел за день (список id в порядке следования). */
    data class OnTasksReordered(val orderedIds: List<Long>) : CalendarEvent
    data class OnTaskDelete(val taskId: Long) : CalendarEvent
    data class OnTaskEdit(val task: Task) : CalendarEvent
    data class OnHideDoneChanged(val hide: Boolean) : CalendarEvent
    object OnAddTaskClick : CalendarEvent
    object OnDismissEditor : CalendarEvent
}

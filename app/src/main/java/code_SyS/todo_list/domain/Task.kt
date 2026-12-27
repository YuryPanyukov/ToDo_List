package code_SyS.todo_list.domain

import code_SyS.todo_list.data.local.TaskEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class Task(
    val id: Long,
    val title: String,
    val description: String,
    val date: LocalDate,
    val time: LocalTime?,
    val isDone: Boolean,
    val priority: Priority,
    val sortOrder: Float,
    val repeatType: RepeatType = RepeatType.NONE,
) {
    companion object {
        private val zone: ZoneId = ZoneId.systemDefault()

        fun fromEntity(e: TaskEntity): Task = Task(
            id = e.id,
            title = e.title?.trim() ?: "",
            description = e.description?.trim() ?: "",
            date = Instant.ofEpochMilli(e.dateMillis).atZone(zone).toLocalDate(),
            time = e.timeMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() },
            isDone = e.isDone,
            priority = Priority.fromInt(e.priority),
            sortOrder = e.sortOrder,
            repeatType = RepeatType.fromInt(e.repeatType),
        )

        fun startOfDayMillis(date: LocalDate): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()

        fun timeMillis(date: LocalDate, time: LocalTime): Long =
            date.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    /** Поиск по названию и заметке без учёта регистра. */
    fun matches(query: String): Boolean {
        val q = query.trim()
        return q.isEmpty() ||
            title.contains(q, ignoreCase = true) ||
            description.contains(q, ignoreCase = true)
    }
}

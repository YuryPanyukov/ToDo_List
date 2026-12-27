package code_SyS.todo_list.domain

import java.time.LocalDate

/**
 * Даты будущих копий повторяющегося дела. Генерируем ограниченный запас:
 * неделя ежедневных копий, месяц еженедельных, квартал ежемесячных.
 */
object RepeatSchedule {
    private const val DAILY_COPIES = 7
    private const val WEEKLY_COPIES = 4
    private const val MONTHLY_COPIES = 3

    fun dates(start: LocalDate, type: RepeatType): List<LocalDate> = when (type) {
        RepeatType.NONE -> emptyList()
        RepeatType.DAILY -> (1..DAILY_COPIES).map { start.plusDays(it.toLong()) }
        RepeatType.WEEKLY -> (1..WEEKLY_COPIES).map { start.plusWeeks(it.toLong()) }
        RepeatType.MONTHLY -> (1..MONTHLY_COPIES).map { start.plusMonths(it.toLong()) }
    }
}

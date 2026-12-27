package code_SyS.todo_list.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RepeatScheduleTest {

    private val start = LocalDate.of(2026, 1, 31)

    @Test
    fun `daily returns the next seven days`() {
        val dates = RepeatSchedule.dates(start, RepeatType.DAILY)

        assertEquals(7, dates.size)
        assertEquals(LocalDate.of(2026, 2, 1), dates.first())
        assertEquals(LocalDate.of(2026, 2, 7), dates.last())
    }

    @Test
    fun `weekly returns four following weeks`() {
        val dates = RepeatSchedule.dates(start, RepeatType.WEEKLY)

        assertEquals(4, dates.size)
        assertEquals(LocalDate.of(2026, 2, 7), dates.first())
        assertEquals(LocalDate.of(2026, 2, 28), dates.last())
    }

    @Test
    fun `monthly clamps the day to the end of short months`() {
        val dates = RepeatSchedule.dates(start, RepeatType.MONTHLY)

        assertEquals(
            listOf(
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30),
            ),
            dates,
        )
    }

    @Test
    fun `no repeat returns no dates`() {
        assertEquals(emptyList<LocalDate>(), RepeatSchedule.dates(start, RepeatType.NONE))
    }
}

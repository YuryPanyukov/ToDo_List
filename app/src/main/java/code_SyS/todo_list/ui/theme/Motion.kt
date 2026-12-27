package code_SyS.todo_list.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * Пружины приложения — единая точка «живой» физики движения (§2 спеки).
 *
 * [bouncy] — для появления элементов (FAB, содержимое модалок): лёгкий отскок читается
 * как «элемент встал на место». [smooth] — для размеров и служебных переходов:
 * отскок на размерных анимациях выглядит как дрожание.
 */
object AppMotion {
    /** Мягкая пружина с лёгким отскоком. */
    fun <T> bouncy(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** Спокойная пружина без отскока. */
    fun <T> smooth(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )
}

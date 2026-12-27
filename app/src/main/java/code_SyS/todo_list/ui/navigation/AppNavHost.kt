package code_SyS.todo_list.ui.navigation

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import code_SyS.todo_list.data.AppPrefs
import code_SyS.todo_list.data.TaskRepository
import code_SyS.todo_list.ui.calendar.CalendarEvent
import code_SyS.todo_list.ui.calendar.CalendarScreen
import code_SyS.todo_list.ui.calendar.CalendarViewModel
import code_SyS.todo_list.ui.calendar.components.TaskEditorSheet
import code_SyS.todo_list.ui.daydetail.DayDetailScreen
import code_SyS.todo_list.ui.settings.SettingsScreen
import java.time.LocalDate

private const val NAV_ANIMATION_MS = 350

/** Маршруты графа навигации. */
object Routes {
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val DAY_DETAIL = "day_detail/{date}"
    const val ARG_DATE = "date"

    /** Маршрут детального экрана дня: `day_detail/2026-10-07`. */
    fun dayDetail(date: LocalDate): String = "day_detail/$date"
}

/** Ключ общего элемента: ячейка дня в календаре ↔ бейдж дня на экране дня. */
fun daySharedKey(date: LocalDate): String = "day-$date"

/**
 * Граф навигации основного экрана: календарь → настройки → детальный экран дня.
 * [CalendarViewModel] общий для всех маршрутов, поэтому состояние дня не пересоздаётся.
 * [SharedTransitionLayout] вокруг графа даёт общий элемент для перехода календарь → день.
 */
@Composable
fun AppNavHost(
    viewModel: CalendarViewModel,
    prefs: AppPrefs,
    repository: TaskRepository,
    onReplayOnboarding: () -> Unit,
) {
    val navController = rememberNavController()
    val editor by viewModel.editor.collectAsState()

    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = Routes.CALENDAR,
            enterTransition = { fadeIn(tween(NAV_ANIMATION_MS)) },
            exitTransition = { fadeOut(tween(NAV_ANIMATION_MS)) },
            popEnterTransition = { fadeIn(tween(NAV_ANIMATION_MS)) },
            popExitTransition = { fadeOut(tween(NAV_ANIMATION_MS)) },
        ) {
            composable(Routes.CALENDAR) {
                CalendarScreen(
                    viewModel = viewModel,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenDay = { date -> navController.navigate(Routes.dayDetail(date)) },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    prefs = prefs,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onShowOnboarding = onReplayOnboarding,
                )
            }

            composable(
                route = Routes.DAY_DETAIL,
                arguments = listOf(navArgument(Routes.ARG_DATE) { type = NavType.StringType }),
            ) { entry ->
                DayDetailScreen(
                    viewModel = viewModel,
                    date = entry.arguments?.getString(Routes.ARG_DATE).toLocalDateOrToday(),
                    onBack = { navController.popBackStack() },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                )
            }
        }
    }

    // Редактор дел общий для календаря и экрана дня — рисуем его поверх графа.
    editor?.let { editorState ->
        TaskEditorSheet(
            editorState = editorState,
            onSave = { title, description, date, timeMillis, priorityOrdinal, repeatTypeOrdinal ->
                viewModel.saveTask(
                    title = title,
                    description = description,
                    date = date,
                    timeMillis = timeMillis,
                    priorityOrdinal = priorityOrdinal,
                    repeatTypeOrdinal = repeatTypeOrdinal,
                )
            },
            onDismiss = { viewModel.onEvent(CalendarEvent.OnDismissEditor) },
        )
    }
}

/** Дата из аргумента маршрута; при мусоре — сегодня. */
private fun String?.toLocalDateOrToday(): LocalDate =
    this?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()

package code_SyS.todo_list.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import code_SyS.todo_list.data.AppPrefs
import code_SyS.todo_list.data.TaskRepository
import code_SyS.todo_list.ui.calendar.CalendarViewModel
import code_SyS.todo_list.ui.navigation.AppNavHost
import code_SyS.todo_list.ui.onboarding.OnboardingScreen
import code_SyS.todo_list.ui.start.StartScreen

private enum class AppStage { START, ONBOARDING, MAIN }

/**
 * Корень приложения: стартовый экран → (при первом запуске) онбординг → основной граф навигации
 * (`AppNavHost`: календарь, настройки, детальный экран дня). Переходы — плавный Crossfade.
 */
@Composable
fun AppRoot(
    viewModel: CalendarViewModel,
    prefs: AppPrefs,
    repository: TaskRepository,
) {
    var showOnboarding by rememberSaveable { mutableStateOf(!prefs.onboardingCompleted) }
    var stage by rememberSaveable { mutableStateOf(AppStage.START) }

    Crossfade(
        targetState = stage,
        animationSpec = tween(durationMillis = 450),
        label = "appStage",
    ) { currentStage ->
        when (currentStage) {
            AppStage.START -> StartScreen(
                onFinished = {
                    stage = if (showOnboarding) AppStage.ONBOARDING else AppStage.MAIN
                },
            )

            AppStage.ONBOARDING -> OnboardingScreen(
                onFinished = {
                    // Пропуск тоже считается показом — сам второй раз не показывается.
                    prefs.onboardingCompleted = true
                    showOnboarding = false
                    stage = AppStage.MAIN
                },
            )

            AppStage.MAIN -> AppNavHost(
                viewModel = viewModel,
                prefs = prefs,
                repository = repository,
                onReplayOnboarding = {
                    // Запрошено вручную из настроек — показываем снова.
                    prefs.onboardingCompleted = false
                    showOnboarding = true
                    stage = AppStage.ONBOARDING
                },
            )
        }
    }
}

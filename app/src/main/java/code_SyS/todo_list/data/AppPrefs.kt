package code_SyS.todo_list.data

import android.content.Context
import android.content.SharedPreferences

/** Небольшие пользовательские флаги приложения (SharedPreferences):
 * показ онбординга и тема виджета.
 */
class AppPrefs(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /** true — онбординг уже показан (пройден или пропущен). */
    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()
        }

    /** Тема виджета: системная, светлая или тёмная. */
    var widgetTheme: WidgetTheme
        get() = WidgetTheme.from(prefs.getString(KEY_WIDGET_THEME, null))
        set(value) {
            prefs.edit().putString(KEY_WIDGET_THEME, value.name).apply()
        }

    companion object {
        const val FILE_NAME = "app_prefs"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_WIDGET_THEME = "widget_theme"
    }
}

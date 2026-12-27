package code_SyS.todo_list.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Проверяет, что два реально привязанных экземпляра виджета хранят
 * собственные дату и режим «скрыть выполненные».
 *
 * Требует разрешение на биндинг виджетов:
 * `adb shell appwidget grantbind --package code_SyS.todo_list --user current`
 */
@RunWith(AndroidJUnit4::class)
class TodoWidgetStateTest {

    @Test
    fun twoInstancesKeepIndependentState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, TodoWidgetReceiver::class.java)
        val host = AppWidgetHost(context, HOST_ID)

        val idA = host.allocateAppWidgetId()
        val idB = host.allocateAppWidgetId()
        try {
            assertTrue(
                "Не удалось привязать виджет A (нужен `appwidget grantbind`)",
                appWidgetManager.bindAppWidgetIdIfAllowed(idA, provider),
            )
            assertTrue(
                "Не удалось привязать виджет B (нужен `appwidget grantbind`)",
                appWidgetManager.bindAppWidgetIdIfAllowed(idB, provider),
            )
            host.startListening()

            val glanceManager = GlanceAppWidgetManager(context)
            val glanceA = glanceManager.getGlanceIdBy(idA)
            val glanceB = glanceManager.getGlanceIdBy(idB)

            // Экземпляр A: переключаем на +5 дней и включаем «скрыть выполненные».
            ShiftDateAction().onAction(context, glanceA, actionParametersOf(DateDeltaKey to 5L))
            ToggleHideDoneAction().onAction(context, glanceA, actionParametersOf())

            // Экземпляр B: переключаем на -2 дня, «скрыть выполненные» не трогаем.
            ShiftDateAction().onAction(context, glanceB, actionParametersOf(DateDeltaKey to -2L))

            val today = LocalDate.now()
            assertEquals("A должен показывать дату через 5 дней", today.plusDays(5), widgetSelectedDate(context, glanceA))
            assertTrue("A должен скрывать выполненные", widgetHideDone(context, glanceA))

            assertEquals("B должен показывать дату 2 дня назад", today.minusDays(2), widgetSelectedDate(context, glanceB))
            assertFalse("B не должен скрывать выполненные", widgetHideDone(context, glanceB))
        } finally {
            runCatching { host.stopListening() }
            runCatching { host.deleteAppWidgetId(idA) }
            runCatching { host.deleteAppWidgetId(idB) }
        }
    }

    private companion object {
        const val HOST_ID = 0x7A17
    }
}

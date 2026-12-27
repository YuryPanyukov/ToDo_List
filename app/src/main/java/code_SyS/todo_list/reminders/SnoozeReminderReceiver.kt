package code_SyS.todo_list.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Кнопки «Отложить на 15 минут / час» в уведомлении. */
class SnoozeReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TaskReminders.ACTION_SNOOZE) return
        val taskId = intent.getLongExtra(TaskReminders.EXTRA_TASK_ID, -1L)
        val minutes = intent.getLongExtra(TaskReminders.EXTRA_SNOOZE_MINUTES, 15L)
        if (taskId <= 0) return

        TaskReminders.cancelNotification(context, taskId)
        TaskReminders.snooze(context, taskId, minutes)
    }
}

package code_SyS.todo_list.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import code_SyS.todo_list.data.TodoApp
import java.time.ZoneId

/** Показывает уведомление, если дело всё ещё существует, не выполнено и время подошло. */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        if (taskId <= 0) return Result.success()

        val app = applicationContext as? TodoApp ?: return Result.success()
        val task = app.repository.getTask(taskId) ?: return Result.success()
        val time = task.time
        if (task.isDone || time == null) return Result.success()

        val dueAt = task.date.atTime(time)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        // If the task was moved to a later time, its own work was already rescheduled.
        if (dueAt > System.currentTimeMillis() + 60_000) return Result.success()

        TaskReminders.show(applicationContext, task)
        return Result.success()
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
    }
}

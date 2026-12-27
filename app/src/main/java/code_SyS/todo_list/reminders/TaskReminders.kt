package code_SyS.todo_list.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import code_SyS.todo_list.MainActivity
import code_SyS.todo_list.R
import code_SyS.todo_list.domain.Task
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Планирование напоминаний по времени дела через WorkManager. */
object TaskReminders {

    const val CHANNEL_ID = "task_reminders"
    const val EXTRA_DATE = "extra_reminder_date"
    const val EXTRA_TASK_ID = "extra_reminder_task_id"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val ACTION_SNOOZE = "code_SyS.todo_list.action.SNOOZE_REMINDER"

    private const val WORK_PREFIX = "task_reminder_"
    private const val TAG = "TaskReminders"
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("ru"))

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminders_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.reminders_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    fun schedule(context: Context, task: Task) {
        val time = task.time
        if (task.isDone || time == null) {
            cancel(context, task.id)
            return
        }
        val triggerAt = task.date.atTime(time)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val delay = triggerAt - System.currentTimeMillis()
        if (delay <= 0) {
            cancel(context, task.id)
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                Data.Builder()
                    .putLong(ReminderWorker.KEY_TASK_ID, task.id)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(task.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun snooze(context: Context, taskId: Long, minutes: Long) {
        if (taskId <= 0 || minutes <= 0) return
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(minutes, TimeUnit.MINUTES)
            .setInputData(
                Data.Builder()
                    .putLong(ReminderWorker.KEY_TASK_ID, taskId)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(taskId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancel(context: Context, taskId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(taskId))
        cancelNotification(context, taskId)
    }

    fun cancelNotification(context: Context, taskId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(taskId))
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, task: Task) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        createChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_DATE, task.date.toString())
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId(task.id),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snooze15 = PendingIntent.getBroadcast(
            context,
            notificationId(task.id) + 15,
            snoozeIntent(context, task.id, 15),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snooze60 = PendingIntent.getBroadcast(
            context,
            notificationId(task.id) + 60,
            snoozeIntent(context, task.id, 60),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val details = buildList {
            task.time?.let { add(it.format(timeFormatter)) }
            if (task.description.isNotBlank()) add(task.description)
        }.joinToString(" · ")

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_check)
            .setContentTitle(task.title.ifBlank { "Напоминание" })
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(R.drawable.ic_notification_check, context.getString(R.string.reminder_snooze_15), snooze15)
            .addAction(R.drawable.ic_notification_check, context.getString(R.string.reminder_snooze_60), snooze60)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId(task.id), notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Не удалось показать напоминание", e)
        }
    }

    private fun snoozeIntent(context: Context, taskId: Long, minutes: Long): Intent =
        Intent(context, SnoozeReminderReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_SNOOZE_MINUTES, minutes)
        }

    private fun notificationId(taskId: Long): Int = taskId.hashCode()

    private fun workName(taskId: Long): String = "$WORK_PREFIX$taskId"
}

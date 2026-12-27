package code_SyS.todo_list.data

import android.app.Application
import code_SyS.todo_list.data.local.TodoDatabase
import code_SyS.todo_list.reminders.TaskReminders

class TodoApp : Application() {

    val repository: TaskRepository by lazy {
        TaskRepository(TodoDatabase.get(this).taskDao(), this)
    }

    val prefs: AppPrefs by lazy { AppPrefs(this) }

    override fun onCreate() {
        super.onCreate()
        TaskReminders.createChannel(this)
    }
}

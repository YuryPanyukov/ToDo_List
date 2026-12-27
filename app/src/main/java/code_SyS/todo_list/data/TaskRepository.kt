package code_SyS.todo_list.data

import android.content.Context
import androidx.glance.appwidget.updateAll
import code_SyS.todo_list.data.local.TaskDao
import code_SyS.todo_list.data.local.TaskEntity
import code_SyS.todo_list.domain.RepeatSchedule
import code_SyS.todo_list.domain.RepeatType
import code_SyS.todo_list.domain.Task
import code_SyS.todo_list.reminders.TaskReminders
import code_SyS.todo_list.widget.TodoWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Единая точка доступа к задачам. После каждой мутации уведомляет виджеты,
 * чтобы список на рабочем столе всегда отображал актуальные данные.
 */
class TaskRepository(
    private val dao: TaskDao,
    private val context: Context,
) {

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Отложенное обновление виджета; новая мутация отменяет предыдущее ожидание. */
    @Volatile
    private var widgetUpdateJob: Job? = null

    private fun scheduleWidgetUpdate() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = widgetScope.launch {
            delay(WIDGET_UPDATE_DEBOUNCE_MS)
            // updateAll сам переключает потоки; сбой рендера не должен ронять приложение.
            runCatching { TodoWidget().updateAll(context) }
        }
    }

    fun observeForDate(date: LocalDate): Flow<List<Task>> =
        dao.observeForDate(Task.startOfDayMillis(date)).map { list -> list.map(Task::fromEntity) }

    fun observeBetween(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, List<Task>>> =
        dao.observeBetween(Task.startOfDayMillis(from), Task.startOfDayMillis(to))
            .map { entities -> entities.map(Task::fromEntity).groupBy(Task::date) }

    /** Все дела — для поиска по названию и заметке. */
    fun observeAll(): Flow<List<Task>> =
        dao.observeAll().map { list -> list.map(Task::fromEntity) }

    suspend fun getTask(id: Long): Task? = dao.getById(id)?.let(Task::fromEntity)

    /** Блокирующая выборка для виджета (вызывается из provideGlance на Dispatchers.IO). */
    suspend fun getTasksForDateBlocking(date: LocalDate): List<Task> =
        observeForDate(date).first()

    suspend fun exportTasks(): List<Task> = dao.getAll().map(Task::fromEntity)

    companion object {
        /** Минимальный интервал между вызовами виджета при частых мутациях. */
        private const val WIDGET_UPDATE_DEBOUNCE_MS = 350L
    }

    suspend fun addTask(
        title: String,
        description: String,
        date: LocalDate,
        timeMillis: Long?,
        priority: Int,
        repeatType: Int = 0,
    ): Long {
        val type = RepeatType.fromInt(repeatType)
        val dateMillis = Task.startOfDayMillis(date)
        val nextOrder = (dao.maxSortOrder(dateMillis) ?: 0f) + 1f
        val entity = TaskEntity(
            title = title.trim(),
            description = description.trim(),
            dateMillis = dateMillis,
            timeMillis = timeMillis,
            priority = priority,
            repeatType = type.ordinal,
            sortOrder = nextOrder,
        )
        val id = dao.insert(entity)
        val saved = entity.copy(id = id)
        scheduleReminder(saved)
        generateRepeats(saved, date, type)
        notifyWidgets()
        return id
    }

    /** Материализует будущие копии повторяющегося дела; каждая копия живёт отдельно. */
    private suspend fun generateRepeats(source: TaskEntity, start: LocalDate, type: RepeatType) {
        val time = source.timeMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
        }
        RepeatSchedule.dates(start, type).forEach { date ->
            val dateMillis = Task.startOfDayMillis(date)
            val now = System.currentTimeMillis()
            val entity = source.copy(
                id = 0,
                dateMillis = dateMillis,
                timeMillis = time?.let { Task.timeMillis(date, it) },
                isDone = false,
                sortOrder = (dao.maxSortOrder(dateMillis) ?: 0f) + 1f,
                createdAt = now,
                updatedAt = now,
            )
            val id = dao.insert(entity)
            scheduleReminder(entity.copy(id = id))
        }
    }

    suspend fun updateTask(task: Task, timeMillis: Long?) {
        val entity = dao.getById(task.id) ?: return
        val dateMillis = Task.startOfDayMillis(task.date)
        val nextOrder = if (entity.dateMillis == dateMillis) {
            entity.sortOrder
        } else {
            (dao.maxSortOrder(dateMillis) ?: 0f) + 1f
        }
        val repeatEnabled = RepeatType.fromInt(entity.repeatType) == RepeatType.NONE &&
            task.repeatType != RepeatType.NONE
        val updated = entity.copy(
            title = task.title.trim(),
            description = task.description.trim(),
            dateMillis = dateMillis,
            timeMillis = timeMillis,
            priority = task.priority.ordinal,
            repeatType = task.repeatType.ordinal,
            sortOrder = nextOrder,
            updatedAt = System.currentTimeMillis(),
        )
        dao.update(updated)
        if (repeatEnabled) generateRepeats(updated, task.date, task.repeatType)
        scheduleReminder(updated)
        notifyWidgets()
    }

    suspend fun toggleDone(id: Long) {
        val entity = dao.getById(id) ?: return
        val now = System.currentTimeMillis()
        val updated = entity.copy(isDone = !entity.isDone, updatedAt = now)
        dao.setDone(id, updated.isDone, now)
        scheduleReminder(updated)
        notifyWidgets()
    }

    suspend fun moveTask(id: Long, newDate: LocalDate) {
        val entity = dao.getById(id) ?: return
        val dateMillis = Task.startOfDayMillis(newDate)
        if (entity.dateMillis == dateMillis) return
        // Время суток сохраняем, но пересчитываем на новую дату.
        val time = entity.timeMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
        }
        val updated = entity.copy(
            dateMillis = dateMillis,
            timeMillis = time?.let { Task.timeMillis(newDate, it) },
            sortOrder = (dao.maxSortOrder(dateMillis) ?: 0f) + 1f,
            updatedAt = System.currentTimeMillis(),
        )
        dao.update(updated)
        scheduleReminder(updated)
        notifyWidgets()
    }

    /**
     * Ручная сортировка (Drag & Drop): сохраняет порядок дел как 1..n по списку [orderedIds].
     * Дробные значения не нужны — при переносе/добавлении новый sortOrder считается
     * как max+1 и всё равно оказывается в конце.
     */
    suspend fun reorderTasks(orderedIds: List<Long>) {
        if (orderedIds.size < 2) return
        val updatedAt = System.currentTimeMillis()
        orderedIds.forEachIndexed { index, id ->
            dao.setSortOrder(id, index + 1f, updatedAt)
        }
        notifyWidgets()
    }

    suspend fun deleteTask(id: Long) {
        val entity = dao.getById(id) ?: return
        TaskReminders.cancel(context, id)
        dao.delete(entity)
        notifyWidgets()
    }

    /** Импорт из JSON-бэкапа: добавляем новые записи, существующие не трогаем. */
    suspend fun importTasks(tasks: List<Task>) {
        tasks.forEach { task ->
            val now = System.currentTimeMillis()
            val entity = TaskEntity(
                title = task.title.trim(),
                description = task.description.trim(),
                dateMillis = Task.startOfDayMillis(task.date),
                timeMillis = task.time?.let { Task.timeMillis(task.date, it) },
                isDone = task.isDone,
                priority = task.priority.ordinal,
                repeatType = task.repeatType.ordinal,
                sortOrder = task.sortOrder,
                createdAt = now,
                updatedAt = now,
            )
            val id = dao.insert(entity)
            scheduleReminder(entity.copy(id = id))
        }
        notifyWidgets()
    }

    private fun scheduleReminder(entity: TaskEntity) {
        if (entity.isDone || entity.timeMillis == null) {
            TaskReminders.cancel(context, entity.id)
        } else {
            TaskReminders.schedule(context, Task.fromEntity(entity))
        }
    }

    private fun notifyWidgets() {
        // Обновление виджета не должно ронять приложение, если рендер не удался
        // (например, виджет удалён с рабочего стола или хост недоступен).
        // При частых мутациях обновление coalesce-ится через scheduleWidgetUpdate().
        scheduleWidgetUpdate()
    }
}

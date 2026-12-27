package code_SyS.todo_list.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import code_SyS.todo_list.data.TaskRepository
import code_SyS.todo_list.domain.Priority
import code_SyS.todo_list.domain.RepeatType
import code_SyS.todo_list.domain.Task
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val repository: TaskRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<CalendarState>(CalendarState.Loading())
    val uiState: StateFlow<CalendarState> = _uiState.asStateFlow()

    private var currentMonth = YearMonth.now()
    private var selectedDate = LocalDate.now()
    private var viewMode = ViewMode.MONTH
    private var hideDone = false

    /** Подписка на диапазон дат; при смене месяца/скрытии выполненных пересоздаётся. */
    private var tasksJob: Job? = null

    // Редактор (bottom-sheet): null — закрыт; null-id — добавление
    private val _editor = MutableStateFlow<TaskEditorState?>(null)
    val editor: StateFlow<TaskEditorState?> = _editor.asStateFlow()

    private val _events = MutableStateFlow<CalendarUiEvent?>(null)
    val uiEvents: StateFlow<CalendarUiEvent?> = _events.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /** Поиск по всем делам, а не только по загруженному диапазону календаря. */
    val searchResults: StateFlow<List<Task>> = _searchQuery
        .debounce(200)
        .flatMapLatest { raw ->
            val query = raw.trim()
            if (query.isEmpty()) {
                flowOf(emptyList<Task>())
            } else {
                repository.observeAll().map { tasks -> tasks.filter { it.matches(query) } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val monthRange: Pair<LocalDate, LocalDate>
        get() {
            val from = currentMonth.minusMonths(1).atDay(1)
            val to = currentMonth.plusMonths(1).atEndOfMonth()
            return from to to
        }

    init {
        observeTasks()
    }

    private fun observeTasks() {
        // Старый коллектор продолжал бы эмитить данные прежнего диапазона.
        tasksJob?.cancel()
        val (from, to) = monthRange
        tasksJob = repository.observeBetween(from, to)
            .onEach { tasksByDate ->
                _uiState.value = CalendarState.Success(
                    currentMonth = currentMonth,
                    selectedDate = selectedDate,
                    tasksByDate = tasksByDate,
                    viewMode = viewMode,
                    hideDone = hideDone,
                )
            }
            .catch { throwable ->
                _uiState.value = CalendarState.Error(throwable.message ?: "Ошибка загрузки", hideDone)
            }
            .launchIn(viewModelScope)
    }

    fun onEvent(event: CalendarEvent) {
        when (event) {
            is CalendarEvent.OnDateClick -> {
                selectedDate = event.date
                if (event.date.month != currentMonth.month || event.date.year != currentMonth.year) {
                    currentMonth = YearMonth.from(event.date)
                    observeTasks()
                } else {
                    updateState()
                }
            }
            is CalendarEvent.OnMonthShift -> {
                // plusMonths сохраняет число и прижимает его к концу короткого месяца:
                // 31 января + 1 месяц = 28/29 февраля.
                selectedDate = selectedDate.plusMonths(event.months)
                currentMonth = YearMonth.from(selectedDate)
                observeTasks()
            }
            is CalendarEvent.OnDateShift -> {
                selectedDate = selectedDate.plusDays(event.days)
                val month = YearMonth.from(selectedDate)
                if (month != currentMonth) {
                    currentMonth = month
                    observeTasks()
                } else {
                    updateState()
                }
            }
            is CalendarEvent.OnViewModeSelected -> {
                viewMode = event.mode
                updateState()
            }
            is CalendarEvent.OnSearchQueryChanged -> {
                _searchQuery.value = event.query
            }
            is CalendarEvent.OnHideDoneChanged -> {
                hideDone = event.hide
                // Полный список уже в состоянии — повторный запрос к БД не нужен.
                if (_uiState.value is CalendarState.Success) updateState() else observeTasks()
            }
            is CalendarEvent.OnTaskToggle -> viewModelScope.launch { repository.toggleDone(event.taskId) }
            is CalendarEvent.OnTaskMove -> viewModelScope.launch {
                repository.moveTask(event.taskId, event.newDate)
            }
            is CalendarEvent.OnTasksReordered -> viewModelScope.launch {
                repository.reorderTasks(event.orderedIds)
            }
            is CalendarEvent.OnTaskDelete -> viewModelScope.launch { repository.deleteTask(event.taskId) }
            is CalendarEvent.OnAddTaskClick -> {
                _editor.value = TaskEditorState(date = selectedDate, task = null)
            }
            is CalendarEvent.OnTaskEdit -> {
                _editor.value = TaskEditorState(date = event.task.date, task = event.task)
            }
            is CalendarEvent.OnTaskClick -> { /* редактирование через OnTaskEdit */ }
            CalendarEvent.OnDismissEditor -> _editor.value = null
        }
    }

    fun saveTask(
        title: String,
        description: String,
        date: LocalDate,
        timeMillis: Long?,
        priorityOrdinal: Int,
        repeatTypeOrdinal: Int,
    ) {
        if (title.isBlank()) {
            _events.value = CalendarUiEvent.ShowMessage("Введите название дела")
            return
        }
        viewModelScope.launch {
            val editing = _editor.value?.task
            if (editing != null) {
                repository.updateTask(
                    task = editing.copy(
                        title = title,
                        description = description,
                        date = date,
                        priority = Priority.fromInt(priorityOrdinal),
                        repeatType = RepeatType.fromInt(repeatTypeOrdinal),
                    ),
                    timeMillis = timeMillis,
                )
            } else {
                repository.addTask(
                    title = title,
                    description = description,
                    date = date,
                    timeMillis = timeMillis,
                    priority = priorityOrdinal,
                    repeatType = repeatTypeOrdinal,
                )
            }
            _editor.value = null
        }
    }

    fun consumeUiEvent() {
        _events.value = null
    }

    private fun updateState() {
        val current = _uiState.value as? CalendarState.Success ?: return
        _uiState.value = current.copy(
            currentMonth = currentMonth,
            selectedDate = selectedDate,
            viewMode = viewMode,
            hideDone = hideDone,
        )
    }
}

data class TaskEditorState(
    val date: LocalDate,
    val task: Task?, // null — добавление нового дела
)

sealed interface CalendarUiEvent {
    data class ShowMessage(val text: String) : CalendarUiEvent
}

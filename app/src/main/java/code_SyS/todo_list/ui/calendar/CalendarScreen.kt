package code_SyS.todo_list.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import code_SyS.todo_list.domain.Task
import code_SyS.todo_list.ui.calendar.components.DaySchedule
import code_SyS.todo_list.ui.calendar.components.MonthGrid
import code_SyS.todo_list.ui.calendar.components.WeekStrip
import code_SyS.todo_list.ui.calendar.components.WeekdayHeader
import code_SyS.todo_list.ui.navigation.daySharedKey
import code_SyS.todo_list.ui.theme.AppMotion
import code_SyS.todo_list.ui.theme.customShapes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    onOpenSettings: () -> Unit = {},
    onOpenDay: (LocalDate) -> Unit = {},
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    val state by viewModel.uiState.collectAsState()
    val uiEvent by viewModel.uiEvents.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var searchActive by rememberSaveable { mutableStateOf(false) }

    // FAB появляется с пружиной, а не мгновенно — §2 спеки (Motion).
    var fabVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { fabVisible = true }

    LaunchedEffect(uiEvent) {
        when (val e = uiEvent) {
            is CalendarUiEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(e.text)
                viewModel.consumeUiEvent()
            }
            null -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // По спеке §6 FAB живёт в левом нижнем углу, а не в правом по умолчанию.
        floatingActionButtonPosition = FabPosition.Start,
        floatingActionButton = {
            AnimatedVisibility(
                visible = fabVisible && state is CalendarState.Success,
                enter = fadeIn(animationSpec = tween(FAB_FADE_MS)) +
                    scaleIn(animationSpec = AppMotion.bouncy(), initialScale = 0.6f),
                exit = fadeOut(animationSpec = tween(FAB_FADE_MS)) +
                    scaleOut(animationSpec = AppMotion.smooth(), targetScale = 0.6f),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.onEvent(CalendarEvent.OnAddTaskClick) },
                    shape = MaterialTheme.customShapes.fab,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Новое дело", modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val success = state as? CalendarState.Success

            if (success == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val message = when (val s = state) {
                        is CalendarState.Error -> s.message
                        else -> "Загрузка…"
                    }
                    Text(message, style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                // В режиме «День» клик по полосе недели только меняет дату;
                // в остальных режимах сразу открывает полный экран дня.
                val onDayClick: (LocalDate) -> Unit = { date ->
                    viewModel.onEvent(CalendarEvent.OnDateClick(date))
                    if (success.viewMode != ViewMode.DAY) onOpenDay(date)
                }

                // Общий элемент перехода: выбранная ячейка календаря ↔ бейдж дня на экране дня.
                val dayCellModifier: @Composable (LocalDate) -> Modifier = { date ->
                    if (date == success.selectedDate) {
                        with(sharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(daySharedKey(date)),
                                animatedVisibilityScope,
                                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
                            )
                        }
                    } else {
                        Modifier
                    }
                }

                val previousLabel = when (success.viewMode) {
                    ViewMode.MONTH -> "Предыдущий месяц"
                    ViewMode.WEEK -> "Предыдущая неделя"
                    ViewMode.DAY -> "Предыдущий день"
                }
                val nextLabel = when (success.viewMode) {
                    ViewMode.MONTH -> "Следующий месяц"
                    ViewMode.WEEK -> "Следующая неделя"
                    ViewMode.DAY -> "Следующий день"
                }

                // Верхняя панель: месяц, поиск, стрелки, настройки
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = success.currentMonth.month
                                .getDisplayName(JavaTextStyle.FULL, Locale.forLanguageTag("ru"))
                                .replaceFirstChar { it.uppercase(Locale.forLanguageTag("ru")) },
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (success.viewMode == ViewMode.MONTH) {
                                success.currentMonth.year.toString()
                            } else {
                                success.selectedDate.format(daySubtitleFormatter)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = {
                        viewModel.onEvent(
                            when (success.viewMode) {
                                ViewMode.MONTH -> CalendarEvent.OnMonthShift(-1)
                                ViewMode.WEEK -> CalendarEvent.OnDateShift(-7)
                                ViewMode.DAY -> CalendarEvent.OnDateShift(-1)
                            },
                        )
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = previousLabel)
                    }
                    IconButton(onClick = {
                        viewModel.onEvent(
                            when (success.viewMode) {
                                ViewMode.MONTH -> CalendarEvent.OnMonthShift(1)
                                ViewMode.WEEK -> CalendarEvent.OnDateShift(7)
                                ViewMode.DAY -> CalendarEvent.OnDateShift(1)
                            },
                        )
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = nextLabel)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Настройки")
                    }
                }

                if (searchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.onEvent(CalendarEvent.OnSearchQueryChanged(it)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        placeholder = { Text("Название или заметка") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = {
                                searchActive = false
                                viewModel.onEvent(CalendarEvent.OnSearchQueryChanged(""))
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Закрыть поиск")
                            }
                        },
                        singleLine = true,
                    )
                    SearchResults(
                        query = searchQuery,
                        results = searchResults,
                        onOpen = { task ->
                            viewModel.onEvent(CalendarEvent.OnDateClick(task.date))
                            viewModel.onEvent(CalendarEvent.OnSearchQueryChanged(""))
                            searchActive = false
                            onOpenDay(task.date)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                            ViewMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = success.viewMode == mode,
                                    onClick = { viewModel.onEvent(CalendarEvent.OnViewModeSelected(mode)) },
                                    shape = SegmentedButtonDefaults.itemShape(index, ViewMode.entries.size),
                                ) { Text(mode.label) }
                            }
                        }
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "Поиск")
                        }
                    }

                    when (success.viewMode) {
                        ViewMode.MONTH -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                WeekdayHeader(modifier = Modifier.padding(bottom = 4.dp))
                                MonthGrid(
                                    currentMonth = success.currentMonth,
                                    selectedDate = success.selectedDate,
                                    tasksByDate = success.visibleTasksByDate,
                                    onDateClick = onDayClick,
                                    cellModifier = dayCellModifier,
                                )
                            }
                            DaySummaryCard(
                                date = success.selectedDate,
                                activeTasks = success.selectedActive.size,
                                totalTasks = success.allTasks(success.selectedDate).size,
                                onClick = { onOpenDay(success.selectedDate) },
                            )
                        }

                        ViewMode.WEEK -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                WeekStrip(
                                    weekStart = success.selectedDate.minusDays(
                                        (success.selectedDate.dayOfWeek.value + 6).mod(7).toLong(),
                                    ),
                                    selectedDate = success.selectedDate,
                                    tasksByDate = success.visibleTasksByDate,
                                    onDateClick = onDayClick,
                                    cellModifier = dayCellModifier,
                                )
                            }
                            DaySummaryCard(
                                date = success.selectedDate,
                                activeTasks = success.selectedActive.size,
                                totalTasks = success.allTasks(success.selectedDate).size,
                                onClick = { onOpenDay(success.selectedDate) },
                            )
                        }

                        ViewMode.DAY -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                WeekStrip(
                                    weekStart = success.selectedDate.minusDays(
                                        (success.selectedDate.dayOfWeek.value + 6).mod(7).toLong(),
                                    ),
                                    selectedDate = success.selectedDate,
                                    tasksByDate = success.visibleTasksByDate,
                                    onDateClick = onDayClick,
                                    cellModifier = dayCellModifier,
                                )
                            }
                            DaySchedule(
                                tasks = success.visibleTasks(success.selectedDate),
                                hasAnyTasks = success.allTasks(success.selectedDate).isNotEmpty(),
                                remaining = success.selectedActive.size,
                                onToggle = { viewModel.onEvent(CalendarEvent.OnTaskToggle(it.id)) },
                                onEdit = { viewModel.onEvent(CalendarEvent.OnTaskEdit(it)) },
                                onMove = { task, newDate ->
                                    viewModel.onEvent(CalendarEvent.OnTaskMove(task.id, newDate))
                                },
                                onDelete = { viewModel.onEvent(CalendarEvent.OnTaskDelete(it.id)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Строка-подсказка под сеткой: дата, сколько дел осталось и переход к полному экрану дня.
 */
@Composable
private fun DaySummaryCard(
    date: LocalDate,
    activeTasks: Int,
    totalTasks: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(MaterialTheme.customShapes.taskCard)
            .clickable(onClick = onClick),
        shape = MaterialTheme.customShapes.taskCard,
        color = colors.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = date.format(daySubtitleFormatter),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = when {
                        totalTasks == 0 -> "Дел нет"
                        activeTasks == 0 -> "Все дела закрыты"
                        else -> "Осталось: $activeTasks"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Открыть день",
                tint = colors.primary,
            )
        }
    }
}

@Composable
private fun SearchResults(
    query: String,
    results: List<Task>,
    onOpen: (Task) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        query.isBlank() -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Введите запрос — найдём по всем делам",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }

        results.isEmpty() -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Ничего не найдено",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        else -> LazyColumn(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            items(results, key = { it.id }) { task ->
                SearchResultRow(task = task, onClick = { onOpen(task) })
            }
        }
    }
}

@Composable
private fun SearchResultRow(task: Task, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val details = buildList {
        task.time?.let { add(it.format(searchTimeFormatter)) }
        if (task.description.isNotBlank()) add(task.description)
    }.joinToString(" · ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.customShapes.taskCard)
            .clickable(onClick = onClick),
        shape = MaterialTheme.customShapes.taskCard,
        color = colors.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.padding(end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = task.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.primary,
                )
                Text(
                    text = task.date.format(searchMonthFormatter).replace(".", ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (task.isDone) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (task.isDone) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Выполнено",
                    tint = colors.secondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Длительность сопутствующего FAB затемнения, мс — сама пружина задаётся [AppMotion]. */
private const val FAB_FADE_MS = 180

private val daySubtitleFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale.forLanguageTag("ru"))

private val searchMonthFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM", Locale.forLanguageTag("ru"))

private val searchTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm")

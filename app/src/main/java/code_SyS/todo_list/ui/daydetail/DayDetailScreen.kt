package code_SyS.todo_list.ui.daydetail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import code_SyS.todo_list.ui.calendar.CalendarEvent
import code_SyS.todo_list.ui.calendar.CalendarState
import code_SyS.todo_list.ui.calendar.CalendarViewModel
import code_SyS.todo_list.ui.calendar.components.TaskCard
import code_SyS.todo_list.ui.navigation.daySharedKey
import code_SyS.todo_list.ui.theme.AppMotion
import code_SyS.todo_list.ui.theme.customShapes
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Длительность сопутствующего FAB затемнения, мс — сама пружина задаётся [AppMotion]. */
private const val FAB_FADE_MS = 180

/** Ключ заголовка секции выполненных: строковый, чтобы не столкнуться с id дел. */
private const val DONE_HEADER_KEY = "done-header"

/** Шаг каскада появления списка, мс. */
private const val STAGGER_STEP_MS = 55L

/** Сколько первых элементов участвуют в каскаде — остальные появляются одним махом. */
private const val STAGGER_MAX_ITEMS = 10

/** Насколько элемент «всплывает» снизу, dp. */
private const val STAGGER_RISE_DP = 16f

/** Масштаб дела, пока его тащат, — визуально «отрывается» от списка. */
private const val DRAG_SCALE = 1.03f

/** Тень под перемещаемым делом, dp. */
private const val DRAG_ELEVATION_DP = 8f

/** Состояние перетаскивания дел на экране дня: какое дело тащим и смещение в px. */
private class DayDragState {
    var taskId by mutableStateOf<Long?>(null)
    var offsetY by mutableFloatStateOf(0f)

    fun reset() {
        taskId = null
        offsetY = 0f
    }
}

/**
 * Визуал списка при Drag & Drop: перемещаемое дело едет за пальцем, чуть увеличивается
 * и получает тень.
 *
 * Все чтения [DayDragState] сделаны внутри блока [graphicsLayer]: слой перерисовывается
 * сам, рекомпозиция списка на каждый кадр жеста не запускается.
 */
private fun Modifier.draggedCard(state: DayDragState, taskId: Long, shape: Shape): Modifier =
    graphicsLayer {
        val dragged = state.taskId == taskId
        translationY = if (dragged) state.offsetY else 0f
        scaleX = if (dragged) DRAG_SCALE else 1f
        scaleY = if (dragged) DRAG_SCALE else 1f
        shadowElevation = if (dragged) DRAG_ELEVATION_DP.dp.toPx() else 0f
        this.shape = shape
    }

/**
 * Новый порядок активных дел после отпускания: тащим [draggedId] к ближайшему видимому
 * делу и вставляем с той стороны, к которой он подъехал.
 *
 * Смещение центра считается по [offsetY] — пока дело висит над списком, соседи ещё не
 * переехали, поэтому ориентируемся на его «приземление» относительно цели.
 * Возвращает `null`, если порядок не изменился.
 */
private fun resolveDropOrder(
    activeIds: List<Long>,
    draggedId: Long,
    offsetY: Float,
    listState: LazyListState,
): List<Long>? {
    val visible = listState.layoutInfo.visibleItemsInfo
    val dragged = visible.firstOrNull { it.key == draggedId } ?: return null
    val draggedCenter = dragged.offset + dragged.size / 2f + offsetY
    val target = visible
        .filter { info ->
            info.key != draggedId && (info.key as? Long)?.let { it in activeIds } == true
        }
        .minByOrNull { info -> abs(info.offset + info.size / 2f - draggedCenter) }
        ?: return null

    val order = activeIds.toMutableList()
    val from = order.indexOf(draggedId)
    if (from < 0) return null
    order.removeAt(from)
    val targetIndex = order.indexOf(target.key as Long)
    if (targetIndex < 0) return null
    val to = if (draggedCenter > target.offset + target.size / 2f) {
        targetIndex + 1
    } else {
        targetIndex
    }
    order.add(to, draggedId)
    return order.takeIf { it != activeIds }
}

/** Длительность проявления элемента каскада, мс. */
private const val STAGGER_FADE_MS = 240

/**
 * Каскадное появление элемента списка: проявляется и чуть всплывает снизу.
 *
 * Реализовано через [graphicsLayer], а не смену размера, — layout списка не дёргается,
 * и прокрутка не «перезапускает» уже показанные элементы.
 */
@Composable
private fun Modifier.appearStaggered(visible: Boolean): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = STAGGER_FADE_MS),
        label = "taskAppearAlpha",
    )
    val riseStart = with(LocalDensity.current) { STAGGER_RISE_DP.dp.toPx() }
    val rise by animateFloatAsState(
        targetValue = if (visible) 0f else riseStart,
        animationSpec = AppMotion.smooth(),
        label = "taskAppearRise",
    )
    return this.graphicsLayer {
        this.alpha = alpha
        translationY = rise
    }
}

/** Круглый бейдж с числом дня — общий элемент перехода из ячейки календаря. */
@Composable
private fun DayBadge(dayOfMonth: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = dayOfMonth.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

private val dayTitleFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale.forLanguageTag("ru"))

/**
 * Полноэкранный детальный экран дня (`day_detail/{date}`): все дела даты и быстрые действия.
 * Использует общий [CalendarViewModel], поэтому список живёт в одном состоянии с календарём.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailScreen(
    viewModel: CalendarViewModel,
    date: LocalDate,
    onBack: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    val colors = MaterialTheme.colorScheme
    val state by viewModel.uiState.collectAsState()

    // FAB появляется с пружиной при входе на экран — §2 спеки (Motion).
    var fabVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { fabVisible = true }

    // Спрятать FAB при прокрутке вниз и вернуть при прокрутке вверх — §6 спеки.
    val listState = rememberLazyListState()
    var fabVisibleOnScroll by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val atTop = index == 0 && offset == 0
                val scrollingDown = index > previousIndex ||
                    (index == previousIndex && offset > previousOffset)
                val scrollingUp = index < previousIndex ||
                    (index == previousIndex && offset < previousOffset)
                when {
                    atTop || scrollingUp -> fabVisibleOnScroll = true
                    scrollingDown -> fabVisibleOnScroll = false
                }
                previousIndex = index
                previousOffset = offset
            }
    }

    // Открытый день держим выбранным — календарь остаётся согласованным.
    LaunchedEffect(date) {
        viewModel.onEvent(CalendarEvent.OnDateClick(date))
    }

    // Полный и видимый списки приходят из состояния: «скрыть выполненные» фильтруется один раз.
    val success = state as? CalendarState.Success
    val allTasks = success?.allTasks(date).orEmpty()
    val visibleTasks = success?.visibleTasks(date).orEmpty()
    val active = visibleTasks.filterNot { it.isDone }
    val done = visibleTasks.filter { it.isDone }

    // Drag & Drop: долгое нажатие по делу и перетаскивание — ручная сортировка дня (§7 спеки).
    // Всё состояние — в holders (remember / rememberUpdatedState), поэтому блок pointerInput
    // ниже живёт один раз и всегда видит актуальные списки.
    val dragState = remember { DayDragState() }
    val haptics = rememberUpdatedState(LocalHapticFeedback.current)
    val activeIds = rememberUpdatedState(active.map { it.id })

    // Каскадное появление списка: элементы всплывают по очереди — §2 спеки (Motion).
    // Ключ — дата, поэтому добавление дела не перезапускает анимацию уже показанных.
    val listSize = active.size + if (done.isEmpty()) 0 else 1 + done.size
    var revealed by remember(date) { mutableIntStateOf(0) }
    LaunchedEffect(date, listSize) {
        if (revealed >= listSize) return@LaunchedEffect
        repeat(listSize - revealed) { i ->
            if (i > 0 && i <= STAGGER_MAX_ITEMS) delay(STAGGER_STEP_MS)
            revealed += 1
        }
    }

    Scaffold(
        containerColor = colors.surface,
        // По спеке §6 FAB живёт в левом нижнем углу, а не в правом по умолчанию.
        floatingActionButtonPosition = FabPosition.Start,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Общий элемент с выбранной ячейкой календаря.
                        DayBadge(
                            dayOfMonth = date.dayOfMonth,
                            modifier = with(sharedTransitionScope) {
                                Modifier.sharedBounds(
                                    rememberSharedContentState(daySharedKey(date)),
                                    animatedVisibilityScope,
                                    resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
                                )
                            },
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(date.format(dayTitleFormatter))
                            Text(
                                text = if (active.isEmpty()) "Все дела закрыты" else "Осталось: ${active.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.onEvent(CalendarEvent.OnHideDoneChanged(!state.hideDone)) },
                    ) {
                        Icon(
                            imageVector = if (state.hideDone) {
                                Icons.Filled.VisibilityOff
                            } else {
                                Icons.Filled.Visibility
                            },
                            contentDescription = if (state.hideDone) {
                                "Показать выполненные"
                            } else {
                                "Скрыть выполненные"
                            },
                            tint = colors.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.surface,
                    titleContentColor = colors.onSurface,
                    navigationIconContentColor = colors.onSurfaceVariant,
                ),
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = fabVisible && fabVisibleOnScroll,
                enter = fadeIn(animationSpec = tween(FAB_FADE_MS)) +
                    scaleIn(animationSpec = AppMotion.bouncy(), initialScale = 0.6f),
                exit = fadeOut(animationSpec = tween(FAB_FADE_MS)) +
                    scaleOut(animationSpec = AppMotion.smooth(), targetScale = 0.6f),
            ) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.onEvent(CalendarEvent.OnAddTaskClick) },
                    shape = MaterialTheme.customShapes.fab,
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Новое дело", modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
    ) { innerPadding ->
        if (visibleTasks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (allTasks.isEmpty()) "Свободный день 🌿" else "Все дела выполнены",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = if (allTasks.isEmpty()) {
                        "Самое время добавить что-то приятное."
                    } else {
                        "Отличная работа. Выполненные дела можно показать кнопкой сверху."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    // Детектор живёт на всём списке: попадание по позиции определяет,
                    // какое дело начали тащить (только из активной секции).
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { pos ->
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    val id = info.key as? Long
                                    id != null &&
                                        id in activeIds.value &&
                                        pos.y >= info.offset &&
                                        pos.y <= info.offset + info.size
                                }
                                val id = hit?.key as? Long
                                if (id != null) {
                                    dragState.taskId = id
                                    haptics.value.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },
                            onDrag = { change, amount ->
                                if (dragState.taskId != null) {
                                    dragState.offsetY += amount.y
                                    change.consume()
                                }
                            },
                            onDragEnd = {
                                dragState.taskId?.let { draggedId ->
                                    resolveDropOrder(
                                        activeIds.value,
                                        draggedId,
                                        dragState.offsetY,
                                        listState,
                                    )?.let { order ->
                                        viewModel.onEvent(CalendarEvent.OnTasksReordered(order))
                                    }
                                }
                                dragState.reset()
                            },
                            onDragCancel = { dragState.reset() },
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            ) {
                // Ключи стабильны по id дела, поэтому отметка выполнения — это «переезд»
                // одного и того же элемента между секциями: animateItem() ведёт его к новому месту.
                itemsIndexed(active, key = { _, task -> task.id }) { index, task ->
                    TaskCard(
                        task = task,
                        onToggle = { viewModel.onEvent(CalendarEvent.OnTaskToggle(task.id)) },
                        onEdit = {
                            // Долгое нажатие уже «захватило» дело — клик после него не открывает редактор.
                            if (dragState.taskId == null) {
                                viewModel.onEvent(CalendarEvent.OnTaskEdit(task))
                            }
                        },
                        onMove = { newDate -> viewModel.onEvent(CalendarEvent.OnTaskMove(task.id, newDate)) },
                        onDelete = { viewModel.onEvent(CalendarEvent.OnTaskDelete(task.id)) },
                        modifier = Modifier
                            .appearStaggered(visible = index < revealed)
                            .draggedCard(dragState, task.id, MaterialTheme.customShapes.taskCard)
                            // Перемещаемое дело поверх соседей, пока оно «витает» над списком.
                            .zIndex(if (dragState.taskId == task.id) 1f else 0f)
                            .animateItem(),
                    )
                }
                if (done.isNotEmpty()) {
                    item(key = DONE_HEADER_KEY) {
                        Text(
                            text = "Выполненные (${done.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .appearStaggered(visible = active.size < revealed)
                                .animateItem()
                                .padding(start = 8.dp, top = 8.dp),
                        )
                    }
                    itemsIndexed(done, key = { _, task -> task.id }) { index, task ->
                        TaskCard(
                            task = task,
                            onToggle = { viewModel.onEvent(CalendarEvent.OnTaskToggle(task.id)) },
                            onEdit = { viewModel.onEvent(CalendarEvent.OnTaskEdit(task)) },
                            onMove = { newDate -> viewModel.onEvent(CalendarEvent.OnTaskMove(task.id, newDate)) },
                            onDelete = { viewModel.onEvent(CalendarEvent.OnTaskDelete(task.id)) },
                            modifier = Modifier
                                .appearStaggered(visible = active.size + 1 + index < revealed)
                                .animateItem(),
                        )
                    }
                }
            }
        }
    }
}

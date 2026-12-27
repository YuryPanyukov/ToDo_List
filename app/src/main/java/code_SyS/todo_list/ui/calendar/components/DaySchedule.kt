package code_SyS.todo_list.ui.calendar.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import code_SyS.todo_list.domain.Task
import java.time.LocalDate
import java.time.LocalTime

/** Расписание одного дня для режима «День»: сначала невыполненные, внутри — по времени. */
@Composable
fun DaySchedule(
    tasks: List<Task>,
    hasAnyTasks: Boolean,
    remaining: Int,
    onToggle: (Task) -> Unit,
    onEdit: (Task) -> Unit,
    onMove: (Task, LocalDate) -> Unit,
    onDelete: (Task) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = remember(tasks) {
        tasks.sortedWith(
            compareBy<Task> { it.isDone }
                .thenByDescending { it.time == null }
                .thenBy { it.time ?: LocalTime.MIN }
                .thenBy { it.sortOrder },
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Расписание",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = when {
                        remaining == 0 && hasAnyTasks -> "Все дела выполнены"
                        remaining == 0 -> "Дел нет"
                        else -> "Осталось: $remaining"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (visible.isEmpty()) "" else "На день: ${visible.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (visible.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (hasAnyTasks) "Все дела выполнены" else "Свободный день 🌿",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = if (hasAnyTasks) {
                            "Скрытые дела можно показать кнопкой сверху."
                        } else {
                            "Добавьте дело кнопкой «Новое дело»."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 88.dp),
            ) {
                items(visible, key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        onToggle = { onToggle(task) },
                        onEdit = { onEdit(task) },
                        onMove = { newDate -> onMove(task, newDate) },
                        onDelete = { onDelete(task) },
                    )
                }
            }
        }
    }
}

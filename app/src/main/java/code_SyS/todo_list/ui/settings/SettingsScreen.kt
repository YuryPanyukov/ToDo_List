package code_SyS.todo_list.ui.settings

import android.content.Context
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import code_SyS.todo_list.data.AppPrefs
import code_SyS.todo_list.data.TaskBackup
import code_SyS.todo_list.data.TaskRepository
import code_SyS.todo_list.data.WidgetTheme
import code_SyS.todo_list.ui.theme.customShapes
import code_SyS.todo_list.widget.TodoWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Экран настроек: повторный онбординг, тема виджета, экспорт/импорт и сведения о приложении.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    repository: TaskRepository,
    onBack: () -> Unit,
    onShowOnboarding: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val version = remember { appVersion(context) }
    var widgetTheme by remember { mutableStateOf(prefs.widgetTheme) }

    fun applyWidgetTheme(theme: WidgetTheme) {
        widgetTheme = theme
        prefs.widgetTheme = theme
        scope.launch {
            runCatching { TodoWidget().updateAll(context) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    val tasks = repository.exportTasks()
                    val json = TaskBackup.encode(tasks)
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(json.toByteArray())
                    } ?: error("Не удалось открыть файл")
                    tasks.size
                }
                snackbarHostState.showSnackbar("Экспортировано дел: $count")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Ошибка экспорта: ${e.message ?: "неизвестно"}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: error("Не удалось открыть файл")
                    val tasks = TaskBackup.decode(raw)
                    repository.importTasks(tasks)
                    tasks.size
                }
                snackbarHostState.showSnackbar("Импортировано дел: $count")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Ошибка импорта: ${e.message ?: "неизвестно"}")
            }
        }
    }

    Scaffold(
        containerColor = colors.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.surface,
                    titleContentColor = colors.onSurface,
                    navigationIconContentColor = colors.onSurfaceVariant,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            SettingsSectionTitle("Знакомство")
            SettingsRow(
                icon = Icons.Filled.TipsAndUpdates,
                title = "Посмотреть знакомство снова",
                subtitle = "Пять экранов о календаре, делах и виджете",
                onClick = onShowOnboarding,
            )

            SettingsSectionTitle("Виджет")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WidgetTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = widgetTheme == theme,
                        onClick = { applyWidgetTheme(theme) },
                        label = { Text(theme.label) },
                    )
                }
            }
            Text(
                text = "Тема виджета на рабочем столе. «Системная» повторяет тёмную тему телефона.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )

            SettingsSectionTitle("Данные")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsRow(
                    icon = Icons.Filled.Upload,
                    title = "Экспорт дел",
                    subtitle = "Сохранить JSON-файл с делами",
                    onClick = { exportLauncher.launch("todo-backup-${LocalDate.now()}.json") },
                )
                SettingsRow(
                    icon = Icons.Filled.Download,
                    title = "Импорт дел",
                    subtitle = "Добавить дела из JSON-файла",
                    onClick = { importLauncher.launch(arrayOf("application/json")) },
                )
            }

            SettingsSectionTitle("О приложении")
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "Список дел",
                subtitle = version,
                onClick = null,
            )

            Text(
                text = "Мягкий планер: календарь, дела и интерактивный виджет.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.customShapes.taskCard)
            .background(colors.surfaceVariant)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

/** «Версия 1.0» из манифеста; при любой ошибке — просто «1.0». */
private fun appVersion(context: Context): String = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    "Версия ${info.versionName ?: "1.0"}"
}.getOrDefault("Версия 1.0")

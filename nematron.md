
<details>
<summary>🛠 1. Функции, которые стоит добавить</summary>

Разбито на три волны: что нужно сразу, что в следующем релизе и что для долгосрочного роста.

### 🔴 Must-have (ближайшие 1–2 спринта)

| Функция | Зачем | Пример реализации |
|---|---|---|
| **Режим «День» (`ViewMode.DAY`)** | Пользователь просит день, неделя и месяц. Сейчас только месяц/неделя. | Расписание по часам или список на сутки с блоком времени. |
| **Напоминания по времени** | Дело со временем бесполезно, если о нём можно забыть. | `WorkManager` + `NotificationChannel`, отсрочка на 15 мин / 1 час. |
| **Повторяющиеся задачи** | Ежедневная зарядка, еженедельный звонок маме и т.д. | Поле `repeatType` (none/daily/weekly/monthly) + генерация задач на неделю вперёд. |
| **Поиск по делам** | С ростом списка найти дело сложно. | `SearchBar` поверх календаря, фильтрация `title` / `description`. |
| **Экспорт / резервная копия** | Пользователи боятся потерять данные при смене телефона. | Экспорт в JSON/CSV, сохранение в папку Documents или Google Drive. |
| **Тёмная тема виджета** | Сейчас виджет только светлый, ноシステム может быть тёмной. | `WidgetColors` светлая/тёмная/системная, выбор в настройках виджета. |

### 🟡 Nice-to-have (следующий релиз)

| Функция | Зачем |
|---|---|
| **Подзадачи / чек-лист** | Большое дело разделяется на мелкие шаги. |
| **Теги и категории** | «Работа», «Личное», «Покупки» — с цветной точкой. |
| **Шаблоны дел** | «Утренняя рутина», «Уборка квартиры» — одно нажатие. |
| **Статистика продуктивности** | Кольцевая диаграмма выполнено/не выполнено за неделю. |
| **Достижения (gamification)** | «5 дней подряд всё выполнено», «100 дел сделано». |
| **Фокус-таймер (Pomodoro)** | Запустить таймер на дело прямо из карточки. |

### 🟢 Долгосрочно

- Совместные списки (общая доска с подругой/партнёром).
- Голосовой ввод дела («Напомни купить цветы в 18:00»).
- Импорт из календаря Google / Apple.
- Виджет 4×4 с графиком на день.

---

</details>

<details>
<summary>🚨 2. Исправление критических проблем</summary>

Вот конкретные патчи для пяти проблем из твоего аудита (§15).

### Проблема 1: Утечка подписок в `CalendarViewModel`

Старые `launch` не отменяются при переключении месяца — данные перезаписываются устаревшими коллекторами.

**Исправление:**

```kotlin
class CalendarViewModel(private val repository: TaskRepository) : ViewModel() {

    private var tasksJob: Job? = null

    private val _uiState = MutableStateFlow<CalendarState>(CalendarState.Loading)
    val uiState: StateFlow<CalendarState> = _uiState.asStateFlow()

    fun observeTasks(start: LocalDate, end: LocalDate, hideDone: Boolean) {
        // отменяем предыдущую подписку
        tasksJob?.cancel()

        tasksJob = viewModelScope.launch {
            repository.observeBetween(start, end).collect { tasks ->
                val filtered = if (hideDone) tasks.filter { !it.isDone } else tasks
                _uiState.update { state ->
                    state.copy(tasksByDate = groupByDate(filtered))
                }
            }
        }
    }

    override fun onCleared() {
        tasksJob?.cancel()
        super.onCleared()
    }
}
```

### Проблема 2: Обновление виджета блокирует UI-поток

`runBlocking` + `Handler` на главном потоке вызывают подтормаживания.

**Исправление:**

```kotlin
private fun notifyWidgets(context: Context) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            // рендер виджета — в фоне, результат — на UI-поток только если нужно
            withContext(Dispatchers.Main) {
                TodoWidget().updateAll(context)
            }
        } catch (e: Exception) {
            // не роняем приложение, пишем в лог
        }
    }
}
```

Ещё лучше — периодическое обновление виджета вынести в `WorkManager`, а не вызывать synchronously при каждом изменении задачи.

### Проблема 3: Двойная фильтрация «скрыть выполненные»

Фильтрация происходит и в ViewModel, и на экране. Счётчики расходятся.

**Правило:** фильтруем **один раз** — в `ViewModel` (или `Repository`). На экране отображаем уже готовый список, а текст «Все дела выполнено» выводим, если список пуст и `hideDone == true`.

```kotlin
// В ViewModel
val filteredTasks = tasksByDate.values
    .flatMap { it }
    .filter { if (hideDone) !it.isDone else true }

// На экране DayDetailScreen
if (viewModel.filteredTasks.isEmpty() && viewModel.hideDone) {
    showEmptyState("Все дела выполнены 🎉")
} else {
    showList(viewModel.filteredTasks)
}
```

### Проблема 4: Сдвиг месяца всегда ставит 1-е число

Теряется контекст: пользователь листает с 15 января на 1 февраля вместо 15 февраля.

**Исправление:**

```kotlin
fun nextMonth() {
    val newMonth = selectedDate.plusMonths(1)
    val lastDay = newMonth.lengthOfMonth()
    val safeDay = minOf(selectedDate.dayOfMonth, lastDay)
    selectedDate = LocalDate.of(newMonth.year, newMonth.month, safeDay)
    loadTasks()
}

fun previousMonth() {
    val newMonth = selectedDate.minusMonths(1)
    val lastDay = newMonth.lengthOfMonth()
    val safeDay = minOf(selectedDate.dayOfMonth, lastDay)
    selectedDate = LocalDate.of(newMonth.year, newMonth.month, safeDay)
    loadTasks()
}
```

### Проблема 5: Релиз без подписи, R8 выключен, `.gitignore`

**build.gradle.kts (release):**

```kotlin
android {
    signingConfigs {
        create("release") {
            // подставь свои значения или используйте переменные окружения
            storeFile = file("keystore/release.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("KEY_ALIAS") ?: ""
            keyPassword = System.getenv("KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }
}
```

**`.gitignore` — добавь:**

```
.emulator.log
.idea/
*.iml
.gradle/
build/
app/release/*.apk
```

---

</details>

<details>
<summary>🎨 3. Визуальная кастомизация под каждого пользователя</summary>

Приложение для женской аудитории выигрывает от персонализации. Предлагаю добавить экран **«Мой стиль»** в настройках с следующими возможностями:

### 1. Цветовые пресеты (темы)
Готовые палитры с названием и Preview:

| Пресет | Primary | Secondary | AccentDone | AccentPriority |
|---|---|---|---|---|
| Розовый рассвет | `#C86B85` | `#F4D39E` | `#A8C5BA` | `#E8A87C` |
| Шалфейный сад | `#A8C5BA` | `#C86B85` | `#F4D39E` | `#6FA86F` |
| Лавандовый вечер | `#B39DDB` | `#C86B85` | `#F4D39E` | `#9575CD` |
| Мятный утренник | `#80CBC4` | `#A8C5BA` | `#FFF9C4` | `#4DB6AC` |
| Персиковый закат | `#FFCC80` | `#C86B85` | `#A8C5BA` | `#FF7043` |

Каждый пресет определяет:
- `colorPrimary` — кнопки FAB, активные чекбоксы.
- `colorSecondary` — заголовки, индикаторы приоритета.
- `surface` — фон карточек, нижние листы.
- `onSurface` — цвет текста.

### 2. Кастомный акцентный цвет
Цветопicker (или круглый селектор из 8–10 цветов) для override любого пресета. Сохраняется в `AppPrefs` как `accent_color_hex`.

### 3. Шрифты и размер
- `Playfair Display` (заголовки)
- `Nunito Sans` (основной текст)
- `Системный sans-serif` (для тех, кто не любит декоративные шрифты)
- Размер шрифта: Маленький / Средний / Крупный (передаётся в `LocalTextStyle` через `fontScale`).

### 4. Фоновые иллюстрации для пустых состояний
Вместо сухого текста «Свободный день» — маленькая анимация/иллюстрация:
- чашка чая с паром,
- цветок,
- облако,
- звёздочки.
Пользователь выбирает предпочтительный набор иллюстраций.

### 5. Тема виджета
Светлая / Тёмная / По системной настройке. Цвета виджета синхронизируются с основной темой приложения.

### 6. Иконки категорий
Если добавите теги — пусть пользователь сам назначает цвет и эмодзи/векторную иконку категории.

### Где хранить
В `AppPrefs`:
- `selected_theme_id` (Int)
- `accent_color_hex` (String?)
- `font_scale` (Float)
- `widget_theme` (String: light/dark/system)
- `empty_state_illustration` (String)

---

</details>

<details>
<summary>🧪 4. Стратегия тестирования проекта</summary>

### 1. Unit-тесты (JUnit + MockK + Test Coroutines)

| Что тестировать | Инструмент | Пример |
|---|---|---|
| `Task`, `Priority`, `DateUtils` | JUnit | `TaskDomainTest` (уже есть) — расширить на `repeatType`, валидацию `title`. |
| `TaskRepository` | In-memory Room + JUnit | `addTask` сохраняет корректно, `toggleDone` инвертирует флаг, `moveTask` меняет дату. |
| `CalendarViewModel` | `runTest` + Fake Repository | Переключение месяца обновляет `uiState`, скрытие выполненных фильтрует список, подписки отменяются. |
| `DayDetailScreen` логика | JUnit | Подсчёт «Осталось: N», перенос дела меняет секцию. |

### 2. Инструментальные UI-тесты (Compose Test Rule)

```kotlin
@RunWith(AndroidJUnit4::class)
class CalendarScreenTest {

    @get:Rule(val rule = createComposeRule())

    @Test
    fun click_day_opens_day_detail() {
        composeRule.setContent {
            TodoTheme { CalendarScreen(...) }
        }

        composeRule.onNodeWithText("15").click()
        composeRule.onNodeWithContentDescription("day_detail_2026-12-15").assertExists()
    }

    @Test
    fun add_new_task_via_fab() {
        composeRule.onNodeWithContentDescription("fab_add_task").click()
        composeRule.onNodeWithText("Новое дело").assertIsDisplayed()
    }
}
```

Тестируй:
- Навигацию `calendar → day_detail/{date}`.
- Добавление дела через FAB → редактор → появление в календаре (точка-индикатор).
- Drag & Drop перестановки в `DayDetailScreen`.
- Отметка выполнения чекбоксом → дело уходит в секцию «Выполненные».

### 3. Тесты виджета (Glance)

Уже есть `TodoWidgetStateTest`. Расширь:
- Проверка независимости двух экземпляров виджета (разные даты).
- Клик по чекбоксу в виджете → задача меняется в БД.
- Стрелки ‹ › переключают дату в экземпляре виджета.

```kotlin
// Пример с Robolectric или на эмуляторе
val remoteViews = TodoWidget().provideGlance(...)
assertEquals("15 дек", remoteViews.getText(R.id.widget_date))
```

### 4. Тесты базы данных (Room)

- **Миграция:** `MigrationTestHelper` — проверка перехода с версии 1 на 2 (если добавишь поля).
- **Конкурентный доступ:** одновременный `insert` + `update` не должен вызывать `SQLiteException`.
- **Транзакции:** `moveTask` и `reorderTasks` обёрнуты в `@Transaction`.

### 5. Доступность (Accessibility)

- TalkBack: все элементы имеют `contentDescription`, последовательность обхода логична.
- Контрастность текста на фоне поверхности — проверка по WCAG AA (минимум 4.5:1 для обычного текста).
- Размер целевых зон (≥ 48 dp) для кнопок и чекбоксов.

### 6. Сcreenshot / Golden-тесты

Используйте [compose-screenshot](https://github.com/takahirom/compose-screenshot) или аналоги для ключевых экранов:
- Главный календарь (месяц).
- Экран дня с делами.
- Редактор задачи (открыт/закрыт).
- Онбординг (первая и последняя страница).

### 7. CI/CD

GitHub Actions:
- При каждом PR: `./gradlew :app:testDebugUnitTest` — блокирует слияние при падении.
- Раз в сутки: инструментальные тесты на эмуляторе (Firebase Test Lab или `actions/setup-android`).

---

</details>

<details>
<summary>🗄 5. Проверка корректности хранения данных в БД</summary>

Посмотрел на твою схему `TaskEntity`. Вот разбор и рекомендации.

### ✅ Что сделано правильно

| Поле | Оценка | Комментарий |
|---|---|---|
| `id` INTEGER PRIMARY KEY AUTOINCREMENT | ✅ | Стандарт Room. |
| `title` TEXT NOT NULL | ✅ | Обязательное поле. |
| `description` TEXT DEFAULT "" | ✅ | Безопасное значение по умолчанию. |
| `dateMillis` INTEGER | ⚠️ | Удобно для группировки, но see below. |
| `timeMillis` INTEGER? | ✅ | Nullable, время опционально. |
| `isDone` INTEGER DEFAULT 0 | ✅ | 0/1 для boolean. |
| `priority` INTEGER DEFAULT 0 | ✅ | Enum маппится в Int. |
| `sortOrder` REAL | ✅ | Float для 드래г-сортировки. |
| `createdAt`, `updatedAt` INTEGER | ✅ | Служебные метки. |

### ⚠️ Потенциальные проблемы

#### 1. Часовой пояс и `dateMillis`
Ты храните `dateMillis` как начало дня в **локальном часовом поясе**. Если пользователь перелетает в другой часовой пояс, все задачи могут «перепрыгнуть» на соседние даты.

**Рекомендация:** храните `dateMillis` как **начало дня в UTC**, а конвертацию в локальную дату делайте только для отображения.

```kotlin
// TypeConverter для LocalDate
@TypeConverter
fun localDateToMillis(date: LocalDate?): Long? =
    date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()

@TypeConverter
fun millisToLocalDate(millis: Long?): LocalDate? =
    millis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
```

#### 2. Индексы
Текущие индексы:
- `dateMillis` — ✅ для дневных запросов.
- `(isDone, dateMillis)` — ✅ для фильтрации «скрыть выполненные».
- `(sortOrder, dateMillis)` — ✅ для сортировки внутри дня.

**Чего не хватает:**
- Если добавишь поиск по `title` — нужен индекс или полнотекстовый поиск (FTS3/FTS4), но пока можно без него.
- Если добавишь `categoryId` или `reminderTime` — добавь отдельный индекс.

#### 3. Точность `sortOrder` (Float)
При множественных перетаскиваниях `Float` может потерять точность после 100+ операций. 

**Рекомендация:** используй `Int` с шагом 1000 (`sortOrder = prevSort + 1000`) или периодически нормализуй порядок (`1, 2, 3...`).

#### 4. Транзакции
`moveTask` (смена даты + `sortOrder`) и `reorderTasks` (обновление порядка для N задач) должны быть в `@Transaction`, иначе при частичном сбое данные разойдутся.

```kotlin
@Transaction
fun moveTask(taskId: Long, newDateMillis: Long) {
    // обновить дату и sortOrder в одной транзакции
}

@Transaction
fun reorderTasks(taskIds: List<Long>) {
    // обновить sortOrder для всех задач дня
}
```

#### 5. Резервное копирование
У тебя уже есть `backup_rules.xml` и `data_extraction_rules.xml`, исключающие `todo.db` и prefs — ✅ это правильно для локального приложения без аккаунта.

#### 6. Валидация на уровне БД
Добавь `NOT NULL` ограничения и `DEFAULT` значения там, где это важно:

```kotlin
@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["dateMillis"]),
        Index(value = ["isDone", "dateMillis"]),
        Index(value = ["sortOrder", "dateMillis"])
    ]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String = "",
    @ColumnInfo(name = "dateMillis") val dateMillis: Long,
    @ColumnInfo(name = "timeMillis") val timeMillis: Long? = null,
    @ColumnInfo(name = "isDone") val isDone: Boolean = false,
    @ColumnInfo(name = "priority") val priority: Int = 0,
    @ColumnInfo(name = "sortOrder") val sortOrder: Float = 0f,
    @ColumnInfo(name = "createdAt") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updatedAt") val updatedAt: Long = System.currentTimeMillis()
)
```

### 📋 Чеклист перед релизом

- [ ] Проверить, что `dateMillis` не «плывёт» при смене часового пояса.
- [ ] Добавить `@Transaction` в `moveTask` и `reorderTasks`.
- [ ] Протестировать миграцию Room с версии 1 на 2 (если добавишь новые поля).
- [ ] Убедиться, что `sortOrder` не дублируется после массового перетаскивания.
- [ ] Проверить, что при удалении задачи виджета не остаётся «мёртвых» ссылок (Room с CASCADE или ручная очистка).

---

</details>

---
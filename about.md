# 📋 Todo List — Описание приложения

## Общая информация

| Параметр | Значение |
|---|---|
| **Название** | Список дел (Task List) |
| **Пакет** | `code_SyS.todo_list` |
| **Минимальная версия Android** | API 24 (Android 7.0) |
| **Целевая версия** | API 37 (Android 15) |
| **Язык** | Kotlin 2.2.10, JVM target 11 |
| **Архитектура** | MVVM + MVI (sealed interfaces) |
| **Язык интерфейса** | Русский (полная локализация) |
| **Слоган** | «Мягкий планер для ваших дней» |

---

## Технологический стек

| Слой | Технология |
|---|---|
| **UI** | Jetpack Compose + Material 3 (Compose BOM 2026.02.01) |
| **Навигация** | Navigation Compose 2.10.2 |
| **База данных** | Room 2.8.5 + KSP 2.2.10-2.0.2 |
| **Виджет** | Jetpack Glance 1.1.1 (AppWidget) |
| **Фоновая работа** | WorkManager 2.12.0 |
| **Асинхронность** | Kotlin Coroutines + Flow |
| **Управление состоянием** | StateFlow + sealed interface (MVI) |
| **Splash Screen** | androidx.core:core-splashscreen 1.2.0 |
| **Настройки** | SharedPreferences + Glance Preferences (DataStore) |
| **Экспорт данных** | JSON (org.json) через Storage Access Framework |

---

## Архитектура приложения

```
app/src/main/java/code_SyS/todo_list/
├── MainActivity.kt              # Точка входа, Splash, ViewModel Factory
├── data/                        # Слой данных
│   ├── TodoApp.kt               # Application-класс, ленивая DI
│   ├── AppPrefs.kt              # SharedPreferences: онбординг, тема виджета
│   ├── WidgetTheme.kt           # Enum: SYSTEM / LIGHT / DARK
│   ├── TaskRepository.kt        # Единая точка CRUD + виджет + напоминания
│   ├── TaskBackup.kt            # JSON экспорт/импорт
│   └── local/
│       ├── TodoDatabase.kt      # Room singleton, версия 2
│       ├── TaskDao.kt           # DAO с Flow-запросами
│       └── TaskEntity.kt        # Room @Entity
├── domain/                      # Чистый доменный слой (без Android)
│   ├── Task.kt                  # Доменная модель + маппинг + поиск
│   ├── Priority.kt              # LOW / MEDIUM / HIGH с цветами
│   ├── RepeatType.kt            # NONE / DAILY / WEEKLY / MONTHLY
│   └── RepeatSchedule.kt        # Генерация будущих копий
├── widget/                      # Виджет на домашнем экране
│   ├── TodoWidget.kt            # GlanceAppWidget 4×2
│   ├── WidgetPrefs.kt           # Состояние на каждый экземпляр
│   └── WidgetActions.kt         # ActionCallbacks (toggle, shift, reset, hide)
├── reminders/                   # Временные уведомления
│   ├── TaskReminders.kt         # Channel + WorkManager
│   ├── ReminderWorker.kt        # Worker для проверок и уведомлений
│   └── SnoozeReminderReceiver.kt # BroadcastReceiver для «Напомнить позже»
└── ui/
    ├── AppRoot.kt               # Управление стадиями: START → ONBOARDING → MAIN
    ├── start/StartScreen.kt     # Стартовый экран с анимацией
    ├── onboarding/OnboardingScreen.kt  # 5 страниц HorizontalPager
    ├── navigation/AppNavHost.kt # Граф навигации
    ├── calendar/
    │   ├── CalendarScreen.kt    # Главное представление (Month/Week/Day)
    │   ├── CalendarViewModel.kt # StateFlow<CalendarState>
    │   ├── CalendarState.kt     # Success/Loading/Error + ViewMode + Events
    │   └── components/
    │       ├── CalendarGrid.kt  # MonthGrid, WeekStrip, DayCell
    │       ├── TaskCard.kt      # Переиспользуемая карточка задачи
    │       ├── TaskEditorSheet.kt # ModalBottomSheet для добавления/редактирования
    │       ├── DaySchedule.kt   # Режим расписания дня
    │       └── AppDatePickerDialog.kt # Обёртка Material 3 DatePicker
    ├── daydetail/DayDetailScreen.kt # Полный экран дня с Drag & Drop
    ├── settings/SettingsScreen.kt   # Онбординг, тема виджета, экспорт/импорт
    └── theme/
        ├── Color.kt             # Палитра Muted Rose / Sage / Warm Sand
        ├── Theme.kt             # TodoAppTheme + CustomShapes + Dynamic Color
        ├── Type.kt              # Playfair Display + Nunito Sans
        └── Motion.kt            # AppMotion.bouncy() и AppMotion.smooth()
```

### Паттерн управления состоянием: MVVM + MVI

- **State** — `sealed interface CalendarState` с вариантами `Success`, `Loading`, `Error`
- **Events** — `sealed interface CalendarEvent` — все действия пользователя
- **ViewModel** — `CalendarViewModel` — единый для всех экранов навигации
- **Repository** — `TaskRepository` — единственная точка доступа к данным

---

## Основные функции

### 1. Три режима просмотра
Переключение через сегментированные кнопки: **День**, **Неделя**, **Месяц**.
- **Месяц** — сетка с мини-индикаторами задач
- **Неделя** — список задач по дням недели
- **День** — расписание по времени с точками-маркерами

### 2. CRUD задач
- **Создание** — через ModalBottomSheet с полями: заголовок, описание, дата, время, приоритет, повтор
- **Редактирование** — тап на карточку открывает тот же редактор
- **Удаление** — через контекстное меню карточки
- **Завершение** — чекбокс с анимацией

### 3. Повторяющиеся задачи
При создании генерируются будущие копии:
| Тип | Количество копий |
|---|---|
| Ежедневно (DAILY) | 7 |
| Еженедельно (WEEKLY) | 4 |
| Ежемесячно (MONTHLY) | 3 |

Копии материализуются в БД при создании, а не вычисляются на лету.

### 4. Временные напоминания
- WorkManager планирует уведомления на время задачи
- Кнопки «Напомнить позже»: **15 минут** / **1 час**
- Канал уведомлений создаётся при первом запуске

### 5. Drag & Drop сортировка
На экране детального дня: долгое нажатие + перетаскивание для изменения порядка задач.

### 6. Поиск
Полнотекстовый поиск по заголовку и описанию всех задач. Debounce 200 мс, регистронезависимый.

### 7. Экспорт / Импорт данных
JSON-бэкап через Storage Access Framework (SAF). Полная круговая сериализация.

### 8. Виджет на домашнем экране (4×2)
- Показывает задачи на выбранный день
- Переключение дней (← / →)
- Чекбокс для завершения
- Кнопка скрытия выполненных
- Кнопка «Добавить задачу» — открывает приложение
- **Независимое состояние** для каждого экземпляра виджета

### 9. Онбординг
5-страничный тур по приложению при первом запуске. Повторно доступен из настроек.

### 10. Shared Element Transition
Плавный переход от ячейки календаря к значку дня на экране деталей.

---

## Хранение данных

### Room Database (`todo.db`)
- SQLite-backed хранилище
- `TaskEntity` — дата/время как UTC epoch milliseconds
- Индексы: `dateMillis`, `(isDone, dateMillis)`, `(sortOrder, dateMillis)`
- Миграция v1 → v2: добавлена колонка `repeatType`
- Desugaring `java.time` для совместимости с API 24

### SharedPreferences (`app_prefs`)
- Флаг завершения онбординга
- Тема виджета (SYSTEM/LIGHT/DARK)

### Glance Preferences (DataStore)
- Состояние на каждый экземпляр виджета: выбранная дата (ISO), скрыть выполненные

### JSON Export/Import
- Круговая сериализация через `org.json`

---

## Дизайн-система

### Палитра «Muted Rose / Sage / Warm Sand»

| Роль | Light | Dark |
|---|---|---|
| **Primary** | `#C86B85` (Muted Rose) | `#E8A8C0` |
| **Secondary** | `#A8C5BA` (Sage Green) | `#8AB3A0` |
| **Tertiary** | `#F4D39E` (Warm Sand) | `#D4B88A` |
| **Surface** | `#FFFEF7` (Cream White) | `#1E1D1B` (Cocoa) |
| **Dynamic Color** | Material You на API 31+ с переключателем |

### Типографика
| Роль | Шрифт |
|---|---|
| **Заголовки** | Playfair Display (serif) |
| **Тело / UI** | Nunito Sans (rounded sans, 4 начертания) |

### Формы (CustomShapes)
| Элемент | Скругление |
|---|---|
| Карточки задач | 24dp |
| FAB | 28dp |
| Bottom Sheet | 28dp (сверху) |
| Chips | 100dp (pill) |
| Ячейки календаря | 16dp |

### Анимации
| Эффект | Описание |
|---|---|
| `AppMotion.bouncy()` | Spring с отскоком (появление FAB, модальных окон) |
| `AppMotion.smooth()` | Spring без отскока (переходы размеров) |
| Staggered appearance | Каскадное появление элементов (55мс на элемент, первые 10) |
| Shared Element Transition | Календарная ячейка → значок дня |
| Drag scale + shadow | Масштаб и тень при перетаскивании |

---

## Ключевые компоненты

### MainActivity
- Single activity архитектура
- Edge-to-edge режим
- Splash Screen устанавливается до `super.onCreate()`

### CalendarViewModel
- Управляет всем UI-состоянием через `StateFlow<CalendarState>`
- Обрабатывает `CalendarEvent` — все действия пользователя
- Управляет оверлеем редактора задач
- Поиск с debounce
- CRUD-операции делегируются Repository
- Подписка отменяется в `onCleared` для предотвращения утечек

### CalendarState
```kotlin
sealed interface CalendarState {
    data class Success(
        val currentMonth: YearMonth,
        val selectedDate: LocalDate,
        val tasksByDate: Map<Long, List<Task>>,
        val viewMode: ViewMode,
        val hideDone: Boolean,
        val searchQuery: String
    ) : CalendarState
    data object Loading : CalendarState
    data class Error(val message: String) : CalendarState
}
```
- `visibleTasksByDate` — вычисляемое свойство, фильтрует выполненные при `hideDone = true`

### CalendarEvent
```kotlin
sealed interface CalendarEvent {
    data class OnDateSelected(val date: LocalDate) : CalendarEvent
    data class OnMonthShift(val offset: Int) : CalendarEvent
    data class OnViewModeChanged(val mode: ViewMode) : CalendarEvent
    data class OnToggleTask(val task: Task) : CalendarEvent
    data class OnDeleteTask(val task: Task) : CalendarEvent
    data class OnReorderTasks(val tasks: List<Task>) : CalendarEvent
    data class OnSearchQueryChanged(val query: String) : CalendarEvent
    data class OnToggleHideDone(val hideDone: Boolean) : CalendarEvent
    data class OnAddTask(val task: Task) : CalendarEvent
    data class OnEditTask(val task: Task) : CalendarEvent
    data object DismissEditor : CalendarEvent
}
```

### TaskRepository
- Единственная точка доступа к задачам
- После каждой мутации — debounced обновление виджета (350мс coalesce)
- Генерация повторяющихся задач
- Планирование/отмена напоминаний

---

## Стадии запуска (AppRoot)

```
START (Splash)
    ↓
ONBOARDING? (да → OnboardingScreen)
    ↓
MAIN (CalendarScreen → NavHost)
```

---

## Паттерны и соглашения

1. **MVI-style state management** — sealed interface State, sealed interface Events
2. **Единый ViewModel** — `CalendarViewModel` общий для всех экранов навигации
3. **Оверлей редактора** — `TaskEditorSheet` рендерится поверх навигации, а не как отдельный destination
4. **Repository как единственная точка** — все мутации через `TaskRepository`
5. **Debounced widget updates** — 350мс coalesce предотвращает избыточные перерисовки
6. **Lifecycle подписок** — `tasksJob` отменяется при каждом повторном наблюдении
7. **Сохранение дня при смене месяца** — `selectedDate.plusMonths()` автоматически корректирует (например, 31 января → 28 февраля)
8. **Материализация повторов** — будущие копии генерируются при создании задачи
9. **Независимое состояние виджета** — каждый экземпляр имеет свой `selectedDate` и `hideDone`
10. **Ручная DI без фреймворков** — ленивая инициализация через `TodoApp.repository`

---

## Тестирование

| Тип | Количество | Описание |
|---|---|---|
| **Unit-тесты** | 19 | Domain, State, RepeatSchedule, Backup, Unit |
| **Instrumented** | 1 | Тест виджета (требует устройства/эмулятора) |
| **Пример** | 1 | Boilerplate |

### Покрытие тестов
- `TaskDomainTest` — маппинг, trim, приоритет, повтор, поиск
- `CalendarStateTest` — видимость/счётчики при hideDone
- `RepeatScheduleTest` — будущие даты
- `TaskBackupTest` — JSON round-trip

---

## Структура проекта

```
ToDo_List/
├── app/
│   ├── build.gradle.kts           # Зависимости, конфигурация
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── java/code_SyS/todo_list/
│   │   ├── res/                   # Layouts, strings, themes, fonts
│   │   └── assets/
│   └── src/test/                  # Unit-тесты
├── build.gradle.kts               # Project-level
├── settings.gradle.kts
├── gradle/libs.versions.toml      # Version catalog
├── README.md                      # Обзор фич, стек, архитектура
├── TODO.md                        # Бэклог (P0-P3)
├── about.md                       # ← Этот файл
└── ...
```

---

## Совместимость

- **Min SDK**: 24 (Android 7.0) — Nougat
- **Target SDK**: 37 (Android 15)
- **Dynamic Color**: Material You на API 31+ с toggle-флагом
- **Desugaring**: `java.time` для работы дат на всех API

---

*Файл сгенерирован на основе анализа исходного кода проекта.*
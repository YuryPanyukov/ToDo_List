# 🧠 GigaMind — Анализ проекта ToDo_List

> Дата анализа: 2026-10-06
> Чеклист и структура синхронизированы с кодом: 2026-10-07

---

## 📐 Архитектура

**Реальная структура (single-module):**
```
app/
├── domain/          ← Task, Priority
├── data/            ← TaskRepository, AppPrefs(SharedPreferences), TodoApp(Application), local/ (Room)
├── ui/
│   ├── AppRoot.kt   ← стадии START / ONBOARDING / MAIN (Crossfade)
│   ├── start/       ← StartScreen (splash)
│   ├── onboarding/  ← OnboardingScreen (5 страниц)
│   ├── navigation/  ← AppNavHost (маршруты calendar / settings / day_detail/{date})
│   ├── calendar/    ← ViewModel, State, Screen
│   │   └── components/ ← TaskCard, TaskEditorSheet, CalendarGrid
│   ├── daydetail/   ← DayDetailScreen (полный экран дня)
│   ├── settings/    ← SettingsScreen
│   └── theme/       ← Colors, Typography, Shapes, Motion
└── widget/          ← Glance виджет (TodoWidget, WidgetPrefs, WidgetActions)
```

**Стек:** Kotlin, Jetpack Compose, Material 3, Room, Glance, Coroutines + Flow, KSP.
**Min SDK:** 24, **Target/Compile:** 37.

---

## 🇷🇺 Русский язык — 10/10

Русский язык интегрирован глубоко и последовательно:

- **UI-строки:** «Новое дело», «Свободный день 🌿», «Скрыть выполненные», «Перенести на другой день», «Введите название дела»
- **Приоритеты:** «Низкий», «Средний», «Высокий»
- **Локализация дат:** `Locale.forLanguageTag("ru")` — месяцы, дни недели, полные форматы (`d MMMM, EEEE`)
- **Weekday labels:** `DayOfWeek.entries.map { ... Locale("ru") }`
- **Комментарии в коде:** «Единая точка доступа к задачам», «Начало дня (локальная зона)»
- **Тесты:** «Не удалось привязать виджет A», «A должен показывать дату через 5 дней»
- **Документация:** `main_mind.md` и `TODO.md` — полноценные ТЗ на русском

**Нюанс:** `import java.time.format.TextStyle as JavaTextStyle` — алиас нужен, чтобы не столкнуться с `androidx.compose.ui.text.TextStyle`, но имя «JavaTextStyle» вводит в заблуждение.

---

## 🔗 Связность — 8.5/10

### ✅ Сильные стороны

1. **Data Flow** — чёткий однонаправленный поток:
   `Room → Repository → ViewModel → State → Screen`
   Flow из DAO → map → StateFlow в ViewModel → collectAsState в Compose.

2. **Domain ↔ Data** — `Task.fromEntity()` мэппит `TaskEntity` в `Task`. `Task.startOfDayMillis()` используется и в домене, и в репозитории.

3. **Widget ↔ App** — виджет использует тот же `TodoApp.repository` и те же сущности. При мутации данных `Repository.notifyWidgets()` обновляет все виджеты.

4. **State Management** — единая sealed interface `CalendarState` (Success/Loading/Error). События через `CalendarEvent`. UI-события (snackbar) через `CalendarUiEvent`.

5. **Theme System** — `CustomShapes` через `CompositionLocal`, применяется в Compose-экране.

6. **DI** — ручной, но аккуратный: `TodoApp.repository` (lazy), `CalendarViewModelFactory` в `MainActivity`.

### ⚠️ Зоны для улучшения

1. **Нет интерфейса репозитория** — `TaskRepository` — конкретный класс, а не интерфейс. Нарушает Clean Architecture принцип зависимости от абстракций.

2. **Меню верхней панели неполное** — `Navigation Compose` уже подключён и экран настроек есть, но из §6 не хватает «Синхронизации» и остальных пунктов меню.

3. **Нет DI-фреймворка** — `CalendarViewModelFactory` вручную. В spec рекомендованы Koin/Hilt.

4. **Цветовое дублирование** — `WidgetColors` в `TodoWidget.kt` дублирует `LightColors`/`DarkColors` из `Color.kt`. Известное ограничение Glance.

5. **Типографика не соответствует spec** — в `main_mind.md` указаны `Playfair Display` и `Nunito Sans`, но в коде используются системные `FontFamily.Serif` и `FontFamily.SansSerif`.

6. ~~**CalendarGrid.kt** — `weekdayLabels` вычисляется при каждой рекомпозиции (не memoized).~~ Закрыто: вынесено в top-level `private val`, считается один раз.

7. ~~**observeBetween** (`data/TaskRepository.kt`) — `fromEntity` вызывался дважды для каждой задачи.~~ Закрыто: сначала маппинг (`entities.map(Task::fromEntity)`), затем `groupBy(Task::date)` — один вызов на запись.
8. ~~**AppPrefs.kt** — абстрактный класс с дублирующимися методами и нерабочим мок-контекстом.~~ Закрыто: упрощено до `class AppPrefs(context: Context)`, удалены дубли.
9. ~~**TaskDomainTest** — не существовал.~~ Закрыто: добавлен с 6 тестами для проверки доменной логики.
10. ~~**Task.fromEntity** — не делал trim для title/description.~~ Закрыто: добавлен `trim()` для обеих строк.

---

## 📊 Сводная оценка

| Критерий | Оценка | Комментарий |
|----------|--------|-------------|
| Русский язык | 10/10 | Полная, естественная локализация UI, дат, комментариев |
| Архитектурная связность | 8/10 | Чёткий MVI-паттерн, но нет интерфейсов репозитория |
| Связь Widget ↔ App | 9/10 | Единый репозиторий, автообновление виджетов |
| Соответствие spec | 7/10 | Реализовано ~40% из main_mind.md (ядро — CRUD, виджет) |
| Покрытие тестами | 6.5/10 | 7 unit-тестов пройдены, widget-тест требует устройство |
| Качество кода | 8/10 | Чистый Kotlin, Coroutines, Flow, Compose |

> Оценки — срез на 2026-10-07. Что уже сделано с тех пор — в чеклисте ниже.

---

## 📝 TODO (синхронизировано с `TODO.md`, 2026-10-07)

### 🆕 Запрошено
- [x] Иконка приложения (adaptive + monochrome + легаси-растры)
- [x] Стартовый экран (`ui/start/StartScreen.kt`)
- [x] Онбординг при первом запуске (5 страниц, флаг в `data/AppPrefs.kt`)
- [x] Системный Splash Screen (Android 12+) — `androidx.core:core-splashscreen` 1.2.0, тема `Theme.ToDo_List.Starting`, иконка `drawable/ic_splash_logo.xml` = логотип `StartScreen`, backport на API 24+

### Дизайн-система
- [x] Адаптивные иконки
- [x] Анимации: Shared Element (день → экран дня), staggered-список, spring для модалок и FAB (`ui/theme/Motion.kt`)
- [x] Подключить Playfair Display и Nunito Sans (`ui/theme/Type.kt` + `res/font`, генерация — `tools/generate_fonts.py`)
- [x] Dynamic Color (Material You) для Android 12+ (`TodoAppTheme(dynamicColor)`, ниже API 31 — фирменная палитра)
- [ ] Анимация «галочки» в виджете

### Архитектура
- [ ] Multi-module (core:common/data/domain, feature:*)
- [ ] DI (Koin/Hilt)
- [ ] UseCases + интерфейс репозитория

### Экраны и навигация
- [x] Navigation Compose + `day_detail/{date}` (`ui/navigation/AppNavHost.kt`)
- [x] Экран настроек + вход из шапки календаря
- [x] Полный экран дня по клику на день (постоянная панель `DayPanel` удалена)
- [x] FAB по спеке: левый нижний угол (`FabPosition.Start`) + скрытие при скролле
- [ ] Остальные пункты меню верхней панели («Синхронизация»)

### Календарь и дела
- [ ] Режим DAY (сейчас MONTH и WEEK)
- [x] Drag & Drop сортировка (`sortOrder` в БД есть, UI в `DayDetailScreen`: долгое нажатие → перетаскивание → `OnTasksReordered`)
- [x] Перенос через Date Picker (`AppDatePickerDialog` в меню задачи и в редакторе)
- [ ] Подзадачи (`parentTaskId` не добавлен)
- [ ] Напоминания/уведомления по времени дела

### Виджет
- [x] Автотест per-instance (`TodoWidgetStateTest`: дата и «скрыть выполненные»)
- [ ] Вариант 4×4 (сейчас `targetCellWidth=4`, `targetCellHeight=2`)
- [ ] WorkManager/Broadcast синхронизация + периодическое обновление

### Тесты
- [x] Unit-тесты исправлены: `./gradlew :app:testDebugUnitTest` проходит (7 тестов). Исправлено: `Task.fromEntity()` теперь делает `trim()` для title и description.

### Фишки для ретеншена
- [ ] «Утренний бриф» в виджете
- [ ] «Вечерний рефлекс» push
- [ ] Теги-эмоции
- [ ] Виджет «Свободный слот»

### Релиз
- [ ] CI/CD
- [ ] Play Console, скриншоты, политика конфиденциальности

---

## 🏗 Ключевые файлы

| Файл | Роль |
|------|------|
| `domain/Task.kt` | Domain-модель + mapper fromEntity |
| `domain/Priority.kt` | Приоритеты с цветами и лейблами |
| `data/TaskRepository.kt` | Единственная точка доступа к задачам |
| `data/AppPrefs.kt` | SharedPreferences: флаг онбординга |
| `data/TodoApp.kt` | Application, lazy DI репозитория и prefs |
| `data/local/TaskEntity.kt` | Room Entity |
| `data/local/TaskDao.kt` | Room DAO с Flow |
| `data/local/TodoDatabase.kt` | Room Database singleton |
| `ui/AppRoot.kt` | Стадии START / ONBOARDING / MAIN |
| `ui/start/StartScreen.kt` | Стартовый экран (splash) |
| `ui/onboarding/OnboardingScreen.kt` | Онбординг: 5 страниц |
| `ui/navigation/AppNavHost.kt` | Граф навигации + общий редактор дел |
| `ui/settings/SettingsScreen.kt` | Экран настроек |
| `ui/calendar/CalendarViewModel.kt` | ViewModel + EditorState + UiEvent |
| `ui/calendar/CalendarState.kt` | State + Events + ViewMode |
| `ui/calendar/CalendarScreen.kt` | Главный экран |
| `ui/daydetail/DayDetailScreen.kt` | Полный экран дня (`day_detail/{date}`) |
| `ui/calendar/components/TaskCard.kt` | Карточка дела |
| `ui/calendar/components/TaskEditorSheet.kt` | BottomSheet добавления/редактирования |
| `ui/calendar/components/CalendarGrid.kt` | MonthGrid + WeekStrip |
| `ui/theme/Theme.kt` | Theme + CustomShapes |
| `ui/theme/Color.kt` | Light/Dark палитра |
| `ui/theme/Type.kt` | Typography |
| `ui/theme/Motion.kt` | Пружины приложения (`AppMotion`) |
| `widget/TodoWidget.kt` | Glance виджет + UI |
| `widget/WidgetPrefs.kt` | GlanceStateDefinition |
| `widget/WidgetActions.kt` | ActionCallbacks |
| `main_mind.md` | Полная спецификация (архитектура, дизайн, roadmap) |
| `TODO.md` | Бэклог незакрытых задач |

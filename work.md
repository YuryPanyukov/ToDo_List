# Что сделано — приложение «Список дел»

> Сводка реализованного в проекте `ToDo_List` (Android, Kotlin/Compose).
> Составлена 27.12.2026 по коду рабочей копии (ветка `master`).
> Бэклог незакрытых задач — в [TODO.md](TODO.md), исходное ТЗ — в [main_mind.md](main_mind.md).
> P0-итерация 27.12.2026: режим «День», напоминания, повторяющиеся дела, поиск, JSON-экспорт/импорт и тема виджета.

## 1. Кратко о проекте

- **Пакет:** `code_SyS.todo_list`, `versionName 1.0`, `versionCode 1`.
- **Платформа:** Android 7.0+ (`minSdk 24`), `targetSdk`/`compileSdk 37`.
- **Стек:** Kotlin 2.2.10, Jetpack Compose + Material 3, Room (KSP), Navigation Compose, Glance-виджет, WorkManager, Coroutines/Flow.
- **Архитектура:** single-module, MVVM/MVI: Room → Repository → ViewModel (`StateFlow`) → Compose; события — через `CalendarEvent`.
- **Объём:** 37 файлов Kotlin в `app/src/main` + 7 тестовых.
- **Язык и стиль:** интерфейс полностью на русском, палитра Muted Rose / Sage / Warm Sand, шрифты Playfair Display + Nunito Sans.

Реализованный пользовательский сценарий: нативный splash → стартовый экран → онбординг при первом запуске → календарь (день/неделя/месяц, поиск) → экран дня → редактор дел; отдельно — интерактивный виджет на рабочем столе и напоминания в выбранное время.

## 2. Сборка и конфигурация

| Компонент | Версия / настройка |
|---|---|
| Android Gradle Plugin | 9.4.1 |
| Kotlin / Compose plugin | 2.2.10 |
| KSP | 2.2.10-2.0.2 |
| Compose BOM | 2026.02.01 |
| Room | 2.8.5 |
| Glance | 1.1.1 |
| WorkManager | 2.12.0 |
| Navigation Compose | 2.10.2 |
| Lifecycle | 2.11.0 |
| core-splashscreen | 1.2.0 |
| Java target | 11 + core library desugaring (`java.time` на API 24) |

- Версии вынесены в `gradle/libs.versions.toml`, плагины подключаются через version catalog.
- `app/build.gradle.kts`: включены Compose и KSP; схема Room экспортируется в `app/schemas` (`room.schemaLocation`).
- Release-сборка: R8 и shrink ресурсов включены (`optimization.enable = true`), keep-правила берутся из `app/src/main/keepRules`. Подпись настраивается переменными окружения `RELEASE_KEYSTORE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`; без них APK собирается unsigned.
- `gradle.properties`: configuration cache включён, Kotlin-стиль `official`, `android.disallowKotlinSourceSets=false` для KSP при AGP 9.
- `settings.gradle.kts`: репозитории `google()`/`mavenCentral()`, `FAIL_ON_PROJECT_REPOS`, foojay toolchain resolver.
- Разрешений в манифесте нет (нет `INTERNET`); данные остаются на устройстве, бэкап БД и prefs исключён (см. §11).
- `app/src/main/keepRules/rules.keep` — заготовка пользовательских R8-правил (пустая).

## 3. Данные и доменная модель

### 3.1. Room

`data/local/TaskEntity.kt` — таблица `tasks`:

| Поле | Назначение |
|---|---|
| `id` | автогенерируемый первичный ключ |
| `title`, `description` | текст дела (description по умолчанию `""`) |
| `dateMillis` | начало дня в локальной зоне — группировка по дням |
| `timeMillis` | необязательное время |
| `isDone` | выполнено |
| `priority` | 0/1/2 — Low/Medium/High |
| `repeatType` | 0/1/2/3 — нет/день/неделя/месяц (Room v2) |
| `sortOrder` | порядок в списке (Float) |
| `createdAt`, `updatedAt` | служебные метки |

Индексы: `dateMillis`; `(isDone, dateMillis)`; `(sortOrder, dateMillis)`.

`data/local/TaskDao.kt`:
- `observeForDate` — Flow на день с сортировкой: невыполненные, `sortOrder`, наличие времени, время, `createdAt`;
- `observeBetween` — Flow на диапазон дат (календарь);
- `observeAll`, `getAll` — все дела для поиска и JSON-бэкапа;
- `getById`, `count`, `maxSortOrder`;
- `setDone`, `setSortOrder` — точечные UPDATE;
- `insert`, `update`, `delete`.

`data/local/TodoDatabase.kt` — синглтон Room, версия 2, файл `todo.db`, экспорт схемы; миграция `MIGRATION_1_2` добавляет `repeatType`.

### 3.2. Репозиторий

`data/TaskRepository.kt` — единственная точка доступа к делам:

| Метод | Поведение |
|---|---|
| `observeForDate` / `observeBetween` / `observeAll` | Flow доменных `Task`; для диапазона — группировка по дате; все дела для поиска |
| `getTask`, `getTasksForDateBlocking` | точечное чтение; блокирующая выборка для виджета |
| `exportTasks` / `importTasks` | JSON-бэкап: чтение всех дел и вставка новых |
| `addTask` | trim полей, `sortOrder = max + 1`, генерация копий при повторе |
| `updateTask` | trim, перенос между днями с новым `sortOrder`, обновление `updatedAt` |
| `toggleDone` | инверсия флага |
| `moveTask` | смена даты + `sortOrder = max + 1` |
| `reorderTasks` | сохранение порядка 1..n по списку id (drag & drop) |
| `deleteTask` | удаление записи |

После каждой мутации вызывается `notifyWidgets()`: обновление всех экземпляров виджета с debounce 350 мс (coalesce частых изменений), ошибки рендера виджета не роняют приложение. Для дел со временем репозиторий планирует/отменяет напоминание через `TaskReminders` (WorkManager), а при повторе создаёт 7/4/3 будущих копий.

### 3.3. Application и настройки

- `data/TodoApp.kt` — `Application`, ленивые `repository` и `prefs` (ручной DI без Koin/Hilt).
- `data/AppPrefs.kt` — SharedPreferences-файл `app_prefs`: флаг `onboarding_completed` и тема виджета `widget_theme`.

### 3.4. Доменная модель

- `domain/Task.kt` — `Task(id, title, description, date, time, isDone, priority, sortOrder, repeatType)`; `fromEntity()` с `trim()`, конвертация millis ↔ `LocalDate`/`LocalTime`, `startOfDayMillis()`, `timeMillis()`, поиск `matches()`.
- `domain/Priority.kt` — enum Low/Medium/High с цветами Sage/Sand/Rose, русскими метками и безопасным `fromInt`.
- `domain/RepeatType.kt`, `domain/RepeatSchedule.kt` — тип повтора и даты будущих копий (7 дневных / 4 недельных / 3 месячных).

### 3.5. Напоминания

- `reminders/TaskReminders.kt` — канал `task_reminders`, планирование уникальной работы на дело, показ уведомления с кнопками snooze, отмена.
- `reminders/ReminderWorker.kt` — проверяет, что дело существует, не выполнено и время подошло, затем показывает уведомление.
- `reminders/SnoozeReminderReceiver.kt` — «Отложить на 15 мин / час».
- `MainActivity` обрабатывает `extra_reminder_date` и открывает день дела; `TodoApp` создаёт канал при старте.

## 4. Запуск и навигация

- `MainActivity.kt` — `installSplashScreen()` до `super.onCreate()`, edge-to-edge, создание `CalendarViewModel` через ручную `CalendarViewModelFactory`, запуск `AppRoot`.
- `ui/AppRoot.kt` — стадии `START → ONBOARDING? → MAIN` с `Crossfade` 450 мс. Онбординг показывается, если флаг не установлен; повторный показ из настроек.
- `ui/start/StartScreen.kt` — логотип (круг primary + галочка), spring-анимация масштаба, мягкий ореол, появление названия и подписи; автопереход через 1600 мс, тап пропускает ожидание.
- `ui/onboarding/OnboardingScreen.kt` — 5 страниц (`HorizontalPager`): календарь месяц/неделя, создание дела, приоритеты и время, выполненные/перенос, виджет. Индикатор-точки, кнопки «Далее → Начать», «Пропустить»; после завершения или пропуска флаг сохраняется.
- `ui/navigation/AppNavHost.kt` — граф маршрутов:
  - `calendar` (стартовый), `settings`, `day_detail/{date}` (ISO-дата);
  - `SharedTransitionLayout` вокруг графа + общий элемент `daySharedKey(date)`;
  - fade-переходы 350 мс;
  - редактор дел (`TaskEditorSheet`) отрисовывается поверх графа и общий для всех экранов;
  - аргумент даты парсится безопасно, при мусоре — сегодня.

## 5. Календарь

`ui/calendar/CalendarScreen.kt`:
- шапка: месяц (Playfair Display, `displayLarge`), поиск, стрелки (день/неделя/месяц), иконка настроек;
- переключатель «День / Неделя / Месяц» (`SingleChoiceSegmentedButtonRow`);
- сетка месяца (`MonthGrid`), полоса недели (`WeekStrip`) или расписание дня (`DaySchedule`) с заголовком дней недели;
- поиск по всем делам с результатами «дата + название + время/заметка»;
- компактная сводка выбранного дня с количеством активных дел и переходом на экран дня;
- FAB «Новое дело» в левом нижнем углу (`FabPosition.Start`), появление с пружиной;
- snackbar для UI-сообщений (например, «Введите название дела»);
- общий элемент: выбранная ячейка дня ↔ бейдж на экране дня.

`ui/calendar/CalendarState.kt`:
- `CalendarState.Success` — месяц, выбранная дата, `tasksByDate`, режим, `hideDone`; вычисляемые `selectedTasks/Active/Done`;
- `Loading`, `Error`;
- `ViewMode.DAY/WEEK/MONTH` с подписями;
- события `CalendarEvent`: клик по дню, сдвиг месяца/даты, поиск, toggle/move/reorder/delete/edit дела, скрытие выполненных, выбор режима, добавление, закрытие редактора.

`ui/calendar/CalendarViewModel.kt`:
- диапазон загрузки — месяц назад и месяц вперёд;
- `StateFlow<CalendarState>` + отдельные `StateFlow` редактора, поиска и UI-событий;
- поиск: debounce 200 мс, `observeAll()` и `Task.matches()` без учёта регистра;
- фильтрация «скрыть выполненные» во ViewModel;
- валидация названия при сохранении, делегирование CRUD в репозиторий.

`ui/calendar/components/CalendarGrid.kt`:
- `WeekdayHeader` (метки дней недели с понедельника, один раз на уровне файла);
- `MonthGrid` — 7 колонок, пустые ячейки до первого дня, точки-индикаторы дел;
- `WeekStrip` — одна неделя вокруг выбранной даты;
- `DayCell` — состояния «выбрано», «сегодня», подпись с точкой (цвет зависит от невыполненных), поддержка общего модификатора для Shared Element.

## 6. Экран дня

`ui/daydetail/DayDetailScreen.kt` (`day_detail/{date}`):
- верхняя панель: общий с календарём круглый бейдж дня, дата «d MMMM, EEEE», счётчик «Осталось: N», назад, переключатель видимости выполненных;
- FAB «Новое дело» слева, прячется при прокрутке вниз и возвращается вверху/при прокрутке вверх (`snapshotFlow` по списку);
- пустое состояние «Свободный день» с подсказкой;
- `LazyColumn`: секция активных дел и секция «Выполненные (N)»;
- **Drag & Drop**: долгое нажатие захватывает дело (тактильный отклик), карточка едет за пальцем с масштабом и тенью, при отпускании вычисляется новый порядок и сохраняется через `OnTasksReordered → reorderTasks`; состояние жеста читается в `graphicsLayer`, чтобы не рекомпозировать список;
- **каскадное появление**: элементы всплывают с шагом 55 мс (первые 10, дальше сразу), реализовано через `graphicsLayer`, поэтому прокрутка не перезапускает анимацию;
- `animateItem()` со стабильными ключами — отметка выполнения плавно переносит дело в секцию выполненных.

## 7. Дела: карточка и редактор

`ui/calendar/components/TaskCard.kt`:
- чекбокс, заголовок (зачёркивание для выполненных), строка «время · описание», цветная точка приоритета, иконка повтора;
- меню (иконка drag indicator): «Редактировать», «Перенести на другой день», «Удалить»;
- перенос — через общий диалог выбора даты.

`ui/calendar/components/TaskEditorSheet.kt` (`ModalBottomSheet`):
- содержимое «садится» с пружиной при открытии;
- поля: заголовок, заметка, дата (±1 день стрелками и выбор в календаре), время (Material TimePicker + «Очистить»), приоритет чипами, повтор чипами (нет/день/неделя/месяц);
- сохранение доступно только при непустом заголовке; время конвертируется в epoch-millis; при времени запрашивается `POST_NOTIFICATIONS`;
- режимы «Новое дело» / «Редактировать дело».

`ui/calendar/components/AppDatePickerDialog.kt` — Material 3 `DatePicker` с корректной конвертацией `LocalDate ↔ UTC-millis`; используется и в редакторе, и при переносе дела.

## 8. Настройки

`ui/settings/SettingsScreen.kt`:
- верхняя панель с «Назад»;
- раздел «Знакомство»: повторный показ онбординга;
- раздел «Виджет»: тема «Системная / Светлая / Тёмная» с обновлением всех экземпляров;
- раздел «Данные»: экспорт и импорт JSON через SAF с snackbar-результатом;
- раздел «О приложении»: название и версия из PackageManager.

## 9. Дизайн-система

- `ui/theme/Color.kt` — light/dark палитра: Muted Rose `#C86B85`, Sage `#A8C5BA`, Sand `#F4D39E`, Cream/Cocoa поверхности, outline, error.
- `ui/theme/Type.kt` — `Playfair Display` для `displayLarge`, `Nunito Sans` (4 начертания) для остальных стилей; шрифты лежат в `res/font` как статические TTF.
- `ui/theme/Theme.kt` — `lightColorScheme`/`darkColorScheme`, Dynamic Color (Material You) на API 31+ с флагом отключения, `CustomShapes` через `CompositionLocal` (`taskCard 24`, `widgetCard 20`, `bottomSheet 28`, `chip 100`, `fab 28`, `calendarCell 16`), extension `MaterialTheme.customShapes`.
- `ui/theme/Motion.kt` — единые пружины `AppMotion.bouncy()` и `AppMotion.smooth()` для FAB, модалок и появления элементов.

## 10. Виджет

`widget/TodoWidget.kt` — интерактивный Glance-виджет 4×2:
- светлая/тёмная палитра из `AppPrefs.widgetTheme`; «Системная» следует конфигурации устройства;
- шапка: дата «d MMMM, EEEE» на русском, «Осталось: N» / «Всё выполнено», стрелки ‹ › для листания дней;
- строки дел: чекбокс (отметка из виджета), заголовок с зачёркиванием, точка приоритета;
- не более 6 дел на виджете;
- пустые состояния: «Свободный день» / «Все дела выполнены»;
- футер: «Скрыть/Показать выполненные» и «＋ Дело» (открывает приложение);
- фиксированные палитры `WidgetPalette` light/dark (без Dynamic Color внутри виджета).

`widget/WidgetPrefs.kt` — состояние **на каждый экземпляр** виджета через `PreferencesGlanceStateDefinition`: выбранная дата (ISO) и режим «скрыть выполненные»; хелперы чтения/атомарного обновления/сдвига даты.

`widget/WidgetActions.kt` — `ActionCallback`:
- `ToggleTaskAction` — отметить/снять выполнение (обновление делает репозиторий);
- `ShiftDateAction` — сдвиг даты выбранного экземпляра;
- `ResetDateAction` — сброс на сегодня;
- `ToggleHideDoneAction` — переключение «скрыть выполненные».

Регистрация: `TodoWidgetReceiver` в манифесте (`exported=false`), `res/xml/todo_widget_info.xml` — 4×2 ячейки, min 250×110 dp, resizable, `updatePeriodMillis` 30 мин, статичное превью, `res/layout/widget_preview.xml` для пикера лаунчера.

## 11. Ресурсы и брендинг

- **Иконка приложения:** адаптивная (`mipmap-anydpi-v26` + `ic_launcher_background/foreground/monochrome`), легаси-растры `mipmap-*` для API < 26, monochrome для themed icons Android 13+.
- **Splash:** вектор `drawable/ic_splash_logo.xml` (круг + галочка), темы `Theme.ToDo_List.Starting` (`Theme.SplashScreen`, `windowSplashScreenBackground`, `postSplashScreenTheme`), ночные цвета в `values-night`.
- **Фон окна:** `app_window_background` совпадает с surface темы в light/dark — без белой вспышки до первого кадра Compose.
- **Шрифты:** `res/font/playfair_display_regular` + 4 начертания Nunito Sans; исходные вариативные шрифты и лицензии — в `tools/fonts`.
- **Строки:** `strings.xml` содержит имя приложения, слоган и описание виджета; остальные строки пока в коде.
- **Бэкап:** `backup_rules.xml` и `data_extraction_rules.xml` исключают `todo.db`, `-shm`, `-wal` и `app_prefs.xml` из облачного бэкапа и переноса.
- **Тема Android Views:** `Theme.ToDo_List` (NoActionBar) и стартовая тема splash.

## 12. Тесты

| Набор | Файл | Содержание |
|---|---|---|
| Unit (1) | `test/.../ExampleUnitTest.kt` | шаблонный тест сложения |
| Unit (8) | `test/.../TaskDomainTest.kt` | маппинг `fromEntity`, trim, `Priority.fromInt`, repeatType, `matches()` |
| Unit (2) | `test/.../ui/calendar/CalendarStateTest.kt` | видимость выполненных и счётчики в `CalendarState` |
| Unit (4) | `test/.../domain/RepeatScheduleTest.kt` | даты копий для день/неделя/месяц и кламп числа |
| Unit (4) | `test/.../data/TaskBackupTest.kt` | JSON round-trip, null-время, битый файл |
| Instrumented (1) | `androidTest/.../ExampleInstrumentedTest.kt` | проверка имени пакета |
| Instrumented (1) | `androidTest/.../widget/TodoWidgetStateTest.kt` | независимость состояния двух экземпляров виджета (дата, «скрыть выполненные») |

Запуск:
- unit: `.\gradlew :app:testDebugUnitTest` — проходит 19/19 (проверено 27.12.2026);
- instrumented: `.\gradlew :app:connectedAndroidTest`; для виджет-теста нужно устройство/эмулятор и разрешение `adb shell appwidget grantbind --package code_SyS.todo_list --user current`.

## 13. Документация и инструменты

- `README.md` — описание возможностей, стека, архитектуры и планов.
- `main_mind.md` — исходное ТЗ: стек, дизайн-система, модель данных, MVI, Glance, навигация, roadmap, идеи ретеншена.
- `giga_mind.md` — аудит связности, оценка локализации и чеклист, синхронизированный с TODO.
- `SOLAR.md` — аудит архитектуры, безопасности, совместимости и состояния тестов.
- `TODO.md` — актуальный бэклог.
- `tools/` — `generate_fonts.py` (статические инстансы из вариативных шрифтов), `generate_launcher_icons.py` + `ic_launcher.svg` (растры иконок), `create_avd.bat`, скрипты скриншотов (`make_screenshots.sh`, `snap.sh`, `verify_screenshot.sh`, Python-хелперы).
- `screenshots/`, `widget_screenshots/` — локальные материалы для скриншотов (в `.gitignore`, генерируются `tools/`).
- `app/build/outputs/apk/release/app-release-unsigned.apk` — release с R8 (~3 МБ); подпись — через env-переменные.

## 14. Состояние репозитория

- Ветка `master`; tracked-изменения P0 вошли в коммит `eedc473` «Обновлена работа приложения».
- Новые исходники, тесты, схема Room v2, документация и `tools/` добавлены в индекс Git; коммит для них ещё не создан.
- `screenshots/`, `widget_screenshots/`, `app/release/`, `emulator.log`, ключи подписи, `local.properties` и сгенерированные артефакты — в `.gitignore`.

## 15. Известные ограничения и наблюдения

Исправлено 27.12.2026: утечка подписок в `CalendarViewModel`, `runBlocking` при обновлении виджета, двойная фильтрация выполненных, сдвиг месяца на 1-е число. Ниже — что остаётся.

1. **Тест `filterDone`** в `TaskDomainTest` проверяет локальную копию логики фильтра внутри теста; реальную видимость и счётчики теперь покрывает `CalendarStateTest`.
2. **Виджет:** максимум 6 дел, размер только 4×2; обновление от Room — прямой вызов, без WorkManager/периодической синхронизации; тема выбирается для всех экземпляров (per-instance — в P2).
3. **Локализация:** строки UI захардкожены в Kotlin (в `strings.xml` только три записи); даты и дни недели жёстко на `ru`.
4. **Релиз:** R8 включён, подпись настраивается переменными окружения; без них APK собирается unsigned, `versionCode 1`. APK и `emulator.log` теперь в `.gitignore`.
5. **Повторения** материализуются заранее (7/4/3 копии), редактирование серии и FTS-поиск — в P2; WorkManager не гарантирует секундную точность напоминаний.
6. **Не реализовано (из TODO.md):** подзадачи, меню «Синхронизация», multi-module, DI, UseCases/интерфейс репозитория, виджет 4×4, WorkManager-синхронизация **виджета**, фишки ретеншена, CI/CD и подготовка к Play Console.
7. **Release** собран с R8, runtime-smoke P0 выполнен на debug-сборке и эмуляторе; smoke-тест release-APK остаётся в P1.

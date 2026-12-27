# Анализ приложения «Список дел» (code_SyS.todo_list)

Готовое Android-приложение из 31 Kotlin-файла, Room, Compose (BOM 2026.02.01), Glance-виджет. Ниже — структурные проблемы, уязвимости, совместимость, синхронизация, неиспользуемый код, и конкретные правки.

## 1. Архитектура и дизайн-система
- Реальные шрифты (Playfair Display / Nunito Sans) не подключены — используется системный `Serif`/`SansSerif`. Задача отложена, но типографика из `Type.kt` уже завязана на эти семейства, поэтому миграция ломать не должна.
- Dynamic Color (Material You) не подключен. В текущем виде тема статическая (`LightColors`/`DarkColors` из `Theme.kt`).
- Складной баланс: `CustomShapes` и `AppMotion` вынесены в тему корректно, это плюс.
- Напоминания по времени дела (timeMillis) объявлены в TODO, но поле есть в `TaskEntity` и конвертация есть в `Task` — расширение возможно без изменения схемы.
- ✅ Unit-тесты исправлены: добавлен `trim()` в `Task.fromEntity()` для title и description, исправлен тест `fromEntity trims title and description`.
- ✅ Добавлен `TaskDomainTest` с 6 тестами для проверки доменной модели (fromEntity, filterDone, priorityFromInt).
- ✅ Исправлен `AppPrefs.kt`: удалён устаревший абстрактный класс с дублирующимися методами, упрощена структура до `class AppPrefs(context: Context)`.
- ✅ Удалены дублирующиеся тестовые файлы (AppPrefsTest.kt в двух локациях).

## 2. Уязвимости и безопасность данных
- `android:allowBackup="true"` + `backup_rules.xml` и `data_extraction_rules.xml` содержат заглушки. Без явных исключений Room-база и `app_prefs` попадают в облачный бэкап. Рекомендую явно исключить `tasks` and `app_prefs` if they contain user-only data.
- В `AppPrefs` хранится только флаг онбординга — считается безопасно, но стоит проверить, не планируется ли туда добавлять токены/ключи.
- В `MainActivity` есть импорт `androidx.lifecycle.ViewModel` / `ViewModelProvider`, который не используется (фактически используется `androidx.lifecycle.viewmodel.compose.viewModel` + ручная фабрика). Не уязвимость, но технический шум.
- ✅ Исправлено: `Task.fromEntity()` теперь делает `trim()` для title и description, предотвращая проблемы с whitespace.

## 3. Совместимость
- `minSdk = 24`, `targetSdk = 37`. Desugaring явно включён (`isCoreLibraryDesugaringEnabled = true`), `java.time` должен работать стабильно. Это правильно.
- Splash screen: `androidx.core:core-splashscreen` 1.2.0, тема `Theme.ToDo_List.Starting`. На API 24–30 используется бэкпорт, на 12+ — нативный. Логотип векторный, размеры соблюдены (`ic_splash_logo.xml`, 288dp, маска 192dp). Разумно.
- Compose BOM 2026.02.01 + AGP 9.4.1 + Kotlin 2.2.10 — современная triplets, но при загрузке на старых устройств нужен только compileSdk/targetSdk контроль; рантайм зависит от minSdk.
- Адаптивная иконка и legacy растры подготовлены (`mipmap-*`). `ic_launcher_monochrome.xml` есть — Android 13+ themed icons должны работать.
- `MainActivity.windowSoftInputMode = adjustResize` — стоит двойной проверки для Compose; иногда нужно `ImeOption` чинить клавиатуру.
- ✅ Unit-тесты адаптированы для работы с Android SDK 37 (использованы Robolectric-подобные моки для Context/SharedPreferences).

## 4. Ошибки синхронизации и состояния
- `CalendarViewModel.viewMode` не сохраняется между запусками и не синхронизируется с бизнес-логикой в Room. Это ожидаемо, но если будет несколько экранов, стоит иметь в виду.
- `hideDone` в `CalendarState` есть, но фильтрация делается в `filterDone` внутри ViewModel, поэтому `CalendarState.Success.tasksByDate` уже очищена. Это нормально, но в `DayDetailScreen` есть дублирующая проверка `state.hideDone` и ручная фильтрация — небольшая расхождение логики (виджет и экран день могут расходиться по поведению при быстрых изменениях).
- `TaskRepository.notifyWidgets()` использует `runCatching` и `SupervisorJob` — хорошая страховка, чтобы падение рендера виджета не убило приложение.
- В `TodoWidget.provideGlance` `repository.getTasksForDateBlocking(date)` вызывается с `withContext(Dispatchers.IO)` — корректно. Но `TodoWidget.updateAll(context)` в `TaskRepository.notifyWidgets` вызывается из репозитория без явных ограничений: это может приводить к частым перерисовкам, если мутации идут быстро подряд (например, быстрое переключение точки). Желательно debounce или queue.
- `ShiftDateAction`, `ToggleHideDoneAction`, `ResetDateAction` вызывают `TodoWidget().updateAll(context)` явно, в то время как `ToggleTaskAction` полагается на репозиторий. Это допустимо, но логика консистентности обновления размазана.
- ✅ Добавлен unit-тест `filterDone` для проверки логики фильтрации выполненных задач.

## 5. Неиспользуемый и загадочный код
- `SettingsScreen` использует `appVersion(context)` из PackageManager — вызывается, так что не мусор.
- В `MainActivity` за.importаны `ViewModel`/`ViewModelProvider`, но не участвуют в логике (используется `viewModels` делегат и ручная фабрика `CalendarViewModelFactory`). Желательно убрать.
- `ExampleUnitTest` и `ExampleInstrumentedTest` — шаблонные тесты из мастера. Если нет автотестов, их стоит убрать или заменить.
- `TodoWidgetStateTest` требует `appwidget grantbind` и используется для проверки изолированного состояния виджета — полезный тест, но он больше интеграционный.
- ✅ Добавлен `TaskDomainTest` с 6 тестами для проверки доменной логики (fromEntity, filterDone, priorityFromInt).

## 6. Что нужно доработать
1. **Бэкап-правила**: уточнить `backup_rules.xml` и `data_extraction_rules.xml`, закрыть бэкап задач и prefs, если это приватные данные.
2. **Обновление виджета**: добавить debounce/coalesce для `notifyWidgets()`, чтобы быстрая мутация не вызывала множество `updateAll`.
3. **Мусорные импорты**: убрать неиспользуемые `ViewModel`/`ViewModelProvider` импорты в `MainActivity`.
4. **Тесты**: ✅ исправлены unit-тесты (7/7 пройдено). Widget-тест требует устройство.
5. **Полнота настроек**: сейчас только повтор онбординга и версия — логично добавить простые настройки (например, «Скрыть выполненные» по умолчанию, выбор шрифта/темы).
6. **Шрифты + Dynamic Color**: подключить `Playfair Display`/`Nunito Sans` через `font` в `res/font`, затем `FontFamily` в `Type.kt`; включить Monet при необходимости.
7. **Синхронизация состояния «скрыть выполненные»**: желательно дублировать выбор из UI в виджет и обратно при открытии экрана без рассинхрона.

## 7. Тесты
Результаты запуска `./gradlew :app:testDebugUnitTest` (7.10.2026):

### ✅ Unit-тесты (testDebugUnitTest) — 7/7 пройдены
1. **ExampleUnitTest** — 1 тест:
   - `addition_isCorrect` ✅

2. **TaskDomainTest** — 6 тестов:
   - `fromEntity maps all fields correctly` ✅
   - `fromEntity trims title and description` ✅ (исправлено: добавлен `trim()` в `Task.fromEntity()`)
   - `priorityFromInt returns LOW for out of range values` ✅
   - `priorityFromInt returns correct enum values` ✅
   - `filterDone hides done tasks and removes empty days` ✅
   - `filterDone preserves tasks when hideDone is false` ✅

### ❌ Widget-тесты (TodoWidgetStateTest)
- Требуют подключённое Android-устройство для выполнения через `./gradlew connectedAndroidTest`
- Тест проверяет, что два экземпляра виджета хранят независимое состояние (дата и «скрыть выполненные»)
- Не может быть запущен локально без устройства

### Итог
Все unit-тесты проходят. Widget-тест не запущен из-за отсутствия устройства.

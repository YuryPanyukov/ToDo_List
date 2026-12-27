package code_SyS.todo_list.data

/** Тема оформления виджета; SYSTEM следует системной тёмной теме. */
enum class WidgetTheme(val label: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная");

    companion object {
        fun from(raw: String?): WidgetTheme = entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

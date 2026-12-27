package code_SyS.todo_list.domain

/** Как часто повторять дело. Копии создаются при добавлении дела. */
enum class RepeatType(val label: String) {
    NONE("Не повторять"),
    DAILY("Каждый день"),
    WEEKLY("Каждую неделю"),
    MONTHLY("Каждый месяц");

    companion object {
        fun fromInt(value: Int): RepeatType = entries.getOrElse(value) { NONE }
    }
}

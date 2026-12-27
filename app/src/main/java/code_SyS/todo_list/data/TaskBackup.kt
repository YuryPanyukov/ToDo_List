package code_SyS.todo_list.data

import code_SyS.todo_list.domain.Priority
import code_SyS.todo_list.domain.RepeatType
import code_SyS.todo_list.domain.Task
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Переносимый JSON-бэкап дел: только пользовательские данные, без id и служебных меток. */
object TaskBackup {

    private const val FORMAT_VERSION = 1

    fun encode(tasks: List<Task>): String {
        val items = JSONArray()
        tasks.forEach { task ->
            items.put(
                JSONObject()
                    .put("title", task.title)
                    .put("description", task.description)
                    .put("date", task.date.toString())
                    .put("time", task.time?.toString() ?: JSONObject.NULL)
                    .put("isDone", task.isDone)
                    .put("priority", task.priority.ordinal)
                    .put("repeatType", task.repeatType.ordinal)
                    .put("sortOrder", task.sortOrder.toDouble()),
            )
        }
        return JSONObject()
            .put("version", FORMAT_VERSION)
            .put("tasks", items)
            .toString(2)
    }

    fun decode(raw: String): List<Task> {
        val root = JSONObject(raw)
        val items = root.optJSONArray("tasks")
            ?: throw IllegalArgumentException("В файле нет списка дел")
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val title = item.optString("title").trim()
                if (title.isEmpty()) continue
                add(
                    Task(
                        id = 0,
                        title = title,
                        description = item.optString("description"),
                        date = LocalDate.parse(item.getString("date")),
                        time = if (item.isNull("time")) {
                            null
                        } else {
                            LocalTime.parse(item.getString("time"))
                        },
                        isDone = item.optBoolean("isDone"),
                        priority = Priority.fromInt(item.optInt("priority")),
                        sortOrder = item.optDouble("sortOrder", 0.0).toFloat(),
                        repeatType = RepeatType.fromInt(item.optInt("repeatType")),
                    ),
                )
            }
        }
    }
}

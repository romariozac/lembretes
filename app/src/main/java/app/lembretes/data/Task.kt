package app.lembretes.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Uma tarefa, o único tipo de item do app.
 * Datas em milissegundos desde 1970 (epoch).
 */
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    /** Data e hora do lembrete; null = sem lembrete. */
    val dueAt: Long? = null,
    val done: Boolean = false,
    /** Preenchido pelo TaskRepository ao criar a tarefa. */
    val createdAt: Long = 0,
    /** Momento da conclusão; null enquanto pendente. */
    val completedAt: Long? = null,
)

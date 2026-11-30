package app.lembretes.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Acesso à tabela de tarefas. A ordenação é feita no TaskRepository. */
@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE done = 0")
    fun observePending(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE done = 1")
    fun observeCompleted(): Flow<List<Task>>

    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE done = 0")
    suspend fun getPending(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Insert
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)
}

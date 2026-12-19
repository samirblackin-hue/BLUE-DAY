package com.blueday.planner.data

import android.content.Context
import androidx.room.*
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Entity(tableName = "categories")
data class Category(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val colorHex: String = "#278BFF")

@Entity(tableName = "tasks", indices = [Index("date"), Index("categoryId")], foreignKeys = [ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_DEFAULT)])
data class Task(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val details: String = "",
    val date: String,
    val startTime: String = "09:00",
    val durationMinutes: Int = 30,
    val categoryId: Long = 1,
    val priority: Int = 0,
    val reminder: Boolean = false,
    val reminderOffsetMinutes: Int = 10,
    val repeatRule: String = "NONE",
    val isDone: Boolean = false
)

@Entity(tableName = "daily_notes")
data class DailyNote(@PrimaryKey val date: String, val text: String)

@Dao interface PlannerDao {
    @Query("SELECT * FROM tasks WHERE date = :date ORDER BY startTime ASC") fun tasksForDate(date: String): Flow<List<Task>>
    @Query("SELECT * FROM tasks WHERE date BETWEEN :from AND :to ORDER BY date, startTime") fun tasksBetween(from: String, to: String): Flow<List<Task>>
    @Query("SELECT * FROM tasks WHERE isDone = 0 AND date >= :today") suspend fun upcoming(today: String): List<Task>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveTask(task: Task)
    @Delete suspend fun deleteTask(task: Task)
    @Query("UPDATE tasks SET isDone = :done WHERE id = :id") suspend fun setDone(id: String, done: Boolean)
    @Query("SELECT * FROM categories ORDER BY id") fun categories(): Flow<List<Category>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addCategory(category: Category): Long
    @Query("SELECT * FROM daily_notes WHERE date = :date LIMIT 1") fun noteForDate(date: String): Flow<DailyNote?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveNote(note: DailyNote)
}

@Database(entities = [Task::class, Category::class, DailyNote::class], version = 1, exportSchema = true)
abstract class PlannerDatabase : RoomDatabase() {
    abstract fun dao(): PlannerDao
    companion object {
        @Volatile private var INSTANCE: PlannerDatabase? = null
        fun get(context: Context): PlannerDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "blue-day.db").build().also { INSTANCE = it }
        }
    }
}

val Context.settingsStore by preferencesDataStore(name = "blue_day_settings")
object SettingsKeys {
    val animations = booleanPreferencesKey("animations_enabled")
    val dailyPrompt = booleanPreferencesKey("daily_prompt_enabled")
    val promptTime = stringPreferencesKey("daily_prompt_time")
}

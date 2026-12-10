package com.studyrescue.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "courses")
data class Course(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String = "",
    val instructor: String = ""
)

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses ORDER BY id DESC")
    fun observeAll(): Flow<List<Course>>

    @Insert suspend fun insert(course: Course)
    @Update suspend fun update(course: Course)
    @Delete suspend fun delete(course: Course)
}

@Database(entities = [Course::class, StudyFile::class, Page::class, Chapter::class, Exam::class, Task::class, Missed::class, Msg::class], version = 5, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun fileDao(): FileDao
    abstract fun planDao(): PlanDao
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "study_rescue.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
        }
    }
}

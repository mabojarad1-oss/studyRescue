package com.studyrescue.app.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chapters", indices = [Index("courseId")], foreignKeys = [ForeignKey(
    entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)])
data class Chapter(@PrimaryKey(autoGenerate = true) val id: Long = 0, val courseId: Long, val title: String, val difficulty: Int) {
    val hours get() = when (difficulty) { 1 -> 2; 2 -> 3; else -> 5 }
}

@Entity(tableName = "exams", foreignKeys = [ForeignKey(
    entity = Course::class, parentColumns = ["id"], childColumns = ["courseId"], onDelete = ForeignKey.CASCADE)])
data class Exam(@PrimaryKey val courseId: Long, val day: Long)

@Entity(tableName = "tasks", indices = [Index("chapterId")], foreignKeys = [ForeignKey(
    entity = Chapter::class, parentColumns = ["id"], childColumns = ["chapterId"], onDelete = ForeignKey.CASCADE)])
data class Task(@PrimaryKey(autoGenerate = true) val id: Long = 0, val chapterId: Long, val day: Long, val hours: Int, val done: Boolean = false)

@Entity(tableName = "missed")
data class Missed(@PrimaryKey val day: Long)

@Dao
interface PlanDao {
    @Query("SELECT * FROM chapters ORDER BY courseId, id") fun chapters(): Flow<List<Chapter>>
    @Query("SELECT * FROM exams") fun exams(): Flow<List<Exam>>
    @Query("SELECT * FROM tasks ORDER BY day, id") fun tasks(): Flow<List<Task>>
    @Query("SELECT * FROM missed ORDER BY day DESC") fun missed(): Flow<List<Missed>>
    @Insert suspend fun add(chapter: Chapter)
    @Delete suspend fun delete(chapter: Chapter)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun setExam(exam: Exam)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addMissed(m: Missed)
    @Delete suspend fun deleteMissed(m: Missed)
    @Insert suspend fun addTasks(tasks: List<Task>)
    @Update suspend fun update(task: Task)
    @Query("DELETE FROM tasks WHERE done = 0") suspend fun clearUnfinished()
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `chapters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `courseId` INTEGER NOT NULL, `title` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_courseId` ON `chapters` (`courseId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `exams` (`courseId` INTEGER NOT NULL, `day` INTEGER NOT NULL, PRIMARY KEY(`courseId`), FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `chapterId` INTEGER NOT NULL, `day` INTEGER NOT NULL, `hours` INTEGER NOT NULL, `done` INTEGER NOT NULL, FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_chapterId` ON `tasks` (`chapterId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `missed` (`day` INTEGER NOT NULL, PRIMARY KEY(`day`))")
    }
}

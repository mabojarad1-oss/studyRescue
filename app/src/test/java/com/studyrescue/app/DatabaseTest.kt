package com.studyrescue.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studyrescue.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun deletingCourseRedistributesAndKeepsOthers() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val courses = db.courseDao()
        val plan = db.planDao()
        courses.insert(Course(id = 1, name = "A"))
        courses.insert(Course(id = 2, name = "B"))
        plan.add(Chapter(id = 1, courseId = 1, title = "a", difficulty = 3))
        plan.add(Chapter(id = 2, courseId = 2, title = "b", difficulty = 3))
        plan.setExam(Exam(1, 102))
        plan.setExam(Exam(2, 103))
        plan.addTasks(listOf(Task(id = 50, chapterId = 2, day = 99, hours = 1, done = true)))
        val week = List(7) { 2 }
        db.replan(week, 100) {}
        // Course 1 takes days 100 and 101, so course 2 only gets day 102.
        assertEquals(2, plan.tasks().first().filter { it.chapterId == 2L && !it.done }.sumOf { it.hours })

        db.replan(week, 100) { courses.delete(Course(id = 1, name = "A")) }

        val tasks = plan.tasks().first()
        assertTrue(tasks.all { it.chapterId == 2L })
        assertTrue(tasks.any { it.id == 50L && it.done })
        assertEquals(4, tasks.filter { !it.done }.sumOf { it.hours })
        assertTrue(tasks.any { !it.done && it.day == 100L })
        assertEquals(listOf("B"), courses.observeAll().first().map { it.name })
        db.close()
    }

    @Test fun migrationFromVersion1KeepsCourses() = runBlocking {
        val name = "migration.db"
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL("CREATE TABLE courses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, code TEXT NOT NULL, instructor TEXT NOT NULL)")
            it.execSQL("INSERT INTO courses VALUES (1, 'old', '', '')")
            it.version = 1
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        assertEquals("old", db.courseDao().observeAll().first().single().name)
        db.close()
    }
}

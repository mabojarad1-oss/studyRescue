package com.studyrescue.app.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import java.time.LocalDate

fun readWeek(context: Context): List<Int> {
    val prefs = context.getSharedPreferences("plan", Context.MODE_PRIVATE)
    return List(7) { prefs.getInt("d$it", 0) }
}

/** Applies a change and redistributes unfinished tasks in one transaction. Returns what moved. */
suspend fun AppDatabase.replan(week: List<Int>, today: Long, change: suspend () -> Unit): List<String> = withTransaction {
    change()
    val dao = planDao()
    val chapters = dao.chapters().first()
    val exams = dao.exams().first().associate { it.courseId to it.day }
    val missed = dao.missed().first().map { it.day }.toSet()
    val (done, old) = dao.tasks().first().partition { it.done }
    val needs = chapters.mapNotNull { c ->
        val exam = exams[c.courseId]
        if (exam == null || exam <= today) null
        else Need(c.id, c.hours - done.filter { it.chapterId == c.id }.sumOf { it.hours }, exam, c.difficulty)
    }
    val result = schedule(needs, today) { day ->
        if (day in missed) 0
        else week[LocalDate.ofEpochDay(day).dayOfWeek.value - 1] - done.filter { it.day == day }.sumOf { it.hours }
    }
    dao.clearUnfinished()
    dao.addTasks(result.slots.map { Task(chapterId = it.chapterId, day = it.day, hours = it.hours) })
    chapters.mapNotNull { c ->
        val before = describe(old.filter { it.chapterId == c.id }.map { it.day to it.hours })
        val after = describe(result.slots.filter { it.chapterId == c.id }.map { it.day to it.hours })
        if (before == after) null else "${c.title}\nقبل: $before\nبعد: $after"
    }
}

private fun describe(list: List<Pair<Long, Int>>) =
    list.sortedBy { it.first }.joinToString("، ") { "${LocalDate.ofEpochDay(it.first)} (${it.second}س)" }.ifEmpty { "لا شيء" }

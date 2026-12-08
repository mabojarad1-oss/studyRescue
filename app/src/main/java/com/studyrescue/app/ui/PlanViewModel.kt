package com.studyrescue.app.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studyrescue.app.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

class PlanViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val dao = db.planDao()
    private val prefs = app.getSharedPreferences("plan", Context.MODE_PRIVATE)
    private val lock = Mutex()

    // index 0 = Monday
    var week by mutableStateOf(List(7) { prefs.getInt("d$it", 0) }); private set
    var changes by mutableStateOf(emptyList<String>()); private set

    fun setHours(index: Int, hours: Int) {
        week = week.toMutableList().also { it[index] = hours.coerceIn(0, 12) }
        prefs.edit().putInt("d$index", week[index]).apply()
        edit {}
    }

    /** Applies a change, then redistributes unfinished tasks. Done tasks are kept. */
    fun edit(change: suspend PlanDao.() -> Unit) = viewModelScope.launch {
        lock.withLock {
            changes = db.replan(week, LocalDate.now().toEpochDay()) { dao.change() }
        }
    }

    fun toggle(task: Task) = edit {
        update(task.copy(done = !task.done, day = if (task.done) task.day else LocalDate.now().toEpochDay()))
    }
}

package com.studyrescue.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studyrescue.app.data.AppDatabase
import com.studyrescue.app.data.Course
import com.studyrescue.app.data.readWeek
import com.studyrescue.app.data.replan
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CoursesViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).courseDao()

    val courses = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(course: Course) = viewModelScope.launch {
        if (course.id == 0L) dao.insert(course) else dao.update(course)
    }

    fun delete(course: Course) = viewModelScope.launch {
        val paths = AppDatabase.get(getApplication()).fileDao().paths(course.id)
        val app = getApplication<Application>()
        AppDatabase.get(app).replan(readWeek(app), java.time.LocalDate.now().toEpochDay()) { dao.delete(course) }
        paths.forEach { java.io.File(it).delete() }
    }
}

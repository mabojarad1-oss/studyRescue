package com.studyrescue.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.studyrescue.app.data.*
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class FilesViewModel(private val app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val dao = db.fileDao()
    val files = dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    fun import(uri: Uri, courseId: Long) = viewModelScope.launch {
        busy = true
        error = null
        var target: File? = null
        try {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: error("no name")
                val type = name.substringAfterLast('.').lowercase()
                require(type in listOf("pdf", "docx", "pptx"))
                val copy = File(app.filesDir, "${UUID.randomUUID()}.$type")
                target = copy
                app.contentResolver.openInputStream(uri)!!.use { input ->
                    copy.outputStream().use { input.copyTo(it) }
                }
                PDFBoxResourceLoader.init(app)
                val (pages, status) = try {
                    extract(copy, type)
                } catch (e: Exception) {
                    emptyList<Pair<Int, String>>() to "FAILED"
                }
                db.withTransaction {
                    val id = dao.insert(StudyFile(courseId = courseId, name = name, type = type, path = copy.path, status = status))
                    dao.insertPages(pages.map { Page(fileId = id, number = it.first, text = it.second, normalized = normalize(it.second)) })
                }
            }
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            target?.delete()
            error = "تعذر استيراد الملف. تأكد من نوعه وحجمه والمساحة المتاحة."
        } finally {
            busy = false
        }
    }

    fun delete(file: StudyFile) = viewModelScope.launch {
        dao.delete(file)
        File(file.path).delete()
    }
}

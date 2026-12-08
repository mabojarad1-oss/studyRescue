package com.studyrescue.app.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.studyrescue.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private fun note(status: String) = when (status) {
    "OCR" -> "ملف مصوّر: يحتاج OCR، ولا يمكن البحث فيه حالياً"
    "PARTIAL" -> "بعض الصفحات بلا نص كافٍ وقد تحتاج OCR"
    "FAILED" -> "تعذر استخراج النص (تالف أو محمي)"
    else -> "النص جاهز للبحث"
}

@Composable
fun FilesScreen(courses: List<Course>, vm: FilesViewModel = viewModel()) {
    val files by vm.files.collectAsStateWithLifecycle()
    var courseId by rememberSaveable { mutableStateOf<Long?>(null) }
    var target by rememberSaveable { mutableStateOf(0L) }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var startPage by rememberSaveable { mutableStateOf(1) }
    var deleting by remember { mutableStateOf<StudyFile?>(null) }
    var hits by remember { mutableStateOf(emptyList<Hit>()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.import(it, target)
    }
    LaunchedEffect(courses) {
        if (courses.isNotEmpty() && courses.none { it.id == courseId }) courseId = null
    }
    LaunchedEffect(query, courseId, files) {
        val q = normalize(query)
        hits = if (q.isEmpty()) emptyList() else vm.dao.search(q, courseId)
    }

    files.find { it.id == openId }?.let { file ->
        BackHandler { openId = null }
        Preview(file, startPage, vm) { openId = null }
        return
    }

    val shown = files.filter { courseId == null || it.courseId == courseId }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(courseId == null, { courseId = null }, { Text("الكل") })
                courses.forEach { c -> FilterChip(courseId == c.id, { courseId = c.id }, { Text(c.name) }) }
            }
            Button(
                enabled = courseId != null && !vm.busy,
                onClick = {
                    target = courseId!!
                    picker.launch(arrayOf(
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation"))
                }
            ) { Text("استيراد ملف") }
            if (courses.isEmpty()) Text("أضف مساقاً أولاً.")
            else if (courseId == null) Text("اختر مساقاً لتستورد إليه.")
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("ابحث داخل المحتوى") }, singleLine = true)
        }
        if (query.isBlank()) items(shown) { f ->
            Card(Modifier.fillMaxWidth().clickable { startPage = 1; openId = f.id }) {
                Column(Modifier.padding(12.dp)) {
                    Text(f.name, style = MaterialTheme.typography.titleMedium)
                    Text(courses.find { it.id == f.courseId }?.name.orEmpty())
                    Text(note(f.status))
                    TextButton(onClick = { deleting = f }) { Text("حذف") }
                }
            }
        } else {
            if (hits.isEmpty()) item { Text("لا توجد نتائج.") }
            items(hits) { hit ->
                Card(Modifier.fillMaxWidth().clickable { startPage = hit.number; openId = hit.fileId }) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${files.find { it.id == hit.fileId }?.name.orEmpty()} (${hit.number})")
                        val clean = normalize(hit.text)
                        val at = clean.indexOf(normalize(query)).coerceAtLeast(0)
                        Text(clean.substring((at - 40).coerceAtLeast(0), (at + 80).coerceAtMost(clean.length)))
                    }
                }
            }
        }
    }

    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف الملف؟") },
            text = { Text(f.name) },
            confirmButton = { TextButton(onClick = { vm.delete(f); deleting = null }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun Preview(file: StudyFile, start: Int, vm: FilesViewModel, close: () -> Unit) {
    val pages by produceState(emptyList<Page>(), file.id) { value = vm.dao.pages(file.id) }
    var number by rememberSaveable(file.id) { mutableStateOf(start) }
    var original by rememberSaveable(file.id) { mutableStateOf(file.type == "pdf" && file.status != "OK") }
    val count by produceState(0, file.id, pages) {
        value = if (file.type != "pdf") pages.size else withContext(Dispatchers.IO) {
            runCatching { renderer(file).use { it.pageCount } }.getOrDefault(0)
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = close) { Text("رجوع") }
        Text(file.name, style = MaterialTheme.typography.titleMedium)
        Text(note(file.status))
        if (file.type == "pdf") FilterChip(original, { original = !original }, { Text("عرض الصفحة الأصلية") })
        Row {
            TextButton(enabled = number > 1, onClick = { number-- }) { Text("السابق") }
            TextButton(enabled = number < count, onClick = { number++ }) { Text("التالي") }
            Text("$number / $count")
        }
        key(number, original) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (original) {
                    val image by produceState<Bitmap?>(null) {
                        value = withContext(Dispatchers.IO) { runCatching { render(file, number - 1) }.getOrNull() }
                    }
                    image?.let { Image(it.asImageBitmap(), "صفحة $number", Modifier.fillMaxWidth()) }
                } else {
                    Text(
                        pages.find { it.number == number }?.text.orEmpty().ifBlank { "لا يوجد نص مستخرج." },
                        Modifier.fillMaxWidth(),
                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
                    )
                }
            }
        }
    }
}

private fun renderer(file: StudyFile) =
    PdfRenderer(ParcelFileDescriptor.open(File(file.path), ParcelFileDescriptor.MODE_READ_ONLY))

private fun render(file: StudyFile, index: Int): Bitmap = renderer(file).use { r ->
    r.openPage(index).use { page ->
        val bitmap = Bitmap.createBitmap(1080, 1080 * page.height / page.width, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }
}

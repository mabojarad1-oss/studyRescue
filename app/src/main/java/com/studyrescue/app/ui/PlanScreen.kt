package com.studyrescue.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.studyrescue.app.data.*
import java.time.LocalDate

private val dayNames = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
private fun label(day: Long) = LocalDate.ofEpochDay(day).let { "${dayNames[it.dayOfWeek.value - 1]} $it" }

@Composable
fun PlanScreen(courses: List<Course>, vm: PlanViewModel = viewModel()) {
    val chapters by remember { vm.dao.chapters() }.collectAsStateWithLifecycle(emptyList())
    val exams by remember { vm.dao.exams() }.collectAsStateWithLifecycle(emptyList())
    val tasks by remember { vm.dao.tasks() }.collectAsStateWithLifecycle(emptyList())
    val missed by remember { vm.dao.missed() }.collectAsStateWithLifecycle(emptyList())
    var setup by rememberSaveable { mutableStateOf(false) }
    var pick by remember { mutableStateOf<((Long) -> Unit)?>(null) }
    var deleting by remember { mutableStateOf<Chapter?>(null) }
    val today = LocalDate.now().toEpochDay()
    val overdue = tasks.any { !it.done && it.day < today }

    // Hours that no longer fit before each exam
    val short = chapters.mapNotNull { c ->
        val exam = exams.find { it.courseId == c.courseId }?.day ?: return@mapNotNull null
        val covered = tasks.filter { it.chapterId == c.id && (it.done || it.day in today until exam) }.sumOf { it.hours }
        if (covered < c.hours) "${c.title}: ${c.hours - covered} س" else null
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!setup, { setup = false }, { Text("المهام") })
                FilterChip(setup, { setup = true }, { Text("الإعداد") })
            }
            if (overdue) {
                Text("توجد مهام متأخرة غير منجزة.", color = MaterialTheme.colorScheme.error)
                Button(onClick = { vm.edit {} }) { Text("أعد توزيعها") }
            } else if (short.isNotEmpty()) {
                Text("تحذير: الوقت لا يكفي (أو فات الامتحان):\n" + short.joinToString("\n"), color = MaterialTheme.colorScheme.error)
            }
            if (chapters.any { c -> exams.none { it.courseId == c.courseId } }) Text("بعض الفصول خارج الجدول لأن مساقها بلا موعد امتحان.")
        }
        if (setup) {
            item { Text("ساعات الدراسة المتاحة") }
            items(7) { i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(dayNames[i], Modifier.weight(1f))
                    TextButton(onClick = { vm.setHours(i, vm.week[i] - 1) }) { Text("−") }
                    Text("${vm.week[i]}")
                    TextButton(onClick = { vm.setHours(i, vm.week[i] + 1) }) { Text("+") }
                }
            }
            items(courses, key = { it.id }) { course ->
                var title by rememberSaveable { mutableStateOf("") }
                var level by rememberSaveable { mutableStateOf(2) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(course.name, style = MaterialTheme.typography.titleMedium)
                        val exam = exams.find { it.courseId == course.id }?.day
                        OutlinedButton(onClick = { pick = { day -> vm.edit { setExam(Exam(course.id, day)) } } }) {
                            Text(exam?.let { "الامتحان: ${label(it)}" } ?: "حدد موعد الامتحان")
                        }
                        chapters.filter { it.courseId == course.id }.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${c.title} (${c.hours} س)", Modifier.weight(1f))
                                TextButton(onClick = { deleting = c }) { Text("حذف") }
                            }
                        }
                        OutlinedTextField(title, { title = it }, label = { Text("اسم الفصل") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("سهل", "متوسط", "صعب").forEachIndexed { i, name ->
                                FilterChip(level == i + 1, { level = i + 1 }, { Text(name) })
                            }
                        }
                        Button(enabled = title.isNotBlank(), onClick = {
                            val chapter = Chapter(courseId = course.id, title = title.trim(), difficulty = level)
                            vm.edit { add(chapter) }
                            title = ""
                        }) { Text("إضافة الفصل") }
                    }
                }
            }
        } else {
            item {
                Button(onClick = { vm.edit { addMissed(Missed(today)) } }) { Text("لم أدرس اليوم") }
                OutlinedButton(onClick = {
                    pick = { day -> vm.edit { addMissed(Missed(day)) } }
                }) { Text("سجّل يوماً آخر") }
                missed.forEach { m ->
                    TextButton(onClick = { vm.edit { deleteMissed(m) } }) { Text("غياب ${label(m.day)} (إلغاء)") }
                }
                if (vm.changes.isNotEmpty()) Text("التغييرات الأخيرة:\n" + vm.changes.joinToString("\n"))
                if (tasks.isEmpty()) Text("لا توجد مهام. أدخل الساعات والامتحانات والفصول من «الإعداد».")
            }
            items(tasks, key = { it.id }) { task ->
                val chapter = chapters.find { it.id == task.chapterId }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(task.done, { vm.toggle(task) })
                    Column {
                        Text("${chapter?.title.orEmpty()} (${task.hours} س)")
                        Text("${courses.find { it.id == chapter?.courseId }?.name.orEmpty()}، ${label(task.day)}")
                    }
                }
            }
        }
    }

    pick?.let { choose -> DayPicker({ pick = null }) { choose(it); pick = null } }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف الفصل؟") },
            text = { Text("ستُحذف مهامه، ومنها المنجزة.") },
            confirmButton = { TextButton(onClick = { vm.edit { delete(c) }; deleting = null }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(close: () -> Unit, choose: (Long) -> Unit) {
    val state = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = close,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = { choose(state.selectedDateMillis!! / 86_400_000) }) { Text("اختيار") }
        }
    ) { DatePicker(state) }
}

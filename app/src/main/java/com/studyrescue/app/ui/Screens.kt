package com.studyrescue.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.studyrescue.app.data.Course

private enum class Section(val title: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Default.Home),
    COURSES("المساقات", Icons.AutoMirrored.Filled.List),
    FILES("الملفات", Icons.Default.Menu),
    SCHEDULE("الجدول", Icons.Default.DateRange),
    CHATS("المحادثات", Icons.Default.Email)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyRescueApp(vm: CoursesViewModel = viewModel()) {
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    val courses by vm.courses.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Course?>(null) }
    var deleting by remember { mutableStateOf<Course?>(null) }

    BackHandler(enabled = section != Section.HOME) { section = Section.HOME }

    Scaffold(
        topBar = { TopAppBar(title = { Text(section.title) }) },
        bottomBar = {
            NavigationBar {
                Section.entries.forEach {
                    NavigationBarItem(
                        selected = section == it,
                        onClick = { section = it },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.title, maxLines = 1) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (section == Section.COURSES) {
                FloatingActionButton(onClick = { editing = Course(name = "") }) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة مساق")
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (section) {
                Section.HOME -> Home(courses.size) { section = it }
                Section.COURSES ->
                    if (courses.isEmpty()) Message("لا توجد مساقات بعد. اضغط + لإضافة أول مساق.")
                    else LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp)) {
                        items(courses, key = { it.id }) { course ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(course.name, style = MaterialTheme.typography.titleMedium)
                                        if (course.code.isNotEmpty()) Text(course.code)
                                        if (course.instructor.isNotEmpty()) Text(course.instructor)
                                    }
                                    IconButton(onClick = { editing = course }) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل")
                                    }
                                    IconButton(onClick = { deleting = course }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف")
                                    }
                                }
                            }
                        }
                    }
                Section.FILES -> FilesScreen(courses)
                Section.SCHEDULE -> PlanScreen(courses)
                Section.CHATS -> Message("المساعد الذكي والمحادثات سيُضافان في مرحلة لاحقة.")
            }
        }
    }

    editing?.let { course ->
        CourseDialog(course, onDismiss = { editing = null }) {
            vm.save(it)
            editing = null
        }
    }

    deleting?.let { course ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف المساق؟") },
            text = { Text("سيُحذف «${course.name}» وكل ملفاته وفصوله ومهامه (ومنها المنجزة) نهائياً.") },
            confirmButton = {
                TextButton(onClick = { vm.delete(course); deleting = null }) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun Home(count: Int, open: (Section) -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("أهلاً بك", style = MaterialTheme.typography.headlineMedium)
        Text("عدد مساقاتك: $count")
        Section.entries.drop(1).forEach {
            ElevatedCard(Modifier.fillMaxWidth().clickable { open(it) }) {
                Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(it.icon, contentDescription = null)
                    Text(it.title, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { Text(text) }
}

@Composable
private fun CourseDialog(course: Course, onDismiss: () -> Unit, onSave: (Course) -> Unit) {
    var name by remember { mutableStateOf(course.name) }
    var code by remember { mutableStateOf(course.code) }
    var instructor by remember { mutableStateOf(course.instructor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (course.id == 0L) "مساق جديد" else "تعديل المساق") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("اسم المساق (مطلوب)") }, singleLine = true)
                OutlinedTextField(code, { code = it }, label = { Text("رمز المساق") }, singleLine = true)
                OutlinedTextField(instructor, { instructor = it }, label = { Text("اسم المدرس") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(course.copy(name = name.trim(), code = code.trim(), instructor = instructor.trim()))
                }
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

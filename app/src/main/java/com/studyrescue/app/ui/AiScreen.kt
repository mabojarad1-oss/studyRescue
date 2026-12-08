package com.studyrescue.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.studyrescue.app.data.*
import kotlinx.coroutines.delay

@Composable
fun AiScreen(vm: AiViewModel = viewModel()) {
    val messages by remember { vm.chat.all() }.collectAsStateWithLifecycle(emptyList())
    val files by remember { vm.files.observeAll() }.collectAsStateWithLifecycle(emptyList())
    var manage by rememberSaveable { mutableStateOf(false) }
    var question by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var quote by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf(emptyList<Hit>()) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(manage) { while (manage) { delay(1000); tick++ } }
    LaunchedEffect(search) {
        val q = normalize(search)
        hits = if (q.isEmpty()) emptyList() else vm.files.search(q, null).take(5)
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!manage, { manage = false }, { Text("المحادثة") })
                FilterChip(manage, { manage = true }, { Text("النماذج") })
            }
            if (vm.notice.isNotEmpty()) Text(vm.notice)
        }
        if (manage) items(MODELS) { m ->
            val status = remember(tick, vm.loaded, vm.notice) { vm.status(m) }
            val problem = vm.problem(m)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium)
                    Text("الحجم نحو ${m.mb} MB، والمساحة المطلوبة ${m.mb + 500} MB. يُفضّل Wi-Fi.")
                    Text(if (vm.loaded == m) "يعمل الآن" else status)
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (vm.installed(m)) {
                        if (vm.loaded == m) Button(enabled = !vm.busy, onClick = { vm.stop() }) { Text("إيقاف") }
                        else Button(enabled = !vm.busy && problem == null, onClick = { vm.load(m) }) { Text("تشغيل") }
                    } else if (!status.startsWith("جارٍ")) {
                        Button(enabled = problem == null, onClick = { vm.download(m); tick++ }) { Text("تنزيل") }
                    }
                    if (status != "غير مثبت") TextButton(enabled = !vm.busy, onClick = { vm.remove(m); tick++ }) { Text("حذف / إلغاء") }
                }
            }
        } else {
            if (messages.isNotEmpty()) item { TextButton(enabled = !vm.busy, onClick = { vm.clear() }) { Text("مسح المحادثة") } }
            items(messages, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth()) {
                    Text((if (m.fromUser) "أنت: " else "المساعد: ") + m.text, Modifier.padding(12.dp))
                }
            }
            item {
                if (vm.partial.isNotEmpty()) Text(vm.partial)
                if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (vm.loaded == null) Text("لتسأل، شغّل نموذجاً من «النماذج». المحادثات القديمة متاحة دائماً.")
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("ابحث عن مقتبس في ملفاتك") })
                hits.forEach { h ->
                    val source = "${files.find { it.id == h.fileId }?.name.orEmpty()} (${h.number})"
                    OutlinedButton(onClick = { quote = "[$source]\n${h.text.take(1500)}"; search = "" }) {
                        Text("$source: ${h.text.take(50)}")
                    }
                }
                if (quote.isNotEmpty()) {
                    Text("المقتبس المرفق:\n$quote", maxLines = 6)
                    TextButton(onClick = { quote = "" }) { Text("إزالة المقتبس") }
                }
                OutlinedTextField(question, { question = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("سؤالك") })
                Button(
                    enabled = vm.loaded != null && !vm.busy && question.isNotBlank(),
                    onClick = { vm.send(question.trim(), quote); question = ""; quote = "" }
                ) { Text("إرسال") }
            }
        }
    }
}

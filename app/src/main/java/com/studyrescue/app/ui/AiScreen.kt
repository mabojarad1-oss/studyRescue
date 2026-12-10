package com.studyrescue.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.studyrescue.app.data.*
import kotlinx.coroutines.delay

private const val COST = "تنبيه تكلفة: الطلبات تُحاسَب من حسابك لدى المزود حسب الاستخدام. اشتراك ChatGPT أو Claude أو Gemini لا يعني بالضرورة وجود API مجاني. راجع صفحة أسعار المزود قبل التفعيل."

@Composable
fun AiScreen(vm: AiViewModel = viewModel()) {
    val messages by remember { vm.chat.all() }.collectAsStateWithLifecycle(emptyList())
    val files by remember { vm.files.observeAll() }.collectAsStateWithLifecycle(emptyList())
    var tab by rememberSaveable { mutableStateOf("chat") }
    var use by rememberSaveable { mutableStateOf("local") }
    var question by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var quote by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf(emptyList<Hit>()) }
    var tick by remember { mutableStateOf(0) }
    var consent by remember { mutableStateOf<Provider?>(null) }
    var confirmQuote by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { while (tab == "models") { delay(1000); tick++ } }
    LaunchedEffect(search) {
        val q = normalize(search)
        hits = if (q.isEmpty()) emptyList() else vm.files.search(q, null).take(5)
    }
    val active = if (use == "local" || Provider.entries.any { it.id == use && vm.enabled(it) }) use else "local"
    val cloud = Provider.entries.find { it.id == active }
    fun label(id: String) = if (id == "local") "محلي" else Provider.entries.find { it.id == id }?.label.orEmpty()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tab == "chat", { tab = "chat" }, { Text("المحادثة") })
                FilterChip(tab == "models", { tab = "models" }, { Text("النماذج المحلية") })
                FilterChip(tab == "hub", { tab = "hub" }, { Text("المزودون") })
            }
            if (vm.notice.isNotEmpty()) Text(vm.notice)
        }
        when (tab) {
            "models" -> items(MODELS) { m ->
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
            }
            "hub" -> {
                item { Text(COST) }
                items(Provider.entries) { p ->
                    var key by remember { mutableStateOf("") }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row {
                                Text(p.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Switch(
                                    checked = vm.enabled(p),
                                    enabled = vm.hasKey(p) && vm.model(p).isNotBlank(),
                                    onCheckedChange = { if (it) consent = p else vm.setEnabled(p, false) }
                                )
                            }
                            Text(if (vm.hasKey(p)) "مفتاح محفوظ ومشفّر" else "لا يوجد مفتاح")
                            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("مفتاح API") },
                                singleLine = true, visualTransformation = PasswordVisualTransformation())
                            Row {
                                TextButton(enabled = key.isNotBlank(), onClick = { vm.saveKey(p, key); key = "" }) { Text("حفظ المفتاح") }
                                TextButton(enabled = vm.hasKey(p), onClick = { vm.deleteKey(p) }) { Text("حذف المفتاح") }
                            }
                            OutlinedTextField(vm.model(p), { vm.setModel(p, it) }, Modifier.fillMaxWidth(),
                                label = { Text("اسم النموذج") }, singleLine = true)
                            TextButton(enabled = vm.hasKey(p), onClick = { vm.test(p) }) { Text("اختبار الاتصال وجلب النماذج") }
                            if (vm.testMsg.startsWith(p.label)) {
                                Text(vm.testMsg)
                                vm.testModels.forEach { TextButton(onClick = { vm.setModel(p, it) }) { Text(it) } }
                            }
                        }
                    }
                }
            }
            else -> {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(active == "local", { use = "local" }, { Text("محلي") })
                        Provider.entries.filter { vm.enabled(it) }.forEach { p ->
                            FilterChip(active == p.id, { use = p.id }, { Text(p.label) })
                        }
                    }
                    if (messages.isNotEmpty()) TextButton(enabled = !vm.busy, onClick = { vm.clear() }) { Text("مسح المحادثة") }
                }
                items(messages, key = { it.id }) { m ->
                    Card(Modifier.fillMaxWidth()) {
                        Text((if (m.fromUser) "أنت: " else "المساعد (${label(m.provider)}): ") + m.text, Modifier.padding(12.dp))
                    }
                }
                item {
                    if (vm.partial.isNotEmpty()) Text(vm.partial)
                    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (cloud == null && vm.loaded == null) Text("لتسأل محلياً شغّل نموذجاً، أو فعّل مزوداً من «المزودون». المحادثات القديمة متاحة دائماً.")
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
                        enabled = (cloud != null || vm.loaded != null) && !vm.busy && question.isNotBlank(),
                        onClick = { if (cloud != null && quote.isNotEmpty()) confirmQuote = true else { vm.send(question.trim(), quote, active); question = ""; quote = "" } }
                    ) { Text("إرسال") }
                }
            }
        }
    }

    consent?.let { p ->
        AlertDialog(
            onDismissRequest = { consent = null },
            title = { Text("تفعيل ${p.label}؟") },
            text = { Text("سيُرسل نص سؤالك إلى خوادم ${p.label} عند استخدامه، ولن يُرسل أي مقتبس من ملفاتك إلا بموافقتك في كل مرة.\n\n$COST") },
            confirmButton = { TextButton(onClick = { vm.setEnabled(p, true); consent = null }) { Text("أوافق وأفعّل") } },
            dismissButton = { TextButton(onClick = { consent = null }) { Text("إلغاء") } }
        )
    }
    if (confirmQuote) {
        AlertDialog(
            onDismissRequest = { confirmQuote = false },
            title = { Text("إرسال مقتبس من ملفاتك؟") },
            text = { Text("سيُرسل هذا النص إلى ${cloud?.label}:\n\n${quote.take(300)}") },
            confirmButton = {
                TextButton(onClick = { vm.send(question.trim(), quote, active); question = ""; quote = ""; confirmQuote = false }) { Text("أرسل") }
            },
            dismissButton = { TextButton(onClick = { confirmQuote = false }) { Text("إلغاء") } }
        )
    }
}

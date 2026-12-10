package com.studyrescue.app.ui

import android.app.ActivityManager
import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.*
import com.studyrescue.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class Model(val name: String, val file: String, val url: String, val mb: Long, val minRamMb: Long, val freeRamMb: Long)

val MODELS = listOf(
    Model("Qwen3 0.6B (خفيف، عربيته محدودة)", "Qwen3-0.6B.litertlm",
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm", 600, 3500, 1000),
    Model("Gemma 4 E2B (أكبر)", "gemma-4-E2B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm", 2600, 5400, 2000)
)

class AiViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val chat = db.chatDao()
    val files = db.fileDao()
    private val prefs = app.getSharedPreferences("ai", Context.MODE_PRIVATE)
    private val downloads = app.getSystemService(DownloadManager::class.java)
    private var engine: Engine? = null
    var loaded by mutableStateOf<Model?>(null); private set
    var busy by mutableStateOf(false); private set
    var notice by mutableStateOf(""); private set
    var partial by mutableStateOf(""); private set

    private fun dir() = getApplication<Application>().getExternalFilesDir(null)
    private fun target(m: Model) = File(dir(), m.file)
    private fun memory() = ActivityManager.MemoryInfo().also {
        getApplication<Application>().getSystemService(ActivityManager::class.java).getMemoryInfo(it)
    }

    fun problem(m: Model): String? = when {
        Build.SUPPORTED_ABIS.none { it == "arm64-v8a" || it == "x86_64" } -> "المعالج غير 64-bit"
        memory().totalMem / 1_000_000 < m.minRamMb -> "ذاكرة الجهاز أقل من المطلوب"
        else -> null
    }

    fun installed(m: Model) = target(m).exists()

    /** Also finalizes a finished download. */
    fun status(m: Model): String {
        if (installed(m)) return "جاهز"
        val id = prefs.getLong(m.file, -1)
        if (id < 0) return "غير مثبت"
        downloads.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) return "خطأ: أُلغي التنزيل"
            fun long(name: String) = c.getLong(c.getColumnIndexOrThrow(name))
            return when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_FAILED -> "خطأ في التنزيل (${long(DownloadManager.COLUMN_REASON)})"
                DownloadManager.STATUS_SUCCESSFUL ->
                    if (File(dir(), m.file + ".part").renameTo(target(m))) "جاهز" else "خطأ في حفظ الملف"
                else -> "جارٍ التنزيل: ${long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR) / 1_000_000} MB"
            }
        }
    }

    fun download(m: Model) {
        remove(m)
        val folder = dir()
        if (folder == null || folder.usableSpace / 1_000_000 < m.mb + 500) {
            notice = "المساحة لا تكفي. المطلوب ${m.mb + 500} MB"
            return
        }
        val request = DownloadManager.Request(Uri.parse(m.url))
            .setTitle(m.file)
            .setDestinationInExternalFilesDir(getApplication(), null, m.file + ".part")
        prefs.edit().putLong(m.file, downloads.enqueue(request)).apply()
    }

    /** Cancels a download or deletes the model. */
    fun remove(m: Model) {
        if (busy) return
        if (loaded == m) stop()
        val id = prefs.getLong(m.file, -1)
        if (id >= 0) downloads.remove(id)
        prefs.edit().remove(m.file).apply()
        target(m).delete()
        File(dir(), m.file + ".part").delete()
    }

    fun load(m: Model) = viewModelScope.launch {
        if (busy) return@launch
        problem(m)?.let { notice = it; return@launch }
        stop()
        if (memory().availMem / 1_000_000 < m.freeRamMb) {
            notice = "الذاكرة الحرة لا تكفي. أغلق بعض التطبيقات."
            return@launch
        }
        busy = true
        notice = "جارٍ تشغيل النموذج…"
        try {
            engine = withContext(Dispatchers.IO) {
                val config = EngineConfig(modelPath = target(m).path, backend = Backend.CPU(),
                    cacheDir = getApplication<Application>().cacheDir.path)
                Engine(config).also { it.initialize() }
            }
            loaded = m
            notice = ""
        } catch (e: Exception) {
            notice = "فشل التشغيل: ${e.message}"
        } finally {
            busy = false
        }
    }

    fun stop() {
        if (busy) return
        engine?.close()
        engine = null
        loaded = null
    }

    var rev by mutableStateOf(0); private set
    var testMsg by mutableStateOf(""); private set
    var testModels by mutableStateOf(emptyList<String>()); private set
    private val app get() = getApplication<Application>()

    fun enabled(p: Provider) = rev >= 0 && prefs.getBoolean("${p.id}_on", false) && Secrets.get(app, p.id) != null
    fun hasKey(p: Provider) = rev >= 0 && Secrets.get(app, p.id) != null
    fun model(p: Provider) = rev.let { prefs.getString("${p.id}_model", p.defaultModel).orEmpty() }
    fun setModel(p: Provider, m: String) { prefs.edit().putString("${p.id}_model", m.trim()).apply(); rev++ }
    fun setEnabled(p: Provider, on: Boolean) { prefs.edit().putBoolean("${p.id}_on", on).apply(); rev++ }
    fun saveKey(p: Provider, key: String) { Secrets.put(app, p.id, key.trim()); rev++ }
    fun deleteKey(p: Provider) { Secrets.remove(app, p.id); setEnabled(p, false) }

    fun test(p: Provider) = viewModelScope.launch {
        val key = Secrets.get(app, p.id) ?: return@launch
        testMsg = "${p.label}: جارٍ الاختبار…"
        testModels = emptyList()
        try {
            val all = withContext(Dispatchers.IO) { Cloud.models(p, key) }
            testMsg = "${p.label}: الاتصال ناجح. اضغط اسم نموذج لاختياره."
            testModels = all.filter { p != Provider.OPENAI || it.startsWith("gpt") }.take(12)
        } catch (e: CloudException) {
            testMsg = "${p.label}: ${e.message}"
        }
    }

    fun send(question: String, quote: String, provider: String) = viewModelScope.launch {
        val cloud = Provider.entries.find { it.id == provider }
        if (busy || (cloud == null && engine == null)) return@launch
        busy = true
        notice = ""
        val prompt = if (quote.isEmpty()) question
        else "أجب بالعربية اعتماداً على المقتبس، واذكر مصدره.\n$quote\n\nالسؤال: $question"
        try {
            chat.add(Msg(fromUser = true, text = if (quote.isEmpty()) question else "$question\n\n$quote", provider = provider))
            val reply = withContext(Dispatchers.IO) {
                if (cloud != null) Cloud.ask(cloud, Secrets.get(app, cloud.id).orEmpty(), model(cloud), prompt)
                else {
                    engine!!.createConversation().use { c -> c.sendMessageAsync(prompt).collect { partial += it.toString() } }
                    partial
                }
            }
            chat.add(Msg(fromUser = false, text = reply.replace(Regex("(?s)<think>.*?</think>"), "").trim(), provider = provider))
        } catch (e: Exception) {
            notice = "تعذر الرد: ${e.message}" +
                if (cloud != null && MODELS.any { installed(it) }) ". يمكنك اختيار «محلي» من الأعلى (لن أحوّل تلقائياً)." else ""
        } finally {
            partial = ""
            busy = false
        }
    }

    fun clear() = viewModelScope.launch { chat.clear() }

    override fun onCleared() { if (!busy) engine?.close() }
}

package com.studyrescue.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

enum class Provider(val id: String, val label: String, val defaultModel: String) {
    OPENAI("openai", "OpenAI", ""),
    CLAUDE("claude", "Claude", "claude-haiku-5-5"),
    GEMINI("gemini", "Gemini", "")
}

class CloudException(message: String) : Exception(message)

object Cloud {
    private fun http(method: String, url: String, headers: Map<String, String>, body: String? = null): String = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = 90_000
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code >= 400) throw CloudException(when (code) {
            401, 403 -> "المفتاح مرفوض أو لا يملك الصلاحية"
            404 -> "النموذج غير موجود"
            429 -> "تجاوزت الحد المسموح أو انتهى الرصيد (429)"
            in 500..599 -> "خطأ في خادم المزود ($code)"
            else -> "خطأ ($code)"
        })
        text
    } catch (e: CloudException) { throw e
    } catch (e: UnknownHostException) { throw CloudException("لا يوجد اتصال بالإنترنت")
    } catch (e: SocketTimeoutException) { throw CloudException("انتهت مهلة الاتصال")
    } catch (e: IOException) { throw CloudException("تعذر الاتصال: ${e.message}") }

    private fun headers(p: Provider, key: String) = when (p) {
        Provider.OPENAI -> mapOf("Authorization" to "Bearer $key")
        Provider.CLAUDE -> mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
        Provider.GEMINI -> mapOf("x-goog-api-key" to key)
    }

    /** Lists model ids. Listing models does not generate text, so it should not consume tokens. */
    fun models(p: Provider, key: String): List<String> = try {
        val url = when (p) {
            Provider.OPENAI -> "https://api.openai.com/v1/models"
            Provider.CLAUDE -> "https://api.anthropic.com/v1/models"
            Provider.GEMINI -> "https://generativelanguage.googleapis.com/v1beta/models"
        }
        val json = JSONObject(http("GET", url, headers(p, key)))
        if (p == Provider.GEMINI) json.getJSONArray("models").names { it.getString("name").removePrefix("models/") }
        else json.getJSONArray("data").names { it.getString("id") }
    } catch (e: JSONException) { throw CloudException("رد غير متوقع من المزود") }

    fun ask(p: Provider, key: String, model: String, prompt: String): String = try {
        when (p) {
            Provider.OPENAI -> JSONObject(http("POST", "https://api.openai.com/v1/chat/completions", headers(p, key),
                JSONObject().put("model", model).put("messages", JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt))).toString()))
                .getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            Provider.CLAUDE -> JSONObject(http("POST", "https://api.anthropic.com/v1/messages", headers(p, key),
                JSONObject().put("model", model).put("max_tokens", 1500).put("messages", JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt))).toString()))
                .getJSONArray("content").getJSONObject(0).getString("text")
            Provider.GEMINI -> JSONObject(http("POST",
                "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent", headers(p, key),
                JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", prompt))))).toString()))
                .getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0).getString("text")
        }
    } catch (e: JSONException) { throw CloudException("رد غير متوقع أو فارغ من المزود") }

    private fun JSONArray.names(f: (JSONObject) -> String) = (0 until length()).map { f(getJSONObject(it)) }
}

package com.galaxyportal.app.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.TranslatedBlockOverlay
import com.galaxyportal.app.data.TranslationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Keyless online translation client with multi-engine automatic fallback
 * (Edge/Bing Translator -> Google Translate free endpoint -> MyMemory),
 * plus optional Youdao quick dictionary gloss for single English words/phrases.
 */
object TranslationClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(7, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; SM-S9380) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var cachedEdgeToken: String? = null

    @Volatile
    private var cachedEdgeTokenExpiryMs: Long = 0L

    suspend fun translate(
        text: String,
        targetLangOverride: String? = null
    ): Result<TranslationResult> = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("待翻译文本为空"))
        }

        val inputIsChinese = TextSegmenter.isPrimarilyChinese(clean)
        val targetLang = targetLangOverride ?: if (inputIsChinese) "en" else "zh-Hans"

        val shouldFetchDict = !inputIsChinese &&
            targetLang.startsWith("zh") &&
            clean.length <= 42 &&
            clean.split(Regex("\\s+")).size <= 3

        coroutineScope {
            val dictDeferred = async {
                if (shouldFetchDict) fetchYoudaoDictGloss(clean) else null
            }

            // Engine 1: Microsoft Edge / Bing Translator (very stable in Mainland China & globally)
            val edgeResult = runCatching { translateWithEdge(clean, targetLang) }.getOrNull()
            if (edgeResult != null) {
                val gloss = dictDeferred.await()
                return@coroutineScope Result.success(edgeResult.copy(dictGloss = gloss))
            }

            // Engine 2: Google Translate free gtx endpoint
            val googleResult = runCatching { translateWithGoogle(clean, targetLang) }.getOrNull()
            if (googleResult != null) {
                val gloss = dictDeferred.await()
                return@coroutineScope Result.success(googleResult.copy(dictGloss = gloss))
            }

            // Engine 3: MyMemory free endpoint
            val myMemoryResult = runCatching { translateWithMyMemory(clean, inputIsChinese, targetLang) }.getOrNull()
            if (myMemoryResult != null) {
                val gloss = dictDeferred.await()
                return@coroutineScope Result.success(myMemoryResult.copy(dictGloss = gloss))
            }

            // Fallback: if we at least got Youdao dictionary gloss, return it!
            val gloss = dictDeferred.await()
            if (!gloss.isNullOrBlank()) {
                return@coroutineScope Result.success(
                    TranslationResult(
                        originalText = clean,
                        translatedText = gloss,
                        sourceLang = "en",
                        targetLang = targetLang,
                        engineName = "有道词典",
                        dictGloss = gloss
                    )
                )
            }

            Result.failure(IllegalStateException("翻译请求失败，请检查网络连接后重试"))
        }
    }

    /**
     * Batch-translates on-screen text blocks for full-screen immersive in-place overlay translation.
     * Uses Microsoft Edge batch JSON API (single HTTP call!) with parallel Google fallback.
     */
    suspend fun translateBlocksForOverlay(
        blocks: List<ScreenTextBlock>,
        screenshot: Bitmap?,
        targetLangOverride: String? = null
    ): Result<List<TranslatedBlockOverlay>> = withContext(Dispatchers.IO) {
        val candidates = blocks
            .filter { it.text.trim().length >= 2 }
            .take(24)

        if (candidates.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("画面中暂无可翻译文字"))
        }

        val combinedSample = candidates.joinToString(" ") { it.text }
        val targetLang = targetLangOverride ?: if (TextSegmenter.isPrimarilyChinese(combinedSample)) "en" else "zh-Hans"

        // Batch attempt 1: Edge Translator native batch array (single fast request!)
        val batchTranslated = runCatching {
            translateBatchWithEdge(candidates.map { it.text.trim() }, targetLang)
        }.getOrNull()

        val translatedList = if (batchTranslated != null && batchTranslated.size == candidates.size) {
            batchTranslated
        } else {
            // Fallback: translate in parallel with Google/MyMemory
            coroutineScope {
                candidates.map { blk ->
                    async {
                        runCatching { translateWithGoogle(blk.text.trim(), targetLang).translatedText }
                            .getOrElse { blk.text.trim() }
                    }
                }.map { it.await() }
            }
        }

        val overlays = candidates.mapIndexed { idx, block ->
            val bgColor = sampleBlockBackgroundColor(screenshot, block.bounds)
            val luma = (Color.red(bgColor) * 299 + Color.green(bgColor) * 587 + Color.blue(bgColor) * 114) / 1000
            TranslatedBlockOverlay(
                blockId = block.id,
                bounds = block.bounds,
                originalText = block.text.trim(),
                translatedText = translatedList.getOrElse(idx) { block.text.trim() },
                bgColorArgb = bgColor,
                isDarkBg = luma < 138
            )
        }
        Result.success(overlays)
    }

    private fun translateBatchWithEdge(texts: List<String>, targetLang: String): List<String> {
        val token = getEdgeAuthToken()
        val payload = JSONArray().apply {
            texts.forEach { put(JSONObject().put("Text", it)) }
        }.toString()
        val url = "https://api-edge.cognitive.microsofttranslator.com/translate?from=&to=$targetLang&api-version=3.0"

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("User-Agent", USER_AGENT)
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 401) {
                cachedEdgeToken = null
                cachedEdgeTokenExpiryMs = 0L
            }
            if (!resp.isSuccessful) error("Edge batch HTTP ${resp.code}")
            val arr = JSONArray(resp.body?.string().orEmpty())
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val translated = item.getJSONArray("translations").getJSONObject(0).getString("text").trim()
                out += translated
            }
            return out
        }
    }

    private fun sampleBlockBackgroundColor(screenshot: Bitmap?, bounds: Rect): Int {
        if (screenshot == null || screenshot.isRecycled) return Color.argb(235, 24, 28, 36)
        val w = screenshot.width
        val h = screenshot.height
        val points = listOf(
            (bounds.left + 2).coerceIn(0, w - 1) to (bounds.top + 2).coerceIn(0, h - 1),
            (bounds.right - 2).coerceIn(0, w - 1) to (bounds.top + 2).coerceIn(0, h - 1),
            (bounds.left + 2).coerceIn(0, w - 1) to (bounds.bottom - 2).coerceIn(0, h - 1),
            (bounds.right - 2).coerceIn(0, w - 1) to (bounds.bottom - 2).coerceIn(0, h - 1)
        )
        var rSum = 0
        var gSum = 0
        var bSum = 0
        points.forEach { (x, y) ->
            val c = screenshot.getPixel(x, y)
            rSum += Color.red(c)
            gSum += Color.green(c)
            bSum += Color.blue(c)
        }
        return Color.argb(242, rSum / points.size, gSum / points.size, bSum / points.size)
    }

    private fun getEdgeAuthToken(): String {
        val now = System.currentTimeMillis()
        val existing = cachedEdgeToken
        if (!existing.isNullOrBlank() && now < cachedEdgeTokenExpiryMs) {
            return existing
        }

        val req = Request.Builder()
            .url("https://edge.microsoft.com/translate/auth")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Edge auth HTTP ${resp.code}")
            val token = resp.body?.string()?.trim().orEmpty()
            if (token.length < 20) error("Invalid Edge token")
            cachedEdgeToken = token
            cachedEdgeTokenExpiryMs = now + 7 * 60 * 1000L
            return token
        }
    }

    private fun translateWithEdge(text: String, targetLang: String): TranslationResult {
        val token = getEdgeAuthToken()
        val payload = JSONArray().put(JSONObject().put("Text", text)).toString()
        val url = "https://api-edge.cognitive.microsofttranslator.com/translate?from=&to=$targetLang&api-version=3.0"

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("User-Agent", USER_AGENT)
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 401) {
                cachedEdgeToken = null
                cachedEdgeTokenExpiryMs = 0L
            }
            if (!resp.isSuccessful) error("Edge translate HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val arr = JSONArray(body)
            val first = arr.getJSONObject(0)
            val detected = first.optJSONObject("detectedLanguage")?.optString("language").orEmpty()
            val translated = first.getJSONArray("translations").getJSONObject(0).getString("text").trim()
            if (translated.isEmpty()) error("Empty translation")

            return TranslationResult(
                originalText = text,
                translatedText = translated,
                sourceLang = detected.ifBlank { "auto" },
                targetLang = targetLang,
                engineName = "Bing 翻译"
            )
        }
    }

    private fun translateWithGoogle(text: String, targetLang: String): TranslationResult {
        val tl = if (targetLang == "zh-Hans") "zh-CN" else targetLang
        val encoded = URLEncoder.encode(text, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$tl&dt=t&q=$encoded"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Google translate HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val root = JSONArray(body)
            val segments = root.getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                sb.append(seg.optString(0))
            }
            val translated = sb.toString().trim()
            if (translated.isEmpty()) error("Empty Google translation")
            val detected = root.optString(2).ifBlank { "auto" }

            return TranslationResult(
                originalText = text,
                translatedText = translated,
                sourceLang = detected,
                targetLang = targetLang,
                engineName = "Google 翻译"
            )
        }
    }

    private fun translateWithMyMemory(
        text: String,
        inputIsChinese: Boolean,
        targetLang: String
    ): TranslationResult {
        val src = if (inputIsChinese) "zh-CN" else "en"
        val dst = if (targetLang.startsWith("zh")) "zh-CN" else targetLang
        val encoded = URLEncoder.encode(text.take(450), "UTF-8")
        val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$src|$dst"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("MyMemory HTTP ${resp.code}")
            val root = JSONObject(resp.body?.string().orEmpty())
            val translated = root.optJSONObject("responseData")?.optString("translatedText")?.trim().orEmpty()
            if (translated.isEmpty()) error("Empty MyMemory result")
            return TranslationResult(
                originalText = text,
                translatedText = translated,
                sourceLang = src,
                targetLang = targetLang,
                engineName = "MyMemory"
            )
        }
    }

    private fun fetchYoudaoDictGloss(query: String): String? = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://dict.youdao.com/suggest?num=2&ver=3.0&doctype=json&cache=false&le=en&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val root = JSONObject(resp.body?.string().orEmpty())
            val entries = root.optJSONObject("data")?.optJSONArray("entries") ?: return@runCatching null
            if (entries.length() == 0) return@runCatching null
            val entry = entries.getJSONObject(0)
            val explain = entry.optString("explain").trim()
            explain.ifBlank { null }
        }
    }.getOrNull()
}

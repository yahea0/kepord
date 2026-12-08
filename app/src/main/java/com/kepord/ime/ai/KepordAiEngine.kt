package com.kepord.ime.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AiReplyResult(
    val success: Boolean,
    val text: String,
    val usedKeyLabel: String = "",
    val switchedKeysCount: Int = 0,
    val usedWebSearch: Boolean = false,
    val sourcesText: String = ""
)

data class FetchModelsResult(
    val success: Boolean,
    val models: List<AiModelInfo> = emptyList(),
    val message: String = ""
)

class KepordAiEngine(private val aiPrefs: KepordAiPrefs) {

    suspend fun fetchAvailableModels(): FetchModelsResult = withContext(Dispatchers.IO) {
        val st = aiPrefs.current()
        val provider = st.provider
        val baseUrl = resolveBaseUrl(st)

        val providerKeys = st.keys.filter { it.provider == provider }
        if (providerKeys.isEmpty()) {
            return@withContext FetchModelsResult(
                success = false,
                message = "أضف مفتاح API واحد على الأقل لمزود ${provider.titleAr} أولاً."
            )
        }

        val candidates = selectCandidateKeys(st).ifEmpty { providerKeys }
        var lastErr = "تعذّر جلب النماذج"
        var networkFailures = 0

        for (keyEntry in candidates) {
            val cleanKey = KepordAiPrefs.sanitizeApiKey(keyEntry.apiKey)
            if (cleanKey.isEmpty()) continue

            var res = when (provider) {
                AiProvider.GEMINI -> httpGet(
                    "$baseUrl/models?pageSize=200",
                    mapOf("x-goog-api-key" to cleanKey)
                )
                else -> httpGet(
                    "$baseUrl/models",
                    mapOf("Authorization" to "Bearer $cleanKey")
                )
            }

            if (provider == AiProvider.CUSTOM_OPENAI && res.code == 404 && !baseUrl.endsWith("/v1")) {
                res = httpGet("$baseUrl/v1/models", mapOf("Authorization" to "Bearer $cleanKey"))
            }

            if (res.code == -1) {
                if (res.body.startsWith(PERMISSION_ERR_PREFIX)) {
                    return@withContext FetchModelsResult(
                        success = false,
                        message = "ينقص التطبيق إذن الإنترنت (INTERNET) في AndroidManifest.xml."
                    )
                }
                networkFailures++
                lastErr = "خطأ اتصال بالشبكة: ${res.body}"
                if (networkFailures >= 2) break
                continue
            }

            if (res.code in 200..299) {
                val parsed = parseModelsResponse(provider, res.body)
                if (parsed.isNotEmpty()) {
                    markKeyHealthy(keyEntry.id)
                    aiPrefs.update { cur ->
                        val curClean = cur.selectedModel.trim().removePrefix("models/")
                        val nextModel = if (parsed.any { it.id == curClean }) {
                            curClean
                        } else {
                            pickBestDefaultModel(provider, parsed)
                        }
                        cur.copy(fetchedModels = parsed, selectedModel = nextModel)
                    }
                    return@withContext FetchModelsResult(
                        success = true,
                        models = parsed,
                        message = "تم استجلاب ${parsed.size} نموذج متاح بنجاح (${keyEntry.label})"
                    )
                } else {
                    lastErr = "لم يرجع المزود قائمة نماذج صالحة."
                }
            } else {
                lastErr = classifyAndRecordKeyFailure(keyEntry, res.code, res.body)
                if (!shouldRetryNextKey(res.code, res.body)) break
            }
        }

        return@withContext FetchModelsResult(success = false, message = lastErr)
    }

    suspend fun sendChat(
        history: List<AiChatMessage>,
        userPrompt: String
    ): AiReplyResult = withContext(Dispatchers.IO) {
        val st = aiPrefs.current()
        val provider = st.provider
        val baseUrl = resolveBaseUrl(st)
        val rawSelectedModel = st.selectedModel.trim().removePrefix("models/").ifBlank { provider.defaultModel }

        val providerKeys = st.keys.filter { it.provider == provider }
        if (providerKeys.isEmpty()) {
            return@withContext AiReplyResult(
                success = false,
                text = "لا يوجد مفتاح API مضاف لـ ${provider.titleAr}.\nأضف مفتاحاً (حتى 100 مفتاح للتبديل التلقائي) من إعدادات التطبيق ← تبويب الذكاء."
            )
        }

        val candidates = selectCandidateKeys(st)
        if (candidates.isEmpty()) {
            return@withContext AiReplyResult(
                success = false,
                text = "جميع المفاتيح المضافة (${providerKeys.size}) متوقفة حالياً.\nافتح تبويب الذكاء واضغط (إعادة تنشيط الكل) أو تأكد من صحة المفاتيح."
            )
        }

        val cleanHistory = history.filterNot { it.isError }

        var cachedSnippet: String? = null
        val getLiveWebSnippet: () -> String = {
            cachedSnippet ?: fetchLiveWebSnippet(userPrompt).also { cachedSnippet = it }
        }

        val nonGeminiSnippet = if (st.webSearchEnabled && (provider == AiProvider.OPENAI || provider == AiProvider.CUSTOM_OPENAI)) {
            getLiveWebSnippet()
        } else {
            ""
        }

        var switchedCount = 0
        var lastErrorMsg = "تعذّر الاتصال بالنموذج."
        var consecutiveNetErrors = 0

        for ((attemptIdx, keyEntry) in candidates.withIndex()) {
            if (attemptIdx > 0) switchedCount++

            val cleanKey = KepordAiPrefs.sanitizeApiKey(keyEntry.apiKey)
            if (cleanKey.isEmpty()) {
                classifyAndRecordKeyFailure(keyEntry, 401, "API_KEY_INVALID")
                continue
            }

            if (provider == AiProvider.GEMINI) {
                val modelChain = buildGeminiModelFallbackChain(rawSelectedModel)
                var result: InternalCallResult? = null
                var succeededModel = rawSelectedModel

                for ((mIdx, tryModel) in modelChain.withIndex()) {
                    val callRes = callGemini(
                        baseUrl = baseUrl,
                        model = tryModel,
                        apiKey = cleanKey,
                        systemPrompt = st.systemPrompt,
                        history = cleanHistory,
                        userPrompt = userPrompt,
                        webSearch = st.webSearchEnabled,
                        getLiveWebSnippet = getLiveWebSnippet
                    )
                    result = callRes
                    if (callRes.httpCode in 200..299 && callRes.reply != null && callRes.reply.success) {
                        succeededModel = tryModel
                        break
                    }
                    if (!isGeminiModelFallbackError(callRes.httpCode, callRes.rawBody) || mIdx == modelChain.lastIndex) {
                        break
                    }
                }

                val finalRes = result ?: InternalCallResult(-1, "Empty response", null)
                if (finalRes.httpCode == -1) {
                    if (finalRes.rawBody.startsWith(PERMISSION_ERR_PREFIX)) {
                        return@withContext AiReplyResult(
                            success = false,
                            text = "التطبيق يفتقد إذن الإنترنت (INTERNET) في AndroidManifest.xml."
                        )
                    }
                    consecutiveNetErrors++
                    lastErrorMsg = "تعذّر الوصول للشبكة: ${finalRes.rawBody}"
                    if (consecutiveNetErrors >= 2) break
                    continue
                }
                consecutiveNetErrors = 0

                if (finalRes.httpCode in 200..299 && finalRes.reply != null && finalRes.reply.success) {
                    if (succeededModel != rawSelectedModel) {
                        aiPrefs.update { cur -> cur.copy(selectedModel = succeededModel) }
                    }
                    markKeyHealthy(keyEntry.id, advanceRoundRobin = true)
                    return@withContext finalRes.reply.copy(
                        usedKeyLabel = keyEntry.label,
                        switchedKeysCount = switchedCount
                    )
                } else {
                    lastErrorMsg = classifyAndRecordKeyFailure(keyEntry, finalRes.httpCode, finalRes.rawBody)
                    if (!shouldRetryNextKey(finalRes.httpCode, finalRes.rawBody)) break
                }
            } else {
                val result = callOpenAiCompatible(
                    provider = provider,
                    baseUrl = baseUrl,
                    model = rawSelectedModel,
                    apiKey = cleanKey,
                    systemPrompt = st.systemPrompt,
                    history = cleanHistory,
                    userPrompt = userPrompt,
                    webSearch = st.webSearchEnabled,
                    liveWebSnippet = nonGeminiSnippet
                )

                if (result.httpCode == -1) {
                    if (result.rawBody.startsWith(PERMISSION_ERR_PREFIX)) {
                        return@withContext AiReplyResult(
                            success = false,
                            text = "التطبيق يفتقد إذن الإنترنت (INTERNET) في AndroidManifest.xml."
                        )
                    }
                    consecutiveNetErrors++
                    lastErrorMsg = "تعذّر الوصول للشبكة: ${result.rawBody}"
                    if (consecutiveNetErrors >= 2) break
                    continue
                }
                consecutiveNetErrors = 0

                if (result.httpCode in 200..299 && result.reply != null) {
                    markKeyHealthy(keyEntry.id, advanceRoundRobin = true)
                    return@withContext result.reply.copy(
                        usedKeyLabel = keyEntry.label,
                        switchedKeysCount = switchedCount
                    )
                } else {
                    lastErrorMsg = classifyAndRecordKeyFailure(keyEntry, result.httpCode, result.rawBody)
                    if (!shouldRetryNextKey(result.httpCode, result.rawBody)) break
                }
            }
        }

        return@withContext AiReplyResult(
            success = false,
            text = "تعذر الرد بعد تجربة ${switchedCount + 1} مفتاح:\n$lastErrorMsg",
            switchedKeysCount = switchedCount
        )
    }

    private data class InternalCallResult(
        val httpCode: Int,
        val rawBody: String,
        val reply: AiReplyResult?
    )

    private fun buildGeminiModelFallbackChain(primary: String): List<String> {
        val defaults = listOf(
            primary,
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3-flash-preview",
            "gemini-2.5-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.0-flash"
        )
        return defaults.map { it.trim().removePrefix("models/") }.filter { it.isNotEmpty() }.distinct()
    }

    private fun isGeminiModelFallbackError(code: Int, body: String): Boolean {
        val lower = body.lowercase(Locale.ROOT)
        if (code == 404) return true
        if (code == 400 && (lower.contains("not found") || lower.contains("not supported") || lower.contains("deprecated"))) {
            return true
        }
        if (code == 429 && (lower.contains("limit: 0") || lower.contains("free_tier") || lower.contains("freetier"))) {
            return true
        }
        return false
    }

    private fun callGemini(
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userPrompt: String,
        webSearch: Boolean,
        getLiveWebSnippet: () -> String
    ): InternalCallResult {
        val cleanModel = model.trim().removePrefix("models/")
        val url = "$baseUrl/models/$cleanModel:generateContent"
        val headers = mapOf(
            "x-goog-api-key" to apiKey,
            "Content-Type" to "application/json"
        )

        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

        fun buildEffectiveSystem(extraWebSnippet: String): String {
            return buildString {
                if (systemPrompt.isNotBlank()) append(systemPrompt)
                append("\nالتاريخ والوقت الحالي: ").append(nowStr)
                if (extraWebSnippet.isNotBlank()) {
                    append("\n\nبيانات حية من الإنترنت للإجابة بدقة على سؤال المستخدم:\n")
                    append(extraWebSnippet)
                }
            }.trim()
        }

        fun buildNormalizedContents(prependSystem: String): JSONArray {
            val turns = mutableListOf<Pair<String, String>>()
            for (msg in history.takeLast(10)) {
                val role = if (msg.isUser) "user" else "model"
                val text = msg.text.trim()
                if (text.isEmpty()) continue
                if (turns.isEmpty() && role == "model") continue
                if (turns.isNotEmpty() && turns.last().first == role) {
                    val prev = turns.removeAt(turns.lastIndex)
                    turns.add(role to "${prev.second}\n$text")
                } else {
                    turns.add(role to text)
                }
            }

            val finalUserText = if (prependSystem.isNotBlank()) {
                "$prependSystem\n\n$userPrompt"
            } else {
                userPrompt
            }

            if (turns.isNotEmpty() && turns.last().first == "user") {
                val prev = turns.removeAt(turns.lastIndex)
                turns.add("user" to "${prev.second}\n$finalUserText")
            } else {
                turns.add("user" to finalUserText)
            }

            val arr = JSONArray()
            for ((role, text) in turns) {
                arr.put(
                    JSONObject().apply {
                        put("role", role)
                        put("parts", JSONArray().put(JSONObject().put("text", text)))
                    }
                )
            }
            return arr
        }

        fun buildBody(
            includeGoogleSearchTool: Boolean,
            includeSystemInstruction: Boolean,
            extraWebSnippet: String
        ): String {
            val sys = buildEffectiveSystem(extraWebSnippet)
            val root = JSONObject().apply {
                put("contents", buildNormalizedContents(prependSystem = if (includeSystemInstruction) "" else sys))
                if (includeSystemInstruction && sys.isNotBlank()) {
                    put(
                        "systemInstruction",
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys)))
                    )
                }
                if (includeGoogleSearchTool) {
                    put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                }
            }
            return root.toString()
        }

        var usedSearchTool = webSearch
        var usedSysInstr = true
        var fallbackSnippet = ""
        var res = httpPost(url, headers, buildBody(usedSearchTool, usedSysInstr, ""))

        // On Free Tier keys, Gemini 3+ returns 429 (or 400/403) when google_search grounding tool is attached.
        // Fall back seamlessly to live free web data + standard generateContent without failing the key!
        if (usedSearchTool && (res.code == 400 || res.code == 403 || res.code == 429)) {
            val l = res.body.lowercase(Locale.ROOT)
            val isToolOrFreeTierSearchRejection =
                res.code == 429 ||
                    l.contains("google_search") ||
                    l.contains("search") ||
                    l.contains("grounding") ||
                    l.contains("tool") ||
                    l.contains("supported") ||
                    l.contains("quota") ||
                    l.contains("billing") ||
                    l.contains("free")
            if (isToolOrFreeTierSearchRejection) {
                usedSearchTool = false
                fallbackSnippet = getLiveWebSnippet()
                res = httpPost(url, headers, buildBody(false, usedSysInstr, fallbackSnippet))
            }
        }

        if (res.code == 400 && (res.body.contains("Developer instruction", true) || res.body.contains("systemInstruction", true))) {
            usedSysInstr = false
            res = httpPost(url, headers, buildBody(usedSearchTool, false, fallbackSnippet))
        }

        if (res.code !in 200..299) {
            return InternalCallResult(res.code, res.body, null)
        }

        return try {
            val json = JSONObject(res.body)
            val candidates = json.optJSONArray("candidates")
            val first = candidates?.optJSONObject(0)
            val parts = first?.optJSONObject("content")?.optJSONArray("parts")

            val normalSb = StringBuilder()
            val fallbackSb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val p = parts.optJSONObject(i) ?: continue
                    val t = p.optString("text", "")
                    if (t.isNotEmpty()) {
                        if (!p.optBoolean("thought", false)) {
                            normalSb.append(t)
                        }
                        fallbackSb.append(t)
                    }
                }
            }

            val grounding = first?.optJSONObject("groundingMetadata")
            val chunks = grounding?.optJSONArray("groundingChunks")
            val sources = mutableListOf<String>()
            if (chunks != null) {
                for (i in 0 until chunks.length().coerceAtMost(3)) {
                    val web = chunks.optJSONObject(i)?.optJSONObject("web")
                    val title = web?.optString("title", "").orEmpty()
                    if (title.isNotBlank() && title !in sources) sources.add(title)
                }
            }
            val queries = grounding?.optJSONArray("webSearchQueries")
            val didSearch = (queries != null && queries.length() > 0) || sources.isNotEmpty() || fallbackSnippet.isNotBlank()

            val extracted = normalSb.toString().trim().ifEmpty { fallbackSb.toString().trim() }
            val text = if (extracted.isNotEmpty()) {
                extracted
            } else {
                val blockReason = json.optJSONObject("promptFeedback")?.optString("blockReason", "").orEmpty()
                val finishReason = first?.optString("finishReason", "").orEmpty()
                when {
                    blockReason.isNotBlank() -> "تم حظر الرد بسبب سياسة المحتوى ($blockReason)."
                    finishReason.isNotBlank() -> "لم يُرجع النموذج نصاً (الحالة: $finishReason)."
                    else -> "لم يرجع النموذج نصاً."
                }
            }

            InternalCallResult(
                res.code,
                res.body,
                AiReplyResult(
                    success = extracted.isNotEmpty(),
                    text = text,
                    usedWebSearch = didSearch,
                    sourcesText = when {
                        sources.isNotEmpty() -> "المصادر: ${sources.joinToString(" • ")}"
                        fallbackSnippet.isNotBlank() -> "بيانات ويب مباشرة ✓"
                        else -> ""
                    }
                )
            )
        } catch (t: Throwable) {
            InternalCallResult(500, t.message ?: "Parse error", null)
        }
    }

    private fun callOpenAiCompatible(
        provider: AiProvider,
        baseUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userPrompt: String,
        webSearch: Boolean,
        liveWebSnippet: String
    ): InternalCallResult {
        val cleanBase = baseUrl.trimEnd('/')
        var url = "$cleanBase/chat/completions"
        val headers = mutableMapOf(
            "Authorization" to "Bearer $apiKey",
            "Content-Type" to "application/json"
        )
        if (provider == AiProvider.OPENROUTER) {
            headers["HTTP-Referer"] = "https://github.com/yahea0/kepord"
            headers["X-Title"] = "Kepord Keyboard"
        }

        val messages = JSONArray()
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val fullSystem = buildString {
            append(systemPrompt)
            append("\nالتاريخ والوقت الحالي: ").append(nowStr)
            if (liveWebSnippet.isNotBlank()) {
                append("\n\nبيانات حية من الإنترنت للمساعدة في الإجابة:\n")
                append(liveWebSnippet)
            }
        }
        messages.put(JSONObject().put("role", "system").put("content", fullSystem))

        for (msg in history.takeLast(10)) {
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userPrompt))

        val body = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            if (provider == AiProvider.OPENROUTER && webSearch) {
                put("plugins", JSONArray().put(JSONObject().put("id", "web")))
            }
        }

        var res = httpPost(url, headers, body.toString())
        if (provider == AiProvider.CUSTOM_OPENAI && res.code == 404 && !cleanBase.endsWith("/v1")) {
            url = "$cleanBase/v1/chat/completions"
            res = httpPost(url, headers, body.toString())
        }

        if (res.code !in 200..299) {
            return InternalCallResult(res.code, res.body, null)
        }

        return try {
            val json = JSONObject(res.body)
            val choice = json.getJSONArray("choices").getJSONObject(0)
            val msgObj = choice.optJSONObject("message")
            val rawContent = msgObj?.opt("content")

            val parsedText = when (rawContent) {
                is String -> rawContent
                is JSONArray -> {
                    val sb = StringBuilder()
                    for (i in 0 until rawContent.length()) {
                        val item = rawContent.optJSONObject(i)
                        val t = item?.optString("text", "").orEmpty()
                        if (t.isNotEmpty()) sb.append(t)
                    }
                    sb.toString()
                }
                else -> ""
            }.trim().ifEmpty {
                msgObj?.optString("reasoning_content", "").orEmpty().trim()
                    .ifEmpty { choice.optString("text", "").trim() }
            }

            if (parsedText.isEmpty()) {
                return InternalCallResult(500, "Empty content from model", null)
            }

            InternalCallResult(
                res.code,
                res.body,
                AiReplyResult(
                    success = true,
                    text = parsedText,
                    usedWebSearch = webSearch && (provider == AiProvider.OPENROUTER || liveWebSnippet.isNotBlank())
                )
            )
        } catch (t: Throwable) {
            InternalCallResult(500, t.message ?: "Parse error", null)
        }
    }

    private fun fetchLiveWebSnippet(query: String): String {
        val sb = StringBuilder()
        val lower = query.lowercase(Locale.ROOT)
        val currencyHints = listOf(
            "صرف", "دولار", "يورو", "شيكل", "دينار", "ريال", "درهم", "جنيه", "ليرة",
            "usd", "eur", "ils", "jod", "sar", "aed", "egp", "rate", "currency", "exchange"
        )
        if (currencyHints.any { lower.contains(it) }) {
            val rateUrls = listOf(
                "https://open.er-api.com/v6/latest/USD",
                "https://api.exchangerate-api.com/v4/latest/USD"
            )
            for (rateUrl in rateUrls) {
                var gotRates = false
                runCatching {
                    val res = httpGet(rateUrl, emptyMap(), timeoutMs = 5000)
                    if (res.code == 200) {
                        val rates = JSONObject(res.body).optJSONObject("rates")
                        if (rates != null) {
                            val codes = listOf(
                                "ILS", "JOD", "SAR", "AED", "EGP", "EUR", "GBP",
                                "TRY", "KWD", "QAR", "BHD", "OMR", "MAD", "DZD", "TND", "IQD", "LBP"
                            )
                            val picked = codes.mapNotNull { code ->
                                if (rates.has(code)) "$code=${rates.getDouble(code)}" else null
                            }
                            if (picked.isNotEmpty()) {
                                sb.append("أسعار صرف الدولار الأمريكي المباشرة الآن (1 USD): ")
                                    .append(picked.joinToString(", "))
                                    .append('\n')
                                gotRates = true
                            }
                        }
                    }
                }
                if (gotRates) break
            }
        }

        runCatching {
            val encoded = URLEncoder.encode(query.take(180), "UTF-8")
            val res = httpGet(
                "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1",
                emptyMap(),
                timeoutMs = 4500
            )
            if (res.code == 200) {
                val obj = JSONObject(res.body)
                val abs = obj.optString("AbstractText", "")
                val answer = obj.optString("Answer", "")
                if (answer.isNotBlank()) sb.append("إجابة ويب فورية: ").append(answer).append('\n')
                if (abs.isNotBlank()) sb.append("ملخص ويب: ").append(abs).append('\n')
            }
        }
        return sb.toString().trim()
    }

    private fun parseModelsResponse(provider: AiProvider, rawBody: String): List<AiModelInfo> {
        val out = mutableListOf<AiModelInfo>()
        runCatching {
            val trimmed = rawBody.trim()
            if (provider == AiProvider.GEMINI) {
                val json = JSONObject(trimmed)
                val arr = json.optJSONArray("models") ?: return@runCatching
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val fullName = m.optString("name", "")
                    val cleanId = fullName.removePrefix("models/")
                    if (cleanId.isBlank()) continue

                    val methods = m.optJSONArray("supportedGenerationMethods")
                    var supportsGen = methods == null
                    if (methods != null) {
                        for (j in 0 until methods.length()) {
                            if (methods.optString(j) == "generateContent") {
                                supportsGen = true
                                break
                            }
                        }
                    }
                    if (!supportsGen) continue
                    val lowerId = cleanId.lowercase(Locale.ROOT)
                    if (lowerId.contains("embedding") || lowerId.contains("aqa") || lowerId.contains("imagen") || lowerId.contains("veo")) {
                        continue
                    }

                    val disp = m.optString("displayName", cleanId).ifBlank { cleanId }
                    out.add(AiModelInfo(id = cleanId, displayName = disp))
                }
            } else {
                val arr = if (trimmed.startsWith("[")) {
                    JSONArray(trimmed)
                } else {
                    JSONObject(trimmed).optJSONArray("data") ?: return@runCatching
                }
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val id = m.optString("id", "")
                    if (id.isNotBlank()) {
                        val disp = m.optString("name", id).ifBlank { id }
                        out.add(AiModelInfo(id = id, displayName = disp))
                    }
                }
                out.sortBy { it.id }
            }
        }
        return out
    }

    private fun pickBestDefaultModel(provider: AiProvider, models: List<AiModelInfo>): String {
        if (provider == AiProvider.GEMINI) {
            val preferred = listOf(
                "gemini-3.8-flash",
                "gemini-3.6-flash",
                "gemini-3.5-flash-lite",
                "gemini-3.1-flash-lite",
                "gemini-3-flash-preview",
                "gemini-2.5-flash-lite",
                "gemini-2.5-flash",
                "gemini-2.0-flash"
            )
            for (p in preferred) {
                models.firstOrNull { it.id.equals(p, ignoreCase = true) }?.let { return it.id }
            }
            models.firstOrNull { it.id.contains("flash", ignoreCase = true) }?.let { return it.id }
        }
        return models.first().id
    }

    private fun selectCandidateKeys(state: AiConfigState): List<AiApiKeyEntry> {
        val now = System.currentTimeMillis()
        val providerKeys = state.keys.filter { it.provider == state.provider }
        if (providerKeys.isEmpty()) return emptyList()

        val refreshed = providerKeys.map { k ->
            if (k.status == AiKeyStatus.COOLDOWN && k.cooldownUntilMs <= now) {
                k.copy(status = AiKeyStatus.ACTIVE, cooldownUntilMs = 0L, lastError = "")
            } else {
                k
            }
        }

        val activeList = refreshed.filter { it.status == AiKeyStatus.ACTIVE }
        val orderedActive = if (activeList.isNotEmpty()) {
            val start = state.roundRobinIndex % activeList.size
            activeList.drop(start) + activeList.take(start)
        } else {
            emptyList()
        }

        val cooldowns = refreshed.filter { it.status == AiKeyStatus.COOLDOWN }.sortedBy { it.cooldownUntilMs }
        return orderedActive + cooldowns
    }

    private fun markKeyHealthy(keyId: String, advanceRoundRobin: Boolean = false) {
        aiPrefs.update { s ->
            s.copy(
                roundRobinIndex = if (advanceRoundRobin) s.roundRobinIndex + 1 else s.roundRobinIndex,
                keys = s.keys.map { k ->
                    if (k.id == keyId) {
                        k.copy(status = AiKeyStatus.ACTIVE, cooldownUntilMs = 0L, lastError = "")
                    } else {
                        k
                    }
                }
            )
        }
    }

    private fun classifyAndRecordKeyFailure(entry: AiApiKeyEntry, httpCode: Int, rawBody: String): String {
        val lower = rawBody.lowercase(Locale.ROOT)
        val now = System.currentTimeMillis()
        val shortMsg = extractShortApiError(rawBody)
        val newStatus: AiKeyStatus
        val cooldownMs: Long
        val humanErr: String

        when {
            httpCode == 401 ||
                lower.contains("api_key_invalid") ||
                lower.contains("api key not valid") ||
                lower.contains("invalid api key") ||
                lower.contains("incorrect api key") ||
                lower.contains("api key expired") -> {
                newStatus = AiKeyStatus.INVALID
                cooldownMs = 0L
                humanErr = "مفتاح غير صالح أو منتهي (${entry.label}): $shortMsg"
            }
            httpCode == 402 ||
                lower.contains("insufficient_quota") ||
                lower.contains("out of credits") ||
                lower.contains("credit balance") -> {
                newStatus = AiKeyStatus.QUOTA_EXCEEDED
                cooldownMs = 0L
                humanErr = "نفد رصيد المفتاح (${entry.label}): $shortMsg"
            }
            httpCode == 429 ||
                httpCode == 503 ||
                httpCode == 403 ||
                lower.contains("rate") ||
                lower.contains("quota") ||
                lower.contains("resource_exhausted") ||
                lower.contains("overloaded") -> {
                newStatus = AiKeyStatus.COOLDOWN
                cooldownMs = now + 60_000L
                humanErr = "تجاوز مؤقت للحد (${entry.label}): $shortMsg"
            }
            else -> {
                newStatus = entry.status
                cooldownMs = entry.cooldownUntilMs
                humanErr = "خطأ ($httpCode): $shortMsg"
            }
        }

        aiPrefs.update { s ->
            s.copy(
                keys = s.keys.map { k ->
                    if (k.id == entry.id) {
                        k.copy(status = newStatus, cooldownUntilMs = cooldownMs, lastError = humanErr)
                    } else {
                        k
                    }
                }
            )
        }
        return humanErr
    }

    private fun shouldRetryNextKey(code: Int, rawBody: String): Boolean {
        if (code == 401 || code == 402 || code == 403 || code == 404 || code == 429 || code == 500 || code == 502 || code == 503 || code == 504) {
            return true
        }
        val lower = rawBody.lowercase(Locale.ROOT)
        return lower.contains("key") ||
            lower.contains("quota") ||
            lower.contains("rate") ||
            lower.contains("limit") ||
            lower.contains("exhausted") ||
            lower.contains("permission") ||
            lower.contains("location") ||
            lower.contains("region")
    }

    private fun extractShortApiError(raw: String): String {
        return runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("message", raw.take(150))
        }.getOrElse { raw.take(150) }
    }

    private fun resolveBaseUrl(st: AiConfigState): String {
        return if (st.provider == AiProvider.CUSTOM_OPENAI) {
            st.customBaseUrl.trim().trimEnd('/').ifEmpty { AiProvider.CUSTOM_OPENAI.defaultBaseUrl }
        } else {
            st.provider.defaultBaseUrl
        }
    }

    private data class HttpResponse(val code: Int, val body: String)

    private fun httpGet(
        urlStr: String,
        headers: Map<String, String>,
        timeoutMs: Int = 15000
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                for ((k, v) in headers) setRequestProperty(k, v)
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            HttpResponse(code, text)
        } catch (se: SecurityException) {
            HttpResponse(-1, "$PERMISSION_ERR_PREFIX: ${se.message}")
        } catch (t: Throwable) {
            HttpResponse(-1, t.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpPost(
        urlStr: String,
        headers: Map<String, String>,
        jsonBody: String,
        timeoutMs: Int = 32000
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                for ((k, v) in headers) setRequestProperty(k, v)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(jsonBody)
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            HttpResponse(code, text)
        } catch (se: SecurityException) {
            HttpResponse(-1, "$PERMISSION_ERR_PREFIX: ${se.message}")
        } catch (t: Throwable) {
            HttpResponse(-1, t.message ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private const val PERMISSION_ERR_PREFIX = "PERMISSION_DENIED_INTERNET"
    }
}

package com.example.data.remote

import com.example.BuildConfig
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.QuoteDocument
import com.example.domain.model.StoreProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * نتیجه پیشنهاد هوشمند پیش‌فاکتور تولیدشده توسط سرویس GPT.
 */
data class AiQuoteSuggestion(
    val suggestedItems: List<DocumentLineItem>,
    val suggestedNotes: String
)

/**
 * سرویس ارتباط با API سازگار با OpenAI در آدرس https://api.xingchiapi.com.
 * کلید دسترسی از طریق Secrets Panel و BuildConfig.XINGCHI_GPT_API_KEY تزریق می‌شود.
 */
class XingchiGptQuoteService(
    private val baseUrl: String = "https://api.xingchiapi.com"
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun getConfiguredApiKey(): String? {
        val key = BuildConfig.XINGCHI_GPT_API_KEY.trim()
        if (key.isEmpty() || key == "MY_XINGCHI_GPT_API_KEY") {
            return null
        }
        return key
    }

    /**
     * تولید خودکار اقلام پیش‌فاکتور و متن رسمی شرایط پرداخت از روی توضیح کوتاه فروشنده.
     */
    suspend fun generateQuoteDraftFromPrompt(
        userPrompt: String,
        storeName: String
    ): Result<AiQuoteSuggestion> = withContext(Dispatchers.IO) {
        val apiKey = getConfiguredApiKey()
            ?: return@withContext Result.failure(
                IllegalStateException("کلید XINGCHI_GPT_API_KEY در بخش Secrets پنل AI Studio تنظیم نشده است.")
            )

        val trimmedPrompt = userPrompt.trim()
        if (trimmedPrompt.length < 4) {
            return@withContext Result.failure(
                IllegalArgumentException("لطفاً توضیح کوتاهی درباره نیاز مشتری بنویسید.")
            )
        }

        val systemInstruction = """
            تو دستیار حرفه‌ای صدور پیش‌فاکتور برای فروشگاه «$storeName» هستی.
            پاسخ را فقط به صورت یک JSON معتبر با ساختار زیر برگردان و هیچ متن اضافی بیرون JSON ننویس:
            {
              "items": [
                {"title": "نام کالا یا خدمت به فارسی", "unit": "واحد مثل عدد یا پروژه", "quantity": 1, "unitPrice": 1000000}
              ],
              "notes": "متن رسمی و مودبانه شرایط پرداخت و تحویل پیش‌فاکتور به فارسی"
            }
            قیمت‌ها را به تومان و واقع‌بینانه برای بازار ایران بنویس.
        """.trimIndent()

        val chatResult = executeChatCompletion(
            apiKey = apiKey,
            systemPrompt = systemInstruction,
            userPrompt = trimmedPrompt
        )

        chatResult.mapCatching { content ->
            parseAiQuoteJson(content)
        }
    }

    /**
     * نگارش پیام حرفه‌ای فارسی جهت ارسال پیش‌فاکتور/فاکتور برای مشتری در پیام‌رسان‌ها.
     */
    suspend fun draftCustomerCoverMessage(
        document: QuoteDocument,
        store: StoreProfile
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = getConfiguredApiKey()
            ?: return@withContext Result.failure(
                IllegalStateException("کلید XINGCHI_GPT_API_KEY در بخش Secrets پنل AI Studio تنظیم نشده است.")
            )

        val summary = buildString {
            appendLine("نوع سند: ${document.type.labelFa}")
            appendLine("شماره سند: ${document.documentNumber}")
            appendLine("نام فروشگاه: ${store.storeName}")
            appendLine("نام مشتری: ${document.customer.displayTitle}")
            appendLine("تاریخ صدور: ${document.issueDateShamsi.toReadableString()}")
            appendLine("اعتبار تا: ${document.expiryDateShamsi.toNumericString()}")
            appendLine("مبلغ نهایی: ${ShamsiDateUtils.formatToman(document.totals.grandTotal)}")
            appendLine("تعداد ردیف‌ها: ${document.items.size}")
        }

        executeChatCompletion(
            apiKey = apiKey,
            systemPrompt = "تو دستیار ارتباط با مشتریان کسب‌وکارهای ایرانی هستی. یک پیام کوتاه، محترمانه و حرفه‌ای به زبان فارسی برای ارسال پیش‌فاکتور یا فاکتور در واتساپ/تلگرام بنویس.",
            userPrompt = "بر اساس اطلاعات زیر پیام ارسال سند را بنویس:\n$summary"
        )
    }

    private fun executeChatCompletion(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> {
        val responsesAttempt = callResponsesApi(apiKey, systemPrompt, userPrompt)
        if (responsesAttempt.isSuccess) return responsesAttempt

        val statusCode = responsesAttempt.exceptionOrNull()?.message.orEmpty()
        if (statusCode.contains("کد 404") || statusCode.contains("کد 405")) {
            return callLegacyChatCompletionsApi(apiKey, systemPrompt, userPrompt)
        }
        return responsesAttempt
    }

    private fun callResponsesApi(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> {
        return try {
            val payload = JSONObject().apply {
                put("model", "gpt-6-astra")
                put("instructions", systemPrompt)
                put("input", userPrompt)
            }

            val request = Request.Builder()
                .url("$baseUrl/v1/responses")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException(formatUpstreamError(response.code, bodyText)))
                }
                val root = JSONObject(bodyText)
                val content = extractResponseText(root)
                if (content.isEmpty()) {
                    Result.failure(IllegalStateException("پاسخی از سرویس هوش مصنوعی دریافت نشد."))
                } else {
                    Result.success(content)
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("عدم امکان برقراری ارتباط با سرویس هوش مصنوعی: ${e.localizedMessage ?: "خطای شبکه"}")
            )
        }
    }

    private fun callLegacyChatCompletionsApi(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> {
        return try {
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            }

            val payload = JSONObject().apply {
                put("model", "gpt-4o-mini")
                put("temperature", 0.4)
                put("messages", messages)
            }

            val request = Request.Builder()
                .url("$baseUrl/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException(formatUpstreamError(response.code, bodyText)))
                }
                val root = JSONObject(bodyText)
                val content = extractResponseText(root)
                if (content.isEmpty()) {
                    Result.failure(IllegalStateException("پاسخی از سرویس هوش مصنوعی دریافت نشد."))
                } else {
                    Result.success(content)
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("عدم امکان برقراری ارتباط با سرویس هوش مصنوعی: ${e.localizedMessage ?: "خطای شبکه"}")
            )
        }
    }

    private fun extractResponseText(root: JSONObject): String {
        val outputText = root.optString("output_text").trim()
        if (outputText.isNotEmpty()) return outputText

        val outputArr = root.optJSONArray("output")
        if (outputArr != null) {
            val collected = StringBuilder()
            for (i in 0 until outputArr.length()) {
                val item = outputArr.optJSONObject(i) ?: continue
                val contentArr = item.optJSONArray("content") ?: continue
                for (j in 0 until contentArr.length()) {
                    val part = contentArr.optJSONObject(j) ?: continue
                    val partText = part.optString("text").ifBlank { part.optString("output_text") }.trim()
                    if (partText.isNotEmpty()) {
                        if (collected.isNotEmpty()) collected.append('\n')
                        collected.append(partText)
                    }
                }
            }
            if (collected.isNotEmpty()) return collected.toString().trim()
        }

        val choices = root.optJSONArray("choices")
        return choices
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            .orEmpty()
    }

    private fun formatUpstreamError(code: Int, bodyText: String): String {
        val errObj = runCatching { JSONObject(bodyText).optJSONObject("error") }.getOrNull()
        val msg = errObj?.optString("message").orEmpty()
        val errCode = errObj?.optString("code").orEmpty()
        return when {
            msg.contains("insufficient", ignoreCase = true) || msg.contains("balance", ignoreCase = true) ->
                "موجودی یا اعتبار کلید API سرویس هوش مصنوعی کافی نیست (کد $code)."
            errCode == "client_not_allowed" ->
                "سرویس‌دهنده هوش مصنوعی دسترسی مستقیم این کلاینت را محدود کرده است (کد $code)."
            msg.isNotBlank() ->
                "خطای سرویس هوش مصنوعی (کد $code): ${msg.take(140)}"
            else ->
                "خطای سرور هوش مصنوعی (کد $code)"
        }
    }

    private fun parseAiQuoteJson(rawContent: String): AiQuoteSuggestion {
        val cleaned = rawContent
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        val jsonSlice = if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned

        val obj = JSONObject(jsonSlice)
        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val parsedItems = mutableListOf<DocumentLineItem>()

        for (i in 0 until itemsArr.length()) {
            val itemObj = itemsArr.optJSONObject(i) ?: continue
            val title = itemObj.optString("title").trim()
            if (title.isEmpty()) continue
            val unit = itemObj.optString("unit", "عدد").ifBlank { "عدد" }
            val qty = itemObj.optDouble("quantity", 1.0).coerceAtLeast(1.0)
            val price = itemObj.optLong("unitPrice", 0L).coerceAtLeast(0L)
            parsedItems.add(
                DocumentLineItem(
                    id = "ai_${System.currentTimeMillis()}_$i",
                    catalogItemId = null,
                    title = title,
                    unit = unit,
                    quantity = qty,
                    unitPrice = price,
                    lineDiscount = 0L
                )
            )
        }

        val notes = obj.optString("notes").trim()
        return AiQuoteSuggestion(
            suggestedItems = parsedItems,
            suggestedNotes = notes
        )
    }
}

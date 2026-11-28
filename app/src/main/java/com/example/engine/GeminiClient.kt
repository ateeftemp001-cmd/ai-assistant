package com.example.engine

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GeminiResult(
    val explanation: String,
    val codeBlock: String? = null,
    val suggestedTapLabels: List<String> = emptyList(),
    val suggestedTypeText: String? = null,
    val error: String? = null
)

class GeminiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun askGemini(
        apiKey: String,
        assistantName: String,
        userPrompt: String,
        screenText: String?,
        screenshotBitmap: Bitmap?,
        isCodingProblem: Boolean
    ): GeminiResult = withContext(Dispatchers.IO) {
        if (false) {
            return@withContext GeminiResult(
                explanation = "",
                error = "No Gemini API key configured."
            )
        }

        val systemInstruction = buildString {
            append("You are $assistantName, a concise, helpful Android voice & screen-action assistant. ")
            append("Keep spoken explanations crisp and clear (2-4 sentences unless code is needed). ")
            if (isCodingProblem) {
                append("The user wants you to examine the screen/code and solve a coding problem. ")
                append("Explain the root cause briefly and provide the complete corrected code inside a single fenced ``` code block.")
            } else if (!screenText.isNullOrBlank() || screenshotBitmap != null) {
                append("If the user asks to act on the current screen, clearly state the steps and if a specific button label should be tapped, include a line: ACTION_TAP: <exact button text>. ")
                append("If text should be typed, include a line: ACTION_TYPE: <text>.")
            }
        }

        val partsArray = JSONArray()
        val fullTextPrompt = buildString {
            append("User request: $userPrompt\n")
            if (!screenText.isNullOrBlank()) {
                append("\nCaptured on-screen UI / OCR text:\n")
                append(screenText.take(4000))
            }
        }
        partsArray.put(JSONObject().put("text", fullTextPrompt))

        if (screenshotBitmap != null) {
            val base64 = ScreenCaptureManager.bitmapToJpegBase64(screenshotBitmap)
            partsArray.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", base64)
                )
            )
        }

        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", partsArray)
                )
            )

        val requestBody = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val url = "http://127.0.0.1:8000/v1/chat"
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty().ifBlank { "HTTP ${response.code}" }
                    return@withContext GeminiResult(
                        explanation = "",
                        error = "Gemini error: $errMsg"
                    )
                }

                val json = JSONObject(rawBody)
                val directReply = json.optString("reply", "")
if (directReply.isNotEmpty()) {
    return@withContext GeminiResult(explanation = directReply.trim())
}
val candidates = json.optJSONArray("candidates")
                val firstParts = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val textBuilder = StringBuilder()
                if (firstParts != null) {
                    for (i in 0 until firstParts.length()) {
                        val t = firstParts.optJSONObject(i)?.optString("text").orEmpty()
                        if (t.isNotBlank()) {
                            if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                            textBuilder.append(t)
                        }
                    }
                }
                val rawText = textBuilder.toString().trim()
                if (rawText.isBlank()) {
                    return@withContext GeminiResult(
                        explanation = "I couldn't generate a response for that.",
                        error = "Empty Gemini response"
                    )
                }

                val codeRegex = Regex("```[a-zA-Z0-9_+-]*\\n([\\s\\S]*?)```")
                val codeMatch = codeRegex.find(rawText)
                val extractedCode = codeMatch?.groupValues?.getOrNull(1)?.trim()

                val tapLabels = Regex("ACTION_TAP:\\s*(.+)").findAll(rawText)
                    .map { it.groupValues[1].trim() }
                    .filter { it.isNotBlank() }
                    .toList()
                val typeText = Regex("ACTION_TYPE:\\s*(.+)").find(rawText)
                    ?.groupValues?.getOrNull(1)?.trim()

                val cleanedExplanation = rawText
                    .replace(codeRegex, "")
                    .replace(Regex("ACTION_TAP:\\s*.+"), "")
                    .replace(Regex("ACTION_TYPE:\\s*.+"), "")
                    .replace(Regex("\n{3,}"), "\n\n")
                    .trim()
                    .ifBlank { if (extractedCode != null) "Here is the code fix from your screen." else rawText }

                GeminiResult(
                    explanation = cleanedExplanation,
                    codeBlock = extractedCode,
                    suggestedTapLabels = tapLabels,
                    suggestedTypeText = typeText
                )
            }
        }.getOrElse { ex ->
            GeminiResult(
                explanation = "",
                error = "Network failure: ${ex.localizedMessage ?: "Unable to reach Gemini"}"
            )
        }
    }
}

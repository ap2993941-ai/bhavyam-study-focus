package com.bhavyam.assistant.study

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Model adapters for Gemini (default), OpenAI, Claude, and DeepSeek.
 *
 * CRITICAL COST GUARD:
 * - Zero paid API calls are ever sent without explicit owner approval via [PaidCallGuard].
 * - Owner supplies their own API keys stored in Android Keystore-backed SecretStore.
 */
enum class AiProvider(
    val label: String,
    val defaultModel: String,
    val isPaidByDefault: Boolean,
    val defaultEndpoint: String,
    val supportsVision: Boolean
) {
    GEMINI(
        label = "Gemini (Default)",
        defaultModel = "gemini-2.5-flash",
        isPaidByDefault = false, // free tier eligible on AI Studio
        defaultEndpoint = "https://generativelanguage.googleapis.com",
        supportsVision = true
    ),
    OPENAI(
        label = "OpenAI",
        defaultModel = "gpt-4o-mini",
        isPaidByDefault = true,
        defaultEndpoint = "https://api.openai.com",
        supportsVision = true
    ),
    CLAUDE(
        label = "Claude",
        defaultModel = "claude-3-5-sonnet-latest",
        isPaidByDefault = true,
        defaultEndpoint = "https://api.anthropic.com",
        supportsVision = true
    ),
    DEEPSEEK(
        label = "DeepSeek",
        defaultModel = "deepseek-chat",
        isPaidByDefault = true,
        defaultEndpoint = "https://api.deepseek.com",
        supportsVision = false
    )
}

data class AiRequest(
    val provider: AiProvider = AiProvider.GEMINI,
    val systemPrompt: String,
    val userPrompt: String,
    val imageBase64: String? = null,
    val imageMimeType: String = "image/jpeg",
    val modelOverride: String? = null,
    val endpointOverride: String? = null,
    val apiKey: String,
    val explicitPaidCallApproved: Boolean = false
)

sealed class AiResult {
    data class Success(val provider: AiProvider, val model: String, val text: String) : AiResult()
    data class BlockedApprovalRequired(val provider: AiProvider, val message: String) : AiResult()
    data class Error(val provider: AiProvider, val message: String) : AiResult()
}

object PaidCallGuard {
    fun canSend(provider: AiProvider, explicitPaidCallApproved: Boolean): Pair<Boolean, String> {
        if (provider.isPaidByDefault && !explicitPaidCallApproved) {
            return false to "${provider.label} is a paid API. Enable explicit approval before sending any request."
        }
        return true to "Allowed"
    }
}

class MultiProviderAiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /** Synchronous call — invoke on Dispatchers.IO. */
    fun generate(req: AiRequest): AiResult {
        val (allowed, reason) = PaidCallGuard.canSend(req.provider, req.explicitPaidCallApproved)
        if (!allowed) return AiResult.BlockedApprovalRequired(req.provider, reason)

        if (req.apiKey.isBlank()) {
            return AiResult.Error(req.provider, "Missing API key for ${req.provider.label}. Add it in Study -> AI Models.")
        }

        val model = req.modelOverride?.takeIf { it.isNotBlank() } ?: req.provider.defaultModel
        val baseUrl = (req.endpointOverride?.takeIf { it.isNotBlank() } ?: req.provider.defaultEndpoint).trimEnd('/')

        val httpReq = runCatching { buildRequest(req, model, baseUrl) }.getOrElse {
            return AiResult.Error(req.provider, "Failed to build request: ${it.message}")
        }

        return runCatching {
            httpClient.newCall(httpReq).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return AiResult.Error(req.provider, "HTTP ${resp.code}: ${bodyStr.take(240)}")
                }
                val parsed = parseResponse(req.provider, bodyStr)
                AiResult.Success(req.provider, model, parsed)
            }
        }.getOrElse { err ->
            AiResult.Error(req.provider, "Network error: ${err.message ?: "unknown"}")
        }
    }

    internal fun buildRequest(req: AiRequest, model: String, baseUrl: String): Request {
        return when (req.provider) {
            AiProvider.GEMINI -> {
                val parts = JSONArray().apply {
                    put(JSONObject().put("text", "${req.systemPrompt}\n\n${req.userPrompt}"))
                    if (!req.imageBase64.isNullOrBlank()) {
                        put(
                            JSONObject().put(
                                "inline_data",
                                JSONObject()
                                    .put("mime_type", req.imageMimeType)
                                    .put("data", req.imageBase64)
                            )
                        )
                    }
                }
                val payload = JSONObject().put(
                    "contents",
                    JSONArray().put(JSONObject().put("parts", parts))
                )
                Request.Builder()
                    .url("$baseUrl/v1beta/models/$model:generateContent?key=${req.apiKey}")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
            }

            AiProvider.OPENAI, AiProvider.DEEPSEEK -> {
                val userContent: Any = if (!req.imageBase64.isNullOrBlank() && req.provider.supportsVision) {
                    JSONArray().apply {
                        put(JSONObject().put("type", "text").put("text", req.userPrompt))
                        put(
                            JSONObject().put("type", "image_url").put(
                                "image_url",
                                JSONObject().put("url", "data:${req.imageMimeType};base64,${req.imageBase64}")
                            )
                        )
                    }
                } else {
                    req.userPrompt
                }
                val payload = JSONObject()
                    .put("model", model)
                    .put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", req.systemPrompt))
                            .put(JSONObject().put("role", "user").put("content", userContent))
                    )
                val path = if (req.provider == AiProvider.DEEPSEEK) "/chat/completions" else "/v1/chat/completions"
                Request.Builder()
                    .url("$baseUrl$path")
                    .addHeader("Authorization", "Bearer ${req.apiKey}")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
            }

            AiProvider.CLAUDE -> {
                val contentArr = JSONArray().apply {
                    if (!req.imageBase64.isNullOrBlank()) {
                        put(
                            JSONObject().put("type", "image").put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", req.imageMimeType)
                                    .put("data", req.imageBase64)
                            )
                        )
                    }
                    put(JSONObject().put("type", "text").put("text", req.userPrompt))
                }
                val payload = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 1024)
                    .put("system", req.systemPrompt)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
                Request.Builder()
                    .url("$baseUrl/v1/messages")
                    .addHeader("x-api-key", req.apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
            }
        }
    }

    internal fun parseResponse(provider: AiProvider, rawJson: String): String {
        val root = JSONObject(rawJson)
        return when (provider) {
            AiProvider.GEMINI -> {
                root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
            }
            AiProvider.OPENAI, AiProvider.DEEPSEEK -> {
                root.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
            }
            AiProvider.CLAUDE -> {
                root.optJSONArray("content")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
            }
        }.ifBlank { "No text returned by ${provider.label}." }
    }
}

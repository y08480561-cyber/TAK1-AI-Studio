package com.vibe.app.feature.agent

import com.vibe.app.data.database.entity.PlatformEntity
import com.vibe.app.data.model.ClientType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

class ProviderAgentGateway {

    private val json = Json { ignoreUnknownKeys = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun generateTurn(
        platform: PlatformEntity,
        modelId: String,
        systemPrompt: String,
        history: List<ConversationTurn>,
        tools: List<AgentToolDefinition>,
        temperature: Float
    ): AgentModelResponse = withContext(Dispatchers.IO) {
        if (platform.clientType.requiresApiKey && platform.apiKey.isBlank()) {
            error("No API key configured for ${platform.name}. Open Providers or Settings to add your API key.")
        }
        when (platform.clientType) {
            ClientType.OPENAI, ClientType.QWEN, ClientType.OLLAMA ->
                callOpenAiCompatible(platform, modelId, systemPrompt, history, tools, temperature)
            ClientType.ANTHROPIC ->
                callAnthropic(platform, modelId, systemPrompt, history, tools, temperature)
            ClientType.GOOGLE ->
                callGemini(platform, modelId, systemPrompt, history, tools, temperature)
        }
    }

    suspend fun testConnection(platform: PlatformEntity, modelId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (platform.clientType.requiresApiKey && platform.apiKey.isBlank()) {
                error("Please enter an API key first.")
            }
            val response = generateTurn(
                platform = platform,
                modelId = modelId.ifBlank { platform.clientType.defaultModel },
                systemPrompt = "Reply with only: OK",
                history = listOf(ConversationTurn.User("Ping")),
                tools = emptyList(),
                temperature = 0f
            )
            "Connected! Model replied: ${response.text.take(60).ifBlank { "OK" }}"
        }
    }

    private fun callOpenAiCompatible(
        platform: PlatformEntity,
        modelId: String,
        systemPrompt: String,
        history: List<ConversationTurn>,
        tools: List<AgentToolDefinition>,
        temperature: Float
    ): AgentModelResponse {
        val url = "${platform.apiUrl.trimEnd('/')}/chat/completions"
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", systemPrompt)
            })
            history.forEach { turn ->
                when (turn) {
                    is ConversationTurn.User -> add(buildJsonObject {
                        put("role", "user")
                        put("content", turn.text)
                    })
                    is ConversationTurn.Assistant -> add(buildJsonObject {
                        put("role", "assistant")
                        put("content", turn.text)
                        if (turn.toolCalls.isNotEmpty()) {
                            put("tool_calls", buildJsonArray {
                                turn.toolCalls.forEach { tc ->
                                    add(buildJsonObject {
                                        put("id", tc.id)
                                        put("type", "function")
                                        putJsonObject("function") {
                                            put("name", tc.name)
                                            put("arguments", tc.argumentsJson.ifBlank { "{}" })
                                        }
                                    })
                                }
                            })
                        }
                    })
                    is ConversationTurn.ToolResults -> {
                        turn.results.forEach { res ->
                            add(buildJsonObject {
                                put("role", "tool")
                                put("tool_call_id", res.toolCallId)
                                put("content", res.resultJson)
                            })
                        }
                    }
                }
            }
        }

        val payload = buildJsonObject {
            put("model", modelId)
            put("messages", messages)
            put("temperature", temperature.toDouble())
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    tools.forEach { tool ->
                        add(buildJsonObject {
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tool.name)
                                put("description", tool.description)
                                put("parameters", tool.parametersSchema)
                            }
                        })
                    }
                })
                put("tool_choice", "auto")
            }
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(mediaType))
            .header("Content-Type", "application/json")
        if (platform.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${platform.apiKey}")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("${platform.name} HTTP ${resp.code}: ${extractErrorMessage(body)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val message = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject
                ?: error("Unexpected response format from ${platform.name}")
            val content = message["content"]?.let { if (it is JsonPrimitive) it.content else "" }.orEmpty()
            val thinking = message["reasoning_content"]?.let { if (it is JsonPrimitive) it.content else null }
            val toolCalls = message["tool_calls"]?.jsonArray?.mapNotNull { elem ->
                val obj = elem.jsonObject
                val fn = obj["function"]?.jsonObject ?: return@mapNotNull null
                AgentToolCall(
                    id = obj["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString(),
                    name = fn["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    argumentsJson = fn["arguments"]?.jsonPrimitive?.content ?: "{}"
                )
            }.orEmpty()
            return AgentModelResponse(text = content, thinking = thinking, toolCalls = toolCalls)
        }
    }

    private fun callAnthropic(
        platform: PlatformEntity,
        modelId: String,
        systemPrompt: String,
        history: List<ConversationTurn>,
        tools: List<AgentToolDefinition>,
        temperature: Float
    ): AgentModelResponse {
        val url = "${platform.apiUrl.trimEnd('/')}/messages"
        val messages = buildJsonArray {
            history.forEach { turn ->
                when (turn) {
                    is ConversationTurn.User -> add(buildJsonObject {
                        put("role", "user")
                        put("content", turn.text)
                    })
                    is ConversationTurn.Assistant -> add(buildJsonObject {
                        put("role", "assistant")
                        put("content", buildJsonArray {
                            if (turn.text.isNotBlank()) {
                                add(buildJsonObject {
                                    put("type", "text")
                                    put("text", turn.text)
                                })
                            }
                            turn.toolCalls.forEach { tc ->
                                val parsedInput = runCatching {
                                    json.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }).jsonObject
                                }.getOrElse { JsonObject(emptyMap()) }
                                add(buildJsonObject {
                                    put("type", "tool_use")
                                    put("id", tc.id)
                                    put("name", tc.name)
                                    put("input", parsedInput)
                                })
                            }
                        })
                    })
                    is ConversationTurn.ToolResults -> add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            turn.results.forEach { res ->
                                add(buildJsonObject {
                                    put("type", "tool_result")
                                    put("tool_use_id", res.toolCallId)
                                    put("content", res.resultJson)
                                    put("is_error", res.isError)
                                })
                            }
                        })
                    })
                }
            }
        }

        val payload = buildJsonObject {
            put("model", modelId)
            put("max_tokens", 4096)
            put("system", systemPrompt)
            put("temperature", temperature.toDouble())
            put("messages", messages)
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    tools.forEach { tool ->
                        add(buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("input_schema", tool.parametersSchema)
                        })
                    }
                })
            }
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(mediaType))
            .header("x-api-key", platform.apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Anthropic HTTP ${resp.code}: ${extractErrorMessage(body)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val blocks = root["content"]?.jsonArray ?: JsonArray(emptyList())
            val texts = mutableListOf<String>()
            val thinkings = mutableListOf<String>()
            val toolCalls = mutableListOf<AgentToolCall>()
            blocks.forEach { elem ->
                val obj = elem.jsonObject
                when (obj["type"]?.jsonPrimitive?.content) {
                    "text" -> obj["text"]?.jsonPrimitive?.content?.let(texts::add)
                    "thinking" -> obj["thinking"]?.jsonPrimitive?.content?.let(thinkings::add)
                    "tool_use" -> {
                        val id = obj["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
                        val name = obj["name"]?.jsonPrimitive?.content ?: return@forEach
                        val inputJson = obj["input"]?.toString() ?: "{}"
                        toolCalls.add(AgentToolCall(id = id, name = name, argumentsJson = inputJson))
                    }
                }
            }
            return AgentModelResponse(
                text = texts.joinToString("\n").trim(),
                thinking = thinkings.joinToString("\n").ifBlank { null },
                toolCalls = toolCalls
            )
        }
    }

    private fun callGemini(
        platform: PlatformEntity,
        modelId: String,
        systemPrompt: String,
        history: List<ConversationTurn>,
        tools: List<AgentToolDefinition>,
        temperature: Float
    ): AgentModelResponse {
        val base = platform.apiUrl.trimEnd('/')
        val url = "$base/models/$modelId:generateContent?key=${platform.apiKey}"
        val contents = buildJsonArray {
            history.forEach { turn ->
                when (turn) {
                    is ConversationTurn.User -> add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", turn.text) })
                        })
                    })
                    is ConversationTurn.Assistant -> add(buildJsonObject {
                        put("role", "model")
                        put("parts", buildJsonArray {
                            if (turn.text.isNotBlank()) {
                                add(buildJsonObject { put("text", turn.text) })
                            }
                            turn.toolCalls.forEach { tc ->
                                val parsedArgs = runCatching {
                                    json.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }).jsonObject
                                }.getOrElse { JsonObject(emptyMap()) }
                                add(buildJsonObject {
                                    putJsonObject("functionCall") {
                                        put("name", tc.name)
                                        put("args", parsedArgs)
                                    }
                                })
                            }
                        })
                    })
                    is ConversationTurn.ToolResults -> add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            turn.results.forEach { res ->
                                val parsedResp: JsonElement = runCatching {
                                    json.parseToJsonElement(res.resultJson).jsonObject
                                }.getOrElse {
                                    buildJsonObject { put("result", res.resultJson) }
                                }
                                add(buildJsonObject {
                                    putJsonObject("functionResponse") {
                                        put("name", res.toolName)
                                        put("response", parsedResp)
                                    }
                                })
                            }
                        })
                    })
                }
            }
        }

        val payload = buildJsonObject {
            putJsonObject("systemInstruction") {
                put("parts", buildJsonArray { add(buildJsonObject { put("text", systemPrompt) }) })
            }
            put("contents", contents)
            putJsonObject("generationConfig") {
                put("temperature", temperature.toDouble())
            }
            if (tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", buildJsonArray {
                            tools.forEach { tool ->
                                add(buildJsonObject {
                                    put("name", tool.name)
                                    put("description", tool.description)
                                    put("parameters", tool.parametersSchema)
                                })
                            }
                        })
                    })
                })
            }
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(mediaType))
            .header("Content-Type", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Gemini HTTP ${resp.code}: ${extractErrorMessage(body)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?: JsonArray(emptyList())
            val texts = mutableListOf<String>()
            val toolCalls = mutableListOf<AgentToolCall>()
            parts.forEach { elem ->
                val obj = elem.jsonObject
                obj["text"]?.jsonPrimitive?.content?.let(texts::add)
                obj["functionCall"]?.jsonObject?.let { fc ->
                    val name = fc["name"]?.jsonPrimitive?.content ?: return@let
                    val args = fc["args"]?.toString() ?: "{}"
                    toolCalls.add(
                        AgentToolCall(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            argumentsJson = args
                        )
                    )
                }
            }
            return AgentModelResponse(text = texts.joinToString("\n").trim(), toolCalls = toolCalls)
        }
    }

    private fun extractErrorMessage(body: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["error"]?.let { err ->
                if (err is JsonObject) err["message"]?.jsonPrimitive?.content
                else err.jsonPrimitive.content
            } ?: body.take(220)
        }.getOrElse { body.take(220).ifBlank { "Unknown API error" } }
    }
}

package com.vibe.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ClientType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val requiresApiKey: Boolean,
    val supportsToolCalling: Boolean,
    val hint: String
) {
    OPENAI(
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4.1",
        suggestedModels = listOf("gpt-4.1", "gpt-4.1-mini", "gpt-4o", "o4-mini"),
        requiresApiKey = true,
        supportsToolCalling = true,
        hint = "Uses Chat Completions API with function calling"
    ),
    ANTHROPIC(
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-20250514",
        suggestedModels = listOf("claude-sonnet-4-20250514", "claude-3-7-sonnet-latest", "claude-3-5-haiku-latest"),
        requiresApiKey = true,
        supportsToolCalling = true,
        hint = "Uses Messages API with tool_use & thinking blocks"
    ),
    GOOGLE(
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        requiresApiKey = true,
        supportsToolCalling = true,
        hint = "Uses Gemini generateContent API with functionDeclarations"
    ),
    QWEN(
        displayName = "Qwen",
        defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        suggestedModels = listOf("qwen-plus", "qwen-max", "qwen3-coder-plus", "qwen-turbo"),
        requiresApiKey = true,
        supportsToolCalling = true,
        hint = "DashScope OpenAI-compatible endpoint"
    ),
    OLLAMA(
        displayName = "Ollama / Custom",
        defaultBaseUrl = "http://10.0.2.2:11434/v1",
        defaultModel = "qwen2.5-coder:7b",
        suggestedModels = listOf("qwen2.5-coder:7b", "deepseek-coder-v2", "llama3.1:8b"),
        requiresApiKey = false,
        supportsToolCalling = true,
        hint = "Local or self-hosted OpenAI-compatible server"
    )
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT,
    TOOL,
    SYSTEM,
    PLAN
}

@Serializable
enum class BuildStage(val label: String, val description: String) {
    RESOURCE("RESOURCE", "Validate XML resources & generate R.java symbols"),
    COMPILE("COMPILE", "Analyze Java sources, imports & R references"),
    DEX("DEX", "Verify bytecode readiness & SDK compatibility"),
    PACKAGE("PACKAGE", "Archive source & build manifest into exportable ZIP"),
    SIGN("SIGN", "Compute SHA-256 digest & package metadata")
}

@Serializable
enum class LogLevel {
    INFO,
    WARN,
    ERROR
}

@Serializable
data class BuildLogEntry(
    val stage: BuildStage,
    val level: LogLevel,
    val message: String,
    val filePath: String? = null,
    val lineNumber: Int? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Serializable
data class StageResult(
    val stage: BuildStage,
    val success: Boolean,
    val durationMs: Long,
    val summary: String,
    val errorCount: Int = 0,
    val warningCount: Int = 0
)

@Serializable
data class BuildOutcome(
    val projectId: Long,
    val success: Boolean,
    val totalDurationMs: Long,
    val stages: List<StageResult>,
    val logs: List<BuildLogEntry>,
    val rSymbolsCount: Int = 0,
    val javaFilesCount: Int = 0,
    val resourceFilesCount: Int = 0,
    val packagePath: String? = null,
    val packageSizeBytes: Long = 0L,
    val sha256Checksum: String? = null,
    val finishedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class ProjectTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultPackageSuffix: String,
    val accentHex: String
)

val DefaultProjectTemplates = listOf(
    ProjectTemplate(
        id = "empty_activity",
        title = "Empty Activity",
        subtitle = "Clean Java + XML starter with crash logger",
        defaultPackageSuffix = "helloapp",
        accentHex = "#4F46E5"
    ),
    ProjectTemplate(
        id = "counter_app",
        title = "Interactive Counter",
        subtitle = "Material card counter with reset & steppers",
        defaultPackageSuffix = "counter",
        accentHex = "#0D9488"
    ),
    ProjectTemplate(
        id = "notes_list",
        title = "Quick Notes",
        subtitle = "Local note pad with add/clear list UI",
        defaultPackageSuffix = "notes",
        accentHex = "#7C3AED"
    ),
    ProjectTemplate(
        id = "dashboard",
        title = "Habit Dashboard",
        subtitle = "Stats overview with progress rows",
        defaultPackageSuffix = "dashboard",
        accentHex = "#D97706"
    )
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val temperature: Float = 0.25f,
    val maxAgentSteps: Int = 8,
    val autoBuildAfterEdit: Boolean = true,
    val activePlatformId: Long = 0L,
    val activeModelId: String = ""
)

data class WorkspaceFileEntry(
    val relativePath: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isXml: Boolean,
    val isJava: Boolean,
    val category: String
)

data class UiPatternEntry(
    val id: String,
    val category: String,
    val title: String,
    val description: String,
    val xmlSnippet: String
)

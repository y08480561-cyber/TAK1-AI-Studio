package com.vibe.app.feature.agent

import kotlinx.serialization.json.JsonObject

data class AgentToolDefinition(
    val name: String,
    val description: String,
    val parametersSchema: JsonObject
)

data class AgentToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

data class AgentToolResult(
    val toolCallId: String,
    val toolName: String,
    val resultJson: String,
    val isError: Boolean = false
)

sealed class ConversationTurn {
    data class User(val text: String) : ConversationTurn()
    data class Assistant(
        val text: String,
        val thinking: String? = null,
        val toolCalls: List<AgentToolCall> = emptyList()
    ) : ConversationTurn()
    data class ToolResults(val results: List<AgentToolResult>) : ConversationTurn()
}

data class AgentModelResponse(
    val text: String,
    val thinking: String? = null,
    val toolCalls: List<AgentToolCall> = emptyList()
)

data class LiveAgentState(
    val isRunning: Boolean = false,
    val statusText: String = "",
    val activeToolName: String? = null,
    val currentStep: Int = 0,
    val maxSteps: Int = 8
)

object AgentPrompts {
    fun buildSystemPrompt(
        projectName: String,
        packageName: String,
        projectIntent: String,
        workspaceOutline: String
    ): String = """
        You are TAK1 AI Studio's coding assistant, an expert Android engineer helping the user design, edit, and validate a native Java + XML Android app directly on their device.

        ## Active Project
        - Name: $projectName
        - Package: $packageName
        - Goal: ${projectIntent.ifBlank { "Native Java + XML Android app" }}

        ## Workspace Outline
        $workspaceOutline

        ## Guidelines
        1. Generated project code MUST be conservative Java 8 + Android XML (AppCompatActivity, standard View layouts, `R.id.*`, `R.layout.*`, `R.string.*`, `R.color.*`).
        2. Always read relevant files before editing them if you are modifying existing code.
        3. Use `write_project_file` or `edit_project_file` to make concrete changes instead of only pasting code in chat.
        4. Keep every `@string/`, `@color/`, and `R.*` reference consistent across XML and Java files.
        5. After making edits, call `run_build_pipeline` to validate XML resources, Java syntax, and R symbol references. Fix any reported errors before giving your final summary.
        6. Be concise and clear in your final answer, summarizing exactly what changed and the build status.
    """.trimIndent()
}

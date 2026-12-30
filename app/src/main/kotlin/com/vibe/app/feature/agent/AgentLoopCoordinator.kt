package com.vibe.app.feature.agent

import com.vibe.app.data.model.MessageRole
import com.vibe.app.data.repository.ChatRepository
import com.vibe.app.data.repository.ProjectRepository
import com.vibe.app.data.repository.SettingRepository
import com.vibe.app.feature.build.BuildPipeline
import com.vibe.app.feature.project.ProjectWorkspaceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class AgentLoopCoordinator(
    private val settingRepository: SettingRepository,
    private val projectRepository: ProjectRepository,
    private val chatRepository: ChatRepository,
    private val workspace: ProjectWorkspaceManager,
    private val toolRegistry: AgentToolRegistry,
    private val gateway: ProviderAgentGateway,
    private val buildPipeline: BuildPipeline
) {

    suspend fun runTurn(
        projectId: Long,
        roomId: Long,
        userPrompt: String,
        onState: (LiveAgentState) -> Unit
    ) {
        val settings = settingRepository.settings.first()
        val (platform, modelId) = settingRepository.getActivePlatformAndModel()
        val project = projectRepository.getProject(projectId) ?: return

        chatRepository.addMessage(roomId = roomId, role = MessageRole.USER, content = userPrompt)

        if (platform == null || modelId.isBlank()) {
            chatRepository.addMessage(
                roomId = roomId,
                role = MessageRole.SYSTEM,
                content = "No AI provider configured yet. Open Providers or Settings to add an OpenAI, Anthropic, Google Gemini, Qwen, or Ollama endpoint.",
                isError = true
            )
            return
        }

        if (platform.clientType.requiresApiKey && platform.apiKey.isBlank()) {
            chatRepository.addMessage(
                roomId = roomId,
                role = MessageRole.SYSTEM,
                content = "${platform.name} requires an API key. Tap Settings → Providers → ${platform.name} to add your key, then resend your prompt.",
                isError = true
            )
            return
        }

        val maxSteps = settings.maxAgentSteps.coerceIn(2, 20)
        var snapshotId: Long? = null
        var mutatedCount = 0

        try {
            // Capture pre-turn checkpoint so the user can always Undo!
            val (snapKey, fileCount) = workspace.createSnapshot(projectId)
            snapshotId = projectRepository.recordSnapshot(
                projectId = projectId,
                label = "Before: ${userPrompt.take(36)}",
                summary = "Checkpoint saved before agent turn",
                storageKey = snapKey,
                fileCount = fileCount
            )

            val priorMessages = chatRepository.getMessages(roomId)
            val history = mutableListOf<ConversationTurn>()
            priorMessages.takeLast(14).forEach { msg ->
                when (msg.role) {
                    MessageRole.USER -> history.add(ConversationTurn.User(msg.content))
                    MessageRole.ASSISTANT -> if (msg.content.isNotBlank()) {
                        history.add(ConversationTurn.Assistant(msg.content))
                    }
                    else -> Unit
                }
            }
            if (history.isEmpty() || history.last() !is ConversationTurn.User) {
                history.add(ConversationTurn.User(userPrompt))
            }

            val systemPrompt = AgentPrompts.buildSystemPrompt(
                projectName = project.name,
                packageName = project.packageName,
                projectIntent = workspace.readIntent(projectId),
                workspaceOutline = workspace.buildOutline(projectId)
            )

            var finalAssistantText = ""
            var finalThinking: String? = null
            var ranBuildInLoop = false

            for (step in 1..maxSteps) {
                onState(
                    LiveAgentState(
                        isRunning = true,
                        statusText = "Thinking with $modelId…",
                        currentStep = step,
                        maxSteps = maxSteps
                    )
                )

                val response = gateway.generateTurn(
                    platform = platform,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    history = history,
                    tools = toolRegistry.definitions,
                    temperature = settings.temperature
                )

                if (response.toolCalls.isEmpty()) {
                    finalAssistantText = response.text.ifBlank { "Completed requested changes." }
                    finalThinking = response.thinking
                    break
                }

                history.add(
                    ConversationTurn.Assistant(
                        text = response.text,
                        thinking = response.thinking,
                        toolCalls = response.toolCalls
                    )
                )

                if (response.text.isNotBlank()) {
                    chatRepository.addMessage(
                        roomId = roomId,
                        role = MessageRole.PLAN,
                        content = response.text,
                        thinking = response.thinking
                    )
                }

                val results = mutableListOf<AgentToolResult>()
                for (call in response.toolCalls) {
                    onState(
                        LiveAgentState(
                            isRunning = true,
                            statusText = AgentToolRegistry.displayNameFor(call.name),
                            activeToolName = call.name,
                            currentStep = step,
                            maxSteps = maxSteps
                        )
                    )
                    if (call.name == "run_build_pipeline") ranBuildInLoop = true
                    val result = toolRegistry.execute(
                        projectId = projectId,
                        call = call,
                        onMutated = { mutatedCount++ }
                    )
                    results.add(result)
                    chatRepository.addMessage(
                        roomId = roomId,
                        role = MessageRole.TOOL,
                        content = AgentToolRegistry.displayNameFor(call.name),
                        toolName = call.name,
                        toolArgsJson = call.argumentsJson,
                        toolResultJson = result.resultJson,
                        isError = result.isError
                    )
                }
                history.add(ConversationTurn.ToolResults(results))
            }

            if (mutatedCount > 0 && settings.autoBuildAfterEdit && !ranBuildInLoop) {
                onState(
                    LiveAgentState(
                        isRunning = true,
                        statusText = "Running validation build…",
                        activeToolName = "run_build_pipeline",
                        currentStep = maxSteps,
                        maxSteps = maxSteps
                    )
                )
                val outcome = buildPipeline.runBuild(
                    projectId = projectId,
                    projectName = project.name,
                    packageName = project.packageName,
                    targetSdk = project.targetSdk,
                    minSdk = project.minSdk
                )
                projectRepository.recordBuildOutcome(outcome)
                chatRepository.addMessage(
                    roomId = roomId,
                    role = MessageRole.TOOL,
                    content = "Run build pipeline",
                    toolName = "run_build_pipeline",
                    toolResultJson = if (outcome.success) {
                        "Build passed (${outcome.rSymbolsCount} R symbols, ${outcome.totalDurationMs} ms)"
                    } else {
                        "Build failed with ${outcome.stages.sumOf { it.errorCount }} error(s)"
                    },
                    isError = !outcome.success
                )
            }

            if (finalAssistantText.isBlank()) {
                finalAssistantText = if (mutatedCount > 0) {
                    "Applied $mutatedCount workspace change(s)."
                } else {
                    "Finished agent loop."
                }
            }

            chatRepository.addMessage(
                roomId = roomId,
                role = MessageRole.ASSISTANT,
                content = finalAssistantText,
                thinking = finalThinking,
                snapshotId = if (mutatedCount > 0) snapshotId else null,
                filesChangedCount = mutatedCount
            )
        } catch (ce: CancellationException) {
            chatRepository.addMessage(
                roomId = roomId,
                role = MessageRole.SYSTEM,
                content = "Agent turn cancelled."
            )
            throw ce
        } catch (e: Exception) {
            chatRepository.addMessage(
                roomId = roomId,
                role = MessageRole.SYSTEM,
                content = e.message ?: "Request failed. Check your API key, endpoint URL, and network connection.",
                isError = true
            )
        } finally {
            onState(LiveAgentState(isRunning = false))
        }
    }
}

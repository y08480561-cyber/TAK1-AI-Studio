package com.vibe.app.feature.agent

import com.vibe.app.data.repository.ProjectRepository
import com.vibe.app.feature.build.BuildPipeline
import com.vibe.app.feature.project.ProjectWorkspaceManager
import com.vibe.app.feature.project.UiPatternCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class AgentToolRegistry(
    private val workspace: ProjectWorkspaceManager,
    private val projectRepository: ProjectRepository,
    private val buildPipeline: BuildPipeline
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    val definitions: List<AgentToolDefinition> = listOf(
        AgentToolDefinition(
            name = "list_project_files",
            description = "List all files in the active project workspace.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            }
        ),
        AgentToolDefinition(
            name = "read_project_file",
            description = "Read the text content of a project file by relative path (e.g., src/main/res/layout/activity_main.xml).",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") {
                        put("type", "string")
                        put("description", "Relative path inside the project app directory")
                    }
                }
                put("required", buildJsonArray { add("path") })
            }
        ),
        AgentToolDefinition(
            name = "write_project_file",
            description = "Create or completely overwrite a file in the project workspace.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") { put("type", "string") }
                    putJsonObject("content") { put("type", "string") }
                }
                put("required", buildJsonArray { add("path"); add("content") })
            }
        ),
        AgentToolDefinition(
            name = "edit_project_file",
            description = "Replace the first occurrence of old_text with new_text in an existing project file.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") { put("type", "string") }
                    putJsonObject("old_text") { put("type", "string") }
                    putJsonObject("new_text") { put("type", "string") }
                }
                put("required", buildJsonArray { add("path"); add("old_text"); add("new_text") })
            }
        ),
        AgentToolDefinition(
            name = "delete_project_file",
            description = "Delete a file from the project workspace.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("path") { put("type", "string") }
                }
                put("required", buildJsonArray { add("path") })
            }
        ),
        AgentToolDefinition(
            name = "grep_project_files",
            description = "Search for a text query across all files in the workspace.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("query") { put("type", "string") }
                }
                put("required", buildJsonArray { add("query") })
            }
        ),
        AgentToolDefinition(
            name = "get_project_memo",
            description = "Read the project intent memo and workspace outline.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            }
        ),
        AgentToolDefinition(
            name = "update_project_intent",
            description = "Update the project intent markdown memo.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("intent") { put("type", "string") }
                }
                put("required", buildJsonArray { add("intent") })
            }
        ),
        AgentToolDefinition(
            name = "list_ui_patterns",
            description = "Browse built-in Android XML UI block patterns.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            }
        ),
        AgentToolDefinition(
            name = "rename_project",
            description = "Rename the active project.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("new_name") { put("type", "string") }
                }
                put("required", buildJsonArray { add("new_name") })
            }
        ),
        AgentToolDefinition(
            name = "update_launcher_icon",
            description = "Update the project's launcher icon background hex color and short label.",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    putJsonObject("color_hex") { put("type", "string") }
                    putJsonObject("label") { put("type", "string") }
                }
                put("required", buildJsonArray { add("color_hex") })
            }
        ),
        AgentToolDefinition(
            name = "run_build_pipeline",
            description = "Run the 5-stage validation & packaging pipeline (RESOURCE -> COMPILE -> DEX -> PACKAGE -> SIGN).",
            parametersSchema = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {}
            }
        )
    )

    suspend fun execute(
        projectId: Long,
        call: AgentToolCall,
        onMutated: () -> Unit = {}
    ): AgentToolResult {
        return try {
            val args = if (call.argumentsJson.isBlank()) {
                JsonObject(emptyMap())
            } else {
                json.parseToJsonElement(call.argumentsJson).jsonObject
            }

            val output = when (call.name) {
                "list_project_files" -> {
                    val files = workspace.listFiles(projectId)
                    buildJsonObject {
                        put("count", files.size)
                        put("files", buildJsonArray {
                            files.forEach { entry ->
                                add(buildJsonObject {
                                    put("path", entry.relativePath)
                                    put("category", entry.category)
                                    put("bytes", entry.sizeBytes)
                                })
                            }
                        })
                    }.toString()
                }
                "read_project_file" -> {
                    val path = args.stringArg("path")
                    val content = workspace.readFile(projectId, path)
                    buildJsonObject {
                        put("path", path)
                        put("content", content.take(16000))
                    }.toString()
                }
                "write_project_file" -> {
                    val path = args.stringArg("path")
                    val content = args.stringArg("content")
                    val entry = workspace.writeFile(projectId, path, content)
                    onMutated()
                    buildJsonObject {
                        put("status", "written")
                        put("path", entry.relativePath)
                        put("bytes", entry.sizeBytes)
                    }.toString()
                }
                "edit_project_file" -> {
                    val path = args.stringArg("path")
                    val oldText = args.stringArg("old_text")
                    val newText = args.stringArg("new_text")
                    val ok = workspace.editFile(projectId, path, oldText, newText)
                    if (!ok) error("Could not find old_text inside $path")
                    onMutated()
                    buildJsonObject {
                        put("status", "edited")
                        put("path", path)
                    }.toString()
                }
                "delete_project_file" -> {
                    val path = args.stringArg("path")
                    val deleted = workspace.deleteFile(projectId, path)
                    if (deleted) onMutated()
                    buildJsonObject {
                        put("deleted", deleted)
                        put("path", path)
                    }.toString()
                }
                "grep_project_files" -> {
                    val query = args.stringArg("query")
                    val matches = workspace.grepFiles(projectId, query)
                    buildJsonObject {
                        put("count", matches.size)
                        put("matches", buildJsonArray { matches.forEach { add(it) } })
                    }.toString()
                }
                "get_project_memo" -> {
                    buildJsonObject {
                        put("intent", workspace.readIntent(projectId))
                        put("outline", workspace.buildOutline(projectId))
                    }.toString()
                }
                "update_project_intent" -> {
                    val intent = args.stringArg("intent")
                    workspace.writeIntent(projectId, intent)
                    projectRepository.updateProjectIntent(projectId, intent)
                    buildJsonObject { put("status", "updated") }.toString()
                }
                "list_ui_patterns" -> {
                    buildJsonObject {
                        put("patterns", buildJsonArray {
                            UiPatternCatalog.patterns.forEach { p ->
                                add(buildJsonObject {
                                    put("id", p.id)
                                    put("title", p.title)
                                    put("description", p.description)
                                    put("xml", p.xmlSnippet)
                                })
                            }
                        })
                    }.toString()
                }
                "rename_project" -> {
                    val newName = args.stringArg("new_name")
                    projectRepository.renameProject(projectId, newName)
                    buildJsonObject { put("renamed_to", newName) }.toString()
                }
                "update_launcher_icon" -> {
                    val hex = args.stringArg("color_hex")
                    val label = args["label"]?.jsonPrimitive?.content.orEmpty()
                    workspace.updateLauncherIconColor(projectId, hex)
                    projectRepository.updateProjectIcon(projectId, hex, label)
                    onMutated()
                    buildJsonObject {
                        put("status", "updated")
                        put("color_hex", hex)
                    }.toString()
                }
                "run_build_pipeline" -> {
                    val project = projectRepository.getProject(projectId) ?: error("Project not found")
                    val outcome = buildPipeline.runBuild(
                        projectId = projectId,
                        projectName = project.name,
                        packageName = project.packageName,
                        targetSdk = project.targetSdk,
                        minSdk = project.minSdk
                    )
                    projectRepository.recordBuildOutcome(outcome)
                    buildJsonObject {
                        put("success", outcome.success)
                        put("duration_ms", outcome.totalDurationMs)
                        put("r_symbols", outcome.rSymbolsCount)
                        put("errors", buildJsonArray {
                            outcome.logs.filter { it.level.name == "ERROR" }.forEach {
                                add("${it.filePath ?: "build"}:${it.lineNumber ?: 0}: ${it.message}")
                            }
                        })
                        put("warnings", buildJsonArray {
                            outcome.logs.filter { it.level.name == "WARN" }.forEach { add(it.message) }
                        })
                    }.toString()
                }
                else -> error("Unknown tool: ${call.name}")
            }

            AgentToolResult(
                toolCallId = call.id,
                toolName = call.name,
                resultJson = output,
                isError = false
            )
        } catch (e: Exception) {
            AgentToolResult(
                toolCallId = call.id,
                toolName = call.name,
                resultJson = buildJsonObject { put("error", e.message ?: "Tool execution failed") }.toString(),
                isError = true
            )
        }
    }

    private fun JsonObject.stringArg(key: String): String =
        this[key]?.jsonPrimitive?.content ?: error("Missing required argument '$key'")

    companion object {
        fun displayNameFor(toolName: String): String = when (toolName) {
            "list_project_files" -> "List workspace files"
            "read_project_file" -> "Read file"
            "write_project_file" -> "Write file"
            "edit_project_file" -> "Edit file"
            "delete_project_file" -> "Delete file"
            "grep_project_files" -> "Search code"
            "get_project_memo" -> "Read project memo"
            "update_project_intent" -> "Update project intent"
            "list_ui_patterns" -> "Browse UI patterns"
            "rename_project" -> "Rename project"
            "update_launcher_icon" -> "Update launcher icon"
            "run_build_pipeline" -> "Run build pipeline"
            else -> toolName
        }
    }
}

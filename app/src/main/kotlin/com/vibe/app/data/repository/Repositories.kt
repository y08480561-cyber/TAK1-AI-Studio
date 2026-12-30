package com.vibe.app.data.repository

import com.vibe.app.data.database.VibeDatabase
import com.vibe.app.data.database.entity.BuildReportEntity
import com.vibe.app.data.database.entity.ChatRoomEntity
import com.vibe.app.data.database.entity.MessageEntity
import com.vibe.app.data.database.entity.PlatformEntity
import com.vibe.app.data.database.entity.PlatformModelEntity
import com.vibe.app.data.database.entity.ProjectEntity
import com.vibe.app.data.database.entity.SnapshotEntity
import com.vibe.app.data.datastore.SettingDataSource
import com.vibe.app.data.model.AppSettings
import com.vibe.app.data.model.BuildOutcome
import com.vibe.app.data.model.ClientType
import com.vibe.app.data.model.MessageRole
import com.vibe.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingRepository(
    private val db: VibeDatabase,
    private val settingDataSource: SettingDataSource
) {
    val settings: Flow<AppSettings> = settingDataSource.settingsFlow
    val platforms: Flow<List<PlatformEntity>> = db.platformDao().observeAll()
    val models: Flow<List<PlatformModelEntity>> = db.platformModelDao().observeAll()

    suspend fun ensureDefaultProvidersSeeded() {
        val existing = db.platformDao().getAll()
        if (existing.isNotEmpty()) return

        ClientType.entries.forEachIndexed { index, type ->
            val platformId = db.platformDao().insert(
                PlatformEntity(
                    name = type.displayName,
                    clientType = type,
                    apiUrl = type.defaultBaseUrl,
                    apiKey = "",
                    enabled = index < 3,
                    isDefault = index == 2
                )
            )
            type.suggestedModels.forEach { modelId ->
                db.platformModelDao().insert(
                    PlatformModelEntity(
                        platformId = platformId,
                        modelId = modelId,
                        displayName = modelId,
                        supportsTools = type.supportsToolCalling
                    )
                )
            }
            if (index == 2) {
                settingDataSource.setActiveModel(platformId, type.defaultModel)
            }
        }
    }

    suspend fun savePlatform(
        id: Long = 0L,
        name: String,
        clientType: ClientType,
        apiUrl: String,
        apiKey: String,
        enabled: Boolean,
        isDefault: Boolean,
        models: List<String>
    ): Long {
        if (isDefault) db.platformDao().clearDefaults()
        val platformId = if (id == 0L) {
            db.platformDao().insert(
                PlatformEntity(
                    name = name.trim(),
                    clientType = clientType,
                    apiUrl = apiUrl.trim().trimEnd('/'),
                    apiKey = apiKey.trim(),
                    enabled = enabled,
                    isDefault = isDefault
                )
            )
        } else {
            val prev = db.platformDao().getById(id)
            db.platformDao().update(
                (prev ?: PlatformEntity(id = id, name = name, clientType = clientType, apiUrl = apiUrl)).copy(
                    name = name.trim(),
                    clientType = clientType,
                    apiUrl = apiUrl.trim().trimEnd('/'),
                    apiKey = apiKey.trim(),
                    enabled = enabled,
                    isDefault = isDefault
                )
            )
            id
        }

        val cleanedModels = models.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanedModels.isNotEmpty()) {
            db.platformModelDao().deleteByPlatform(platformId)
            cleanedModels.forEach { modelId ->
                db.platformModelDao().insert(
                    PlatformModelEntity(
                        platformId = platformId,
                        modelId = modelId,
                        displayName = modelId,
                        supportsTools = clientType.supportsToolCalling
                    )
                )
            }
            if (isDefault) {
                settingDataSource.setActiveModel(platformId, cleanedModels.first())
            }
        }
        return platformId
    }

    suspend fun deletePlatform(platformId: Long) {
        db.platformDao().deleteById(platformId)
    }

    suspend fun setDefaultPlatform(platformId: Long) {
        db.platformDao().clearDefaults()
        db.platformDao().setDefault(platformId)
        val model = db.platformModelDao().getByPlatform(platformId).firstOrNull()?.modelId
        if (!model.isNullOrBlank()) {
            settingDataSource.setActiveModel(platformId, model)
        }
    }

    suspend fun getActivePlatformAndModel(): Pair<PlatformEntity?, String> {
        val prefs = settingDataSource.settingsFlow.first()
        val platforms = db.platformDao().getAll()
        val platform = platforms.firstOrNull { it.id == prefs.activePlatformId }
            ?: platforms.firstOrNull { it.isDefault }
            ?: platforms.firstOrNull { it.enabled }
            ?: platforms.firstOrNull()
        val modelId = if (prefs.activeModelId.isNotBlank() && platform != null &&
            db.platformModelDao().getByPlatform(platform.id).any { it.modelId == prefs.activeModelId }
        ) {
            prefs.activeModelId
        } else {
            platform?.let { db.platformModelDao().getByPlatform(it.id).firstOrNull()?.modelId }
                ?: platform?.clientType?.defaultModel.orEmpty()
        }
        return platform to modelId
    }

    suspend fun setThemeMode(mode: ThemeMode) = settingDataSource.setThemeMode(mode)
    suspend fun setDynamicColor(enabled: Boolean) = settingDataSource.setDynamicColor(enabled)
    suspend fun setOnboardingCompleted(done: Boolean) = settingDataSource.setOnboardingCompleted(done)
    suspend fun setTemperature(value: Float) = settingDataSource.setTemperature(value)
    suspend fun setMaxAgentSteps(steps: Int) = settingDataSource.setMaxAgentSteps(steps)
    suspend fun setAutoBuildAfterEdit(enabled: Boolean) = settingDataSource.setAutoBuildAfterEdit(enabled)
    suspend fun setActiveModel(platformId: Long, modelId: String) = settingDataSource.setActiveModel(platformId, modelId)
}

class ProjectRepository(private val db: VibeDatabase) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeProjects(): Flow<List<ProjectEntity>> = db.projectDao().observeAll()
    fun observeProject(id: Long): Flow<ProjectEntity?> = db.projectDao().observeById(id)
    suspend fun getProject(id: Long): ProjectEntity? = db.projectDao().getById(id)

    suspend fun createProject(
        name: String,
        packageName: String,
        description: String,
        templateId: String,
        iconColorHex: String
    ): Long {
        val label = name.trim().take(1).uppercase().ifEmpty { "V" }
        val now = System.currentTimeMillis()
        val projectId = db.projectDao().insert(
            ProjectEntity(
                name = name.trim(),
                packageName = packageName.trim(),
                description = description.trim(),
                appIntent = description.trim().ifEmpty { "A native Android Java + XML application." },
                templateId = templateId,
                iconColorHex = iconColorHex,
                iconLabel = label,
                createdAt = now,
                updatedAt = now
            )
        )
        db.chatRoomDao().insert(
            ChatRoomEntity(
                projectId = projectId,
                title = name.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
        return projectId
    }

    suspend fun renameProject(projectId: Long, newName: String) {
        val existing = db.projectDao().getById(projectId) ?: return
        db.projectDao().update(
            existing.copy(
                name = newName.trim(),
                iconLabel = newName.trim().take(1).uppercase().ifEmpty { existing.iconLabel },
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateProjectIntent(projectId: Long, intent: String) {
        val existing = db.projectDao().getById(projectId) ?: return
        db.projectDao().update(
            existing.copy(
                appIntent = intent.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateProjectIcon(projectId: Long, colorHex: String, label: String) {
        val existing = db.projectDao().getById(projectId) ?: return
        db.projectDao().update(
            existing.copy(
                iconColorHex = colorHex,
                iconLabel = label.take(2).uppercase().ifEmpty { existing.iconLabel },
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordBuildOutcome(outcome: BuildOutcome) {
        val existing = db.projectDao().getById(outcome.projectId) ?: return
        val errorCount = outcome.stages.sumOf { it.errorCount }
        val warningCount = outcome.stages.sumOf { it.warningCount }
        db.projectDao().update(
            existing.copy(
                lastBuildSuccess = outcome.success,
                lastBuildDurationMs = outcome.totalDurationMs,
                lastBuildTimeMs = outcome.finishedAtMs,
                lastBuildErrorCount = errorCount,
                updatedAt = outcome.finishedAtMs
            )
        )
        db.buildReportDao().insert(
            BuildReportEntity(
                projectId = outcome.projectId,
                success = outcome.success,
                durationMs = outcome.totalDurationMs,
                errorCount = errorCount,
                warningCount = warningCount,
                outcomeJson = json.encodeToString(outcome),
                createdAt = outcome.finishedAtMs
            )
        )
    }

    suspend fun deleteProject(projectId: Long) {
        db.projectDao().deleteById(projectId)
    }

    fun observeLatestBuildReport(projectId: Long): Flow<BuildReportEntity?> =
        db.buildReportDao().observeLatest(projectId)

    fun observeBuildHistory(projectId: Long): Flow<List<BuildReportEntity>> =
        db.buildReportDao().observeHistory(projectId)

    fun parseOutcome(report: BuildReportEntity): BuildOutcome? =
        runCatching { json.decodeFromString<BuildOutcome>(report.outcomeJson) }.getOrNull()

    fun observeSnapshots(projectId: Long): Flow<List<SnapshotEntity>> =
        db.snapshotDao().observeByProject(projectId)

    suspend fun getSnapshot(snapshotId: Long): SnapshotEntity? =
        db.snapshotDao().getById(snapshotId)

    suspend fun recordSnapshot(
        projectId: Long,
        label: String,
        summary: String,
        storageKey: String,
        fileCount: Int
    ): Long = db.snapshotDao().insert(
        SnapshotEntity(
            projectId = projectId,
            label = label,
            summary = summary,
            storageKey = storageKey,
            fileCount = fileCount
        )
    )

    suspend fun deleteSnapshot(snapshotId: Long) = db.snapshotDao().deleteById(snapshotId)
}

class ChatRepository(private val db: VibeDatabase) {
    suspend fun getOrCreateRoom(projectId: Long, title: String): ChatRoomEntity {
        val existing = db.chatRoomDao().getLatestForProject(projectId)
        if (existing != null) return existing
        val now = System.currentTimeMillis()
        val id = db.chatRoomDao().insert(
            ChatRoomEntity(
                projectId = projectId,
                title = title,
                createdAt = now,
                updatedAt = now
            )
        )
        return ChatRoomEntity(id = id, projectId = projectId, title = title, createdAt = now, updatedAt = now)
    }

    fun observeMessages(roomId: Long): Flow<List<MessageEntity>> = db.messageDao().observeByRoom(roomId)
    suspend fun getMessages(roomId: Long): List<MessageEntity> = db.messageDao().getByRoom(roomId)

    suspend fun addMessage(
        roomId: Long,
        role: MessageRole,
        content: String,
        thinking: String? = null,
        toolName: String? = null,
        toolArgsJson: String? = null,
        toolResultJson: String? = null,
        isError: Boolean = false,
        snapshotId: Long? = null,
        filesChangedCount: Int = 0
    ): Long {
        val now = System.currentTimeMillis()
        db.chatRoomDao().touch(roomId, now)
        return db.messageDao().insert(
            MessageEntity(
                chatRoomId = roomId,
                role = role,
                content = content,
                thinking = thinking,
                toolName = toolName,
                toolArgsJson = toolArgsJson,
                toolResultJson = toolResultJson,
                isError = isError,
                snapshotId = snapshotId,
                filesChangedCount = filesChangedCount,
                createdAt = now
            )
        )
    }

    suspend fun clearMessages(roomId: Long) {
        db.messageDao().clearRoom(roomId)
    }
}

package com.vibe.app.presentation.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vibe.app.AppContainer
import com.vibe.app.data.database.entity.BuildReportEntity
import com.vibe.app.data.database.entity.MessageEntity
import com.vibe.app.data.database.entity.PlatformEntity
import com.vibe.app.data.database.entity.PlatformModelEntity
import com.vibe.app.data.database.entity.ProjectEntity
import com.vibe.app.data.database.entity.SnapshotEntity
import com.vibe.app.data.model.AppSettings
import com.vibe.app.data.model.BuildOutcome
import com.vibe.app.data.model.BuildStage
import com.vibe.app.data.model.ClientType
import com.vibe.app.data.model.MessageRole
import com.vibe.app.data.model.ThemeMode
import com.vibe.app.data.model.WorkspaceFileEntry
import com.vibe.app.feature.agent.LiveAgentState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val platforms: StateFlow<List<PlatformEntity>> = container.settingRepository.platforms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val platformModels: StateFlow<List<PlatformModelEntity>> = container.settingRepository.models
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<ProjectEntity>> = container.projectRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _liveAgentState = MutableStateFlow(LiveAgentState())
    val liveAgentState: StateFlow<LiveAgentState> = _liveAgentState.asStateFlow()

    private val _activeBuildStage = MutableStateFlow<BuildStage?>(null)
    val activeBuildStage: StateFlow<BuildStage?> = _activeBuildStage.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _providerTestResult = MutableStateFlow<String?>(null)
    val providerTestResult: StateFlow<String?> = _providerTestResult.asStateFlow()

    private val _isTestingProvider = MutableStateFlow(false)
    val isTestingProvider: StateFlow<Boolean> = _isTestingProvider.asStateFlow()

    private var agentJob: Job? = null

    init {
        viewModelScope.launch {
            container.settingRepository.ensureDefaultProvidersSeeded()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearProviderTestResult() {
        _providerTestResult.value = null
    }

    fun observeProject(projectId: Long): Flow<ProjectEntity?> =
        container.projectRepository.observeProject(projectId)

    fun observeSnapshots(projectId: Long): Flow<List<SnapshotEntity>> =
        container.projectRepository.observeSnapshots(projectId)

    fun observeLatestBuild(projectId: Long): Flow<BuildReportEntity?> =
        container.projectRepository.observeLatestBuildReport(projectId)

    fun parseOutcome(report: BuildReportEntity): BuildOutcome? =
        container.projectRepository.parseOutcome(report)

    suspend fun getOrCreateRoomId(projectId: Long, title: String): Long =
        container.chatRepository.getOrCreateRoom(projectId, title).id

    fun observeMessages(roomId: Long): Flow<List<MessageEntity>> =
        container.chatRepository.observeMessages(roomId)

    fun createProject(
        name: String,
        packageSuffix: String,
        description: String,
        templateId: String,
        accentHex: String,
        onCreated: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val cleanSuffix = packageSuffix
                .lowercase()
                .replace(Regex("[^a-z0-9]"), "")
                .ifEmpty { "myapp" }
            val fullPackage = "com.vibe.generated.$cleanSuffix"
            val id = container.projectRepository.createProject(
                name = name.ifBlank { "Untitled App" },
                packageName = fullPackage,
                description = description,
                templateId = templateId,
                iconColorHex = accentHex
            )
            container.workspaceManager.initializeWorkspace(
                projectId = id,
                appName = name.ifBlank { "Untitled App" },
                packageName = fullPackage,
                description = description,
                templateId = templateId,
                accentHex = accentHex
            )
            val (snapKey, fileCount) = container.workspaceManager.createSnapshot(id)
            container.projectRepository.recordSnapshot(
                projectId = id,
                label = "Initial template",
                summary = "Created from $templateId starter",
                storageKey = snapKey,
                fileCount = fileCount
            )
            val outcome = container.buildPipeline.runBuild(
                projectId = id,
                projectName = name.ifBlank { "Untitled App" },
                packageName = fullPackage
            )
            container.projectRepository.recordBuildOutcome(outcome)
            onCreated(id)
        }
    }

    fun renameProject(projectId: Long, newName: String) {
        viewModelScope.launch {
            container.projectRepository.renameProject(projectId, newName)
            _statusMessage.value = "Project renamed"
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            container.workspaceManager.deleteProjectFiles(projectId)
            container.projectRepository.deleteProject(projectId)
            _statusMessage.value = "Project deleted"
        }
    }

    fun sendAgentPrompt(projectId: Long, roomId: Long, prompt: String) {
        if (prompt.isBlank() || _liveAgentState.value.isRunning) return
        agentJob = viewModelScope.launch {
            container.agentLoop.runTurn(
                projectId = projectId,
                roomId = roomId,
                userPrompt = prompt.trim(),
                onState = { _liveAgentState.value = it }
            )
        }
    }

    fun stopAgent() {
        agentJob?.cancel()
        agentJob = null
        _liveAgentState.value = LiveAgentState(isRunning = false)
    }

    fun runBuild(projectId: Long, onDone: ((BuildOutcome) -> Unit)? = null) {
        viewModelScope.launch {
            val project = container.projectRepository.getProject(projectId) ?: return@launch
            val outcome = container.buildPipeline.runBuild(
                projectId = projectId,
                projectName = project.name,
                packageName = project.packageName,
                targetSdk = project.targetSdk,
                minSdk = project.minSdk,
                onStageStarted = { stage -> _activeBuildStage.value = stage }
            )
            container.projectRepository.recordBuildOutcome(outcome)
            _activeBuildStage.value = null
            _statusMessage.value = if (outcome.success) {
                "Build passed in ${outcome.totalDurationMs} ms"
            } else {
                "Build failed (${outcome.stages.sumOf { it.errorCount }} error(s))"
            }
            onDone?.invoke(outcome)
        }
    }

    fun restoreSnapshot(projectId: Long, snapshot: SnapshotEntity, roomId: Long? = null) {
        viewModelScope.launch {
            val restored = container.workspaceManager.restoreSnapshot(projectId, snapshot.storageKey)
            if (roomId != null) {
                container.chatRepository.addMessage(
                    roomId = roomId,
                    role = MessageRole.SYSTEM,
                    content = "Restored snapshot \"${snapshot.label}\" ($restored files)."
                )
            }
            _statusMessage.value = "Restored $restored files from snapshot"
            runBuild(projectId)
        }
    }

    fun saveIntent(projectId: Long, intent: String) {
        viewModelScope.launch {
            container.workspaceManager.writeIntent(projectId, intent)
            container.projectRepository.updateProjectIntent(projectId, intent)
            _statusMessage.value = "Project memo updated"
        }
    }

    suspend fun loadWorkspaceFiles(projectId: Long): List<WorkspaceFileEntry> =
        container.workspaceManager.listFiles(projectId)

    suspend fun readWorkspaceFile(projectId: Long, path: String): String =
        container.workspaceManager.readFile(projectId, path)

    suspend fun writeWorkspaceFile(projectId: Long, path: String, content: String): WorkspaceFileEntry =
        container.workspaceManager.writeFile(projectId, path, content)

    suspend fun deleteWorkspaceFile(projectId: Long, path: String): Boolean =
        container.workspaceManager.deleteFile(projectId, path)

    suspend fun readIntent(projectId: Long): String =
        container.workspaceManager.readIntent(projectId)

    fun savePlatform(
        id: Long = 0L,
        name: String,
        clientType: ClientType,
        apiUrl: String,
        apiKey: String,
        enabled: Boolean,
        isDefault: Boolean,
        models: List<String>
    ) {
        viewModelScope.launch {
            container.settingRepository.savePlatform(
                id = id,
                name = name,
                clientType = clientType,
                apiUrl = apiUrl,
                apiKey = apiKey,
                enabled = enabled,
                isDefault = isDefault,
                models = models
            )
            _statusMessage.value = "Saved provider \"$name\""
        }
    }

    fun deletePlatform(platformId: Long) {
        viewModelScope.launch {
            container.settingRepository.deletePlatform(platformId)
            _statusMessage.value = "Provider removed"
        }
    }

    fun setDefaultPlatform(platformId: Long) {
        viewModelScope.launch {
            container.settingRepository.setDefaultPlatform(platformId)
        }
    }

    fun setActiveModel(platformId: Long, modelId: String) {
        viewModelScope.launch {
            container.settingRepository.setActiveModel(platformId, modelId)
        }
    }

    fun testProvider(platform: PlatformEntity, modelId: String) {
        viewModelScope.launch {
            _isTestingProvider.value = true
            _providerTestResult.value = null
            val res = container.gateway.testConnection(platform, modelId)
            _providerTestResult.value = res.fold(
                onSuccess = { it },
                onFailure = { "Error: ${it.message}" }
            )
            _isTestingProvider.value = false
        }
    }

    fun clearChat(roomId: Long) {
        viewModelScope.launch {
            container.chatRepository.clearMessages(roomId)
            _statusMessage.value = "Conversation cleared"
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { container.settingRepository.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settingRepository.setDynamicColor(enabled) }
    }

    fun setTemperature(value: Float) {
        viewModelScope.launch { container.settingRepository.setTemperature(value) }
    }

    fun setMaxAgentSteps(steps: Int) {
        viewModelScope.launch { container.settingRepository.setMaxAgentSteps(steps) }
    }

    fun setAutoBuild(enabled: Boolean) {
        viewModelScope.launch { container.settingRepository.setAutoBuildAfterEdit(enabled) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(container) as T
                }
            }
    }
}

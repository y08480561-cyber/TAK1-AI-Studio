package com.vibe.app.presentation.ui.pastebuild

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vibe.app.AppContainer
import com.vibe.app.data.database.entity.ProjectEntity
import com.vibe.app.data.model.BuildOutcome
import com.vibe.app.data.model.BuildStage
import com.vibe.app.feature.pastebuild.ConflictPolicy
import com.vibe.app.feature.pastebuild.FileConflict
import com.vibe.app.feature.pastebuild.MultiFilePasteParser
import com.vibe.app.feature.pastebuild.PasteApplyResult
import com.vibe.app.feature.pastebuild.PasteBuildEngine
import com.vibe.app.feature.pastebuild.PasteFormat
import com.vibe.app.feature.pastebuild.PasteParseResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PasteBuildUiState(
    val rawInput: String = "",
    val selectedFormat: PasteFormat = PasteFormat.AUTO,
    val conflictPolicy: ConflictPolicy = ConflictPolicy.OVERWRITE,
    val selectedProjectId: Long? = null,
    val newProjectName: String = "Pasted Android App",
    val newProjectPkgSuffix: String = "pastedapp",
    val parseResult: PasteParseResult? = null,
    val conflicts: List<FileConflict> = emptyList(),
    val lastApplyResult: PasteApplyResult? = null,
    val lastBuildOutcome: BuildOutcome? = null,
    val activeBuildStage: BuildStage? = null,
    val isBusy: Boolean = false,
    val statusBanner: String? = null
)

class PasteBuildViewModel(
    private val container: AppContainer,
    initialProjectId: Long?
) : ViewModel() {

    private val engine: PasteBuildEngine = container.pasteBuildEngine

    val projects: StateFlow<List<ProjectEntity>> = container.projectRepository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(PasteBuildUiState(selectedProjectId = initialProjectId))
    val uiState: StateFlow<PasteBuildUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (initialProjectId != null) {
                val existingOutcome = container.projectRepository.getProject(initialProjectId)?.let {
                    container.database.buildReportDao().getLatest(it.id)
                }?.let { container.projectRepository.parseOutcome(it) }
                _uiState.update { it.copy(lastBuildOutcome = existingOutcome) }
            }
        }
    }

    fun selectProject(projectId: Long?) {
        _uiState.update { it.copy(selectedProjectId = projectId, lastBuildOutcome = null) }
        recomputePreview()
        if (projectId != null) {
            viewModelScope.launch {
                val latest = container.database.buildReportDao().getLatest(projectId)
                    ?.let { container.projectRepository.parseOutcome(it) }
                _uiState.update { it.copy(lastBuildOutcome = latest) }
            }
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(rawInput = value, statusBanner = null) }
        recomputePreview()
    }

    fun onFormatChanged(format: PasteFormat) {
        _uiState.update { it.copy(selectedFormat = format) }
        recomputePreview()
    }

    fun onConflictPolicyChanged(policy: ConflictPolicy) {
        _uiState.update { it.copy(conflictPolicy = policy) }
    }

    fun onNewProjectNameChanged(name: String) {
        val suffix = name.lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "pastedapp" }
        _uiState.update { it.copy(newProjectName = name, newProjectPkgSuffix = suffix) }
    }

    fun loadSample() {
        _uiState.update {
            it.copy(
                rawInput = MultiFilePasteParser.sampleDelimitedPayload,
                selectedFormat = PasteFormat.AUTO,
                statusBanner = "Loaded offline sample (4 files, no network used)."
            )
        }
        recomputePreview()
    }

    fun clearInput() {
        _uiState.update {
            it.copy(
                rawInput = "",
                parseResult = null,
                conflicts = emptyList(),
                statusBanner = null
            )
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun recomputePreview() {
        val state = _uiState.value
        if (state.rawInput.isBlank()) {
            _uiState.update { it.copy(parseResult = null, conflicts = emptyList()) }
            return
        }
        val baseDir = state.selectedProjectId?.let { container.workspaceManager.appDir(it) }
        val parsed = MultiFilePasteParser.parse(
            rawInput = state.rawInput,
            requestedFormat = state.selectedFormat,
            workspaceBaseDir = baseDir
        )
        _uiState.update { it.copy(parseResult = parsed) }
        if (state.selectedProjectId != null && parsed.files.isNotEmpty()) {
            viewModelScope.launch {
                val foundConflicts = engine.detectConflicts(state.selectedProjectId, parsed.files)
                _uiState.update { it.copy(conflicts = foundConflicts) }
            }
        } else {
            _uiState.update { it.copy(conflicts = emptyList()) }
        }
    }

    fun createWorkspaceAndApply() {
        val parsed = _uiState.value.parseResult ?: return
        if (!parsed.isValid || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusBanner = null) }
            val name = _uiState.value.newProjectName.trim().ifEmpty { "Pasted Android App" }
            val suffix = _uiState.value.newProjectPkgSuffix.lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "pastedapp" }
            val pkg = "com.vibe.generated.$suffix"
            val newId = container.projectRepository.createProject(
                name = name,
                packageName = pkg,
                description = "Created offline via Paste & Build (${parsed.files.size} file(s)).",
                templateId = "empty_activity",
                iconColorHex = "#4F46E5"
            )
            container.workspaceManager.initializeWorkspace(
                projectId = newId,
                appName = name,
                packageName = pkg,
                description = "Offline Paste & Build workspace",
                templateId = "empty_activity",
                accentHex = "#4F46E5"
            )
            val result = engine.applyTransactionally(
                projectId = newId,
                files = parsed.files,
                conflictPolicy = ConflictPolicy.OVERWRITE,
                label = "Initial Paste & Build import"
            )
            val outcome = if (result.success) {
                engine.validateAndExport(newId) { stage ->
                    _uiState.update { it.copy(activeBuildStage = stage) }
                }
            } else null

            _uiState.update {
                it.copy(
                    selectedProjectId = newId,
                    isBusy = false,
                    activeBuildStage = null,
                    lastApplyResult = result,
                    lastBuildOutcome = outcome,
                    statusBanner = if (result.success) {
                        "Created \"$name\" and applied ${result.appliedPaths.size} file(s). Snapshot saved for Undo."
                    } else {
                        result.errorMessage ?: "Apply failed and rolled back."
                    }
                )
            }
            recomputePreview()
        }
    }

    fun applyToSelectedProject() {
        val projectId = _uiState.value.selectedProjectId ?: return
        val parsed = _uiState.value.parseResult ?: return
        if (!parsed.isValid || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusBanner = null) }
            val result = engine.applyTransactionally(
                projectId = projectId,
                files = parsed.files,
                conflictPolicy = _uiState.value.conflictPolicy,
                label = "Paste & Build (${parsed.files.size} files)"
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastApplyResult = result,
                    statusBanner = if (result.success) {
                        "Applied ${result.appliedPaths.size} file(s), skipped ${result.skippedPaths.size}. Snapshot saved."
                    } else {
                        result.errorMessage ?: "Apply failed; workspace rolled back."
                    }
                )
            }
            recomputePreview()
        }
    }

    fun undoLastApply() {
        val projectId = _uiState.value.selectedProjectId ?: return
        val snapKey = _uiState.value.lastApplyResult?.snapshotKey ?: return
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val restored = engine.undoApply(projectId, snapKey)
            val outcome = engine.validateAndExport(projectId) { stage ->
                _uiState.update { it.copy(activeBuildStage = stage) }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeBuildStage = null,
                    lastApplyResult = null,
                    lastBuildOutcome = outcome,
                    statusBanner = "Restored $restored file(s) from pre-apply snapshot."
                )
            }
            recomputePreview()
        }
    }

    fun runValidationAndZip() {
        val projectId = _uiState.value.selectedProjectId ?: return
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusBanner = null) }
            val outcome = engine.validateAndExport(projectId) { stage ->
                _uiState.update { it.copy(activeBuildStage = stage) }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeBuildStage = null,
                    lastBuildOutcome = outcome,
                    statusBanner = when {
                        outcome == null -> "Project not found."
                        outcome.success -> "Validation passed & source ZIP ready (${outcome.totalDurationMs} ms). Not an APK."
                        else -> "Validation found ${outcome.stages.sumOf { s -> s.errorCount }} error(s)."
                    }
                )
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, initialProjectId: Long?): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PasteBuildViewModel(container, initialProjectId) as T
                }
            }
    }
}

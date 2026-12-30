package com.vibe.app.feature.pastebuild

import com.vibe.app.data.model.BuildOutcome
import com.vibe.app.data.model.BuildStage
import com.vibe.app.data.repository.ProjectRepository
import com.vibe.app.feature.build.BuildPipeline
import com.vibe.app.feature.project.ProjectWorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Coordinates conflict detection, transactional multi-file apply with pre-apply snapshot
 * and automatic full rollback on error, plus undo and validation/ZIP export.
 *
 * Reuses [ProjectWorkspaceManager], [ProjectRepository], and [BuildPipeline].
 * Never executes shell commands or pasted Gradle scripts.
 */
class PasteBuildEngine(
    private val workspace: ProjectWorkspaceManager? = null,
    private val projectRepository: ProjectRepository? = null,
    private val buildPipeline: BuildPipeline? = null,
    private val fileWriter: (File, String) -> Unit = { target, content ->
        target.parentFile?.mkdirs()
        target.writeText(content, StandardCharsets.UTF_8)
    }
) {

    suspend fun detectConflicts(projectId: Long, files: List<ParsedPasteFile>): List<FileConflict> =
        withContext(Dispatchers.IO) {
            val baseDir = workspace?.appDir(projectId) ?: return@withContext emptyList()
            detectConflictsInDir(baseDir, files)
        }

    fun detectConflictsInDir(baseDir: File, files: List<ParsedPasteFile>): List<FileConflict> {
        val conflicts = mutableListOf<FileConflict>()
        for (item in files) {
            val target = SafePathValidator.validateAgainstWorkspace(baseDir, item.path).getOrNull() ?: continue
            if (target.exists() && target.isFile) {
                val existingContent = runCatching { target.readText(StandardCharsets.UTF_8) }.getOrNull()
                conflicts.add(
                    FileConflict(
                        path = item.path,
                        existingSizeBytes = target.length(),
                        incomingSizeBytes = item.sizeBytes,
                        contentIdentical = existingContent == item.content
                    )
                )
            }
        }
        return conflicts
    }

    suspend fun applyTransactionally(
        projectId: Long,
        files: List<ParsedPasteFile>,
        conflictPolicy: ConflictPolicy,
        label: String = "Paste & Build import"
    ): PasteApplyResult = withContext(Dispatchers.IO) {
        val ws = workspace ?: return@withContext PasteApplyResult(
            success = false,
            snapshotId = null,
            snapshotKey = null,
            appliedPaths = emptyList(),
            skippedPaths = emptyList(),
            overwrittenPaths = emptyList(),
            rolledBack = false,
            errorMessage = "Workspace manager is unavailable."
        )
        val baseDir = ws.appDir(projectId)
        baseDir.mkdirs()

        // Re-validate everything against the live workspace before creating a snapshot or writing.
        val resolvedTargets = mutableListOf<Pair<ParsedPasteFile, File>>()
        val seen = mutableSetOf<String>()
        var totalBytes = 0
        if (files.isEmpty()) {
            return@withContext PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "No files to apply.")
        }
        if (files.size > PasteBuildLimits.MAX_FILES) {
            return@withContext PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "File count exceeds limit (${PasteBuildLimits.MAX_FILES}).")
        }
        for (item in files) {
            val target = SafePathValidator.validateAgainstWorkspace(baseDir, item.path).getOrElse { ex ->
                return@withContext PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, ex.message)
            }
            if (!seen.add(item.path.lowercase())) {
                return@withContext PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "Duplicate path: ${item.path}")
            }
            if (item.sizeBytes > PasteBuildLimits.MAX_FILE_BYTES) {
                return@withContext PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "File too large: ${item.path}")
            }
            totalBytes += item.sizeBytes
            if (totalBytes > PasteBuildLimits.MAX_TOTAL_BYTES) {
                return@withContext PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "Total payload exceeds 1 MB limit.")
            }
            resolvedTargets.add(item to target)
        }

        // Capture real pre-apply snapshot using ProjectWorkspaceManager & ProjectRepository.
        val (snapKey, fileCount) = ws.createSnapshot(projectId)
        val snapId = projectRepository?.recordSnapshot(
            projectId = projectId,
            label = label.take(64),
            summary = "Pre-apply checkpoint before importing ${files.size} pasted file(s)",
            storageKey = snapKey,
            fileCount = fileCount
        )

        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val overwritten = mutableListOf<String>()

        return@withContext try {
            for ((item, target) in resolvedTargets) {
                val existed = target.exists()
                if (existed && conflictPolicy == ConflictPolicy.SKIP) {
                    skipped.add(item.path)
                    continue
                }
                // Write strictly as inert UTF-8 text; never invoke shell/process execution.
                fileWriter(target, item.content)
                applied.add(item.path)
                if (existed) overwritten.add(item.path)
            }
            PasteApplyResult(
                success = true,
                snapshotId = snapId,
                snapshotKey = snapKey,
                appliedPaths = applied,
                skippedPaths = skipped,
                overwrittenPaths = overwritten,
                rolledBack = false
            )
        } catch (e: Exception) {
            // Full rollback using the pre-apply snapshot so partial writes never remain.
            runCatching { ws.restoreSnapshot(projectId, snapKey) }
            PasteApplyResult(
                success = false,
                snapshotId = snapId,
                snapshotKey = snapKey,
                appliedPaths = emptyList(),
                skippedPaths = emptyList(),
                overwrittenPaths = emptyList(),
                rolledBack = true,
                errorMessage = "Apply failed and workspace was rolled back: ${e.message ?: "I/O error"}"
            )
        }
    }

    /**
     * Pure directory-backed transactional apply helper used directly by JVM unit tests
     * and sharing identical validation, snapshot backup, and rollback semantics.
     */
    fun applyTransactionallyToDir(
        baseDir: File,
        snapshotRootDir: File,
        files: List<ParsedPasteFile>,
        conflictPolicy: ConflictPolicy,
        writer: (File, String) -> Unit = fileWriter
    ): PasteApplyResult {
        baseDir.mkdirs()
        val resolvedTargets = mutableListOf<Pair<ParsedPasteFile, File>>()
        val seen = mutableSetOf<String>()
        var totalBytes = 0
        if (files.isEmpty()) {
            return PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "No files to apply.")
        }
        if (files.size > PasteBuildLimits.MAX_FILES) {
            return PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "File count exceeds limit (${PasteBuildLimits.MAX_FILES}).")
        }
        for (item in files) {
            val target = SafePathValidator.validateAgainstWorkspace(baseDir, item.path).getOrElse { ex ->
                return PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, ex.message)
            }
            if (!seen.add(item.path.lowercase())) {
                return PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "Duplicate path: ${item.path}")
            }
            if (item.sizeBytes > PasteBuildLimits.MAX_FILE_BYTES) {
                return PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "File too large: ${item.path}")
            }
            totalBytes += item.sizeBytes
            if (totalBytes > PasteBuildLimits.MAX_TOTAL_BYTES) {
                return PasteApplyResult(false, null, null, emptyList(), emptyList(), emptyList(), false, "Total payload exceeds 1 MB limit.")
            }
            resolvedTargets.add(item to target)
        }

        val snapKey = UUID.randomUUID().toString().take(8)
        val snapDir = File(snapshotRootDir, snapKey)
        copyDir(baseDir, snapDir)

        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val overwritten = mutableListOf<String>()

        return try {
            for ((item, target) in resolvedTargets) {
                val existed = target.exists()
                if (existed && conflictPolicy == ConflictPolicy.SKIP) {
                    skipped.add(item.path)
                    continue
                }
                writer(target, item.content)
                applied.add(item.path)
                if (existed) overwritten.add(item.path)
            }
            PasteApplyResult(
                success = true,
                snapshotId = null,
                snapshotKey = snapKey,
                appliedPaths = applied,
                skippedPaths = skipped,
                overwrittenPaths = overwritten,
                rolledBack = false
            )
        } catch (e: Exception) {
            restoreDir(snapDir, baseDir)
            PasteApplyResult(
                success = false,
                snapshotId = null,
                snapshotKey = snapKey,
                appliedPaths = emptyList(),
                skippedPaths = emptyList(),
                overwrittenPaths = emptyList(),
                rolledBack = true,
                errorMessage = "Apply failed and workspace was rolled back: ${e.message ?: "I/O error"}"
            )
        }
    }

    fun undoInDir(baseDir: File, snapshotRootDir: File, snapshotKey: String): Int {
        val snapDir = File(snapshotRootDir, snapshotKey)
        if (!snapDir.exists()) return 0
        return restoreDir(snapDir, baseDir)
    }

    suspend fun undoApply(projectId: Long, snapshotKey: String): Int {
        val ws = workspace ?: return 0
        return ws.restoreSnapshot(projectId, snapshotKey)
    }

    suspend fun validateAndExport(
        projectId: Long,
        onStageStarted: (BuildStage) -> Unit = {}
    ): BuildOutcome? {
        val repo = projectRepository ?: return null
        val pipeline = buildPipeline ?: return null
        val project = repo.getProject(projectId) ?: return null
        val outcome = pipeline.runBuild(
            projectId = projectId,
            projectName = project.name,
            packageName = project.packageName,
            targetSdk = project.targetSdk,
            minSdk = project.minSdk,
            onStageStarted = onStageStarted
        )
        repo.recordBuildOutcome(outcome)
        return outcome
    }

    private fun copyDir(source: File, dest: File) {
        dest.mkdirs()
        if (!source.exists()) return
        source.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(source).path
            val target = File(dest, rel)
            target.parentFile?.mkdirs()
            file.copyTo(target, overwrite = true)
        }
    }

    private fun restoreDir(snapDir: File, targetRoot: File): Int {
        targetRoot.deleteRecursively()
        targetRoot.mkdirs()
        var count = 0
        if (!snapDir.exists()) return 0
        snapDir.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(snapDir).path
            val target = File(targetRoot, rel)
            target.parentFile?.mkdirs()
            file.copyTo(target, overwrite = true)
            count++
        }
        return count
    }
}

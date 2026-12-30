package com.vibe.app.feature.project

import android.content.Context
import com.vibe.app.data.model.WorkspaceFileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.UUID

class ProjectWorkspaceManager(private val context: Context) {

    fun projectRoot(projectId: Long): File =
        File(context.filesDir, "projects/$projectId")

    fun appDir(projectId: Long): File =
        File(projectRoot(projectId), "app")

    fun buildDir(projectId: Long): File =
        File(projectRoot(projectId), "build")

    private fun snapshotsDir(projectId: Long): File =
        File(projectRoot(projectId), "snapshots")

    private fun intentFile(projectId: Long): File =
        File(projectRoot(projectId), ".vibe/intent.md")

    fun resolveSafeFile(projectId: Long, relativePath: String): File {
        val base = appDir(projectId).canonicalFile
        val trimmed = relativePath.trim()
        require(trimmed.isNotEmpty()) { "Path must not be empty" }
        require(!trimmed.startsWith("/") && !trimmed.startsWith("\\")) { "Absolute paths are not allowed: $relativePath" }
        require(!trimmed.contains('\\')) { "Backslashes are not allowed in paths: $relativePath" }
        require(!trimmed.contains('\u0000')) { "Null bytes are not allowed in paths" }
        require(!Regex("^[A-Za-z]:").containsMatchIn(trimmed)) { "Drive-letter paths are not allowed: $relativePath" }
        val segments = trimmed.split('/')
        require(segments.none { it == ".." || it.isEmpty() || it == "." }) { "Invalid or traversal path segment in: $relativePath" }
        val rawTarget = File(base, trimmed)
        checkNoSymlinkAlongPath(base, rawTarget)
        val target = rawTarget.canonicalFile
        val boundary = base.path + File.separator
        require(target.path.startsWith(boundary)) { "Invalid path outside project workspace: $relativePath" }
        return target
    }

    private fun checkNoSymlinkAlongPath(base: File, target: File) {
        var cursor: File? = target
        val basePath = base.absolutePath
        while (cursor != null && cursor.absolutePath.startsWith(basePath)) {
            if (Files.isSymbolicLink(cursor.toPath())) {
                throw IllegalArgumentException("Symbolic links are not allowed: ${cursor.name}")
            }
            if (cursor.absolutePath == basePath) break
            cursor = cursor.parentFile
        }
    }

    suspend fun initializeWorkspace(
        projectId: Long,
        appName: String,
        packageName: String,
        description: String,
        templateId: String,
        accentHex: String
    ) = withContext(Dispatchers.IO) {
        val root = appDir(projectId)
        root.mkdirs()
        val files = ProjectTemplates.generateFiles(
            appName = appName,
            packageName = packageName,
            templateId = templateId,
            accentHex = accentHex
        )
        files.forEach { (relPath, content) ->
            val file = resolveSafeFile(projectId, relPath)
            file.parentFile?.mkdirs()
            file.writeText(content)
        }
        writeIntent(
            projectId,
            buildString {
                appendLine("# $appName")
                appendLine()
                appendLine("- **Package**: `$packageName`")
                appendLine("- **Template**: `$templateId`")
                appendLine()
                appendLine("## Goal")
                appendLine(description.ifBlank { "Native Java + XML Android application created in TAK1 AI Studio." })
            }
        )
    }

    suspend fun deleteProjectFiles(projectId: Long) = withContext(Dispatchers.IO) {
        projectRoot(projectId).deleteRecursively()
    }

    suspend fun listFiles(projectId: Long): List<WorkspaceFileEntry> = withContext(Dispatchers.IO) {
        val base = appDir(projectId)
        if (!base.exists()) return@withContext emptyList()
        base.walkTopDown()
            .filter { it.isFile }
            .map { file ->
                val rel = file.relativeTo(base).path.replace(File.separatorChar, '/')
                val category = when {
                    rel.endsWith("AndroidManifest.xml") -> "Manifest"
                    rel.endsWith(".java") -> "Java"
                    rel.contains("/layout/") -> "Layouts"
                    rel.contains("/values/") -> "Values"
                    rel.contains("/drawable/") -> "Drawables"
                    else -> "Other"
                }
                WorkspaceFileEntry(
                    relativePath = rel,
                    name = file.name,
                    sizeBytes = file.length(),
                    lastModifiedMs = file.lastModified(),
                    isXml = rel.endsWith(".xml"),
                    isJava = rel.endsWith(".java"),
                    category = category
                )
            }
            .sortedWith(compareBy({ it.category }, { it.relativePath }))
            .toList()
    }

    suspend fun readFile(projectId: Long, relativePath: String): String = withContext(Dispatchers.IO) {
        val file = resolveSafeFile(projectId, relativePath)
        require(file.exists() && file.isFile) { "File not found: $relativePath" }
        file.readText()
    }

    suspend fun writeFile(projectId: Long, relativePath: String, content: String): WorkspaceFileEntry =
        withContext(Dispatchers.IO) {
            val file = resolveSafeFile(projectId, relativePath)
            file.parentFile?.mkdirs()
            file.writeText(content)
            val base = appDir(projectId)
            val rel = file.relativeTo(base).path.replace(File.separatorChar, '/')
            WorkspaceFileEntry(
                relativePath = rel,
                name = file.name,
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
                isXml = rel.endsWith(".xml"),
                isJava = rel.endsWith(".java"),
                category = when {
                    rel.endsWith("AndroidManifest.xml") -> "Manifest"
                    rel.endsWith(".java") -> "Java"
                    rel.contains("/layout/") -> "Layouts"
                    rel.contains("/values/") -> "Values"
                    rel.contains("/drawable/") -> "Drawables"
                    else -> "Other"
                }
            )
        }

    suspend fun editFile(
        projectId: Long,
        relativePath: String,
        oldText: String,
        newText: String
    ): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafeFile(projectId, relativePath)
        if (!file.exists()) return@withContext false
        val current = file.readText()
        if (!current.contains(oldText)) return@withContext false
        file.writeText(current.replaceFirst(oldText, newText))
        true
    }

    suspend fun deleteFile(projectId: Long, relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = resolveSafeFile(projectId, relativePath)
        file.exists() && file.delete()
    }

    suspend fun grepFiles(projectId: Long, query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val base = appDir(projectId)
        if (!base.exists()) return@withContext emptyList()
        val results = mutableListOf<String>()
        base.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(base).path.replace(File.separatorChar, '/')
            file.readLines().forEachIndexed { idx, line ->
                if (line.contains(query, ignoreCase = true) && results.size < 60) {
                    results.add("$rel:${idx + 1}: ${line.trim()}")
                }
            }
        }
        results
    }

    suspend fun buildOutline(projectId: Long): String = withContext(Dispatchers.IO) {
        val files = listFiles(projectId)
        if (files.isEmpty()) return@withContext "(empty workspace)"
        buildString {
            files.groupBy { it.category }.forEach { (category, entries) ->
                appendLine("[$category]")
                entries.forEach { appendLine("  - ${it.relativePath} (${it.sizeBytes}B)") }
            }
        }.trim()
    }

    suspend fun readIntent(projectId: Long): String = withContext(Dispatchers.IO) {
        val file = intentFile(projectId)
        if (file.exists()) file.readText() else ""
    }

    suspend fun writeIntent(projectId: Long, content: String) = withContext(Dispatchers.IO) {
        val file = intentFile(projectId)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    suspend fun updateLauncherIconColor(projectId: Long, colorHex: String) = withContext(Dispatchers.IO) {
        val bgFile = resolveSafeFile(projectId, "src/main/res/drawable/ic_launcher_background.xml")
        bgFile.parentFile?.mkdirs()
        bgFile.writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <shape xmlns:android="http://schemas.android.com/apk/res/android"
                android:shape="rectangle">
                <solid android:color="$colorHex" />
            </shape>
            """.trimIndent()
        )
    }

    suspend fun createSnapshot(projectId: Long): Pair<String, Int> = withContext(Dispatchers.IO) {
        val key = UUID.randomUUID().toString().take(8)
        val source = appDir(projectId)
        val dest = File(snapshotsDir(projectId), key)
        dest.mkdirs()
        var count = 0
        if (source.exists()) {
            source.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(source).path
                val target = File(dest, rel)
                target.parentFile?.mkdirs()
                file.copyTo(target, overwrite = true)
                count++
            }
        }
        key to count
    }

    suspend fun restoreSnapshot(projectId: Long, storageKey: String): Int = withContext(Dispatchers.IO) {
        val source = File(snapshotsDir(projectId), storageKey)
        if (!source.exists()) return@withContext 0
        val targetRoot = appDir(projectId)
        targetRoot.deleteRecursively()
        targetRoot.mkdirs()
        var count = 0
        source.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(source).path
            val target = File(targetRoot, rel)
            target.parentFile?.mkdirs()
            file.copyTo(target, overwrite = true)
            count++
        }
        count
    }

    suspend fun deleteSnapshot(projectId: Long, storageKey: String) = withContext(Dispatchers.IO) {
        File(snapshotsDir(projectId), storageKey).deleteRecursively()
    }
}

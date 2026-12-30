package com.vibe.app.feature.pastebuild

import java.io.File
import java.nio.file.Files

object SafePathValidator {

    private val drivePrefixRegex = Regex("^[A-Za-z]:")
    private val controlCharRegex = Regex("[\\u0000-\\u001F\\u007F]")

    /**
     * Validates a pasted relative path string purely lexically.
     * Returns a normalized relative path on success, or a [PasteValidationIssue] on failure.
     */
    fun validateRelativePath(rawPath: String): Result<String> {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IssueException(PasteValidationIssue(null, "Empty file path is not allowed.", ValidationIssueCode.EMPTY_PATH)))
        }
        if (controlCharRegex.containsMatchIn(trimmed)) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Path contains invalid control characters.", ValidationIssueCode.CONTROL_CHAR)))
        }
        if (trimmed.startsWith("/") || trimmed.startsWith("\\")) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Absolute path rejected: $trimmed", ValidationIssueCode.ABSOLUTE_PATH)))
        }
        if (drivePrefixRegex.containsMatchIn(trimmed)) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Drive-letter path rejected: $trimmed", ValidationIssueCode.DRIVE_PREFIX)))
        }
        if (trimmed.contains('\\')) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Backslash separator rejected: $trimmed", ValidationIssueCode.BACKSLASH_PATH)))
        }
        val segments = trimmed.split('/')
        if (segments.any { it == ".." }) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Path traversal ('..') rejected: $trimmed", ValidationIssueCode.PATH_TRAVERSAL)))
        }
        val normalizedSegments = segments.filter { it.isNotEmpty() && it != "." }
        if (normalizedSegments.isEmpty()) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Normalized path is empty: $trimmed", ValidationIssueCode.EMPTY_PATH)))
        }
        val normalized = normalizedSegments.joinToString("/")
        if (normalized.startsWith("/") || normalized.split('/').any { it == ".." }) {
            return Result.failure(IssueException(PasteValidationIssue(trimmed, "Unsafe normalized path rejected: $trimmed", ValidationIssueCode.PATH_TRAVERSAL)))
        }
        return Result.success(normalized)
    }

    /**
     * Checks that resolving [relativePath] inside [workspaceBaseDir] stays strictly within the base
     * directory boundary and encounters no symbolic links at any existing path component.
     */
    fun validateAgainstWorkspace(workspaceBaseDir: File, relativePath: String): Result<File> {
        val lexical = validateRelativePath(relativePath)
        val safeRelative = lexical.getOrElse { return Result.failure(it) }
        return try {
            val baseCanonical = workspaceBaseDir.canonicalFile
            val rawTarget = File(baseCanonical, safeRelative)

            // Reject symbolic links on the target or any parent inside/at the workspace root.
            var cursor: File? = rawTarget
            val basePath = baseCanonical.absolutePath
            while (cursor != null) {
                if (Files.isSymbolicLink(cursor.toPath())) {
                    return Result.failure(
                        IssueException(
                            PasteValidationIssue(
                                safeRelative,
                                "Symbolic link rejected in path: ${cursor.name}",
                                ValidationIssueCode.SYMLINK_DETECTED
                            )
                        )
                    )
                }
                if (cursor.absolutePath == basePath) break
                if (!cursor.absolutePath.startsWith(basePath + File.separator)) break
                cursor = cursor.parentFile
            }

            val canonicalTarget = rawTarget.canonicalFile
            val boundary = baseCanonical.path + File.separator
            if (!canonicalTarget.path.startsWith(boundary)) {
                return Result.failure(
                    IssueException(
                        PasteValidationIssue(
                            safeRelative,
                            "Resolved path escapes workspace directory: $safeRelative",
                            ValidationIssueCode.PATH_TRAVERSAL
                        )
                    )
                )
            }
            Result.success(canonicalTarget)
        } catch (e: Exception) {
            Result.failure(
                IssueException(
                    PasteValidationIssue(
                        safeRelative,
                        "Failed to validate path safety: ${e.message}",
                        ValidationIssueCode.PATH_TRAVERSAL
                    )
                )
            )
        }
    }

    class IssueException(val issue: PasteValidationIssue) : IllegalArgumentException(issue.message)
}

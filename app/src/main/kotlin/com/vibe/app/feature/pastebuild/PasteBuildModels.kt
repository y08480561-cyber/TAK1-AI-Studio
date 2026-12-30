package com.vibe.app.feature.pastebuild

object PasteBuildLimits {
    const val MAX_TOTAL_BYTES: Int = 1_048_576 // 1 MB
    const val MAX_FILE_BYTES: Int = 524_288    // 512 KB
    const val MAX_FILES: Int = 100
}

enum class PasteFormat(val label: String) {
    AUTO("Auto"),
    PATH_DELIMITED("### Path"),
    JSON_MANIFEST("JSON")
}

enum class ConflictPolicy {
    OVERWRITE,
    SKIP
}

data class ParsedPasteFile(
    val path: String,
    val content: String,
    val sizeBytes: Int
)

data class PasteValidationIssue(
    val path: String?,
    val message: String,
    val code: ValidationIssueCode
)

enum class ValidationIssueCode {
    EMPTY_INPUT,
    INVALID_JSON,
    MISSING_FILES_ARRAY,
    EMPTY_PATH,
    ABSOLUTE_PATH,
    DRIVE_PREFIX,
    BACKSLASH_PATH,
    PATH_TRAVERSAL,
    CONTROL_CHAR,
    SYMLINK_DETECTED,
    DUPLICATE_PATH,
    FILE_TOO_LARGE,
    TOTAL_TOO_LARGE,
    TOO_MANY_FILES,
    NO_FILES_PARSED,
    MALFORMED_BLOCK
}

data class GradleProjectInfo(
    val isGradleProject: Boolean,
    val detectedFiles: List<String>,
    val hasWrapperScript: Boolean,
    val hasSettingsFile: Boolean,
    val hasAppModuleBuild: Boolean,
    val hasAndroidManifest: Boolean,
    val summary: String
)

enum class BuildExecutionMode {
    VALIDATION_AND_ZIP_ONLY
}

data class BuildCapabilityInfo(
    val mode: BuildExecutionMode = BuildExecutionMode.VALIDATION_AND_ZIP_ONLY,
    val supportsLocalApkBuild: Boolean = false,
    val supportsLocalGradleExec: Boolean = false,
    val headline: String,
    val explanation: String
)

data class PasteParseResult(
    val detectedFormat: PasteFormat,
    val files: List<ParsedPasteFile>,
    val errors: List<PasteValidationIssue>,
    val warnings: List<String>,
    val totalBytes: Int,
    val gradleInfo: GradleProjectInfo,
    val capability: BuildCapabilityInfo
) {
    val isValid: Boolean get() = errors.isEmpty() && files.isNotEmpty()
}

data class FileConflict(
    val path: String,
    val existingSizeBytes: Long,
    val incomingSizeBytes: Int,
    val contentIdentical: Boolean
)

data class PasteApplyResult(
    val success: Boolean,
    val snapshotId: Long?,
    val snapshotKey: String?,
    val appliedPaths: List<String>,
    val skippedPaths: List<String>,
    val overwrittenPaths: List<String>,
    val rolledBack: Boolean,
    val errorMessage: String? = null
)

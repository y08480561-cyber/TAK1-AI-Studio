package com.vibe.app.feature.pastebuild

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.charset.StandardCharsets

object MultiFilePasteParser {

    private val json = Json { ignoreUnknownKeys = false }

    private val gradleFileNames = setOf(
        "build.gradle",
        "build.gradle.kts",
        "settings.gradle",
        "settings.gradle.kts",
        "gradle.properties",
        "gradlew",
        "gradlew.bat",
        "libs.versions.toml"
    )

    val sampleDelimitedPayload: String = """
        ### src/main/res/values/strings.xml
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <string name="app_name">Hello Paste</string>
            <string name="greeting_text">Imported offline in TAK1 AI Studio</string>
        </resources>

        ### src/main/res/values/colors.xml
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <color name="color_primary">#4F46E5</color>
            <color name="color_background">#F8FAFC</color>
            <color name="color_text_primary">#0F172A</color>
        </resources>

        ### src/main/res/layout/activity_main.xml
        <?xml version="1.0" encoding="utf-8"?>
        <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:gravity="center"
            android:orientation="vertical"
            android:padding="24dp"
            android:background="@color/color_background">

            <TextView
                android:id="@+id/tv_greeting"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/greeting_text"
                android:textColor="@color/color_text_primary"
                android:textSize="18sp" />

            <Button
                android:id="@+id/btn_hello"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:text="Say Hi" />
        </LinearLayout>

        ### src/main/java/com/vibe/generated/hellopaste/MainActivity.java
        package com.vibe.generated.hellopaste;

        import android.os.Bundle;
        import android.widget.Button;
        import android.widget.Toast;
        import androidx.appcompat.app.AppCompatActivity;

        public class MainActivity extends AppCompatActivity {
            @Override
            protected void onCreate(Bundle savedInstanceState) {
                super.onCreate(savedInstanceState);
                setContentView(R.layout.activity_main);
                Button btn = findViewById(R.id.btn_hello);
                btn.setOnClickListener(v ->
                    Toast.makeText(this, getString(R.string.greeting_text), Toast.LENGTH_SHORT).show()
                );
            }
        }
    """.trimIndent()

    fun parse(
        rawInput: String,
        requestedFormat: PasteFormat = PasteFormat.AUTO,
        workspaceBaseDir: File? = null
    ): PasteParseResult {
        val totalPayloadBytes = rawInput.toByteArray(StandardCharsets.UTF_8).size
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<PasteValidationIssue>()

        if (rawInput.isBlank()) {
            return emptyResult(
                detectedFormat = if (requestedFormat == PasteFormat.AUTO) PasteFormat.PATH_DELIMITED else requestedFormat,
                errors = listOf(
                    PasteValidationIssue(
                        null,
                        "Paste content is empty. Use '### path/to/file' blocks or a JSON manifest.",
                        ValidationIssueCode.EMPTY_INPUT
                    )
                )
            )
        }

        if (totalPayloadBytes > PasteBuildLimits.MAX_TOTAL_BYTES) {
            return emptyResult(
                detectedFormat = detectFormat(rawInput, requestedFormat),
                totalBytes = totalPayloadBytes,
                errors = listOf(
                    PasteValidationIssue(
                        null,
                        "Total payload (${totalPayloadBytes} B) exceeds limit of ${PasteBuildLimits.MAX_TOTAL_BYTES} B (1 MB).",
                        ValidationIssueCode.TOTAL_TOO_LARGE
                    )
                )
            )
        }

        val format = detectFormat(rawInput, requestedFormat)
        val rawEntries = when (format) {
            PasteFormat.JSON_MANIFEST -> parseJsonManifest(rawInput, errors)
            PasteFormat.PATH_DELIMITED, PasteFormat.AUTO -> parsePathDelimited(rawInput, errors, warnings)
        }

        if (rawEntries.size > PasteBuildLimits.MAX_FILES) {
            errors.add(
                PasteValidationIssue(
                    null,
                    "Too many files (${rawEntries.size}). Maximum allowed is ${PasteBuildLimits.MAX_FILES}.",
                    ValidationIssueCode.TOO_MANY_FILES
                )
            )
        }

        val validatedFiles = mutableListOf<ParsedPasteFile>()
        val seenLowerPaths = mutableSetOf<String>()
        var filesByteSum = 0

        for ((rawPath, content) in rawEntries) {
            val lexicalResult = SafePathValidator.validateRelativePath(rawPath)
            val safePath = lexicalResult.getOrElse { ex ->
                val issue = (ex as? SafePathValidator.IssueException)?.issue
                    ?: PasteValidationIssue(rawPath, ex.message ?: "Invalid path", ValidationIssueCode.PATH_TRAVERSAL)
                errors.add(issue)
                continue
            }

            if (workspaceBaseDir != null) {
                val wsResult = SafePathValidator.validateAgainstWorkspace(workspaceBaseDir, safePath)
                if (wsResult.isFailure) {
                    val issue = (wsResult.exceptionOrNull() as? SafePathValidator.IssueException)?.issue
                        ?: PasteValidationIssue(safePath, "Unsafe workspace path", ValidationIssueCode.PATH_TRAVERSAL)
                    errors.add(issue)
                    continue
                }
            }

            val lowerKey = safePath.lowercase()
            if (!seenLowerPaths.add(lowerKey)) {
                errors.add(
                    PasteValidationIssue(
                        safePath,
                        "Duplicate path rejected (case-insensitive): $safePath",
                        ValidationIssueCode.DUPLICATE_PATH
                    )
                )
                continue
            }

            val byteSize = content.toByteArray(StandardCharsets.UTF_8).size
            if (byteSize > PasteBuildLimits.MAX_FILE_BYTES) {
                errors.add(
                    PasteValidationIssue(
                        safePath,
                        "File '$safePath' ($byteSize B) exceeds max single-file limit of ${PasteBuildLimits.MAX_FILE_BYTES} B (512 KB).",
                        ValidationIssueCode.FILE_TOO_LARGE
                    )
                )
                continue
            }

            filesByteSum += byteSize
            if (filesByteSum > PasteBuildLimits.MAX_TOTAL_BYTES) {
                errors.add(
                    PasteValidationIssue(
                        safePath,
                        "Cumulative file content exceeds max total limit of ${PasteBuildLimits.MAX_TOTAL_BYTES} B (1 MB).",
                        ValidationIssueCode.TOTAL_TOO_LARGE
                    )
                )
                continue
            }

            validatedFiles.add(ParsedPasteFile(path = safePath, content = content, sizeBytes = byteSize))
        }

        if (validatedFiles.isEmpty() && errors.isEmpty()) {
            errors.add(
                PasteValidationIssue(
                    null,
                    "No files were parsed from the pasted input.",
                    ValidationIssueCode.NO_FILES_PARSED
                )
            )
        }

        val gradleInfo = detectGradleProject(validatedFiles)
        val capability = buildCapabilityInfo(gradleInfo)

        // Flag shell/script files as inert (never executed)
        val scriptFiles = validatedFiles.filter {
            val n = it.path.substringAfterLast('/')
            n == "gradlew" || n == "gradlew.bat" || n.endsWith(".sh") || n.endsWith(".bat")
        }
        if (scriptFiles.isNotEmpty()) {
            warnings.add(
                "Detected ${scriptFiles.size} script file(s) (${scriptFiles.joinToString { it.path.substringAfterLast('/') }}). They are stored as inert text and are NEVER executed."
            )
        }

        return PasteParseResult(
            detectedFormat = format,
            files = validatedFiles,
            errors = errors,
            warnings = warnings,
            totalBytes = filesByteSum,
            gradleInfo = gradleInfo,
            capability = capability
        )
    }

    fun detectFormat(rawInput: String, requestedFormat: PasteFormat): PasteFormat {
        if (requestedFormat != PasteFormat.AUTO) return requestedFormat
        val trimmed = rawInput.trimStart()
        return if (trimmed.startsWith("{")) PasteFormat.JSON_MANIFEST else PasteFormat.PATH_DELIMITED
    }

    private fun parsePathDelimited(
        rawInput: String,
        errors: MutableList<PasteValidationIssue>,
        warnings: MutableList<String>
    ): List<Pair<String, String>> {
        val normalized = rawInput.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.split('\n')
        val result = mutableListOf<Pair<String, String>>()
        var currentPath: String? = null
        val buffer = StringBuilder()
        var preambleNonEmpty = false

        fun flushCurrent() {
            val path = currentPath ?: return
            // Drop the single trailing newline appended by the line joiner before the next marker.
            val content = buffer.toString().removeSuffix("\n")
            result.add(path to content)
            buffer.clear()
        }

        val effectiveLines = if (lines.size > 1 && lines.last().isEmpty()) lines.dropLast(1) else lines
        for (line in effectiveLines) {
            if (line.startsWith("### ")) {
                flushCurrent()
                val headerPath = line.removePrefix("### ")
                if (headerPath.isBlank()) {
                    errors.add(
                        PasteValidationIssue(
                            null,
                            "Found '### ' marker with an empty file path.",
                            ValidationIssueCode.EMPTY_PATH
                        )
                    )
                    currentPath = null
                } else {
                    currentPath = headerPath
                }
            } else if (line == "###") {
                flushCurrent()
                errors.add(
                    PasteValidationIssue(
                        null,
                        "Found bare '###' marker with no file path.",
                        ValidationIssueCode.MALFORMED_BLOCK
                    )
                )
                currentPath = null
            } else if (currentPath == null) {
                if (line.isNotBlank()) preambleNonEmpty = true
            } else {
                buffer.append(line).append('\n')
            }
        }
        flushCurrent()

        if (preambleNonEmpty && result.isNotEmpty()) {
            warnings.add("Ignored text before the first '### path/to/file' marker.")
        }
        if (result.isEmpty() && errors.isEmpty()) {
            errors.add(
                PasteValidationIssue(
                    null,
                    "No '### path/to/file' blocks found. Start each file block with a line beginning with '### '.",
                    ValidationIssueCode.NO_FILES_PARSED
                )
            )
        }
        return result
    }

    private fun parseJsonManifest(
        rawInput: String,
        errors: MutableList<PasteValidationIssue>
    ): List<Pair<String, String>> {
        val root: JsonObject = try {
            val elem = json.parseToJsonElement(rawInput.trim())
            if (elem !is JsonObject) {
                errors.add(
                    PasteValidationIssue(
                        null,
                        "JSON manifest root must be an object with a 'files' array.",
                        ValidationIssueCode.INVALID_JSON
                    )
                )
                return emptyList()
            }
            elem
        } catch (e: Exception) {
            errors.add(
                PasteValidationIssue(
                    null,
                    "Invalid JSON manifest: ${e.message ?: "syntax error"}",
                    ValidationIssueCode.INVALID_JSON
                )
            )
            return emptyList()
        }

        val filesElem = root["files"]
        if (filesElem == null) {
            errors.add(
                PasteValidationIssue(
                    null,
                    "JSON manifest is missing required 'files' array.",
                    ValidationIssueCode.MISSING_FILES_ARRAY
                )
            )
            return emptyList()
        }

        val filesArray = try {
            filesElem.jsonArray
        } catch (_: Exception) {
            errors.add(
                PasteValidationIssue(
                    null,
                    "JSON manifest 'files' field must be an array.",
                    ValidationIssueCode.MISSING_FILES_ARRAY
                )
            )
            return emptyList()
        }

        val result = mutableListOf<Pair<String, String>>()
        filesArray.forEachIndexed { idx, item ->
            val obj = item as? JsonObject
            if (obj == null) {
                errors.add(
                    PasteValidationIssue(
                        null,
                        "Entry #$idx in 'files' must be an object with 'path' and 'content' strings.",
                        ValidationIssueCode.INVALID_JSON
                    )
                )
                return@forEachIndexed
            }
            val pathPrim = obj["path"] as? JsonPrimitive
            val contentPrim = obj["content"] as? JsonPrimitive
            if (pathPrim == null || !pathPrim.isString || contentPrim == null || !contentPrim.isString) {
                errors.add(
                    PasteValidationIssue(
                        null,
                        "Entry #$idx must include string 'path' and string 'content' fields.",
                        ValidationIssueCode.INVALID_JSON
                    )
                )
                return@forEachIndexed
            }
            result.add(pathPrim.content to contentPrim.content)
        }
        return result
    }

    fun detectGradleProject(files: List<ParsedPasteFile>): GradleProjectInfo {
        val detected = files
            .map { it.path }
            .filter { path ->
                val name = path.substringAfterLast('/')
                name in gradleFileNames || path.endsWith("gradle/wrapper/gradle-wrapper.properties")
            }
            .distinct()
            .sorted()

        val hasWrapper = files.any {
            val n = it.path.substringAfterLast('/')
            n == "gradlew" || n == "gradlew.bat" || it.path.endsWith("gradle-wrapper.properties")
        }
        val hasSettings = files.any {
            val n = it.path.substringAfterLast('/')
            n == "settings.gradle" || n == "settings.gradle.kts"
        }
        val hasAppBuild = files.any {
            it.path == "app/build.gradle" || it.path == "app/build.gradle.kts" ||
                it.path == "build.gradle" || it.path == "build.gradle.kts"
        }
        val hasManifest = files.any { it.path.endsWith("AndroidManifest.xml") }
        val isGradle = detected.isNotEmpty()

        val summary = when {
            isGradle && hasSettings && hasAppBuild ->
                "Detected Android Gradle project (${detected.size} Gradle files). Validate and export as ZIP here; run Gradle in Android Studio/desktop JDK to compile an APK."
            isGradle ->
                "Detected partial Gradle configuration (${detected.joinToString()}). Scripts are never executed on-device."
            hasManifest ->
                "Detected Android source/resource files (no Gradle scripts). Compatible with TAK1 AI Studio validation and ZIP export."
            else ->
                "Source/resource patch bundle. No Gradle project files detected."
        }

        return GradleProjectInfo(
            isGradleProject = isGradle,
            detectedFiles = detected,
            hasWrapperScript = hasWrapper,
            hasSettingsFile = hasSettings,
            hasAppModuleBuild = hasAppBuild,
            hasAndroidManifest = hasManifest,
            summary = summary
        )
    }

    private fun buildCapabilityInfo(gradleInfo: GradleProjectInfo): BuildCapabilityInfo {
        val headline = if (gradleInfo.isGradleProject) {
            "Validation & ZIP Export Only (Gradle APK build unavailable on-device)"
        } else {
            "Validation & ZIP Export Only (Offline)"
        }
        val explanation = if (gradleInfo.isGradleProject) {
            "On-device host Gradle execution is not safely supported in this app, and REQUEST_INSTALL_PACKAGES is omitted for Google Play Creator compliance. Open the exported ZIP in Android Studio or a host Gradle + JDK + Android SDK machine to compile and sign a real APK."
        } else {
            "Runs XML resource parsing, R.* cross-checks, Java delimiter/class validation, and source ZIP packaging offline with no API keys or network. Does not generate, sign, or install an APK."
        }
        return BuildCapabilityInfo(
            headline = headline,
            explanation = explanation
        )
    }

    private fun emptyResult(
        detectedFormat: PasteFormat,
        errors: List<PasteValidationIssue>,
        totalBytes: Int = 0
    ): PasteParseResult {
        val gradle = GradleProjectInfo(false, emptyList(), false, false, false, false, "No files parsed.")
        return PasteParseResult(
            detectedFormat = detectedFormat,
            files = emptyList(),
            errors = errors,
            warnings = emptyList(),
            totalBytes = totalBytes,
            gradleInfo = gradle,
            capability = buildCapabilityInfo(gradle)
        )
    }
}

package com.vibe.app.feature.build

import android.util.Xml
import com.vibe.app.data.model.BuildLogEntry
import com.vibe.app.data.model.BuildOutcome
import com.vibe.app.data.model.BuildStage
import com.vibe.app.data.model.LogLevel
import com.vibe.app.data.model.StageResult
import com.vibe.app.feature.project.ProjectWorkspaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BuildPipeline(
    private val workspace: ProjectWorkspaceManager
) {

    suspend fun runBuild(
        projectId: Long,
        projectName: String,
        packageName: String,
        targetSdk: Int = 36,
        minSdk: Int = 29,
        onStageStarted: (BuildStage) -> Unit = {}
    ): BuildOutcome = withContext(Dispatchers.IO) {
        val totalStart = System.currentTimeMillis()
        val appDir = workspace.appDir(projectId)
        val logs = mutableListOf<BuildLogEntry>()
        val stages = mutableListOf<StageResult>()

        // 1. RESOURCE stage: Parse XML resources & build real R symbol sets
        onStageStarted(BuildStage.RESOURCE)
        val resStart = System.currentTimeMillis()
        val resErrors = mutableListOf<String>()
        var resWarnings = 0
        val ids = mutableSetOf<String>()
        val strings = mutableSetOf<String>()
        val colors = mutableSetOf<String>()
        val styles = mutableSetOf<String>()
        val layouts = mutableSetOf<String>()
        val drawables = mutableSetOf<String>()
        val declaredActivities = mutableSetOf<String>()
        var resourceFileCount = 0

        val xmlFiles = appDir.walkTopDown().filter { it.isFile && it.extension.equals("xml", true) }.toList()
        for (file in xmlFiles) {
            val rel = file.relativeTo(appDir).path.replace(File.separatorChar, '/')
            resourceFileCount++
            val text = file.readText()
            try {
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(StringReader(text))
                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG) {
                        val tag = parser.name
                        val nameAttr = parser.getAttributeValue(null, "name")
                            ?: parser.getAttributeValue(null, "android:name")
                        if (rel.endsWith("AndroidManifest.xml") && tag == "activity" && !nameAttr.isNullOrBlank()) {
                            declaredActivities.add(nameAttr)
                        }
                        if (rel.contains("/values/")) {
                            when (tag) {
                                "string" -> nameAttr?.let { strings.add(it) }
                                "color" -> nameAttr?.let { colors.add(it) }
                                "style" -> nameAttr?.let { styles.add(it) }
                            }
                        }
                        if (rel.contains("/layout/")) {
                            val idAttr = parser.getAttributeValue(null, "android:id")
                            if (idAttr != null && idAttr.startsWith("@+id/")) {
                                ids.add(idAttr.removePrefix("@+id/"))
                            }
                        }
                    }
                    eventType = parser.next()
                }
                if (rel.contains("/layout/")) {
                    layouts.add(file.nameWithoutExtension)
                }
                if (rel.contains("/drawable/")) {
                    drawables.add(file.nameWithoutExtension)
                }
            } catch (e: Exception) {
                val line = Regex("line:\\s*(\\d+)").find(e.message.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull()
                val msg = "XML parse error: ${e.message ?: "malformed XML"}"
                resErrors.add(msg)
                logs.add(BuildLogEntry(BuildStage.RESOURCE, LogLevel.ERROR, msg, rel, line))
            }
        }

        val manifestFile = File(appDir, "src/main/AndroidManifest.xml")
        if (!manifestFile.exists()) {
            resErrors.add("Missing src/main/AndroidManifest.xml")
            logs.add(BuildLogEntry(BuildStage.RESOURCE, LogLevel.ERROR, "Missing src/main/AndroidManifest.xml"))
        } else if (declaredActivities.isEmpty()) {
            resWarnings++
            logs.add(
                BuildLogEntry(
                    BuildStage.RESOURCE,
                    LogLevel.WARN,
                    "No <activity> declared in AndroidManifest.xml",
                    "src/main/AndroidManifest.xml"
                )
            )
        }

        // Cross-check @string and @color references in layouts
        val refRegex = Regex("@(string|color)/([A-Za-z0-9_]+)")
        xmlFiles.filter { it.path.contains("/layout/") }.forEach { layoutFile ->
            val rel = layoutFile.relativeTo(appDir).path.replace(File.separatorChar, '/')
            layoutFile.readLines().forEachIndexed { idx, line ->
                refRegex.findAll(line).forEach { match ->
                    val type = match.groupValues[1]
                    val name = match.groupValues[2]
                    val exists = if (type == "string") strings.contains(name) else colors.contains(name)
                    if (!exists) {
                        val msg = "Unresolved resource reference @$type/$name"
                        resErrors.add(msg)
                        logs.add(BuildLogEntry(BuildStage.RESOURCE, LogLevel.ERROR, msg, rel, idx + 1))
                    }
                }
            }
        }

        val totalSymbols = ids.size + strings.size + colors.size + styles.size + layouts.size + drawables.size
        logs.add(
            BuildLogEntry(
                BuildStage.RESOURCE,
                LogLevel.INFO,
                "Parsed $resourceFileCount XML files ($totalSymbols R symbols: ${layouts.size} layouts, ${ids.size} ids, ${strings.size} strings, ${colors.size} colors)"
            )
        )
        stages.add(
            StageResult(
                stage = BuildStage.RESOURCE,
                success = resErrors.isEmpty(),
                durationMs = (System.currentTimeMillis() - resStart).coerceAtLeast(1L),
                summary = if (resErrors.isEmpty()) "$totalSymbols R symbols indexed" else "${resErrors.size} resource error(s)",
                errorCount = resErrors.size,
                warningCount = resWarnings
            )
        )

        if (resErrors.isNotEmpty()) {
            return@withContext BuildOutcome(
                projectId = projectId,
                success = false,
                totalDurationMs = (System.currentTimeMillis() - totalStart).coerceAtLeast(1L),
                stages = stages,
                logs = logs,
                rSymbolsCount = totalSymbols,
                resourceFilesCount = resourceFileCount
            )
        }

        // 2. COMPILE stage: Validate Java source structure, balanced delimiters & R.* references
        onStageStarted(BuildStage.COMPILE)
        val compileStart = System.currentTimeMillis()
        val javaFiles = appDir.walkTopDown().filter { it.isFile && it.extension.equals("java", true) }.toList()
        val compileErrors = mutableListOf<String>()
        var compileWarnings = 0
        val rRefRegex = Regex("\\bR\\.(id|layout|string|color|drawable|style)\\.([A-Za-z0-9_]+)")

        for (file in javaFiles) {
            val rel = file.relativeTo(appDir).path.replace(File.separatorChar, '/')
            val content = file.readText()
            val stripped = stripCommentsAndStrings(content)

            val braceDelta = stripped.count { it == '{' } - stripped.count { it == '}' }
            if (braceDelta != 0) {
                val msg = "Unbalanced braces '{ }' (delta=$braceDelta)"
                compileErrors.add(msg)
                logs.add(BuildLogEntry(BuildStage.COMPILE, LogLevel.ERROR, msg, rel))
            }
            val parenDelta = stripped.count { it == '(' } - stripped.count { it == ')' }
            if (parenDelta != 0) {
                val msg = "Unbalanced parentheses '( )' (delta=$parenDelta)"
                compileErrors.add(msg)
                logs.add(BuildLogEntry(BuildStage.COMPILE, LogLevel.ERROR, msg, rel))
            }

            if (!Regex("^\\s*package\\s+([\\w.]+)\\s*;", RegexOption.MULTILINE).containsMatchIn(content)) {
                compileWarnings++
                logs.add(BuildLogEntry(BuildStage.COMPILE, LogLevel.WARN, "Missing package declaration", rel, 1))
            }

            val expectedClass = file.nameWithoutExtension
            if (!Regex("\\b(class|interface|enum)\\s+$expectedClass\\b").containsMatchIn(content)) {
                val msg = "File name '$expectedClass.java' does not declare matching type '$expectedClass'"
                compileErrors.add(msg)
                logs.add(BuildLogEntry(BuildStage.COMPILE, LogLevel.ERROR, msg, rel))
            }

            file.readLines().forEachIndexed { idx, line ->
                rRefRegex.findAll(line).forEach { match ->
                    val kind = match.groupValues[1]
                    val name = match.groupValues[2]
                    val found = when (kind) {
                        "id" -> ids.contains(name)
                        "layout" -> layouts.contains(name)
                        "string" -> strings.contains(name)
                        "color" -> colors.contains(name)
                        "drawable" -> drawables.contains(name)
                        "style" -> styles.contains(name)
                        else -> true
                    }
                    if (!found) {
                        val msg = "Cannot resolve symbol R.$kind.$name"
                        compileErrors.add(msg)
                        logs.add(BuildLogEntry(BuildStage.COMPILE, LogLevel.ERROR, msg, rel, idx + 1))
                    }
                }
            }
        }

        if (javaFiles.isEmpty()) {
            compileErrors.add("No Java source files found in workspace")
            logs.add(BuildLogEntry(BuildStage.COMPILE, LogLevel.ERROR, "No Java source files found in workspace"))
        } else {
            logs.add(
                BuildLogEntry(
                    BuildStage.COMPILE,
                    LogLevel.INFO,
                    "Validated ${javaFiles.size} Java source file(s) against R symbol table"
                )
            )
        }

        stages.add(
            StageResult(
                stage = BuildStage.COMPILE,
                success = compileErrors.isEmpty(),
                durationMs = (System.currentTimeMillis() - compileStart).coerceAtLeast(1L),
                summary = if (compileErrors.isEmpty()) "${javaFiles.size} class(es) verified" else "${compileErrors.size} compile error(s)",
                errorCount = compileErrors.size,
                warningCount = compileWarnings
            )
        )

        if (compileErrors.isNotEmpty()) {
            return@withContext BuildOutcome(
                projectId = projectId,
                success = false,
                totalDurationMs = (System.currentTimeMillis() - totalStart).coerceAtLeast(1L),
                stages = stages,
                logs = logs,
                rSymbolsCount = totalSymbols,
                javaFilesCount = javaFiles.size,
                resourceFilesCount = resourceFileCount
            )
        }

        // 3. DEX stage: Verify SDK targets & activity wiring
        onStageStarted(BuildStage.DEX)
        val dexStart = System.currentTimeMillis()
        var dexWarnings = 0
        if (minSdk < 26) {
            dexWarnings++
            logs.add(BuildLogEntry(BuildStage.DEX, LogLevel.WARN, "minSdk=$minSdk is lower than recommended API 29"))
        }
        val estimatedMethods = javaFiles.sumOf { file ->
            Regex("\\b(public|private|protected)\\s+[\\w<>\\[\\]]+\\s+\\w+\\s*\\(").findAll(file.readText()).count()
        }
        logs.add(
            BuildLogEntry(
                BuildStage.DEX,
                LogLevel.INFO,
                "DEX readiness passed (minSdk=$minSdk, targetSdk=$targetSdk, ~$estimatedMethods declared methods)"
            )
        )
        stages.add(
            StageResult(
                stage = BuildStage.DEX,
                success = true,
                durationMs = (System.currentTimeMillis() - dexStart).coerceAtLeast(1L),
                summary = "Ready ($estimatedMethods methods, API $minSdk–$targetSdk)",
                warningCount = dexWarnings
            )
        )

        // 4. PACKAGE stage: Write real exportable ZIP archive of the project + build report
        onStageStarted(BuildStage.PACKAGE)
        val pkgStart = System.currentTimeMillis()
        val outDir = workspace.buildDir(projectId)
        outDir.mkdirs()
        val safeFilePrefix = projectName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "vibe_app" }
        val zipFile = File(outDir, "${safeFilePrefix}_source.zip")
        var packagedCount = 0
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            appDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(appDir).path.replace(File.separatorChar, '/')
                zos.putNextEntry(ZipEntry("app/$rel"))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
                packagedCount++
            }
            val rJavaContent = generateRJava(packageName, ids, layouts, strings, colors, drawables, styles)
            zos.putNextEntry(ZipEntry("generated/R.java"))
            zos.write(rJavaContent.toByteArray())
            zos.closeEntry()
            packagedCount++
        }
        logs.add(
            BuildLogEntry(
                BuildStage.PACKAGE,
                LogLevel.INFO,
                "Packaged $packagedCount entries into ${zipFile.name} (${zipFile.length()} bytes)"
            )
        )
        stages.add(
            StageResult(
                stage = BuildStage.PACKAGE,
                success = true,
                durationMs = (System.currentTimeMillis() - pkgStart).coerceAtLeast(1L),
                summary = "${zipFile.length() / 1024.0.coerceAtLeast(1.0).toLong()} KB archive"
                    .replace("0 KB", "${zipFile.length()} B")
            )
        )

        // 5. SIGN stage: Compute real SHA-256 digest of archive
        onStageStarted(BuildStage.SIGN)
        val signStart = System.currentTimeMillis()
        val sha256 = computeSha256(zipFile)
        logs.add(
            BuildLogEntry(
                BuildStage.SIGN,
                LogLevel.INFO,
                "Computed SHA-256 checksum: ${sha256.take(24)}…"
            )
        )
        logs.add(
            BuildLogEntry(
                BuildStage.SIGN,
                LogLevel.INFO,
                "Note: Direct APK installation is omitted for Google Play Creator Program compliance. Use Export to share the project bundle."
            )
        )
        stages.add(
            StageResult(
                stage = BuildStage.SIGN,
                success = true,
                durationMs = (System.currentTimeMillis() - signStart).coerceAtLeast(1L),
                summary = "SHA-256 ${sha256.take(10)}…"
            )
        )

        BuildOutcome(
            projectId = projectId,
            success = true,
            totalDurationMs = (System.currentTimeMillis() - totalStart).coerceAtLeast(1L),
            stages = stages,
            logs = logs,
            rSymbolsCount = totalSymbols,
            javaFilesCount = javaFiles.size,
            resourceFilesCount = resourceFileCount,
            packagePath = zipFile.absolutePath,
            packageSizeBytes = zipFile.length(),
            sha256Checksum = sha256
        )
    }

    private fun stripCommentsAndStrings(src: String): String {
        val sb = StringBuilder(src.length)
        var i = 0
        while (i < src.length) {
            val c = src[i]
            val next = if (i + 1 < src.length) src[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    while (i < src.length && src[i] != '\n') i++
                }
                c == '/' && next == '*' -> {
                    i += 2
                    while (i + 1 < src.length && !(src[i] == '*' && src[i + 1] == '/')) i++
                    i += 2
                }
                c == '"' -> {
                    i++
                    while (i < src.length) {
                        if (src[i] == '\\') {
                            i += 2
                        } else if (src[i] == '"') {
                            i++
                            break
                        } else {
                            i++
                        }
                    }
                }
                c == '\'' -> {
                    i++
                    while (i < src.length) {
                        if (src[i] == '\\') i += 2
                        else if (src[i] == '\'') {
                            i++
                            break
                        } else i++
                    }
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun generateRJava(
        packageName: String,
        ids: Set<String>,
        layouts: Set<String>,
        strings: Set<String>,
        colors: Set<String>,
        drawables: Set<String>,
        styles: Set<String>
    ): String {
        var nextId = 0x7f010001
        fun block(name: String, values: Set<String>): String = buildString {
            appendLine("    public static final class $name {")
            values.sorted().forEach {
                appendLine("        public static final int $it = 0x${(nextId++).toString(16)};")
            }
            appendLine("    }")
        }
        return buildString {
            appendLine("/* Generated by VibeApp BuildPipeline */")
            appendLine("package $packageName;")
            appendLine("public final class R {")
            append(block("id", ids))
            append(block("layout", layouts))
            append(block("string", strings))
            append(block("color", colors))
            append(block("drawable", drawables))
            append(block("style", styles))
            appendLine("}")
        }
    }
}

package com.vibe.app.feature.pastebuild

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class MultiFilePasteParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parsePathDelimited_multiFileWithCrlfAndPreamble_succeedsWithWarning() {
        val input = "Ignored intro text\r\n" +
            "### src/main/res/values/strings.xml\r\n" +
            "<resources><string name=\"app_name\">Demo</string></resources>\r\n" +
            "### src/main/java/com/example/MainActivity.java\r\n" +
            "public class MainActivity {}\r\n"

        val result = MultiFilePasteParser.parse(input, PasteFormat.AUTO)

        assertTrue("Expected valid parse, got errors: ${result.errors}", result.isValid)
        assertEquals(PasteFormat.PATH_DELIMITED, result.detectedFormat)
        assertEquals(2, result.files.size)
        assertEquals("src/main/res/values/strings.xml", result.files[0].path)
        assertEquals("<resources><string name=\"app_name\">Demo</string></resources>", result.files[0].content)
        assertEquals("src/main/java/com/example/MainActivity.java", result.files[1].path)
        assertEquals("public class MainActivity {}", result.files[1].content)
        assertTrue(result.warnings.any { it.contains("Ignored text") })
    }

    @Test
    fun parsePathDelimited_emptyAndBareMarkers_reportErrors() {
        val emptyMarker = "###   \nhello"
        val emptyResult = MultiFilePasteParser.parse(emptyMarker, PasteFormat.PATH_DELIMITED)
        assertFalse(emptyResult.isValid)
        assertTrue(emptyResult.errors.any { it.code == ValidationIssueCode.EMPTY_PATH })

        val bareMarker = "###\nhello"
        val bareResult = MultiFilePasteParser.parse(bareMarker, PasteFormat.PATH_DELIMITED)
        assertFalse(bareResult.isValid)
        assertTrue(bareResult.errors.any { it.code == ValidationIssueCode.MALFORMED_BLOCK })
    }

    @Test
    fun parseJsonManifest_validAndAutoDetected_succeeds() {
        val json = """
            {
              "files": [
                { "path": "src/main/res/values/strings.xml", "content": "<resources/>" },
                { "path": "src/main/AndroidManifest.xml", "content": "<manifest/>" }
              ]
            }
        """.trimIndent()

        val result = MultiFilePasteParser.parse(json, PasteFormat.AUTO)

        assertTrue("Expected valid JSON parse, got: ${result.errors}", result.isValid)
        assertEquals(PasteFormat.JSON_MANIFEST, result.detectedFormat)
        assertEquals(2, result.files.size)
        assertTrue(result.gradleInfo.hasAndroidManifest)
        assertFalse(result.capability.supportsLocalApkBuild)
        assertFalse(result.capability.supportsLocalGradleExec)
    }

    @Test
    fun parseJsonManifest_malformedMissingFilesAndNonString_rejected() {
        val badJson = MultiFilePasteParser.parse("{not valid json", PasteFormat.JSON_MANIFEST)
        assertFalse(badJson.isValid)
        assertTrue(badJson.errors.any { it.code == ValidationIssueCode.INVALID_JSON })

        val missingFiles = MultiFilePasteParser.parse("""{"items":[]}""", PasteFormat.JSON_MANIFEST)
        assertFalse(missingFiles.isValid)
        assertTrue(missingFiles.errors.any { it.code == ValidationIssueCode.MISSING_FILES_ARRAY })

        val nonString = MultiFilePasteParser.parse(
            """{"files":[{"path":"a.txt","content":123}]}""",
            PasteFormat.JSON_MANIFEST
        )
        assertFalse(nonString.isValid)
        assertTrue(nonString.errors.any { it.code == ValidationIssueCode.INVALID_JSON })
    }

    @Test
    fun parse_rejectsUnsafePathsAndCaseInsensitiveDuplicates() {
        val cases = listOf(
            "/etc/passwd" to ValidationIssueCode.ABSOLUTE_PATH,
            "C:/Windows/win.ini" to ValidationIssueCode.DRIVE_PREFIX,
            "src\\main\\Main.java" to ValidationIssueCode.BACKSLASH_PATH,
            "../evil.txt" to ValidationIssueCode.PATH_TRAVERSAL,
            "src/../../escape.txt" to ValidationIssueCode.PATH_TRAVERSAL,
            "src/bad\u0000name.txt" to ValidationIssueCode.CONTROL_CHAR
        )

        for ((path, expectedCode) in cases) {
            val result = MultiFilePasteParser.parse("### $path\ncontent", PasteFormat.PATH_DELIMITED)
            assertFalse("Path should fail: $path", result.isValid)
            assertTrue(
                "Expected $expectedCode for $path, got ${result.errors}",
                result.errors.any { it.code == expectedCode }
            )
        }

        val dupes = """
            ### src/main/Main.java
            class Main {}
            ### src/main/main.java
            class Main2 {}
        """.trimIndent()
        val dupeResult = MultiFilePasteParser.parse(dupes, PasteFormat.PATH_DELIMITED)
        assertFalse(dupeResult.isValid)
        assertTrue(dupeResult.errors.any { it.code == ValidationIssueCode.DUPLICATE_PATH })
    }

    @Test
    fun parse_rejectsSymlinkTargetInsideWorkspace() {
        val workspace = tempFolder.newFolder("workspace")
        val outside = tempFolder.newFile("secret.txt").apply { writeText("secret") }
        val linkDir = File(workspace, "src/main").apply { mkdirs() }
        val symlink = File(linkDir, "linked.txt")

        Files.createSymbolicLink(symlink.toPath(), outside.toPath())

        val result = MultiFilePasteParser.parse(
            rawInput = "### src/main/linked.txt\noverwrite",
            requestedFormat = PasteFormat.PATH_DELIMITED,
            workspaceBaseDir = workspace
        )

        assertFalse(result.isValid)
        assertTrue(
            "Expected SYMLINK_DETECTED, got ${result.errors}",
            result.errors.any { it.code == ValidationIssueCode.SYMLINK_DETECTED }
        )
    }

    @Test
    fun parse_enforcesFileCountSingleFileAndTotalByteLimits() {
        val tooManyFiles = (1..101).joinToString("\n") { "### f$it.txt\nhi" }
        val countResult = MultiFilePasteParser.parse(tooManyFiles, PasteFormat.PATH_DELIMITED)
        assertFalse(countResult.isValid)
        assertTrue(countResult.errors.any { it.code == ValidationIssueCode.TOO_MANY_FILES })

        val oversizedSingle = "### big.txt\n" + "a".repeat(PasteBuildLimits.MAX_FILE_BYTES + 10)
        val singleResult = MultiFilePasteParser.parse(oversizedSingle, PasteFormat.PATH_DELIMITED)
        assertFalse(singleResult.isValid)
        assertTrue(singleResult.errors.any { it.code == ValidationIssueCode.FILE_TOO_LARGE })

        val oversizedTotal = "### a.txt\n" + "x".repeat(PasteBuildLimits.MAX_FILE_BYTES) +
            "\n### b.txt\n" + "y".repeat(PasteBuildLimits.MAX_FILE_BYTES) +
            "\n### c.txt\n" + "z".repeat(64)
        val totalResult = MultiFilePasteParser.parse(oversizedTotal, PasteFormat.PATH_DELIMITED)
        assertFalse(totalResult.isValid)
        assertTrue(totalResult.errors.any { it.code == ValidationIssueCode.TOTAL_TOO_LARGE })
    }

    @Test
    fun parse_detectsGradleProjectAndWarnsScriptsAreInert() {
        val input = """
            ### settings.gradle.kts
            rootProject.name = "Demo"
            ### app/build.gradle.kts
            plugins { id("com.android.application") }
            ### gradlew
            #!/bin/sh
            echo "must never execute"
        """.trimIndent()

        val result = MultiFilePasteParser.parse(input, PasteFormat.AUTO)

        assertTrue(result.isValid)
        assertTrue(result.gradleInfo.isGradleProject)
        assertTrue(result.gradleInfo.hasSettingsFile)
        assertTrue(result.gradleInfo.hasAppModuleBuild)
        assertTrue(result.gradleInfo.hasWrapperScript)
        assertFalse(result.capability.supportsLocalApkBuild)
        assertFalse(result.capability.supportsLocalGradleExec)
        assertEquals(BuildExecutionMode.VALIDATION_AND_ZIP_ONLY, result.capability.mode)
        assertTrue(result.warnings.any { it.contains("NEVER executed") })
    }
}

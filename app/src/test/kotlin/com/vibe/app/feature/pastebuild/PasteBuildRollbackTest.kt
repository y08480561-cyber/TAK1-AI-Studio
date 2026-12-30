package com.vibe.app.feature.pastebuild

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class PasteBuildRollbackTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun detectConflicts_identifiesUnchangedAndModifiedExistingFiles() {
        val workspace = tempFolder.newFolder("ws")
        File(workspace, "same.txt").writeText("hello")
        File(workspace, "changed.txt").writeText("old content")

        val engine = PasteBuildEngine()
        val incoming = listOf(
            ParsedPasteFile("same.txt", "hello", 5),
            ParsedPasteFile("changed.txt", "new content!", 12),
            ParsedPasteFile("brand_new.txt", "created", 7)
        )

        val conflicts = engine.detectConflictsInDir(workspace, incoming)
        assertEquals(2, conflicts.size)

        val same = conflicts.first { it.path == "same.txt" }
        assertTrue(same.contentIdentical)

        val changed = conflicts.first { it.path == "changed.txt" }
        assertFalse(changed.contentIdentical)
        assertEquals("old content".length.toLong(), changed.existingSizeBytes)
        assertEquals(12, changed.incomingSizeBytes)
    }

    @Test
    fun applyTransactionally_respectsSkipAndOverwritePolicies() {
        val workspace = tempFolder.newFolder("ws_policy")
        val snapshots = tempFolder.newFolder("snaps_policy")
        File(workspace, "existing.txt").writeText("original")

        val engine = PasteBuildEngine()
        val incoming = listOf(
            ParsedPasteFile("existing.txt", "replacement", 11),
            ParsedPasteFile("added.txt", "fresh", 5)
        )

        val skipResult = engine.applyTransactionallyToDir(workspace, snapshots, incoming, ConflictPolicy.SKIP)
        assertTrue(skipResult.success)
        assertEquals(listOf("existing.txt"), skipResult.skippedPaths)
        assertEquals(listOf("added.txt"), skipResult.appliedPaths)
        assertEquals("original", File(workspace, "existing.txt").readText())
        assertEquals("fresh", File(workspace, "added.txt").readText())

        val overwriteResult = engine.applyTransactionallyToDir(workspace, snapshots, incoming, ConflictPolicy.OVERWRITE)
        assertTrue(overwriteResult.success)
        assertEquals(listOf("existing.txt", "added.txt"), overwriteResult.overwrittenPaths)
        assertEquals("replacement", File(workspace, "existing.txt").readText())
    }

    @Test
    fun applyTransactionally_rollsBackAllChangesWhenWriteFailsMidBatch() {
        val workspace = tempFolder.newFolder("ws_rollback")
        val snapshots = tempFolder.newFolder("snaps_rollback")
        val existingFile = File(workspace, "a.txt").apply { writeText("keep me") }
        val newFile = File(workspace, "sub/b.txt")

        val engine = PasteBuildEngine()
        val incoming = listOf(
            ParsedPasteFile("a.txt", "corrupted", 9),
            ParsedPasteFile("sub/b.txt", "partial", 7),
            ParsedPasteFile("c.txt", "boom", 4)
        )

        val result = engine.applyTransactionallyToDir(
            baseDir = workspace,
            snapshotRootDir = snapshots,
            files = incoming,
            conflictPolicy = ConflictPolicy.OVERWRITE,
            writer = { target, content ->
                if (target.name == "c.txt") {
                    throw IOException("Simulated disk error")
                }
                target.parentFile?.mkdirs()
                target.writeText(content)
            }
        )

        assertFalse(result.success)
        assertTrue(result.rolledBack)
        assertNotNull(result.errorMessage)
        assertEquals("keep me", existingFile.readText())
        assertFalse("Partial new file must be removed after rollback", newFile.exists())
        assertFalse(File(workspace, "c.txt").exists())
    }

    @Test
    fun undoInDir_restoresExactPriorWorkspaceSnapshot() {
        val workspace = tempFolder.newFolder("ws_undo")
        val snapshots = tempFolder.newFolder("snaps_undo")
        File(workspace, "main.java").writeText("class Main { int v = 1; }")

        val engine = PasteBuildEngine()
        val applyResult = engine.applyTransactionallyToDir(
            baseDir = workspace,
            snapshotRootDir = snapshots,
            files = listOf(
                ParsedPasteFile("main.java", "class Main { int v = 2; }", 25),
                ParsedPasteFile("extra.xml", "<resources/>", 12)
            ),
            conflictPolicy = ConflictPolicy.OVERWRITE
        )

        assertTrue(applyResult.success)
        assertNotNull(applyResult.snapshotKey)
        assertTrue(File(workspace, "extra.xml").exists())
        assertEquals("class Main { int v = 2; }", File(workspace, "main.java").readText())

        val restoredCount = engine.undoInDir(workspace, snapshots, applyResult.snapshotKey!!)
        assertEquals(1, restoredCount)
        assertEquals("class Main { int v = 1; }", File(workspace, "main.java").readText())
        assertFalse(File(workspace, "extra.xml").exists())
    }

    @Test
    fun applyTransactionally_storesScriptFilesAsInertTextOnly() {
        val workspace = tempFolder.newFolder("ws_inert")
        val snapshots = tempFolder.newFolder("snaps_inert")
        val marker = File(workspace, "pwned.marker")
        val payload = "#!/bin/sh\ntouch ${marker.absolutePath}\n"

        val engine = PasteBuildEngine()
        val result = engine.applyTransactionallyToDir(
            baseDir = workspace,
            snapshotRootDir = snapshots,
            files = listOf(ParsedPasteFile("deploy.sh", payload, payload.toByteArray().size)),
            conflictPolicy = ConflictPolicy.OVERWRITE
        )

        assertTrue(result.success)
        assertEquals(payload, File(workspace, "deploy.sh").readText())
        assertFalse("Script file must NEVER be executed", marker.exists())
    }
}

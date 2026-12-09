package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure-JVM tests for the WO-002 conflict policy ([ConflictPolicy]):
 * the four outcomes, the fail-closed no-decision path, the
 * same-destination Duplicate path, and the per-operation apply-to-all
 * memory. Directory overwrite is refused (open decision 1).
 */
class ConflictPolicyTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun file(dir: File, name: String, content: String = "data"): File =
        File(dir, name).apply { writeText(content) }

    private fun dir(name: String): File = temp.newFolder(name)

    @Test
    fun `conflictInfoFor is null without a conflict and carries both sides with one`() {
        val src = file(temp.root, "a.txt", "new")
        val dest = dir("dest")
        assertNull(conflictInfoFor(src, dest, isMove = false))
        file(dest, "a.txt", "old")
        val info = conflictInfoFor(src, dest, isMove = false)!!
        assertEquals("a.txt", info.sourceName)
        assertEquals("a.txt", info.destName)
        assertEquals(3L, info.sourceSizeBytes)
        assertEquals(3L, info.destSizeBytes)
        assertFalse(info.isDirectory)
        assertFalse(info.isMove)
        assertEquals("a (1).txt", info.proposedFreeName)
    }

    @Test
    fun `proposeFreeName returns the name itself when free and counts up`() {
        val dest = dir("free")
        assertEquals("a.txt", proposeFreeName(dest, "a.txt"))
        file(dest, "a.txt")
        assertEquals("a (1).txt", proposeFreeName(dest, "a.txt"))
        file(dest, "a (1).txt")
        assertEquals("a (2).txt", proposeFreeName(dest, "a.txt"))
        file(dest, "notes")
        assertEquals("notes (1)", proposeFreeName(dest, "notes"))
    }

    @Test
    fun `overwrite replaces the destination content`() {
        val src = file(temp.root, "dup.txt", "new-content")
        val dest = dir("d1")
        file(dest, "dup.txt", "old-content")
        val result = copyEntryWithConflict(src, dest) {
            ConflictDecision(ConflictOutcome.OVERWRITE)
        }
        assertEquals(FileOpResult.Success, result)
        assertEquals("new-content", File(dest, "dup.txt").readText())
        assertTrue(src.exists()) // copy leaves the original
    }

    @Test
    fun `overwrite if newer replaces only a newer source`() {
        val dest = dir("d2")
        val oldDest = file(dest, "f.txt", "old")
        oldDest.setLastModified(2_000L)
        val newer = file(temp.root, "f.txt", "new")
        newer.setLastModified(3_000L)
        assertEquals(
            FileOpResult.Success,
            copyEntryWithConflict(newer, dest) {
                ConflictDecision(ConflictOutcome.OVERWRITE_IF_NEWER)
            },
        )
        assertEquals("new", File(dest, "f.txt").readText())

        // Older source: skipped, destination untouched.
        val older = file(temp.root, "g.txt", "older")
        older.setLastModified(1_000L)
        val destG = file(dest, "g.txt", "kept")
        destG.setLastModified(2_000L)
        assertEquals(
            FileOpResult.Success,
            copyEntryWithConflict(older, dest) {
                ConflictDecision(ConflictOutcome.OVERWRITE_IF_NEWER)
            },
        )
        assertEquals("kept", File(dest, "g.txt").readText())

        // Tie: not newer, skipped.
        val tied = file(temp.root, "h.txt", "tied-new")
        tied.setLastModified(2_000L)
        val destH = file(dest, "h.txt", "tied-old")
        destH.setLastModified(2_000L)
        assertEquals(
            FileOpResult.Success,
            copyEntryWithConflict(tied, dest) {
                ConflictDecision(ConflictOutcome.OVERWRITE_IF_NEWER)
            },
        )
        assertEquals("tied-old", File(dest, "h.txt").readText())
    }

    @Test
    fun `rename keeps both under the shown free name`() {
        val src = file(temp.root, "keep.txt", "mine")
        val dest = dir("d3")
        file(dest, "keep.txt", "theirs")
        val info = conflictInfoFor(src, dest, isMove = false)!!
        val result = copyEntryWithConflict(src, dest) {
            ConflictDecision(ConflictOutcome.RENAME, freeName = info.proposedFreeName)
        }
        assertEquals(FileOpResult.Success, result)
        assertEquals("theirs", File(dest, "keep.txt").readText())
        assertEquals("mine", File(dest, "keep (1).txt").readText())
        assertTrue(src.exists())
    }

    @Test
    fun `rename rejects a separator name and an already-taken free name`() {
        val src = file(temp.root, "r.txt", "x")
        val dest = dir("d4")
        file(dest, "r.txt", "y")
        assertTrue(
            executeConflictDecision(
                src, dest,
                ConflictDecision(ConflictOutcome.RENAME, freeName = "bad/name.txt"),
                isMove = false,
            ) is ConflictApplyResult.Failed,
        )
        assertTrue(
            executeConflictDecision(
                src, dest,
                ConflictDecision(ConflictOutcome.RENAME, freeName = "r.txt"),
                isMove = false,
            ) is ConflictApplyResult.Failed,
        )
        assertEquals("y", File(dest, "r.txt").readText())
    }

    @Test
    fun `skip leaves the destination untouched and succeeds`() {
        val src = file(temp.root, "s.txt", "new")
        val dest = dir("d5")
        file(dest, "s.txt", "old")
        assertEquals(
            FileOpResult.Success,
            copyEntryWithConflict(src, dest) { ConflictDecision(ConflictOutcome.SKIP) },
        )
        assertEquals("old", File(dest, "s.txt").readText())
        assertTrue(src.exists())
    }

    @Test
    fun `no decision fails closed with Already exists`() {
        val src = file(temp.root, "n.txt", "new")
        val dest = dir("d6")
        file(dest, "n.txt", "old")
        val result = copyEntryWithConflict(src, dest) { null }
        assertTrue(result is FileOpResult.Failure)
        assertTrue((result as FileOpResult.Failure).reason.contains("Already exists"))
        assertEquals("old", File(dest, "n.txt").readText())
    }

    @Test
    fun `move overwrite removes the source and skip keeps it`() {
        val dest = dir("d7")
        file(dest, "m.txt", "old")
        val src = file(temp.root, "m.txt", "new")
        assertEquals(
            FileOpResult.Success,
            moveEntryWithConflict(src, dest) {
                ConflictDecision(ConflictOutcome.OVERWRITE)
            },
        )
        assertFalse(src.exists())
        assertEquals("new", File(dest, "m.txt").readText())

        val kept = file(temp.root, "k.txt", "keep-me")
        file(dest, "k.txt", "dest-kept")
        assertEquals(
            FileOpResult.Success,
            moveEntryWithConflict(kept, dest) { ConflictDecision(ConflictOutcome.SKIP) },
        )
        assertTrue(kept.exists())
        assertEquals("dest-kept", File(dest, "k.txt").readText())
    }

    @Test
    fun `directory overwrite is refused, rename and skip work`() {
        val srcDir = dir("srcdir").apply { file(this, "inner.txt", "inner") }
        val dest = dir("d8")
        dir("d8/inner-holder") // unrelated entry, keeps the dest dir non-empty
        File(dest, "srcdir").mkdir()
        File(dest, "srcdir/existing.txt").writeText("existing")
        val refused = moveEntryWithConflict(srcDir, dest) {
            ConflictDecision(ConflictOutcome.OVERWRITE)
        }
        assertTrue(refused is FileOpResult.Failure)
        assertTrue(srcDir.exists()) // refused: source untouched
        assertTrue(File(dest, "srcdir/existing.txt").exists())

        val srcDir2 = dir("srcdir2").apply { file(this, "inner.txt", "inner2") }
        File(dest, "srcdir2").mkdir()
        assertEquals(
            FileOpResult.Success,
            copyEntryWithConflict(srcDir2, dest) {
                ConflictDecision(ConflictOutcome.RENAME, freeName = "srcdir2 (1)")
            },
        )
        assertEquals("inner2", File(dest, "srcdir2 (1)/inner.txt").readText())
        assertTrue(File(dest, "srcdir2").exists()) // original destination kept
    }

    @Test
    fun `same-destination copy duplicates without asking, move is a no-op`() {
        val folder = dir("same")
        val src = file(folder, "dup.txt", "content")
        assertEquals(FileOpResult.Success, copyEntryWithConflict(src, folder) { null })
        assertEquals("content", File(folder, "dup (1).txt").readText())
        assertEquals("content", src.readText())
        assertEquals(FileOpResult.Success, moveEntryWithConflict(src, folder) { null })
        assertTrue(src.exists())
    }

    @Test
    fun `duplicateEntry copies to a free name and refuses a missing source`() {
        val folder = dir("dup2")
        val src = file(folder, "x.txt", "x")
        file(folder, "x (1).txt")
        assertEquals(FileOpResult.Success, duplicateEntry(src))
        assertEquals("x", File(folder, "x (2).txt").readText())
        assertTrue(
            duplicateEntry(File(folder, "ghost.txt")) is FileOpResult.Failure,
        )
    }

    @Test
    fun `no-conflict copy and move behave like the plain guards`() {
        val src = file(temp.root, "plain.txt", "p")
        val dest = dir("d9")
        assertEquals(
            FileOpResult.Success,
            copyEntryWithConflict(src, dest) { error("must not be asked") },
        )
        assertEquals("p", File(dest, "plain.txt").readText())
        val missing = moveEntryWithConflict(File(temp.root, "ghost.txt"), dest) {
            error("must not be asked")
        }
        assertTrue(missing is FileOpResult.Failure)
    }

    @Test
    fun `guards still apply - directory into itself is refused`() {
        val parent = dir("self2")
        val child = File(parent, "child").apply { mkdir() }
        assertTrue(
            copyEntryWithConflict(parent, child) {
                error("must not be asked")
            } is FileOpResult.Failure,
        )
        assertTrue(parent.exists())
    }

    @Test
    fun `apply-to-all memory lives for one operation only`() {
        val session = ConflictSession()
        assertNull(session.rememberedOutcome())
        val info = ConflictInfo(
            sourceName = "a.txt", sourceSizeBytes = 1, sourceLastModifiedEpochMs = 1,
            destName = "a.txt", destSizeBytes = 1, destLastModifiedEpochMs = 1,
            isDirectory = false, isMove = false, destPath = "/x/a.txt",
        )
        assertNull(session.decisionFor(info))
        // A decision without apply-to-all is never remembered.
        session.remember(ConflictDecision(ConflictOutcome.SKIP, applyToAll = false))
        assertNull(session.decisionFor(info))
        // With apply-to-all it is remembered for the rest of the operation.
        session.remember(ConflictDecision(ConflictOutcome.OVERWRITE, applyToAll = true))
        assertEquals(ConflictOutcome.OVERWRITE, session.decisionFor(info))
        assertEquals(ConflictOutcome.OVERWRITE, session.rememberedOutcome())
        // End of operation: cleared, never leaks into the next copy.
        session.clear()
        assertNull(session.decisionFor(info))
        assertNull(session.rememberedOutcome())
    }

    @Test
    fun `executeConflictDecision on a vanished conflict falls back to a plain copy`() {
        val src = file(temp.root, "gone.txt", "v")
        val dest = dir("d10")
        // No destination entry: no conflict — plain copy runs.
        assertEquals(
            ConflictApplyResult.Applied,
            executeConflictDecision(
                src, dest,
                ConflictDecision(ConflictOutcome.OVERWRITE), isMove = false,
            ),
        )
        assertEquals("v", File(dest, "gone.txt").readText())
    }
}

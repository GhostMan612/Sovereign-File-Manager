package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paste-bar pending-op state (REA pass 2, AnExplorer
 * `fragment/MoveFragment.java` + `DocumentsActivity.MoveTask`,
 * `1hakr/AnExplorer` @ `e856926`, Apache-2.0): staged entry + `deleteAfter`
 * (move) flag + in-progress flag.
 */
class PendingOpTest {

    private val entry = FileEntry(
        name = "photo.jpg",
        path = "/storage/emulated/0/photo.jpg",
        isDirectory = false,
        sizeBytes = 10L,
        lastModifiedEpochMs = 1L,
    )

    @Test
    fun stageCopyKeepsMoveFalseAndNotInProgress() {
        val op = stagePendingOp(entry, move = false)
        assertEquals(entry, op.entry)
        assertFalse(op.move)
        assertFalse(op.inProgress)
    }

    @Test
    fun stageMoveSetsDeleteAfterFlag() {
        val op = stagePendingOp(entry, move = true)
        assertTrue(op.move)
        assertFalse(op.inProgress)
    }

    @Test
    fun markInProgressKeepsEntryAndFlag() {
        val op = stagePendingOp(entry, move = true).markInProgress()
        assertEquals(entry, op.entry)
        assertTrue(op.move)
        assertTrue(op.inProgress)
    }

    @Test
    fun markFailedClearsInProgressButKeepsOp() {
        val op = stagePendingOp(entry, move = false).markInProgress().markFailed()
        assertFalse(op.inProgress)
        assertEquals(entry, op.entry)
        assertFalse(op.move)
    }

    @Test
    fun stageReplacesAnyPreviousOp() {
        // Staging is a plain value: the ViewModel holds one PendingOp, so
        // staging a second entry replaces the first outright.
        val first = stagePendingOp(entry, move = false)
        val other = entry.copy(name = "notes.txt", path = "/storage/emulated/0/notes.txt")
        val second = stagePendingOp(other, move = true)
        assertEquals(other, second.entry)
        assertTrue(second.move)
        assertFalse(first === second)
    }
}

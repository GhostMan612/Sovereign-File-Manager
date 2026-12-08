package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Navigation back-stack (REA pass 2, AnExplorer `model/DocumentStack.java`,
 * `1hakr/AnExplorer` @ `e856926`, Apache-2.0): ordered stack, versioned
 * serial form, `#`-joined key.
 */
class NavigationStackTest {

    @Test
    fun emptyStackHasNoCurrentAndCannotGoBack() {
        val stack = NavigationStack()
        assertNull(stack.current)
        assertFalse(stack.canGoBack)
    }

    @Test
    fun pushSetsCurrentAndEnablesBackAfterTwo() {
        val stack = NavigationStack().push("/a").push("/a/b")
        assertEquals("/a/b", stack.current)
        assertTrue(stack.canGoBack)
    }

    @Test
    fun pushOfCurrentIsANoOp() {
        val stack = NavigationStack().push("/a").push("/a")
        assertEquals(listOf("/a"), stack.paths)
        assertFalse(stack.canGoBack)
    }

    @Test
    fun popReturnsToPreviousEntry() {
        val stack = NavigationStack().push("/a").push("/a/b").push("/a/b/c").pop()
        assertEquals("/a/b", stack.current)
        assertTrue(stack.canGoBack)
    }

    @Test
    fun popOfSingleEntryStackIsANoOp() {
        val stack = NavigationStack().push("/a").pop()
        assertEquals(listOf("/a"), stack.paths)
    }

    @Test
    fun replaceTopSwapsCurrentEntry() {
        val stack = NavigationStack().push("/a").push("/a/b").replaceTop("/a/c")
        assertEquals(listOf("/a", "/a/c"), stack.paths)
    }

    @Test
    fun buildKeyJoinsWithHash() {
        val stack = NavigationStack().push("/a").push("/a/b")
        assertEquals("/a#/a/b", stack.buildKey())
    }

    @Test
    fun serializeRoundTrips() {
        val stack = NavigationStack().push("/a").push("/a/b").push("/a/b/c")
        assertEquals(stack, NavigationStack.deserialize(stack.serialize()))
    }

    @Test
    fun deserializeRejectsBadVersion() {
        assertNull(NavigationStack.deserialize("FMNAV2\n1\n/a"))
    }

    @Test
    fun deserializeRejectsTruncatedInput() {
        assertNull(NavigationStack.deserialize("FMNAV1\n3\n/a\n/a/b"))
    }

    @Test
    fun deserializeRejectsNullAndEmpty() {
        assertNull(NavigationStack.deserialize(null))
        assertNull(NavigationStack.deserialize(""))
    }
}

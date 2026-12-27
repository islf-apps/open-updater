package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenReposTest {

    @Test
    fun hideAndUnhideAreCaseInsensitive() {
        var hidden = emptySet<String>()
        hidden = HiddenRepos.hide(hidden, "Octocat/Hello-World")
        assertTrue(HiddenRepos.isHidden(hidden, "octocat/hello-world"))
        assertEquals(setOf("octocat/hello-world"), hidden)

        hidden = HiddenRepos.unhide(hidden, "OCTOCAT/Hello-World")
        assertFalse(HiddenRepos.isHidden(hidden, "octocat/Hello-World"))
        assertTrue(hidden.isEmpty())
    }

    @Test
    fun hidingBlankNameIsIgnored() {
        val hidden = HiddenRepos.hide(setOf("octocat/hello-world"), "  ")
        assertEquals(setOf("octocat/hello-world"), hidden)
    }
}

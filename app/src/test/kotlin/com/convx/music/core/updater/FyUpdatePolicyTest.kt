package com.convx.music.core.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FyUpdatePolicyTest {
    @Test
    fun parsesFirstLineVersionAndBuild() {
        val parsed = UpdatePolicy.parseChangelogHeader("1.1(02)\n- Added FLAC buffer\n- Fixed focus ring")
        assertNotNull(parsed)
        assertEquals("1.1", parsed!!.versionName)
        assertEquals(2, parsed.buildNumber)
        assertEquals("1.1(02)", parsed.formatLabel())
    }

    @Test
    fun sameOrOlderBuildNeverPrompts() {
        assertFalse(UpdatePolicy.isNewerRelease("0.1", 1, "0.1", 1))
        assertFalse(UpdatePolicy.isNewerRelease("0.1", 1, "0.1", 2))
        assertFalse(UpdatePolicy.isNewerRelease("1.0", 1, "0.1", 1))
    }

    @Test
    fun higherBuildTriggersUpdatePrompt() {
        assertTrue(UpdatePolicy.isNewerRelease("1.1", 2, "0.1", 1))
        assertTrue(UpdatePolicy.isNewerRelease("0.1", 2, "0.1", 1))
    }

    @Test
    fun skipAndLaterRespectReleaseId() {
        val now = 1_000_000L
        assertFalse(UpdatePolicy.shouldPrompt("fyplayer:1.1:2", dismissedId = "fyplayer:1.1:2", snoozedId = null, snoozedUntil = 0L, now = now))
        assertTrue(UpdatePolicy.shouldPrompt("fyplayer:1.2:3", dismissedId = "fyplayer:1.1:2", snoozedId = null, snoozedUntil = 0L, now = now))
        assertFalse(UpdatePolicy.shouldPrompt("fyplayer:1.1:2", dismissedId = null, snoozedId = "fyplayer:1.1:2", snoozedUntil = now + 10_000L, now = now))
        assertTrue(UpdatePolicy.shouldPrompt("fyplayer:1.1:2", dismissedId = null, snoozedId = "fyplayer:1.1:2", snoozedUntil = now - 1L, now = now))
    }

    @Test
    fun detectsTestAndPrereleaseLabels() {
        assertTrue(GitHubReleaseSource.isTestTagOrTitle("v1.1-test.b02", "FyPlayer 1.1(02)"))
        assertTrue(GitHubReleaseSource.isTestTagOrTitle("v1.1-b02", "FyPlayer 1.1(02) [Test]"))
        assertTrue(GitHubReleaseSource.isTestTagOrTitle("v1.2-beta.1", "FyPlayer Beta"))
        assertFalse(GitHubReleaseSource.isTestTagOrTitle("v1.1-b02", "FyPlayer 1.1(02)"))
    }
}

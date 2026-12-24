package com.gukashare.pajlog

import com.gukashare.pajlog.data.VersionCompare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {
    @Test
    fun comparesSemverTagsAndCurrentVersion() {
        assertTrue(VersionCompare.isNewer("v0.12.0", "0.11.0"))
        assertTrue(VersionCompare.isNewer("0.12.1", "0.12.0"))
        assertFalse(VersionCompare.isNewer("v0.11.0", "0.11.0"))
        assertFalse(VersionCompare.isNewer("0.9.9", "0.11.0"))
        assertEquals(0, VersionCompare.compare("v0.12", "0.12.0"))
        assertEquals(0, VersionCompare.compare("0.12.0", "0.12"))
        assertEquals(-1, VersionCompare.compare("v0.9.9", "v0.10.0"))
        assertEquals(0, VersionCompare.compare("v0.12.0-beta", "0.12.0"))
    }
}

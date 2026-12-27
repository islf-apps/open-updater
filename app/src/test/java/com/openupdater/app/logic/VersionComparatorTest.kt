package com.openupdater.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun equalVersionsWithAndWithoutVPrefix() {
        assertEquals(0, VersionComparator.compare("v0.4.1", "0.4.1"))
        assertEquals(0, VersionComparator.compare("V1.0.0", "1.0"))
        assertFalse(VersionComparator.isNewer("v0.4.1", "0.4.1"))
    }

    @Test
    fun numericComparisonHandlesMultiDigitSegments() {
        assertTrue(VersionComparator.isNewer("2.14", "2.9"))
        assertTrue(VersionComparator.isNewer("2.15", "2.14"))
        assertTrue(VersionComparator.isNewer("1.66", "1.65"))
        assertFalse(VersionComparator.isNewer("1.65", "1.66"))
        assertTrue(VersionComparator.isNewer("v0.10.0", "v0.9.9"))
    }

    @Test
    fun prereleaseIsLowerThanFinalRelease() {
        assertTrue(VersionComparator.isNewer("1.0.0", "1.0.0-beta.1"))
        assertFalse(VersionComparator.isNewer("1.0.0-beta.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("1.0.0-rc.2", "1.0.0-rc.1"))
        assertTrue(VersionComparator.isNewer("1.0.0-rc1", "1.0.0-beta2"))
    }

    @Test
    fun normalizeDisplayStripsLeadingV() {
        assertEquals("0.4.1", VersionComparator.normalizeDisplay("v0.4.1"))
        assertEquals("1.66", VersionComparator.normalizeDisplay("1.66"))
        assertEquals("2.0.0", VersionComparator.normalizeDisplay(" V2.0.0 "))
    }
}

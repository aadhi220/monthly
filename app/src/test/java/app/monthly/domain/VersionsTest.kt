package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun parsesTags() {
        assertEquals(listOf(1, 2, 3), Versions.parts("v1.2.3"))
        assertEquals(listOf(1, 0, 0), Versions.parts("1.0.0-beta"))
    }

    @Test fun comparesNumerically() {
        assertTrue(Versions.isNewer("v1.0.1", "1.0.0"))
        assertTrue(Versions.isNewer("v1.10.0", "1.9.9"))
        assertTrue(Versions.isNewer("v2", "1.9.9"))
        assertFalse(Versions.isNewer("v1.0.0", "1.0.0"))
        assertFalse(Versions.isNewer("v1.0", "1.0.0"))
        assertFalse(Versions.isNewer("v0.9.9", "1.0.0"))
    }
}

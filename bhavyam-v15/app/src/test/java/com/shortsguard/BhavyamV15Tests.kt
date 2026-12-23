package com.shortsguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BhavyamV15Tests {

    @Test
    fun aiAdultAndStudyDetectorsWorkAccurately() {
        assertTrue(Ai.isAdult("pornhub.com"))
        assertTrue(Ai.isAdult("best xxx clips"))
        assertFalse(Ai.isAdult("physics optics lecture"))
        assertTrue(Ai.isStudyTitle("Class 12 Physics Lecture Chapter 1"))
        assertTrue(Ai.isStudyTitle("कक्षा 10 गणित अध्याय 3"))
        assertFalse(Ai.isStudyTitle("funny prank viral video"))
    }

    @Test
    fun targetsAndCloudValidatorsWork() {
        assertEquals(8, TARGETS.size)
        assertTrue(TARGETS.any { it.name == "YouTube Videos" && it.isVideo })
        assertTrue(TARGETS.any { it.name == "Facebook Reels" && it.viewId == "tab:Reels" })
        assertEquals("Starter", Cloud.badgeLabel("🥉 Starter"))
        assertEquals("Legend", Cloud.badgeLabel("👑 Legend"))
        assertTrue(Cloud.isValidGroupCode("AB12CD34"))
        assertFalse(Cloud.isValidGroupCode("short"))
        assertNotNull(Cloud.normalizeDbUrl("https://bhavyam-default-rtdb.firebaseio.com/"))
        assertNotNull(Cloud.normalizeDbUrl("https://bhavyam.asia-southeast1.firebasedatabase.app"))
        assertNull(Cloud.normalizeDbUrl("http://insecure.firebaseio.com"))
        assertNull(Cloud.normalizeDbUrl("https://evil.example.com"))
    }

    @Test
    fun ambientSoundPresetsComplete() {
        val labels = AmbientSound.Preset.entries.map { it.label }.toSet()
        assertTrue("Rain" in labels)
        assertTrue("Thunderstorm" in labels)
        assertTrue("Brown Noise" in labels)
        assertTrue("White Noise" in labels)
        assertTrue("Lo-Fi" in labels)
        assertTrue("40Hz Gamma" in labels)
    }
}

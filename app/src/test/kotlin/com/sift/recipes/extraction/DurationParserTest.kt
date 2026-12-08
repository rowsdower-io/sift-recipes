package com.sift.recipes.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationParserTest {

    @Test
    fun parsesIso8601Durations() {
        assertEquals(5, DurationParser.parseToMinutes("PT5M"))
        assertEquals(15, DurationParser.parseToMinutes("PT15M"))
        assertEquals(40, DurationParser.parseToMinutes("PT40M"))
        assertEquals(90, DurationParser.parseToMinutes("PT1H30M"))
        assertEquals(75, DurationParser.parseToMinutes("P0DT1H15M"))
        assertEquals(1560, DurationParser.parseToMinutes("P1DT2H"))
        assertEquals(1, DurationParser.parseToMinutes("PT61S"))
        assertEquals(1, DurationParser.parseToMinutes("PT25S"))
        assertEquals(90, DurationParser.parseToMinutes("  pt1h30m "))
    }

    @Test
    fun parsesHumanReadableDurations() {
        assertEquals(30, DurationParser.parseToMinutes("30 mins"))
        assertEquals(75, DurationParser.parseToMinutes("1 hr 15 min"))
        assertEquals(120, DurationParser.parseToMinutes("2 hours"))
        assertEquals(45, DurationParser.parseToMinutes("45 m"))
    }

    @Test
    fun returnsNullForInvalidOrZeroDurations() {
        assertNull(DurationParser.parseToMinutes(null))
        assertNull(DurationParser.parseToMinutes(""))
        assertNull(DurationParser.parseToMinutes("   "))
        assertNull(DurationParser.parseToMinutes("PT0M"))
        assertNull(DurationParser.parseToMinutes("not a time"))
    }

    @Test
    fun formatsMinutesCleanly() {
        assertNull(DurationParser.formatMinutes(null))
        assertNull(DurationParser.formatMinutes(0))
        assertNull(DurationParser.formatMinutes(-5))
        assertEquals("40 min", DurationParser.formatMinutes(40))
        assertEquals("1 hr", DurationParser.formatMinutes(60))
        assertEquals("1 hr 30 min", DurationParser.formatMinutes(90))
        assertEquals("2 hr 30 min", DurationParser.formatMinutes(150))
    }
}

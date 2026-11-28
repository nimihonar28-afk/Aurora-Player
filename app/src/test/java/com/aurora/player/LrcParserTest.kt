package com.aurora.player

import com.aurora.player.data.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesStandardLrc() {
        val l = LrcParser.parse("[ar:Test]\n[00:01.50]خط اول\n[00:05.00]خط دوم")
        assertTrue(l.synced)
        assertEquals(2, l.lines.size)
        assertEquals(1500L, l.lines[0].time)
        assertEquals("خط دوم", l.lines[1].text)
    }

    @Test
    fun repeatedTimeTagsAndSorting() {
        val l = LrcParser.parse("[00:10.00][00:02.00]همخوان\n[00:05.00]وسط")
        assertEquals(listOf(2000L, 5000L, 10000L), l.lines.map { it.time })
    }

    @Test
    fun offsetIsApplied() {
        val l = LrcParser.parse("[offset:500]\n[00:02.00]a")
        assertEquals(1500L, l.lines[0].time)
    }

    @Test
    fun enhancedWordTiming() {
        val l = LrcParser.parse("[00:01.00]<00:01.00>سلام <00:01.80>دنیا")
        assertEquals(2, l.lines[0].words.size)
        assertEquals(1800L, l.lines[0].words[1].time)
        assertEquals("سلام دنیا", l.lines[0].text)
    }

    @Test
    fun plainTextIsUnsynced() {
        val l = LrcParser.parse("بدون زمان\nخط دوم")
        assertFalse(l.synced)
        assertEquals(-1, l.indexAt(1000))
    }

    @Test
    fun indexAtFindsCurrentLine() {
        val l = LrcParser.parse("[00:01.00]a\n[00:03.00]b\n[00:06.00]c")
        assertEquals(-1, l.indexAt(500))
        assertEquals(0, l.indexAt(1000))
        assertEquals(1, l.indexAt(5999))
        assertEquals(2, l.indexAt(99_000))
    }

    @Test
    fun formatTime() {
        assertEquals("[01:02.34]", LrcParser.formatTime(62_340))
    }
}

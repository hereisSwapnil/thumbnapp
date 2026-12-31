package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test

class ConfirmedTextTest {
    @Test fun spellingAndJoinsSurviveBatches() {
        val start = confirmedText("", "", listOf(SpeechSpan("iPhone"), SpeechSpan("15", true)), true, false)
        assertEquals("iPhone15", start)
        assertEquals(" works.", confirmedText(start, "", listOf(SpeechSpan("works.")), false, true))
        assertEquals("!", confirmedText(start, "", listOf(SpeechSpan("!", true)), false, true))
        assertEquals(" after", confirmedText("An unfinished thought", "", listOf(SpeechSpan("after")), false, false))
    }

    @Test fun adaptOnlyTheEdges() {
        val words = listOf(SpeechSpan("NASA costs 3.14."))
        assertEquals(" NASA costs 3.14", confirmedText("See", ".", words, true, true))
        assertEquals("NASA costs 3.14. ", confirmedText("(", "Next", words, true, true))
        assertEquals("", confirmedText("hey", "next", emptyList(), true, true))
        assertEquals(" ", confirmedText("hey", "next", emptyList(), false, true))
        assertEquals(" Thinking...", confirmedText("Hey", "", listOf(SpeechSpan("Thinking...")), true, true))
    }

    @Test fun splitBeforeWritingAndKeepUnicodeIntact() {
        val long = "🙂 Hello everyone ".repeat(500)
        val chunks = checkNotNull(verifiedChunks(long))
        assertTrue(chunks.size > 1)
        assertEquals(long, chunks.joinToString(""))
        assertTrue(chunks.all { it.length <= DraftWindow.CONTEXT && !it.last().isHighSurrogate() })
        assertNull(verifiedChunks("short " + "x".repeat(1025)))
    }

    @Test fun existingMarkSurvivesEarlyCommitsAndEmptyFinish() {
        val edges = ConfirmedEdges()
        assertEquals("Hello", edges.format("", ".", listOf(SpeechSpan("Hello.")), true, false))
        assertEquals(". Next", edges.format("Hello", ".", listOf(SpeechSpan("Next.")), false, false))
        assertEquals("", edges.format("Hello. Next", ".", emptyList(), false, true))
        assertEquals("Fresh.", edges.format("", "", listOf(SpeechSpan("Fresh.")), true, true))
    }
}

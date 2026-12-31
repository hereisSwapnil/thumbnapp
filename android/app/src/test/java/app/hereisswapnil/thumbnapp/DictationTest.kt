package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class DictationTest {
    private class Fake : Editor {
        var value = "a🙂b"
        var target: Target? = Target(1, 0, 1, 3)
        var uncertain = false
        var attempts = 0
        override fun snapshot() = target
        override fun replaceIfCurrent(expected: Target, text: String): Target? {
            check(expected == target)
            attempts++
            value = value.replaceRange(expected.start, expected.end, text)
            val end = expected.start + text.length
            target = expected.copy(revision = expected.revision + 1, start = end, end = end)
            return if (uncertain) null else target
        }
    }

    private val editor = Fake()
    private val session = Dictation(editor)

    @Test fun selectionIsReplacedOnceThenAppended() {
        val id = session.start()!!
        assertNull(session.start())
        session.accept(id, 0, "hello")
        session.accept(id, 0, "hello")
        assertTrue(session.stop(id))
        assertFalse(session.stop(id))
        session.accept(id, 1, " world")
        session.accept(id, 2, "!", final = true)
        session.accept(id, 2, "!", final = true)
        assertEquals("ahello world!b", editor.value)
        assertFalse(session.active)
    }

    @Test fun cancelRetainsCommittedWordsAndDropsLateCallbacks() {
        val id = session.start()!!
        session.accept(id, 0, "hello")
        session.stop(id)
        session.cancel()
        val next = session.start()!!
        session.accept(id, 1, " stale", final = true)
        session.accept(next, 0, " again")
        assertEquals("ahello againb", editor.value)
    }

    @Test fun ambiguousResultCannotRetry() {
        editor.uncertain = true
        val id = session.start()!!
        repeat(3) { session.accept(id, 0, "x") }
        assertEquals(1, editor.attempts)
        assertFalse(session.active)
    }

    @Test fun invalidationBlocksWrites() {
        val original = editor.target!!
        for (changed in listOf(null, original.copy(generation = 2), original.copy(revision = 1),
            original.copy(start = 0), original.copy(end = 1))) {
            editor.target = original
            val id = session.start()!!
            editor.target = changed
            session.accept(id, 0, "x")
            assertFalse(session.active)
        }
        assertEquals(0, editor.attempts)
        editor.target = null
        assertNull(session.start())
    }

    @Test fun silenceAndSequenceGapsDoNotReplaceSelection() {
        var id = session.start()!!
        session.stop(id)
        session.accept(id, 0, "", final = true)
        id = session.start()!!
        session.accept(id, 1, "gap")
        assertFalse(session.active)
        assertEquals(0, editor.attempts)
    }

    @Test fun restartingSampleSeparatesWords() {
        assertEquals(" ", samplePrefix("Keep your", 9))
        assertEquals("", samplePrefix("Keep ", 5))
        assertEquals("", samplePrefix("test", 0))
        assertEquals("", samplePrefix("(", 1))
    }

    @Test fun longStream() {
        val id = session.start()!!
        repeat(2000) { session.accept(id, it.toLong(), "x") }
        assertEquals(2000, editor.attempts)
        assertTrue(session.active)
    }

    @Test fun eventPermutations() {
        repeat(1000) { seed ->
            val fake = Fake()
            val loop = Dictation(fake)
            val id = loop.start()!!
            var canceled = false
            for (event in listOf(0, 0, 1, 1, 2, 3, 4, 5).shuffled(Random(seed))) {
                val before = fake.attempts
                when (event) {
                    0 -> loop.accept(id, 0, "A")
                    1 -> loop.accept(id, 1, "B")
                    2 -> loop.stop(id)
                    3 -> loop.accept(id, 2, "C", final = true)
                    4 -> { loop.cancel(); canceled = true }
                    5 -> loop.accept(id - 1, 0, "stale")
                }
                if (canceled) assertEquals("seed $seed", before, fake.attempts)
                assertTrue("seed $seed", fake.value in listOf("a🙂b", "aAb", "aABb", "aABCb"))
            }
        }
    }

    @Test fun sentenceBufferReleasesBoundariesAndFlushesTail() {
        val buffer = SentenceBuffer()
        assertEquals(emptyList<String>(), buffer.append("Hey,"))
        assertEquals(emptyList<String>(), buffer.append("what's"))
        assertEquals(listOf("Hey, what's up?"), buffer.append("up?", sentenceFinal = true))
        assertEquals(listOf("Unfinished thought"), buffer.append("unfinished thought", final = true))
    }

    @Test fun sentenceBufferKeepsEllipsisPending() {
        val buffer = SentenceBuffer()
        assertEquals(emptyList<String>(), buffer.append("I was thinking..."))
        assertEquals(listOf("I was thinking... Maybe tomorrow."), buffer.append(" Maybe tomorrow.", sentenceFinal = true))
    }

    @Test fun sentenceBufferDoesNotSplitAbbreviationsOrDecimals() {
        val buffer = SentenceBuffer()
        assertEquals(listOf("Dr. Rao has 3.14 points. Next."), buffer.append("Dr. Rao has 3.14 points. Next.", sentenceFinal = true))
    }
}

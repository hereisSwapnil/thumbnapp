package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test

class DraftWindowTest {
    private fun read(text: String, start: Int, end: Int = start): DraftWindow {
        val offset = maxOf(0, minOf(start, end) - DraftWindow.CONTEXT)
        val limit = minOf(text.length, maxOf(start, end) + DraftWindow.CONTEXT)
        return checkNotNull(DraftWindow.from(offset, text.substring(offset, limit), start - offset, end - offset))
    }

    @Test fun streamCrossesFormerLimitAndSlidesWithCursor() {
        val draft = StringBuilder()
        var window = read("", 0)
        repeat(1000) {
            val delta = " word $it"
            draft.append(delta)
            window = checkNotNull(window.replacing(delta))
            assertEquals(read(draft.toString(), draft.length), window)
            assertTrue(window.before.length <= DraftWindow.CONTEXT)
        }
        assertEquals(draft.length, window.start)
        assertTrue(window.start > 2048)
    }

    @Test fun reverseSelectionInLongDraftUsesAbsoluteUtf16Offsets() {
        val prefix = "🙂".repeat(5000)
        val suffix = " tail".repeat(1000)
        val before = read(prefix + "old" + suffix, prefix.length + 3, prefix.length)
        assertEquals(prefix.length, before.start)
        assertEquals(prefix.length + 3, before.end)
        assertEquals("old", before.selection)
        val replacement = "new 🙂"
        val after = before.replacing(replacement)
        assertEquals(read(prefix + replacement + suffix, prefix.length + replacement.length), after)
    }

    @Test fun changedContextAndMovedCursorInvalidateReadback() {
        val prefix = "a".repeat(5000)
        val before = read(prefix + "suffix", prefix.length)
        val after = before.replacing(" test")
        assertNotEquals(after, read(prefix + " TESTsuffix", prefix.length + 5))
        assertNotEquals(after, read(prefix + " testSuffix", prefix.length + 5))
        assertNotEquals(before, read(prefix + "asuffix", prefix.length + 1))
        assertNotEquals(read(prefix + "old", 5000, 5003), read(prefix + "new", 5000, 5003))
    }

    @Test fun rejectUnknownOrUnverifiableRanges() {
        assertNull(DraftWindow.from(-1, "x", 1, 1))
        assertNull(DraftWindow.from(3, "x", 1, 1))
        assertNull(DraftWindow.from(0, "x", -1, 1))
        assertNull(DraftWindow.from(0, "x", 0, 2))
        assertNull(DraftWindow.from(Int.MAX_VALUE, "x", 1, 1))
        assertNull(DraftWindow.from(0, "x".repeat(2049), 0, 2049))
        assertNull(read("", 0).replacing("x".repeat(DraftWindow.CONTEXT + 1)))
    }

    @Test fun acceptsAnEditorThatReturnsASmallerValidWindow() {
        val window = checkNotNull(
            DraftWindow.from(200, "x".repeat(64), 64, 64, minimumLookBehind = 64)
        )
        assertEquals(264, window.start)
        assertNull(DraftWindow.from(200, "x".repeat(64), 64, 64))
    }
}

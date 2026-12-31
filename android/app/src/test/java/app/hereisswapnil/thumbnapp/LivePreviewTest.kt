package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test

class LivePreviewTest {
    @Test fun previewStaysOnTheSamePaneBesideKip() {
        val dock = 320..620
        assertEquals(PreviewBounds(382, 292), previewBounds(dock, 320, 54, 8, 144, 420))
        assertEquals(PreviewBounds(320, 292), previewBounds(dock, 620, 54, 8, 144, 420))
        assertEquals(PreviewBounds(132, 420), previewBounds(70..1070, 70, 54, 8, 144, 420))
        assertNull(previewBounds(dock, 470, 54, 8, 144, 420))
        assertNull(previewBounds(dock, 310, 54, 8, 144, 420))
        assertNull(previewBounds(20..125, 20, 48, 8, 144, 420))
    }

    @Test fun reflowAllowsOnlyBreaksBetweenVerifiedWords() {
        val spoken = " One. Two. 😄 Three! "
        val draft = "Hi" + spoken + "Bye"
        val end = 2 + spoken.length
        val formatted = " One.\nTwo.\n\n😄 Three! "
        fun allowed(change: String) = canReflowPractice(draft, end, end, 2, spoken, change)
        assertTrue(allowed(formatted))
        assertFalse(allowed(" One.\nToo.\n\n😄 Three! "))
        assertFalse(allowed(" One.\nTwo.\n\n😄 Thr\nee! "))
        assertFalse(allowed(" One.Two. 😄 Three! "))
        assertFalse(allowed(" One.\n\n\nTwo. 😄 Three! "))
        assertFalse(allowed(formatted.trim()))
        assertFalse(allowed(formatted + "\n"))
        assertFalse(allowed(spoken))
        assertFalse(canReflowPractice(draft, end, end - 1, 2, spoken, formatted))
        assertFalse(canReflowPractice(draft, end - 1, end - 1, 2, spoken, formatted))
        assertFalse(canReflowPractice(draft, end, end, -1, spoken, formatted))
        assertFalse(canReflowPractice(draft.replace("One", "Two"), end, end, 2, spoken, formatted))
    }
}

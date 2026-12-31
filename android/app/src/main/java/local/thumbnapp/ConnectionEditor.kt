package local.thumbnapp

import android.accessibilityservice.InputMethod.AccessibilityInputConnection

/**
 * Keep coordinates absolute for onUpdateSelection, but retain only the selected
 * range and nearby text. Edits outside this window that don't shift the cursor
 * cannot be detected through surrounding text alone.
 */
internal data class DraftWindow private constructor(
    val start: Int,
    val before: String,
    val selection: String,
    val after: String
) {
    val end get() = start + selection.length

    fun replacing(text: String): DraftWindow? {
        // The complete insertion must fit in the next readback.
        if (text.length > CONTEXT || text.length > Int.MAX_VALUE - start - after.length) return null
        return DraftWindow(start + text.length, (before + text).takeLast(CONTEXT), "", after)
    }

    companion object {
        const val CONTEXT = 1024
        private const val MAX_SELECTION = 2048

        fun from(offset: Int, text: CharSequence, anchor: Int, focus: Int): DraftWindow? {
            if (offset < 0 || text.length > Int.MAX_VALUE - offset) return null
            val left = minOf(anchor, focus)
            val right = maxOf(anchor, focus)
            if (left < 0 || right > text.length || right - left > MAX_SELECTION) return null
            // A clipped left edge must still cover the expected look-behind.
            if (offset > 0 && left < CONTEXT) return null
            return DraftWindow(
                offset + left,
                text.substring(maxOf(0, left - CONTEXT), left),
                text.substring(left, right),
                text.substring(right, right + minOf(CONTEXT, text.length - right))
            )
        }
    }
}

/** The provider must recheck eligibility on each call. */
internal class ConnectionEditor(
    private val connection: () -> AccessibilityInputConnection?,
    private val generation: () -> Long
) : Editor {
    private var revision = 0L
    private var expected: DraftWindow? = null
    private var firstChunk = true
    fun attach(): Boolean {
        firstChunk = true
        expected = read()
        return expected != null
    }
    fun unchanged() = expected != null && read() == expected
    fun format(delta: String, final: Boolean): String = expected?.let {
        formatSpeech(it.before, it.after, delta, firstChunk, final)
    }.orEmpty()
    fun detach() { expected = null }

    private fun read(): DraftWindow? {
        val value = connection()?.getSurroundingText(DraftWindow.CONTEXT, DraftWindow.CONTEXT, 0)
            ?: return null
        return DraftWindow.from(value.offset, value.text, value.selectionStart, value.selectionEnd)
    }

    override fun snapshot(): Target? {
        val draft = expected ?: return null
        return Target(generation(), revision, draft.start, draft.end)
    }

    override fun replaceIfCurrent(expected: Target, text: String): Target? {
        val before = this.expected ?: return null
        if (snapshot() != expected || read() != before) return null
        val connection = connection() ?: return null
        val after = before.replacing(text) ?: return null
        connection.commitText(text, 1, null)
        // The call returns void. Only a matching readback permits another chunk.
        if (read() != after) return null
        this.expected = after
        firstChunk = false
        revision++
        return snapshot()
    }
}

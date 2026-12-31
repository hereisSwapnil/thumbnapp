package app.hereisswapnil.thumbnapp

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

        fun from(
            offset: Int,
            text: CharSequence,
            anchor: Int,
            focus: Int,
            minimumLookBehind: Int = CONTEXT
        ): DraftWindow? {
            if (offset < 0 || text.length > Int.MAX_VALUE - offset) return null
            val left = minOf(anchor, focus)
            val right = maxOf(anchor, focus)
            if (left < 0 || right > text.length || right - left > MAX_SELECTION) return null
            // A clipped left edge must still cover the expected look-behind.
            if (offset > 0 && left < minimumLookBehind) return null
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
    private val generation: () -> Long,
    private val accessibilityDraft: () -> DraftWindow? = { null }
) : Editor {
    private var revision = 0L
    private var expected: DraftWindow? = null
    private var unverified = false
    private var unverifiedPos = 0
    private var unverifiedBefore = ""
    private var firstChunk = true
    private var practice: android.widget.EditText? = null
    fun attach(verified: Boolean, inPractice: Boolean): Boolean {
        detach()
        if (inPractice) practice = AppState.practiceField?.invoke() ?: return false
        else if (connection() == null) return false
        firstChunk = true
        expected = read()
        if (expected == null && (verified || inPractice)) {
            detach()
            return false
        }
        unverified = expected == null
        unverifiedPos = 0
        unverifiedBefore = ""
        return true
    }
    fun unchanged() = unverified || (expected != null && read() == expected)
    fun format(delta: String, final: Boolean): String = expected?.let {
        formatSpeech(it.before, it.after, delta, firstChunk, final)
    } ?: if (unverified) formatSpeech(unverifiedBefore, "", delta, firstChunk, final) else ""
    private val edges = ConfirmedEdges()
    fun confirmed(spans: List<SpeechSpan>, final: Boolean): String? = expected?.let {
        edges.format(it.before, it.after, spans, firstChunk, final)
    }
    fun detach() {
        edges.clear()
        practice = null
        expected = null
        unverified = false
        unverifiedPos = 0
        unverifiedBefore = ""
    }

    private fun read(): DraftWindow? {
        // Practice runs on the service's main thread. Avoid a synchronous IPC
        // round trip back to that same thread and verify the owned field directly.
        practice?.let { field ->
            if (AppState.practiceField?.invoke() !== field ||
                android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.text) >= 0) return null
            return DraftWindow.from(0, field.text, field.selectionStart, field.selectionEnd)
        }
        val connection = connection() ?: return null
        // A few web editors reject the normal 1K/1K request even though they
        // support the same API with a smaller window. Keep reducing the request
        // until we get a valid absolute selection; the readback remains strict.
        for (context in intArrayOf(DraftWindow.CONTEXT, 512, 256, 128, 64, 0)) {
            val value = connection.getSurroundingText(context, context, 0) ?: continue
            DraftWindow.from(
                value.offset, value.text, value.selectionStart, value.selectionEnd,
                minimumLookBehind = context
            )?.let { return it }
        }
        return accessibilityDraft()
    }

    override fun snapshot(): Target? {
        if (unverified) return Target(generation(), revision, unverifiedPos, unverifiedPos)
        val draft = expected ?: return null
        return Target(generation(), revision, draft.start, draft.end)
    }

    override fun replaceIfCurrent(expected: Target, text: String): Target? {
        if (snapshot() != expected) return null
        if (unverified) {
            val connection = connection() ?: return null
            connection.commitText(text, 1, null)
            unverifiedPos += text.length
            unverifiedBefore = (unverifiedBefore + text).takeLast(DraftWindow.CONTEXT)
            firstChunk = false
            revision++
            return snapshot()
        }
        val before = this.expected ?: return null
        if (read() != before) return null
        val after = before.replacing(text) ?: return null
        val field = practice
        if (field != null) {
            field.text.replace(before.start, before.end, text)
            if (field.length() < after.start) return null
            field.setSelection(after.start)
        } else {
            val connection = connection() ?: return null
            connection.commitText(text, 1, null)
        }
        // The call returns void. Only a matching readback permits another chunk.
        if (read() != after) return null
        this.expected = after
        firstChunk = false
        revision++
        return snapshot()
    }
}

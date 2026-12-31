package app.hereisswapnil.thumbnapp

/** No text or Android handles in the target snapshot. */
data class Target(val generation: Long, val revision: Long, val start: Int, val end: Int)

interface Editor {
    fun snapshot(): Target?
    /** Return the verified post-write snapshot, or null on any uncertainty. */
    fun replaceIfCurrent(expected: Target, text: String): Target?
}

/** All calls run on a single editor thread. Only stable, append-only deltas enter here. */
class Dictation(private val editor: Editor) {
    private class Session(val id: Long, var target: Target) {
        var next = 0L
        var finishing = false
    }

    private var generation = 0L
    private var session: Session? = null
    val active get() = session != null

    fun start(): Long? {
        if (active) return null
        val target = editor.snapshot() ?: return null
        session = Session(++generation, target)
        return generation
    }

    fun cancel() { session = null }

    fun stop(id: Long): Boolean {
        val current = session ?: return false
        if (id != current.id || current.finishing) return false
        current.finishing = true
        return true
    }

    fun accept(id: Long, sequence: Long, delta: String, final: Boolean = false) {
        val current = session ?: return
        if (current.id != id || sequence < current.next) return
        if (sequence != current.next || (final && !current.finishing) ||
            current.target != editor.snapshot()) return cancel()

        current.next++ // Consume before dispatch, including an ambiguous write.
        // An empty flush can still separate inserted speech from a following word.
        if (delta.isNotBlank() || (final && delta == " " && current.target.start == current.target.end)) {
            val after = editor.replaceIfCurrent(current.target, delta)
            if (session !== current) return
            if (after == null || after.generation != current.target.generation ||
                after.revision <= current.target.revision || after.start != after.end ||
                after.start != current.target.start + delta.length) return cancel()
            current.target = after
        }
        if (final) cancel()
    }
}

private const val OPENING = "([{“‘"
private const val CLOSING = ",.!?:;%)]}”’…"
private const val SENTENCE_END = ".!?…"

internal fun samplePrefix(text: CharSequence, cursor: Int): String {
    val before = text.getOrNull(cursor - 1) ?: return ""
    return if (before.isWhitespace() || before in OPENING) "" else " "
}

internal fun needsSeparator(before: CharSequence, next: String): Boolean {
    if (next.isEmpty() || next.first() in CLOSING || next.first() == '\'') return false
    return samplePrefix(before, before.length).isNotEmpty()
}

// Only lower common function words when a new recording continues a draft.
// Keep model capitalization for names, acronyms, "I" and ambiguous words.
private val continuations = setOf(
    "A", "An", "The", "And", "Or", "But", "To", "For", "Of", "With", "In", "On",
    "At", "From", "That", "This", "These", "Those", "My", "Your", "Our", "Their"
)

internal fun formatSpeech(before: String, after: String, delta: String, first: Boolean, final: Boolean): String {
    val rightWord = after.firstOrNull()?.isLetterOrDigit() == true
    var text = delta.trim()
    if (text.isEmpty()) return if (final && !first && rightWord) " " else ""

    // Preserve punctuation already present just beyond the selection.
    if (final && after.isNotEmpty() && text.last() in SENTENCE_END && after.first() in SENTENCE_END) {
        text = text.dropLast(1)
        if (text.isEmpty()) return ""
    }
    val left = before.trimEnd(' ', '\t', '”', '’', ')', ']', '}').lastOrNull()
    val atStart = left == null || left == '\n' || left in SENTENCE_END
    if (atStart && text.first().isLowerCase() && text.getOrNull(1)?.isUpperCase() != true) {
        text = text.replaceFirstChar { it.uppercaseChar() }
    } else if (first && !atStart && text.takeWhile { it.isLetter() } in continuations) {
        text = text.replaceFirstChar { it.lowercaseChar() }
    }
    return buildString {
        if (needsSeparator(before, text)) append(' ')
        append(text)
        if (final && rightWord) append(' ')
    }
}

/** Keep the recognizer's exact spelling and joins. Only adapt the two draft edges. */
internal fun confirmedText(
    before: String, after: String, spans: List<SpeechSpan>, first: Boolean, final: Boolean
): String {
    val text = buildString {
        for (span in spans) {
            if (span.text.isEmpty()) continue
            val separate = when {
                span.join -> false
                isNotEmpty() -> true
                first -> needsSeparator(before, span.text)
                else -> true
            }
            if (separate) append(' ')
            append(span.text)
        }
    }
    if (!final) return text
    if (text.isEmpty() && first) return ""
    if (after.firstOrNull()?.isLetterOrDigit() == true) return "$text "
    if (text.isNotEmpty() && text.last() in SENTENCE_END && after.isNotEmpty() &&
        after.first() in SENTENCE_END && !text.endsWith("...")) return text.dropLast(1)
    return text
}

/** Split before dispatch so an unsplittable token cannot leave a half-written batch. */
internal fun verifiedChunks(text: String): List<String>? {
    val chunks = mutableListOf<String>()
    var start = 0
    while (text.length - start > DraftWindow.CONTEXT) {
        var end = start + DraftWindow.CONTEXT
        while (end > start && !text[end].isWhitespace()) end--
        if (end <= start || text.substring(start, end).isBlank()) return null
        chunks += text.substring(start, end)
        start = end
    }
    chunks += text.substring(start)
    return chunks
}

/** A period already right of the cursor may belong to this phrase or a later one.
 * Defer only the conflicting mark until another commit or Stop resolves it. */
internal class ConfirmedEdges {
    private var pending = ""
    fun clear() { pending = "" }

    fun format(before: String, after: String, spans: List<SpeechSpan>, first: Boolean, final: Boolean): String {
        val prefix = if (spans.isNotEmpty()) pending else ""
        if (final || spans.isNotEmpty()) clear()
        val text = confirmedText(before, after, spans, first, final)
        if (!final && text.isNotEmpty() && text.last() in SENTENCE_END &&
            after.isNotEmpty() && after.first() in SENTENCE_END && !text.endsWith("...")) {
            pending = text.takeLast(1)
            return prefix + text.dropLast(1)
        }
        return prefix + text
    }
}

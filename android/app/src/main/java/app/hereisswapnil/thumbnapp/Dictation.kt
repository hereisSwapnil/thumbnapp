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

/** Holds TinyASR output until a complete sentence or the final flush. */
internal class SentenceBuffer {
    private val pending = StringBuilder()
    private val abbreviations = setOf("Mr", "Mrs", "Ms", "Dr", "Prof", "Sr", "Jr", "St", "vs", "etc", "e.g", "i.e")

    fun append(delta: String, final: Boolean = false): List<String> {
        if (delta.isNotEmpty()) pending.append(delta)
        val complete = mutableListOf<String>()
        while (true) {
            val end = boundary(pending)
            if (end < 0) break
            complete += pending.substring(0, end)
            pending.delete(0, end)
            while (pending.firstOrNull()?.isWhitespace() == true) pending.deleteCharAt(0)
        }
        if (final && pending.isNotBlank()) {
            complete += pending.toString()
            pending.setLength(0)
        } else if (final) {
            pending.setLength(0)
        }
        return complete
    }

    fun clear() = pending.setLength(0)

    private fun boundary(text: CharSequence): Int {
        for (i in text.indices) {
            val mark = text[i]
            if (mark !in ".!?" || i > 0 && text[i - 1] == '.') continue
            if (mark == '.' && i > 0 && i + 1 < text.length &&
                text[i - 1].isDigit() && text[i + 1].isDigit()) continue
            if (mark == '.' && precedingWord(text, i) in abbreviations) continue
            var next = i + 1
            while (next < text.length && text[next] in "\"”’)]}") next++
            if (next == text.length) return i + 1
            if (!text[next].isWhitespace()) continue
            while (next < text.length && text[next].isWhitespace()) next++
            if (next == text.length || text[next].isUpperCase() || text[next].isDigit()) return i + 1
        }
        return -1
    }

    private fun precedingWord(text: CharSequence, end: Int): String {
        var start = end
        while (start > 0 && !text[start - 1].isWhitespace()) start--
        return text.substring(start, end)
    }
}

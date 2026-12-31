package app.hereisswapnil.thumbnapp

/** Native times are in seconds. A joined word attaches directly to the preceding word. */
internal data class SpeechWord(val text: String, val join: Boolean, val start: Double, val end: Double)

internal sealed interface SpeechEvent {
    data class Partial(val open: List<SpeechWord>, val tail: List<SpeechWord>) : SpeechEvent
    data class Commit(val words: List<SpeechWord>) : SpeechEvent
    data class EndOfTurn(val at: Double, val probability: Double) : SpeechEvent
    data class Replace(val words: List<SpeechWord>) : SpeechEvent
}

/** One push may yield several commits and then another partial. Finish may yield no events. */
internal data class SpeechBatch(val events: List<SpeechEvent>, val final: Boolean = false)

internal data class SpeechSpan(val text: String, val join: Boolean = false)

internal data class TranscriptUpdate(
    val commits: List<SpeechSpan>,
    val open: String,
    val tail: String,
    /** Whole recording, including this batch's commits. Only an owned draft can apply this. */
    val replacement: String?,
    val final: Boolean
)

/**
 * Each recording owns its preview. Its editor owns the frozen prefix, so even an hours-long
 * session does not require copying the entire transcript on each partial.
 */
internal class WebTranscript {
    private var open = ""
    private var tail = ""
    private var finished = false

    fun reset() {
        clearPreview()
        finished = false
    }

    private fun clearPreview() {
        open = ""
        tail = ""
    }

    fun consume(batch: SpeechBatch): TranscriptUpdate {
        if (finished) return TranscriptUpdate(emptyList(), "", "", null, false)
        val commits = mutableListOf<SpeechSpan>()
        var replacement: String? = null
        for (event in batch.events) {
            when (event) {
                is SpeechEvent.Partial -> {
                    open = render(event.open)
                    tail = render(event.tail, open.isNotEmpty())
                }
                is SpeechEvent.Commit -> {
                    val first = event.words.firstOrNull()
                    if (first != null) commits.add(SpeechSpan(render(event.words), first.join))
                    clearPreview()
                }
                is SpeechEvent.Replace -> {
                    // TinyPar emits one complete recording at the end of finish().
                    replacement = render(event.words)
                    clearPreview()
                }
                is SpeechEvent.EndOfTurn -> Unit // A pause alone never freezes a word.
            }
        }
        if (batch.final) {
            clearPreview()
            finished = true
        }
        return TranscriptUpdate(commits, open, tail, replacement, batch.final)
    }

    private fun render(words: List<SpeechWord>, followsOpen: Boolean = false) = buildString {
        for (word in words) {
            val breakToken = word.text == "\n" || word.text == "\n\n"
            if ((isNotEmpty() || followsOpen) && !word.join && !breakToken) append(' ')
            append(word.text)
        }
    }
}

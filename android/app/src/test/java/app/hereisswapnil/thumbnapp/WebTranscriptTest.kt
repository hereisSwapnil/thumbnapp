package app.hereisswapnil.thumbnapp

import org.junit.Assert.*
import org.junit.Test

class WebTranscriptTest {
    private val transcript = WebTranscript()

    private fun word(text: String, join: Boolean = false) = SpeechWord(text, join, 0.0, 0.3)
    private fun words(text: String) = if (text.isEmpty()) emptyList() else text.split(' ').map { word(it) }
    private fun partial(open: String, tail: String = "") = SpeechEvent.Partial(words(open), words(tail))
    private fun commit(text: String) = SpeechEvent.Commit(words(text))
    private fun consume(vararg events: SpeechEvent, final: Boolean = false) =
        transcript.consume(SpeechBatch(events.toList(), final))

    @Test fun lateCorrectionsSupersedeRepeatedOpenWords() {
        for ((early, confirmed) in listOf(
            "Hello Sam are you there" to "Hello, Sam are you there?",
            "Call John after the meeting" to "Call Jon after the meeting.",
            "We can leave now thanks" to "We can leave. Now thanks.",
            "Note book a test" to "Notebook a test.",
            "Somewhere we go" to "Some where. We go.",
            "Go go go" to "Go, go, go!"
        )) {
            repeat(2) {
                val update = consume(partial(early))
                assertTrue(update.commits.isEmpty())
                assertEquals(early, update.open)
            }
            val update = consume(commit(confirmed))
            assertEquals(listOf(SpeechSpan(confirmed)), update.commits)
            assertEquals("", update.open + update.tail)
        }
    }

    @Test fun commitOnlyUsesItsOwnWordsAndLeavesNextPreviewRevisable() {
        consume(partial("Good morning. Shall we", "leave?"))
        val update = consume(commit("Good morning."), partial("Should we", "leave?"))
        assertEquals(listOf(SpeechSpan("Good morning.")), update.commits)
        assertEquals("Should we", update.open)
        assertEquals(" leave?", update.tail)
        assertEquals(listOf(SpeechSpan("Shall we leave?")), consume(commit("Shall we leave?")).commits)
    }

    @Test fun commitsAndJoinFlagsRetainBatchOrder() {
        val update = consume(
            commit("She paid 3"),
            SpeechEvent.Commit(listOf(word(".14", join = true), word("today."))),
            commit("Thanks!"),
            partial("", "Next")
        )
        assertEquals(listOf(SpeechSpan("She paid 3"), SpeechSpan(".14 today.", true), SpeechSpan("Thanks!")), update.commits)
        assertEquals("Next", update.tail)
        val preview = consume(SpeechEvent.Partial(words("I"), listOf(word("'m", true), word("here"))))
        assertEquals("I'm here", preview.open + preview.tail)
    }

    @Test fun pauseIsAdvisoryAndEmptyPartialClearsBothRegions() {
        consume(partial("Maybe...", "then"))
        for (probability in listOf(0.1, 0.9)) {
            val update = consume(SpeechEvent.EndOfTurn(1.4, probability))
            assertEquals("Maybe... then", update.open + update.tail)
            assertTrue(update.commits.isEmpty())
        }
        val clear = consume(partial(""))
        assertEquals("", clear.open + clear.tail)
        assertEquals("Maybe tomorrow.", consume(commit("Maybe tomorrow.")).commits.single().text)
    }

    @Test fun finishMayOnlyClearPreviewAndCannotReplayAfterward() {
        consume(partial("Tentative", "tail"))
        val done = consume(final = true)
        assertTrue(done.final)
        assertEquals("", done.open + done.tail)
        assertTrue(done.commits.isEmpty())
        val stale = consume(commit("Late"), final = true)
        assertFalse(stale.final)
        assertTrue(stale.commits.isEmpty())
        transcript.reset()
        assertEquals("Fresh.", consume(commit("Fresh."), final = true).commits.single().text)
    }

    @Test fun paragraphReplacementIsSeparateFromNewCommits() {
        consume(commit("One."))
        val replacement = SpeechEvent.Replace(listOf(
            word("One."), word("\n\n", true), word("Two.", true), word("\n", true), word("Three.", true)
        ))
        val update = consume(commit("Two. Three."), replacement, final = true)
        assertTrue(update.final)
        assertEquals(listOf(SpeechSpan("Two. Three.")), update.commits)
        assertEquals("One.\n\nTwo.\nThree.", update.replacement)
        assertEquals("", update.open + update.tail)
    }

    @Test fun absentGreetingDoesNotLeakFromThePreviewIntoTheNativeCommit() {
        // Fast Aman fixture. Early-write mode may preserve this greeting, while web parity
        // must follow the exact commit even when the recognizer omitted spoken words.
        repeat(2) { consume(partial("Thanks for calling. I will get back to you soon.")) }
        val update = consume(commit("I will get back to you soon."), final = true)
        assertEquals(listOf(SpeechSpan("I will get back to you soon.")), update.commits)
    }

    @Test fun punctuationWaitsForCommit() {
        assertTrue(consume(partial("Hey,"), partial("Hey, what's")).commits.isEmpty())
        assertEquals("Hey, what's up?", consume(commit("Hey, what's up?")).commits.single().text)
        assertEquals("Unfinished thought", consume(commit("Unfinished thought"), final = true).commits.single().text)
    }

    @Test fun ellipsisCanDisappear() {
        assertTrue(consume(partial("I was thinking...")).commits.isEmpty())
        assertEquals("I was thinking maybe tomorrow.",
            consume(commit("I was thinking maybe tomorrow.")).commits.single().text)
    }

    @Test fun decimalsAndTitlesDoNotSplit() {
        val text = "Dr. Rao has 3.14 points. Next."
        assertEquals(text, consume(commit(text)).commits.single().text)
    }
}

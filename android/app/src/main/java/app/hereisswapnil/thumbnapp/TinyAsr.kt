package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import org.json.JSONArray
import java.security.MessageDigest

/** All native operations for one instance run on a single worker thread. */
class TinyAsr(assets: AssetManager) : AutoCloseable {
    private external fun load(assets: AssetManager): Long
    private external fun unload(model: Long)
    private external fun open(model: Long, beam: Int, context: ByteArray?, bias: Float): Long
    private external fun feed(session: Long, samples: ShortArray?): ByteArray?
    private external fun close(session: Long)

    private var model = 0L
    init {
        System.loadLibrary("kip_asr")
        fun verify(name: String, digest: String) {
            val sha = MessageDigest.getInstance("SHA-256")
            assets.open(name).use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    sha.update(buffer, 0, count)
                }
            }
            check(sha.digest().joinToString("") { "%02x".format(it) } == digest)
        }
        verify("en-ru-uk.tzf", "78ab8bfdf294829dcc804ec9403283bb9ce4e69483ea59812c49ea5934b7ee69")
        verify("silero_vad.onnx", "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31")
        model = load(assets)
        check(model != 0L)
    }

    data class Output(val text: String, val final: Boolean, val sentenceFinal: Boolean)

    inner class Stream(
        beam: Int = 2,
        vocabulary: String = "",
        bias: Float = 3f,
        private val observe: ((JSONArray) -> Unit)? = null
    ) : AutoCloseable {
        init { require(beam in 1..6 && vocabulary.length <= 1024 && '\u0000' !in vocabulary) }
        private var handle = open(model, beam, vocabulary.takeIf { it.isNotBlank() }?.encodeToByteArray(), bias)
            .also { check(it != 0L) }
        private var finished = false

        private val transcript = StreamingTranscript()

        fun push(samples: ShortArray?): String {
            return pushDetailed(samples).text
        }

        fun pushDetailed(samples: ShortArray?): Output {
            check(handle != 0L && !finished)
            finished = samples == null
            val bytes = checkNotNull(feed(handle, samples))
            if (bytes.size == 2 && bytes[0].toInt() == 91 && bytes[1].toInt() == 93) {
                return Output("", samples == null, false)
            }
            val events = JSONArray(bytes.decodeToString())
            observe?.invoke(events)
            var sentenceFinal = false
            for (i in 0 until events.length()) {
                if (events.getJSONObject(i).getString("type") == "commit") sentenceFinal = true
            }
            return Output(transcript.consume(events), samples == null, sentenceFinal)
        }

        override fun close() {
            if (handle != 0L) close(handle)
            handle = 0
        }
    }

    override fun close() {
        if (model != 0L) unload(model)
        model = 0
    }
}

/** Tracks the portion of the unfinished region already sent to the editor. */
internal class StreamingTranscript(private val adaptive: Boolean = true) {
    private var pauseAt = Double.NEGATIVE_INFINITY
    private var unfinished = false
    private data class Word(val text: String, val join: Boolean, val start: Double, val end: Double) {
        // Punctuation and casing frequently change when a sentence is frozen.
        val key = text.trim { !it.isLetterOrDigit() }.ifEmpty { text }
        fun matches(other: Word) = key.equals(other.key, ignoreCase = true)
    }

    private fun JSONArray.words() = List(length()) { i ->
        val w = getJSONObject(i)
        Word(w.getString("text"), w.optBoolean("join"), w.getDouble("start"), w.getDouble("end"))
    }

    private var previous = emptyList<Word>()
    private var previousRefined = 0
    private val issued = mutableListOf<Word>()

    private fun advance(words: List<Word>, finalRegion: Boolean, refined: Int = words.size): List<Word> {
        var skip = 0
        while (skip < minOf(words.size, issued.size) && words[skip].matches(issued[skip])) skip++

        // A late mark can still be appended if it belongs to the last word
        // written. Earlier words are never edited. Ignore provisional ellipses.
        var mark: Word? = null
        if (skip > 0 && skip == issued.size) {
            val latest = words[skip - 1]
            val old = issued.last()
            val suffix = latest.text.drop(old.text.length)
            if (suffix.length == 1 && suffix[0] in ",.!?;:" &&
                latest.text.startsWith(old.text, ignoreCase = true) &&
                (finalRegion || (skip <= refined && previous.getOrNull(skip - 1)?.text == latest.text))) {
                mark = latest.copy(text = suffix, join = true)
                issued[skip - 1] = latest
            }
        }

        if (finalRegion) {
            // A commit may freeze only the first sentence of an already displayed
            // partial. Consume both lists independently on splits and merges. A
            // short next word must not be discarded by a fixed timing tolerance.
            var consumed = skip
            if (skip < words.size && skip < issued.size) {
                while (skip < words.size && words[skip].midpoint < issued.last().end) skip++
                while (consumed < issued.size && issued[consumed].midpoint < words.last().end) consumed++
            }
            issued.subList(0, consumed).clear()
            // Keep evidence for the following sentence when the cut is exact.
            previous = if (words.size <= previous.size && words.indices.all { words[it].matches(previous[it]) }) {
                previous.drop(words.size)
            } else emptyList()
            previousRefined = (previousRefined - words.size).coerceIn(0, previous.size)
            val delta = words.subList(skip, words.size)
            return if (mark == null) delta else listOf(mark) + delta
        }

        // Require agreement on the new words, even if punctuation changed in
        // the prefix. Keep the newest word private until it has a successor.
        val prior = previous
        val confirmed = minOf(previousRefined, refined)
        previousRefined = refined
        previous = words
        if (skip != issued.size || skip >= prior.size || skip >= words.lastIndex) return listOfNotNull(mark)
        if (issued.indices.any { !prior[it].matches(issued[it]) }) return listOfNotNull(mark)
        // Release the first refined word quickly. Later words need agreement
        // across refined hypotheses and room for a split or merge.
        val newest = words.last().end
        val paused = newest <= pauseAt
        // Release the entire agreed sentence together, including short words
        // before its mark. Otherwise a later decode can drop half a greeting.
        val boundary = (skip until minOf(refined, prior.size, words.lastIndex)).firstOrNull { i ->
            val text = words[i].text
            text == prior[i].text && !text.endsWith("...") &&
                text.lastOrNull()?.let { it in ".?!" } == true &&
                words[i + 1].text.firstOrNull()?.isUpperCase() == true
        } ?: -1
        fun ready(i: Int): Boolean {
            if (!adaptive) return true
            if (words[i].text.endsWith("...")) return false
            if (paused && unfinished && i >= words.lastIndex - 1) return false
            if (i <= boundary) return true
            if (i == 0) return refined > 0
            return i < confirmed && (i < refined - 2 || newest - words[i].end >= 0.8)
        }
        var stable = skip
        while (stable < minOf(prior.size, words.lastIndex) && ready(stable) &&
            prior[stable].text == words[stable].text &&
            prior[stable].join == words[stable].join) stable++
        val delta = words.subList(skip, stable)
        issued.addAll(delta)
        return if (mark == null) delta else listOf(mark) + delta
    }

    private val Word.midpoint get() = (start + end) / 2

    fun consume(events: JSONArray): String {
        return buildString {
            for (i in 0 until events.length()) {
                val event = events.getJSONObject(i)
                val delta = when (event.getString("type")) {
                    "eou" -> {
                        pauseAt = event.getDouble("at")
                        unfinished = event.getDouble("p") <= 0.5
                        continue
                    }
                    "partial" -> {
                        val open = event.getJSONArray("open").words()
                        val words = open + event.getJSONArray("tail").words()
                        advance(words, false, if (adaptive) open.size else words.size)
                    }
                    "commit" -> {
                        advance(event.getJSONArray("words").words(), true)
                    }
                    else -> error("Unexpected TinyASR event")
                }
                for (word in delta) {
                    if (!word.join && needsSeparator(this, word.text)) append(' ')
                    append(word.text)
                }
            }
        }
    }
}

package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import org.json.JSONArray
import java.security.MessageDigest

/** All native operations for one instance run on a single worker thread. */
internal class TinyAsr(private val assets: AssetManager) : AutoCloseable {
    private external fun load(assets: AssetManager, pack: String, verifiedPara: Boolean): Long
    private external fun unload(model: Long)
    private external fun loadLid(assets: AssetManager): Long
    private external fun unloadLid(model: Long)
    private external fun detect(lid: Long, audio: ShortArray): ByteArray?
    private external fun open(model: Long, language: String, beam: Int, context: ByteArray?, bias: Float,
                              paragraphs: Boolean, accelerated: Boolean): Long
    private external fun feed(session: Long, samples: ShortArray?): ByteArray?
    private external fun close(session: Long)

    private var modelHandle = 0L
    private var modelLanguage: Language? = null
    private var lid = 0L
    private var verifiedParaAvailable = false
    init {
        System.loadLibrary("kip_asr")
        fun verified(name: String, digest: String): Boolean {
            val sha = MessageDigest.getInstance("SHA-256")
            assets.open(name).use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    sha.update(buffer, 0, count)
                }
            }
            return sha.digest().joinToString("") { "%02x".format(it) } == digest
        }
        check(verified("en-ru-uk.tzf", "78ab8bfdf294829dcc804ec9403283bb9ce4e69483ea59812c49ea5934b7ee69"))
        check(verified("hi-mr-ur.tzf", "8b936c34c4aa1857425c016e5e304db87419129d3509835fd539ade5ddd4a133"))
        check(verified("tinylid.bin", "fd4535843d26625a3267b5ca269e145007c62188da718672930bb409653e64bc"))
        check(verified("silero_vad.onnx", "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31"))
        val verifiedPara = try {
            verified("tinypar.tpar", "0a1d94dd4580a67ba3a38946ff66681e2640bf02e411604410a12b6103896ac9")
        } catch (_: java.io.IOException) { false }
        verifiedParaAvailable = verifiedPara
        lid = loadLid(assets)
        check(lid != 0L)
    }

    val currentLanguage get() = modelLanguage ?: Language.ENGLISH

    private fun model(language: Language): Long {
        if (modelLanguage != language) {
            if (modelHandle != 0L) unload(modelHandle)
            modelHandle = 0L
            modelLanguage = null
            modelHandle = load(assets, language.model, language == Language.ENGLISH && verifiedParaAvailable)
                .also { check(it != 0L) }
            modelLanguage = language
        }
        return modelHandle
    }

    internal fun detect(audio: ShortArray): Pair<String, Float>? {
        val bytes = detect(lid, audio)?.decodeToString() ?: return null
        val parts = bytes.split('|', limit = 2)
        return parts.getOrNull(0)?.let { code -> parts.getOrNull(1)?.toFloatOrNull()?.let { code to it } }
    }

    inner class Stream(
        beam: Int = 2,
        vocabulary: String = "",
        bias: Float = 3f,
        paragraphs: Boolean = false,
        accelerated: Boolean = true,
        language: Language = Language.ENGLISH,
        private val observe: ((JSONArray) -> Unit)? = null
    ) : AutoCloseable {
        init { require(beam in 1..6 && vocabulary.length <= 1024 && '\u0000' !in vocabulary) }
        private var handle = open(model(language), language.code, beam, vocabulary.takeIf { it.isNotBlank() }?.encodeToByteArray(),
            bias, paragraphs, accelerated)
            .also { check(it != 0L) }
        private var finished = false

        private val transcript = StreamingTranscript()

        fun push(samples: ShortArray?): String {
            return transcript.consume(pushBatch(samples).events)
        }

        internal fun pushBatch(samples: ShortArray?): SpeechBatch {
            check(handle != 0L && !finished)
            finished = samples == null
            val bytes = checkNotNull(feed(handle, samples))
            if (bytes.size == 2 && bytes[0].toInt() == 91 && bytes[1].toInt() == 93) {
                return SpeechBatch(emptyList(), finished)
            }
            val events = JSONArray(bytes.decodeToString())
            observe?.invoke(events)
            return SpeechBatch(events.speechEvents(), finished)
        }

        override fun close() {
            if (handle != 0L) close(handle)
            handle = 0
        }
    }

    override fun close() {
        if (modelHandle != 0L) unload(modelHandle)
        modelHandle = 0
        modelLanguage = null
        if (lid != 0L) unloadLid(lid)
        lid = 0
    }
}

private fun JSONArray.words() = List(length()) { i ->
    val w = getJSONObject(i)
    SpeechWord(w.getString("text"), w.optBoolean("join"), w.getDouble("start"), w.getDouble("end"))
}

internal fun JSONArray.speechEvents() = List(length()) { i ->
    val event = getJSONObject(i)
    when (event.getString("type")) {
        "partial" -> SpeechEvent.Partial(event.getJSONArray("open").words(), event.getJSONArray("tail").words())
        "commit" -> SpeechEvent.Commit(event.getJSONArray("words").words())
        "replace" -> SpeechEvent.Replace(event.getJSONArray("words").words())
        "eou" -> SpeechEvent.EndOfTurn(event.getDouble("at"), event.getDouble("p"))
        else -> error("Unexpected TinyASR event")
    }
}

/** Tracks the portion of the unfinished region already sent to the editor in early-write mode. */
internal class StreamingTranscript(private val adaptive: Boolean = true) {
    private var pauseAt = Double.NEGATIVE_INFINITY
    private var unfinished = false

    // Punctuation and casing frequently change when a sentence is frozen.
    private val SpeechWord.key get() = text.trim { !it.isLetterOrDigit() }.ifEmpty { text }
    private fun SpeechWord.matches(other: SpeechWord) = key.equals(other.key, ignoreCase = true)

    private var previous = emptyList<SpeechWord>()
    private var previousRefined = 0
    private val issued = mutableListOf<SpeechWord>()

    private fun advance(words: List<SpeechWord>, finalRegion: Boolean, refined: Int = words.size): List<SpeechWord> {
        var skip = 0
        while (skip < minOf(words.size, issued.size) && words[skip].matches(issued[skip])) skip++

        // A late mark can still be appended if it belongs to the last word
        // written. Earlier words are never edited. Ignore provisional ellipses.
        var mark: SpeechWord? = null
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

    private val SpeechWord.midpoint get() = (start + end) / 2

    fun consume(events: JSONArray): String = consume(events.speechEvents())

    fun consume(events: List<SpeechEvent>): String {
        return buildString {
            for (event in events) {
                val delta = when (event) {
                    is SpeechEvent.EndOfTurn -> {
                        pauseAt = event.at
                        unfinished = event.probability <= 0.5
                        continue
                    }
                    is SpeechEvent.Partial -> {
                        val words = event.open + event.tail
                        advance(words, false, if (adaptive) event.open.size else words.size)
                    }
                    is SpeechEvent.Commit -> advance(event.words, true)
                    is SpeechEvent.Replace -> continue // An early write must never be duplicated.
                }
                for (word in delta) {
                    if (!word.join && needsSeparator(this, word.text)) append(' ')
                    append(word.text)
                }
            }
        }
    }
}

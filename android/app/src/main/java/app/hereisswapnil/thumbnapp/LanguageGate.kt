package app.hereisswapnil.thumbnapp

/** Languages supported by the automatic dictation mode. */
internal enum class Language(val code: String, val model: String) {
    ENGLISH("en", "en-ru-uk.tzf"),
    HINDI("hi", "hi-mr-ur.tzf");

    companion object {
        fun fromCode(code: String) = entries.firstOrNull { it.code == code }
    }
}

/** A rolling three-second replay window. Silence never exhausts the retries. */
internal class LanguageGate(private val fallback: Language = Language.ENGLISH) {
    private val buffered = ArrayDeque<ShortArray>()
    private var samples = 0
    private var untilCheck = 16000
    private var candidate: Language? = null
    var language: Language? = null
        private set
    val shouldCheckLanguage get() = language == null && untilCheck <= 0

    private var sinceWords = 0
    val mustResolve get() = sinceWords >= 32000

    fun offer(frame: ShortArray, hasWords: Boolean = false) {
        if (hasWords || sinceWords > 0) sinceWords += frame.size
        check(language == null)
        buffered.addLast(frame.copyOf())
        samples += frame.size
        untilCheck -= frame.size
        while (samples > 48000) {
            val old = buffered.removeFirst()
            samples -= old.size
            old.fill(0)
        }
    }

    fun snapshot(): ShortArray {
        val audio = ShortArray(samples)
        var offset = 0
        for (frame in buffered) {
            frame.copyInto(audio, offset)
            offset += frame.size
        }
        return audio
    }

    fun acceptDetection(code: String, probability: Float) {
        if (language != null) return
        untilCheck = 16000
        val result = Language.fromCode(code) ?: return
        if (probability !in .10f..1f) return
        if (probability >= .70f || candidate != null) language = result
        candidate = result
    }

    fun finish(): List<ShortArray> {
        if (language == null) language = candidate ?: fallback
        val replay = buffered.toList()
        buffered.clear()
        samples = 0
        return replay
    }

    fun cancel() {
        buffered.forEach { it.fill(0) }
        buffered.clear()
        samples = 0
    }
}

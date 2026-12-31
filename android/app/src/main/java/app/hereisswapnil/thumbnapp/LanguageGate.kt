package app.hereisswapnil.thumbnapp

/** Languages supported by the automatic dictation mode. */
internal enum class Language(val code: String, val model: String) {
    ENGLISH("en", "en-ru-uk.tzf"),
    HINDI("hi", "hi-mr-ur.tzf");

    companion object {
        fun fromCode(code: String) = entries.firstOrNull { it.code == code }
    }
}

/**
 * Holds the beginning of a recording until a language is selected. No audio
 * escapes this object except through the replay list returned by select/finish.
 */
internal class LanguageGate(
    private val checks: IntArray = intArrayOf(16_000, 32_000, 80_000),
    private val thresholds: FloatArray = floatArrayOf(0.70f, 0.62f, 0.55f)
) {
    init { require(checks.size == thresholds.size && checks.indices.drop(1).all { checks[it - 1] < checks[it] }) }

    private val buffered = ArrayList<ShortArray>()
    private var bufferedSamples = 0
    private var checkIndex = 0
    private var lastCandidate: Language? = null
    private var lastProbability = 0f
    var language: Language? = null
        private set

    val hasBufferedAudio get() = buffered.isNotEmpty()
    val shouldCheckLanguage get() = language == null && checkIndex < checks.size && bufferedSamples >= checks[checkIndex]
    val currentThreshold get() = thresholds.getOrElse(checkIndex) { thresholds.last() }
    val speechSamples get() = bufferedSamples

    fun snapshot(): ShortArray {
        val audio = ShortArray(bufferedSamples)
        var offset = 0
        buffered.forEach { frame ->
            frame.copyInto(audio, offset)
            offset += frame.size
        }
        return audio
    }

    fun offer(frame: ShortArray): List<ShortArray>? {
        language?.let { return listOf(frame) }
        buffered += frame.copyOf()
        bufferedSamples += frame.size
        return null
    }

    fun acceptDetection(code: String, probability: Float): List<ShortArray>? {
        if (language != null) return null
        val selected = Language.fromCode(code)
        if (selected != null && probability > lastProbability) {
            lastCandidate = selected
            lastProbability = probability
        }
        val confident = selected != null && probability >= currentThreshold
        if (!confident) {
            checkIndex = (checkIndex + 1).coerceAtMost(checks.size)
            return null
        }
        return select(selected!!)
    }

    fun select(selected: Language): List<ShortArray> {
        if (language != null) return emptyList()
        language = selected
        val replay = buffered.toList()
        buffered.clear()
        bufferedSamples = 0
        return replay
    }

    fun finish(): List<ShortArray> {
        if (language == null) return select(if (lastProbability >= 0.10f) lastCandidate ?: Language.ENGLISH else Language.ENGLISH)
        return emptyList()
    }

    fun cancel() {
        buffered.forEach { it.fill(0) }
        buffered.clear()
        bufferedSamples = 0
        language = null
        checkIndex = 0
        lastCandidate = null
        lastProbability = 0f
    }
}

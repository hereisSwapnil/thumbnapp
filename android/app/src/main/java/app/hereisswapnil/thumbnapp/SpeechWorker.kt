package app.hereisswapnil.thumbnapp

import android.content.res.AssetManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors

/** Native model and stream handles never leave this executor. */
internal class SpeechWorker(assets: AssetManager) : AutoCloseable {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var model: TinyAsr? = null
    @Volatile var failed = false
        private set
    val ready get() = model != null

    init {
        worker.execute {
            try { model = TinyAsr(assets) }
            catch (_: Exception) { failed = true }
            catch (_: LinkageError) { failed = true }
        }
    }

    inner class Input(
        private val commit: (String, Boolean) -> Unit,
        private val vocabulary: String = "",
        private val onBatch: ((SpeechBatch) -> Unit)? = null,
        private val paragraphs: Boolean = false,
        private val accelerated: Boolean = true,
        private val beam: Int = if (onBatch != null && vocabulary.isBlank()) 1 else 2,
        private val autoLanguage: Boolean = true,
        private val failure: () -> Unit
    ) {
        // Leave one slot for the final marker even at the 150-frame limit.
        private val frames = ArrayBlockingQueue<ShortArray>(151)
        private val reusable = ArrayBlockingQueue<ShortArray>(16)
        private val end = ShortArray(0)
        private var pending: ShortArray? = null
        private var filled = 0
        @Volatile private var cancelled = false
        private var finishing = false

        init {
            require(!paragraphs || onBatch != null)
            worker.execute { decode() }
        }

        @Synchronized fun offer(samples: ShortArray, count: Int): Boolean {
            if (cancelled || finishing) return false
            // Nonblocking reads often return less than 20 ms. TinyASR consumes
            // 40 ms internally, so combining these doesn't delay a decode step.
            var offset = 0
            while (offset < count) {
                if (frames.remainingCapacity() <= 1) {
                    cancel()
                    return false
                }
                val buffer = pending ?: reusable.poll() ?: ShortArray(320)
                val size = minOf(count - offset, buffer.size - filled)
                samples.copyInto(buffer, filled, offset, offset + size)
                offset += size
                filled += size
                if (filled == buffer.size) {
                    frames.add(buffer)
                    pending = null
                    filled = 0
                } else pending = buffer
            }
            return true
        }

        /** Called only after AudioRecord releases and no more frames can arrive. */
        @Synchronized fun finish() {
            if (cancelled || finishing) return
            finishing = true
            pending?.let {
                // The final short read must contain no padding or stale samples.
                frames.add(it.copyOf(filled))
                it.fill(0)
                pending = null
                filled = 0
            }
            if (!frames.offer(end)) {
                cancel()
                failure()
            }
        }

        @Synchronized fun cancel() {
            if (cancelled) return
            cancelled = true
            main.removeCallbacksAndMessages(this)
            pending?.fill(0)
            pending = null
            filled = 0
            while (true) (frames.poll() ?: break).fill(0)
            frames.offer(end)
        }

        private fun deliver(callback: () -> Unit) {
            main.postDelayed({ if (!cancelled) callback() }, this, 0L)
        }

        private fun decode() {
            if (cancelled) return
            val initial = if (autoLanguage) model?.currentLanguage ?: Language.ENGLISH else Language.ENGLISH
            val gate = LanguageGate(initial)
            var stream: TinyAsr.Stream? = null
            try {
                val engine = checkNotNull(model)
                fun open(language: Language) = engine.Stream(
                    language = language, beam = beam, vocabulary = vocabulary,
                    paragraphs = paragraphs, accelerated = accelerated
                )
                stream = open(initial)
                val early = StreamingTranscript()
                fun publish(batch: SpeechBatch) {
                    if (batch.events.isEmpty() && !batch.final) return
                    if (onBatch != null) deliver { onBatch(batch) }
                    else {
                        val text = early.consume(batch.events)
                        if (batch.final || text.isNotBlank()) deliver { commit(text, batch.final) }
                    }
                }

                fun process(samples: ShortArray?) {
                    val batch = checkNotNull(stream).pushBatch(samples)
                    if (!autoLanguage || gate.language != null) return publish(batch)
                    if (samples != null) gate.offer(samples, batch.events.any {
                        it is SpeechEvent.Partial && (it.open.isNotEmpty() || it.tail.isNotEmpty())
                    })
                    // A provisional session can display partials, but its first commit
                    // must resolve the language before it can reach either write path.
                    val boundary = gate.mustResolve || batch.final || batch.events.any { it is SpeechEvent.Commit }
                    if (gate.shouldCheckLanguage || boundary) {
                        val audio = gate.snapshot()
                        try {
                            val result = if (audio.isEmpty()) null else engine.detect(audio)
                            gate.acceptDetection(result?.first.orEmpty(), result?.second ?: 0f)
                        } finally { audio.fill(0) }
                    }
                    if (cancelled) return
                    if (!boundary && gate.language == null) {
                        if (onBatch != null) publish(batch)
                        return
                    }
                    val replay = gate.finish()
                    try {
                        val selected = checkNotNull(gate.language)
                        if (selected == initial) return publish(batch)
                        stream?.close()
                        stream = open(selected)
                        // Replace only the preview. No previous commit has escaped.
                        publish(SpeechBatch(listOf(SpeechEvent.Partial(emptyList(), emptyList()))))
                        for (frame in replay) {
                            if (cancelled) return
                            publish(checkNotNull(stream).pushBatch(frame))
                        }
                        if (batch.final && !cancelled) publish(checkNotNull(stream).pushBatch(null))
                    } finally { replay.forEach { it.fill(0) } }
                }

                while (!cancelled) {
                    val frame = frames.take()
                    try {
                        if (cancelled) return
                        process(if (frame === end) null else frame)
                        if (frame === end) return
                    } finally {
                        frame.fill(0)
                        if (frame.size == 320) reusable.offer(frame)
                    }
                }
            } catch (_: Exception) {
                deliver(failure)
            } finally {
                gate.cancel()
                stream?.close()
            }
        }
    }

    override fun close() {
        worker.execute { model?.close(); model = null }
        worker.shutdown()
    }
}

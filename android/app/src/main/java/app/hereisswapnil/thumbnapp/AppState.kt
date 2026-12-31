package app.hereisswapnil.thumbnapp

import android.content.Context

/** One verified model per process. No Activity references or retained speech. */
internal object AppState {
    private var engine: SpeechWorker? = null
    fun english(context: Context) = engine ?: SpeechWorker(context.applicationContext.assets).also { engine = it }
    var connected = false
    var practiceMic: String? = null
    var practiceState: ((KipButton.State?) -> Unit)? = null
    var practiceCommitted: ((Long) -> Unit)? = null
}

package app.hereisswapnil.thumbnapp

import android.animation.ValueAnimator
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.app.KeyguardManager
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.text.InputType
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import android.widget.*
import kotlin.math.abs

/** Bind each session to a focused text editor, independent of its host app. */
class KipService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var generation = 0L
    private var decoder: SpeechWorker? = null
    private var stream: SpeechWorker.Input? = null
    private val editor = ConnectionEditor({
        if (keyboardTop() == null) null else inputMethod?.currentInputConnection
    }, { generation }, ::accessibilityDraft)
    private val session = Dictation(editor)
    private var token = 0L
    private var sequence = 0L
    private var written = false
    private var sentenceMode = true
    private val transcript = WebTranscript()
    private val preview by lazy { LivePreview(this) }
    private var showPreview = false
    private var inPractice = false
    private var openWords = ""
    private var liveTail = ""
    private var practiceStart = 0
    private var practiceText: StringBuilder? = null
    private var probe: MicProbe? = null
    private var eligible = false
    private var composing = false
    private var overlay: Bubble? = null
    private var dockLeft = false
    private var dock = 0..0
    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()

    private val apps by lazy { getSharedPreferences("apps", MODE_PRIVATE) }
    private var targetWindow: Int? = null
    private var targetField: EditorInfo? = null
    private var selectionStart = -1
    private var selectionEnd = -1
    private var compact = false
    private var resizingSince = 0L
    private var resizing = false
    private val appListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "left") dockLeft = apps.getBoolean("left", false)
    }

    private fun supported(info: EditorInfo?): Boolean {
        if (info == null || info.packageName.isNullOrBlank() ||
            info.inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT ||
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
        return when (info.inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
            InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
            InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT, InputType.TYPE_TEXT_VARIATION_FILTER -> true
            else -> false
        }
    }

    /** Some Compose web editors expose a focused node but no SurroundingText. */
    private fun accessibilityDraft(): DraftWindow? {
        val target = targetField ?: return null
        val id = targetWindow ?: return null
        val window = windows.firstOrNull { it.id == id } ?: return null
        val node = window.root?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return null
        if (node.packageName != target.packageName || !node.isEditable || node.isPassword ||
            !node.isEnabled || !node.isVisibleToUser ||
            (android.os.Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)) return null
        val text = node.text ?: return null
        val start = node.textSelectionStart.takeIf { it >= 0 } ?: selectionStart
        val end = node.textSelectionEnd.takeIf { it >= 0 } ?: selectionEnd
        if (start < 0 || end < 0) return null
        return DraftWindow.from(0, text, start, end, minimumLookBehind = 0)
    }

    private fun fieldAnchor(window: AccessibilityWindowInfo, info: EditorInfo, top: Int, host: Rect): Int? {
        // The practice screen reserves a strip immediately above the keyboard.
        if (info.packageName == packageName && info.privateImeOptions == "thumbnapp.practice") return top
        val node = window.root?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
        if (node != null && (node.windowId != window.id || node.packageName != info.packageName ||
            node.isPassword || !node.isEnabled || !node.isVisibleToUser ||
            (android.os.Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive))) return null

        // Floating dialogs can leave enough room outside the entire host.
        if (host.bottom + dp(50) <= top) {
            compact = true
            return top
        }
        if (stream != null && window.id == targetWindow && host.top > dp(40) && host.bottom < top) {
            resizing = true
            return null
        }
        if (node == null) {
            if (host.bottom < top || inputMethod?.currentInputConnection == null) return null
            return (top - dp(96)).takeIf { it > dp(155) } ?: top
        }
        val bounds = Rect().also(node::getBoundsInScreen)
        if (bounds.isEmpty || bounds.top >= top) return top
        val anchor = if (bounds.bottom + dp(96) <= top) top else bounds.top - dp(16)
        return if (anchor >= dp(155)) anchor else top
    }

    override fun onServiceConnected() {
        // Always use fresh window geometry during placement and preflight.
        AppState.connected = true
        dockLeft = apps.getBoolean("left", false)
        apps.registerOnSharedPreferenceChangeListener(appListener)
        setCacheEnabled(false)
        if (probe == null) probe = MicProbe(this, ::cancel, ::finishSpeech) { handler.post(refresh) }
    }

    override fun onCreateInputMethod() = object : InputMethod(this) {
        override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
            clearTarget()
            eligible = supported(attribute)
            selectionStart = attribute.initialSelStart
            selectionEnd = attribute.initialSelEnd
            if (eligible) targetField = attribute
            if (eligible) {
                if (decoder == null) decoder = AppState.speech(this@KipService)
                handler.post(refresh)
            }
        }
        override fun onFinishInput() = clearTarget()
        override fun onUpdateSelection(oldStart: Int, oldEnd: Int, start: Int, end: Int,
                                       candidatesStart: Int, candidatesEnd: Int) {
            if (!eligible) return
            composing = candidatesStart >= 0 || candidatesEnd >= 0
            selectionStart = start
            selectionEnd = end
            val current = editor.snapshot()
            if (composing || current != null &&
                (current.start != minOf(start, end) || current.end != maxOf(start, end))) cancel()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (eligible) {
            if (stream != null && event?.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED &&
                event.packageName == targetField?.packageName) cancel()
            if (event?.packageName != packageName) handler.post(refresh)
        }
    }
    override fun onInterrupt() = clearTarget()
    override fun onUnbind(intent: android.content.Intent): Boolean {
        clearTarget()
        apps.unregisterOnSharedPreferenceChangeListener(appListener)
        probe?.close()
        probe = null
        AppState.connected = false
        decoder = null
        return super.onUnbind(intent)
    }
    override fun onDestroy() {
        clearTarget()
        apps.unregisterOnSharedPreferenceChangeListener(appListener)
        probe?.close()
        probe = null
        AppState.connected = false
        decoder = null
        super.onDestroy()
    }

    private fun clearTarget() {
        resizingSince = 0L
        targetWindow = null
        targetField = null
        selectionStart = -1
        selectionEnd = -1
        generation++
        eligible = false
        composing = false
        handler.removeCallbacksAndMessages(null)
        cancel()
        hide()
    }

    private fun cancel() {
        stream?.cancel()
        stream = null
        transcript.reset()
        clearPreview()
        practiceText = null
        session.cancel()
        editor.detach()
        probe?.stop()
        if (eligible) handler.post(refresh)
    }

    // Recheck while eligible so keyboard dismissal also removes Kip.
    private val refresh = object : Runnable {
        override fun run() {
            handler.removeCallbacks(this)
            if (!eligible) return
            val top = keyboardTop()
            val mic = probe ?: return
            // Keep animates the dialog after a line wraps. Only tolerate a brief
            // geometry change with the same focused window, field and docked IME.
            // Every write still requires a fresh, fully clear placement.
            if (resizing && mic.allowed()) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (resizingSince == 0L) resizingSince = now
                if (now - resizingSince < 180) {
                    handler.postDelayed(this, 50)
                    return
                }
            }
            resizingSince = 0L
            if (top == null || stream != null && !mic.allowed()) {
                if (stream != null) cancel()
                hide()
            } else {
                render(top)
            }
            handler.postDelayed(this, if (mic.active) 100 else 250)
        }
    }

    private fun keyboardTop(): Int? {
        resizing = false
        if (!eligible || composing || !supported(inputMethod?.currentInputEditorInfo) ||
            !getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked) return null
        if (isCacheEnabled && !clearCache()) return null
        val list = windows
        val app = list.singleOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused }
            ?: return null
        val ime = list.singleOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } ?: return null
        val bounds = Rect().also(ime::getBoundsInScreen)
        val host = Rect().also(app::getBoundsInScreen)
        val display = wm.currentWindowMetrics.bounds
        if (bounds.width() < display.width() * .9 || bounds.top < dp(140) ||
            bounds.bottom < display.bottom - dp(90) || host.width() < dp(160) ||
            targetWindow != null && targetWindow != app.id) return null
        val info = inputMethod?.currentInputEditorInfo ?: return null
        if (info !== targetField) return null
        compact = false
        val anchor = fieldAnchor(app, info, bounds.top, host) ?: return null
        // A side-by-side pane must reach the keyboard. Never place Kip in
        // another pane or over an unrelated window on a different display.
        if (app.displayId != ime.displayId || app.displayId != Display.DEFAULT_DISPLAY) return null
        if (host.width() < display.width() * .85 && host.bottom < bounds.top) return null
        val size = dp(if (compact) 48 else 54)
        if (anchor - size - dp(if (compact) 1 else 10) < host.top) return null
        dock = dockBounds(host, bounds, display, dp(16), size) ?: return null
        targetWindow = app.id
        return anchor
    }

    private var tappedAt = 0L

    private fun start() {
        tappedAt = android.os.SystemClock.elapsedRealtime()
        val mic = probe ?: return
        if (mic.active || stream != null || keyboardTop() == null) return
        val engine = decoder ?: return
        if (!engine.ready) {
            val message = if (engine.failed) "Offline speech packs unavailable" else "Loading offline speech. Tap again shortly."
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            return
        }
        if (!mic.allowed()) {
            Toast.makeText(this, "Check mic and notification access in Thumbnapp", Toast.LENGTH_SHORT).show()
            return
        }
        sentenceMode = apps.getBoolean("sentences", true)
        showPreview = sentenceMode && apps.getBoolean("preview", true)
        inPractice = targetField?.packageName == packageName &&
            targetField?.privateImeOptions == "thumbnapp.practice"
        if (inPractice) AppState.practiceTappedAt = tappedAt
        if (!editor.attach(verified = sentenceMode, inPractice = inPractice)) {
            Toast.makeText(this, "Unable to verify this draft", Toast.LENGTH_SHORT).show()
            return
        }
        token = session.start() ?: return cancel()
        sequence = 0
        written = false
        val recording = token
        transcript.reset()
        if (inPractice && sentenceMode) {
            practiceStart = editor.snapshot()?.start ?: return cancel()
            practiceText = StringBuilder()
        }
        val input = engine.Input(
            { delta, final ->
                if (token == recording && session.active) write(editor.format(delta, final), final)
            },
            apps.getString("vocabulary", "").orEmpty(),
            onBatch = if (sentenceMode) { batch ->
                if (token == recording && session.active) acceptBatch(batch)
            } else null,
            paragraphs = inPractice && sentenceMode
        ) {
            if (token == recording && session.active) {
                cancel()
                Toast.makeText(this, "Recognition interrupted", Toast.LENGTH_SHORT).show()
            }
        }
        stream = input
        mic.start(input)
        if (!mic.active) cancel()
    }

    private fun finishSpeech() {
        if (session.stop(token)) {
            probe?.stop()
            handler.post(refresh)
        }
    }

    private fun clearPreview() {
        openWords = ""
        liveTail = ""
        if (inPractice) AppState.practicePreview?.invoke("", "")
        preview.hide()
    }

    private fun acceptBatch(batch: SpeechBatch) {
        val top = keyboardTop() ?: return cancel()
        val update = transcript.consume(batch)
        if (update.commits.isNotEmpty() || update.final) {
            val text = editor.confirmed(update.commits, update.final) ?: return cancel()
            write(text, update.final, update.replacement)
        }
        if (!session.active || !showPreview) return
        openWords = update.open
        liveTail = update.tail
        if (inPractice) AppState.practicePreview?.invoke(openWords, liveTail)
        else render(top)
    }

    private fun write(text: String, final: Boolean, replacement: String? = null) {
        val chunks = verifiedChunks(text) ?: return draftChanged()
        for ((index, chunk) in chunks.withIndex()) {
            if (!session.active || keyboardTop() == null) return cancel()
            val last = final && index == chunks.lastIndex
            val before = editor.snapshot() ?: return cancel()
            session.accept(token, sequence++, chunk, last)
            val changed = editor.snapshot() != before
            if ((!last && !session.active) || (chunk.isNotBlank() && !changed)) return draftChanged()
            if (changed) {
                written = true
                if (inPractice) {
                    AppState.practiceCommitted?.invoke(android.os.SystemClock.elapsedRealtime() - tappedAt)
                    practiceText?.let {
                        if (it.length + chunk.length <= 16384) it.append(chunk) else practiceText = null
                    }
                }
            }
        }
        if (!final) return
        if (!editor.unchanged()) return draftChanged()
        if (!written && !inPractice) {
            Toast.makeText(this, "No speech detected", Toast.LENGTH_SHORT).show()
        }
        // The only revisable range belongs to Practice. The activity independently
        // validates focus, composition, contents, cursor and whitespace-only changes.
        val original = if (replacement != null) practiceText?.toString() else null
        val start = practiceStart
        cancel()
        if (!original.isNullOrBlank() && replacement != null) {
            val formatted = original.takeWhile { it.isWhitespace() } + replacement.trim() +
                original.takeLastWhile { it.isWhitespace() }
            AppState.practiceParagraphs?.invoke(start, original, formatted)
        }
    }

    private fun draftChanged() {
        Toast.makeText(this, "Draft changed. Dictation stopped.", Toast.LENGTH_SHORT).show()
        cancel()
    }

    private fun hide() {
        clearPreview()
        overlay?.let { wm.removeViewImmediate(it) }
        overlay = null
        AppState.practiceState?.invoke(null)
    }

    private fun render(top: Int) {
        val size = dp(if (compact) 48 else 54)
        val mic = probe ?: return
        val state = when {
            mic.stopping || stream != null && !mic.active -> KipButton.State.FINISHING
            mic.listening -> KipButton.State.LIVE
            mic.active -> KipButton.State.STARTING
            else -> KipButton.State.IDLE
        }
        if (targetField?.packageName == packageName && targetField?.privateImeOptions == "thumbnapp.practice") {
            AppState.practiceMic = if (mic.listening) mic.source else null
            AppState.practiceState?.invoke(state)
        }
        val motion = !apps.getBoolean("still", false) && android.animation.ValueAnimator.areAnimatorsEnabled()
        val x = if (dockLeft) dock.first else dock.last
        val y = top - size - dp(if (compact) 1 else 10)
        overlay?.let { view ->
            view.show(state, motion)
            val params = view.params
            if (params.y != y || params.width != size || !view.moving && params.x != x) {
                params.y = y
                params.width = size
                params.height = size
                if (!view.moving) params.x = x
                wm.updateViewLayout(view, params)
            }
            if (!inPractice && showPreview && !view.moving && !compact &&
                (openWords.isNotEmpty() || liveTail.isNotEmpty())) {
                preview.show(openWords, liveTail, dock, params)
            } else preview.hide()
            return
        }
        val params = WindowManager.LayoutParams(size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            setFitInsetsTypes(0)
            this.x = x
            this.y = y
            flags = flags or WindowManager.LayoutParams.FLAG_SECURE
            title = "Thumbnapp · Kip"
        }
        val view = Bubble(params)
        view.show(state, motion)
        wm.addView(view, params)
        overlay = view
    }

    private inner class Bubble(val params: WindowManager.LayoutParams) : KipButton(this@KipService, { probe?.level ?: 0 }) {
        private var down = 0f
        private var downY = 0f
        private var origin = 0
        private var dragged = false
        private var held = false
        private val snap = ValueAnimator().apply {
            duration = 190
            interpolator = android.view.animation.PathInterpolator(.18f, .8f, .2f, 1f)
            addUpdateListener {
                if (isAttachedToWindow) {
                    params.x = (it.animatedValue as Int).coerceIn(dock)
                    wm.updateViewLayout(this@Bubble, params)
                }
            }
        }
        val moving get() = held || snap.isRunning
        private fun settle(edge: Int) {
            val target = if (dockLeft) dock.first else edge
            if (target == params.x) return
            if (apps.getBoolean("still", false) || !ValueAnimator.areAnimatorsEnabled()) {
                params.x = target
                wm.updateViewLayout(this, params)
            } else {
                snap.setIntValues(params.x, target)
                snap.start()
            }
        }
        override fun onDetachedFromWindow() {
            snap.cancel()
            super.onDetachedFromWindow()
        }
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        init {
            setOnClickListener {
                if (stream == null) start() else finishSpeech()
            }
        }
        override fun performClick() = super.performClick()
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val edge = dock.last
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snap.cancel()
                    preview.hide()
                    held = true
                    origin = params.x
                    down = e.rawX
                    downY = e.rawY
                    dragged = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> dragged = true
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - down) > slop || abs(e.rawY - downY) > slop) dragged = true
                    if (dragged) {
                        params.x = (origin + (e.rawX - down).toInt()).coerceIn(dock.first, edge)
                        wm.updateViewLayout(this, params)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    held = false
                    if (e.actionMasked == MotionEvent.ACTION_UP) {
                        if (dragged) {
                            dockLeft = params.x < (edge + dock.first) / 2
                            apps.edit().putBoolean("left", dockLeft).apply()
                        } else if (isEnabled) performClick()
                    }
                    if (isAttachedToWindow) settle(edge)
                }
            }
            return true
        }
    }
}

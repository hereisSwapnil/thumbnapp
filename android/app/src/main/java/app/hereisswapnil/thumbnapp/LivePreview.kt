package app.hereisswapnil.thumbnapp

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView
import kotlin.math.roundToInt

/** The decoder supplies the separator, including when a token joins its predecessor. */
internal fun previewText(open: String, tail: String, tailColor: Int): CharSequence {
    if (tail.isEmpty()) return open
    return SpannableString(open + tail).apply {
        setSpan(ForegroundColorSpan(tailColor), open.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

internal data class PreviewBounds(val x: Int, val width: Int)

/** Reuse the validated keyboard/host intersection and stay entirely beside Kip. */
internal fun previewBounds(dock: IntRange, x: Int, size: Int, gap: Int, minWidth: Int, maxWidth: Int): PreviewBounds? {
    if (x !in dock) return null
    val onRight = x - dock.first <= dock.last - x
    val width = minOf(maxWidth, (if (onRight) dock.last - x else x - dock.first) - gap)
    if (width < minWidth) return null
    return PreviewBounds(if (onRight) x + size + gap else x - gap - width, width)
}

/** An optional read-only strip. A failed overlay must never interrupt verified dictation. */
internal class LivePreview(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private fun dp(n: Int) = (n * context.resources.displayMetrics.density).roundToInt()
    private var shown: TextView? = null
    private var lastOpen = ""
    private var lastTail = ""

    private fun newStrip() = TextView(context).apply {
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setTextColor(0xfffffcf5.toInt())
        typeface = resources.getFont(R.font.manrope)
        textSize = 15f
        includeFontPadding = false
        setPadding(dp(14), 0, dp(14), 0)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.START
        background = GradientDrawable().apply {
            setColor(0xff41192f.toInt())
            cornerRadius = dp(24).toFloat()
        }
    }

    fun show(open: String, tail: String, dock: IntRange, params: LayoutParams) {
        if (open.isEmpty() && tail.isEmpty()) return hide()
        val bounds = previewBounds(dock, params.x, params.width, dp(8), dp(144), dp(420)) ?: return hide()
        val strip = shown ?: newStrip()
        val height = maxOf(dp(40), strip.lineHeight + dp(8))
        if (height > params.height) return hide()
        val y = params.y + (params.height - height) / 2
        val layout = strip.layoutParams as? LayoutParams ?: LayoutParams(
            bounds.width, height, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_SECURE or LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            setFitInsetsTypes(0)
            title = "Thumbnapp · Live preview"
        }
        val moved = layout.x != bounds.x || layout.y != y || layout.width != bounds.width || layout.height != height
        layout.x = bounds.x
        layout.y = y
        layout.width = bounds.width
        layout.height = height
        if (shown == null || open != lastOpen || tail != lastTail) {
            strip.text = previewText(open, tail, 0xffd9b6c9.toInt())
        }
        try {
            if (shown == null) {
                wm.addView(strip, layout)
                shown = strip
            } else if (moved) wm.updateViewLayout(strip, layout)
            lastOpen = open
            lastTail = tail
        } catch (_: SecurityException) {
            hide()
        } catch (_: WindowManager.BadTokenException) {
            hide()
        } catch (_: WindowManager.InvalidDisplayException) {
            hide()
        } catch (_: IllegalArgumentException) {
            hide()
        }
    }

    fun hide() {
        val strip = shown ?: return
        shown = null
        lastOpen = ""
        lastTail = ""
        strip.text = ""
        try {
            wm.removeViewImmediate(strip)
        } catch (_: IllegalArgumentException) {
            // The display may have already detached the window.
        }
    }
}

/** Only allow TinyPar to turn existing in-phrase spaces into line or paragraph breaks. */
internal fun canReflowPractice(
    draft: CharSequence, anchor: Int, focus: Int, start: Int, original: String, formatted: String
): Boolean {
    if (original.isBlank() || original == formatted || start < 0 || start > draft.length - original.length ||
        anchor != focus || anchor != start + original.length ||
        !draft.regionMatches(start, original, 0, original.length)) return false
    var pos = 0
    for (i in original.indices) {
        val current = formatted.getOrNull(pos++) ?: return false
        if (current == original[i]) continue
        if (original[i] != ' ' || current != '\n' || i == 0 || i == original.lastIndex ||
            original[i - 1].isWhitespace() || original[i + 1].isWhitespace()) return false
        if (formatted.getOrNull(pos) == '\n') pos++
    }
    return pos == formatted.length
}

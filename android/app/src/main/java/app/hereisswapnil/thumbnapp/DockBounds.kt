package app.hereisswapnil.thumbnapp

import android.graphics.Rect

/** Horizontal range of the button's left edge, in display coordinates. */
internal fun dockBounds(host: Rect, keyboard: Rect, display: Rect, margin: Int, size: Int): IntRange? {
    val left = maxOf(display.left, host.left, keyboard.left) + margin
    val right = minOf(display.right, host.right, keyboard.right) - margin - size
    return if (right < left) null else left..right
}

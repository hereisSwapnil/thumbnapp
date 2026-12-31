package app.hereisswapnil.thumbnapp

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.animation.PathInterpolator
import android.widget.ImageButton
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** One stationary hit target. Only the artwork moves as capture changes state. */
internal open class KipButton(context: Context, private val level: () -> Int) : ImageButton(context) {
    enum class State(val label: String) {
        IDLE("Start offline English or Hindi dictation"),
        STARTING("Starting microphone. Tap to finish"),
        LIVE("Listening. Tap to finish dictation"),
        FINISHING("Finishing dictation")
    }

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private var state = State.IDLE
    private var motion = true
    private var reveal = 0f
    private var lastFrame = 0L
    private val heights = FloatArray(5)
    private val transition = ValueAnimator().apply {
        interpolator = PathInterpolator(.2f, 0f, .15f, 1f)
        duration = 210
        addUpdateListener {
            reveal = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setImageResource(R.drawable.kip)
        scaleType = ScaleType.FIT_CENTER
        background = null
        setPadding(0, 0, 0, 0)
        contentDescription = state.label
    }

    fun show(next: State, animate: Boolean) {
        if (state == next && motion == animate) return
        motion = animate
        val wasIdle = state == State.IDLE
        state = next
        contentDescription = next.label
        isEnabled = next != State.FINISHING
        val target = if (next == State.IDLE) 0f else 1f
        if (!motion || wasIdle || next == State.IDLE || !transition.isRunning) {
            transition.cancel()
            if (motion && reveal != target) {
                transition.setFloatValues(reveal, target)
                transition.start()
            } else reveal = target
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val radius = width * .5f
        if (reveal < 1f) super.onDraw(canvas)
        if (reveal == 0f) return
        val now = drawingTime
        val dt = (now - lastFrame).coerceIn(1L, 50L)
        lastFrame = now
        canvas.save()
        canvas.translate(radius, radius)
        canvas.scale(radius / 27f, radius / 27f)
        if (reveal == 1f) {
            ink.color = 0xffffce70.toInt()
            canvas.drawCircle(0f, 0f, 27f, ink)
        }
        ink.color = 0xff41192f.toInt()
        canvas.drawCircle(0f, 0f, 25f * reveal, ink)
        ink.color = 0xffffce70.toInt()
        val live = state == State.LIVE
        val amplitude = if (live && motion) level() / 100f else 0f
        canvas.scale(reveal, reveal)
        for (i in heights.indices) {
            val offset = i - 2
            val envelope = 1f - .32f * abs(offset)
            val wave = if (motion) sin((now % 1200) * .010472f - i * 1.25f) else 0f
            val goal = when {
                !live -> 0f
                !motion -> 10f * envelope
                else -> envelope * (3f + amplitude * (8f + 3f * wave))
            }
            val h = heights[i]
            heights[i] = if (!motion) goal else h + (goal - h) *
                (1f - exp(-dt / if (goal > h) 42f else 105f))
            val x = offset * 6f
            val y = if (live) 0f else wave * 2f
            val extent = heights[i] + 1.85f
            canvas.drawRoundRect(x - 1.85f, y - extent, x + 1.85f, y + extent, 1.85f, 1.85f, ink)
        }
        canvas.restore()
        if (motion && state != State.IDLE) postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        transition.cancel()
        super.onDetachedFromWindow()
    }
}

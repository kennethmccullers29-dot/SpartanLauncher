package com.ken1dot.spartanlauncher

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.core.content.res.ResourcesCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cold-start screen: black, the "SpartanOS" wordmark and a Metro progress motif in the
 * accent colour (Classic: dots streaming across; Modern: dots chasing round a ring).
 * It stays only until Start is ready, then fades while Start's own entrance plays.
 */
object BootScreen {
    private var shown = false
    private var view: View? = null

    fun showOnColdStart(activity: Activity, accent: Int, classic: Boolean) {
        if (shown) return
        shown = true
        val root = activity.window.decorView as ViewGroup
        val boot = BootScreenView(activity, accent, classic)
        root.addView(boot, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT))
        view = boot
        // Safety net: never strand the user behind the boot screen.
        boot.postDelayed(::ready, 6_000L)
    }

    /** Start (or setup) can show now: fade out over its entrance. Safe to call repeatedly. */
    fun ready() {
        val boot = view ?: return
        view = null
        boot.animate().alpha(0f).setDuration(260L)
            .setInterpolator(android.view.animation.PathInterpolator(0.1f, 0.9f, 0.2f, 1f))
            .withEndAction { (boot.parent as? ViewGroup)?.removeView(boot) }.start()
    }
}

private class BootScreenView(context: Context, accent: Int, private val classic: Boolean) : View(context) {
    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.selawik_light)
        textSize = 44f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
    private val startTime = SystemClock.uptimeMillis()

    init {
        setBackgroundColor(Color.BLACK)
        isClickable = true // swallow touches while booting
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val now = (SystemClock.uptimeMillis() - startTime).toFloat()
        val y = h * 0.42f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("SpartanOS", w / 2f, y, textPaint)
        if (classic) drawStreamingDots(canvas, w, h * 0.56f, now) else drawRingDots(canvas, w / 2f, h * 0.62f, now)
        if (isAttachedToWindow) postInvalidateOnAnimation()
    }

    /** Five dots glide in from the left, bunch up and slow through the middle, then race off right. */
    private fun drawStreamingDots(canvas: Canvas, w: Float, cy: Float, now: Float) {
        val cycle = 2_400f; val travel = 1_900f; val r = 2.2f * density
        for (i in 0 until 5) {
            val t = (now - i * 110f)
            if (t < 0f) continue
            val p = (t % cycle) / travel
            if (p > 1f) continue
            val x = 0.5f + 4f * (p - 0.5f) * (p - 0.5f) * (p - 0.5f) // slow in the middle
            canvas.drawCircle(w * (0.1f + 0.8f * x), cy, r, dotPaint)
        }
    }

    /** Five dots chase round a ring, fast through the bottom and slow over the top. */
    private fun drawRingDots(canvas: Canvas, cx: Float, cy: Float, now: Float) {
        val radius = 18f * density; val dot = 2f * density
        val cycle = 3_000f; val travel = 2_400f
        for (i in 0 until 5) {
            val t = now - i * 130f
            if (t < 0f) continue
            val p = (t % cycle) / travel
            if (p > 1f) continue
            val eased = p + sin(2 * PI * 2 * p).toFloat() / (2 * PI.toFloat() * 2) * 0.85f
            val angle = PI / 2 + eased * 4 * PI
            val alpha = when { p < 0.06f -> p / 0.06f; p > 0.94f -> (1 - p) / 0.06f; else -> 1f }
            dotPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
            canvas.drawCircle(cx + (radius * cos(angle)).toFloat(), cy + (radius * sin(angle)).toFloat(), dot, dotPaint)
        }
        dotPaint.alpha = 255
    }
}

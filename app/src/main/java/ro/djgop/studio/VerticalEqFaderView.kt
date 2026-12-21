package ro.djgop.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

class VerticalEqFaderView(context: Context, private val neonColor: Int) : View(context) {
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#162342")
        style = Paint.Style.FILL
    }
    private val centerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4B6A9B")
        strokeWidth = 2f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = neonColor
        style = Paint.Style.FILL
    }
    private val thumbGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, Color.red(neonColor), Color.green(neonColor), Color.blue(neonColor))
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val thumbBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = neonColor
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val rect = RectF()

    var valueDb: Int = 0
        set(v) {
            val clamped = v.coerceIn(-12, 12)
            if (field != clamped) {
                field = clamped
                invalidate()
            }
        }

    var onValueChanged: ((Int, Boolean) -> Unit)? = null
    var onDragFinished: (() -> Unit)? = null

    private fun updateFromY(y: Float) {
        val pad = 22f
        val usable = (height - pad * 2f).coerceAtLeast(10f)
        val frac = 1f - ((y - pad) / usable).coerceIn(0f, 1f) // 1.0 at top (+12), 0.0 at bottom (-12)
        val db = Math.round(frac * 24f) - 12
        if (db != valueDb) {
            valueDb = db
            onValueChanged?.invoke(db, true)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromY(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromY(event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                onDragFinished?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 20f) return

        val cx = w * 0.5f
        val pad = 22f
        val trackW = (w * 0.24f).coerceIn(8f, 14f)
        val usable = (h - pad * 2f).coerceAtLeast(10f)
        val midY = pad + usable * 0.5f

        // Background track
        rect.set(cx - trackW * 0.5f, pad, cx + trackW * 0.5f, h - pad)
        canvas.drawRoundRect(rect, trackW * 0.5f, trackW * 0.5f, trackPaint)

        // 0 dB center tick
        canvas.drawLine(cx - trackW * 1.4f, midY, cx + trackW * 1.4f, midY, centerLinePaint)

        // Current thumb Y
        val frac = (valueDb + 12f) / 24f
        val thumbY = pad + (1f - frac) * usable

        // Neon active fill from center to thumb
        val top = minOf(midY, thumbY)
        val bot = maxOf(midY, thumbY)
        rect.set(cx - trackW * 0.5f, top, cx + trackW * 0.5f, bot)
        canvas.drawRoundRect(rect, trackW * 0.5f, trackW * 0.5f, fillPaint)

        // Glowing thumb knob
        val r = (w * 0.34f).coerceIn(11f, 18f)
        canvas.drawCircle(cx, thumbY, r + 5f, thumbGlowPaint)
        canvas.drawCircle(cx, thumbY, r, thumbPaint)
        canvas.drawCircle(cx, thumbY, r, thumbBorderPaint)
    }
}

package ro.djgop.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.max

class WaveformView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var peaks: FloatArray? = null
    private var progress: Float = 0f
    private var cueFractions = FloatArray(4) { -1f }
    private var accentColor: Int = Color.rgb(34, 211, 238)
    private val unplayedColor = Color.argb(115, 100, 116, 139)
    private val bgColor = Color.rgb(2, 6, 23)
    private val cueColor = Color.rgb(251, 191, 36)
    private var loadJob: Job? = null

    var onSeekFraction: ((Float) -> Unit)? = null

    fun setAccent(color: Int) {
        accentColor = color
        invalidate()
    }

    fun setProgress(frac: Float) {
        val next = frac.coerceIn(0f, 1f)
        if (abs(next - progress) > 0.002f) {
            progress = next
            invalidate()
        }
    }

    fun setHotCues(cuesMs: IntArray, durationMs: Int) {
        for (i in 0..3) {
            cueFractions[i] = if (durationMs > 0 && i < cuesMs.size && cuesMs[i] >= 0) {
                (cuesMs[i].toFloat() / durationMs).coerceIn(0f, 1f)
            } else -1f
        }
        invalidate()
    }

    fun clear() {
        loadJob?.cancel()
        peaks = null
        progress = 0f
        cueFractions.fill(-1f)
        invalidate()
    }

    fun loadUriAsync(scope: CoroutineScope, uriStr: String) {
        loadJob?.cancel()
        peaks = null
        progress = 0f
        invalidate()
        if (uriStr.isBlank() || uriStr.startsWith("http", true)) return

        loadJob = scope.launch(Dispatchers.IO) {
            val result = extractFastPeaks(uriStr)
            if (isActive) {
                withContext(Dispatchers.Main) {
                    peaks = result
                    invalidate()
                }
            }
        }
    }

    private fun extractFastPeaks(uriStr: String): FloatArray? {
        val bins = 120
        val out = FloatArray(bins)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, Uri.parse(uriStr), null)
            var audioTrack = -1
            var durationUs = 0L
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    durationUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
                    break
                }
            }
            if (audioTrack < 0 || durationUs <= 0L) return null
            extractor.selectTrack(audioTrack)
            val stepUs = max(1L, durationUs / bins)
            var maxSz = 1f
            for (b in 0 until bins) {
                extractor.seekTo(b * stepUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val sz = extractor.sampleSize
                val v = if (sz > 0) sz.toFloat() else 0.1f
                out[b] = v
                if (v > maxSz) maxSz = v
            }
            // Normalize with gentle contrast curve
            var minV = out.minOrNull() ?: 0f
            val span = max(1f, maxSz - minV)
            for (b in 0 until bins) {
                val norm = ((out[b] - minV) / span).coerceIn(0f, 1f)
                out[b] = 0.18f + 0.82f * norm
            }
            return out
        } catch (_: Exception) {
            return null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            if (width > 4) {
                val frac = (event.x / width).coerceIn(0f, 1f)
                progress = frac
                invalidate()
                onSeekFraction?.invoke(frac)
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 2f || h <= 2f) return
        canvas.drawColor(bgColor)
        val mid = h * 0.5f
        val p = peaks
        if (p != null && p.isNotEmpty()) {
            val step = w / p.size
            val bw = max(1.5f, step - 1.2f)
            val split = (progress * p.size).toInt()
            for (i in p.indices) {
                val amp = p[i] * (h * 0.44f)
                paint.color = if (i <= split) accentColor else unplayedColor
                canvas.drawRect(i * step, mid - amp, i * step + bw, mid + amp, paint)
            }
        } else {
            paint.color = unplayedColor
            canvas.drawRect(0f, mid - 1f, w, mid + 1f, paint)
        }

        paint.color = cueColor
        paint.strokeWidth = 3f
        for (cf in cueFractions) {
            if (cf >= 0f) {
                val cx = cf * w
                canvas.drawLine(cx, 0f, cx, h, paint)
            }
        }

        paint.color = Color.WHITE
        paint.strokeWidth = 3f
        val px = progress * w
        canvas.drawLine(px, 0f, px, h, paint)
    }
}

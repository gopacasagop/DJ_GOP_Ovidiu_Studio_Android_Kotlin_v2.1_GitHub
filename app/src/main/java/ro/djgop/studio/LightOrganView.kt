package ro.djgop.studio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

object OrganPalette {
    val modeNames = arrayOf(
        "01. Segmente Neon Multi-Color (50% / 15% Galben / Roșu)",
        "02. Segmente Clasic LED (Albastru → Galben → Roșu)",
        "03. Segmente Verde → Portocaliu + Vârf Roșu",
        "04. Neon Continuu Multi-Color + Vârf Roșu",
        "05. Orizontal Segmente Neon Multi-Color",
        "06. VU-Metre Studio Stereo L/R — Multi-Color",
        "07. VU-Metre Studio Stereo L/R — Albastru 60% / Galben 20% / Roșu 20%",
        "08. VU-Metre Studio Stereo L/R — Verde 60% / Galben 20% / Roșu 20%",
        "09. VU-Metre Studio Stereo L/R — Bleo 60% / Galben 20% / Roșu 20%",
        "10. VU-Metre Studio Stereo L/R — 20% Albastru/Verde/Bleo/Galben/Roșu",
        "11. VU-Metre Studio Stereo L/R — Mov 60% / Galben 20% / Roșu 20%",
        "12. Neon Continuu — Albastru 60% / Galben 20% / Roșu 20%",
        "13. Neon Continuu — Verde 60% / Galben 20% / Roșu 20%",
        "14. Neon Continuu — Bleo 60% / Galben 20% / Roșu 20%",
        "15. Neon Continuu — 20% Albastru/Verde/Bleo/Galben/Roșu",
        "16. VU-Metre Studio Stereo L/R — Verde 60% / Galben 10% / Portocaliu 10% / Roz 10% / Roșu 10%",
        "17. VU-Metre Studio Stereo L/R — Albastru 60% / Galben 10% / Portocaliu 10% / Roz 10% / Roșu 10%",
        "18. VU-Metre Studio Stereo L/R — Albastru 30% / Verde 30% / Galben 10% / Portocaliu 10% / Roz 10% / Roșu 10%"
    )

    val neonBlue = Color.rgb(0, 120, 255)
    val neonBleo = Color.rgb(56, 220, 255)
    val neonCyan = Color.rgb(0, 245, 255)
    val neonGreen = Color.rgb(16, 255, 110)
    val neonPurple = Color.rgb(192, 60, 255)
    val neonPink = Color.rgb(255, 60, 180)
    val neonYellow = Color.rgb(255, 230, 0)
    val neonOrange = Color.rgb(255, 130, 0)
    val softRed = Color.rgb(185, 45, 55)
    val brightRed = Color.rgb(255, 25, 35)
    val classicBlue = Color.rgb(59, 130, 246)

    fun colorFor(mode: Int, ratio: Float, isTop: Boolean): Int {
        if (isTop) return brightRed
        return when (mode) {
            0, 3, 4, 5 -> when {
                ratio >= 0.65f -> softRed
                ratio >= 0.50f -> neonYellow
                ratio < 0.125f -> neonBlue
                ratio < 0.25f -> neonCyan
                ratio < 0.375f -> neonGreen
                else -> neonPurple
            }
            1 -> when {
                ratio > 0.85f -> softRed
                ratio > 0.65f -> neonOrange
                ratio > 0.45f -> neonYellow
                else -> classicBlue
            }
            2 -> when {
                ratio > 0.80f -> softRed
                ratio > 0.50f -> neonOrange
                else -> neonGreen
            }
            6, 11 -> c602020(ratio, neonBlue)
            7, 12 -> c602020(ratio, neonGreen)
            8, 13 -> c602020(ratio, neonBleo)
            9, 14 -> when {
                ratio >= 0.80f -> brightRed
                ratio >= 0.60f -> neonYellow
                ratio >= 0.40f -> neonBleo
                ratio >= 0.20f -> neonGreen
                else -> neonBlue
            }
            10 -> c602020(ratio, neonPurple)
            15 -> when {
                ratio >= 0.90f -> brightRed
                ratio >= 0.80f -> neonPink
                ratio >= 0.70f -> neonOrange
                ratio >= 0.60f -> neonYellow
                else -> neonGreen
            }
            16 -> when {
                ratio >= 0.90f -> brightRed
                ratio >= 0.80f -> neonPink
                ratio >= 0.70f -> neonOrange
                ratio >= 0.60f -> neonYellow
                else -> neonBlue
            }
            17 -> when {
                ratio >= 0.90f -> brightRed
                ratio >= 0.80f -> neonPink
                ratio >= 0.70f -> neonOrange
                ratio >= 0.60f -> neonYellow
                ratio >= 0.30f -> neonGreen
                else -> neonBlue
            }
            else -> neonCyan
        }
    }

    private fun c602020(r: Float, base: Int): Int = when {
        r >= 0.80f -> brightRed
        r >= 0.60f -> neonYellow
        else -> base
    }

    fun isContinuous(mode: Int) = mode == 3 || (mode in 11..14)
    fun isStereoVu(mode: Int) = (mode in 5..10) || (mode in 15..17)
}

class LightOrganView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val numBars = 40
    private val bars = FloatArray(numBars)
    private val peaks = FloatArray(numBars)
    private var peakL = 0f
    private var peakR = 0f
    private val fftTargets = FloatArray(numBars)
    @Volatile private var lastFftMs = 0L

    var mode: Int = 0
    var activeLevel: Float = 0f

    fun updateFft(fft: ByteArray) {
        val n = fft.size / 2
        if (n < 4) return
        val minBin = 1
        val maxBin = (n * 0.72).toInt().coerceAtLeast(minBin + 1)
        for (i in 0 until numBars) {
            val t0 = i.toDouble() / numBars
            val t1 = (i + 1).toDouble() / numBars
            val sBin = (minBin * (maxBin.toDouble() / minBin).pow(t0)).toInt().coerceIn(1, maxBin - 1)
            val eBin = (minBin * (maxBin.toDouble() / minBin).pow(t1)).toInt().coerceIn(sBin + 1, maxBin)
            var maxMag = 0f
            for (b in sBin until eBin) {
                val re = fft[b * 2].toFloat()
                val im = fft[b * 2 + 1].toFloat()
                val mag = hypot(re, im)
                if (mag > maxMag) maxMag = mag
            }
            // Logarithmic dB-like scaling for crisp real-time beat response
            val norm = (ln(1.0 + maxMag.toDouble() * 1.8) / 4.8).toFloat().coerceIn(0f, 1f)
            val weight = if (i < 6) 1.05f else if (i > numBars - 10) 1.20f else 1.0f
            fftTargets[i] = (norm.pow(1.1f) * weight).coerceIn(0f, 1f)
        }
        lastFftMs = System.currentTimeMillis()
    }

    fun tick(isPlaying: Boolean, volumeLevel: Float) {
        activeLevel = if (isPlaying) volumeLevel.coerceIn(0.1f, 1f) else 0f
        val hasRealFft = isPlaying && (System.currentTimeMillis() - lastFftMs < 300L)
        if (hasRealFft) {
            for (i in 0 until numBars) {
                val target = fftTargets[i]
                bars[i] = if (target > bars[i]) target else (bars[i] * 0.70f + target * 0.30f)
                peaks[i] = max(bars[i], (peaks[i] - 0.025f).coerceAtLeast(0f))
            }
            peakL = max(bars.slice(0..14).average().toFloat() * 1.25f, peakL * 0.80f).coerceIn(0f, 1f)
            peakR = max(bars.slice(4..20).average().toFloat() * 1.22f, peakR * 0.80f).coerceIn(0f, 1f)
        } else {
            // Smooth decay to zero when paused, silent, or without Visualizer permission (never fake random!)
            for (i in 0 until numBars) {
                bars[i] = (bars[i] * 0.68f).let { if (it < 0.008f) 0f else it }
                peaks[i] = (peaks[i] - 0.03f).coerceAtLeast(0f)
            }
            peakL *= 0.72f
            peakR *= 0.72f
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 4f || h <= 4f) return
        canvas.drawColor(Color.rgb(2, 6, 23))

        if (OrganPalette.isStereoVu(mode)) {
            drawStereoVu(canvas, w, h)
            return
        }

        val pad = 4f
        val gap = 3.5f
        val barW = max(3f, (w - pad * 2 - gap * (numBars - 1)) / numBars)
        val uh = max(10f, h - pad * 2)

        for (i in 0 until numBars) {
            val x = pad + i * (barW + gap)
            val v = bars[i]
            val pk = peaks[i]

            if (OrganPalette.isContinuous(mode)) {
                val bh = v * uh
                if (bh > 2f) {
                    val slices = max(6, (bh / 4f).toInt())
                    val sh = bh / slices
                    for (s in 0 until slices) {
                        val r = ((s + 0.5f) * sh) / uh
                        paint.color = OrganPalette.colorFor(mode, r, s == slices - 1 && v > 0.15f)
                        canvas.drawRect(x, h - pad - (s + 1) * sh, x + barW, h - pad - s * sh + 1f, paint)
                    }
                }
            } else {
                val segH = 9f
                val segGap = 3.5f
                val step = segH + segGap
                val maxS = max(1, (uh / step).toInt())
                val actS = (v * maxS).toInt()
                for (s in 0 until actS) {
                    val r = (s + 0.5f) / maxS
                    paint.color = OrganPalette.colorFor(mode, r, s == maxS - 1 || (s == actS - 1 && r >= 0.9f))
                    val bottom = h - pad - s * step
                    canvas.drawRect(x, bottom - segH, x + barW, bottom, paint)
                }
            }

            if (pk > 0.02f) {
                val pkY = max(pad, h - pad - pk * uh)
                paint.color = OrganPalette.brightRed
                canvas.drawRect(x, pkY, x + barW, pkY + 7f, paint)
            }
        }
    }

    private fun drawStereoVu(canvas: Canvas, w: Float, h: Float) {
        val pad = 8f
        val barH = max(16f, (h - pad * 3) / 2f)
        val uw = max(20f, w - pad * 2)
        val lvls = floatArrayOf(peakL, peakR)
        val segs = 46
        val sw = (uw - (segs - 1) * 3f) / segs

        for (c in 0..1) {
            val y = pad + c * (barH + pad)
            paint.color = Color.argb(170, 15, 23, 42)
            canvas.drawRect(pad, y, pad + uw, y + barH, paint)
            val act = (lvls[c] * segs).toInt()
            for (s in 0 until act) {
                paint.color = OrganPalette.colorFor(mode, (s + 0.5f) / segs, s == segs - 1)
                val sx = pad + s * (sw + 3f)
                canvas.drawRect(sx, y + 3f, sx + sw, y + barH - 3f, paint)
            }
        }
    }
}

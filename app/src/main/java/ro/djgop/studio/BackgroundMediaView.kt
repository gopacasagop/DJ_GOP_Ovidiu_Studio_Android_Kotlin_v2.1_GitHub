package ro.djgop.studio

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import kotlinx.coroutines.*

class BackgroundMediaView(context: Context) : FrameLayout(context) {
    private val imgOut = ImageView(context)
    private val imgIn = ImageView(context)
    private var currentUri: String = ""
    private var isDefault: Boolean = false
    private var hasLoadedOnce: Boolean = false
    private var loadJob: Job? = null

    var fadeEnabled: Boolean = true
    var fillMode: Boolean = true
        set(value) {
            field = value
            val st = if (value) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
            imgOut.scaleType = st
            imgIn.scaleType = st
        }

    var bgAlpha: Float = 0.20f
        set(value) {
            field = value.coerceIn(0f, 1f)
            this.alpha = field
        }

    init {
        val lp = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        imgOut.layoutParams = lp
        imgIn.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        imgOut.scaleType = ImageView.ScaleType.CENTER_CROP
        imgIn.scaleType = ImageView.ScaleType.CENTER_CROP
        imgOut.alpha = 0f
        imgIn.alpha = 1f
        addView(imgOut)
        addView(imgIn)
        isClickable = false
        isFocusable = false
    }

    fun load(scope: CoroutineScope, uriStr: String, fallbackLogo: Boolean) {
        val norm = uriStr.trim()
        if (norm.isEmpty()) {
            if (isDefault && fallbackLogo && imgIn.drawable != null) return
            loadJob?.cancel()
            currentUri = ""
            isDefault = fallbackLogo
            val d = if (fallbackLogo) context.getDrawable(R.drawable.logo) else null
            transitionTo(d)
            return
        }
        if (norm == currentUri && !isDefault && imgIn.drawable != null) return
        loadJob?.cancel()
        currentUri = norm
        isDefault = false

        loadJob = scope.launch(Dispatchers.IO) {
            val drawable = decodeDrawable(norm)
            if (isActive) {
                withContext(Dispatchers.Main) {
                    if (drawable != null) {
                        transitionTo(drawable)
                    } else {
                        currentUri = ""
                        isDefault = fallbackLogo
                        transitionTo(if (fallbackLogo) context.getDrawable(R.drawable.logo) else null)
                    }
                }
            }
        }
    }

    private fun decodeDrawable(uriStr: String): Drawable? {
        return try {
            val uri = Uri.parse(uriStr)
            if (Build.VERSION.SDK_INT >= 28) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val maxDim = maxOf(w, h)
                    if (maxDim > 1280) {
                        val scale = 1280f / maxDim
                        decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                var sample = 1
                while (maxOf(opts.outWidth, opts.outHeight) / sample > 1280) sample *= 2
                val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts2) }
                bmp?.let { BitmapDrawable(resources, it) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stopAnim(d: Drawable?) {
        if (Build.VERSION.SDK_INT >= 28 && d is AnimatedImageDrawable) {
            try { d.stop() } catch (_: Exception) {}
        }
    }

    private fun startAnim(d: Drawable?) {
        if (Build.VERSION.SDK_INT >= 28 && d is AnimatedImageDrawable) {
            try { d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; d.start() } catch (_: Exception) {}
        }
    }

    private fun transitionTo(next: Drawable?) {
        imgIn.animate().cancel()
        imgOut.animate().cancel()
        val prev = imgIn.drawable

        if (!fadeEnabled || !hasLoadedOnce || prev == null || prev === next) {
            stopAnim(prev)
            stopAnim(imgOut.drawable)
            imgOut.setImageDrawable(null)
            imgOut.alpha = 0f
            imgIn.setImageDrawable(next)
            imgIn.alpha = 1f
            startAnim(next)
            hasLoadedOnce = true
            return
        }

        stopAnim(imgOut.drawable)
        imgOut.setImageDrawable(prev)
        imgOut.alpha = 1f
        imgIn.setImageDrawable(next)
        imgIn.alpha = 0f
        startAnim(next)
        hasLoadedOnce = true

        imgIn.animate().alpha(1f).setDuration(600).start()
        imgOut.animate().alpha(0f).setDuration(600).withEndAction {
            stopAnim(imgOut.drawable)
            imgOut.setImageDrawable(null)
        }.start()
    }

    fun pause() { stopAnim(imgIn.drawable); stopAnim(imgOut.drawable) }
    fun resume() { startAnim(imgIn.drawable) }
    fun dispose() { loadJob?.cancel(); pause(); imgIn.setImageDrawable(null); imgOut.setImageDrawable(null) }
}

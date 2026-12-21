package ro.djgop.studio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.PowerManager
import kotlin.math.abs

class DeckPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null

    var currentUri: String = ""
        private set
    var currentTitle: String = ""
        private set
    var isPrepared: Boolean = false
        private set
    var isLoading: Boolean = false
        private set
    val audioSessionId: Int
        get() = try { if (isPrepared) player?.audioSessionId ?: 0 else 0 } catch (_: Exception) { 0 }

    var baseVolume: Float = 1.0f
        set(value) { field = value.coerceIn(0f, 1f); applyVolume() }
    var fadeMult: Float = 1.0f
        set(value) { field = value.coerceIn(0f, 1f); applyVolume() }
    var externalMult: Float = 1.0f
        set(value) { field = value.coerceIn(0f, 1.5f); applyVolume() }

    var pitchPct: Float = 0f
        private set
    var loopActive: Boolean = false
    var loopInMs: Int = -1
    var loopOutMs: Int = -1
    val hotCuesMs = IntArray(4) { -1 }

    var onStarted: (() -> Unit)? = null
    var onEnded: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private var eqEnabled: Boolean = true
    private var eqBandsDb: IntArray = IntArray(10) { 0 }
    private var agcEnabled: Boolean = false

    val isPlaying: Boolean
        get() = try { isPrepared && (player?.isPlaying == true) } catch (_: Exception) { false }

    val currentPositionMs: Int
        get() = try { if (isPrepared) player?.currentPosition ?: 0 else 0 } catch (_: Exception) { 0 }

    val durationMs: Int
        get() = try { if (isPrepared) (player?.duration ?: 0).coerceAtLeast(0) else 0 } catch (_: Exception) { 0 }

    fun load(uriStr: String, title: String, autoPlay: Boolean) {
        release()
        currentUri = uriStr
        currentTitle = title
        loopActive = false
        loopInMs = -1
        loopOutMs = -1
        hotCuesMs.fill(-1)
        fadeMult = 1.0f

        isLoading = true
        try {
            val mp = MediaPlayer()
            mp.setWakeMode(context.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            if (uriStr.startsWith("http://", true) || uriStr.startsWith("https://", true)) {
                mp.setDataSource(uriStr)
            } else {
                mp.setDataSource(context, Uri.parse(uriStr))
            }
            mp.setOnPreparedListener {
                isLoading = false
                isPrepared = true
                applyVolume()
                if (abs(pitchPct) > 0.05f) applyPitchInternal(it, pitchPct)
                setupEffects(it.audioSessionId)
                if (autoPlay) {
                    it.start()
                    onStarted?.invoke()
                }
            }
            mp.setOnCompletionListener {
                if (isPrepared) onEnded?.invoke()
            }
            mp.setOnErrorListener { _, _, _ ->
                isLoading = false
                isPrepared = false
                onError?.invoke(title)
                true
            }
            player = mp
            mp.prepareAsync()
        } catch (_: Exception) {
            isLoading = false
            isPrepared = false
            onError?.invoke(title)
        }
    }

    private fun setupEffects(sessionId: Int) {
        try {
            equalizer?.release()
            equalizer = Equalizer(0, sessionId)
            applyEq()
        } catch (_: Exception) { equalizer = null }

        try {
            loudness?.release()
            loudness = LoudnessEnhancer(sessionId)
            applyAgc()
        } catch (_: Exception) { loudness = null }
    }

    fun updateEq(bandsDb: IntArray, enabled: Boolean) {
        eqEnabled = enabled
        System.arraycopy(bandsDb, 0, eqBandsDb, 0, minOf(10, bandsDb.size))
        applyEq()
    }

    private fun applyEq() {
        val eq = equalizer ?: return
        try {
            eq.enabled = eqEnabled
            val numBands = eq.numberOfBands.toInt()
            if (numBands <= 0) return
            val range = eq.bandLevelRange
            val minLv = range[0].toInt()
            val maxLv = range[1].toInt()
            for (b in 0 until numBands) {
                val mappedIdx = ((b.toFloat() / numBands) * 10).toInt().coerceIn(0, 9)
                val mb = (eqBandsDb[mappedIdx] * 100).coerceIn(minLv, maxLv).toShort()
                eq.setBandLevel(b.toShort(), mb)
            }
        } catch (_: Exception) {}
    }

    fun setAgcEnabled(enabled: Boolean) {
        agcEnabled = enabled
        applyAgc()
    }

    private fun applyAgc() {
        val l = loudness ?: return
        try {
            l.setTargetGain(if (agcEnabled) 450 else 0) // +4.5 dB broadcast lift with Android internal limiter
            l.enabled = agcEnabled
        } catch (_: Exception) {}
    }

    fun applyPitch(pct: Float) {
        val clamped = pct.coerceIn(-16f, 16f)
        if (abs(clamped - pitchPct) < 0.05f && isPrepared) return
        pitchPct = clamped
        val mp = player ?: return
        if (!isPrepared) return
        applyPitchInternal(mp, pitchPct)
    }

    private fun applyPitchInternal(mp: MediaPlayer, pct: Float) {
        try {
            val rate = (1.0f + pct / 100f).coerceIn(0.84f, 1.16f)
            val wasPlaying = mp.isPlaying
            val params = PlaybackParams().setSpeed(rate).setPitch(rate)
            mp.playbackParams = params
            if (!wasPlaying && mp.isPlaying) mp.pause()
        } catch (_: Exception) {}
    }

    fun play() { try { if (isPrepared) { player?.start(); onStarted?.invoke() } } catch (_: Exception) {} }
    fun pause() { try { if (isPrepared && player?.isPlaying == true) player?.pause() } catch (_: Exception) {} }
    fun stop() {
        try {
            if (isPrepared) {
                if (player?.isPlaying == true) player?.pause()
                player?.seekTo(0)
            }
            fadeMult = 1.0f
            applyVolume()
        } catch (_: Exception) {}
    }

    fun seekTo(ms: Int) {
        try {
            if (isPrepared && durationMs > 0) player?.seekTo(ms.coerceIn(0, durationMs - 50))
        } catch (_: Exception) {}
    }

    fun checkLoop() {
        if (isPlaying && loopActive && loopInMs >= 0 && loopOutMs > loopInMs + 50) {
            if (currentPositionMs >= loopOutMs) seekTo(loopInMs)
        }
    }

    private fun applyVolume() {
        val v = (baseVolume * fadeMult * externalMult).coerceIn(0f, 1f)
        try { player?.setVolume(v, v) } catch (_: Exception) {}
    }

    fun release() {
        isLoading = false
        isPrepared = false
        try { equalizer?.release() } catch (_: Exception) {}
        equalizer = null
        try { loudness?.release() } catch (_: Exception) {}
        loudness = null
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
    }
}

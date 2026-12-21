package ro.djgop.studio

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.provider.DocumentsContract
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.audiofx.Visualizer
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

class MainActivity : AppCompatActivity() {

    private lateinit var db: StudioDatabase
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val handler = Handler(Looper.getMainLooper())
    private val rng = Random()

    private lateinit var p1: DeckPlayer
    private lateinit var p2: DeckPlayer
    private lateinit var p3: DeckPlayer
    private lateinit var cuePlayer: DeckPlayer
    private val activePads = mutableListOf<DeckPlayer>()

    private lateinit var organView: LightOrganView
    private lateinit var txtStatus: TextView
    private lateinit var txtDbInfo: TextView
    private lateinit var tabContainer: FrameLayout
    private val tabViews = mutableListOf<View>()
    private val navBtns = mutableListOf<TextView>()

    // Deck UI refs
    private lateinit var txtP1Title: TextView; private lateinit var txtP1Time: TextView; private lateinit var seekP1: SeekBar; private lateinit var btnP1Play: TextView
    private lateinit var txtP2Title: TextView; private lateinit var txtP2Time: TextView; private lateinit var seekP2: SeekBar; private lateinit var btnP2Play: TextView
    private lateinit var txtP1Pitch: TextView; private lateinit var seekP1Pitch: SeekBar
    private lateinit var txtP2Pitch: TextView; private lateinit var seekP2Pitch: SeekBar
    private lateinit var btnP1Cues: Array<TextView>; private lateinit var btnP2Cues: Array<TextView>
    private lateinit var cardP1: LinearLayout; private lateinit var cardP2: LinearLayout; private lateinit var cardAutoMix: LinearLayout; private lateinit var cardP3: LinearLayout
    private lateinit var seekCrossfader: SeekBar; private lateinit var txtXfInfo: TextView; private lateinit var btnXfToggle: TextView

    // Playlist UI refs
    private lateinit var trackAdapter: TrackAdapter
    private lateinit var rvPlaylist: RecyclerView
    private lateinit var edtSearch: EditText
    private lateinit var btnTabAll: TextView; private lateinit var btnTabFav: TextView; private lateinit var btnTabQueue: TextView; private lateinit var btnTabHist: TextView
    private var activePlaylistTab = "all"
    private var sortBy = "added"
    private var searchJob: Job? = null
    private val priorityQueue = mutableListOf<String>()

    // Jingles & Pads UI refs
    private lateinit var jingleAdapter: TrackAdapter
    private lateinit var rvJingles: RecyclerView
    private lateinit var txtP3Title: TextView; private lateinit var txtP3Count: TextView; private lateinit var txtP3Countdown: TextView
    private lateinit var btnP3Auto: TextView; private lateinit var btnP3Order: TextView; private lateinit var btnP3Duck: TextView
    private val jingleQueue = mutableListOf<String>()
    private var jingleIndex = -1
    private var jingleRemainingSec = 300
    private var jingleAuto = true
    private var jingleRandom = false
    private var jingleDuck = true
    private var jingleIntervalMin = 5
    private val padBtns = mutableListOf<TextView>()
    private val padUris = arrayOfNulls<String>(24)
    private var padsVolume = 1.0f
    private var pendingPadIndex = -1

    // EQ & Mic refs
    private val eqBands = IntArray(10) { 0 }
    private var eqEnabled = true
    private var eqOrganMode = 0
    private var micOn = false
    private var pttHeld = false
    private var pttDuckPct = 20

    // State
    private var crossfaderEnabled = true
    private var crossfaderCurve = "equal_power"
    private var autoMixSec = 10
    private var autoMixActive = false
    private var autoMixTimer: Runnable? = null
    private var p1Random = false; private var p1RepList = true; private var p1RepOne = false
    private var p2Random = false; private var p2RepList = true; private var p2RepOne = false
    private var autoTitleEnabled = true
    private var httpsServerUrl = ""
    private var httpsServerPass = ""
    private var lastTitleSent = ""
    private var sleepEndMs: Long = 0L
    private var selectedPlaylistFolderUri: String = ""
    private var selectedJingleFolderUri: String = ""
    private val eqPresets = arrayOf(
        intArrayOf(4, 3, 1, 0, -1, 1, 3, 4, 4, 3),
        intArrayOf(6, 5, 2, 0, 0, 0, 1, 2, 2, 2),
        intArrayOf(-2, -1, 1, 3, 4, 3, 1, 0, -1, -2),
        intArrayOf(5, 4, 1, -2, -1, 2, 4, 5, 5, 4),
        intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    )
    private var secTick = 0
    private var isVisible = true

    private val audioExts = setOf("mp3", "wav", "flac", "ogg", "opus", "m4a", "aac", "wma", "webm")
    private val imageExts = setOf("png", "jpg", "jpeg", "jpe", "jfif", "bmp", "gif", "webp", "heic", "heif", "avif")

    // v2.0 Tablet 2-column & v5.1 features
    private var isTabletMode = false
    private var visualizer: Visualizer? = null
    private var visualizerSessionId = -1
    private lateinit var wfP1: WaveformView
    private lateinit var wfP2: WaveformView
    private var agcP1 = false; private var agcP2 = false; private var agcP3 = false; private var agcPads = false
    private var btnP1Agc: TextView? = null; private var btnP2Agc: TextView? = null; private var btnP3Agc: TextView? = null; private var btnPadsAgc: TextView? = null

    private var p3SearchQuery = ""
    private var p3SortBy = "added"
    private var nowPlayingTxtUri = ""

    // Backgrounds (Main Playlist & P3 Jingles)
    private lateinit var mainBgView: BackgroundMediaView
    private lateinit var p3BgView: BackgroundMediaView
    private var btnMainBgList: TextView? = null
    private var btnP3BgList: TextView? = null
    private var mainBgList = mutableListOf<String>()
    private var mainBgIdx = -1
    private var mainBgRandom = false
    private var mainBgIntervalMin = 0
    private var mainBgRemainingSec = 0
    private var mainBgOnTrack = false
    private var mainBgFill = true
    private var mainBgFade = true
    private var mainBgOpacity = 0.22f

    private var p3BgList = mutableListOf<String>()
    private var p3BgIdx = -1
    private var p3BgRandom = false
    private var p3BgIntervalMin = 0
    private var p3BgRemainingSec = 0
    private var p3BgOnTrack = false
    private var p3BgFill = true
    private var p3BgFade = true
    private var p3BgOpacity = 0.22f
    private var pendingBgIsP3 = false
    private var pendingBgJsonIsP3 = false

    // Scheduler
    data class SchedEvent(var time: String, var type: String, var uri: String, var label: String, var enabled: Boolean = true, var lastDate: String = "")
    private val schedEvents = mutableListOf<SchedEvent>()
    private var lastSchedMinute = ""
    private var pendingSchedCallback: ((String, String) -> Unit)? = null

    // Extra SAF pickers for v2.0
    private val pickBgFilesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) addBgUris(pendingBgIsP3, uris)
    }
    private val pickBgFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) addBgTree(pendingBgIsP3, tree)
    }
    private val exportBgJsonLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) exportBgJson(pendingBgJsonIsP3, uri)
    }
    private val importBgJsonLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importBgJson(pendingBgJsonIsP3, uri)
    }
    private val pickNowPlayingTxtLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
            nowPlayingTxtUri = uri.toString()
            savePrefs()
            lastTitleSent = ""
            updateForegroundAndTitle()
            setStatus("📄 Fișier now_playing.txt setat.")
        }
    }
    private val pickSchedFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val name = getDisplayName(uri).substringBeforeLast(".")
            pendingSchedCallback?.invoke(uri.toString(), name)
        }
    }

    // SAF Pickers
    private val pickFilesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) ingestSafUris(uris, isJingle = false)
    }
    private val pickFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) ingestSafTree(treeUri, isJingle = false)
    }
    private val pickJingleFilesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) ingestSafUris(uris, isJingle = true)
    }
    private val pickJingleFolderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) ingestSafTree(treeUri, isJingle = true)
    }
    private val importM3uLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importPlaylistM3u8(uri)
    }
    private val exportM3uLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) exportPlaylistM3u8(uri)
    }
    private val exportJinglesM3uLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) exportJinglesM3u8(uri)
    }
    private val pickPadFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pendingPadIndex in 0..23) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val name = getDisplayName(uri).substringBeforeLast(".")
            padUris[pendingPadIndex] = uri.toString()
            db.savePad(pendingPadIndex, name, uri.toString())
            val key = if (pendingPadIndex < 8) "F${pendingPadIndex + 1}" else "P${pendingPadIndex + 1}"
            padBtns[pendingPadIndex].text = "$key\n${name.take(12)}"
            padBtns[pendingPadIndex].setTextColor(Color.parseColor("#6EE7B7"))
            setStatus("Pad $key salvat: $name")
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = StudioDatabase(this)
        prefs = getSharedPreferences("dj_gop_android_prefs", Context.MODE_PRIVATE)
        loadPrefs()

        p1 = DeckPlayer(this).apply {
            onStarted = { handler.post { updateForegroundAndTitle() } }
            onEnded = { handler.post { onDeckEnded(1) } }
            onError = { t -> handler.post { setStatus("⚠️ Eroare la P1: $t"); onDeckEnded(1) } }
        }
        p2 = DeckPlayer(this).apply {
            onStarted = { handler.post { updateForegroundAndTitle() } }
            onEnded = { handler.post { onDeckEnded(2) } }
            onError = { t -> handler.post { setStatus("⚠️ Eroare la P2: $t"); onDeckEnded(2) } }
        }
        p3 = DeckPlayer(this).apply {
            onStarted = { handler.post { updateForegroundAndTitle() } }
            onEnded = { handler.post { txtP3Title.text = "Pregătit"; updateVolumes(); updateForegroundAndTitle() } }
            onError = { handler.post { txtP3Title.text = "Pregătit"; updateVolumes(); updateForegroundAndTitle() } }
        }
        cuePlayer = DeckPlayer(this).apply {
            onEnded = { handler.post { stopCue() } }
        }

        StudioForegroundService.onTaskRemovedCallback = {
            handler.post {
                p1.release(); p2.release(); p3.release(); cuePlayer.release()
                stopAllPads()
            }
        }

        buildUi()
        requestRuntimePermissions()
        reloadPlaylist()
        reloadJingles()
        restorePads()
        updateVolumes()
        applyEqToAll()
        applyAllAgc()
        applyBackground(false)
        applyBackground(true)
        startUiLoop()
    }

    override fun onResume() { super.onResume(); isVisible = true; if (::mainBgView.isInitialized) mainBgView.resume(); if (::p3BgView.isInitialized) p3BgView.resume(); syncVisualizerToActiveDeck() }
    override fun onPause() { super.onPause(); isVisible = false; releaseVisualizer(); if (::mainBgView.isInitialized) mainBgView.pause(); if (::p3BgView.isInitialized) p3BgView.pause(); savePrefs() }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        moveTaskToBack(true) // Keep music playing in background on Back!
    }

    override fun onDestroy() {
        savePrefs()
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        releaseVisualizer()
        if (::mainBgView.isInitialized) mainBgView.dispose()
        if (::p3BgView.isInitialized) p3BgView.dispose()
        p1.release(); p2.release(); p3.release(); cuePlayer.release()
        stopAllPads()
        StudioForegroundService.update(this, false, "")
        db.close()
        super.onDestroy()
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.RECORD_AUDIO)
        }
        if (perms.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 101)
        }
    }

    private fun tintSeekBar(sb: SeekBar, hex: String) {
        val c = ColorStateList.valueOf(Color.parseColor(hex))
        sb.progressTintList = c
        sb.thumbTintList = c
        sb.progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E3A6E"))
    }

    private fun releaseVisualizer() {
        try { visualizer?.enabled = false } catch (_: Exception) {}
        try { visualizer?.release() } catch (_: Exception) {}
        visualizer = null
        visualizerSessionId = -1
    }

    private fun syncVisualizerToActiveDeck() {
        if (!isVisible) { releaseVisualizer(); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val activeSid = when {
            p3.isPlaying && p3.audioSessionId > 0 -> p3.audioSessionId
            p1.isPlaying && p2.isPlaying -> {
                val useP2 = crossfaderEnabled && seekCrossfader.progress > 50
                if (useP2) p2.audioSessionId else p1.audioSessionId
            }
            p1.isPlaying && p1.audioSessionId > 0 -> p1.audioSessionId
            p2.isPlaying && p2.audioSessionId > 0 -> p2.audioSessionId
            else -> 0
        }
        if (activeSid <= 0) { releaseVisualizer(); return }
        if (activeSid == visualizerSessionId && visualizer != null) return
        releaseVisualizer()
        try {
            val v = Visualizer(activeSid)
            val range = Visualizer.getCaptureSizeRange()
            v.captureSize = range[1].coerceAtMost(1024)
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) organView.updateFft(fft)
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.enabled = true
            visualizer = v
            visualizerSessionId = activeSid
        } catch (_: Exception) {
            releaseVisualizer()
        }
    }

    // ---------------- UI HELPERS ----------------
    private fun makeBtn(text: String, colorHex: String = "#F1F5F9", padH: Int = 8, padV: Int = 5, txtSp: Float = 11f, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = txtSp
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(colorHex))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_btn)
            setPadding(dp(padH), dp(padV), dp(padH), dp(padV))
            setOnClickListener { onClick() }
        }
    }

    private fun makePanel(borderHex: String = "#1E293B"): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val gd = GradientDrawable().apply {
                setColor(Color.parseColor("#0C142B"))
                setStroke(dp(1) + 1, Color.parseColor(borderHex))
                cornerRadius = dp(10).toFloat()
            }
            background = gd
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
    }

    private fun makeRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#070B14"))
            setPadding(dp(6), dp(6), dp(6), dp(4))
        }

        // TOP BAR (Clickable Radio Haimana logo + title)
        val topBar = makeRow().apply {
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) }
            setOnClickListener { showAboutDialog() }
        }
        val logoIv = ImageView(this).apply {
            setImageResource(R.drawable.logo)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(8) }
        }
        val titleTv = TextView(this).apply {
            text = "DJ GOP Ovidiu Studio v2.1 Neon\n100% Nativ Android • Zero-Copy"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#67E8F9"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val spOrgan = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, OrganPalette.modeNames.map { it.take(28) })
            setSelection(prefs.getInt("organMode", 0).coerceIn(0, OrganPalette.modeNames.lastIndex))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    organView.mode = pos
                    prefs.edit().putInt("organMode", pos).apply()
                    (v as? TextView)?.apply { setTextColor(Color.parseColor("#CFFAFE")); textSize = 10f }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(dp(145), dp(30))
        }
        val btnSched = makeBtn("⏰", "#67E8F9", 7, 4, 12f) { showSchedulerDialog() }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply { marginEnd = dp(4) }
        }
        topBar.addView(logoIv); topBar.addView(titleTv); topBar.addView(btnSched); topBar.addView(spOrgan)
        root.addView(topBar)

        // LIGHT ORGAN
        organView = LightOrganView(this).apply {
            mode = prefs.getInt("organMode", 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)).apply { bottomMargin = dp(4) }
        }
        root.addView(organView)

        val vConsole = buildConsoleTab()
        val vPlaylist = buildPlaylistTab()
        val vJinglesPads = buildJinglesPadsTab()
        val vEqMic = buildEqMicTab()
        val vSettings = buildSettingsTab()

        isTabletMode = resources.configuration.screenWidthDp >= 780

        if (isTabletMode) {
            val split = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            vConsole.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.48f).apply { marginEnd = dp(4) }
            val rightCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.52f)
            }
            val rightNav = makeRow().apply {
                setBackgroundResource(R.drawable.bg_panel)
                setPadding(dp(2), dp(2), dp(2), dp(2))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(3) }
            }
            tabContainer = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            tabViews.clear(); navBtns.clear()
            tabViews.addAll(listOf(vPlaylist, vJinglesPads, vEqMic, vSettings))
            val rLabels = listOf("📂 Playlist", "⚡ P3 & 24 Pad", "🎚️ EQ/Mic", "⚙️ HTTPS")
            rLabels.forEachIndexed { idx, lbl ->
                val b = makeBtn(lbl, if (idx == 0) "#22D3EE" else "#94A3B8", 4, 6, 10f) { selectTab(idx) }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) }
                }
                navBtns.add(b)
                rightNav.addView(b)
            }
            tabViews.forEachIndexed { idx, v ->
                v.visibility = if (idx == 0) View.VISIBLE else View.GONE
                tabContainer.addView(v)
            }
            rightCol.addView(rightNav)
            rightCol.addView(tabContainer)
            split.addView(vConsole)
            split.addView(rightCol)
            root.addView(split)
        } else {
            tabContainer = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            tabViews.clear(); navBtns.clear()
            tabViews.addAll(listOf(vConsole, vPlaylist, vJinglesPads, vEqMic, vSettings))
            tabViews.forEachIndexed { idx, v ->
                v.visibility = if (idx == 0) View.VISIBLE else View.GONE
                tabContainer.addView(v)
            }
            root.addView(tabContainer)
        }

        // STATUS LINE
        txtStatus = TextView(this).apply {
            text = "Pregătit — DJ GOP Studio v2.0 Android (${if (isTabletMode) "Mod Tabletă 2 Coloane" else "Mod Telefon"})"
            textSize = 10f
            setTextColor(Color.parseColor("#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        root.addView(txtStatus)

        if (!isTabletMode) {
            val nav = makeRow().apply {
                setBackgroundResource(R.drawable.bg_panel)
                setPadding(dp(2), dp(3), dp(2), dp(3))
            }
            val labels = listOf("🎛️ Consolă", "📂 Playlist", "⚡ P3 & Pad", "🎚️ EQ/Mic", "⚙️ HTTPS")
            labels.forEachIndexed { idx, lbl ->
                val b = makeBtn(lbl, if (idx == 0) "#22D3EE" else "#94A3B8", 2, 8, 10f) { selectTab(idx) }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) }
                }
                navBtns.add(b)
                nav.addView(b)
            }
            root.addView(nav)
        }
        setContentView(root)
    }

    private fun selectTab(idx: Int) {
        tabViews.forEachIndexed { i, v -> v.visibility = if (i == idx) View.VISIBLE else View.GONE }
        navBtns.forEachIndexed { i, b -> b.setTextColor(Color.parseColor(if (i == idx) "#22D3EE" else "#94A3B8")) }
    }

    private fun buildDeckCard(deck: Int, accentHex: String): LinearLayout {
        val card = makePanel(accentHex)
        val hdr = makeRow()
        val badge = TextView(this).apply {
            text = " P$deck "; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor(accentHex))
        }
        val txtTime = TextView(this).apply {
            text = "00:00 / -00:00"; textSize = 10f; setTextColor(Color.parseColor(accentHex)); gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnRnd = makeBtn("🔀", "#94A3B8", 5, 2, 10f) {
            if (deck == 1) p1Random = !p1Random else p2Random = !p2Random
            setStatus("Random P$deck: ${if (deck == 1) p1Random else p2Random}")
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } }
        val btnRep = makeBtn("🔁", "#34D399", 5, 2, 10f) {
            if (deck == 1) p1RepList = !p1RepList else p2RepList = !p2RepList
            setStatus("Repetă listă P$deck: ${if (deck == 1) p1RepList else p2RepList}")
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(2) } }
        val btnRep1 = makeBtn("🔂", "#94A3B8", 5, 2, 10f) {
            if (deck == 1) p1RepOne = !p1RepOne else p2RepOne = !p2RepOne
            setStatus("Repetă piesă P$deck: ${if (deck == 1) p1RepOne else p2RepOne}")
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(2) } }
        val btnAgc = makeBtn("AGC", "#94A3B8", 4, 2, 8f) {
            if (deck == 1) agcP1 = !agcP1 else agcP2 = !agcP2
            applyAllAgc(); savePrefs()
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } }
        if (deck == 1) btnP1Agc = btnAgc else btnP2Agc = btnAgc
        hdr.addView(badge); hdr.addView(btnRnd); hdr.addView(btnRep); hdr.addView(btnRep1); hdr.addView(btnAgc); hdr.addView(txtTime)

        val txtTitle = TextView(this).apply {
            text = "Nicio piesă încărcată în P$deck"
            textSize = 12f; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setBackgroundResource(R.drawable.bg_deep); setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(4) }
        }
        val wf = WaveformView(this).apply {
            setAccent(Color.parseColor(accentHex))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply { bottomMargin = dp(3) }
            onSeekFraction = { frac ->
                val pl = if (deck == 1) p1 else p2
                if (pl.durationMs > 0) pl.seekTo((frac * pl.durationMs).toInt())
            }
        }
        if (deck == 1) wfP1 = wf else wfP2 = wf

        val seek = SeekBar(this).apply {
            max = 1000
            tintSeekBar(this, accentHex)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val pl = if (deck == 1) p1 else p2
                        if (pl.durationMs > 0) pl.seekTo((p / 1000.0 * pl.durationMs).toInt())
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val controls = makeRow()
        val btnPrev = makeBtn("⏮", "#F1F5F9", 8, 6, 12f) { stepDeck(deck, -1) }
        val btnPlay = makeBtn("▶ Play", accentHex, 14, 6, 12f) { toggleDeck(deck) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } }
        val btnStop = makeBtn("⏹", "#F1F5F9", 8, 6, 12f) { (if (deck == 1) p1 else p2).stop(); updateForegroundAndTitle() }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } }
        val btnNext = makeBtn("⏭", "#F1F5F9", 8, 6, 12f) { stepDeck(deck, 1) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } }
        val volSeek = SeekBar(this).apply {
            max = 100; progress = 100
            tintSeekBar(this, "#00FF66")
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) { (if (deck == 1) p1 else p2).baseVolume = p / 100f }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        controls.addView(btnPrev); controls.addView(btnPlay); controls.addView(btnStop); controls.addView(btnNext); controls.addView(volSeek)

        // Hot Cues row
        val cueRow = makeRow().apply { setPadding(0, dp(4), 0, 0) }
        val cueBtns = Array(4) { i ->
            makeBtn("C${i + 1}", "#94A3B8", 4, 3, 10f) { triggerHotCue(deck, i) }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
                setOnLongClickListener {
                    (if (deck == 1) p1 else p2).hotCuesMs[i] = -1
                    refreshCueLabels(deck)
                    true
                }
            }
        }
        cueBtns.forEach { cueRow.addView(it) }
        cueRow.addView(makeBtn("IN", "#6EE7B7", 5, 3, 9f) { val pl = if (deck == 1) p1 else p2; pl.loopInMs = pl.currentPositionMs })
        cueRow.addView(makeBtn("OUT", "#FDE68A", 5, 3, 9f) {
            val pl = if (deck == 1) p1 else p2
            if (pl.loopInMs < 0) pl.loopInMs = (pl.currentPositionMs - 2000).coerceAtLeast(0)
            if (pl.currentPositionMs > pl.loopInMs + 100) { pl.loopOutMs = pl.currentPositionMs; pl.loopActive = true; setStatus("🔁 Loop P$deck activ") }
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(2) } })
        cueRow.addView(makeBtn("EXIT", "#FDA4AF", 5, 3, 9f) { val pl = if (deck == 1) p1 else p2; pl.loopActive = false; pl.loopInMs = -1; pl.loopOutMs = -1 }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(2) } })

        // Pitch row
        val pitchRow = makeRow().apply { setPadding(0, dp(3), 0, 0) }
        val txtPitch = TextView(this).apply { text = "0.0%"; textSize = 10f; setTextColor(Color.parseColor(accentHex)); layoutParams = LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.WRAP_CONTENT) }
        val sldPitch = SeekBar(this).apply {
            max = 320; progress = 160
            tintSeekBar(this, "#FFE600")
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    val pct = (p - 160) / 10f
                    (if (deck == 1) p1 else p2).applyPitch(pct)
                    txtPitch.text = String.format(Locale.US, "%+.1f%%", pct)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        pitchRow.addView(makeBtn("Pitch", "#94A3B8", 5, 2, 9f) { sldPitch.progress = 160 })
        pitchRow.addView(sldPitch); pitchRow.addView(txtPitch)

        card.addView(hdr); card.addView(txtTitle); card.addView(wf); card.addView(seek); card.addView(controls); card.addView(cueRow); card.addView(pitchRow)

        if (deck == 1) { cardP1 = card; txtP1Title = txtTitle; txtP1Time = txtTime; seekP1 = seek; btnP1Play = btnPlay; btnP1Cues = cueBtns; txtP1Pitch = txtPitch; seekP1Pitch = sldPitch }
        else { cardP2 = card; txtP2Title = txtTitle; txtP2Time = txtTime; seekP2 = seek; btnP2Play = btnPlay; btnP2Cues = cueBtns; txtP2Pitch = txtPitch; seekP2Pitch = sldPitch }
        return card
    }

    private fun buildConsoleTab(): View {
        val sv = ScrollView(this).apply { isFillViewport = true }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val c1 = buildDeckCard(1, "#00F0FF").apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = dp(6) }
        }
        val c2 = buildDeckCard(2, "#FF2E93").apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = dp(6) }
        }
        col.addView(c1)
        col.addView(c2)

        // Auto-Mix & Crossfader
        cardAutoMix = makePanel("#C084FC")
        val xfHdr = makeRow()
        btnXfToggle = makeBtn(if (crossfaderEnabled) "Crossfader: ON" else "Crossfader: OFF", "#34D399", 8, 3, 10f) {
            crossfaderEnabled = !crossfaderEnabled
            btnXfToggle.text = if (crossfaderEnabled) "Crossfader: ON" else "Crossfader: OFF"
            updateVolumes(); savePrefs()
        }
        val btnCenter = makeBtn("50% CENTRU", "#E9D5FF", 8, 3, 10f) { seekCrossfader.progress = 50 }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) }
        }
        txtXfInfo = TextView(this).apply {
            text = if (autoMixSec > 0) "Auto-Mix: ${autoMixSec}s" else "Manual"
            textSize = 10f; setTextColor(Color.parseColor("#FDE68A")); gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        xfHdr.addView(btnXfToggle); xfHdr.addView(btnCenter); xfHdr.addView(txtXfInfo)

        seekCrossfader = SeekBar(this).apply {
            max = 100; progress = 50
            tintSeekBar(this, "#00FF66")
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) { updateVolumes() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val mixRow = makeRow()
        val spMix = Spinner(this).apply {
            val opts = listOf("Oprit" to 0, "5s" to 5, "10s" to 10, "15s" to 15, "20s" to 20, "25s" to 25, "30s" to 30)
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, opts.map { "Auto-Mix: ${it.first}" })
            setSelection(opts.indexOfFirst { it.second == autoMixSec }.coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    autoMixSec = opts[pos].second
                    txtXfInfo.text = if (autoMixSec > 0) "Auto-Mix: ${autoMixSec}s" else "Manual"
                    (v as? TextView)?.setTextColor(Color.parseColor("#FDE68A"))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
        }
        val spCurve = Spinner(this).apply {
            val opts = listOf("Equal-Power" to "equal_power", "Liniară" to "linear")
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, opts.map { it.first })
            setSelection(if (crossfaderCurve == "linear") 1 else 0)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    crossfaderCurve = opts[pos].second
                    updateVolumes()
                    (v as? TextView)?.setTextColor(Color.parseColor("#67E8F9"))
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
        }
        mixRow.addView(spMix); mixRow.addView(spCurve)

        cardAutoMix.addView(xfHdr); cardAutoMix.addView(seekCrossfader); cardAutoMix.addView(mixRow)
        col.addView(cardAutoMix)
        sv.addView(col)
        return sv
    }

    private fun buildPlaylistTab(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Action row (Strict Single-Folder Zero-Copy!)
        val actRow = makeRow().apply { setPadding(0, 0, 0, dp(4)) }
        actRow.addView(makeBtn("📂 Alege Dosar", "#34D399", 7, 5, 10f) { pickFolderLauncher.launch(null) })
        actRow.addView(makeBtn("🔄", "#67E8F9", 7, 5, 10f) {
            if (selectedPlaylistFolderUri.isNotEmpty()) ingestSafTree(Uri.parse(selectedPlaylistFolderUri), false)
            else setStatus("Alege mai întâi un dosar cu 📂 Alege Dosar.")
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
        actRow.addView(makeBtn("📥 M3U8", "#FDE68A", 6, 5, 10f) { importM3uLauncher.launch(arrayOf("*/*")) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
        actRow.addView(makeBtn("💾 M3U8", "#34D399", 6, 5, 10f) { exportM3uLauncher.launch("Playlist_DJ_GOP.m3u8") }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
        actRow.addView(makeBtn("🗑️", "#FDA4AF", 7, 5, 10f) {
            AlertDialog.Builder(this).setTitle("Golește Playlist?").setMessage("Nu șterge fișierele din telefon, doar lista din aplicație.")
                .setPositiveButton("Da") { _, _ -> scope.launch { withContext(Dispatchers.IO) { db.clearTracks() }; priorityQueue.clear(); reloadPlaylist() } }
                .setNegativeButton("Nu", null).show()
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
        col.addView(actRow)

        txtDbInfo = TextView(this).apply {
            text = "Zero-Copy SQLite: 0 KB (nu copiază melodiile!)"
            textSize = 9f; setTextColor(Color.parseColor("#6EE7B7"))
            setPadding(dp(2), 0, dp(2), dp(3))
        }
        col.addView(txtDbInfo)

        // Sub-tabs
        val tRow = makeRow().apply { setPadding(0, 0, 0, dp(4)) }
        btnTabAll = makeBtn("Toate (0)", "#22D3EE", 6, 4, 10f) { activePlaylistTab = "all"; reloadPlaylist() }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) } }
        btnTabFav = makeBtn("★ Fav (0)", "#FBBF24", 6, 4, 10f) { activePlaylistTab = "fav"; reloadPlaylist() }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) } }
        btnTabQueue = makeBtn("⏭ (0)", "#FCD34D", 6, 4, 10f) { activePlaylistTab = "queue"; reloadPlaylist() }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) } }
        btnTabHist = makeBtn("Istoric", "#CBD5E1", 6, 4, 10f) { activePlaylistTab = "history"; reloadPlaylist() }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        tRow.addView(btnTabAll); tRow.addView(btnTabFav); tRow.addView(btnTabQueue); tRow.addView(btnTabHist)
        col.addView(tRow)

        // Search + Sort (Debounced SQLite!)
        val sRow = makeRow().apply { setPadding(0, 0, 0, dp(4)) }
        edtSearch = EditText(this).apply {
            hint = "🔍 Caută în 20.000+ piese (instant)..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 12f
            isSingleLine = true
            setBackgroundResource(R.drawable.bg_deep)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    searchJob?.cancel()
                    searchJob = scope.launch { delay(180); reloadPlaylist() }
                }
            })
        }
        val btnSort = makeBtn("A→Z", "#67E8F9", 8, 6, 10f) {
            sortBy = when (sortBy) { "added" -> "name_asc"; "name_asc" -> "name_desc"; else -> "added" }
            setStatus("Sortare: $sortBy")
            reloadPlaylist()
        }
        val bBg = makeBtn("🖼️ Poze (0)", "#C084FC", 6, 6, 9f) { showBgManagerDialog(false) }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) }
        }
        btnMainBgList = bBg
        sRow.addView(edtSearch); sRow.addView(btnSort); sRow.addView(bBg)
        col.addView(sRow)

        // RecyclerView with faded Radio Haimana logo watermark
        val box = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_deep)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        mainBgView = BackgroundMediaView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        trackAdapter = TrackAdapter(
            onFav = { t ->
                t.isFavorite = !t.isFavorite
                scope.launch { withContext(Dispatchers.IO) { db.setFavorite(t.uri, t.isFavorite) }; reloadPlaylist() }
            },
            onCue = { t -> toggleCue(t) },
            onQueue = { t -> priorityQueue.add(t.uri); updateAdapterStates(); setStatus("⏭ Urmează: ${t.title}") },
            onP1 = { t -> loadTrackOnDeck(1, t, true) },
            onP2 = { t -> loadTrackOnDeck(2, t, true) },
            onDelete = { t ->
                if (activePlaylistTab == "queue") priorityQueue.remove(t.uri)
                else scope.launch { withContext(Dispatchers.IO) { db.deleteTrack(t.uri) }; reloadPlaylist() }
                reloadPlaylist()
            }
        )
        rvPlaylist = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = trackAdapter
            addItemDecoration(DividerItemDecoration(this@MainActivity, DividerItemDecoration.VERTICAL))
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        box.addView(mainBgView); box.addView(rvPlaylist)
        col.addView(box)
        return col
    }

    private fun buildJinglesPadsTab(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // P3 Jingles
        cardP3 = makePanel("#FBBF24")
        val hdr = makeRow()
        txtP3Count = TextView(this).apply { text = "⚡ P3 JINGLES (0)"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FBBF24")); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        hdr.addView(txtP3Count)
        val bp3Agc = makeBtn("AGC", "#94A3B8", 4, 2, 8f) { agcP3 = !agcP3; applyAllAgc(); savePrefs() }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(3) }
        }
        btnP3Agc = bp3Agc
        val bp3Bg = makeBtn("🖼️ (0)", "#C084FC", 4, 2, 8f) { showBgManagerDialog(true) }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(3) }
        }
        btnP3BgList = bp3Bg
        hdr.addView(bp3Agc); hdr.addView(bp3Bg)
        hdr.addView(makeBtn("⚡ Acum", "#FBBF24", 7, 3, 10f) { playNextJingle() })
        hdr.addView(makeBtn("⏹", "#F1F5F9", 7, 3, 10f) { p3.stop(); txtP3Title.text = "Oprit"; updateVolumes() }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })

        val p3ActRow = makeRow().apply { setPadding(0, dp(3), 0, dp(1)) }
        p3ActRow.addView(makeBtn("📂 Alege Dosar", "#E9D5FF", 7, 4, 9f) { pickJingleFolderLauncher.launch(null) })
        p3ActRow.addView(makeBtn("🔄", "#67E8F9", 7, 4, 9f) {
            if (selectedJingleFolderUri.isNotEmpty()) ingestSafTree(Uri.parse(selectedJingleFolderUri), true)
            else setStatus("Alege mai întâi un dosar de jingle-uri cu 📂 Alege Dosar.")
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
        p3ActRow.addView(makeBtn("+Fiș", "#67E8F9", 6, 4, 9f) { pickJingleFilesLauncher.launch(arrayOf("audio/*")) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
        p3ActRow.addView(makeBtn("💾 M3U8", "#34D399", 6, 4, 9f) { exportJinglesM3uLauncher.launch("Jingles_DJ_GOP.m3u8") }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })

        txtP3Title = TextView(this).apply { text = "Pregătit"; textSize = 10f; setTextColor(Color.parseColor("#FDE68A")); setPadding(0, dp(3), 0, dp(3)) }
        val r2 = makeRow()
        btnP3Auto = makeBtn(if (jingleAuto) "⏱ Auto: ON" else "⏱ Auto: OFF", "#FB923C", 6, 3, 9f) {
            jingleAuto = !jingleAuto; btnP3Auto.text = if (jingleAuto) "⏱ Auto: ON" else "⏱ Auto: OFF"; savePrefs()
        }
        val edtMin = EditText(this).apply {
            setText(jingleIntervalMin.toString()); inputType = InputType.TYPE_CLASS_NUMBER; setTextColor(Color.WHITE); textSize = 11f
            setBackgroundResource(R.drawable.bg_deep); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(28)).apply { marginStart = dp(4) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    jingleIntervalMin = s?.toString()?.toIntOrNull()?.coerceIn(1, 60) ?: 5
                    jingleRemainingSec = jingleIntervalMin * 60
                }
            })
        }
        txtP3Countdown = TextView(this).apply { text = "05:00"; textSize = 11f; setTextColor(Color.parseColor("#FBBF24")); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) } }
        btnP3Order = makeBtn(if (jingleRandom) "🔀Rnd" else "🔁Ord", "#F1F5F9", 6, 3, 9f) { jingleRandom = !jingleRandom; btnP3Order.text = if (jingleRandom) "🔀Rnd" else "🔁Ord" }
        btnP3Duck = makeBtn("🦆 Duck", if (jingleDuck) "#22D3EE" else "#94A3B8", 6, 3, 9f) { jingleDuck = !jingleDuck; btnP3Duck.setTextColor(Color.parseColor(if (jingleDuck) "#22D3EE" else "#94A3B8")); updateVolumes() }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } }
        r2.addView(btnP3Auto); r2.addView(edtMin); r2.addView(txtP3Countdown); r2.addView(btnP3Order); r2.addView(btnP3Duck)

        jingleAdapter = TrackAdapter(
            onFav = {}, onCue = { j -> toggleCue(j) },
            onQueue = { j -> jingleQueue.add(j.uri); updateAdapterStates(); setStatus("⏭ Jingle: ${j.title}") },
            onP1 = { j -> playJingle(j) }, onP2 = {},
            onDelete = { j -> scope.launch { withContext(Dispatchers.IO) { db.deleteJingle(j.uri) }; reloadJingles() } },
            isJingleMode = true
        )
        val p3SearchRow = makeRow().apply { setPadding(0, dp(3), 0, dp(1)) }
        val edtP3Search = EditText(this).apply {
            hint = "🔍 Caută jingle..."
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); textSize = 11f
            setBackgroundResource(R.drawable.bg_deep); setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { p3SearchQuery = s?.toString() ?: ""; reloadJingles() }
            })
        }
        val btnP3Sort = makeBtn("⇅", "#67E8F9", 7, 4, 9f) {
            p3SortBy = when (p3SortBy) { "added" -> "name_asc"; "name_asc" -> "name_desc"; else -> "added" }
            setStatus("Sortare P3: $p3SortBy"); reloadJingles()
        }
        p3SearchRow.addView(edtP3Search); p3SearchRow.addView(btnP3Sort)

        val p3Box = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_deep)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(165)).apply { topMargin = dp(3) }
        }
        p3BgView = BackgroundMediaView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rvJingles = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = jingleAdapter
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        p3Box.addView(p3BgView); p3Box.addView(rvJingles)
        cardP3.addView(hdr); cardP3.addView(p3ActRow); cardP3.addView(txtP3Title); cardP3.addView(r2); cardP3.addView(p3SearchRow); cardP3.addView(p3Box)
        col.addView(cardP3)

        // 24 Pads
        val padCard = makePanel("#C084FC")
        val pHdr = makeRow()
        pHdr.addView(TextView(this).apply { text = "📻 24 PAD-URI (Apasă lung: alege audio)"; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E9D5FF")); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        val bPadAgc = makeBtn("AGC", "#94A3B8", 4, 3, 8f) { agcPads = !agcPads; applyAllAgc(); savePrefs() }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(3) }
        }
        btnPadsAgc = bPadAgc
        pHdr.addView(bPadAgc)
        pHdr.addView(makeBtn("⏹ Stop Pad", "#FECDD3", 6, 3, 9f) { stopAllPads() })
        padCard.addView(pHdr)

        val grid = GridLayout(this).apply { columnCount = 4; setPadding(0, dp(4), 0, 0) }
        for (i in 0 until 24) {
            val key = if (i < 8) "F${i + 1}" else "P${i + 1}"
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0; height = dp(46)
                    columnSpec = GridLayout.spec(i % 4, 1f)
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                }
            }
            val b = makeBtn("$key\n---", "#94A3B8", 2, 4, 8.5f) { triggerPad(i) }.apply {
                maxLines = 2
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnLongClickListener { pendingPadIndex = i; pickPadFileLauncher.launch(arrayOf("audio/*")); true }
            }
            val bCue = makeBtn("🎧", "#FCD34D", 2, 2, 9f) { previewPad(i) }.apply {
                layoutParams = LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(1) }
            }
            padBtns.add(b)
            cell.addView(b); cell.addView(bCue)
            grid.addView(cell)
        }
        padCard.addView(grid)
        col.addView(padCard)
        sv.addView(col)
        return sv
    }

    private fun buildEqMicTab(): View {
        val sv = ScrollView(this).apply { isFillViewport = true }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // EQ 10 VERTICAL RAINBOW NEON BANDS
        val eqCard = makePanel("#00FF66").apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = dp(6) }
        }
        val hdr = makeRow()
        val btnPwr = makeBtn(if (eqEnabled) "⏻ EQ: ON" else "⏻ EQ: OFF", "#00FF66", 10, 5, 11f) {}
        btnPwr.setOnClickListener {
            eqEnabled = !eqEnabled
            btnPwr.text = if (eqEnabled) "⏻ EQ: ON" else "⏻ EQ: OFF"
            btnPwr.setTextColor(Color.parseColor(if (eqEnabled) "#00FF66" else "#94A3B8"))
            applyEqToAll(); savePrefs()
        }
        val faders = mutableListOf<VerticalEqFaderView>()
        val valLabels = mutableListOf<TextView>()
        fun setBandUi(idx: Int, dbVal: Int) {
            val c = dbVal.coerceIn(-12, 12)
            eqBands[idx] = c
            faders[idx].valueDb = c
            valLabels[idx].text = "${if (c > 0) "+" else ""}$c"
        }
        val btnFlat = makeBtn("0 dB Flat", "#00F0FF", 10, 5, 11f) {
            for (b in 0..9) setBandUi(b, 0)
            applyEqToAll(); savePrefs()
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) } }
        hdr.addView(btnPwr); hdr.addView(btnFlat)
        eqCard.addView(hdr)

        val presetColors = arrayOf("#0088FF", "#00F0FF", "#00FF66", "#FFE600", "#FF2E93")
        val presetRow = makeRow().apply { setPadding(0, dp(5), 0, dp(4)) }
        for (s in 0 until 5) {
            val slot = s
            val bLoad = makeBtn("Mod ${s + 1}", presetColors[s], 2, 5, 10f) {
                for (b in 0..9) setBandUi(b, eqPresets[slot][b])
                applyEqToAll(); savePrefs()
                setStatus("🎚️ EQ încărcat: Mod ${slot + 1}")
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) }
                setOnLongClickListener {
                    for (b in 0..9) eqPresets[slot][b] = eqBands[b]
                    savePrefs()
                    setStatus("💾 EQ salvat în Mod ${slot + 1}")
                    true
                }
            }
            presetRow.addView(bLoad)
        }
        eqCard.addView(presetRow)

        val labels = arrayOf("60", "170", "310", "600", "1K", "3K", "6K", "12K", "14K", "16K")
        val bandHex = arrayOf("#0088FF", "#00C8FF", "#00F0FF", "#00FF66", "#A3FF00", "#FFE600", "#FF9100", "#FF5500", "#FF1744", "#FF2E93")

        // 10 vertical columns with generous spacing & touch isolation (HorizontalScrollView only if screen is super narrow)
        val bandsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(4) }
        }
        for (i in 0 until 10) {
            val idx = i
            val colColor = Color.parseColor(bandHex[i])
            val bCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.bg_deep)
                setPadding(dp(1), dp(4), dp(1), dp(4))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginEnd = if (i < 9) dp(2) else 0
                }
            }
            val valTv = TextView(this).apply {
                text = "${if (eqBands[i] > 0) "+" else ""}${eqBands[i]}"
                textSize = 9.5f; setTypeface(null, Typeface.BOLD); setTextColor(colColor); gravity = Gravity.CENTER
            }
            val btnPlus = TextView(this).apply {
                text = "+"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, dp(2))
                setOnClickListener { setBandUi(idx, eqBands[idx] + 1); applyEqToAll(); savePrefs() }
            }
            val fader = VerticalEqFaderView(this, colColor).apply {
                valueDb = eqBands[idx]
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                minimumHeight = dp(180)
                onValueChanged = { dbVal, _ ->
                    eqBands[idx] = dbVal
                    valTv.text = "${if (dbVal > 0) "+" else ""}$dbVal"
                    applyEqToAll()
                }
                onDragFinished = { savePrefs() }
            }
            val btnMinus = TextView(this).apply {
                text = "−"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, dp(2))
                setOnClickListener { setBandUi(idx, eqBands[idx] - 1); applyEqToAll(); savePrefs() }
            }
            val lblFreq = TextView(this).apply {
                text = labels[i]; textSize = 8.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
            }
            faders.add(fader); valLabels.add(valTv)
            bCol.addView(valTv); bCol.addView(btnPlus); bCol.addView(fader); bCol.addView(btnMinus); bCol.addView(lblFreq)
            bandsRow.addView(bCol)
        }
        eqCard.addView(bandsRow)
        col.addView(eqCard)

        // Mic / PTT Ducking
        val micCard = makePanel("#FF1744").apply {
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        micCard.addView(TextView(this).apply { text = "🎙️ Microfon & PTT (Reducere automată muzică)"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FF5277")); setPadding(0, 0, 0, dp(8)) })
        val mr = makeRow()
        val btnMic = makeBtn("🎙️ MIC: OFF", "#94A3B8", 12, 10, 11f) {}
        btnMic.setOnClickListener {
            micOn = !micOn
            btnMic.text = if (micOn) "🎙️ MIC: ON" else "🎙️ MIC: OFF"
            btnMic.setTextColor(Color.parseColor(if (micOn) "#00FF66" else "#94A3B8"))
            updateVolumes()
        }
        val btnPtt = makeBtn("🗣️ PTT (Ține apăsat)", "#FFE600", 14, 10, 11f) {}.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6); marginEnd = dp(6) }
            setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { pttHeld = true; text = "🔴 ACTIV ($pttDuckPct%)"; setTextColor(Color.parseColor("#FF1744")); updateVolumes(); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { pttHeld = false; text = "🗣️ PTT (Ține apăsat)"; setTextColor(Color.parseColor("#FFE600")); updateVolumes(); true }
                    else -> false
                }
            }
        }
        val spDuck = Spinner(this).apply {
            val vals = listOf(10, 15, 20, 25)
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, vals.map { "$it%" })
            setSelection(vals.indexOf(pttDuckPct).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    pttDuckPct = vals[pos]
                    (v as? TextView)?.setTextColor(Color.parseColor("#FFE600"))
                    updateVolumes()
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(38))
        }
        mr.addView(btnMic); mr.addView(btnPtt); mr.addView(spDuck)
        micCard.addView(mr)
        col.addView(micCard)

        sv.addView(col)
        return sv
    }

    private fun buildSettingsTab(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // HTTPS Stream URL
        val stCard = makePanel("#34D399")
        stCard.addView(TextView(this).apply { text = "🌐 Stream Live URL (HTTPS)"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#67E8F9")) })
        val edtStream = EditText(this).apply { hint = "https://haimanaradio.go.ro/live"; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); setBackgroundResource(R.drawable.bg_deep); setPadding(dp(8), dp(6), dp(8), dp(6)); textSize = 12f }
        val sr = makeRow().apply { setPadding(0, dp(4), 0, 0) }
        sr.addView(makeBtn("▶ Încarcă pe P1", "#22D3EE", 10, 6, 10f) {
            val u = edtStream.text.toString().trim()
            if (u.startsWith("http")) { p1.load(u, "🌐 LIVE STREAM", true); txtP1Title.text = "🌐 $u"; updateForegroundAndTitle() }
        })
        stCard.addView(edtStream); stCard.addView(sr)
        col.addView(stCard)

        // HTTPS Auto-Title (NO hardcoded password!)
        val atCard = makePanel("#FBBF24")
        atCard.addView(TextView(this).apply { text = "🎵 Auto-Titlu HTTPS către Server"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#FDE68A")) })
        val edtUrl = EditText(this).apply { setText(httpsServerUrl); hint = "https://domeniu.ro/api/now-playing"; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); setBackgroundResource(R.drawable.bg_deep); setPadding(dp(8), dp(6), dp(8), dp(6)); textSize = 11f }
        val edtPass = EditText(this).apply { setText(httpsServerPass); hint = "Parolă server (opțional)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE); setBackgroundResource(R.drawable.bg_deep); setPadding(dp(8), dp(6), dp(8), dp(6)); textSize = 11f; layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) } }
        val atr = makeRow().apply { setPadding(0, dp(4), 0, 0) }
        val btnSaveAt = makeBtn("💾 Salvează & Trimite", "#34D399", 10, 6, 10f) {
            httpsServerUrl = edtUrl.text.toString().trim()
            httpsServerPass = edtPass.text.toString()
            savePrefs()
            lastTitleSent = ""
            updateForegroundAndTitle()
            setStatus("💾 Setări HTTPS Auto-Titlu salvate.")
        }
        val btnPickTxt = makeBtn("📄 Salvează now_playing.txt", "#67E8F9", 8, 6, 9f) {
            pickNowPlayingTxtLauncher.launch("now_playing.txt")
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } }
        atr.addView(btnSaveAt); atr.addView(btnPickTxt)
        atCard.addView(edtUrl); atCard.addView(edtPass); atCard.addView(atr)
        col.addView(atCard)

        // Sleep Timer
        val slCard = makePanel("#C084FC")
        slCard.addView(TextView(this).apply { text = "⏲️ Sleep Timer (Oprire automată)"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#E9D5FF")) })
        val slRow = makeRow().apply { setPadding(0, dp(4), 0, 0) }
        listOf("OFF" to 0, "15m" to 15, "30m" to 30, "60m" to 60).forEach { (lbl, m) ->
            slRow.addView(makeBtn(lbl, "#F1F5F9", 10, 6, 10f) {
                sleepEndMs = if (m > 0) System.currentTimeMillis() + m * 60_000L else 0L
                setStatus(if (m > 0) "⏲️ Sleep Timer: $m minute" else "⏲️ Sleep Timer oprit")
            }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(3) } })
        }
        slCard.addView(slRow)
        col.addView(slCard)

        // About Button
        col.addView(makeBtn("ℹ️ Despre DJ GOP Ovidiu Studio Profesional", "#67E8F9", 12, 10, 11f) { showAboutDialog() })

        sv.addView(col)
        return sv
    }

    // ---------------- STRICT SINGLE-FOLDER ZERO-COPY SCANNING ----------------
    private fun ingestSafUris(uris: List<Uri>, isJingle: Boolean) {
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                val batch = ArrayList<Triple<String, String, String>>()
                for (u in uris) {
                    try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                    val name = getDisplayName(u)
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                    if (ext !in audioExts) continue
                    batch.add(Triple(u.toString(), name.substringBeforeLast('.'), ext.uppercase(Locale.getDefault())))
                }
                if (isJingle) db.insertJinglesBatch(batch) else db.insertTracksBatch(batch)
            }
            if (isJingle) reloadJingles() else reloadPlaylist()
            setStatus("✅ Adăugate $added fișiere (doar linkuri, 0 MB copiați).")
        }
    }

    private fun ingestSafTree(treeUri: Uri, isJingle: Boolean) {
        try { contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        if (isJingle) selectedJingleFolderUri = treeUri.toString() else selectedPlaylistFolderUri = treeUri.toString()
        savePrefs()
        setStatus("⏳ Citire rapidă STRICT din dosarul ales (fără subdosare)...")
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                val batch = ArrayList<Triple<String, String, String>>(1024)
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                )
                contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                    val idCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (c.moveToNext()) {
                        val mime = if (mimeCol >= 0) c.getString(mimeCol) ?: "" else ""
                        // Ignore subfolders completely!
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                        val name = if (nameCol >= 0) c.getString(nameCol) ?: continue else continue
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                        if (ext !in audioExts) continue
                        val childId = if (idCol >= 0) c.getString(idCol) ?: continue else continue
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                        batch.add(Triple(fileUri, name.substringBeforeLast('.'), ext.uppercase(Locale.getDefault())))
                    }
                }
                if (isJingle) {
                    db.clearJingles()
                    db.insertJinglesBatch(batch)
                } else {
                    db.clearTracks()
                    db.insertTracksBatch(batch)
                }
            }
            if (isJingle) { jingleQueue.clear(); reloadJingles() } else { priorityQueue.clear(); reloadPlaylist() }
            setStatus("✅ Încărcate $added piese STRICT din dosarul selectat (SQLite: ${db.getDatabaseSizeKb(this@MainActivity)} KB).")
        }
    }

    private fun exportPlaylistM3u8(uri: Uri) {
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                val items = db.queryTracks("", false, "added")
                contentResolver.openOutputStream(uri)?.use { os ->
                    OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                        w.write("#EXTM3U\n")
                        for (t in items) {
                            w.write("#EXTINF:-1,${t.title}\n")
                            w.write("${t.uri}\n")
                        }
                    }
                }
                items.size
            }
            setStatus("💾 Exportat M3U8 ($count piese).")
        }
    }

    private fun exportJinglesM3u8(uri: Uri) {
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                val items = db.getAllJingles()
                contentResolver.openOutputStream(uri)?.use { os ->
                    OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                        w.write("#EXTM3U\n")
                        for (j in items) {
                            w.write("#EXTINF:-1,${j.title}\n")
                            w.write("${j.uri}\n")
                        }
                    }
                }
                items.size
            }
            setStatus("💾 Exportat Jingles M3U8 ($count piese).")
        }
    }

    private fun importPlaylistM3u8(uri: Uri) {
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                val batch = ArrayList<Triple<String, String, String>>()
                var pendingTitle: String? = null
                contentResolver.openInputStream(uri)?.use { ins ->
                    BufferedReader(InputStreamReader(ins, Charsets.UTF_8)).useLines { lines ->
                        for (raw in lines) {
                            val line = raw.trim()
                            if (line.isEmpty()) continue
                            if (line.startsWith("#EXTINF:", true)) {
                                pendingTitle = line.substringAfter(',', "").trim().ifEmpty { null }
                                continue
                            }
                            if (line.startsWith("#")) continue
                            val title = pendingTitle ?: Uri.decode(line).substringAfterLast('/').substringBeforeLast('.')
                            val ext = Uri.decode(line).substringAfterLast('.', "MP3").uppercase(Locale.getDefault()).take(5)
                            batch.add(Triple(line, title, ext))
                            pendingTitle = null
                        }
                    }
                }
                db.insertTracksBatch(batch)
            }
            reloadPlaylist()
            setStatus("📥 Importat M3U8: +$added piese.")
        }
    }

    private fun getDisplayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0) ?: "Audio"
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Audio"
    }

    private fun reloadPlaylist() {
        val q = edtSearch.text?.toString() ?: ""
        scope.launch {
            val (list, totalCnt, favCnt, dbKb) = withContext(Dispatchers.IO) {
                val items = when (activePlaylistTab) {
                    "fav" -> db.queryTracks(q, true, sortBy)
                    "queue" -> {
                        val all = db.queryTracks("", false, "added").associateBy { it.uri }
                        priorityQueue.mapNotNull { all[it] }
                    }
                    "history" -> db.getHistory().mapIndexed { i, h -> TrackItem(i.toLong(), h.uri, "[${h.time} ${h.source}] ${h.title}", "") }
                    else -> db.queryTracks(q, false, sortBy)
                }
                Quad(items, db.getTrackCount(), db.getFavoriteCount(), db.getDatabaseSizeKb(this@MainActivity))
            }
            trackAdapter.items = list
            btnTabAll.text = "Toate ($totalCnt)"
            btnTabFav.text = "★ Fav ($favCnt)"
            btnTabQueue.text = "⏭ (${priorityQueue.size})"
            txtDbInfo.text = "Zero-Copy SQLite: $totalCnt piese = $dbKb KB (0 MB audio copiat!)"
            updateAdapterStates()
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun reloadJingles() {
        scope.launch {
            val list = withContext(Dispatchers.IO) { db.queryJingles(p3SearchQuery, p3SortBy) }
            jingleAdapter.items = list
            txtP3Count.text = "⚡ P3 JINGLES (${list.size})"
            updateAdapterStates()
        }
    }

    private fun restorePads() {
        val saved = db.getPads()
        for ((idx, pair) in saved) {
            if (idx in 0..23) {
                padUris[idx] = pair.second
                val key = if (idx < 8) "F${idx + 1}" else "P${idx + 1}"
                padBtns[idx].text = "$key\n${pair.first.take(12)}"
                padBtns[idx].setTextColor(Color.parseColor("#6EE7B7"))
            }
        }
    }

    private fun updateAdapterStates() {
        trackAdapter.p1Uri = p1.currentUri
        trackAdapter.p2Uri = p2.currentUri
        trackAdapter.cueUri = cuePlayer.currentUri.takeIf { cuePlayer.isPlaying } ?: ""
        trackAdapter.queueSet = priorityQueue.mapIndexed { i, u -> u to i }.toMap()
        trackAdapter.notifyDataSetChanged()

        jingleAdapter.cueUri = p3.currentUri.takeIf { p3.isPlaying } ?: ""
        jingleAdapter.queueSet = jingleQueue.mapIndexed { i, u -> u to i }.toMap()
        jingleAdapter.notifyDataSetChanged()
    }

    // ---------------- PLAYBACK & AUTO-MIX ----------------
    private fun loadTrackOnDeck(deck: Int, item: TrackItem, autoPlay: Boolean) {
        val pl = if (deck == 1) p1 else p2
        pl.applyPitch(0f)
        if (deck == 1) seekP1Pitch.progress = 160 else seekP2Pitch.progress = 160
        pl.setAgcEnabled(if (deck == 1) agcP1 else agcP2)
        pl.load(item.uri, item.title, autoPlay)
        (if (deck == 1) wfP1 else wfP2).loadUriAsync(scope, item.uri)
        if (autoPlay && mainBgOnTrack) advanceBg(false)
        pl.updateEq(eqBands, eqEnabled)
        if (deck == 1) txtP1Title.text = item.title else txtP2Title.text = item.title
        refreshCueLabels(deck)
        if (autoPlay) {
            val tm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            scope.launch(Dispatchers.IO) { db.addHistory(tm, "P$deck", item.title, item.uri) }
            // Auto-center active track
            val pos = trackAdapter.items.indexOfFirst { it.uri == item.uri }
            if (pos >= 0) (rvPlaylist.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(pos, rvPlaylist.height / 2)
        }
        updateAdapterStates()
        updateForegroundAndTitle()
    }

    private fun pickNextTrack(deck: Int): TrackItem? {
        val list = trackAdapter.items.takeIf { activePlaylistTab != "history" && activePlaylistTab != "queue" } ?: return null
        if (priorityQueue.isNotEmpty()) {
            val u = priorityQueue.removeAt(0)
            val found = list.firstOrNull { it.uri == u }
            updateAdapterStates()
            if (found != null) return found
        }
        if (list.isEmpty()) return null
        val rnd = if (deck == 1) p1Random else p2Random
        val rep = if (deck == 1) p1RepList else p2RepList
        val curUri = (if (deck == 1) p1 else p2).currentUri
        val idx = list.indexOfFirst { it.uri == curUri }
        if (rnd) return list[rng.nextInt(list.size)]
        if (idx < 0) return list[0]
        if (idx + 1 < list.size) return list[idx + 1]
        return if (rep) list[0] else null
    }

    private fun onDeckEnded(deck: Int) {
        val pl = if (deck == 1) p1 else p2
        if ((deck == 1 && p1RepOne) || (deck == 2 && p2RepOne)) { pl.seekTo(0); pl.play(); return }
        if (!autoMixActive) {
            val next = pickNextTrack(deck)
            if (next != null) loadTrackOnDeck(deck, next, true)
            else { pl.stop(); updateForegroundAndTitle() }
        }
    }

    private fun stepDeck(deck: Int, dir: Int) {
        val list = trackAdapter.items
        if (list.isEmpty()) return
        if (dir > 0) { pickNextTrack(deck)?.let { loadTrackOnDeck(deck, it, true) }; return }
        val idx = list.indexOfFirst { it.uri == (if (deck == 1) p1 else p2).currentUri }
        loadTrackOnDeck(deck, list[if (idx > 0) idx - 1 else list.lastIndex], true)
    }

    private fun toggleDeck(deck: Int) {
        val pl = if (deck == 1) p1 else p2
        if (pl.currentUri.isEmpty()) { pickNextTrack(deck)?.let { loadTrackOnDeck(deck, it, true) }; return }
        if (pl.isPlaying) pl.pause() else pl.play()
        updateForegroundAndTitle()
    }

    private fun triggerHotCue(deck: Int, idx: Int) {
        val pl = if (deck == 1) p1 else p2
        if (!pl.isPrepared) return
        if (pl.hotCuesMs[idx] >= 0) { pl.seekTo(pl.hotCuesMs[idx]); if (!pl.isPlaying) pl.play() }
        else { pl.hotCuesMs[idx] = pl.currentPositionMs; refreshCueLabels(deck) }
    }

    private fun refreshCueLabels(deck: Int) {
        val pl = if (deck == 1) p1 else p2
        val btns = if (deck == 1) btnP1Cues else btnP2Cues
        val col = if (deck == 1) "#22D3EE" else "#FB923C"
        for (i in 0..3) {
            val ms = pl.hotCuesMs[i]
            btns[i].text = if (ms >= 0) "C${i + 1} ${fmtMs(ms)}" else "C${i + 1}"
            btns[i].setTextColor(Color.parseColor(if (ms >= 0) col else "#94A3B8"))
        }
    }

    private fun toggleCue(t: TrackItem) {
        if (cuePlayer.isPlaying && cuePlayer.currentUri == t.uri) { stopCue(); return }
        cuePlayer.load(t.uri, t.title, true)
        updateAdapterStates()
    }
    private fun stopCue() { cuePlayer.stop(); updateAdapterStates() }

    private fun playNextJingle() {
        val list = jingleAdapter.items
        if (jingleQueue.isNotEmpty()) {
            val u = jingleQueue.removeAt(0)
            list.firstOrNull { it.uri == u }?.let { playJingle(it); return }
        }
        if (list.isEmpty()) return
        jingleIndex = if (jingleRandom) rng.nextInt(list.size) else (jingleIndex + 1) % list.size
        playJingle(list[jingleIndex])
    }

    private fun playJingle(j: TrackItem) {
        p3.setAgcEnabled(agcP3)
        p3.load(j.uri, j.title, true)
        if (p3BgOnTrack) advanceBg(true)
        txtP3Title.text = "⚡ ${j.title}"
        val pos = jingleAdapter.items.indexOfFirst { it.uri == j.uri }
        if (pos >= 0) (rvJingles.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(pos, rvJingles.height / 2)
        updateVolumes(); updateAdapterStates(); updateForegroundAndTitle()
    }

    private fun triggerPad(idx: Int) {
        val u = padUris[idx] ?: run { setStatus("Pad gol. Apasă lung pentru a alege audio."); return }
        val pl = DeckPlayer(this)
        pl.baseVolume = padsVolume
        pl.setAgcEnabled(agcPads)
        val pName = padBtns.getOrNull(idx)?.text?.toString()?.substringAfter("\n")?.takeIf { it != "---" } ?: "Pad ${idx + 1}"
        pl.onStarted = { handler.post { updateForegroundAndTitle() } }
        pl.onEnded = { handler.post { activePads.remove(pl); pl.release(); updateForegroundAndTitle() } }
        pl.load(u, pName, true)
        activePads.add(pl)
    }
    private fun stopAllPads() { activePads.forEach { it.release() }; activePads.clear() }

    private fun updateVolumes() {
        var duck = 1.0f
        if (pttHeld) duck = min(duck, pttDuckPct / 100f)
        if (p3.isPlaying && jingleDuck) duck = min(duck, 0.22f)

        var xf1 = 1f; var xf2 = 1f
        if (crossfaderEnabled) {
            val pos = seekCrossfader.progress / 100.0
            if (crossfaderCurve == "equal_power") {
                xf1 = if (pos <= 0.02) 1f else if (pos >= 0.98) 0f else cos(pos * 0.5 * PI).toFloat()
                xf2 = if (pos <= 0.02) 0f else if (pos >= 0.98) 1f else sin(pos * 0.5 * PI).toFloat()
            } else {
                xf1 = if (pos <= 0.5) 1f else max(0.0, 1.0 - (pos - 0.5) * 2.0).toFloat()
                xf2 = if (pos >= 0.5) 1f else max(0.0, pos * 2.0).toFloat()
            }
        }
        p1.externalMult = xf1 * duck
        p2.externalMult = xf2 * duck
        p3.externalMult = 1.0f
    }

    private fun startAutoMix(fromDeck: Int) {
        if (autoMixActive || autoMixSec <= 0) return
        val toDeck = if (fromDeck == 1) 2 else 1
        val next = pickNextTrack(toDeck) ?: return
        autoMixActive = true
        loadTrackOnDeck(toDeck, next, true)
        val startXf = seekCrossfader.progress.toDouble()
        val targetXf = if (toDeck == 1) 0.0 else 100.0
        val steps = max(20, autoMixSec * 10)
        var tick = 0
        autoMixTimer?.let { handler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                tick++
                seekCrossfader.progress = (startXf + (targetXf - startXf) * min(1.0, tick.toDouble() / steps)).toInt()
                updateVolumes()
                if (tick >= steps) {
                    autoMixActive = false
                    (if (fromDeck == 1) p1 else p2).stop()
                    updateForegroundAndTitle()
                } else handler.postDelayed(this, 100)
            }
        }
        autoMixTimer = r
        handler.post(r)
    }

    private fun applyEqToAll() { p1.updateEq(eqBands, eqEnabled); p2.updateEq(eqBands, eqEnabled); p3.updateEq(eqBands, eqEnabled) }

    // ---------------- UI LOOP & FOREGROUND / HTTPS ----------------
    private fun startUiLoop() {
        val r = object : Runnable {
            override fun run() {
                val any = p1.isPlaying || p2.isPlaying || p3.isPlaying || activePads.any { it.isPlaying }
                p1.checkLoop(); p2.checkLoop()

                // Always check Auto-Mix even when screen is off!
                checkAutoMixTrigger(1, p1)
                checkAutoMixTrigger(2, p2)

                if (isVisible) {
                    syncVisualizerToActiveDeck()
                    val lvl = maxOf(if (p1.isPlaying) p1.baseVolume else 0f, if (p2.isPlaying) p2.baseVolume else 0f, if (p3.isPlaying) p3.baseVolume else 0f)
                    organView.tick(any, lvl)
                    updateDeckBar(1, p1, txtP1Time, seekP1, btnP1Play)
                    updateDeckBar(2, p2, txtP2Time, seekP2, btnP2Play)
                }

                secTick++
                if (secTick >= 20) {
                    secTick = 0
                    if (jingleAuto && jingleAdapter.items.isNotEmpty() && !p3.isPlaying) {
                        jingleRemainingSec = (jingleRemainingSec - 1).coerceAtLeast(0)
                        txtP3Countdown.text = fmtMs(jingleRemainingSec * 1000)
                        if (jingleRemainingSec <= 0) { jingleRemainingSec = jingleIntervalMin * 60; playNextJingle() }
                    }
                    if (mainBgIntervalMin > 0 && mainBgList.size > 1) {
                        mainBgRemainingSec = (mainBgRemainingSec - 1).coerceAtLeast(0)
                        if (mainBgRemainingSec <= 0) { mainBgRemainingSec = mainBgIntervalMin * 60; advanceBg(false) }
                    }
                    if (p3BgIntervalMin > 0 && p3BgList.size > 1) {
                        p3BgRemainingSec = (p3BgRemainingSec - 1).coerceAtLeast(0)
                        if (p3BgRemainingSec <= 0) { p3BgRemainingSec = p3BgIntervalMin * 60; advanceBg(true) }
                    }
                    checkScheduledEvents()
                    updateForegroundAndTitle()
                    if (sleepEndMs > 0 && System.currentTimeMillis() >= sleepEndMs) {
                        sleepEndMs = 0L; p1.stop(); p2.stop(); p3.stop(); updateForegroundAndTitle(); setStatus("⏲️ Sleep Timer expirat.")
                    }
                }
                handler.postDelayed(this, if (isVisible) 50 else 500)
            }
        }
        handler.post(r)
    }

    private fun updateDeckBar(deck: Int, pl: DeckPlayer, txt: TextView, seek: SeekBar, btn: TextView) {
        btn.text = if (pl.isPlaying) "⏸ Pauză" else "▶ Play"
        val cur = pl.currentPositionMs; val dur = pl.durationMs; val rem = (dur - cur).coerceAtLeast(0)
        txt.text = "${fmtMs(cur)} / -${fmtMs(rem)}"
        if (dur > 0) {
            val frac = (cur.toDouble() / dur).toFloat()
            if (!seek.isPressed) seek.progress = (frac * 1000).toInt()
            val wf = if (deck == 1) wfP1 else wfP2
            wf.setProgress(frac)
            wf.setHotCues(pl.hotCuesMs, dur)
        }
    }

    private fun checkAutoMixTrigger(deck: Int, pl: DeckPlayer) {
        if (pl.isPlaying && autoMixSec > 0 && !autoMixActive) {
            val dur = pl.durationMs
            val rem = (dur - pl.currentPositionMs).coerceAtLeast(0)
            if (dur > (autoMixSec + 2) * 1000 && rem <= autoMixSec * 1000) {
                startAutoMix(deck)
            }
        }
    }

    private fun updateForegroundAndTitle() {
        val actPad = activePads.lastOrNull { it.isPlaying && it.currentTitle.isNotEmpty() }
        val any = p1.isPlaying || p2.isPlaying || p3.isPlaying || p1.isLoading || p2.isLoading || p3.isLoading || autoMixActive || actPad != null
        val title = when {
            p3.isPlaying -> p3.currentTitle
            actPad != null -> actPad.currentTitle
            p1.isPlaying && p2.isPlaying -> {
                val useP2 = crossfaderEnabled && seekCrossfader.progress > 50
                if (useP2) p2.currentTitle else p1.currentTitle
            }
            p1.isPlaying -> p1.currentTitle
            p2.isPlaying -> p2.currentTitle
            else -> ""
        }
        StudioForegroundService.update(this, any, if (title.isNotEmpty()) title else "DJ GOP Ovidiu Studio")
        if (autoTitleEnabled && title.isNotEmpty() && title != lastTitleSent) {
            lastTitleSent = title
            if (httpsServerUrl.startsWith("https://", true)) pushHttpsTitle(title)
            if (nowPlayingTxtUri.isNotEmpty()) writeNowPlayingTxt(title)
        }
    }

    private fun writeNowPlayingTxt(title: String) {
        val u = nowPlayingTxtUri
        scope.launch(Dispatchers.IO) {
            try {
                contentResolver.openOutputStream(Uri.parse(u), "wt")?.use { it.write(title.toByteArray(Charsets.UTF_8)) }
            } catch (_: Exception) {}
        }
    }

    private fun pushHttpsTitle(title: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val conn = (URL(httpsServerUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 4000; readTimeout = 4000; doOutput = true
                }
                val body = JSONObject().apply {
                    put("title", title); put("song", title)
                    if (httpsServerPass.isNotEmpty()) put("password", httpsServerPass)
                }.toString()
                OutputStreamWriter(conn.outputStream).use { it.write(body) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun showAboutDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(20), dp(16), dp(20), dp(10)); setBackgroundColor(Color.parseColor("#111627"))
        }
        box.addView(ImageView(this).apply { setImageResource(R.drawable.logo); layoutParams = LinearLayout.LayoutParams(dp(150), dp(150)).apply { bottomMargin = dp(10) } })
        box.addView(TextView(this).apply { text = "DJ GOP Ovidiu Studio Profesional"; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#67E8F9")); gravity = Gravity.CENTER })
        box.addView(TextView(this).apply { text = "Telefon & WhatsApp: +40 766 517 650\nCreată și dezvoltată în decembrie 2026\n100% Nativ Android (Zero-Copy SQLite)"; textSize = 12f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)) })
        AlertDialog.Builder(this).setView(box)
            .setPositiveButton("💬 WhatsApp") { _, _ -> try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/40766517650"))) } catch (_: Exception) {} }
            .setNeutralButton("📋 Copiază nr.") { _, _ -> (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("tel", "+40 766 517 650")); setStatus("📋 Copiat: +40 766 517 650") }
            .setNegativeButton("Închide", null).show()
    }

    private fun fmtMs(ms: Int): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    private fun setStatus(msg: String) { txtStatus.text = msg }

    private fun loadPrefs() {
        crossfaderEnabled = prefs.getBoolean("xfOn", true)
        crossfaderCurve = prefs.getString("xfCurve", "equal_power") ?: "equal_power"
        autoMixSec = prefs.getInt("autoMixSec", 10)
        jingleAuto = prefs.getBoolean("jAuto", true)
        jingleIntervalMin = prefs.getInt("jMin", 5)
        jingleRemainingSec = jingleIntervalMin * 60
        jingleRandom = prefs.getBoolean("jRnd", false)
        jingleDuck = prefs.getBoolean("jDuck", true)
        eqEnabled = prefs.getBoolean("eqOn", true)
        eqOrganMode = prefs.getInt("eqOrganMode", 0)
        pttDuckPct = prefs.getInt("pttDuck", 20)
        httpsServerUrl = prefs.getString("httpsUrl", "") ?: ""
        httpsServerPass = prefs.getString("httpsPass", "") ?: ""
        for (i in 0..9) eqBands[i] = prefs.getInt("eq_$i", 0)
        selectedPlaylistFolderUri = prefs.getString("plFolderUri", "") ?: ""
        selectedJingleFolderUri = prefs.getString("jgFolderUri", "") ?: ""
        nowPlayingTxtUri = prefs.getString("npTxtUri", "") ?: ""
        agcP1 = prefs.getBoolean("agcP1", false); agcP2 = prefs.getBoolean("agcP2", false)
        agcP3 = prefs.getBoolean("agcP3", false); agcPads = prefs.getBoolean("agcPads", false)
        loadBgPrefs(false); loadBgPrefs(true); loadSchedPrefs()
        for (s in 0..4) {
            for (b in 0..9) eqPresets[s][b] = prefs.getInt("eqp_${s}_$b", eqPresets[s][b])
        }
    }

    private fun savePrefs() {
        prefs.edit().apply {
            putBoolean("xfOn", crossfaderEnabled)
            putString("xfCurve", crossfaderCurve)
            putInt("autoMixSec", autoMixSec)
            putBoolean("jAuto", jingleAuto)
            putInt("jMin", jingleIntervalMin)
            putBoolean("jRnd", jingleRandom)
            putBoolean("jDuck", jingleDuck)
            putBoolean("eqOn", eqEnabled)
            putInt("eqOrganMode", eqOrganMode)
            putInt("pttDuck", pttDuckPct)
            putString("httpsUrl", httpsServerUrl)
            putString("httpsPass", httpsServerPass)
            for (i in 0..9) putInt("eq_$i", eqBands[i])
            putString("plFolderUri", selectedPlaylistFolderUri)
            putString("jgFolderUri", selectedJingleFolderUri)
            putString("npTxtUri", nowPlayingTxtUri)
            putBoolean("agcP1", agcP1); putBoolean("agcP2", agcP2)
            putBoolean("agcP3", agcP3); putBoolean("agcPads", agcPads)
            for (s in 0..4) {
                for (b in 0..9) putInt("eqp_${s}_$b", eqPresets[s][b])
            }
        }.apply()
        saveBgPrefs(false); saveBgPrefs(true); saveSchedPrefs()
    }

    // ---------------- v2.0 HELPERS: AGC, PAD CUE, BG SLIDESHOW, SCHEDULER ----------------
    private fun applyAllAgc() {
        p1.setAgcEnabled(agcP1); p2.setAgcEnabled(agcP2); p3.setAgcEnabled(agcP3)
        activePads.forEach { it.setAgcEnabled(agcPads) }
        fun style(b: TextView?, on: Boolean) {
            b?.text = if (on) "AGC:ON" else "AGC"
            b?.setTextColor(Color.parseColor(if (on) "#34D399" else "#94A3B8"))
        }
        style(btnP1Agc, agcP1); style(btnP2Agc, agcP2); style(btnP3Agc, agcP3); style(btnPadsAgc, agcPads)
    }

    private fun previewPad(idx: Int) {
        val u = padUris[idx] ?: run { setStatus("Pad gol."); return }
        val name = padBtns.getOrNull(idx)?.text?.toString()?.substringAfter("\n") ?: "Pad ${idx + 1}"
        toggleCue(TrackItem(-100L - idx, u, name, "PAD"))
    }

    private fun applyBackground(isP3: Boolean) {
        val list = if (isP3) p3BgList else mainBgList
        var idx = if (isP3) p3BgIdx else mainBgIdx
        if (list.isNotEmpty() && idx >= list.size) idx = 0
        if (isP3) p3BgIdx = idx else mainBgIdx = idx
        val uri = if (idx in list.indices) list[idx] else ""
        val view = if (isP3) { if (::p3BgView.isInitialized) p3BgView else return } else { if (::mainBgView.isInitialized) mainBgView else return }
        view.fadeEnabled = if (isP3) p3BgFade else mainBgFade
        view.fillMode = if (isP3) p3BgFill else mainBgFill
        view.bgAlpha = if (isP3) p3BgOpacity else mainBgOpacity
        view.load(scope, uri, fallbackLogo = !isP3)
        if (isP3) btnP3BgList?.text = "🖼️ (${list.size})" else btnMainBgList?.text = "🖼️ Poze (${list.size})"
    }

    private fun advanceBg(isP3: Boolean) {
        val list = if (isP3) p3BgList else mainBgList
        if (list.isEmpty()) return
        val rnd = if (isP3) p3BgRandom else mainBgRandom
        val cur = if (isP3) p3BgIdx else mainBgIdx
        val next = if (list.size == 1) 0 else if (rnd) { var r = rng.nextInt(list.size); if (r == cur) r = (r + 1) % list.size; r } else (cur + 1) % list.size
        if (isP3) p3BgIdx = next else mainBgIdx = next
        applyBackground(isP3); savePrefs()
    }

    private fun addBgUris(isP3: Boolean, uris: List<Uri>) {
        val list = if (isP3) p3BgList else mainBgList
        var added = 0
        for (u in uris) {
            try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val s = u.toString()
            if (!list.contains(s)) { list.add(s); added++ }
        }
        if (added > 0) {
            if (isP3 && p3BgIdx < 0) p3BgIdx = 0
            if (!isP3 && mainBgIdx < 0) mainBgIdx = 0
            applyBackground(isP3); savePrefs()
            setStatus("🖼️ Adăugate $added imagini.")
        }
    }

    private fun addBgTree(isP3: Boolean, treeUri: Uri) {
        try { contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                val res = mutableListOf<String>()
                fun walk(docId: String) {
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                    contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val name = c.getString(1) ?: ""
                            val mime = c.getString(2) ?: ""
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) walk(id)
                            else {
                                val ext = name.substringAfterLast(".", "").lowercase(Locale.getDefault())
                                if (ext in imageExts) res.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString())
                            }
                        }
                    }
                }
                try { walk(DocumentsContract.getTreeDocumentId(treeUri)) } catch (_: Exception) {}
                res
            }
            val list = if (isP3) p3BgList else mainBgList
            var added = 0
            found.forEach { if (!list.contains(it)) { list.add(it); added++ } }
            if (added > 0) {
                if (isP3 && p3BgIdx < 0) p3BgIdx = 0
                if (!isP3 && mainBgIdx < 0) mainBgIdx = 0
                applyBackground(isP3); savePrefs()
                setStatus("🖼️ Adăugate $added imagini din dosar.")
            }
        }
    }

    private fun exportBgJson(isP3: Boolean, uri: Uri) {
        val list = if (isP3) p3BgList else mainBgList
        scope.launch(Dispatchers.IO) {
            try {
                val arr = JSONArray(); list.forEach { arr.put(it) }
                contentResolver.openOutputStream(uri)?.use { it.write(arr.toString().toByteArray()) }
                withContext(Dispatchers.Main) { setStatus("💾 Listă poze exportată (${list.size}).") }
            } catch (_: Exception) {}
        }
    }

    private fun importBgJson(isP3: Boolean, uri: Uri) {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val out = mutableListOf<String>()
                try {
                    val txt = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: "[]"
                    val arr = JSONArray(txt)
                    for (i in 0 until arr.length()) out.add(arr.getString(i))
                } catch (_: Exception) {}
                out
            }
            val list = if (isP3) p3BgList else mainBgList
            var added = 0
            loaded.forEach { if (!list.contains(it)) { list.add(it); added++ } }
            if (added > 0) {
                if (isP3 && p3BgIdx < 0) p3BgIdx = 0
                if (!isP3 && mainBgIdx < 0) mainBgIdx = 0
                applyBackground(isP3); savePrefs()
                setStatus("📥 Importate $added imagini din JSON.")
            }
        }
    }

    private fun showBgManagerDialog(isP3: Boolean) {
        val list = if (isP3) p3BgList else mainBgList
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(Color.parseColor("#0B1120")) }
        val r1 = makeRow()
        r1.addView(makeBtn("+Poze", "#67E8F9", 6, 4, 10f) { pendingBgIsP3 = isP3; pickBgFilesLauncher.launch(arrayOf("image/*")) })
        r1.addView(makeBtn("+Dosar", "#E9D5FF", 6, 4, 10f) { pendingBgIsP3 = isP3; pickBgFolderLauncher.launch(null) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } })
        r1.addView(makeBtn("⏭", "#FDE68A", 8, 4, 10f) { advanceBg(isP3) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } })
        r1.addView(makeBtn("💾", "#34D399", 6, 4, 10f) { pendingBgJsonIsP3 = isP3; exportBgJsonLauncher.launch(if (isP3) "poze_p3.json" else "poze_playlist.json") }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } })
        r1.addView(makeBtn("📥", "#FDE68A", 6, 4, 10f) { pendingBgJsonIsP3 = isP3; importBgJsonLauncher.launch(arrayOf("application/json", "*/*")) }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) } })
        box.addView(r1)

        val r2 = makeRow().apply { setPadding(0, dp(6), 0, dp(4)) }
        fun onTrack() = if (isP3) p3BgOnTrack else mainBgOnTrack
        fun fill() = if (isP3) p3BgFill else mainBgFill
        fun fade() = if (isP3) p3BgFade else mainBgFade
        fun rnd() = if (isP3) p3BgRandom else mainBgRandom
        lateinit var bOt: TextView; lateinit var bFill: TextView; lateinit var bFade: TextView; lateinit var bRnd: TextView
        bOt = makeBtn(if (onTrack()) "🎵 ON" else "🎵 OFF", if (onTrack()) "#34D399" else "#94A3B8", 5, 4, 9f) {
            if (isP3) p3BgOnTrack = !p3BgOnTrack else mainBgOnTrack = !mainBgOnTrack
            bOt.text = if (onTrack()) "🎵 ON" else "🎵 OFF"; savePrefs()
        }
        bRnd = makeBtn(if (rnd()) "🔀 Sărite" else "🔁 Rând", "#F1F5F9", 5, 4, 9f) {
            if (isP3) p3BgRandom = !p3BgRandom else mainBgRandom = !mainBgRandom
            bRnd.text = if (rnd()) "🔀 Sărite" else "🔁 Rând"; savePrefs()
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } }
        bFill = makeBtn(if (fill()) "⤢ Umple" else "⤡ Întreagă", if (fill()) "#34D399" else "#94A3B8", 5, 4, 9f) {
            if (isP3) p3BgFill = !p3BgFill else mainBgFill = !mainBgFill
            bFill.text = if (fill()) "⤢ Umple" else "⤡ Întreagă"; applyBackground(isP3); savePrefs()
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } }
        bFade = makeBtn(if (fade()) "✨ Fade:ON" else "✨ Fade:OFF", if (fade()) "#34D399" else "#94A3B8", 5, 4, 9f) {
            if (isP3) p3BgFade = !p3BgFade else mainBgFade = !mainBgFade
            bFade.text = if (fade()) "✨ Fade:ON" else "✨ Fade:OFF"; applyBackground(isP3); savePrefs()
        }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } }
        r2.addView(bOt); r2.addView(bRnd); r2.addView(bFill); r2.addView(bFade)
        box.addView(r2)

        val r3 = makeRow().apply { setPadding(0, dp(4), 0, dp(4)) }
        val timerOpts = listOf("Timer: OFF" to 0, "15 min" to 15, "30 min" to 30, "1 oră" to 60, "2 ore" to 120, "3 ore" to 180, "6 ore" to 360)
        val curInt = if (isP3) p3BgIntervalMin else mainBgIntervalMin
        val spT = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, timerOpts.map { it.first })
            setSelection(timerOpts.indexOfFirst { it.second == curInt }.coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val m = timerOpts[pos].second
                    if (isP3) { p3BgIntervalMin = m; p3BgRemainingSec = m * 60 } else { mainBgIntervalMin = m; mainBgRemainingSec = m * 60 }
                    savePrefs()
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        val sbOp = SeekBar(this).apply {
            max = 100; progress = ((if (isP3) p3BgOpacity else mainBgOpacity) * 100).toInt()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    if (isP3) p3BgOpacity = p / 100f else mainBgOpacity = p / 100f
                    applyBackground(isP3)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { savePrefs() }
            })
        }
        r3.addView(spT); r3.addView(sbOp)
        box.addView(r3)

        val sv = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)) }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun rebuild() {
            listCol.removeAllViews()
            val act = if (isP3) p3BgIdx else mainBgIdx
            list.forEachIndexed { i, u ->
                val row = makeRow().apply { setPadding(dp(4), dp(3), dp(4), dp(3)); if (i == act) setBackgroundColor(Color.parseColor("#1E3A5F")) }
                val name = try { getDisplayName(Uri.parse(u)) } catch (_: Exception) { "Imagine ${i + 1}" }
                row.addView(TextView(this).apply { text = "${i + 1}. $name"; setTextColor(Color.WHITE); textSize = 11f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
                row.addView(makeBtn("▶", "#67E8F9", 6, 2, 10f) { if (isP3) p3BgIdx = i else mainBgIdx = i; applyBackground(isP3); savePrefs(); rebuild() })
                row.addView(makeBtn("✕", "#FDA4AF", 6, 2, 10f) { list.removeAt(i); if (isP3 && p3BgIdx >= list.size) p3BgIdx = list.size - 1; if (!isP3 && mainBgIdx >= list.size) mainBgIdx = list.size - 1; applyBackground(isP3); savePrefs(); rebuild() }.apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(3) } })
                listCol.addView(row)
            }
            if (list.isEmpty()) listCol.addView(TextView(this).apply { text = "Nicio poză adăugată."; setTextColor(Color.GRAY); textSize = 11f; setPadding(dp(8), dp(12), dp(8), dp(12)) })
        }
        rebuild()
        sv.addView(listCol)
        box.addView(sv)

        AlertDialog.Builder(this).setTitle(if (isP3) "🖼️ Poze Fundal P3" else "🖼️ Listă Poze Fundal")
            .setView(box)
            .setNeutralButton("🗑️ Golește") { _, _ -> list.clear(); if (isP3) p3BgIdx = -1 else mainBgIdx = -1; applyBackground(isP3); savePrefs() }
            .setNegativeButton("Închide", null).show()
    }

    private fun checkScheduledEvents() {
        if (schedEvents.isEmpty()) return
        val now = Calendar.getInstance()
        val hhmm = String.format(Locale.US, "%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
        val key = "$today $hhmm"
        if (key == lastSchedMinute) return
        lastSchedMinute = key
        for (ev in schedEvents) {
            if (!ev.enabled || ev.time != hhmm || ev.lastDate == today) continue
            ev.lastDate = today
            if (ev.type == "jingle") {
                if (ev.uri.isNotEmpty()) playJingle(TrackItem(-1, ev.uri, ev.label, "JGL")) else playNextJingle()
            } else if (ev.type == "file" && ev.uri.isNotEmpty()) {
                loadTrackOnDeck(1, TrackItem(-1, ev.uri, ev.label, "AUD"), true)
            }
            setStatus("⏰ Programator: ${ev.label} ($hhmm)")
        }
    }

    private fun showSchedulerDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); setBackgroundColor(Color.parseColor("#0B1120")) }
        val rAdd = makeRow()
        val edtTime = EditText(this).apply { setText("12:00"); hint = "HH:mm"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); textSize = 11f; setBackgroundResource(R.drawable.bg_deep); setPadding(dp(6), dp(4), dp(6), dp(4)); layoutParams = LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT) }
        val spType = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Jingle P3", "Audio P1")) }
        var pickedUri = ""; var pickedLabel = "Următorul Jingle P3"
        val btnPick = makeBtn("📂", "#67E8F9", 6, 4, 10f) {
            pendingSchedCallback = { u, n -> pickedUri = u; pickedLabel = n; setStatus("Fișier ales: $n") }
            pickSchedFileLauncher.launch(arrayOf("audio/*"))
        }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun rebuild() {
            listCol.removeAllViews()
            schedEvents.forEachIndexed { i, ev ->
                val row = makeRow().apply { setPadding(dp(4), dp(3), dp(4), dp(3)) }
                val cb = CheckBox(this).apply {
                    isChecked = ev.enabled; text = "${ev.time} [${ev.type.uppercase()}] ${ev.label}"; setTextColor(Color.WHITE); textSize = 11f
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnCheckedChangeListener { _, chk -> ev.enabled = chk; savePrefs() }
                }
                row.addView(cb)
                row.addView(makeBtn("✕", "#FDA4AF", 6, 2, 10f) { schedEvents.removeAt(i); savePrefs(); rebuild() })
                listCol.addView(row)
            }
        }
        val btnAdd = makeBtn("➕", "#34D399", 8, 4, 11f) {
            val t = edtTime.text.toString().trim()
            if (t.matches(Regex("""^\d{2}:\d{2}$"""))) {
                val tp = if (spType.selectedItemPosition == 0) "jingle" else "file"
                schedEvents.add(SchedEvent(t, tp, pickedUri, pickedLabel, true))
                pickedUri = ""; pickedLabel = "Următorul Jingle P3"
                savePrefs(); rebuild()
            } else setStatus("Format oră invalid (folosește HH:mm).")
        }
        rAdd.addView(edtTime); rAdd.addView(spType); rAdd.addView(btnPick); rAdd.addView(btnAdd)
        box.addView(rAdd)
        val sv = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)) }
        sv.addView(listCol); box.addView(sv)
        rebuild()
        AlertDialog.Builder(this).setTitle("⏰ Programator Orar (Scheduler)").setView(box).setNegativeButton("Închide", null).show()
    }

    private fun loadBgPrefs(isP3: Boolean) {
        val p = if (isP3) "p3bg" else "mbg"
        val list = if (isP3) p3BgList else mainBgList
        list.clear()
        try {
            val arr = JSONArray(prefs.getString("${p}_list", "[]"))
            for (i in 0 until arr.length()) list.add(arr.getString(i))
        } catch (_: Exception) {}
        if (isP3) {
            p3BgIdx = prefs.getInt("${p}_idx", if (list.isNotEmpty()) 0 else -1)
            p3BgRandom = prefs.getBoolean("${p}_rnd", false)
            p3BgIntervalMin = prefs.getInt("${p}_int", 0)
            p3BgRemainingSec = p3BgIntervalMin * 60
            p3BgOnTrack = prefs.getBoolean("${p}_ot", false)
            p3BgFill = prefs.getBoolean("${p}_fill", true)
            p3BgFade = prefs.getBoolean("${p}_fade", true)
            p3BgOpacity = prefs.getFloat("${p}_op", 0.22f)
        } else {
            mainBgIdx = prefs.getInt("${p}_idx", if (list.isNotEmpty()) 0 else -1)
            mainBgRandom = prefs.getBoolean("${p}_rnd", false)
            mainBgIntervalMin = prefs.getInt("${p}_int", 0)
            mainBgRemainingSec = mainBgIntervalMin * 60
            mainBgOnTrack = prefs.getBoolean("${p}_ot", false)
            mainBgFill = prefs.getBoolean("${p}_fill", true)
            mainBgFade = prefs.getBoolean("${p}_fade", true)
            mainBgOpacity = prefs.getFloat("${p}_op", 0.22f)
        }
    }

    private fun saveBgPrefs(isP3: Boolean) {
        val p = if (isP3) "p3bg" else "mbg"
        val list = if (isP3) p3BgList else mainBgList
        val arr = JSONArray(); list.forEach { arr.put(it) }
        prefs.edit().apply {
            putString("${p}_list", arr.toString())
            putInt("${p}_idx", if (isP3) p3BgIdx else mainBgIdx)
            putBoolean("${p}_rnd", if (isP3) p3BgRandom else mainBgRandom)
            putInt("${p}_int", if (isP3) p3BgIntervalMin else mainBgIntervalMin)
            putBoolean("${p}_ot", if (isP3) p3BgOnTrack else mainBgOnTrack)
            putBoolean("${p}_fill", if (isP3) p3BgFill else mainBgFill)
            putBoolean("${p}_fade", if (isP3) p3BgFade else mainBgFade)
            putFloat("${p}_op", if (isP3) p3BgOpacity else mainBgOpacity)
        }.apply()
    }

    private fun loadSchedPrefs() {
        schedEvents.clear()
        try {
            val arr = JSONArray(prefs.getString("sched_events", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                schedEvents.add(SchedEvent(o.getString("t"), o.getString("tp"), o.optString("u"), o.optString("l"), o.optBoolean("e", true)))
            }
        } catch (_: Exception) {}
    }

    private fun saveSchedPrefs() {
        val arr = JSONArray()
        for (ev in schedEvents) {
            arr.put(JSONObject().apply { put("t", ev.time); put("tp", ev.type); put("u", ev.uri); put("l", ev.label); put("e", ev.enabled) })
        }
        prefs.edit().putString("sched_events", arr.toString()).apply()
    }
}

package app.zivak.tv

import android.content.Intent
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

enum class Mode { PLAY, LIST, SETTINGS, GUIDE, VOD }

sealed class Dlg {
    data class Options(val ch: Ch) : Dlg()
    data class Rename(val ch: Ch) : Dlg()
    data class EpgPick(val ch: Ch) : Dlg()
    data class Epg(val ch: Ch) : Dlg()
    data class Shift(val ch: Ch) : Dlg()
    object Quick : Dlg()
    object Hidden : Dlg()
    object Sleep : Dlg()
    object Pick : Dlg()
    object PickGroups : Dlg()
    object PickChannels : Dlg()
    data class PickSearch(val channels: Boolean) : Dlg()
    object Audio : Dlg()
    object Subs : Dlg()
    object SubStyle : Dlg()
    data class SubHex(val bg: Boolean) : Dlg()
    object FileInfo : Dlg()
    object Exit : Dlg()
    object Keys : Dlg()
    object LogView : Dlg()
    object Welcome : Dlg()
    object Sources : Dlg()
    object SourceKind : Dlg()
    object SourceEdit : Dlg()
    data class SourceField(val f: Field) : Dlg()
    object SourceDelete : Dlg()
    object SourceTargets : Dlg()
    object UserAgent : Dlg()
    object About : Dlg()
    object WipeAll : Dlg()
    data class VodStart(val title: String, val pos: Long) : Dlg()
    object VodSearch : Dlg()
    data class VodItemMenu(val item: Xtream.VodItem) : Dlg()
}

enum class Field { NAME, URL, USER, PASS, EPG }

data class TrackOpt(val label: String, val selected: Boolean, val pick: () -> Unit)

val BUFFER_NAMES = listOf("Malá (5-15 s)", "Střední (15-30 s)", "Velká (30-60 s)", "Velmi velká (60-120 s)")
private val BUFFER_SEC = listOf(5 to 15, 15 to 30, 30 to 60, 60 to 120)
val FONT_NAMES = listOf("Malá", "Normální", "Velká", "Velmi velká")
val FONT_SCALE = listOf(0.9f, 1.0f, 1.15f, 1.3f)
val ALPHA_NAMES = listOf("50 %", "70 %", "85 %", "100 %")
val ALPHA_VAL = listOf(0.5f, 0.7f, 0.85f, 1.0f)
val SUB_POS_NAMES = listOf("1 (úplně dole)", "2", "3", "4", "5", "6", "7 (nejvýš)")
val SUB_LINE = listOf(0.97f, 0.93f, 0.89f, 0.85f, 0.81f, 0.77f, 0.72f)
val SUB_COLOR_NAMES = listOf("Bílá", "Žlutá", "Zelená", "Azurová", "Purpurová", "Šedá", "Vlastní")
val SUB_COLOR = listOf(0xFFFFFFFF.toInt(), 0xFFFFE23B.toInt(), 0xFF7CFF7C.toInt(), 0xFF6EE7F5.toInt(), 0xFFE08BFF.toInt(), 0xFFBBBBBB.toInt(), 0xFFFFFFFF.toInt())
val SUB_BG_NAMES = listOf("Bez pozadí (jen obrys)", "Poloprůhledné", "Černé", "Tmavě šedé", "Vlastní")
val SUB_BG = listOf(0x00000000, 0x99000000.toInt(), 0xFF000000.toInt(), 0xDD303030.toInt(), 0xCC000000.toInt())
val SUB_SIZE_NAMES = listOf("70 %", "85 %", "100 %", "120 %", "150 %", "180 %", "220 %")
val SUB_SIZE = listOf(0.7f, 0.85f, 1f, 1.2f, 1.5f, 1.8f, 2.2f)
val SUB_DELAY_PRESETS = listOf(-5000, -2000, -1000, -500, 0, 500, 1000, 2000, 5000)
fun delayText(ms: Int) = (if (ms > 0) "+" else if (ms < 0) "−" else "") + "%.1f s".format(java.util.Locale.US, kotlin.math.abs(ms) / 1000f).replace('.', ',')

/** Obaluje vykreslovac titulku: posouva jeho cas, takze titulky jdou drzet drive nebo pozdeji nez obraz. */
@androidx.media3.common.util.UnstableApi
class ShiftedRenderer(private val d: androidx.media3.exoplayer.Renderer, private val shiftUs: () -> Long) : androidx.media3.exoplayer.Renderer by d {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) { d.render(positionUs + shiftUs(), elapsedRealtimeUs) }
}
val REFRESH_HOURS = listOf(6, 12, 24)
val PAST_HOURS = listOf(6, 24, 72, 168, 240, 336)
val FUTURE_DAYS = listOf(1, 3, 5, 7, 10, 14)
val ZOOM_NAMES = listOf("celý obraz", "napůl (vyplní displej)", "bez černých pruhů", "přiblížit (ořízne kraje)", "vlastní (prsty)")
val UA_NAMES = listOf("Živák (výchozí)", "Jako VLC", "Vlastní")
val FADE_MIN = listOf(5, 10, 15, 20)
val ARCH_OFFS = listOf(0, 30, 60, 90, 120, -120, -90, -60, -30)
fun archOffName(min: Int) = if (min == 0) "bez posunu" else (if (min > 0) "+" else "−") + (kotlin.math.abs(min) / 60).toString() + (if (min % 60 != 0) ",5" else "") + " h"
fun pastName(h: Int) = if (h < 24) "$h hodin" else "${h / 24} ${if (h / 24 == 1) "den" else if (h / 24 < 5) "dny" else "dní"}"

class Model(private val act: MainActivity) {
    private val prefs = act.getSharedPreferences("zivak", 0)
    private val scope get() = act.lifecycleScope

    val repo = Repo(act.applicationContext)

    // ---- zdroje uzivatele ----
    var sources by mutableStateOf<List<Source>>(emptyList())
    var draft by mutableStateOf(Source())          // zdroj, ktery se prave upravuje
    var draftMsg by mutableStateOf("")
    var busy by mutableStateOf("")                 // co se prave stahuje (maly napis v rohu)
    var loaded by mutableStateOf(false)

    var channels by mutableStateOf<List<Ch>>(emptyList())     // viditelne
    var allChannels by mutableStateOf<List<Ch>>(emptyList())   // vcetne skrytých
    var groups by mutableStateOf<List<String>>(emptyList())
    var current by mutableStateOf<Ch?>(null)
    var mode by mutableStateOf(Mode.PLAY)
    private var dialogState by mutableStateOf<Dlg?>(null)
    var dialog: Dlg?
        get() = dialogState
        set(v) { if (v != dialogState) DialogClock.since = System.currentTimeMillis(); logEvent("NABIDKA -> " + (v?.let { it::class.simpleName } ?: "zadna")); dialogState = v }
    var overlay by mutableStateOf(false)
    var overlayTick by mutableIntStateOf(0)
    var detail by mutableStateOf<Prog?>(null)
    var showDetail by mutableStateOf(false)
    var status by mutableStateOf("Načítám kanály...")
    var message by mutableStateOf("")
    var playError by mutableStateOf("")
    private var retries = 0
    private var retryJob: kotlinx.coroutines.Job? = null
    var paused by mutableStateOf(false)
    var nowSec by mutableLongStateOf(System.currentTimeMillis() / 1000)    // hruby cas pro UI (po 15 s)
    var epgList by mutableStateOf<List<EpgCh>>(emptyList())
    var epgProgs by mutableStateOf<List<Prog>>(emptyList())
    var epgLoading by mutableStateOf(false)
    var focusId by mutableStateOf<String?>(null)
    var digits by mutableStateOf("")                                       // cislice kanalu psane dalkovym ovladacem

    // vyber skupiny a hledani v seznamu
    var groupIdx by mutableIntStateOf(0)
    var search by mutableStateOf("")

    // ---- nastaveni v appce ----
    var bufIdx by mutableIntStateOf(prefs.getInt("buf", 2))
    var afr by mutableStateOf(prefs.getBoolean("afr", true))
    // 0 = cely obraz, 1 = napul (lehce orizne a lehce roztahne, aby byl displej plny), 2 = bez cernych pruhu ve vysilani,
    // 3 = priblizit (orizne kraje), 4 = vlastni priblizeni prsty (pomer stran zustava)
    var zoom by mutableIntStateOf(prefs.getInt("zoom3", 1).coerceIn(0, 4))
    var lastZoom = prefs.getInt("zoomlast", 1).coerceIn(1, 4)
    /** vlastni priblizeni prsty: nasobek velikosti celeho obrazu */
    var pz by mutableStateOf(prefs.getFloat("pz", 1.25f).coerceIn(1f, 2f))
    /** aktualni zvetseni zobrazeneho obrazu (vyska proti celemu obrazu); kresli Ui, slouzi jako start pro pinch */
    var curScale = 1f
    fun pinch(f: Float) {
        if (zoom != 4) { pz = curScale.coerceIn(1f, 2f); zoom = 4 }
        pz = (pz * f).coerceIn(1f, 2f)
    }
    fun pinchEnd() {
        if (zoom == 4) { lastZoom = 4; prefs.edit().putInt("zoom3", 4).putInt("zoomlast", 4).putFloat("pz", pz).apply(); say("Přiblížení " + (pz * 100).toInt() + " %") }
    }
    /** velikost obrazu z vysilani (sirka uz prepoctena podle tvaru bodu) */
    var vidW by mutableIntStateOf(0)
    var vidH by mutableIntStateOf(0)
    /** kolik je ve vysilani cernych pruhu: nahore = dole, vlevo = vpravo (podil 0..0.3) */
    var barV by mutableStateOf(0f)
    var barH by mutableStateOf(0f)
    private val barHist = ArrayDeque<Pair<Float, Float>>()
    /** novy vzorek ze snimku obrazovky; null = nejde poznat (tma, chyba) */
    fun barSample(v: Float?, h: Float?) {
        if (v == null || h == null) return
        barHist.addLast(v to h); while (barHist.size > 12) barHist.removeFirst()
        if (barHist.size < 3) return
        // bere se nejmensi pruh z poslednich vzorku: tmava scena tak nikdy neuseknne skutecny obraz
        barV = barHist.minOf { it.first }; barH = barHist.minOf { it.second }
    }
    private fun resetBars() { barHist.clear(); barV = 0f; barH = 0f }
    private fun saveZoom() { if (zoom != 0) lastZoom = zoom; prefs.edit().putInt("zoom3", zoom).putInt("zoomlast", lastZoom).apply(); say("Obraz: " + ZOOM_NAMES[zoom]) }
    fun cycleZoom() { zoom = (zoom + 1) % ZOOM_NAMES.size; saveZoom() }
    /** dvojite klepnuti na telefonu: cely obraz <-> posledni zvoleny rezim */
    fun toggleZoom() { if (zoom != 0) { lastZoom = zoom; zoom = 0 } else zoom = lastZoom; saveZoom() }
    var passthrough by mutableStateOf(prefs.getBoolean("pass", true))
    var refreshOnStart by mutableStateOf(prefs.getBoolean("rstart", false))
    var refreshHours by mutableIntStateOf(prefs.getInt("rhours", 12))
    var pastHours by mutableIntStateOf(prefs.getInt("past", 6))
    var archOffMin by mutableIntStateOf(prefs.getInt("archoff", 0).also { Archive.offsetSec = it * 60L })
    var futureDays by mutableIntStateOf(prefs.getInt("future", 3))
    var alphabetical by mutableStateOf(prefs.getBoolean("abc", false))
    var uaMode by mutableIntStateOf(prefs.getInt("uamode", 0))
    var uaOwn by mutableStateOf(prefs.getString("uaown", "") ?: "")
    var listStops by mutableStateOf(prefs.getBoolean("lstop", false))
    var previewAuto by mutableStateOf(prefs.getBoolean("prev", true))
    var subPos by mutableIntStateOf(prefs.getInt("subpos", 3))
    var subColor by mutableIntStateOf(prefs.getInt("subcol", 0))
    var subBg by mutableIntStateOf(prefs.getInt("subbg", 0))
    var subSize by mutableIntStateOf(prefs.getInt("subsize", 2))
    var subCustomColor by mutableIntStateOf(prefs.getInt("subcolc", 0xFFFFFFFF.toInt()))
    var subCustomBg by mutableIntStateOf(prefs.getInt("subbgc", 0xCC000000.toInt()))
    var subDelayDef by mutableIntStateOf(prefs.getInt("subdelay", 0))
    var subDelay by mutableIntStateOf(prefs.getInt("subdelay", 0))
    @Volatile private var subShiftUs = 0L
    var autoTracks by mutableStateOf(prefs.getBoolean("autotracks", true))
    var subFromStyle = false
    var subCues by mutableStateOf<List<Cue>>(emptyList())
    var fontIdx by mutableIntStateOf(prefs.getInt("font", 1))
    var alphaIdx by mutableIntStateOf(prefs.getInt("alpha", 3))
    var fadeMin by mutableIntStateOf(prefs.getInt("fade", 10))
    var clockAlways by mutableStateOf(prefs.getBoolean("clock", false))
    private var swIds by mutableStateOf(prefs.getStringSet("sw", emptySet()) ?: emptySet())

    // ---- usinani ----
    var sleepEnd by mutableLongStateOf(0L)
    var sleepNow by mutableLongStateOf(System.currentTimeMillis() / 1000)
    var sleepProg by mutableFloatStateOf(0f)     // 0..1 stmivani
    // po dlouhem stisku OK (otevre se nabidka) se zbytek drzeni a pusteni OK spolkne, aby nic v nabidce nespustil
    @Volatile var swallowOk = false
    @Volatile var swallowAt = 0L
    fun swallowOkUntilUp() { swallowOk = true; swallowAt = System.currentTimeMillis(); ignoreKeysUntil = swallowAt + 450 }
    // dlouhe OK podle casu: nektere ovladace posilaji jen DOWN, po case UP a zadne opakovane stisky
    private var okDownFlag = false
    private var okFired = false
    private var okHoldJob: kotlinx.coroutines.Job? = null
    fun okDown(action: () -> Unit) {
        okHoldJob?.cancel(); okDownFlag = true; okFired = false
        okHoldJob = scope.launch {
            delay(500)
            if (okDownFlag && dialog == null) { okFired = true; swallowOkUntilUp(); action() }
        }
    }
    /** 0 = k tomuhle UP nebylo DOWN, 1 = kratky stisk, 2 = dlouhy stisk uz vyrizeny */
    fun okUp(): Int {
        okHoldJob?.cancel()
        val was = okDownFlag; okDownFlag = false
        return if (!was) 0 else if (okFired) 2 else 1
    }
    @Volatile var ignoreKeysUntil = 0L        // chvili po otevreni nabidky dlouhym OK se ostatni klavesy ignoruji (nektere ovladace posilaji navic sipku)

    // diagnostika: poslednich 40 klaves (sipky se nelogují, aby nezahltily vypis)
    private val keyLog = java.util.ArrayDeque<String>()
    fun logKey(e: android.view.KeyEvent) {
        val k = e.keyCode
        if (dialogState == Dlg.Keys) return
        if (k == android.view.KeyEvent.KEYCODE_DPAD_UP || k == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
            k == android.view.KeyEvent.KEYCODE_DPAD_LEFT || k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return
        val t = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())
        val act = when (e.action) { android.view.KeyEvent.ACTION_DOWN -> "DOWN"; android.view.KeyEvent.ACTION_UP -> "UP"; else -> "OTHER" }
        val name = android.view.KeyEvent.keyCodeToString(k).removePrefix("KEYCODE_")
        val held = e.eventTime - e.downTime
        synchronized(keyLog) {
            keyLog.addFirst("$t $act $name opak=${e.repeatCount} drzeno=${held}ms vlajky=0x${Integer.toHexString(e.flags)}")
            while (keyLog.size > 40) keyLog.removeLast()
        }
    }
    fun logEvent(txt: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())
        synchronized(keyLog) { keyLog.addFirst("$t >>> $txt"); while (keyLog.size > 40) keyLog.removeLast() }
    }
    fun keyLogLines(): List<String> = synchronized(keyLog) { keyLog.toList() }

    var sleepDone by mutableStateOf(false)       // cerna obrazovka po usnuti
    private var sleepTotal = 0L

    // ---- mrizka programu ----
    var guide by mutableStateOf<Map<String, List<Prog>>>(emptyMap())
    var guideT0 by mutableLongStateOf(0L)
    var guideLoading by mutableStateOf(false)
    var guideSel by mutableStateOf<Pair<Ch, Prog?>?>(null)
    var guideUntil by mutableLongStateOf(0L)
    var guideSince by mutableLongStateOf(0L)
    var guideBusy by mutableStateOf(false)       // behem prepnuti dne se mrizka skryje a kurzor se nesmi "ukazovat" na jinych kanalech

    private var streamStopped = false
    private var background = false             // aplikace neni videt: nesmi nic prehravat ani drzet zvuk
    private var zapJob: Job? = null
    private var previewJob: Job? = null
    private var previewId: String? = null
    private var digitJob: Job? = null
    private var lastStarted: String? = null
    private var prevId: String? = null

    fun isSoftware(id: String) = id in swIds
    @Volatile private var softwareNow = false

    private val codecSelector = MediaCodecSelector { mime, secure, tunneling ->
        val l = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
        if (softwareNow) l.sortedBy { it.hardwareAccelerated } else l
    }

    // hlavicky se nastavuji pred spustenim kazdeho kanalu (playlist je muze mit u kanalu vlastni)
    private val httpFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(10_000).setReadTimeoutMs(20_000)

    private fun buildPlayer(): ExoPlayer {
        val (minS, maxS) = BUFFER_SEC[bufIdx.coerceIn(0, 3)]
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minS * 1000, maxS * 1000, 2500, 5000)
            .setPrioritizeTimeOverSizeThresholds(true).build()
        val pass = passthrough
        val rf = object : DefaultRenderersFactory(act) {
            override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink {
                val b = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                if (!pass) b.setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                return b.build()
            }
            override fun buildTextRenderers(context: android.content.Context, output: androidx.media3.exoplayer.text.TextOutput, outputLooper: android.os.Looper,
                                            extensionRendererMode: Int, out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {
                super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
                if (out.isNotEmpty()) out[out.size - 1] = ShiftedRenderer(out[out.size - 1]) { subShiftUs }
            }
        }.setMediaCodecSelector(codecSelector).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        return ExoPlayer.Builder(act, rf)
            .setLoadControl(load)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(act).setDataSourceFactory(DefaultDataSource.Factory(act, httpFactory))
            ).build().also { p ->
                // rict systemu, ze hrajeme: ostatni aplikace se pak se zvukem stridaji, misto aby se prekrikovaly
                p.setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
                p.videoChangeFrameRateStrategy =
                    if (afr) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
                p.addListener(object : Player.Listener {
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS && !background) {
                            Log.i("ZVUK", "zvuk si převzala jiná aplikace")
                            say("Zvuk si převzala jiná aplikace. Pokračuj tlačítkem Přehrát nebo přepnutím kanálu")
                        }
                    }
                    override fun onCues(cueGroup: CueGroup) { subCues = cueGroup.cues }
                    override fun onPlayerError(error: PlaybackException) {
                        Log.i("PREHRAVAC", error.errorCodeName + " " + (error.cause?.message ?: error.message ?: ""))
                        // archiv: server tvar adresy odmitl, zkusit dalsi zname tvary
                        val vn = vodNow
                        if (archiveCh != null && vn != null && vn.key.startsWith("arch|") && archIdx + 1 < archAlt.size) {
                            archIdx++
                            Log.i("ARCHIV", "${error.errorCodeName}, zkouším adresu ${archIdx + 1}/${archAlt.size}: ${Archive.mask(archAlt[archIdx])}")
                            val nn = vn.copy(url = archAlt[archIdx])
                            scope.launch { if (player === p) startVod(nn, 0) }
                            return
                        }
                        // adresa bez pripony muze byt HLS: zkusit to jeste jednou jako HLS
                        val c0 = playingCh
                        if (c0 != null && !forceHls && error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED) {
                            forceHls = true
                            scope.launch { if (player === p && playingCh?.id == c0.id) { p.setMediaItem(buildItem(c0)); p.prepare() } }
                            return
                        }
                        // kratky vypadek / 503: nejdriv 3x po 2 s zkusit stream znovu, az pak hlaska
                        if (retries < 3 && !streamStopped) {
                            retries++
                            playError = "Znovu se připojuji ($retries/3)..."
                            retryJob?.cancel()
                            retryJob = scope.launch {
                                delay(2000)
                                if (player === p) { if (vodNow == null) p.seekToDefaultPosition(); p.prepare() }
                            }
                        } else playError = if (archiveCh != null) "Archiv se nepodařilo přehrát. Server ho pro tenhle pořad možná nemá" else explain(error)
                    }
                    override fun onVideoSizeChanged(vs: androidx.media3.common.VideoSize) {
                        if (vs.width > 0 && vs.height > 0) { vidW = (vs.width * (if (vs.pixelWidthHeightRatio > 0f) vs.pixelWidthHeightRatio else 1f)).toInt(); vidH = vs.height }
                    }
                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { applySavedTracks(tracks); if (vodNow != null) { vodAudioReport(tracks); vodAutoTracks(tracks) } }
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) {
                            playError = ""; retries = 0
                            try {
                                val am = act.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                                val af = p.audioFormat
                                Log.i("ZVUK", "audio=" + (af?.sampleMimeType ?: "ŽÁDNÉ") + " " + (af?.channelCount ?: 0) + "kan" +
                                    " vol=" + p.volume + " systém=" + am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) + "/" + am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) +
                                    " ztlumeno=" + am.isStreamMute(android.media.AudioManager.STREAM_MUSIC) + " zvukStopyVypnuty=" + p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO))
                            } catch (_: Throwable) {}
                        }
                        // ziva TV nekonci: kdyz server spojeni zavre, pripojit se znovu
                        if (state == Player.STATE_ENDED && vodNow != null) { vodEnded(); return }
                        if (state == Player.STATE_ENDED && !streamStopped && retries < 3) {
                            retries++
                            retryJob?.cancel()
                            retryJob = scope.launch { delay(1500); if (player === p) { p.seekToDefaultPosition(); p.prepare() } }
                        }
                    }
                })
            }
    }

    var player by mutableStateOf(buildPlayer())

    private fun rebuildPlayer() {
        val old = player
        player = buildPlayer()
        msession?.player = player
        old.release()
        val vn = vodNow
        if (vn != null) startVod(vn, vodPos) else current?.let { startStream(it) }
    }

    private fun explain(e: PlaybackException): String {
        val code = (e.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        return when {
            code == 401 || code == 403 -> "Server kanál odmítl ($code). Možná běží na jiném zařízení, nebo pomůže změnit identifikaci přehrávače v Nastavení"
            code == 404 -> "Kanál teď nevysílá (404)"
            code != null -> "Server kanálu hlásí chybu $code"
            e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "K serveru kanálu se nejde připojit"
            e.errorCode in 4000..4999 -> "Televize tento obraz nebo zvuk neumí přehrát. Zkus u kanálu přepnout dekodér"
            e.errorCode in 6000..6999 -> "Kanál je chráněný a tahle aplikace ho neumí přehrát"
            else -> "Stream nejde (${e.errorCodeName})"
        }
    }

    init {
        Log.init(act)
        applyUa()
        startSession()
        scope.launch { while (true) { delay(5000); try { updateMediaMeta() } catch (_: Exception) {} } }
        act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        scope.launch {
            sources = repo.sources()
            loaded = true
            if (sources.isEmpty()) { status = ""; if (!handleIntent(act.intent)) dialog = Dlg.Welcome; return@launch }
            load(initial = true)
            handleIntent(act.intent)
            refresh(force = refreshOnStart)
        }
        scope.launch {
            var n = 0
            while (true) {
                delay(1000)
                n++
                val t = System.currentTimeMillis() / 1000
                if (sleepEnd > 0) { sleepNow = t; tickSleep(t) }
                if (n % 15 == 0) nowSec = t
                if (n % 60 == 0 && !background && loaded && sources.isNotEmpty()) load(initial = false)
                if (n % 600 == 0 && !background && loaded) refresh(force = false)
            }
        }
    }

    suspend fun load(initial: Boolean) {
        try {
            val r = repo.channels(alphabetical = alphabetical)
            channels = r.channels
            groups = r.groups
            if (r.channels.isEmpty()) status = when {
                sources.isEmpty() -> "Zatím tu není žádný zdroj. Dlouhé OK > Zdroje"
                r.groups.isNotEmpty() -> "Všechny kanály jsou skryté. Dlouhé OK > Co zobrazit"
                else -> sources.firstOrNull { it.error.isNotEmpty() }?.let { "${it.title()}: ${it.error}" } ?: "Zatím žádné kanály"
            }
            current = current?.let { c -> r.channels.firstOrNull { it.id == c.id } ?: c }
            if ((initial || current == null) && vodNow == null) {
                val last = prefs.getString("last", null)
                val start = r.channels.firstOrNull { it.id == last } ?: r.channels.firstOrNull()
                if (start != null) play(start, showOverlay = true)
            }
        } catch (e: Exception) {
            Log.i("KANALY", "načtení selhalo: ${e.javaClass.simpleName} ${e.message}")
            status = "Seznam kanálů se nepodařilo načíst"
        }
    }

    // ---- zdroje: pridani, uprava, obnova ----
    private var refreshJob: Job? = null

    fun refresh(force: Boolean, only: Long? = null, epgOnly: Boolean = false) {
        val before = refreshJob
        refreshJob = scope.launch {
            before?.join()
            try {
                val did = repo.refresh(only, force, refreshHours, pastHours, futureDays, epgOnly) { msg -> busy = msg; if (msg.isEmpty()) { sources = repo.sources(); load(initial = false) } }
                if (did) { sources = repo.sources(); load(initial = false) }
            } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; say(Net.explain(e)) }
            busy = ""
        }
    }

    /** kratka zprava dole na obrazovce */
    fun say(t: String) { message = t; scope.launch { delay(4000); if (message == t) message = "" } }

    fun newSource(k: Kind) { draft = Source(kind = k); draftMsg = ""; dialog = Dlg.SourceEdit }
    fun editSource(s: Source) { draft = s; draftMsg = ""; dialog = Dlg.SourceEdit }

    fun setField(f: Field, v: String) {
        draft = when (f) {
            Field.NAME -> draft.copy(name = v); Field.URL -> draft.copy(url = v.trim(), file = ""); Field.USER -> draft.copy(user = v.trim())
            Field.PASS -> draft.copy(pass = v.trim()); Field.EPG -> draft.copy(epgUrl = v.trim())
        }
        draftMsg = ""
        dialog = Dlg.SourceEdit
    }

    fun saveDraft() {
        val d = if (draft.kind == Kind.XTREAM) Xtream.clean(draft) else draft
        draftMsg = when {
            d.url.isBlank() && d.file.isBlank() -> if (d.kind == Kind.M3U) "Chybí adresa nebo soubor" else "Chybí adresa"
            d.kind == Kind.XTREAM && (d.user.isBlank() || d.pass.isBlank()) -> "Chybí uživatel nebo heslo"
            else -> ""
        }
        if (draftMsg.isNotEmpty()) return
        scope.launch {
            val s = repo.saveSource(d)
            sources = repo.sources()
            dialog = Dlg.Sources
            load(initial = false)
            refresh(force = if (s.kind == Kind.XMLTV) s.lastEpg == 0L else s.lastList == 0L, only = s.id)
            refresh(force = false)
        }
    }

    fun deleteDraft() {
        scope.launch {
            repo.deleteSource(draft.id)
            sources = repo.sources()
            if (current != null && current!!.id.startsWith("${draft.id}:")) { player.stop(); player.clearMediaItems(); current = null; playingCh = null }
            load(initial = false)
            dialog = if (sources.isEmpty()) Dlg.Welcome else Dlg.Sources
        }
    }

    /** null = program plati pro vsechny zdroje */
    fun toggleTarget(id: Long?) {
        val t = draft.targetIds()
        draft = draft.copy(targets = if (id == null) "" else (if (id in t) t - id else t + id).sorted().joinToString(","))
    }

    fun toggleSource() { draft = draft.copy(enabled = !draft.enabled) }
    fun shiftDraft(min: Int) { draft = draft.copy(shiftMin = if (min == 0) 0 else (draft.shiftMin + min).coerceIn(-720, 720)) }

    /** playlist ze souboru (vyber v systemu nebo otevreni souboru ze spravce souboru) */
    fun importUri(uri: android.net.Uri) {
        scope.launch {
            draftMsg = "Čtu soubor..."
            try {
                val n = repo.importFile { act.contentResolver.openInputStream(uri) ?: throw UserError("Soubor nejde otevřít") }
                val name = try {
                    act.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                } catch (_: Exception) { null } ?: "playlist.m3u"
                draft = draft.copy(kind = Kind.M3U, file = name, url = "", lastList = 0)
                draftMsg = "Kanálů v souboru: $n. Teď dej Uložit."
            } catch (e: Exception) { draftMsg = Net.explain(e) }
        }
    }

    /** otevreni souboru .m3u: jen predvyplni novy zdroj, ulozit ho musi uzivatel */
    fun handleIntent(i: Intent?): Boolean {
        val u = i?.data ?: return false
        if (i.action != Intent.ACTION_VIEW || u.scheme != "content") return false
        i.data = null
        newSource(Kind.M3U)
        importUri(u)
        return true
    }

    // ---- prehravani ----
    fun play(ch: Ch, showOverlay: Boolean = true) {
        zapJob?.cancel()
        resetSubDelay()
        current = ch
        prefs.edit().putString("last", ch.id).apply()
        startStream(ch)
        recentJob?.cancel()
        recentJob = scope.launch { delay(20_000); addRecent(ch.id) }     // do "Naposledy" az kdyz se na kanalu zdrzi
        if (showOverlay) ping()
    }

    // ---- naposledy sledovane kanaly (nejnovejsi prvni, max 15) ----
    private var recentJob: Job? = null
    var recentIds by mutableStateOf(prefs.getString("recent", "")?.split('|')?.filter { it.isNotEmpty() } ?: emptyList())

    private fun addRecent(id: String) {
        recentIds = (listOf(id) + recentIds.filter { it != id }).take(15)
        prefs.edit().putString("recent", recentIds.joinToString("|")).apply()
    }

    /** kratky popis streamu pro info listu: 1080p · 25 fps · H.264 · AAC stereo */
    fun badges(): String {
        val v = player.videoFormat ?: return ""
        val a = player.audioFormat
        val parts = mutableListOf<String>()
        if (v.height > 0) parts += "${v.height}p"
        if (v.frameRate > 0) parts += String.format(Locale.US, "%.3g", v.frameRate).trimEnd('0').trimEnd('.') + " fps"
        parts += codec(v.sampleMimeType)
        if (a != null) {
            val ch = when (a.channelCount) { 1 -> "mono"; 2 -> "stereo"; 6 -> "5.1"; 8 -> "7.1"; 0 -> ""; else -> "${a.channelCount} kan." }
            parts += (codec(a.sampleMimeType) + " " + ch).trim()
        }
        return parts.joinToString("  ·  ")
    }

    private var forceHls = false
    private var playingCh: Ch? = null      // kanal, ktery se opravdu prehrava (u nahledu v mrizce jiny nez 'current')

    private fun startStream(ch: Ch, preview: Boolean = false) {
        if (vodNow != null) { vodTick?.cancel(); vodNow = null }
        playingCh = ch
        forceHls = false
        retries = 0; retryJob?.cancel()
        streamStopped = false
        playError = ""
        showDetail = false
        paused = false
        if (!preview) {
            if (lastStarted != null && lastStarted != ch.id) prevId = lastStarted
            lastStarted = ch.id
        }
        softwareNow = ch.id in swIds
        audioApplied = false; textApplied = false
        resetBars()
        if (background) { resumeOnReturn = true; return }
        try {
            player.setMediaItem(buildItem(ch))
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) { Log.i("PREHRAVAC", "spuštění selhalo: ${e.javaClass.simpleName} ${e.message}"); playError = "Kanál se nepodařilo spustit" }
    }

    private var resumeOnReturn = false

    /**
     * Odchod z aplikace (Domu, jina aplikace, vypnuti televize). Pouha pauza nestaci: prehravac by si nechal zvukovy vystup,
     * dekodery i spojeni se serverem a ostatni aplikace by mohly zustat bez zvuku. Proto se vsechno uvolni.
     */
    fun toBackground() {
        if (background) return
        background = true
        zapJob?.cancel(); previewJob?.cancel(); retryJob?.cancel(); recentJob?.cancel()
        resumeOnReturn = !streamStopped && (player.mediaItemCount > 0 || current != null)
        if (vodNow != null) { vodPos = player.currentPosition.coerceAtLeast(0); saveVodPos(); resumeOnReturn = false }
        player.stop()
        player.clearMediaItems()
        stopSession()
        Log.i("ZVUK", "aplikace na pozadí, přehrávač a zvuk uvolněny")
    }

    fun toForeground() {
        val was = background
        background = false
        startSession()
        if (!was) return
        nowSec = System.currentTimeMillis() / 1000
        vodNow?.let { if (!sleepDone) startVod(it, vodPos) }
        if (resumeOnReturn && !sleepDone) (if (mode == Mode.GUIDE) playingCh ?: current else current)?.let { startStream(it, preview = it.id != current?.id) }
        resumeOnReturn = false
        if (loaded && sources.isNotEmpty()) scope.launch { load(initial = false) }
    }

    fun ping() { overlay = true; overlayTick++ }

    fun zap(delta: Int) {
        val l = channels
        if (l.isEmpty()) return
        val i = l.indexOfFirst { it.id == current?.id }
        val n = if (i < 0) 0 else (i + delta + l.size) % l.size
        val ch = l[n]
        current = ch
        prefs.edit().putString("last", ch.id).apply()
        playError = ""; showDetail = false
        ping()
        zapJob?.cancel()
        zapJob = scope.launch { delay(350); startStream(ch) }   // stream az kdyz uzivatel chvili neprepina
    }

    fun lastChannel() {
        val id = prevId ?: return
        channels.firstOrNull { it.id == id }?.let { play(it) }
    }

    /** Cislice z ovladace (a pak OK): cisla kanalu jako v seznamu. */
    fun digit(d: Int) {
        if (digits.length >= 4) digits = ""
        digits += d.toString()
        digitJob?.cancel()
        digitJob = scope.launch { delay(2000); commitDigits() }
    }

    fun commitDigits(): Boolean {
        val s = digits
        digitJob?.cancel()
        digits = ""
        if (s.isEmpty()) return false
        val ch = channels.firstOrNull { it.num == s.toInt() }
        if (ch != null) play(ch) else { message = "Kanál $s neexistuje"; scope.launch { delay(2500); if (message.startsWith("Kanál $s")) message = "" } }
        return true
    }

    fun hasDigits() = digits.isNotEmpty()



    // ================= filmy a serialy (Xtream, jen kdyz je zdroj ma zapnute) =================
    data class VodNow(val key: String, val title: String, val url: String, val item: Xtream.VodItem?, val ua: String = "", val ref: String = "")

    var vodTab by mutableIntStateOf(0)                      // 0 filmy, 1 serialy
    var vodSrcId by mutableLongStateOf(0L)
    val vodSources: List<Source> get() = sources.filter { it.kind == Kind.XTREAM && it.vod && it.enabled }
    val vodSrc: Source? get() = vodSources.firstOrNull { it.id == vodSrcId } ?: vodSources.firstOrNull()
    var vodCats by mutableStateOf<List<Xtream.VodCat>>(emptyList())
    var vodCat by mutableStateOf<String?>(null)             // id kategorie, "#r" = naposledy, "#s" = hledani
    var vodItems by mutableStateOf<List<Xtream.VodItem>>(emptyList())
    var vodSearch by mutableStateOf("")
    var vodSeries by mutableStateOf<Xtream.VodItem?>(null)
    var vodEps by mutableStateOf<List<Xtream.VodEp>>(emptyList())
    var vodDetail by mutableStateOf<Xtream.VodItem?>(null)          // film, jehoz detail je otevreny
    var vodInfo by mutableStateOf<Xtream.VodInfo?>(null)            // popis ze serveru (u serialu i filmu)
    var vodInfoBusy by mutableStateOf(false)
    private var infoJob: Job? = null
    var vodBusy by mutableStateOf(false)
    var vodErr by mutableStateOf("")
    var vodNow by mutableStateOf<VodNow?>(null)
    var vodPos by mutableLongStateOf(0L)
    var vodDur by mutableLongStateOf(0L)
    var vodOverlay by mutableStateOf(false)
    var vodOverlayTick by mutableIntStateOf(0)
    var vodRecent by mutableStateOf(loadVodRecent())
    private var vodTick: Job? = null
    private var vodJob: Job? = null
    private var vodPending: VodNow? = null
    private val vodCache = HashMap<String, Any>()

    private fun vodKey(src: Long, series: Boolean, id: String) = "$src|${if (series) "s" else "f"}|$id"

    fun openVod() {
        if (vodSources.isEmpty()) { say("U zdroje Xtream zapni Filmy a seriály (Zdroje > upravit zdroj)"); return }
        dialog = null
        zapJob?.cancel(); previewJob?.cancel()
        if (vodNow == null) { player.stop(); player.clearMediaItems(); streamStopped = true }
        previewId = null
        mode = Mode.VOD
        vodSeries = null; vodDetail = null; vodInfo = null
        if (vodSrcId == 0L || vodSources.none { it.id == vodSrcId }) vodSrcId = vodSources.first().id
        loadVodCats()
    }

    fun closeVod() { vodJob?.cancel(); stopVodPlayback(false); closeList() }

    fun vodBack() {
        when {
            vodNow != null -> stopVodPlayback(true)
            vodDetail != null -> { infoJob?.cancel(); vodDetail = null; vodInfo = null; vodInfoBusy = false }
            vodSeries != null -> { vodSeries = null; vodEps = emptyList(); vodErr = ""; vodInfo = null }
            else -> closeVod()
        }
    }

    fun chooseVodTab(t: Int) { if (t == vodTab) return; vodTab = t; vodSeries = null; vodDetail = null; loadVodCats() }
    fun cycleVodSource() {
        val l = vodSources; if (l.size < 2) return
        vodSrcId = l[(l.indexOfFirst { it.id == vodSrc?.id } + 1) % l.size].id
        vodSeries = null; loadVodCats()
    }

    private fun <T> vodLoad(onErr: (String) -> Unit = { vodErr = it }, work: () -> T, done: (T) -> Unit) {
        vodJob?.cancel()
        vodBusy = true; vodErr = ""
        vodJob = scope.launch {
            try { val r = withContext(kotlinx.coroutines.Dispatchers.IO) { work() }; done(r) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { onErr(Net.explain(e)) }
            catch (e: OutOfMemoryError) { vodCache.clear(); Log.i("PAD", "Nedostatek pameti u katalogu filmu"); onErr("Katalog serveru je na tento telefon příliš velký. Zkus procházet po kategoriích.") }
            vodBusy = false
        }
    }

    private fun loadVodCats() {
        val s = vodSrc ?: return
        val series = vodTab == 1
        vodCat = null; vodItems = emptyList(); vodCats = emptyList()
        val ck = "c|${s.id}|$series"
        @Suppress("UNCHECKED_CAST") val hit = vodCache[ck] as? List<Xtream.VodCat>
        if (hit != null) { vodCats = hit; pickVodCat("#r"); return }
        vodLoad(work = { Xtream.vodCategories(s, series) }) { l ->
            vodCache[ck] = l; vodCats = l; pickVodCat("#r")
        }
    }

    fun pickVodCat(id: String) {
        vodDetail = null; vodInfo = null
        val s = vodSrc ?: return
        val series = vodTab == 1
        vodCat = id
        if (id.length == 2 && id[0] == '#' && id != "#s") {
            vodJob?.cancel(); vodBusy = false; vodErr = ""
            val src = when (id) { "#f" -> vodFav; "#l" -> vodLater; "#v" -> vodSeen; else -> vodRecent }
            vodItems = src.filter { it.src == s.id && it.series == series }
            if (vodItems.isEmpty() && id != "#r") vodErr = "Zatím tu nic není. Drž OK na filmu nebo seriálu a vyber, kam ho dát"
            return
        }
        if (id == "#s") return
        val ik = "i|${s.id}|$series|$id"
        @Suppress("UNCHECKED_CAST") val hit = vodCache[ik] as? List<Xtream.VodItem>
        if (hit != null) { vodJob?.cancel(); vodBusy = false; vodErr = ""; vodItems = hit; return }
        vodItems = emptyList()
        vodLoad(work = { Xtream.vodItems(s, series, id) }) { l ->
            vodCache[ik] = l; if (vodCat == id) vodItems = l
            if (l.isEmpty()) vodErr = "V téhle kategorii nic není"
        }
    }

    fun runVodSearch(q: String) {
        val s = vodSrc ?: return
        val series = vodTab == 1
        vodSearch = q.trim()
        if (vodSearch.isEmpty()) { pickVodCat("#r"); return }
        vodCat = "#s"; vodItems = emptyList()
        val ik = "i|${s.id}|$series|"
        val want = Names.plain(vodSearch)
        // katalog se cte po proudu a drzi se jen nalezene (max 300), cely se do pameti nikdy nenacita
        val qk = ik + want
        @Suppress("UNCHECKED_CAST") val hit = vodCache[qk] as? List<Xtream.VodItem>
        if (hit != null) { vodItems = hit; if (vodItems.isEmpty()) vodErr = "Nic nenalezeno"; return }
        vodLoad(work = { Xtream.vodItems(s, series, "", { n -> Names.plain(n).contains(want) }, 300) }) { l ->
            vodCache[qk] = l
            if (vodCat == "#s") { vodItems = l; if (l.isEmpty()) vodErr = "Nic nenalezeno" }
        }
    }

    fun openVodItem(it: Xtream.VodItem) {
        val s = sources.firstOrNull { x -> x.id == it.src } ?: return
        vodInfo = null
        if (it.series) {
            vodSeries = it; vodEps = emptyList()
            val ek = "e|${s.id}|${it.id}"
            @Suppress("UNCHECKED_CAST") val hit = vodCache[ek] as? Xtream.SeriesData
            if (hit != null) { vodEps = hit.eps; vodInfo = hit.info; return }
            vodLoad(work = { Xtream.seriesEpisodes(s, it.id) }) { d ->
                vodCache[ek] = d; vodEps = d.eps; vodInfo = d.info
                if (d.eps.isEmpty()) vodErr = "Server k seriálu nenabízí žádné epizody"
            }
        } else {
            vodDetail = it
            val ik = "i|${s.id}|${it.id}"
            (vodCache[ik] as? Xtream.VodInfo)?.let { vodInfo = it; return }
            vodInfoBusy = true
            infoJob?.cancel()
            infoJob = scope.launch {
                try {
                    val inf = withContext(kotlinx.coroutines.Dispatchers.IO) { Xtream.vodInfo(s, it.id) }
                    vodCache[ik] = inf; if (vodDetail?.id == it.id) vodInfo = inf
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { if (vodDetail?.id == it.id) vodInfo = Xtream.VodInfo() }
                vodInfoBusy = false
            }
        }
    }

    /** spusti film z detailu (nabidne pokracovani, kdyz je rozkoukany) */
    fun playVodDetail(it: Xtream.VodItem) {
        val s = sources.firstOrNull { x -> x.id == it.src } ?: return
        askVod(VodNow(vodKey(s.id, false, it.id), it.name, Xtream.movieUrl(s, it.id, it.ext), it))
    }

    fun openVodEpisode(e: Xtream.VodEp) {
        val ser = vodSeries ?: return
        val s = sources.firstOrNull { x -> x.id == ser.src } ?: return
        askVod(VodNow(vodKey(s.id, true, "e" + e.id), vodEpTitle(ser, e), Xtream.episodeUrl(s, e.id, e.ext), ser))
    }

    fun vodEpTitle(ser: Xtream.VodItem, e: Xtream.VodEp) = "${ser.name}  S%02dE%02d".format(e.season, e.num) + if (e.title.isNotBlank() && !e.title.equals(ser.name, true)) " – ${e.title}" else ""

    fun vodWatchedPos(it: Xtream.VodItem): Long = prefs.getLong("vp_${vodKey(it.src, false, it.id)}", 0L)

    fun vodWatched(key: String) = prefs.getLong("vp_$key", 0L) > 0L

    private fun askVod(n: VodNow) {
        val pos = prefs.getLong("vp_${n.key}", 0L)
        if (pos > 30_000) { vodPending = n; dialog = Dlg.VodStart(n.title, pos) } else startVod(n, 0)
    }

    fun vodStartChoice(fromStart: Boolean) {
        val n = vodPending ?: return
        dialog = null; vodPending = null
        startVod(n, if (fromStart) 0 else prefs.getLong("vp_${n.key}", 0L))
    }

    private fun startVod(n: VodNow, startMs: Long) {
        vodNow = n; vodAudio = ""
        resetSubDelay(); vodAutoAudio = false; vodAutoText = false; vodAutoLang = ""; vodSize = -1L
        fetchVodSize(n.url, n.ua.ifBlank { userAgent() })
        playingCh = null; streamStopped = false; playError = ""; retries = 0; retryJob?.cancel()
        paused = false; vodPos = startMs; vodDur = 0
        showVodOverlay()
        n.item?.let { addVodRecent(it) }
        if (background) return
        try {
            httpFactory.setUserAgent(n.ua.ifBlank { userAgent() }); httpFactory.setDefaultRequestProperties(if (n.ref.isBlank()) emptyMap() else mapOf("Referer" to n.ref))
            val md = androidx.media3.common.MediaMetadata.Builder().setTitle(n.title).setDisplayTitle(n.title).build()
            player.setMediaItem(MediaItem.Builder().setUri(n.url).setMediaMetadata(md).build(), startMs)
            player.prepare()
            player.playWhenReady = true
        } catch (e: Exception) { Log.i("PREHRAVAC", "spuštění videa selhalo: ${e.javaClass.simpleName}"); playError = "Video se nepodařilo spustit" }
        vodTick?.cancel()
        vodTick = scope.launch {
            var n10 = 0
            while (vodNow != null) {
                delay(500)
                if (background) continue
                vodPos = player.currentPosition.coerceAtLeast(0)
                vodDur = player.duration.takeIf { it > 0 } ?: 0
                if (++n10 % 20 == 0 && player.isPlaying) saveVodPos()
            }
        }
    }

    var vodAudio by mutableStateOf("")

    private fun codecName(m: String?) = when (m) {
        "audio/ac3" -> "AC3"; "audio/eac3" -> "E-AC3"; "audio/eac3-joc" -> "E-AC3 Atmos"; "audio/vnd.dts" -> "DTS"; "audio/vnd.dts.hd" -> "DTS-HD"
        "audio/vnd.dts.uhd;profile=p2" -> "DTS:X"; "audio/true-hd" -> "TrueHD"; "audio/mp4a-latm" -> "AAC"; "audio/mpeg" -> "MP3"; "audio/opus" -> "Opus"; "audio/vorbis" -> "Vorbis"; "audio/flac" -> "FLAC"
        else -> m?.substringAfter('/') ?: "?"
    }

    private fun vodAudioReport(tracks: androidx.media3.common.Tracks) {
        val gs = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        if (gs.isEmpty()) { vodAudio = "Soubor nemá žádnou zvukovou stopu"; Log.i("ZVUK", "video: žádná zvuková stopa"); return }
        val parts = mutableListOf<String>(); var ok = false   // stopa se nepodporuje, kdyz ji zarizeni neumi dekodovat ani poslat dal
        for (g in gs) for (i in 0 until g.length) {
            val f = g.getTrackFormat(i); val sup = g.isTrackSupported(i); if (sup) ok = true
            parts += codecName(f.sampleMimeType) + (if (f.channelCount > 0) " ${f.channelCount} kan." else "") + (if (!sup) " (nepodporováno)" else "") + (if (g.isTrackSelected(i)) " *" else "")
        }
        Log.i("ZVUK", "video, zvukové stopy: " + parts.joinToString(", ") + " průchod=" + passthrough)
        vodAudio = if (ok) "Zvuk: " + parts.joinToString(", ") else "Zvuk (" + parts.joinToString(", ") + ") toto zařízení nepřehraje. Zkus ve výběru Zvuk (žlutá) vypnout Průchod zvuku"
    }

    // ---- archiv (zpetne prehravani) ----
    var archiveCh: Ch? = null
    private var archAlt: List<String> = emptyList()
    private var archIdx = 0

    fun canArchive(c: Ch, p: Prog?) = p != null && Archive.can(c.arch, p, System.currentTimeMillis() / 1000)

    /** pusti porad z archivu; po skonceni nebo Zpet se vrati na zivy kanal */
    fun playArchive(c: Ch, p: Prog) {
        val now = System.currentTimeMillis() / 1000
        val vs = if (Archive.can(c.arch, p, now)) Archive.variants(c, p, now) else emptyList()
        val u = vs.firstOrNull()
        if (u == null) { say("Tenhle pořad není v archivu"); return }
        archAlt = vs; archIdx = 0
        val fmt = java.text.SimpleDateFormat("d. M. HH:mm", Locale("cs"))
        Log.i("ARCHIV", "${c.name}: ${p.title} (${fmt.format(java.util.Date(p.start * 1000))}), typ ${c.arch.substringBefore('\u001F')}, posun ${archOffMin} min, server ${c.arch.split('\u001F').getOrNull(3).orEmpty().ifBlank { "?" }}, adresa 1/${vs.size}: ${Archive.mask(u)}")
        previewJob?.cancel(); previewId = null
        dialog = null
        if (vodNow != null) { vodTick?.cancel(); player.stop(); player.clearMediaItems(); vodNow = null }
        archiveCh = c; current = c
        mode = Mode.VOD
        startVod(VodNow("arch|${c.id}|${p.start}", "${c.name}  ·  ${p.title}  (${fmt.format(java.util.Date(p.start * 1000))})", u, null, c.ua, c.referer), 0)
    }

    fun showVodOverlay() { vodOverlay = true; vodOverlayTick++ }

    fun vodSeek(delta: Long) {
        if (vodNow == null || !player.isCurrentMediaItemSeekable) return
        val d = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val t = (player.currentPosition + delta).coerceIn(0, (d - 1000).coerceAtLeast(0))
        player.seekTo(t); vodPos = t; showVodOverlay()
    }

    fun vodSeekTo(frac: Float) {
        if (vodNow == null || vodDur <= 0 || !player.isCurrentMediaItemSeekable) return
        val t = (vodDur * frac.coerceIn(0f, 1f)).toLong()
        player.seekTo(t); vodPos = t; showVodOverlay()
    }

    fun vodTogglePause() { togglePause(); showVodOverlay() }

    private fun saveVodPos() {
        val n = vodNow ?: return
        if (n.key.startsWith("arch|")) return
        val pos = player.currentPosition; val dur = player.duration
        if (player.mediaItemCount == 0) return
        val e = prefs.edit()
        if (dur > 0 && pos > dur - 90_000) e.remove("vp_${n.key}") else if (pos > 15_000) e.putLong("vp_${n.key}", pos)
        e.apply()
    }

    private fun stopVodPlayback(backToBrowse: Boolean) {
        if (vodNow == null) return
        saveVodPos()
        vodTick?.cancel()
        player.stop(); player.clearMediaItems()
        vodNow = null; vodOverlay = false; playError = ""; paused = false
        streamStopped = true
        archiveCh?.let { c -> archiveCh = null; mode = Mode.PLAY; play(c); return }
        if (backToBrowse && vodCat == "#r") pickVodCat("#r")
    }

    private fun vodEnded() {
        val n = vodNow ?: return
        prefs.edit().remove("vp_${n.key}").apply()
        if (n.key.contains("|s|e")) { if (n.key !in vodEpSeen) { vodEpSeen = vodEpSeen + n.key; prefs.edit().putStringSet("vep", HashSet(vodEpSeen)).apply() } }
        else n.item?.let { if (!vodHas(2, it)) vodToggle(2, it) }
        val ser = vodSeries
        if (ser != null && n.item?.series == true && n.key.contains("|s|e")) {
            val cur = n.key.substringAfter("|s|e")
            val i = vodEps.indexOfFirst { it.id == cur }
            val next = vodEps.getOrNull(i + 1)
            val s = sources.firstOrNull { it.id == ser.src }
            if (i >= 0 && next != null && s != null) {
                say("Další díl: S%02dE%02d".format(next.season, next.num))
                startVod(VodNow(vodKey(s.id, true, "e" + next.id), vodEpTitle(ser, next), Xtream.episodeUrl(s, next.id, next.ext), ser), 0)
                return
            }
        }
        stopVodPlayback(true)
    }

    private fun serVod(l: List<Xtream.VodItem>) = l.joinToString("\n") { x -> listOf(x.src, if (x.series) "s" else "f", x.id, x.ext, x.name.replace('\t', ' ').replace('\n', ' '), x.poster).joinToString("\t") }
    private fun deserVod(s: String): List<Xtream.VodItem> = s.lines().mapNotNull { l ->
        val p = l.split('\t'); if (p.size < 6) null else p[0].toLongOrNull()?.let { Xtream.VodItem(it, p[1] == "s", p[2], p[4], p[5], p[3], "") }
    }
    private fun loadVodRecent(): List<Xtream.VodItem> = deserVod(prefs.getString("vodrec", "") ?: "")
    private fun sameVod(a: Xtream.VodItem, b: Xtream.VodItem) = a.src == b.src && a.series == b.series && a.id == b.id

    private fun addVodRecent(it: Xtream.VodItem) {
        vodRecent = (listOf(it) + vodRecent.filter { x -> !sameVod(x, it) }).take(40)
        prefs.edit().putString("vodrec", serVod(vodRecent)).apply()
    }

    // ---- oblibene, ke shlednuti, shlednuto (ulozeno jen v zarizeni, nic se nikam neposila) ----
    var vodFav by mutableStateOf(deserVod(prefs.getString("vfav", "") ?: ""))
    var vodLater by mutableStateOf(deserVod(prefs.getString("vlater", "") ?: ""))
    var vodSeen by mutableStateOf(deserVod(prefs.getString("vseen", "") ?: ""))
    var vodEpSeen by mutableStateOf<Set<String>>(prefs.getStringSet("vep", emptySet()) ?: emptySet())

    fun vodHas(list: Int, it: Xtream.VodItem) = (when (list) { 0 -> vodFav; 1 -> vodLater; else -> vodSeen }).any { x -> sameVod(x, it) }

    fun vodToggle(list: Int, it: Xtream.VodItem) {
        fun flip(l: List<Xtream.VodItem>) = if (l.any { x -> sameVod(x, it) }) l.filter { x -> !sameVod(x, it) } else listOf(it) + l
        val e = prefs.edit()
        when (list) {
            0 -> { vodFav = flip(vodFav); e.putString("vfav", serVod(vodFav)) }
            1 -> { vodLater = flip(vodLater); e.putString("vlater", serVod(vodLater)) }
            else -> {
                vodSeen = flip(vodSeen); e.putString("vseen", serVod(vodSeen))
                if (vodSeen.any { x -> sameVod(x, it) } && vodLater.any { x -> sameVod(x, it) }) { vodLater = vodLater.filter { x -> !sameVod(x, it) }; e.putString("vlater", serVod(vodLater)) }
            }
        }
        e.apply()
        vodCat?.let { if (it.length == 2 && it[0] == '#' && it != "#s") pickVodCat(it) }
    }

    fun vodToggleEpSeen(key: String) {
        vodEpSeen = if (key in vodEpSeen) vodEpSeen - key else vodEpSeen + key
        prefs.edit().putStringSet("vep", HashSet(vodEpSeen)).apply()
        say(if (key in vodEpSeen) "Označeno jako shlédnuté" else "Označeno jako neshlédnuté")
    }

    fun togglePause() {
        if (player.isPlaying || player.playWhenReady) { player.pause(); paused = true }
        else { player.play(); paused = false }
    }

    fun seekBack() { if (player.isCurrentMediaItemSeekable) player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
    fun toLive() { player.seekToDefaultPosition(); player.play(); paused = false }

    fun loadDetail() {
        val c = current ?: return
        showDetail = !showDetail
        ping()
        if (showDetail) refreshStreamInfo()
        if (showDetail) scope.launch {
            try { detail = repo.epg(c.id, 3).firstOrNull { it.start <= nowSec && nowSec < it.stop } } catch (_: Exception) {}
        }
    }

    // ---- informace o streamu (INFO, druhe stisknuti rozbali popis + tyto udaje) ----
    var streamInfo by mutableStateOf("")

    private fun codec(mime: String?) = when (mime) {
        "video/avc" -> "H.264"; "video/hevc" -> "H.265"; "video/mpeg2" -> "MPEG-2"; "video/av01" -> "AV1"; "video/x-vnd.on2.vp9" -> "VP9"
        "audio/mp4a-latm" -> "AAC"; "audio/ac3" -> "AC-3"; "audio/eac3" -> "E-AC-3"; "audio/mpeg" -> "MP3"; "audio/mpeg-L2" -> "MP2"
        "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"; null -> "?"; else -> mime.substringAfter('/')
    }

    fun refreshStreamInfo() {
        val v = player.videoFormat
        val a = player.audioFormat
        val sb = StringBuilder()
        if (v != null) {
            sb.append("Video: ").append(v.width).append("x").append(v.height)
            if (v.frameRate > 0) sb.append("  ").append(String.format(Locale.US, "%.3g", v.frameRate)).append(" fps")
            sb.append("  ").append(codec(v.sampleMimeType))
            val br = if (v.averageBitrate > 0) v.averageBitrate else v.bitrate
            if (br > 0) sb.append("  ").append(String.format(Locale.US, "%.1f", br / 1_000_000f)).append(" Mb/s")
        } else sb.append("Video: zatím nic")
        sb.append("\n")
        if (a != null) {
            sb.append("Zvuk: ").append(codec(a.sampleMimeType))
            if (a.channelCount > 0) sb.append("  ").append(a.channelCount).append(" kan.")
            if (a.sampleRate > 0) sb.append("  ").append(a.sampleRate / 1000).append(" kHz")
            a.language?.takeIf { it != "und" }?.let { sb.append("  ").append(it) }
        } else sb.append("Zvuk: zatím nic")
        sb.append("\n")
        val buf = ((player.bufferedPosition - player.currentPosition) / 1000f).coerceAtLeast(0f)
        sb.append("Buffer: ").append(String.format(Locale.US, "%.1f", buf)).append(" s")
        player.videoDecoderCounters?.let { it.ensureUpdated(); sb.append("   Vynechané snímky: ").append(it.droppedBufferCount) }
        sb.append("   Dekodér: ").append(if (softwareNow) "software" else "hardware")
        if (playError.isNotEmpty()) sb.append("\n").append(playError)
        streamInfo = sb.toString()
    }

    // ---- stopy zvuku a titulku ----
    private fun trackLabel(f: Format, i: Int): String {
        val lang = f.language?.takeIf { it != "und" }?.let { Locale(it).displayLanguage }?.takeIf { it.isNotBlank() }
        val parts = listOfNotNull(lang, f.label, f.channelCount.takeIf { it > 0 }?.let { "${it} kan." })
        return if (parts.isEmpty()) "Stopa ${i + 1}" else parts.joinToString(" - ")
    }

    // ---- zapamatovani zvuku a titulku pro kazdy kanal (jen zive vysilani) ----
    private var audioApplied = false
    private var textApplied = false

    private fun trackKey(type: Int) = (if (type == C.TRACK_TYPE_AUDIO) "ta_" else "ts_") + (playingCh?.id ?: "")

    private fun rememberTrack(type: Int, f: Format?) {
        if (playingCh == null) return
        val v = if (f == null) "off" else (f.language ?: "") + "|" + (f.label ?: "")
        prefs.edit().putString(trackKey(type), v).apply()
        Log.i("STOPA", (if (type == C.TRACK_TYPE_AUDIO) "zvuk" else "titulky") + ": zapamatováno $v")
    }

    private fun applySavedTracks(tracks: androidx.media3.common.Tracks) {
        if (playingCh == null) return
        for (type in listOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT)) {
            if (if (type == C.TRACK_TYPE_AUDIO) audioApplied else textApplied) continue
            val groups = tracks.groups.filter { it.type == type }
            if (groups.isEmpty()) continue
            val saved = prefs.getString(trackKey(type), null)
            if (type == C.TRACK_TYPE_AUDIO) audioApplied = true else textApplied = true
            if (saved == null) continue
            if (saved == "off") {
                if (type == C.TRACK_TYPE_TEXT) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, true).build()
                continue
            }
            val lang = saved.substringBefore('|'); val label = saved.substringAfter('|')
            var best: Pair<androidx.media3.common.Tracks.Group, Int>? = null
            for (g in groups) for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                if ((f.language ?: "") == lang && (f.label ?: "") == label) { best = g to i; break }
                if (best == null && (f.language ?: "") == lang) best = g to i
            }
            val b = best ?: continue
            if (b.first.isTrackSelected(b.second)) continue
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(type, false)
                .setOverrideForType(TrackSelectionOverride(b.first.mediaTrackGroup, b.second)).build()
            Log.i("STOPA", (if (type == C.TRACK_TYPE_AUDIO) "zvuk" else "titulky") + ": obnoveno $saved")
        }
    }

    fun trackOptions(type: Int): List<TrackOpt> {
        val out = mutableListOf<TrackOpt>()
        val groupsT = player.currentTracks.groups.filter { it.type == type }
        for (g in groupsT) for (i in 0 until g.length) {
            if (!g.isTrackSupported(i)) continue
            out += TrackOpt(trackLabel(g.getTrackFormat(i), out.size), g.isTrackSelected(i)) {
                rememberTrack(type, g.getTrackFormat(i))
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(type, false)
                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
            }
        }
        if (type == C.TRACK_TYPE_TEXT) {
            val none = groupsT.none { it.isSelected }
            out.add(0, TrackOpt("Vypnuto", none) {
                rememberTrack(type, null)
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, true).build()
            })
        }
        return out
    }

    // ---- seznam kanalu / skupiny / hledani ----
    fun groupNames(): List<String> = listOf("Všechny", "Oblíbené", "Naposledy") + channels.mapTo(HashSet()) { it.group }.let { has -> groups.filter { it in has } }

    fun shownChannels(): List<Ch> {
        val names = groupNames()
        val base = when (groupIdx) {
            0 -> channels
            1 -> channels.filter { it.fav }
            2 -> recentIds.mapNotNull { id -> channels.firstOrNull { it.id == id } }
            else -> channels.filter { it.group == names.getOrNull(groupIdx) }
        }
        val q = search.trim()
        return if (q.isEmpty()) base else base.filter { it.name.contains(q, true) }
    }

    fun cycleGroup() { groupIdx = (groupIdx + 1) % groupNames().size }

    fun openList() {
        mode = Mode.LIST
        focusId = current?.id
        if (listStops) { zapJob?.cancel(); player.stop(); player.clearMediaItems(); streamStopped = true }
    }

    /** Zpet na prehravani z libovolne obrazovky (seznam, nastaveni, mrizka). */
    fun closeList() {
        previewJob?.cancel()
        val wasPreview = previewId != null && previewId != current?.id
        mode = Mode.PLAY
        previewId = null
        if (streamStopped || wasPreview) current?.let { startStream(it) }
    }

    fun openSettings() {
        dialog = null
        mode = Mode.SETTINGS
    }

    // ---- mrizka programu s nahledem v rohu ----
    var guideDay by mutableIntStateOf(0)

    fun dayStart(d: Int): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DAY_OF_YEAR, d)
        return c.timeInMillis / 1000
    }

    private fun guideStart(): Long {
        val now = System.currentTimeMillis() / 1000
        if (guideDay == 0) return (now - 1800) / 1800 * 1800
        return dayStart(guideDay)
    }

    /** nejstarsi den (zaporne cislo = dny zpet), na ktery je program ulozeny; nejvic podle volby "Uchovat program zpetne" */
    private var archDaysCache = 0
    fun guideMinDay(): Int {
        val maxBack = maxOf(pastHours, archDaysCache * 24) / 24
        if (maxBack <= 0 || guideSince <= 0L) return 0
        var d = 0
        while (d > -maxBack && guideSince < dayStart(d)) d--
        return d
    }

    /** posledni den (0 = dnes), na ktery je program stazeny; bez udaje 6 */
    fun guideMaxDay(): Int {
        if (guideUntil <= 0L) return 14
        var d = 0
        while (d < 14 && dayStart(d + 1) < guideUntil) d++
        return d
    }

    fun openGuide() {
        dialog = null
        mode = Mode.GUIDE
        previewId = null
        if (streamStopped) current?.let { startStream(it) }
        guideDay = 0
        guideRestore = null
        loadGuide()
    }

    private var lastGuideLog = ""
    private fun logGuideRange() {
        val f = java.text.SimpleDateFormat("dd.MM. HH:mm", java.util.Locale.US)
        val s = "mřížka: program od ${f.format(java.util.Date(guideSince * 1000))} do ${f.format(java.util.Date(guideUntil * 1000))}, dny ${guideMinDay()} až ${guideMaxDay()}"
        if (s != lastGuideLog) { lastGuideLog = s; Log.i("MRIZKA", s) }
    }

    private fun loadGuide() {
        guideT0 = guideStart()
        guideSel = null
        guideGoto = null
        scope.launch {
            guideLoading = true
            try { guide = repo.guide(guideT0, 24); archDaysCache = repo.archDays(); guideUntil = repo.guideUntil; guideSince = repo.guideSince; logGuideRange() } catch (e: Exception) { message = "Program nejde načíst: ${e.message}" }
            guideLoading = false
        }
    }

    // po prepnuti dne zustane kurzor na stejnem kanalu a ve stejnou denni dobu (kanal, casova kotva)
    var guideRestore by mutableStateOf<Pair<String, Long>?>(null)

    /** cervena v mrizce: zpet na aktualni cas (dnes), kurzor na prave bezici porad vybraneho kanalu */
    fun guideNow() {
        val chId = guideSel?.first?.id ?: guideRestore?.first ?: current?.id
        guideBusy = true
        guideRestore = if (chId != null) chId to nowSec else null
        guideDay = 0
        loadGuide()
    }

    fun guideShift(d: Int) {
        val n = (guideDay + d).coerceIn(guideMinDay(), guideMaxDay())
        if (n != guideDay) {
            guideBusy = true
            val chId = guideSel?.first?.id ?: guideRestore?.first ?: current?.id
            val anchor = if (guideAnchor > 0L) guideAnchor else nowSec
            guideRestore = if (chId != null) chId to (anchor + (n - guideDay) * 86400L) else null
            guideDay = n
            loadGuide()
        }
    }

    /** sipka vpravo na konci dne / vlevo na zacatku dne: prejde na dalsi / predchozi den (kurzor na stejnem kanalu) */
    fun guideEdge(dir: Int): Boolean {
        val n = (guideDay + dir).coerceIn(guideMinDay(), guideMaxDay())
        if (n == guideDay) return false
        guideBusy = true
        val chId = guideSel?.first?.id ?: guideRestore?.first ?: current?.id
        guideRestore = if (chId != null) chId to (if (dir > 0) dayStart(n) + 60L else dayStart(n + 1) - 60L) else null
        guideDay = n
        loadGuide()
        return true
    }

    // navigace nahoru/dolu v mrizce: drzime "casovou kotvu", aby kurzor skocil na porad, ktery bezi ve stejny cas
    var guideGoto by mutableStateOf<Pair<String, Long>?>(null)      // (kanal, zacatek poradu; -1 = bez programu)
    var guideAnchor = 0L
    var guideKeepAnchor = false

    fun guideVertical(dir: Int, list: List<Ch>): Int? {
        val (ch, _) = guideSel ?: return null
        val idx = list.indexOfFirst { it.id == ch.id }
        val ni = idx + dir
        if (idx < 0 || ni !in list.indices) return null
        val nc = list[ni]
        val progs = guide[nc.id].orEmpty()
        val pick = progs.firstOrNull { guideAnchor in it.start until it.stop }
            ?: progs.minByOrNull { kotlin.math.abs(it.start - guideAnchor) }
        guideKeepAnchor = true
        guideGoto = nc.id to (pick?.start ?: -1L)
        return ni
    }

    var guideDesc by mutableStateOf("")
    private var descJob: Job? = null

    fun guideFocus(ch: Ch, p: Prog?) {
        if (guideBusy) return
        guideSel = ch to p
        guideDesc = ""
        descJob?.cancel()
        if (p != null) descJob = scope.launch { delay(150); guideDesc = try { repo.desc(ch.id, p) } catch (_: Exception) { "" } }
        if (previewAuto && ch.id != previewId && !(previewId == null && ch.id == current?.id)) {
            previewJob?.cancel()
            previewJob = scope.launch { delay(700); previewId = ch.id; startStream(ch, preview = true) }
        }
    }

    fun guidePlay(ch: Ch) { previewJob?.cancel(); previewId = null; play(ch); mode = Mode.PLAY }

    // ---- uprava kanalu ----
    private fun op(keepFocus: String?, block: suspend () -> Unit) {
        scope.launch {
            try { block(); focusId = keepFocus; load(initial = false) }
            catch (e: Exception) { say("Změna se nepovedla: ${Net.explain(e)}") }
        }
    }

    fun toggleFav(c: Ch) = op(c.id) { repo.setFav(c.id, !c.fav) }
    fun toggleHidden(c: Ch) = op(c.id) { repo.setHidden(c.id, !c.hidden) }
    fun rename(c: Ch, name: String) = op(c.id) { repo.rename(c.id, name) }
    fun shiftChannel(c: Ch, min: Int) = op(c.id) { repo.setShift(c.id, if (min == 0) 0 else (c.shiftMin + min).coerceIn(-720, 720)) }

    /** posune kanal o misto v ramci prave zobrazene skupiny */
    fun move(c: Ch, d: Int) {
        val shown = shownChannels()
        val n = shown.getOrNull(shown.indexOfFirst { it.id == c.id } + d) ?: return
        if (groupIdx == 2) { say("Skupina Naposledy se řadí sama"); return }
        val ids = channels.map { it.id }.toMutableList()
        ids.remove(c.id)
        ids.add(ids.indexOf(n.id) + (if (d > 0) 1 else 0), c.id)
        op(c.id) { repo.saveOrder(ids) }
    }

    /** key: null = automaticky, "" = bez programu */
    fun assignEpg(c: Ch, key: String?) {
        op(c.id) { repo.setEpg(c.id, key) }
        if (!key.isNullOrEmpty()) scope.launch {
            // porady nepouzivanych kanalu se neukladaji, takze nove prirazeny program je potreba stahnout
            delay(300)
            if (repo.epg(c.id, 48).isEmpty()) { say("Stahuji program pro ${c.name}"); refresh(force = true, only = repo.epgSourceOf(key)) }
        }
    }

    fun resetOrder() { op(null) { repo.resetOrder() }; say("Ruční pořadí zrušeno") }
    fun toggleAlphabetical() { alphabetical = !alphabetical; prefs.edit().putBoolean("abc", alphabetical).apply(); op(null) {} }
    fun refreshNow() { if (sources.isEmpty()) say("Nejdřív přidej zdroj") else { refresh(force = true); say("Obnovuji...") } }

    // ---- co zobrazit: zdroj > skupiny > kanaly ----
    var pickSrcs by mutableStateOf<List<PickSrc>>(emptyList())
    var pickGroups by mutableStateOf<List<PickGroup>>(emptyList())
    var pickChs by mutableStateOf<List<PickCh>>(emptyList())
    var pickSrc by mutableStateOf<PickSrc?>(null)
    var pickGroup by mutableStateOf("")
    var pickQ by mutableStateOf("")            // hledani ve skupinach
    var pickChQ by mutableStateOf("")          // hledani v kanalech
    var pickSort by mutableStateOf(false)          // rezim razeni skupin
    var pickHold by mutableStateOf<String?>(null)  // skupina, kterou prave "drzi" ovladac a sipky ji posouvaji
    var pickFocus: String? = null              // radek, na ktery se ma vratit vyber
    private var pickFromForm = false
    private var pickJob: Job? = null
    private var pickReload: Job? = null

    /** zmeny se ukladaji jedna po druhe; seznam kanalu se prestavi az po chvili klidu */
    private fun pickWrite(block: suspend () -> Unit) {
        val prev = pickJob
        pickJob = scope.launch { prev?.join(); try { block() } catch (e: Exception) { say("Změna se nepovedla: ${Net.explain(e)}") } }
        pickReload?.cancel()
        pickReload = scope.launch { delay(600); pickJob?.join(); load(initial = false) }
    }
    private fun pickRead(block: suspend () -> Unit) { scope.launch { pickJob?.join(); try { block() } catch (e: Exception) { say(Net.explain(e)) } } }

    fun openPick() = pickRead {
        val from = pickSrc
        pickFromForm = false
        pickSrcs = repo.pickSources(); pickFocus = from?.id?.toString() ?: pickSrcs.firstOrNull()?.id?.toString(); dialog = Dlg.Pick
    }
    fun openPickSource(id: Long, fromForm: Boolean = false) = pickRead {
        val s = repo.pickSources().firstOrNull { it.id == id } ?: return@pickRead
        pickFromForm = fromForm; pickQ = ""; pickSort = false; pickHold = null; pickSrc = s; pickGroups = repo.pickGroups(id); pickFocus = null; dialog = Dlg.PickGroups
    }
    fun openPickGroup(g: String) = pickRead {
        val s = pickSrc ?: return@pickRead
        pickChQ = ""; pickGroup = g; pickChs = repo.pickChannels(s.id, g); pickFocus = null; dialog = Dlg.PickChannels
    }
    fun pickBack() {
        when (dialog) {
            Dlg.PickChannels -> pickRead {
                // poradi skupin zustava, jen se prepocitaji stavy
                val s = pickSrc ?: return@pickRead
                val fresh = repo.pickGroups(s.id).associateBy { it.name }
                pickGroups = pickGroups.map { fresh[it.name] ?: it }
                pickFocus = pickGroup; dialog = Dlg.PickGroups
            }
            Dlg.PickGroups -> if (pickSort) { if (pickHold != null) pickHold = null else pickEndSort() }
                else if (pickFromForm) dialog = Dlg.SourceEdit else openPick()
            else -> { dialog = null; pickSrc = null }
        }
    }
    fun pickStartSort() { pickQ = ""; pickHold = null; pickFocus = pickGroups.firstOrNull()?.name; pickSort = true }
    fun pickEndSort() { pickFocus = pickHold ?: pickGroups.firstOrNull()?.name; pickSort = false; pickHold = null }
    fun pickHoldToggle(name: String) { pickHold = if (pickHold == name) null else name }
    fun pickMoveGroup(name: String, d: Int) {
        val s = pickSrc ?: return
        val i = pickGroups.indexOfFirst { it.name == name }; val j = i + d
        if (i < 0 || j !in pickGroups.indices) return
        pickGroups = pickGroups.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
        pickWrite { repo.moveGroup(s.id, name, d) }
    }
    fun pickSortAz() {
        val s = pickSrc ?: return
        val col = java.text.Collator.getInstance(java.util.Locale("cs"))
        pickGroups = pickGroups.sortedWith { a, b -> col.compare(a.name, b.name) }
        pickWrite { repo.sortGroupsAz() }
        say("Skupiny seřazeny podle abecedy")
    }
    fun pickSortReset() {
        val s = pickSrc ?: return
        pickWrite { repo.resetGroupOrder() }
        pickRead { pickGroups = repo.pickGroups(s.id) }
        say("Pořadí skupin je zase podle zdroje")
    }
    fun pickShownGroups() = pickGroups.filter { pickQ.isBlank() || Names.plain(it.name).contains(Names.plain(pickQ)) }
    fun pickShownChs() = pickChs.filter { pickChQ.isBlank() || Names.plain(it.name).contains(Names.plain(pickChQ)) }

    private fun flip(g: PickGroup, on: Boolean) = g.copy(on = on, visible = if (on && g.visible == 0) g.total else g.visible)
    fun pickToggle(g: PickGroup) {
        val s = pickSrc ?: return
        pickGroups = pickGroups.map { if (it.name == g.name) flip(it, !g.on) else it }
        pickWrite { repo.setGroups(s.id, listOf(g.name), !g.on) }
    }
    /** vsechny, nebo pri hledani jen nalezene skupiny */
    fun pickAll(on: Boolean) {
        val s = pickSrc ?: return
        val names = pickShownGroups().map { it.name }; val set = names.toSet()
        pickGroups = pickGroups.map { if (it.name in set) flip(it, on) else it }
        val every = pickQ.isBlank()
        if (every) pickSrc = s.copy(newGroups = on)
        pickWrite { repo.setGroups(s.id, names, on); if (every) repo.setNewGroups(s.id, on) }
    }
    fun pickNew() {
        val s = pickSrc ?: return
        pickSrc = s.copy(newGroups = !s.newGroups)
        pickWrite { repo.setNewGroups(s.id, !s.newGroups) }
    }
    fun pickToggle(c: PickCh) {
        val s = pickSrc ?: return; val g = pickGroup
        pickChs = pickChs.map { if (it.id == c.id) it.copy(on = !c.on) else it }
        pickWrite { repo.setChannelOn(s.id, g, c.id, !c.on) }
    }
    fun pickAllChs(on: Boolean) {
        val s = pickSrc ?: return; val g = pickGroup
        val ids = pickShownChs().map { it.id }; val set = ids.toSet()
        pickChs = pickChs.map { if (it.id in set) it.copy(on = on) else it }
        pickWrite { repo.setChannelsOn(s.id, g, ids, on) }
    }

    fun openEpgPicker(c: Ch) {
        scope.launch {
            try { epgList = repo.epgChannels(); dialog = Dlg.EpgPick(c) }
            catch (e: Exception) { message = "EPG seznam nejde: ${e.message}" }
        }
    }

    fun openEpg(c: Ch) {
        dialog = Dlg.Epg(c)
        epgProgs = emptyList(); epgLoading = true
        scope.launch {
            try { epgProgs = repo.epg(c.id, 168, past = if (c.arch.isNotEmpty()) (Archive.days(c.arch).takeIf { it > 0 } ?: 7).coerceAtMost(10) * 24 else 2) } catch (_: Exception) {}
            epgLoading = false
        }
    }

    fun openHidden() {
        scope.launch {
            try { allChannels = repo.channels(all = true).channels; dialog = Dlg.Hidden }
            catch (e: Exception) { message = "Seznam nejde: ${e.message}" }
        }
    }

    // ---- nastaveni ----
    fun cycleBuffer() { bufIdx = (bufIdx + 1) % BUFFER_NAMES.size; prefs.edit().putInt("buf", bufIdx).apply(); rebuildPlayer() }
    fun toggleAfr() {
        afr = !afr; prefs.edit().putBoolean("afr", afr).apply()
        player.videoChangeFrameRateStrategy =
            if (afr) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
    }
    fun togglePassthrough() { passthrough = !passthrough; prefs.edit().putBoolean("pass", passthrough).apply(); rebuildPlayer() }
    fun toggleRefreshOnStart() { refreshOnStart = !refreshOnStart; prefs.edit().putBoolean("rstart", refreshOnStart).apply() }
    fun toggleListStops() { listStops = !listStops; prefs.edit().putBoolean("lstop", listStops).apply() }
    fun togglePreview() { previewAuto = !previewAuto; prefs.edit().putBoolean("prev", previewAuto).apply() }
    fun cycleSubPos() { subPos = (subPos + 1) % SUB_LINE.size; prefs.edit().putInt("subpos", subPos).apply() }
    fun cycleSubColor() { subColor = (subColor + 1) % SUB_COLOR.size; prefs.edit().putInt("subcol", subColor).apply(); if (subColor == 6) dialog = Dlg.SubHex(false) }
    fun cycleSubBg() { subBg = (subBg + 1) % SUB_BG_NAMES.size; prefs.edit().putInt("subbg", subBg).apply(); if (subBg == 4) dialog = Dlg.SubHex(true) }
    fun cycleSubSize() { subSize = (subSize + 1) % SUB_SIZE.size; prefs.edit().putInt("subsize", subSize).apply() }
    fun subColorInt() = if (subColor == 6) subCustomColor else SUB_COLOR[subColor.coerceIn(0, SUB_COLOR.size - 1)]
    fun subBgInt() = if (subBg == 4) subCustomBg else SUB_BG[subBg.coerceIn(0, SUB_BG.size - 1)]
    fun setSubHex(bg: Boolean, text: String) {
        val t = text.trim().removePrefix("#").filter { it.isLetterOrDigit() }
        val n = t.toLongOrNull(16)
        if (n != null && (t.length == 6 || t.length == 8)) {
            val c = if (t.length == 6) (if (bg) 0xCC000000L or n else 0xFF000000L or n).toInt() else n.toInt()
            if (bg) { subCustomBg = c; prefs.edit().putInt("subbgc", c).apply() } else { subCustomColor = c; prefs.edit().putInt("subcolc", c).apply() }
        } else say("Barva se nepoznala. Zadej šest znaků, třeba FFD700")
        dialog = if (subFromStyle) Dlg.SubStyle else null
    }
    fun resetSubDelay() { subDelay = subDelayDef; subShiftUs = -subDelay * 1000L }
    fun subDelayStep(ms: Int) { subDelay = if (ms == 0) 0 else (subDelay + ms).coerceIn(-30_000, 30_000); subShiftUs = -subDelay * 1000L }
    fun saveSubDelayDefault() { subDelayDef = subDelay; prefs.edit().putInt("subdelay", subDelay).apply(); say("Posun ${delayText(subDelay)} je výchozí pro další videa") }
    fun cycleSubDelayDef() {
        val i = SUB_DELAY_PRESETS.indexOf(subDelayDef)
        subDelayDef = SUB_DELAY_PRESETS[(i + 1) % SUB_DELAY_PRESETS.size]; prefs.edit().putInt("subdelay", subDelayDef).apply()
        resetSubDelay()
    }
    fun toggleAutoTracks() { autoTracks = !autoTracks; prefs.edit().putBoolean("autotracks", autoTracks).apply() }

    private var lastText: Pair<androidx.media3.common.Tracks.Group, Int>? = null
    fun subsOn() = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
    fun subsToggle() {
        if (subsOn()) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build(); return
        }
        val gs = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        val cands = gs.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }
        val pick = lastText?.takeIf { l -> gs.any { it.mediaTrackGroup == l.first.mediaTrackGroup } } ?: cands.firstOrNull { isCz(it.first.getTrackFormat(it.second)) } ?: cands.firstOrNull()
        if (pick == null) { say("Tohle video nemá žádné titulky"); return }
        selectTrack(C.TRACK_TYPE_TEXT, pick)
    }
    private fun selectTrack(type: Int, p: Pair<androidx.media3.common.Tracks.Group, Int>) {
        if (type == C.TRACK_TYPE_TEXT) lastText = p
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(p.first.mediaTrackGroup, p.second)).build()
    }

    // ---- automaticky vyber zvuku a titulku u filmu a serialu ----
    private var vodAutoAudio = false
    private var vodAutoText = false
    private var vodAutoLang = ""
    private fun isCz(f: Format): Boolean {
        val l = (f.language ?: "").lowercase(Locale.ROOT).substringBefore('-')
        if (l == "cs" || l == "cz" || l == "ces" || l == "cze") return true
        val lb = (f.label ?: "").lowercase(Locale.ROOT)
        return Regex("(^|[^a-z])cz([^a-z]|$)|čes|czech|cesk").containsMatchIn(lb)
    }
    private fun isEn(f: Format): Boolean {
        val l = (f.language ?: "").lowercase(Locale.ROOT).substringBefore('-')
        if (l == "en" || l == "eng") return true
        val lb = (f.label ?: "").lowercase(Locale.ROOT)
        return Regex("english|angl|(^|[^a-z])eng([^a-z]|$)").containsMatchIn(lb)
    }
    private fun isForced(f: Format): Boolean {
        if (f.selectionFlags and C.SELECTION_FLAG_FORCED != 0) return true
        val lb = (f.label ?: "").lowercase(Locale.ROOT)
        return lb.contains("forced") || lb.contains("vynucen") || lb.contains("nucen")
    }
    private fun vodAutoTracks(tracks: androidx.media3.common.Tracks) {
        if (!autoTracks) return
        fun cands(type: Int, onlySupported: Boolean = true) = tracks.groups.filter { it.type == type }
            .flatMap { g -> (0 until g.length).filter { !onlySupported || g.isTrackSupported(it) }.map { g to it } }
        val audio = cands(C.TRACK_TYPE_AUDIO)
        if (!vodAutoAudio && audio.isNotEmpty()) {
            vodAutoAudio = true
            val cz = audio.firstOrNull { isCz(it.first.getTrackFormat(it.second)) }
            val en = audio.firstOrNull { isEn(it.first.getTrackFormat(it.second)) }
            vodAutoLang = if (cz != null) "cs" else if (en != null) "en" else ""
            val pick = cz ?: en
            if (pick != null && !pick.first.isTrackSelected(pick.second)) { selectTrack(C.TRACK_TYPE_AUDIO, pick); Log.i("STOPA", "automaticky zvuk: $vodAutoLang") }
            else if (pick != null) Log.i("STOPA", "automaticky zvuk: $vodAutoLang (už vybraný)")
        }
        val text = cands(C.TRACK_TYPE_TEXT, false)
        if (vodAutoAudio && !vodAutoText && text.isNotEmpty()) {
            vodAutoText = true
            val czAll = text.filter { isCz(it.first.getTrackFormat(it.second)) }
            val pick = when (vodAutoLang) {
                "cs" -> czAll.firstOrNull { isForced(it.first.getTrackFormat(it.second)) }
                "en" -> czAll.firstOrNull { !isForced(it.first.getTrackFormat(it.second)) } ?: czAll.firstOrNull()
                else -> null }
            if (pick != null) { selectTrack(C.TRACK_TYPE_TEXT, pick); Log.i("STOPA", "automaticky titulky: české (zvuk $vodAutoLang)") }
        }
    }

    // ---- info o souboru ----
    var vodSize by mutableLongStateOf(-1L)
    private fun fetchVodSize(url: String, ua: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("User-Agent", ua)
                c.requestMethod = "HEAD"
                var len = c.contentLengthLong
                if (c.responseCode !in 200..299 || len <= 0) {
                    c.disconnect()
                    val g = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    g.connectTimeout = 8000; g.readTimeout = 8000; g.setRequestProperty("User-Agent", ua); g.setRequestProperty("Range", "bytes=0-0")
                    len = g.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1L
                    g.disconnect()
                } else c.disconnect()
                if (vodNow?.url == url) vodSize = len
            } catch (_: Exception) {}
        }
    }

    private fun videoName(m: String?) = when (m) {
        "video/avc" -> "H.264"; "video/hevc" -> "H.265 (HEVC)"; "video/av01" -> "AV1"; "video/x-vnd.on2.vp9" -> "VP9"; "video/x-vnd.on2.vp8" -> "VP8"
        "video/mpeg2" -> "MPEG-2"; "video/mp4v-es" -> "MPEG-4"; "video/dolby-vision" -> "Dolby Vision"; "video/wvc1", "video/x-ms-wmv" -> "VC-1"
        else -> m?.substringAfter('/') ?: "?"
    }
    private fun textName(m: String?) = when (m) {
        "application/x-subrip" -> "SubRip"; "text/x-ssa" -> "ASS/SSA"; "text/vtt" -> "WebVTT"; "application/pgs" -> "PGS (obrázkové)"
        "application/dvbsubs" -> "DVB (obrázkové)"; "application/vobsub" -> "VobSub (obrázkové)"; "application/ttml+xml" -> "TTML"; "application/x-mp4-vtt" -> "WebVTT"
        "application/cea-608", "application/cea-708" -> "CEA"; "application/x-quicktime-tx3g" -> "tx3g"; else -> m?.substringAfter('/') ?: "?"
    }
    private fun langName(f: Format) = f.language?.takeIf { it != "und" }?.let { Locale(it).getDisplayLanguage(Locale("cs")) }?.takeIf { it.isNotBlank() } ?: "neznámý jazyk"
    private fun mbps(bps: Int) = "%.1f Mb/s".format(Locale.US, bps / 1_000_000f).replace('.', ',')
    private fun gb(b: Long) = if (b >= 1_000_000_000L) "%.2f GB".format(Locale.US, b / 1e9).replace('.', ',') else "%.0f MB".format(Locale.US, b / 1e6)

    /** radky "nazev" a "hodnota" pro okno Info o souboru */
    fun fileInfo(): List<Pair<String, String>> {
        val n = vodNow ?: return emptyList()
        val out = mutableListOf<Pair<String, String>>()
        out += "Název" to n.title
        val ext = n.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase(Locale.ROOT).takeIf { it.length in 2..5 }
        if (ext != null) out += "Kontejner" to ext.uppercase(Locale.ROOT)
        if (vodSize > 0) out += "Velikost" to gb(vodSize)
        val dur = player.duration.takeIf { it > 0 } ?: 0L
        if (dur > 0) out += "Délka" to hms(dur)
        if (vodSize > 0 && dur > 0) out += "Průměrný datový tok" to mbps((vodSize * 8_000L / dur).toInt())
        val vf = player.videoFormat
        if (vf != null) {
            val ci = vf.colorInfo
            val hdr = when {
                vf.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
                ci?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
                ci?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
                ci != null && ci.colorTransfer == C.COLOR_TRANSFER_SDR -> "ne (SDR)"
                else -> "ne (SDR)" }
            out += "Video" to videoName(vf.sampleMimeType) + (vf.codecs?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
            if (vf.width > 0) out += "Rozlišení" to "${vf.width} × ${vf.height}" + when {
                vf.height >= 2000 -> " (4K)"; vf.height >= 1000 -> " (Full HD)"; vf.height >= 700 -> " (HD)"; else -> "" }
            if (vf.frameRate > 0f) out += "Snímková frekvence" to "%.3f".format(Locale.US, vf.frameRate).trimEnd('0').trimEnd('.').replace('.', ',') + " fps"
            out += "HDR" to hdr
            val bd = ci?.lumaBitdepth ?: -1
            if (bd > 0) out += "Barevná hloubka" to "$bd bit"
            if (vf.bitrate > 0) out += "Datový tok videa" to mbps(vf.bitrate)
        }
        val tr = player.currentTracks
        val ag = tr.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        ag.flatMap { g -> (0 until g.length).map { g to it } }.forEachIndexed { i, (g, k) ->
            val f = g.getTrackFormat(k)
            val txt = langName(f) + ", " + codecName(f.sampleMimeType) + (if (f.channelCount > 0) ", ${f.channelCount} kan." else "") +
                (if (f.sampleRate > 0) ", ${f.sampleRate / 1000} kHz" else "") + (if (f.bitrate > 0) ", ${f.bitrate / 1000} kb/s" else "") +
                (f.label?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") + (if (!g.isTrackSupported(k)) "  [zařízení nepřehraje]" else "") + (if (g.isTrackSelected(k)) "  < přehrává se" else "")
            out += (if (i == 0) "Zvuk" else "") to txt
        }
        if (ag.isEmpty()) out += "Zvuk" to "žádná stopa"
        val tg = tr.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        tg.flatMap { g -> (0 until g.length).map { g to it } }.forEachIndexed { i, (g, k) ->
            val f = g.getTrackFormat(k)
            val txt = langName(f) + ", " + textName(f.sampleMimeType) + (if (isForced(f)) ", vynucené" else "") +
                (f.label?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") + (if (g.isTrackSelected(k)) "  < zapnuto" else "")
            out += (if (i == 0) "Titulky" else "") to txt
        }
        if (tg.isEmpty()) out += "Titulky" to "žádné"
        return out
    }
    fun cycleFont() { fontIdx = (fontIdx + 1) % FONT_NAMES.size; prefs.edit().putInt("font", fontIdx).apply() }
    fun cycleAlpha() { alphaIdx = (alphaIdx + 1) % ALPHA_NAMES.size; prefs.edit().putInt("alpha", alphaIdx).apply() }
    fun cycleFade() { fadeMin = FADE_MIN[(FADE_MIN.indexOf(fadeMin) + 1) % FADE_MIN.size]; prefs.edit().putInt("fade", fadeMin).apply() }
    fun toggleSoftware(c: Ch) {
        swIds = if (c.id in swIds) swIds - c.id else swIds + c.id
        prefs.edit().putStringSet("sw", HashSet(swIds)).apply()
        if (c.id == current?.id) startStream(c)
    }
    fun cycleRefreshHours() { refreshHours = next(REFRESH_HOURS, refreshHours); prefs.edit().putInt("rhours", refreshHours).apply() }
    private var epgCfgJob: Job? = null
    /** zmena poctu dnu programu: po chvilce (kdyz uzivatel dolistuje) znovu stahnout program, jinak by se zmena projevila az za hodiny */
    private fun epgCfgChanged() { epgCfgJob?.cancel(); epgCfgJob = scope.launch { delay(4000); say("Obnovuji program podle nového nastavení"); refresh(force = true, epgOnly = true) } }
    fun cyclePastHours() { pastHours = next(PAST_HOURS, pastHours); prefs.edit().putInt("past", pastHours).apply(); epgCfgChanged() }
    fun cycleFutureDays() { futureDays = next(FUTURE_DAYS, futureDays); prefs.edit().putInt("future", futureDays).apply(); epgCfgChanged() }
    fun cycleArchOff() { archOffMin = next(ARCH_OFFS, archOffMin); Archive.offsetSec = archOffMin * 60L; prefs.edit().putInt("archoff", archOffMin).apply() }
    private fun next(l: List<Int>, v: Int) = l[(l.indexOf(v) + 1) % l.size]

    // ---- identifikace prehravace (User-Agent): nektere servery pousti jen prehravace, ktere znaji ----
    fun userAgent() = when (uaMode) { 1 -> Net.VLC_UA; 2 -> uaOwn.ifBlank { Net.DEFAULT_UA }; else -> Net.DEFAULT_UA }
    private fun applyUa() { Net.userAgent = userAgent() }
    fun cycleUa() {
        uaMode = (uaMode + 1) % UA_NAMES.size
        prefs.edit().putInt("uamode", uaMode).apply(); applyUa()
        if (uaMode == 2 && uaOwn.isBlank()) dialog = Dlg.UserAgent
    }
    fun setOwnUa(v: String) {
        uaOwn = v.filter { it.code in 32..126 }.trim(); uaMode = if (uaOwn.isBlank()) 0 else 2
        prefs.edit().putString("uaown", uaOwn).putInt("uamode", uaMode).apply(); applyUa(); dialog = null
    }

    // ---- zaznam udalosti: jen na pokyn uzivatele ----
    var logMsg by mutableStateOf("")
    fun shareLog() {
        try {
            act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Živák: záznam událostí").putExtra(Intent.EXTRA_TEXT, Log.text().takeLast(60_000)), "Sdílet záznam"))
        } catch (_: Exception) { logMsg = "Na tomto zařízení není čím sdílet. Zkus Uložit do Stažených." }
    }
    fun saveLog() {
        scope.launch {
            logMsg = try { "Uloženo: " + withContext(Dispatchers.IO) { writeLog() } } catch (e: Exception) { "Uložit se nepovedlo (${e.javaClass.simpleName})" }
        }
    }
    private fun writeLog(): String {
        val name = "zivak-log-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(java.util.Date()) + ".txt"
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val v = android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name); put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain") }
            val u = act.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw java.io.IOException()
            act.contentResolver.openOutputStream(u)!!.use { it.write(Log.text().toByteArray()) }
            return "Stažené / $name"
        }
        val f = java.io.File(act.getExternalFilesDir(null), name)
        f.writeText(Log.text())
        return f.path
    }

    /** smaze zdroje, hesla, program i nastaveni; system pritom aplikaci ukonci */
    fun wipeAll() { (act.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).clearApplicationUserData() }

    // ---- usinani: stmivani + ztiseni, libovolne tlacitko = +15 min, pak cerna obrazovka ----
    fun setSleep(minutes: Int) {
        player.volume = 1f
        sleepProg = 0f
        val now = System.currentTimeMillis() / 1000
        sleepEnd = if (minutes <= 0) 0L else now + minutes * 60L
        sleepTotal = minutes * 60L
    }

    fun sleepToEndOfShow() {
        val end = current?.now?.stop
        val now = System.currentTimeMillis() / 1000
        if (end != null && end > now) { sleepEnd = end; sleepTotal = end - now; sleepProg = 0f; player.volume = 1f }
        else setSleep(60)
    }

    fun sleepFading() = sleepEnd > 0 && sleepProg > 0f

    fun extendSleep() {
        val now = System.currentTimeMillis() / 1000
        sleepEnd = maxOf(sleepEnd, now) + 15 * 60
        sleepTotal = sleepEnd - now
        sleepProg = 0f
        player.volume = 1f
    }

    private fun tickSleep(now: Long) {
        if (sleepEnd == 0L) return
        val left = sleepEnd - now
        if (left <= 0) { finishSleep(); return }
        val fade = minOf(fadeMin * 60L, sleepTotal.coerceAtLeast(1L))
        if (left <= fade) {
            sleepProg = (1f - left.toFloat() / fade).coerceIn(0f, 1f)
            player.volume = (1f - sleepProg).coerceIn(0f, 1f)
        } else if (sleepProg != 0f) { sleepProg = 0f; player.volume = 1f }
    }

    private fun finishSleep() {
        sleepEnd = 0L
        sleepProg = 1f
        sleepDone = true
        player.stop()
        player.clearMediaItems()
        player.volume = 1f
        streamStopped = true
    }

    fun wake() {
        sleepDone = false
        sleepProg = 0f
        val vn = vodNow
        if (vn != null) startVod(vn, vodPos) else current?.let { startStream(it) }
    }

    fun quit() { act.finish() }

    // ---- "prave hraje" pro televizi / Cast / ovladaci appky: Media3 MediaSession kolem prehravace ----
    private var msession: androidx.media3.session.MediaSession? = null
    private var metaKey = ""

    fun startSession() {
        if (msession != null) return
        try { msession = androidx.media3.session.MediaSession.Builder(act, player).setId("zivak").build() } catch (_: Throwable) {}
    }
    fun stopSession() { try { msession?.release() } catch (_: Throwable) {}; msession = null }

    /** program, ktery ted bezi na kanalu (z EPG); null kdyz EPG neni */
    fun progFor(c: Ch): Prog? {
        val n = System.currentTimeMillis() / 1000
        return c.now?.takeIf { n in it.start until it.stop } ?: c.next?.takeIf { n in it.start until it.stop }
    }

    /** polozka prehravace s metadaty: title = stanice, artist/subtitle = porad, delka neznama (zive vysilani) */
    private fun buildItem(ch: Ch): MediaItem {
        val p = progFor(ch)
        val fmt = java.text.SimpleDateFormat("HH:mm", Locale("cs"))
        val md = androidx.media3.common.MediaMetadata.Builder().setTitle(ch.name).setDisplayTitle(ch.name)
        if (p != null) {
            md.setArtist(p.title).setSubtitle(p.title)
                .setDescription("${fmt.format(java.util.Date(p.start * 1000))} - ${fmt.format(java.util.Date(p.stop * 1000))}")
        }
        metaKey = "${ch.id}|${p?.title}"
        val b = MediaItem.Builder().setUri(ch.url).setMediaId(ch.id).setMediaMetadata(md.build())
        val path = ch.url.substringBefore('?').lowercase()
        if (forceHls || path.endsWith(".m3u8") || path.endsWith(".m3u")) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        else if (path.endsWith(".mpd")) b.setMimeType(MimeTypes.APPLICATION_MPD)
        httpFactory.setUserAgent(ch.ua.ifBlank { userAgent() })
        httpFactory.setDefaultRequestProperties(if (ch.referer.isBlank()) emptyMap() else mapOf("Referer" to ch.referer))
        return b.build()
    }

    /** pri zmene poradu aktualizuje metadata bez restartu prehravani */
    fun updateMediaMeta() {
        if (vodNow != null) return
        val c = playingCh ?: current ?: return
        if (streamStopped || player.mediaItemCount != 1) return
        if (metaKey == "${c.id}|${progFor(c)?.title}") return
        try { player.replaceMediaItem(0, buildItem(c)) } catch (_: Throwable) {}
    }

    fun toggleClock() { clockAlways = !clockAlways; prefs.edit().putBoolean("clock", clockAlways).apply() }

    fun release() { stopSession(); player.release() }
}

/** cas otevreni posledni nabidky - klik na tlacitko hned po otevreni (dozvuk dlouheho OK) se ignoruje */
object DialogClock { @Volatile var since = 0L; @Volatile var ignored = 0 }

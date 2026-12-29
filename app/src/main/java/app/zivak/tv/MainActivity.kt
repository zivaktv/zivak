package app.zivak.tv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private lateinit var model: Model
    private val pick = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u -> if (u != null) model.importUri(u) }

    /** vyber souboru v systemu; nektere televize na to nemaji aplikaci */
    fun pickFile(): Boolean = try { pick.launch(arrayOf("*/*")); true } catch (_: Exception) { false }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = Model(this)
        // na telefonu schovat systemove listy; na televizi zadne nejsou
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        // obraz i do vyrezu pro kameru, jinak zustane na kraji cerny pruh
        if (android.os.Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        hideBars()
        onBackPressedDispatcher.addCallback(this) {
            when {
                model.sleepDone -> model.wake()
                // ve formulari zdroje se vraci o krok, aby se neztratilo rozepsane
                model.dialog is Dlg.SourceField || model.dialog == Dlg.SourceTargets || model.dialog == Dlg.SourceDelete -> model.dialog = Dlg.SourceEdit
                (model.dialog == Dlg.SourceEdit || model.dialog == Dlg.SourceKind) && model.sources.isNotEmpty() -> model.dialog = Dlg.Sources
                model.dialog != null -> model.dialog = null
                model.mode == Mode.VOD -> model.vodBack()
                model.mode != Mode.PLAY -> model.closeList()
                model.showDetail -> model.showDetail = false
                else -> model.dialog = Dlg.Exit
            }
        }
        setContent {
            // na malych displejich (telefon) zmensit cele UI, na televizi zustava beze zmeny
            val cfg = androidx.compose.ui.platform.LocalConfiguration.current
            val dens = androidx.compose.ui.platform.LocalDensity.current
            val short = minOf(cfg.screenWidthDp, cfg.screenHeightDp)
            val sc = (short / 480f).coerceIn(0.75f, 1f)
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(dens.density * sc, dens.fontScale)
            ) { Root(model) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.handleIntent(intent)
    }

    // Usinani: po cerne obrazovce libovolne tlacitko probudi, behem stmivani prodlouzi o 15 min.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (model.dialog != Dlg.Keys) model.logKey(event)
        if (System.currentTimeMillis() < model.ignoreKeysUntil && event.keyCode != KeyEvent.KEYCODE_BACK) return true
        if (model.swallowOk) {
            val k = event.keyCode
            if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (event.action == KeyEvent.ACTION_UP || System.currentTimeMillis() - model.swallowAt > 6000) model.swallowOk = false
                return true
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (model.sleepDone) { model.wake(); return true }
            if (model.sleepFading()) { model.extendSleep(); return true }
        } else if (model.sleepDone) return true
        // mrizka programu: prepinani dne (zluta/modra, kanal +/-) funguje vzdy, i kdyz kurzor zrovna nema fokus
        if (model.mode == Mode.GUIDE && model.dialog == null) {
            val k = event.keyCode
            val back = k == KeyEvent.KEYCODE_PROG_YELLOW || k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_MEDIA_PREVIOUS
            val fwd = k == KeyEvent.KEYCODE_PROG_BLUE || k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_MEDIA_NEXT
            if (back || fwd) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) model.guideShift(if (fwd) +1 else -1)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // ---- ovladani za prehravani (seznam, mrizka a dialogy resi Compose samo) ----
    // Dalkovy ovladac posila obycejne klavesy: sipky, OK, zpet, cislice, kanal +/-, info, guide, menu, media.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (model.mode == Mode.VOD && model.vodNow != null && model.dialog == null) {
            val big = event.repeatCount > 4
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> { model.vodSeek(if (big) -30_000 else -10_000); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { model.vodSeek(if (big) 30_000 else 10_000); return true }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { model.vodSeek(-60_000); return true }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { model.vodSeek(60_000); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (event.repeatCount == 0) model.okDown { model.dialog = Dlg.Quick }; event.startTracking(); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (event.repeatCount == 0) model.vodTogglePause(); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { model.player.play(); model.paused = false; model.showVodOverlay(); return true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { model.player.pause(); model.paused = true; model.showVodOverlay(); return true }
                KeyEvent.KEYCODE_MEDIA_STOP -> { model.vodBack(); return true }
                KeyEvent.KEYCODE_INFO -> { if (model.vodOverlay) model.dialog = Dlg.FileInfo else model.showVodOverlay(); return true }
                KeyEvent.KEYCODE_PROG_GREEN -> { model.dialog = Dlg.FileInfo; return true }
                KeyEvent.KEYCODE_PROG_RED -> { model.cycleZoom(); return true }
                KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_PROG_YELLOW -> { model.dialog = Dlg.Audio; return true }
                KeyEvent.KEYCODE_CAPTIONS, KeyEvent.KEYCODE_PROG_BLUE -> { model.dialog = Dlg.Subs; return true }
                KeyEvent.KEYCODE_MENU -> { model.dialog = Dlg.Quick; return true }
            }
        }
        if (model.mode == Mode.PLAY && model.dialog == null) {
            if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) { model.digit(keyCode - KeyEvent.KEYCODE_0); return true }
            if (keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) { model.digit(keyCode - KeyEvent.KEYCODE_NUMPAD_0); return true }
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { model.zap(+1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { model.zap(-1); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (event.repeatCount == 0) model.okDown { model.dialog = Dlg.Quick }; event.startTracking(); return true }
                KeyEvent.KEYCODE_INFO -> { model.loadDetail(); return true }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SETTINGS -> { model.dialog = Dlg.Quick; return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { model.current?.let { model.openEpg(it) }; return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { model.openList(); return true }
                KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_PROG_RED -> { model.openGuide(); return true }
                KeyEvent.KEYCODE_PROG_GREEN -> { model.openList(); return true }
                KeyEvent.KEYCODE_LAST_CHANNEL -> { model.lastChannel(); return true }
                KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_PROG_YELLOW -> { model.dialog = Dlg.Audio; return true }
                KeyEvent.KEYCODE_CAPTIONS, KeyEvent.KEYCODE_PROG_BLUE -> { model.dialog = Dlg.Subs; return true }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { model.togglePause(); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { model.player.play(); model.paused = false; return true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { model.player.pause(); model.paused = true; return true }
                KeyEvent.KEYCODE_MEDIA_STOP -> { model.openList(); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { model.seekBack(); return true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { model.toLive(); return true }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (model.mode == Mode.PLAY && model.dialog == null &&
            (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)) {
            model.swallowOkUntilUp()
            model.dialog = Dlg.Quick
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (model.mode == Mode.VOD && model.vodNow != null && model.dialog == null &&
            (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)) {
            if (model.okUp() == 1) model.vodTogglePause()
            return true
        }
        if (model.mode == Mode.PLAY && model.dialog == null &&
            (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)) {
            val r = model.okUp()
            if (r != 2 && event.isTracking && !event.isCanceled) { if (!model.commitDigits()) model.openList() }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    /** systemove listy se po dialogu, klavesnici nebo navratu do aplikace samy vraceji, proto se schovavaji pokazde znovu */
    private fun hideBars() {
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    override fun onResume() { super.onResume(); hideBars() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }
    override fun onStop() { super.onStop(); model.toBackground() }
    override fun onStart() { super.onStart(); if (::model.isInitialized) { model.toForeground() } }
    override fun onDestroy() { model.release(); super.onDestroy() }
}

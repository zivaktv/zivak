package app.zivak.tv

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Hlida cerne pruhy, ktere ma kanal primo ve vysilani (serial 4:3 v obrazu 16:9, sirokouhly film).
 * Kazde 2 s si vezme maly snimek obrazu a spocita, kolik je nahore/dole a vlevo/vpravo cerne.
 * Bere se vzdy mensi z obou stran, takze titulky v pruhu ani logo nic neuriznou.
 */
suspend fun watchBars(m: Model, pv: Array<PlayerView?>) {
    if (Build.VERSION.SDK_INT < 24) return
    val bmp = Bitmap.createBitmap(96, 54, Bitmap.Config.ARGB_8888)
    val h = Handler(Looper.getMainLooper())
    try {
        while (true) {
            delay(2000)
            val sv = pv[0]?.videoSurfaceView as? SurfaceView ?: continue
            if (!m.player.isPlaying || sv.width == 0 || !sv.holder.surface.isValid) continue
            val ok = try {
                suspendCancellableCoroutine { c -> PixelCopy.request(sv, bmp, { r -> if (c.isActive) c.resume(r == PixelCopy.SUCCESS) }, h) }
            } catch (_: Throwable) { false }
            if (!ok) continue
            val r = measureBars(bmp)
            m.barSample(r?.first, r?.second)
        }
    } finally { bmp.recycle() }
}

/** (svisly pruh, vodorovny pruh) jako podil vysky / sirky; null kdyz je obraz moc tmavy na rozhodnuti */
fun measureBars(b: Bitmap): Pair<Float, Float>? {
    val w = b.width; val hh = b.height
    val px = IntArray(w * hh); b.getPixels(px, 0, w, 0, 0, w, hh)
    fun lum(p: Int) = (((p shr 16) and 255) * 3 + ((p shr 8) and 255) * 6 + (p and 255)) / 10
    fun darkRow(y: Int): Boolean { var n = 0; for (x in 0 until w) if (lum(px[y * w + x]) > 28) n++; return n <= w / 24 }
    fun darkCol(x: Int, y0: Int, y1: Int): Boolean { var n = 0; for (y in y0..y1) if (lum(px[y * w + x]) > 28) n++; return n <= (y1 - y0 + 1) / 24 }
    var top = 0; while (top < hh / 3 && darkRow(top)) top++
    var bot = 0; while (bot < hh / 3 && darkRow(hh - 1 - bot)) bot++
    if (top >= hh / 3 && bot >= hh / 3) return null          // skoro cely obraz je tmavy
    val v = minOf(top, bot)
    var left = 0; while (left < w / 3 && darkCol(left, v, hh - 1 - v)) left++
    var right = 0; while (right < w / 3 && darkCol(w - 1 - right, v, hh - 1 - v)) right++
    if (left >= w / 3 && right >= w / 3) return null
    val hz = minOf(left, right)
    // pruh o sirce jednoho dvou bodu je jen sum na okraji
    return (if (v >= 2) (v + 0.5f) / hh else 0f) to (if (hz >= 2) (hz + 0.5f) / w else 0f)
}

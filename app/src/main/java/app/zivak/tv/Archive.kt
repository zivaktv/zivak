package app.zivak.tv

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Archiv (zpetne prehravani) tam, kde ho zdroj nabizi: Xtream (timeshift) a M3U s atributy catchup.
 * Zapis u kanalu: typ, pocet dni, dalsi udaje oddelene znakem \u001F. Nic se nikam jinam nevola.
 */
object Archive {
    /** posun casu pro server archivu v sekundach (nastaveni uzivatele, kdyz server cas cte jinak nez program) */
    @Volatile var offsetSec = 0L

    private const val SEP = '\u001F'

    fun xc(days: Int, id: String, tz: String) = listOf("xc", days, id, tz).joinToString(SEP.toString())

    fun m3u(type: String, days: Int, source: String) = listOf("m3", days, type.lowercase(), source).joinToString(SEP.toString())

    fun days(arch: String): Int = arch.split(SEP).getOrNull(1)?.toIntOrNull() ?: 0

    /** da se pro tenhle porad pustit archiv? (porad uz zacal a je v dosahu archivu) */
    fun can(arch: String, p: Prog, nowSec: Long): Boolean {
        if (arch.isEmpty()) return false
        val d = days(arch).takeIf { it > 0 } ?: 7
        return p.start < nowSec - 30 && p.start > nowSec - d * 86400L
    }

    /** adresa archivu; null = tenhle typ neumime */
    fun url(ch: Ch, p: Prog, nowSec: Long): String? {
        val f = ch.arch.split(SEP)
        val dur = (p.stop - p.start).coerceAtLeast(60)
        // porad, ktery jeste bezi, se ptame jen do ted (+ male okno), aby server nemusel vracet budoucnost
        val real = if (p.stop > nowSec) (nowSec - p.start + 60).coerceAtLeast(60) else dur
        if (f[0] == "xc") return xcUrl(ch.url, f.getOrNull(2).orEmpty(), p.start, real, f.getOrNull(3).orEmpty())
        if (f[0] != "m3") return null
        val type = f.getOrNull(2).orEmpty(); val src = f.getOrNull(3).orEmpty()
        val u = ch.url
        return when (type) {
            "append" -> u + fill(src, p.start, p.stop, real, nowSec)
            "shift" -> u + (if (u.contains('?')) "&" else "?") + "utc=${p.start}&lutc=$nowSec"
            "flussonic", "flussonic-hls", "flussonic-ts", "fs" -> {
                val base = u.substringBeforeLast('/'); val ts = u.substringBefore('?').lowercase().let { it.endsWith(".ts") || it.contains("mpegts") }
                "$base/archive-${p.start}-$real.${if (ts) "ts" else "m3u8"}"
            }
            "xc" -> xcUrl(u, Regex("([^/]+)\\.[A-Za-z0-9]+$").find(u.substringBefore('?'))?.groupValues?.get(1).orEmpty(), p.start, real, "")
            else -> if (src.isNotBlank()) fill(src, p.start, p.stop, real, nowSec).let { if (it.startsWith("http://") || it.startsWith("https://")) it else u + it }
                    else u + (if (u.contains('?')) "&" else "?") + "utc=${p.start}&lutc=$nowSec"
        }
    }

    /** vsechny zname tvary adresy archivu Xtream, zkousi se postupne, kdyz server prvni odmitne */
    fun xcVariants(live: String, id: String, start: Long, durSec: Long, tz: String): List<String> {
        val i = live.indexOf("/live/"); if (i < 0 || id.isEmpty()) return emptyList()
        val base = live.substring(0, i); val rest = live.substring(i + 6).substringBefore('?').split('/')
        if (rest.size < 3) return emptyList()
        val ext = rest.last().substringAfterLast('.', "ts")
        val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US)
        fmt.timeZone = try { if (tz.isNotBlank()) TimeZone.getTimeZone(tz) else TimeZone.getDefault() } catch (_: Exception) { TimeZone.getDefault() }
        val min = ((durSec + 59) / 60).coerceAtLeast(1)
        val st = fmt.format(Date(start * 1000))
        val other = if (ext == "ts") "m3u8" else "ts"
        return listOf(
            "$base/timeshift/${rest[0]}/${rest[1]}/$min/$st/$id.$ext",
            "$base/streaming/timeshift.php?username=${rest[0]}&password=${rest[1]}&stream=$id&start=$st&duration=$min",
            "$base/timeshift/${rest[0]}/${rest[1]}/$min/$st/$id.$other",
            "$base/streaming/timeshift.php?username=${rest[0]}&password=${rest[1]}&stream=$id&start=${st.replace(':', ' ')}&duration=$min")
    }

    /** adresa pro vypis do zaznamu bez hesla a serveru */
    fun mask(u: String) = u.replace(Regex("^https?://[^/]+"), "server").replace(Regex("(/timeshift/)[^/]+/[^/]+/"), "$1***/***/").replace(Regex("(username|password)=[^&]*"), "$1=***")

    fun variants(ch: Ch, p0: Prog, nowSec: Long): List<String> {
        val p = if (offsetSec == 0L) p0 else p0.copy(start = p0.start + offsetSec, stop = p0.stop + offsetSec)
        val f = ch.arch.split(SEP)
        if (f[0] != "xc") return url(ch, p, nowSec)?.let { listOf(it) } ?: emptyList()
        val dur = (p.stop - p.start).coerceAtLeast(60)
        val real = if (p.stop > nowSec) (nowSec - p.start + 60).coerceAtLeast(60) else dur
        return xcVariants(ch.url, f.getOrNull(2).orEmpty(), p.start, real, f.getOrNull(3).orEmpty())
    }

    private fun xcUrl(live: String, id: String, start: Long, durSec: Long, tz: String): String? {
        val i = live.indexOf("/live/"); if (i < 0 || id.isEmpty()) return null
        val base = live.substring(0, i); val rest = live.substring(i + 6).substringBefore('?').split('/')
        if (rest.size < 3) return null
        val ext = rest.last().substringAfterLast('.', "ts")
        val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US)
        fmt.timeZone = try { if (tz.isNotBlank()) TimeZone.getTimeZone(tz) else TimeZone.getDefault() } catch (_: Exception) { TimeZone.getDefault() }
        val min = ((durSec + 59) / 60).coerceAtLeast(1)
        return "$base/timeshift/${rest[0]}/${rest[1]}/$min/${fmt.format(Date(start * 1000))}/$id.$ext"
    }

    private val FMT = Regex("\\$\\{\\((b|e)\\)([^}:]+)(?::utc)?\\}")

    /** dosadi do sablony znacky ze zapisu catchup-source (bezne znacky z playlistu) */
    private fun fill(t: String, start: Long, end: Long, durSec: Long, now: Long): String {
        var s = FMT.replace(t) { m ->
            val sec = if (m.groupValues[1] == "b") start else end
            SimpleDateFormat(m.groupValues[2], Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(sec * 1000))
        }
        fun utc(sec: Long, p: String) = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(sec * 1000))
        val map = mapOf(
            "start" to "$start", "utc" to "$start", "end" to "$end", "utcend" to "$end", "lutc" to "$now", "timestamp" to "$now",
            "now" to "$now", "duration" to "$durSec", "offset" to "${now - start}",
            "Y" to utc(start, "yyyy"), "m" to utc(start, "MM"), "d" to utc(start, "dd"), "H" to utc(start, "HH"), "M" to utc(start, "mm"), "S" to utc(start, "ss"),
        )
        for ((k, v) in map) s = s.replace("\${$k}", v).replace("{$k}", v)
        return s
    }
}

package app.zivak.tv

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.Calendar
import java.util.TimeZone

/**
 * Cteni programu XMLTV proudem: do pameti se nikdy nenacte cely soubor (byva to i stovky MB).
 * Porady kanalu, ktere uzivatel nema, se rovnou preskakuji.
 */
object Xmltv {
    interface Sink {
        fun channel(id: String, name: String)
        /** chceme porady tohoto kanalu? */
        fun wanted(id: String): Boolean
        fun programme(id: String, p: Prog)
    }

    fun parse(input: InputStream, lo: Long, hi: Long, sink: Sink) {
        val x = Xml.newPullParser()
        try { x.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) } catch (_: Exception) {}
        x.setInput(input, null)
        val open = HashMap<String, Prog>()        // porady bez konce: konec = zacatek dalsiho poradu
        var root = false
        while (true) {
            val ev = x.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev != XmlPullParser.START_TAG) continue
            if (!root) {
                if (x.name != "tv") throw UserError("Tohle není program ve formátu XMLTV. Zkontroluj adresu")
                root = true
                continue
            }
            when (x.name) {
                "channel" -> {
                    val id = x.getAttributeValue(null, "id").orEmpty().trim()
                    var name = ""
                    children(x) { if (it == "display-name" && name.isEmpty()) name = text(x) else skip(x) }
                    if (id.isNotEmpty()) sink.channel(id, name.ifEmpty { id })
                }
                "programme" -> {
                    val id = x.getAttributeValue(null, "channel").orEmpty().trim()
                    val a = time(x.getAttributeValue(null, "start"))
                    val b = time(x.getAttributeValue(null, "stop"))
                    if (id.isEmpty() || a == 0L || a > hi || (b in 1 until lo) || !sink.wanted(id)) { skip(x); continue }
                    var title = ""; var desc = ""; var cs = false
                    children(x) {
                        when (it) {
                            "title" -> {
                                val isCs = x.getAttributeValue(null, "lang").orEmpty().startsWith("cs", true)
                                val t = text(x)
                                if (title.isEmpty() || (isCs && !cs)) { title = t; cs = isCs }
                            }
                            "desc" -> { val t = text(x); if (desc.isEmpty()) desc = t }
                            else -> skip(x)
                        }
                    }
                    open.remove(id)?.let { o -> if (a > o.start && a >= lo) sink.programme(id, o.copy(stop = minOf(a, o.start + 6 * 3600))) }
                    val p = Prog(title.ifEmpty { "Bez názvu" }.take(200), a, b, desc.take(600))
                    if (b > a) sink.programme(id, p) else open[id] = p
                }
                else -> skip(x)
            }
        }
        for ((id, p) in open) if (p.start + 3600 >= lo) sink.programme(id, p.copy(stop = p.start + 3600))
    }

    private inline fun children(x: XmlPullParser, f: (String) -> Unit) {
        while (true) when (x.next()) {
            XmlPullParser.START_TAG -> f(x.name)
            XmlPullParser.END_TAG, XmlPullParser.END_DOCUMENT -> return
        }
    }

    private fun text(x: XmlPullParser): String {
        val sb = StringBuilder(); var d = 1
        while (d > 0) when (x.next()) {
            XmlPullParser.TEXT -> sb.append(x.text)
            XmlPullParser.START_TAG -> d++
            XmlPullParser.END_TAG -> d--
            XmlPullParser.END_DOCUMENT -> return sb.toString().trim()
        }
        return sb.toString().trim()
    }

    private fun skip(x: XmlPullParser) {
        var d = 1
        while (d > 0) when (x.next()) {
            XmlPullParser.START_TAG -> d++
            XmlPullParser.END_TAG -> d--
            XmlPullParser.END_DOCUMENT -> return
        }
    }

    private val cal = object : ThreadLocal<Calendar>() { override fun initialValue(): Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")) }

    /** "20261218203000 +0100" -> sekundy; bez posunu se bere UTC, jak rika format XMLTV. 0 = neplatny cas. */
    fun time(s: String?): Long {
        val t = s?.trim() ?: return 0
        var n = 0
        while (n < t.length && t[n] in '0'..'9') n++
        if (n < 8) return 0
        fun d(a: Int, b: Int) = if (b <= n) t.substring(a, b).toInt() else 0
        val c = cal.get()!!
        c.clear()
        c.set(d(0, 4), d(4, 6) - 1, d(6, 8), d(8, 10), d(10, 12), d(12, 14))
        val z = t.substring(n).trim().replace(":", "")
        var off = 0
        if (z.length >= 5 && (z[0] == '+' || z[0] == '-')) {
            val h = z.substring(1, 3).toIntOrNull() ?: 0; val m = z.substring(3, 5).toIntOrNull() ?: 0
            off = (h * 3600 + m * 60) * if (z[0] == '-') -1 else 1
        }
        return c.timeInMillis / 1000 - off
    }
}

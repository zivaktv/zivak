package app.zivak.tv

import java.io.InputStream

/** Cteni playlistu M3U radek po radku (i velke playlisty se vejdou do pameti). */
object M3u {
    data class Result(val channels: List<RawCh>, val epgUrl: String, val skipped: Int)

    private val ATTR = Regex("([A-Za-z0-9_-]+)\\s*=\\s*\"([^\"]*)\"")
    private val VOD = Regex("(/movie/|/series/)|\\.(mkv|mp4|avi|mov|wmv)$", RegexOption.IGNORE_CASE)

    fun parse(input: InputStream): Result {
        val out = ArrayList<RawCh>()
        var epg = ""
        var skipped = 0
        var cur: RawCh? = null
        var grp = ""
        var first = true
        var gType = ""; var gDays = 0; var gSrc = ""
        input.bufferedReader(Charsets.UTF_8).forEachLine { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) return@forEachLine
            if (first) {
                first = false
                val low = line.lowercase()
                if (low.startsWith("<!doctype") || low.startsWith("<html") || low.startsWith("<?xml") || low.startsWith("{"))
                    throw UserError("Tohle není playlist M3U. Zkontroluj adresu")
            }
            when {
                line.startsWith("#EXTM3U", true) -> {
                    val a = attrs(line)
                    epg = a["x-tvg-url"] ?: a["url-tvg"] ?: a["tvg-url"] ?: ""
                    gType = a["catchup"] ?: a["catchup-type"] ?: ""; gDays = a["catchup-days"]?.toIntOrNull() ?: 0; gSrc = a["catchup-source"] ?: ""
                }
                line.startsWith("#EXTINF", true) -> { cur = info(line); grp = "" }
                line.startsWith("#EXTGRP:", true) -> grp = line.substringAfter(':').trim()
                line.startsWith("#EXTVLCOPT:", true) -> {
                    val k = line.substringAfter(':').substringBefore('=').trim().lowercase()
                    val v = line.substringAfter('=', "").trim()
                    if (k == "http-user-agent") cur = cur?.copy(ua = v)
                    if (k == "http-referrer" || k == "http-referer") cur = cur?.copy(referer = v)
                }
                line.startsWith("#") -> {}
                else -> {
                    val c = cur ?: RawCh(line.substringBefore('?').substringAfterLast('/').ifEmpty { "Kanál" }, "", "", "", "")
                    cur = null
                    // adresa muze mit za svislitkem hlavicky: http://...|User-Agent=...&Referer=...
                    val url = line.substringBefore('|')
                    var ua = c.ua; var ref = c.referer
                    if (line.contains('|')) for (p in line.substringAfter('|').split('&')) {
                        val v = try { java.net.URLDecoder.decode(p.substringAfter('=', ""), "UTF-8") } catch (_: Exception) { "" }
                        when (p.substringBefore('=').trim().lowercase()) { "user-agent" -> ua = v; "referer" -> ref = v }
                    }
                    when {
                        !url.contains("://") -> {}                                   // neni to adresa
                        VOD.containsMatchIn(url.substringBefore('?')) -> skipped++     // filmy a serialy: jen ziva TV
                        else -> out += c.copy(url = url, ua = ua, referer = ref,
                            arch = if (c.arch.isNotEmpty()) c.arch else if (gType.isNotEmpty()) Archive.m3u(gType, gDays, gSrc) else "",
                            group = c.group.ifEmpty { grp }.ifEmpty { "Ostatní" })
                    }
                }
            }
        }
        if (out.isEmpty()) throw UserError(if (skipped > 0) "V playlistu nejsou žádné živé kanály, jen filmy a seriály" else "V playlistu není žádný kanál")
        return Result(withKeys(out), epg, skipped)
    }

    fun attrs(line: String): Map<String, String> =
        ATTR.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }

    private fun info(line: String): RawCh {
        val a = attrs(line)
        // nazev je za prvni carkou, ktera neni uvnitr uvozovek (v nazvu samotnem carka byt muze)
        var quoted = false; var at = -1
        for (i in line.indices) {
            if (line[i] == '"') quoted = !quoted
            else if (line[i] == ',' && !quoted) { at = i; break }
        }
        val name = (if (at >= 0) line.substring(at + 1).trim() else "").ifEmpty { a["tvg-name"].orEmpty() }.ifEmpty { a["tvg-id"].orEmpty() }.ifEmpty { "Kanál" }
        val shift = a["tvg-shift"]?.replace(',', '.')?.toFloatOrNull() ?: 0f
        val ct = a["catchup"] ?: a["catchup-type"] ?: ""
        val days = a["catchup-days"]?.toIntOrNull() ?: a["tvg-rec"]?.toIntOrNull() ?: a["timeshift"]?.toIntOrNull() ?: 0
        val arch = if (ct.isNotEmpty() && ct != "0" && !ct.equals("none", true)) Archive.m3u(ct, days, a["catchup-source"].orEmpty()) else ""
        return RawCh(name, a["tvg-logo"].orEmpty(), a["group-title"].orEmpty(), a["tvg-id"].orEmpty(), "", arch = arch,
            shiftMin = (shift * 60).toInt().coerceIn(-24 * 60, 24 * 60))
    }

    /** Stale oznaceni kanalu z tvg-id a nazvu: oblibene a upravy preziji obnovu i zmenu adresy streamu. */
    fun withKeys(l: List<RawCh>): List<RawCh> {
        val seen = HashMap<String, Int>()
        return l.map { c ->
            val k = Names.plain(c.tvgId) + "." + Names.plain(c.name)
            val n = (seen[k] ?: 0) + 1
            seen[k] = n
            c.copy(key = if (n == 1) k else "$k-$n")
        }
    }
}

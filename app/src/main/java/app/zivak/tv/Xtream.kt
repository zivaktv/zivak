package app.zivak.tv

import android.util.JsonReader
import android.util.JsonToken
import java.io.InputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Prihlaseni Xtream Codes. Filmy a serialy se cti jen kdyz je uzivatel u zdroje zapne, a jen ze serveru, ktery si zadal sam. */
object Xtream {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun auth(s: Source) = "username=${enc(s.user)}&password=${enc(s.pass)}"
    fun epgUrl(s: Source) = "${s.url}/xmltv.php?${auth(s)}"
    private fun api(s: Source, action: String) = "${s.url}/player_api.php?${auth(s)}" + if (action.isEmpty()) "" else "&action=$action"
    private fun stream(s: Source, id: String) = "${s.url}/live/${enc(s.user)}/${enc(s.pass)}/$id.${if (s.ts) "ts" else "m3u8"}"

    /** Server z toho, co uzivatel napsal; umi i celou adresu get.php?username=...&password=... */
    fun clean(s: Source): Source {
        val u = Net.fixUrl(s.url)
        fun q(k: String) = Regex("[?&]$k=([^&]*)").find(u)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }
        val base = u.substringBefore('?').removeSuffix("/get.php").removeSuffix("/player_api.php").removeSuffix("/xmltv.php").trimEnd('/')
        return s.copy(url = base, user = s.user.trim().ifEmpty { q("username").orEmpty() }, pass = s.pass.trim().ifEmpty { q("password").orEmpty() })
    }

    data class Result(val channels: List<RawCh>, val info: String)

    fun load(s: Source): Result {
        val lg = Net.open(api(s, "")) { loginFull(it) }; val info = lg.first
        val cats = try { Net.open(api(s, "get_live_categories")) { categories(it) } } catch (e: UserError) { throw e } catch (_: Exception) { emptyMap() }
        val l = Net.open(api(s, "get_live_streams")) { streams(it, cats, lg.second) { id -> stream(s, id) } }
        if (l.isEmpty()) throw UserError("Přihlášení je v pořádku, ale server nenabízí žádné živé kanály")
        return Result(l, info)
    }

    private fun <T> json(i: InputStream, block: (JsonReader) -> T): T {
        val r = JsonReader(i.reader(Charsets.UTF_8)); r.isLenient = true
        return try { block(r) }
        catch (e: UserError) { throw e }
        catch (e: android.util.MalformedJsonException) { throw UserError("Server neodpovídá jako Xtream Codes. Zkontroluj adresu a port") }
        catch (e: IllegalStateException) { throw UserError("Server neodpovídá jako Xtream Codes. Zkontroluj adresu a port") }
    }

    /** Hodnota jako text: servery posilaji cisla jednou jako cislo, jindy jako text nebo null. */
    private fun JsonReader.str(): String = when (peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        JsonToken.BOOLEAN -> nextBoolean().toString()
        JsonToken.NULL -> { nextNull(); "" }
        else -> { skipValue(); "" }
    }

    private inline fun JsonReader.obj(f: (String) -> Unit) { beginObject(); while (hasNext()) f(nextName()); endObject() }

    fun login(i: InputStream): String = loginFull(i).first

    /** text o uctu + casove pasmo serveru (kvuli archivu) */
    fun loginFull(i: InputStream): Pair<String, String> = json(i) { r ->
        var tz = ""; var timeNow = ""; var tsNow = ""
        var auth = ""; var status = ""; var exp = ""; var max = ""; var seen = false
        r.obj { k ->
            if (k == "server_info" && r.peek() == JsonToken.BEGIN_OBJECT) {
                r.obj { f -> when (f) { "timezone" -> tz = r.str(); "time_now" -> timeNow = r.str(); "timestamp_now" -> tsNow = r.str(); else -> r.skipValue() } }
            } else if (k == "user_info" && r.peek() == JsonToken.BEGIN_OBJECT) {
                seen = true
                r.obj { f -> when (f) { "auth" -> auth = r.str(); "status" -> status = r.str(); "exp_date" -> exp = r.str(); "max_connections" -> max = r.str(); else -> r.skipValue() } }
            } else r.skipValue()
        }
        if (!seen || auth == "0" || auth == "false") throw UserError("Přihlášení se nepovedlo. Zkontroluj uživatele a heslo")
        if (status.isNotEmpty() && !status.equals("Active", true) && !status.equals("Trial", true))
            throw UserError(when (status.lowercase()) { "expired" -> "Platnost účtu vypršela"; "banned" -> "Účet je zablokovaný"; "disabled" -> "Účet je vypnutý"; else -> "Účet není aktivní ($status)" })
        val parts = mutableListOf<String>()
        exp.toLongOrNull()?.takeIf { it > 0 }?.let { parts += "platí do " + SimpleDateFormat("d. M. yyyy", Locale("cs")).format(Date(it * 1000)) }
        max.toIntOrNull()?.takeIf { it > 0 }?.let { parts += "obrazovek najednou: $it" }
        // skutecne hodiny serveru: rozdil mezi jeho mistnim casem (time_now) a unixovym casem (timestamp_now); presnejsi nez nazev pasma, ktery byva spatne
        val real = try {
            val ts = tsNow.toLong()
            val local = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(timeNow)!!.time / 1000
            val off = Math.round((local - ts) / 900.0) * 900L
            if (kotlin.math.abs(off) <= 14 * 3600L) "GMT" + (if (off < 0) "-" else "+") + "%02d:%02d".format(kotlin.math.abs(off) / 3600, kotlin.math.abs(off) % 3600 / 60) else ""
        } catch (_: Exception) { "" }
        Log.i("ZDROJ", "server: pásmo „$tz“, hodiny serveru ${real.ifEmpty { "neznámé" }}")
        parts.joinToString(", ") to real.ifEmpty { tz }
    }

    fun categories(i: InputStream): Map<String, String> = json(i) { r ->
        val m = LinkedHashMap<String, String>()
        if (r.peek() != JsonToken.BEGIN_ARRAY) return@json m
        r.beginArray()
        while (r.hasNext()) {
            var id = ""; var n = ""
            r.obj { k -> when (k) { "category_id" -> id = r.str(); "category_name" -> n = r.str(); else -> r.skipValue() } }
            m[id] = n
        }
        r.endArray(); m
    }

    fun streams(i: InputStream, cats: Map<String, String>, tz: String = "", url: (String) -> String): List<RawCh> = json(i) { r ->
        val out = ArrayList<RawCh>()
        if (r.peek() != JsonToken.BEGIN_ARRAY) return@json out
        r.beginArray()
        while (r.hasNext()) {
            var id = ""; var n = ""; var logo = ""; var epg = ""; var cat = ""; var ta = ""; var td = ""
            r.obj { k -> when (k) {
                "stream_id" -> id = r.str(); "name" -> n = r.str(); "stream_icon" -> logo = r.str()
                "epg_channel_id" -> epg = r.str(); "category_id" -> cat = r.str()
                "tv_archive" -> ta = r.str(); "tv_archive_duration" -> td = r.str(); else -> r.skipValue()
            } }
            if (id.isNotEmpty()) out += RawCh(n.trim().ifEmpty { "Kanál $id" }, logo, cats[cat].orEmpty().ifEmpty { "Ostatní" }, epg, url(id), key = "x$id",
                arch = if (ta == "1") Archive.xc(td.toIntOrNull()?.takeIf { it > 0 } ?: 7, id, tz) else "")
        }
        r.endArray()
        out.distinctBy { it.key }
    }

    // ---------- filmy a serialy (jen kdyz je uzivatel u zdroje zapne; nic se nebere z jinych databazi) ----------
    data class VodCat(val id: String, val name: String)
    data class VodItem(val src: Long, val series: Boolean, val id: String, val name: String, val poster: String, val ext: String, val cat: String, val rating: String = "")
    /** Popis ze serveru. Nic z jinych databazi; co server neposle, zustane prazdne. */
    data class VodInfo(val plot: String = "", val cast: String = "", val director: String = "", val genre: String = "", val year: String = "",
                       val rating: String = "", val duration: String = "", val country: String = "", val cover: String = "", val tech: String = "") {
        fun isEmpty() = plot.isBlank() && cast.isBlank() && director.isBlank() && genre.isBlank() && year.isBlank() && rating.isBlank() && duration.isBlank()
    }
    data class SeriesData(val eps: List<VodEp>, val info: VodInfo)
    data class VodEp(val id: String, val title: String, val season: Int, val num: Int, val ext: String)

    private fun urlOf(s: Source, v: String) = v.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "" }
    fun movieUrl(s: Source, id: String, ext: String) = "${s.url}/movie/${enc(s.user)}/${enc(s.pass)}/$id.${ext.ifBlank { "mp4" }}"
    fun episodeUrl(s: Source, id: String, ext: String) = "${s.url}/series/${enc(s.user)}/${enc(s.pass)}/$id.${ext.ifBlank { "mp4" }}"

    fun vodCategories(s: Source, series: Boolean): List<VodCat> {
        val m = Net.open(api(s, if (series) "get_series_categories" else "get_vod_categories")) { categories(it) }
        return m.map { VodCat(it.key, it.value.ifBlank { "Ostatní" }) }.distinctBy { it.id }
    }

    /** cat prazdne = vse (pro hledani); jinak jedna kategorie */
    fun vodItems(s: Source, series: Boolean, cat: String, want: ((String) -> Boolean)? = null, max: Int = Int.MAX_VALUE): List<VodItem> {
        val act = (if (series) "get_series" else "get_vod_streams") + if (cat.isEmpty()) "" else "&category_id=${enc(cat)}"
        return Net.open(api(s, act)) { i -> json(i) { r ->
            val out = ArrayList<VodItem>(); val seen = HashSet<String>()
            if (r.peek() != JsonToken.BEGIN_ARRAY) return@json out
            r.beginArray()
            while (r.hasNext()) {
                if (out.size >= max) break
                var id = ""; var n = ""; var pic = ""; var ext = ""; var c = ""; var rate = ""
                r.obj { k -> when (k) {
                    "stream_id", "series_id" -> id = r.str(); "name" -> n = r.str()
                    "stream_icon", "cover" -> pic = r.str(); "container_extension" -> ext = r.str()
                    "category_id" -> c = r.str(); "rating" -> rate = r.str(); else -> r.skipValue()
                } }
                if (id.isNotEmpty() && (want == null || want(n)) && seen.add(id)) out += VodItem(s.id, series, id, n.trim().ifEmpty { "Bez názvu" }, urlOf(s, pic), ext.trim(), c, rate.trim())
            }
            if (out.size < max) r.endArray(); out
        } }
    }

    /** objekt "info": hodnoty bere jako text, pole (napr. backdrop) jen prvni polozku */
    private fun readInfo(r: JsonReader): VodInfo {
        val m = HashMap<String, String>()
        if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); return VodInfo() }
        r.obj { k ->
            when (r.peek()) {
                JsonToken.BEGIN_ARRAY -> { r.beginArray(); var first = ""; while (r.hasNext()) { if (first.isEmpty() && r.peek() == JsonToken.STRING) first = r.nextString() else r.skipValue() }; r.endArray(); m.putIfAbsent(k.lowercase(), first) }
                JsonToken.BEGIN_OBJECT -> if (k == "video" || k == "audio") {
                    r.obj { kk -> when (r.peek()) { JsonToken.STRING, JsonToken.NUMBER -> m.putIfAbsent("${k}_${kk.lowercase()}", r.nextString().trim()); else -> r.skipValue() } }
                } else r.skipValue()
                else -> m.putIfAbsent(k.lowercase(), r.str().trim())
            }
        }
        fun g(vararg k: String) = k.firstNotNullOfOrNull { m[it]?.takeIf { v -> v.isNotBlank() && v != "0" && v != "null" } }.orEmpty()
        val year = g("year").ifEmpty { g("releasedate", "release_date", "releasedate").take(10) }
        val vc = g("video_codec_name").uppercase().let { when (it) { "H264" -> "H.264"; "HEVC", "H265" -> "H.265"; else -> it } }
        val w = g("video_width"); val h = g("video_height")
        val br = g("bitrate").toDoubleOrNull()
        val ac = g("audio_codec_name").uppercase(); val ch = g("audio_channels")
        val tech = listOfNotNull(
            if (w.isNotEmpty() && h.isNotEmpty()) "$w×$h" else null, vc.ifEmpty { null },
            br?.takeIf { it > 0 }?.let { "%.1f Mb/s".format(java.util.Locale.US, it / 1000.0).replace('.', ',') },
            if (ac.isNotEmpty()) "zvuk $ac" + (if (ch.isNotEmpty()) " $ch kan." else "") else null).joinToString(" · ")
        return VodInfo(g("plot", "description"), g("cast", "actors"), g("director"), g("genre"), year, g("rating", "rating_imdb"),
            g("duration", "episode_run_time"), g("country"), urlOf(Source(), g("movie_image", "cover_big", "cover")), tech)
    }

    /** program odvysilany v poslednich dnech (jen kanaly s archivem): server ho vraci i za minulost, na rozdil od xmltv */
    fun pastEpg(s: Source, streamId: String): List<Prog> =
        Net.open(api(s, "get_simple_data_table&stream_id=${enc(streamId)}")) { i -> json(i) { r ->
            val out = ArrayList<Prog>()
            fun dec(t: String): String = try {
                val b = android.util.Base64.decode(t, android.util.Base64.DEFAULT)
                val d = String(b, Charsets.UTF_8)
                if (d.isNotEmpty() && d.none { it == '\uFFFD' }) d else t
            } catch (_: Exception) { t }
            if (r.peek() != JsonToken.BEGIN_OBJECT) return@json out
            r.obj { k ->
                if (k == "epg_listings" && r.peek() == JsonToken.BEGIN_ARRAY) {
                    r.beginArray()
                    while (r.hasNext()) {
                        var t = ""; var d = ""; var a = 0L; var b = 0L
                        r.obj { f -> when (f) {
                            "title" -> t = r.str(); "description" -> d = r.str()
                            "start_timestamp" -> a = r.str().toLongOrNull() ?: 0L
                            "stop_timestamp" -> b = r.str().toLongOrNull() ?: 0L
                            else -> r.skipValue()
                        } }
                        if (a > 0 && b > a) out += Prog(dec(t).ifBlank { "Bez názvu" }.take(200), a, b, dec(d).take(600))
                    }
                    r.endArray()
                } else r.skipValue()
            }
            out
        } }

    fun vodInfo(s: Source, id: String): VodInfo =
        Net.open(api(s, "get_vod_info&vod_id=${enc(id)}")) { i -> json(i) { r ->
            var info = VodInfo()
            if (r.peek() != JsonToken.BEGIN_OBJECT) return@json info
            r.obj { k -> if (k == "info") info = readInfo(r) else r.skipValue() }
            info
        } }

    fun seriesEpisodes(s: Source, seriesId: String): SeriesData =
        Net.open(api(s, "get_series_info&series_id=${enc(seriesId)}")) { i -> json(i) { r ->
            val out = ArrayList<VodEp>(); var info = VodInfo()
            fun episode(defSeason: Int) {
                var id = ""; var t = ""; var se = defSeason; var no = 0; var ext = ""
                r.obj { k -> when (k) {
                    "id" -> id = r.str(); "title" -> t = r.str(); "season" -> se = r.str().toIntOrNull() ?: defSeason
                    "episode_num" -> no = r.str().toIntOrNull() ?: 0; "container_extension" -> ext = r.str(); else -> r.skipValue()
                } }
                if (id.isNotEmpty()) out += VodEp(id, t.trim(), se, no, ext.trim())
            }
            if (r.peek() != JsonToken.BEGIN_OBJECT) return@json SeriesData(out, info)
            r.obj { k ->
                if (k == "info") info = readInfo(r)
                else if (k == "episodes") when (r.peek()) {
                    JsonToken.BEGIN_OBJECT -> r.obj { sn ->
                        val season = sn.toIntOrNull() ?: 0
                        if (r.peek() == JsonToken.BEGIN_ARRAY) { r.beginArray(); while (r.hasNext()) { if (r.peek() == JsonToken.BEGIN_OBJECT) episode(season) else r.skipValue() }; r.endArray() } else r.skipValue()
                    }
                    JsonToken.BEGIN_ARRAY -> { r.beginArray(); while (r.hasNext()) {
                        if (r.peek() == JsonToken.BEGIN_ARRAY) { r.beginArray(); while (r.hasNext()) { if (r.peek() == JsonToken.BEGIN_OBJECT) episode(1) else r.skipValue() }; r.endArray() }
                        else if (r.peek() == JsonToken.BEGIN_OBJECT) episode(1) else r.skipValue() }; r.endArray() }
                    else -> r.skipValue()
                } else r.skipValue()
            }
            SeriesData(out.distinctBy { it.id }.sortedWith(compareBy({ it.season }, { it.num })), info)
        } }
}

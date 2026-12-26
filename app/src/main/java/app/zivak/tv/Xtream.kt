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
        val info = Net.open(api(s, "")) { login(it) }
        val cats = try { Net.open(api(s, "get_live_categories")) { categories(it) } } catch (e: UserError) { throw e } catch (_: Exception) { emptyMap() }
        val l = Net.open(api(s, "get_live_streams")) { streams(it, cats) { id -> stream(s, id) } }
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

    fun login(i: InputStream): String = json(i) { r ->
        var auth = ""; var status = ""; var exp = ""; var max = ""; var seen = false
        r.obj { k ->
            if (k == "user_info" && r.peek() == JsonToken.BEGIN_OBJECT) {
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
        parts.joinToString(", ")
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

    fun streams(i: InputStream, cats: Map<String, String>, url: (String) -> String): List<RawCh> = json(i) { r ->
        val out = ArrayList<RawCh>()
        if (r.peek() != JsonToken.BEGIN_ARRAY) return@json out
        r.beginArray()
        while (r.hasNext()) {
            var id = ""; var n = ""; var logo = ""; var epg = ""; var cat = ""
            r.obj { k -> when (k) {
                "stream_id" -> id = r.str(); "name" -> n = r.str(); "stream_icon" -> logo = r.str()
                "epg_channel_id" -> epg = r.str(); "category_id" -> cat = r.str(); else -> r.skipValue()
            } }
            if (id.isNotEmpty()) out += RawCh(n.trim().ifEmpty { "Kanál $id" }, logo, cats[cat].orEmpty().ifEmpty { "Ostatní" }, epg, url(id), key = "x$id")
        }
        r.endArray()
        out.distinctBy { it.key }
    }

    // ---------- filmy a serialy (jen kdyz je uzivatel u zdroje zapne; nic se nebere z jinych databazi) ----------
    data class VodCat(val id: String, val name: String)
    data class VodItem(val src: Long, val series: Boolean, val id: String, val name: String, val poster: String, val ext: String, val cat: String, val rating: String = "")
    data class VodEp(val id: String, val title: String, val season: Int, val num: Int, val ext: String)

    private fun urlOf(s: Source, v: String) = v.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "" }
    fun movieUrl(s: Source, id: String, ext: String) = "${s.url}/movie/${enc(s.user)}/${enc(s.pass)}/$id.${ext.ifBlank { "mp4" }}"
    fun episodeUrl(s: Source, id: String, ext: String) = "${s.url}/series/${enc(s.user)}/${enc(s.pass)}/$id.${ext.ifBlank { "mp4" }}"

    fun vodCategories(s: Source, series: Boolean): List<VodCat> {
        val m = Net.open(api(s, if (series) "get_series_categories" else "get_vod_categories")) { categories(it) }
        return m.map { VodCat(it.key, it.value.ifBlank { "Ostatní" }) }
    }

    /** cat prazdne = vse (pro hledani); jinak jedna kategorie */
    fun vodItems(s: Source, series: Boolean, cat: String): List<VodItem> {
        val act = (if (series) "get_series" else "get_vod_streams") + if (cat.isEmpty()) "" else "&category_id=${enc(cat)}"
        return Net.open(api(s, act)) { i -> json(i) { r ->
            val out = ArrayList<VodItem>()
            if (r.peek() != JsonToken.BEGIN_ARRAY) return@json out
            r.beginArray()
            while (r.hasNext()) {
                var id = ""; var n = ""; var pic = ""; var ext = ""; var c = ""; var rate = ""
                r.obj { k -> when (k) {
                    "stream_id", "series_id" -> id = r.str(); "name" -> n = r.str()
                    "stream_icon", "cover" -> pic = r.str(); "container_extension" -> ext = r.str()
                    "category_id" -> c = r.str(); "rating" -> rate = r.str(); else -> r.skipValue()
                } }
                if (id.isNotEmpty()) out += VodItem(s.id, series, id, n.trim().ifEmpty { "Bez názvu" }, urlOf(s, pic), ext.trim(), c, rate.trim())
            }
            r.endArray(); out
        } }
    }

    fun seriesEpisodes(s: Source, seriesId: String): List<VodEp> =
        Net.open(api(s, "get_series_info&series_id=${enc(seriesId)}")) { i -> json(i) { r ->
            val out = ArrayList<VodEp>()
            fun episode(defSeason: Int) {
                var id = ""; var t = ""; var se = defSeason; var no = 0; var ext = ""
                r.obj { k -> when (k) {
                    "id" -> id = r.str(); "title" -> t = r.str(); "season" -> se = r.str().toIntOrNull() ?: defSeason
                    "episode_num" -> no = r.str().toIntOrNull() ?: 0; "container_extension" -> ext = r.str(); else -> r.skipValue()
                } }
                if (id.isNotEmpty()) out += VodEp(id, t.trim(), se, no, ext.trim())
            }
            if (r.peek() != JsonToken.BEGIN_OBJECT) return@json out
            r.obj { k ->
                if (k == "episodes") when (r.peek()) {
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
            out.sortedWith(compareBy({ it.season }, { it.num }))
        } }
}

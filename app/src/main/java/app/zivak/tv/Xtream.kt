package app.zivak.tv

import android.util.JsonReader
import android.util.JsonToken
import java.io.InputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Prihlaseni Xtream Codes. Cte se jen ziva televize, filmy a serialy se vubec nestahuji. */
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
        val m = HashMap<String, String>()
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
}

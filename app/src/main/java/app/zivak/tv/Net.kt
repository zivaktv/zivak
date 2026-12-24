package app.zivak.tv

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/** Chyba, kterou muzeme uzivateli ukazat primo. */
class UserError(msg: String) : IOException(msg)

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    @Volatile var userAgent = DEFAULT_UA

    const val DEFAULT_UA = "Zivak/1.0 (Android)"
    const val VLC_UA = "VLC/3.0.20 LibVLC/3.0.20"

    /** Otevre adresu a preda proud dat; gzip pozna podle obsahu, ne podle pripony. */
    fun <T> open(url: String, block: (InputStream) -> T): T {
        val req = try { Request.Builder().url(url).header("User-Agent", userAgent).build() }
        catch (_: IllegalArgumentException) { throw UserError("Adresa není platná. Má začínat http:// nebo https://") }
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw UserError(when (r.code) {
                401, 403 -> "Server přístup odmítl (${r.code}). Zkontroluj údaje, případně v Nastavení změň identifikaci přehrávače"
                404 -> "Na této adrese nic není (404)"
                429 -> "Server hlásí příliš mnoho dotazů (429). Zkus to později"
                in 500..599 -> "Server má potíže (${r.code}). Zkus to později"
                else -> "Server odpověděl chybou ${r.code}"
            })
            return block(gunzip(r.body!!.byteStream()))
        }
    }

    fun gunzip(raw: InputStream): InputStream {
        val b = BufferedInputStream(raw, 64 * 1024)
        b.mark(4)
        val a = b.read(); val c = b.read()
        b.reset()
        return if (a == 0x1f && c == 0x8b) GZIPInputStream(b, 64 * 1024) else b
    }

    /** Doplni http://, kdyz ho uzivatel nenapsal, a odstrani mezery. */
    fun fixUrl(s: String): String {
        val u = s.trim()
        return if (u.isEmpty() || u.contains("://")) u else "http://$u"
    }

    /** Srozumitelna hlaska misto technicke vyjimky. Nikdy neobsahuje adresu ani prihlasovaci udaje. */
    fun explain(e: Throwable): String = when (e) {
        is UserError -> e.message ?: "Neznámá chyba"
        is java.net.UnknownHostException -> "Server se nepodařilo najít. Zkontroluj adresu a připojení k internetu"
        is java.net.SocketTimeoutException -> "Server neodpověděl včas"
        is java.net.ConnectException -> "K serveru se nejde připojit"
        is javax.net.ssl.SSLException -> "Zabezpečené připojení se nepovedlo. Zkus adresu s http://"
        is org.xmlpull.v1.XmlPullParserException -> "Soubor s programem je poškozený nebo to není XMLTV"
        else -> Log.redact("${e.javaClass.simpleName}: ${e.message ?: ""}")
    }
}

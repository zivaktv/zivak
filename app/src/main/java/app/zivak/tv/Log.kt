package app.zivak.tv

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Zaznam udalosti: jen soubor v aplikaci (max asi 150 kB), nikam se sam neposila. Adresy se do nej nezapisuji. */
object Log {
    private var file: File? = null
    private val fmt = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.US)
    private val URL = Regex("[a-zA-Z][a-zA-Z0-9+.-]*://[^\\s\"'|]+")
    private val HOST = Regex("(?<=(host |to |connect to |resolve host )[\"/]?)[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]+)+(/[0-9a-fA-F.:]+)?")
    private val CRED = Regex("(username|password|token|user|pass)=[^&\\s]*", RegexOption.IGNORE_CASE)

    /** Odstrani adresy a prihlasovaci udaje: zaznam pak jde bezpecne poslat i verejne. */
    fun redact(s: String) = CRED.replace(HOST.replace(URL.replace(s, "<adresa>"), "<server>"), "$1=***")

    fun init(ctx: Context) {
        if (file != null) return
        file = File(ctx.filesDir, "zivak.log")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { i("PAD", "Aplikace spadla: " + android.util.Log.getStackTraceString(e).take(2500)) } catch (_: Throwable) {}
            prev?.uncaughtException(t, e)
        }
        i("START", "Živák ${BuildConfig.VERSION_NAME}, Android ${android.os.Build.VERSION.RELEASE}, ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
    }

    @Synchronized
    fun i(tag: String, msg: String) {
        val f = file ?: return
        try {
            if (f.length() > 150_000) f.writeText(f.readText().takeLast(80_000).substringAfter('\n'))
            f.appendText(fmt.format(Date()) + " [" + tag + "] " + redact(msg).replace('\n', ' ').take(2600) + "\n")
        } catch (_: Throwable) {}
    }

    @Synchronized
    fun text(): String = try { file?.readText() ?: "" } catch (_: Throwable) { "" }

    fun tail(n: Int): String = text().trimEnd().lines().takeLast(n).joinToString("\n")

    @Synchronized
    fun clear() { try { file?.writeText("") } catch (_: Throwable) {} }
}

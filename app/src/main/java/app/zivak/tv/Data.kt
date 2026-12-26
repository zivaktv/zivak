package app.zivak.tv

/** Porad v programu; casy jsou v sekundach od 1. 1. 1970 (UTC). */
data class Prog(val title: String, val start: Long, val stop: Long, val desc: String = "") {
    fun progress(nowSec: Long): Float =
        if (stop <= start) 0f else ((nowSec - start).toFloat() / (stop - start)).coerceIn(0f, 1f)
}

/** Kanal tak, jak ho vidi obrazovka (po pouziti vsech uprav uzivatele). */
data class Ch(
    val id: String, val num: Int, val name: String, val origName: String, val logo: String,
    val group: String, val fav: Boolean, val hidden: Boolean,
    val epg: String?, val now: Prog?, val next: Prog?,
    val url: String, val ua: String = "", val referer: String = "", val shiftMin: Int = 0, val arch: String = "",
)

/** Kanal tak, jak prisel ze zdroje. */
data class RawCh(
    val name: String, val logo: String, val group: String, val tvgId: String, val url: String,
    val key: String = "", val ua: String = "", val referer: String = "", val shiftMin: Int = 0, val arch: String = "",
)

data class EpgCh(val id: String, val name: String)

enum class Kind(val title: String) { M3U("Playlist M3U"), XTREAM("Xtream Codes"), XMLTV("Jen program (XMLTV)") }

/** Zdroj, ktery si pridal uzivatel. */
data class Source(
    val id: Long = 0, val kind: Kind = Kind.M3U, val name: String = "",
    val url: String = "",            // adresa M3U / server Xtream / adresa XMLTV
    val file: String = "",           // nazev souboru, kdyz je playlist ze souboru
    val user: String = "", val pass: String = "", val ts: Boolean = false,
    val epgUrl: String = "",         // adresa XMLTV zadana uzivatelem (nepovinna)
    val epgAuto: String = "",        // adresa XMLTV z hlavicky playlistu
    val shiftMin: Int = 0, val enabled: Boolean = true,
    val lastList: Long = 0, val lastEpg: Long = 0, val lastTry: Long = 0,
    val count: Int = 0, val error: String = "", val epgError: String = "", val info: String = "",
    val targets: String = "",        // pro ktere zdroje plati program: "" = pro vsechny, jinak cisla zdroju oddelena carkou
    val newGroups: Boolean = true,   // skupiny, ktere zdroj casem prida: rovnou zobrazit?
    val vod: Boolean = false,        // Xtream: nabidnout i filmy a serialy ze serveru (vypnuto ve vychozim stavu)
) {
    fun targetIds(): Set<Long> = targets.split(',').mapNotNull { it.toLongOrNull() }.toSet()

    fun epgUrls(): List<String> = when {
        kind == Kind.XMLTV -> listOf(url)
        epgUrl.isNotBlank() -> split(epgUrl)
        kind == Kind.XTREAM -> listOf(Xtream.epgUrl(this))
        else -> split(epgAuto)
    }.filter { it.isNotBlank() }.take(5)

    private fun split(s: String) = s.split(Regex("[\\s;]+|,(?=https?://)")).map { it.trim() }.filter { it.isNotEmpty() }

    fun title() = name.ifBlank { kind.title }
}

// ---- vyber "co zobrazit" ----
data class PickSrc(val id: Long, val title: String, val enabled: Boolean, val groupsOn: Int, val groups: Int, val chOn: Int, val ch: Int, val newGroups: Boolean)
data class PickGroup(val name: String, val on: Boolean, val visible: Int, val total: Int)
data class PickCh(val id: String, val name: String, val on: Boolean)

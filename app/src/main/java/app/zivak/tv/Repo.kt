package app.zivak.tv

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.text.Collator
import java.util.Locale

/** Zdroje, kanaly a upravy uzivatele. */
private class MainDb(ctx: Context) : SQLiteOpenHelper(ctx, "zivak.db", null, 6) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE source(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, name TEXT, url TEXT, file TEXT, user TEXT, pass TEXT, ts INTEGER, " +
            "epgurl TEXT, epgauto TEXT, shift INTEGER, enabled INTEGER, lastlist INTEGER, lastepg INTEGER, lasttry INTEGER, cnt INTEGER, err TEXT, epgerr TEXT, info TEXT, targets TEXT, newgrp INTEGER DEFAULT 1, vod INTEGER DEFAULT 0)")
        db.execSQL("CREATE TABLE channel(src INTEGER, key TEXT, pos INTEGER, name TEXT, logo TEXT, grp TEXT, tvgid TEXT, url TEXT, ua TEXT, ref TEXT, shift INTEGER, arch TEXT, PRIMARY KEY(src, key))")
        db.execSQL("CREATE TABLE tweak(id TEXT PRIMARY KEY, fav INTEGER DEFAULT 0, hidden INTEGER DEFAULT 0, name TEXT, epg TEXT, shift INTEGER DEFAULT 0, ord INTEGER)")
        db.execSQL("CREATE TABLE grpvis(src INTEGER, grp TEXT, vis INTEGER, PRIMARY KEY(src, grp))")
        db.execSQL("CREATE TABLE grpord(grp TEXT PRIMARY KEY, pos INTEGER)")
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {
        if (a < 2) db.execSQL("ALTER TABLE source ADD COLUMN targets TEXT")
        if (a < 3) {
            // skupiny se driv skryvaly podle nazvu ve vsech zdrojich najednou; co bylo skryte, zustane skryte
            db.execSQL("ALTER TABLE source ADD COLUMN newgrp INTEGER DEFAULT 1")
            db.execSQL("CREATE TABLE grpvis(src INTEGER, grp TEXT, vis INTEGER, PRIMARY KEY(src, grp))")
            db.execSQL("INSERT INTO grpvis SELECT DISTINCT src, grp, 0 FROM channel WHERE grp IN (SELECT grp FROM hiddengroup)")
            db.execSQL("DROP TABLE hiddengroup")
        }
        if (a < 5) db.execSQL("ALTER TABLE source ADD COLUMN vod INTEGER DEFAULT 0")
        if (a < 6) db.execSQL("ALTER TABLE channel ADD COLUMN arch TEXT")
        if (a < 4) db.execSQL("CREATE TABLE IF NOT EXISTS grpord(grp TEXT PRIMARY KEY, pos INTEGER)")   // vlastni poradi skupin (jedno pro vsechny zdroje, podle nazvu)
    }
}

/** Program zvlast: dlouhy zapis pri stahovani tak nebrzdi ukladani oblibenych. Da se kdykoli zahodit a stahnout znovu. */
private class EpgDb(ctx: Context) : SQLiteOpenHelper(ctx, "epg.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE epgch(cid INTEGER PRIMARY KEY AUTOINCREMENT, src INTEGER, id TEXT, name TEXT)")
        db.execSQL("CREATE INDEX epgch_src ON epgch(src, id)")
        db.execSQL("CREATE TABLE prog(cid INTEGER, start INTEGER, stop INTEGER, title TEXT, descr TEXT)")
        db.execSQL("CREATE INDEX prog_ch ON prog(cid, start)")
        db.execSQL("CREATE INDEX prog_stop ON prog(stop)")
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {
        db.execSQL("DROP TABLE IF EXISTS epgch"); db.execSQL("DROP TABLE IF EXISTS prog"); onCreate(db)
    }
}

class Repo(private val ctx: Context) {
    private val db = MainDb(ctx)
    private val edb = EpgDb(ctx)
    private val refreshLock = Mutex()

    private class Tweak(val fav: Boolean, val hidden: Boolean, val name: String?, val epg: String?, val shift: Int, val ord: Int?)
    private class Base(val id: String, val src: Source, val raw: RawCh, val pos: Int)
    private class EpgRow(val cid: Long, val src: Long, val id: String, val name: String) { val key get() = "$src|$id" }

    // co je nactene v pameti; po zmene se jen zneplatni
    private var baseC: List<Base>? = null
    private var tweakC: Map<String, Tweak>? = null
    private var epgC: List<EpgRow>? = null
    private var matchC: Map<String, EpgRow>? = null
    private var matchAllC: Map<String, EpgRow>? = null

    @Synchronized private fun dirty(channels: Boolean = false, tweaks: Boolean = false, epg: Boolean = false) {
        if (channels) baseC = null
        if (tweaks) tweakC = null
        if (epg) epgC = null
        matchC = null; matchAllC = null
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
    private inline fun <T> Cursor.rows(f: (Cursor) -> T): List<T> = use { c -> val o = ArrayList<T>(c.count); while (c.moveToNext()) o += f(c); o }
    private inline fun SQLiteDatabase.tx(f: () -> Unit) { beginTransactionNonExclusive(); try { f(); setTransactionSuccessful() } finally { endTransaction() } }

    // ---------- zdroje ----------
    private fun sourcesNow(): List<Source> = db.readableDatabase.rawQuery("SELECT * FROM source ORDER BY id", null).rows { c ->
        fun s(n: String) = c.getString(c.getColumnIndexOrThrow(n)).orEmpty()
        fun l(n: String) = c.getLong(c.getColumnIndexOrThrow(n))
        Source(l("id"), try { Kind.valueOf(s("kind")) } catch (_: Exception) { Kind.M3U }, s("name"), s("url"), s("file"), s("user"), s("pass"), l("ts") != 0L,
            s("epgurl"), s("epgauto"), l("shift").toInt(), l("enabled") != 0L, l("lastlist"), l("lastepg"), l("lasttry"), l("cnt").toInt(), s("err"), s("epgerr"), s("info"), s("targets"), l("newgrp") != 0L, l("vod") != 0L)
    }

    suspend fun sources() = io { sourcesNow() }

    /** Ulozi zdroj. Kdyz se zmeni adresa nebo prihlaseni, stahne se priste vsechno znovu. */
    suspend fun saveSource(s0: Source): Source = io {
        var s = if (s0.kind == Kind.XTREAM) Xtream.clean(s0) else s0.copy(url = Net.fixUrl(s0.url))
        s = s.copy(name = s.name.trim(), epgUrl = s.epgUrl.trim().let { if (it.isEmpty() || it.contains("://")) it else "http://$it" })
        val old = sourcesNow().firstOrNull { it.id == s.id }
        val sameList = old != null && old.url == s.url && old.user == s.user && old.pass == s.pass && old.ts == s.ts && old.file == s.file
        if (!sameList) s = s.copy(lastList = 0, lastEpg = 0, lastTry = 0, epgAuto = "")
        else if (old!!.epgUrl != s.epgUrl) s = s.copy(lastEpg = 0, lastTry = 0)
        val v = values(s)
        val id = if (old == null) db.writableDatabase.insertOrThrow("source", null, v) else { db.writableDatabase.update("source", v, "id=?", arrayOf("${s.id}")); s.id }
        if (s.file.isNotEmpty()) File(ctx.filesDir, "import.m3u").takeIf { it.exists() }?.renameTo(listFile(id))
        // novy seznam kanalu: programy z ostatnich zdroju se musi projit znovu, ukladaji se jen porady znamych kanalu
        if (!sameList && s.kind != Kind.XMLTV) db.writableDatabase.execSQL("UPDATE source SET lastepg=0, lasttry=0 WHERE id<>?", arrayOf<Any>(id))
        dirty(channels = true, epg = true)
        s.copy(id = id)
    }

    private fun values(s: Source) = ContentValues().apply {
        put("kind", s.kind.name); put("name", s.name); put("url", s.url); put("file", s.file); put("user", s.user); put("pass", s.pass); put("ts", s.ts)
        put("epgurl", s.epgUrl); put("epgauto", s.epgAuto); put("shift", s.shiftMin); put("enabled", s.enabled)
        put("lastlist", s.lastList); put("lastepg", s.lastEpg); put("lasttry", s.lastTry); put("cnt", s.count); put("err", s.error); put("epgerr", s.epgError); put("info", s.info); put("targets", s.targets); put("vod", s.vod)
    }

    private fun mark(id: Long, f: ContentValues.() -> Unit) { db.writableDatabase.update("source", ContentValues().apply(f), "id=?", arrayOf("$id")) }

    suspend fun deleteSource(id: Long) = refreshLock.withLock { io {
        db.writableDatabase.tx {
            db.writableDatabase.delete("source", "id=?", arrayOf("$id"))
            db.writableDatabase.delete("channel", "src=?", arrayOf("$id"))
            db.writableDatabase.delete("tweak", "id LIKE ?", arrayOf("$id:%"))
            db.writableDatabase.delete("grpvis", "src=?", arrayOf("$id"))
        }
        edb.writableDatabase.tx { dropEpg(id) }
        listFile(id).delete()
        for (o in sourcesNow()) if (id in o.targetIds()) mark(o.id) { put("targets", (o.targetIds() - id).joinToString(",")) }
        dirty(true, true, true)
    } }

    private fun dropEpg(src: Long) {
        val w = edb.writableDatabase
        w.execSQL("DELETE FROM prog WHERE cid IN (SELECT cid FROM epgch WHERE src=?)", arrayOf<Any>(src))
        w.delete("epgch", "src=?", arrayOf("$src"))
    }

    private fun listFile(id: Long) = File(ctx.filesDir, "list_$id.m3u")

    /** Soubor vybrany uzivatelem si zkopirujeme, aby fungoval i po odpojeni flashky. */
    suspend fun importFile(open: () -> InputStream) = io {
        val f = File(ctx.filesDir, "import.m3u")
        open().use { i -> f.outputStream().use { o ->
            val buf = ByteArray(64 * 1024); var total = 0L
            while (true) { val n = i.read(buf); if (n < 0) break; total += n; if (total > 200_000_000) { f.delete(); throw UserError("Soubor je příliš velký") }; o.write(buf, 0, n) }
        } }
        try { f.inputStream().use { M3u.parse(Net.gunzip(it)).channels.size } } catch (e: Exception) { f.delete(); throw e }
    }

    // ---------- stahovani ----------
    private fun loadList(s: Source) {
        val (list, epg, info) = when (s.kind) {
            Kind.XTREAM -> Xtream.load(s).let { Triple(it.channels, "", it.info) }
            Kind.M3U -> {
                val r = if (s.file.isNotEmpty()) {
                    val f = listFile(s.id)
                    if (!f.exists()) throw UserError("Soubor s playlistem chybí, vyber ho znovu")
                    f.inputStream().use { M3u.parse(Net.gunzip(it)) }
                } else Net.open(s.url) { M3u.parse(it) }
                Triple(r.channels, r.epgUrl, if (r.skipped > 0) "vynecháno filmů a seriálů: ${r.skipped}" else "")
            }
            Kind.XMLTV -> return
        }
        val w = db.writableDatabase
        w.tx {
            w.delete("channel", "src=?", arrayOf("${s.id}"))
            w.compileStatement("INSERT OR REPLACE INTO channel VALUES(?,?,?,?,?,?,?,?,?,?,?,?)").use { st ->
                list.forEachIndexed { i, c ->
                    st.bindLong(1, s.id); st.bindString(2, c.key); st.bindLong(3, i.toLong()); st.bindString(4, c.name); st.bindString(5, c.logo); st.bindString(6, c.group)
                    st.bindString(7, c.tvgId); st.bindString(8, c.url); st.bindString(9, c.ua); st.bindString(10, c.referer); st.bindLong(11, c.shiftMin.toLong()); st.bindString(12, c.arch)
                    st.executeInsert()
                }
            }
        }
        mark(s.id) { put("lastlist", now()); put("cnt", list.size); put("err", ""); put("epgauto", epg); put("info", info) }
        dirty(channels = true)
        Log.i("ZDROJ", "${s.kind.title} #${s.id}: ${list.size} kanálů $info")
    }

    private fun loadEpg(s: Source, pastH: Int, futureD: Int) {
        val urls = s.epgUrls()
        mark(s.id) { put("lasttry", now()) }
        if (urls.isEmpty()) { mark(s.id) { put("epgerr", "") }; return }
        val base = base(); val tw = tweaks()
        val ids = HashSet<String>(); val names = HashSet<String>(); val manual = HashSet<String>()
        for (b in base) {
            if (b.raw.tvgId.isNotEmpty()) ids += b.raw.tvgId.lowercase()
            names += Names.norm(b.raw.name)
            tw[b.id]?.epg?.let { manual += it }
        }
        val archD = if (s.kind == Kind.XTREAM) base.filter { it.src.id == s.id && it.raw.arch.startsWith("xc") }.maxOfOrNull { it.raw.arch.split('\u001F').getOrNull(1)?.toIntOrNull() ?: 7 } ?: 0 else 0
        val t = now(); val lo = t - maxOf(pastH, archD * 24) * 3600L - 12 * 3600; val hi = t + futureD * 86400L + 12 * 3600   // rezerva na posun casu
        val w = edb.writableDatabase
        var n = 0; var fail: Exception? = null; var chans = 0
        val had = w.rawQuery("SELECT 1 FROM epgch WHERE src=? LIMIT 1", arrayOf("${s.id}")).use { it.moveToFirst() }
        // historie: soubor od poskytovatele casto obsahuje jen budoucnost, uz stazene minule porady proto pred smazanim schovame a po nacteni vratime
        val keep = HashMap<String, ArrayList<Prog>>()
        try {
            w.rawQuery("SELECT e.id,p.start,p.stop,p.title,p.descr FROM prog p JOIN epgch e ON e.cid=p.cid WHERE e.src=? AND p.stop>? AND p.start<?", arrayOf("${s.id}", "$lo", "$hi")).use { c ->
                while (c.moveToNext()) keep.getOrPut(c.getString(0)) { ArrayList() } += Prog(c.getString(3), c.getLong(1), c.getLong(2), c.getString(4) ?: "")
            }
        } catch (_: Exception) { keep.clear() }
        val firstNew = HashMap<String, Long>(); val lastNew = HashMap<String, Long>()
        w.beginTransactionNonExclusive()
        try {
            dropEpg(s.id)
            val insC = w.compileStatement("INSERT INTO epgch(src,id,name) VALUES(?,?,?)")
            val insP = w.compileStatement("INSERT INTO prog VALUES(?,?,?,?,?)")
            val cids = HashMap<String, Long>(); val want = HashMap<String, Boolean>()
            val sink = object : Xmltv.Sink {
                override fun channel(id: String, name: String) {
                    if (id in cids) return
                    insC.bindLong(1, s.id); insC.bindString(2, id); insC.bindString(3, name)
                    cids[id] = insC.executeInsert(); chans++
                    want[id] = id.lowercase() in ids || Names.norm(name) in names || Names.norm(id) in names || "${s.id}|$id" in manual
                }
                override fun wanted(id: String): Boolean { if (id !in cids) channel(id, id); return want[id] == true }
                override fun programme(id: String, p: Prog) {
                    firstNew[id] = minOf(firstNew[id] ?: Long.MAX_VALUE, p.start); lastNew[id] = maxOf(lastNew[id] ?: 0L, p.stop)
                    insP.bindLong(1, cids[id] ?: return); insP.bindLong(2, p.start); insP.bindLong(3, p.stop); insP.bindString(4, p.title); insP.bindString(5, p.desc)
                    insP.executeInsert(); n++
                }
            }
            for (u in urls) try { Net.open(u) { Xmltv.parse(it, lo, hi, sink) } } catch (e: Exception) { fail = e }
            if (fail == null) for ((id, l) in keep) {
                val cid = cids[id] ?: continue
                val cut = firstNew[id] ?: Long.MAX_VALUE; val end = lastNew[id] ?: 0L
                // zachova se jen to, co novy soubor nepokryva: starsi nez jeho zacatek, nebo novejsi nez jeho konec
                for (p in l) if ((p.stop <= cut || p.start >= end) && p.stop > lo) {
                    insP.bindLong(1, cid); insP.bindLong(2, p.start); insP.bindLong(3, p.stop); insP.bindString(4, p.title); insP.bindString(5, p.desc)
                    insP.executeInsert()
                }
            }
            if (chans == 0 && fail == null) fail = UserError("Soubor s programem je prázdný")
            // pri chybe zustava stary program; kdyz zadny neni, hodi se i neuplny
            if (fail == null || (!had && n > 0)) w.setTransactionSuccessful()
        } finally { w.endTransaction() }
        dirty(epg = true)
        Log.i("PROGRAM", "#${s.id}: $chans kanálů v souboru, $n pořadů uloženo, ${now() - t} s" + (fail?.let { " CHYBA ${Net.explain(it)}" } ?: ""))
        try {
            val f = java.text.SimpleDateFormat("dd.MM. HH:mm", java.util.Locale.US)
            edb.readableDatabase.rawQuery("SELECT MIN(p.start),MAX(p.stop),COUNT(*) FROM prog p JOIN epgch e ON e.cid=p.cid WHERE e.src=?", arrayOf("${s.id}")).use { c ->
                if (c.moveToFirst()) Log.i("PROGRAM", "#${s.id} v databázi po načtení: od ${f.format(java.util.Date(c.getLong(0) * 1000))} do ${f.format(java.util.Date(c.getLong(1) * 1000))}, ${c.getLong(2)} pořadů, zachováno ze starého ${keep.values.sumOf { it.size }}")
            }
        } catch (_: Throwable) {}
        val err = fail?.let { Net.explain(it) }.orEmpty()
        mark(s.id) { if (err.isEmpty()) put("lastepg", now()); put("epgerr", err) }
    }

    /** vlastni archiv programu: server dava program i za minulost jen pres tuto vec, ne v xmltv; stahuje se jen pro kanaly s archivem a ne cesteji nez za 12 h */
    private fun backfillArchive(s: Source, force: Boolean) {
        if (s.kind != Kind.XTREAM) return
        val sp = ctx.getSharedPreferences("backfill", Context.MODE_PRIVATE)
        if (!force && now() - sp.getLong("s${s.id}", 0L) < 12 * 3600) return
        val m = matches(true)
        val todo = LinkedHashMap<Long, Pair<String, Int>>()      // cid -> (stream id, dny archivu)
        for (b in base()) {
            if (b.src.id != s.id || !b.raw.arch.startsWith("xc")) continue
            val f = b.raw.arch.split('\u001F')
            val cid = m[b.id]?.cid ?: continue
            if (cid !in todo && f.size > 2 && f[2].isNotEmpty()) todo[cid] = f[2] to (f[1].toIntOrNull() ?: 7)
        }
        if (todo.isEmpty()) return
        val t = now(); var done = 0; var added = 0; var failed = 0
        val w = edb.writableDatabase
        for ((cid, v) in todo) {
            if ((failed >= 5 && done == 0) || failed >= 15 || now() - t > 180) break          // server tohle nezna, nebo to trva moc dlouho: dal nezkouset (zbytek se doplni pri dalsi obnove)
            val list = try { Xtream.pastEpg(s, v.first) } catch (e: Exception) { failed++; Log.i("PROGRAM", "#${s.id} archiv programu CHYBA ${Net.explain(e)}"); continue }
            val past = list.filter { it.start < t && it.stop > t - v.second * 86400L }
            if (past.isEmpty()) continue
            val lo = past.minOf { it.start }; val hi = past.maxOf { it.stop }
            w.beginTransactionNonExclusive()
            try {
                w.execSQL("DELETE FROM prog WHERE cid=? AND start>=? AND start<?", arrayOf<Any>(cid, lo, minOf(hi, t)))
                val ins = w.compileStatement("INSERT INTO prog VALUES(?,?,?,?,?)")
                for (p in past) { ins.bindLong(1, cid); ins.bindLong(2, p.start); ins.bindLong(3, p.stop); ins.bindString(4, p.title); ins.bindString(5, p.desc); ins.executeInsert(); added++ }
                w.setTransactionSuccessful()
            } finally { w.endTransaction() }
            done++
        }
        sp.edit().putLong("s${s.id}", now()).apply()
        dirty(epg = true)
        Log.i("PROGRAM", "#${s.id}: program z archivu serveru: $done kanálů, $added pořadů, ${now() - t} s")
    }

    /**
     * Obnovi zdroje. force = hned vsechno; jinak jen to, co je starsi nez hours.
     * Vraci true, kdyz se neco stahovalo.
     */
    suspend fun refresh(only: Long? = null, force: Boolean, hours: Int, pastH: Int, futureD: Int, epgOnly: Boolean = false, progress: suspend (String) -> Unit = {}): Boolean = refreshLock.withLock {
        var did = false
        val max = hours * 3600L
        val todo = io { sourcesNow() }.filter { it.enabled && (only == null || it.id == only) }
        for (s in todo) if (!epgOnly && s.kind != Kind.XMLTV && (force || now() - s.lastList > max)) {
            if (!force && s.error.isNotEmpty() && now() - s.lastTry < 900) continue
            did = true
            progress("Stahuji kanály: ${s.title()}")
            io { try { loadList(s) } catch (e: Exception) {
                val m = Net.explain(e); Log.i("ZDROJ", "#${s.id} CHYBA $m"); mark(s.id) { put("err", m); put("lasttry", now()) }
            } }
        }
        if (did) progress("")
        for (s in io { sourcesNow() }.filter { it.enabled && (only == null || it.id == only) }) if (force || now() - s.lastEpg > max) {
            if (s.epgUrls().isEmpty() || (!force && now() - s.lastTry < 1800 && s.epgError.isNotEmpty())) continue
            if (s.kind != Kind.XMLTV && s.count == 0) continue
            did = true
            progress("Stahuji program: ${s.title()}")
            Log.i("PROGRAM", "#${s.id}: obnova programu (${if (force) "vynucená" else "podle času"}), naposledy před ${if (s.lastEpg == 0L) "nikdy" else "${(now() - s.lastEpg) / 60} min"}")
            io { try { loadEpg(s, pastH, futureD) } catch (e: Exception) { Log.i("PROGRAM", "#${s.id} CHYBA ${Net.explain(e)}"); mark(s.id) { put("epgerr", Net.explain(e)) } } }
            if (s.kind == Kind.XTREAM) { progress("Stahuji program z archivu: ${s.title()}"); io { try { backfillArchive(s, force && s.lastEpg == 0L) } catch (e: Exception) { Log.i("PROGRAM", "#${s.id} archiv programu CHYBA ${Net.explain(e)}") } } }
        }
        did
    }

    /** nejvic dni archivu u nejakeho kanalu (kvuli tomu, kolik dni zpet nabidnout v mrizce) */
    fun archDays(): Int = try { base().maxOfOrNull { b -> if (b.raw.arch.startsWith("xc")) (b.raw.arch.split('\u001F').getOrNull(1)?.toIntOrNull() ?: 7) else 0 } ?: 0 } catch (_: Exception) { 0 }

    private fun now() = System.currentTimeMillis() / 1000

    // ---------- kanaly ----------
    @Synchronized private fun base(): List<Base> = baseC ?: run {
        val src = sourcesNow().filter { it.enabled }.associateBy { it.id }
        db.readableDatabase.rawQuery("SELECT src,key,pos,name,logo,grp,tvgid,url,ua,ref,shift,arch FROM channel ORDER BY src,pos", null).rows { c ->
            src[c.getLong(0)]?.let { s ->
                Base("${s.id}:${c.getString(1)}", s, RawCh(c.getString(3), c.getString(4), c.getString(5), c.getString(6), c.getString(7), c.getString(1), c.getString(8), c.getString(9), c.getInt(10), c.getString(11).orEmpty()), c.getInt(2))
            }
        }.filterNotNull().also { baseC = it }
    }

    @Synchronized private fun tweaks(): Map<String, Tweak> = tweakC ?: db.readableDatabase.rawQuery("SELECT id,fav,hidden,name,epg,shift,ord FROM tweak", null).rows { c ->
        c.getString(0) to Tweak(c.getInt(1) != 0, c.getInt(2) != 0, c.getString(3), c.getString(4), c.getInt(5), if (c.isNull(6)) null else c.getInt(6))
    }.toMap().also { tweakC = it }

    @Synchronized private fun epgRows(): List<EpgRow> = epgC ?: run {
        val on = sourcesNow().filter { it.enabled }.map { it.id }.toSet()
        edb.readableDatabase.rawQuery("SELECT cid,src,id,name FROM epgch ORDER BY cid", null).rows { EpgRow(it.getLong(0), it.getLong(1), it.getString(2), it.getString(3)) }
            .filter { it.src in on }.also { epgC = it }
    }

    /**
     * Ktery program patri ke kteremu kanalu. Rucni volba ma vzdy prednost. Jinak se hleda v tomto poradi:
     * program prirazeny primo k tomuto zdroji, vlastni program zdroje, ostatni programy urcene pro vsechny.
     * V kazdem kroku nejdriv podle tvg-id, pak podle nazvu. Prednost ma program, ve kterem opravdu nejake porady jsou.
     */
    /** all=false: jen kanaly, ktere se opravdu zobrazuji (rychlejsi start u velkych playlistu) */
    @Synchronized private fun matches(all: Boolean = false): Map<String, EpgRow> = (if (all) matchAllC else matchC) ?: run {
        val byKey = HashMap<String, EpgRow>()
        val byId = HashMap<Long, HashMap<String, EpgRow>>(); val byName = HashMap<Long, HashMap<String, EpgRow>>()
        for (e in epgRows()) {
            byKey.putIfAbsent(e.key, e)
            byId.getOrPut(e.src) { HashMap() }.putIfAbsent(e.id.lowercase(), e)
            for (n in setOf(Names.norm(e.name), Names.norm(e.id))) if (n.isNotEmpty()) byName.getOrPut(e.src) { HashMap() }.putIfAbsent(n, e)
        }
        val full = edb.readableDatabase.rawQuery("SELECT DISTINCT cid FROM prog WHERE stop>?", arrayOf("${now()}")).rows { it.getLong(0) }.toHashSet()
        val src = sourcesNow().filter { it.enabled && it.id in byId }
        val steps = HashMap<Long, List<List<Long>>>()
        fun stepsFor(p: Long) = steps.getOrPut(p) {
            val mine = src.filter { p in it.targetIds() }.map { it.id }
            val free = src.filter { it.targets.isBlank() }.map { it.id }
            listOf(mine, free.filter { it == p }, free.filter { it != p })
        }
        val tw = tweaks(); val vv = if (all) null else vis()
        val m = HashMap<String, EpgRow>()
        for (b in base()) {
            if (vv != null && (tw[b.id]?.hidden == true || !vv.on(b.src.id, b.raw.group))) continue
            val manual = tw[b.id]?.epg
            if (manual != null) { byKey[manual]?.let { m[b.id] = it }; continue }      // "" = uzivatel program nechce
            val id = b.raw.tvgId.lowercase(); val n = Names.norm(b.raw.name)
            var empty: EpgRow? = null; var hit: EpgRow? = null
            search@ for (step in stepsFor(b.src.id)) for (names in listOf(false, true)) for (s in step) {
                val e = (if (names) byName[s]?.get(n) else if (id.isNotEmpty()) byId[s]?.get(id) else null) ?: continue
                if (e.cid in full) { hit = e; break@search }
                if (empty == null) empty = e
            }
            (hit ?: empty)?.let { m[b.id] = it }
        }
        m.also { if (all) matchAllC = it else matchC = it }
    }

    /** vlastni poradi skupin; co nema poradi, zustane v poradi ze zdroje a jde za vlastnimi */
    private fun grpOrd(): Map<String, Int> = db.readableDatabase.rawQuery("SELECT grp,pos FROM grpord", null).rows { it.getString(0) to it.getInt(1) }.toMap()
    private fun byGroupOrder(names: List<String>): List<String> { val o = grpOrd(); return names.sortedWith(compareBy { o[it] ?: Int.MAX_VALUE }) }
    private fun saveGroupOrder(names: List<String>) = db.writableDatabase.tx {
        val w = db.writableDatabase
        w.execSQL("DELETE FROM grpord")
        names.forEachIndexed { i, g -> w.execSQL("INSERT OR REPLACE INTO grpord VALUES(?,?)", arrayOf<Any>(g, i)) }
    }

    data class Result(val channels: List<Ch>, val groups: List<String>)

    /** co je z ktereho zdroje zapnute; skupina bez zaznamu se ridi volbou "nove skupiny" u zdroje */
    private class Vis(val set: Map<String, Boolean>, val def: Map<Long, Boolean>) {
        fun on(src: Long, g: String) = set["$src|$g"] ?: (def[src] ?: true)
    }
    private fun vis() = Vis(
        db.readableDatabase.rawQuery("SELECT src,grp,vis FROM grpvis", null).rows { "${it.getLong(0)}|${it.getString(1)}" to (it.getInt(2) != 0) }.toMap(),
        sourcesNow().associate { it.id to it.newGroups })

    private fun shiftOf(b: Base, tw: Tweak?, e: EpgRow?, srcShift: Map<Long, Int>) = b.raw.shiftMin + (tw?.shift ?: 0) + (e?.let { srcShift[it.src] } ?: 0)

    suspend fun channels(all: Boolean = false, alphabetical: Boolean = false): Result = io {
        val t0 = System.currentTimeMillis()
        val base = base(); val tw = tweaks(); val t1 = System.currentTimeMillis(); val m = matches(all); val v = vis(); val t2 = System.currentTimeMillis()
        val ss = sourcesNow().associate { it.id to it.shiftMin }
        val t = now()
        // vsechny porady kolem "ted" jednim dotazem; posun casu se pricte az potom
        val span = 14 * 3600L
        val near = HashMap<Long, ArrayList<Prog>>()
        // jen pro kanaly, ktere se zobrazuji (index cid,start); dotaz na vsechny kanaly programu trval u velkych souboru i 9 s
        for (chunk in m.values.map { it.cid }.distinct().chunked(300)) {
            edb.readableDatabase.rawQuery("SELECT cid,start,stop,title FROM prog WHERE cid IN (${chunk.joinToString(",")}) AND stop>? AND start<? ORDER BY start", arrayOf("${t - span}", "${t + span}")).use { c ->
                while (c.moveToNext()) near.getOrPut(c.getLong(0)) { ArrayList() } += Prog(c.getString(3), c.getLong(1), c.getLong(2))
            }
        }
        val t3 = System.currentTimeMillis()
        val sorted = if (alphabetical) {
            val col = Collator.getInstance(Locale("cs"))
            base.map { it to col.getCollationKey(tw[it.id]?.name ?: it.raw.name) }.sortedWith { a, b -> a.second.compareTo(b.second) }.map { it.first }
        } else base
        val ordered = sorted.withIndex().sortedWith(compareBy({ tw[it.value.id]?.ord ?: Int.MAX_VALUE }, { it.index })).map { it.value }
        val groups = LinkedHashSet<String>()
        for (b in base) groups += b.raw.group
        var num = 0
        val out = ArrayList<Ch>(ordered.size)
        for (b in ordered) {
            val w = tw[b.id]; val hid = w?.hidden == true || !v.on(b.src.id, b.raw.group)
            if (hid && !all) continue
            if (!hid) num++
            val e = m[b.id]
            val sh = shiftOf(b, w, e, ss) * 60L
            val l = e?.let { near[it.cid] }
            val i = l?.indexOfFirst { it.stop + sh > t } ?: -1
            fun at(k: Int) = l?.getOrNull(k)?.let { if (sh == 0L) it else it.copy(start = it.start + sh, stop = it.stop + sh) }
            val a = if (i >= 0) at(i) else null
            val live = a != null && a.start <= t
            out += Ch(b.id, if (hid) 0 else num, w?.name ?: b.raw.name, b.raw.name, b.raw.logo, b.raw.group, w?.fav == true, w?.hidden == true,
                e?.name, if (live) a else null, if (live) at(i + 1) else a, b.raw.url, b.raw.ua, b.raw.referer, w?.shift ?: 0, b.raw.arch)
        }
        val t4 = System.currentTimeMillis()
        if (t4 - t0 > 1500) Log.i("RYCHLOST", "kanály: kanály ${t1 - t0} ms, párování programu ${t2 - t1} ms (${m.size} z ${base.size}), program kolem teď ${t3 - t2} ms, sestavení seznamu ${t4 - t3} ms, celkem ${t4 - t0} ms")
        Result(out, byGroupOrder(groups.toList()))
    }

    // ---------- program ----------
    suspend fun epg(id: String, hours: Int = 24, past: Int = 1): List<Prog> = io {
        val b = base().firstOrNull { it.id == id } ?: return@io emptyList()
        val e = matches()[id] ?: return@io emptyList()
        val sh = shiftOf(b, tweaks()[id], e, sourcesNow().associate { it.id to it.shiftMin }) * 60L
        val t = now() - sh
        edb.readableDatabase.rawQuery("SELECT start,stop,title,descr FROM prog WHERE cid=? AND stop>? AND start<? ORDER BY start",
            arrayOf("${e.cid}", "${t - past * 3600L}", "${t + hours * 3600L}")).rows { Prog(it.getString(2), it.getLong(0) + sh, it.getLong(1) + sh, it.getString(3)) }
    }

    suspend fun desc(id: String, p: Prog): String = io {
        val b = base().firstOrNull { it.id == id } ?: return@io ""
        val e = matches()[id] ?: return@io ""
        val sh = shiftOf(b, tweaks()[id], e, sourcesNow().associate { it.id to it.shiftMin }) * 60L
        edb.readableDatabase.rawQuery("SELECT descr FROM prog WHERE cid=? AND start=? LIMIT 1", arrayOf("${e.cid}", "${p.start - sh}")).use { if (it.moveToFirst()) it.getString(0) else "" }
    }

    @Volatile var guideUntil = 0L
    @Volatile var guideSince = 0L

    /** Porady pro mrizku (bez popisu, ty se donacitaji az u vybraneho poradu). */
    suspend fun guide(from: Long, hours: Int): Map<String, List<Prog>> = io {
        val m = matches(); val tw = tweaks(); val ss = sourcesNow().associate { it.id to it.shiftMin }
        val to = from + hours * 3600L; val span = 14 * 3600L
        val by = HashMap<Long, ArrayList<Prog>>()
        for (chunk in m.values.map { it.cid }.distinct().chunked(300)) {
            edb.readableDatabase.rawQuery("SELECT cid,start,stop,title FROM prog WHERE cid IN (${chunk.joinToString(",")}) AND stop>? AND start<? ORDER BY start", arrayOf("${from - span}", "${to + span}")).use { c ->
                while (c.moveToNext()) by.getOrPut(c.getLong(0)) { ArrayList() } += Prog(c.getString(3), c.getLong(1), c.getLong(2))
            }
        }
        guideUntil = edb.readableDatabase.rawQuery("SELECT MAX(stop) FROM prog", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        guideSince = edb.readableDatabase.rawQuery("SELECT MIN(start) FROM prog", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val out = HashMap<String, List<Prog>>()
        for (b in base()) {
            val e = m[b.id] ?: continue
            val sh = shiftOf(b, tw[b.id], e, ss) * 60L
            by[e.cid]?.let { l -> out[b.id] = l.mapNotNull { p -> if (p.stop + sh > from && p.start + sh < to) (if (sh == 0L) p else p.copy(start = p.start + sh, stop = p.stop + sh)) else null } }
        }
        out
    }

    suspend fun epgChannels(): List<EpgCh> = io { epgRows().map { EpgCh(it.key, it.name) }.sortedBy { it.name.lowercase() } }
    fun epgSourceOf(key: String): Long = key.substringBefore('|').toLongOrNull() ?: 0L
    suspend fun epgCount(): Pair<Int, Int> = io { matches(true).size to base().size }

    // ---------- upravy uzivatele ----------
    private fun tweak(id: String, f: ContentValues.() -> Unit) {
        val w = db.writableDatabase
        w.execSQL("INSERT OR IGNORE INTO tweak(id) VALUES(?)", arrayOf(id))
        w.update("tweak", ContentValues().apply(f), "id=?", arrayOf(id))
        dirty(tweaks = true)
    }

    suspend fun setFav(id: String, on: Boolean) = io { tweak(id) { put("fav", on) } }
    suspend fun setHidden(id: String, on: Boolean) = io { tweak(id) { put("hidden", on) } }
    suspend fun rename(id: String, n: String) = io { tweak(id) { if (n.isBlank()) putNull("name") else put("name", n.trim()) } }
    /** null = automaticky, "" = bez programu, jinak rucne vybrany program */
    suspend fun setEpg(id: String, key: String?) = io { tweak(id) { if (key == null) putNull("epg") else put("epg", key) } }
    suspend fun setShift(id: String, min: Int) = io { tweak(id) { put("shift", min) } }

    // ---------- vyber, co se z ktereho zdroje zobrazi ----------
    suspend fun pickSources(): List<PickSrc> = io {
        val v = vis(); val tw = tweaks(); val by = base().groupBy { it.src.id }
        sourcesNow().filter { it.kind != Kind.XMLTV }.map { s ->
            val l = by[s.id].orEmpty(); val g = l.mapTo(HashSet()) { it.raw.group }
            PickSrc(s.id, s.title(), s.enabled, g.count { v.on(s.id, it) }, g.size, l.count { v.on(s.id, it.raw.group) && tw[it.id]?.hidden != true }, l.size, s.newGroups)
        }
    }

    /** Skupiny v poradi, jak je uzivatel seradil; ostatni v poradi ze zdroje. */
    suspend fun pickGroups(src: Long): List<PickGroup> = io {
        val v = vis(); val tw = tweaks()
        base().filter { it.src.id == src }.groupBy { it.raw.group }
            .map { (g, l) -> PickGroup(g, v.on(src, g), l.count { tw[it.id]?.hidden != true }, l.size) }.let { l -> val o = grpOrd(); l.sortedWith(compareBy { o[it.name] ?: Int.MAX_VALUE }) }
    }

    /** Posune skupinu o misto vedle skupiny, ktera je v tomto zdroji nad / pod ni. Poradi je spolecne pro vsechny zdroje. */
    suspend fun moveGroup(src: Long, name: String, d: Int) = io {
        val all = base(); val o = grpOrd()
        val global = all.mapTo(LinkedHashSet()) { it.raw.group }.toList().sortedWith(compareBy { o[it] ?: Int.MAX_VALUE })
        val here = all.filter { it.src.id == src }.mapTo(HashSet()) { it.raw.group }
        val local = global.filter { it in here }
        val n = local.getOrNull(local.indexOf(name) + d) ?: return@io
        val l = global.toMutableList(); l.remove(name); l.add(l.indexOf(n) + (if (d > 0) 1 else 0), name)
        saveGroupOrder(l); dirty(tweaks = true)
    }
    suspend fun sortGroupsAz() = io {
        val col = Collator.getInstance(Locale("cs"))
        saveGroupOrder(base().mapTo(LinkedHashSet()) { it.raw.group }.sortedWith { a, b -> col.compare(a, b) }); dirty(tweaks = true)
    }
    suspend fun resetGroupOrder() = io { db.writableDatabase.execSQL("DELETE FROM grpord"); dirty(tweaks = true) }

    suspend fun pickChannels(src: Long, g: String): List<PickCh> = io {
        val on = vis().on(src, g); val tw = tweaks()
        base().filter { it.src.id == src && it.raw.group == g }.map { PickCh(it.id, tw[it.id]?.name ?: it.raw.name, on && tw[it.id]?.hidden != true) }
    }

    private fun putVis(src: Long, g: String, on: Boolean) = db.writableDatabase.execSQL("INSERT OR REPLACE INTO grpvis VALUES(?,?,?)", arrayOf<Any>(src, g, if (on) 1 else 0))
    private fun putHidden(ids: List<String>, on: Boolean) {
        val w = db.writableDatabase
        for (id in ids) { w.execSQL("INSERT OR IGNORE INTO tweak(id) VALUES(?)", arrayOf(id)); w.execSQL("UPDATE tweak SET hidden=? WHERE id=?", arrayOf<Any>(if (on) 1 else 0, id)) }
    }
    private fun idsIn(src: Long, g: String) = base().filter { it.src.id == src && it.raw.group == g }.map { it.id }

    /** Zapne nebo vypne skupiny jednoho zdroje. Skupina, ve ktere je vsechno skryte, se zapne cela. */
    suspend fun setGroups(src: Long, names: List<String>, on: Boolean) = io {
        val tw = tweaks()
        val full = if (!on) emptyList() else base().filter { it.src.id == src }.groupBy { it.raw.group }.let { m ->
            names.flatMap { g -> m[g].orEmpty().map { it.id }.takeIf { l -> l.all { tw[it]?.hidden == true } }.orEmpty() } }
        db.writableDatabase.tx { for (g in names) putVis(src, g, on); putHidden(full, false) }
        dirty(tweaks = true)
    }

    /** Co delat se skupinami, ktere zdroj casem prida. Dnesni skupiny se tim nezmeni. */
    suspend fun setNewGroups(src: Long, on: Boolean) = io {
        val v = vis(); val g = base().filter { it.src.id == src }.mapTo(LinkedHashSet()) { it.raw.group }
        db.writableDatabase.tx { for (x in g) putVis(src, x, v.on(src, x)); mark(src) { put("newgrp", on) } }
    }

    suspend fun setChannelOn(src: Long, g: String, id: String, on: Boolean) = io {
        val all = idsIn(src, g); val was = vis().on(src, g); val tw = tweaks()
        db.writableDatabase.tx {
            if (on) {
                if (!was) putHidden(all - id, true)         // ze skryte skupiny se ukaze jen tenhle kanal
                putHidden(listOf(id), false); putVis(src, g, true)
            } else {
                putHidden(listOf(id), true)
                if (all.all { it == id || tw[it]?.hidden == true }) putVis(src, g, false)
            }
        }
        dirty(tweaks = true)
    }

    suspend fun setChannelsOn(src: Long, g: String, ids: List<String>, on: Boolean) = io {
        val all = idsIn(src, g); val was = vis().on(src, g); val tw = tweaks()
        db.writableDatabase.tx {
            if (on) { if (!was) putHidden(all - ids.toSet(), true); putHidden(ids, false); putVis(src, g, true) }
            else { putHidden(ids, true); val s = ids.toSet(); if (all.all { it in s || tw[it]?.hidden == true }) putVis(src, g, false) }
        }
        dirty(tweaks = true)
    }

    /** Ulozi cele poradi kanalu, jak je prave videt. */
    suspend fun saveOrder(ids: List<String>) = io {
        val w = db.writableDatabase
        w.tx {
            w.execSQL("UPDATE tweak SET ord=NULL")
            ids.forEachIndexed { i, id ->
                w.execSQL("INSERT OR IGNORE INTO tweak(id) VALUES(?)", arrayOf(id))
                w.execSQL("UPDATE tweak SET ord=? WHERE id=?", arrayOf<Any>(i, id))
            }
        }
        dirty(tweaks = true)
    }
    suspend fun resetOrder() = io { db.writableDatabase.execSQL("UPDATE tweak SET ord=NULL"); dirty(tweaks = true) }
}

package app.zivak.tv

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(AndroidJUnit4::class)
class ZdrojeTest {
    private val web = MockWebServer()
    private val now = System.currentTimeMillis() / 1000
    private var m3u = ""
    private var epgFail = false

    private fun xt(sec: Long, off: String = "+0000", add: Int = 0): String {
        val f = java.text.SimpleDateFormat("yyyyMMddHHmmss"); f.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return f.format(java.util.Date((sec + add) * 1000)) + " " + off
    }

    private fun epg(): String {
        val h = now / 3600 * 3600
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE tv SYSTEM \"xmltv.dtd\">\n<tv>")
        sb.append("<channel id=\"Prvni.test\"><display-name lang=\"cs\">První zkušební</display-name><icon src=\"x\"/></channel>")
        sb.append("<channel id=\"hory\"><display-name>Hory HD</display-name></channel><channel id=\"nikdo\"><display-name>Cizí</display-name></channel>")
        for (id in listOf("Prvni.test", "hory", "nikdo")) for (i in -3..30)
            sb.append("<programme start=\"${xt(h + i * 3600, "+0100", 3600)}\" stop=\"${xt(h + i * 3600 + 3600, "+0100", 3600)}\" channel=\"$id\"><title lang=\"en\">Show $i</title><title lang=\"cs\">Pořad $i &amp; spol.</title><desc>Popis $i</desc><category>x</category></programme>")
        return sb.append("</tv>").toString()
    }

    @Before fun up() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(r: RecordedRequest): MockResponse {
                val p = r.path!!
                val q = r.requestUrl!!
                return when {
                    p.startsWith("/a.m3u") -> MockResponse().setBody(m3u)
                    p.startsWith("/epg") || p.startsWith("/xmltv.php") -> if (epgFail) MockResponse().setResponseCode(500) else {
                        val b = ByteArrayOutputStream(); GZIPOutputStream(b).use { it.write(epg().toByteArray()) }
                        MockResponse().setBody(Buffer().write(b.toByteArray()))
                    }
                    p.startsWith("/player_api.php") -> MockResponse().setBody(when {
                        q.queryParameter("password") != "he slo&1" -> "{\"user_info\":{\"auth\":0}}"
                        q.queryParameter("action") == "get_live_categories" -> "[{\"category_id\":\"5\",\"category_name\":\"Sport\",\"parent_id\":0}]"
                        q.queryParameter("action") == "get_live_streams" -> "[{\"num\":1,\"name\":\"Hory\",\"stream_id\":77,\"stream_icon\":null,\"epg_channel_id\":null,\"category_id\":\"5\"},{\"name\":\"Bez\",\"stream_id\":\"78\",\"category_id\":9,\"epg_channel_id\":\"prvni.TEST\"}]"
                        else -> "{\"user_info\":{\"auth\":1,\"status\":\"Active\",\"exp_date\":\"1893456000\",\"max_connections\":\"2\"},\"server_info\":{}}"
                    })
                    p.startsWith("/html") -> MockResponse().setBody("<!DOCTYPE html><html>")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        web.start()
        m3u = "\uFEFF#EXTM3U x-tvg-url=\"${web.url("/epg.xml.gz")}\"\n" +
            "#EXTINF:-1 tvg-id=\"prvni.test\" tvg-logo=\"\" group-title=\"Zkušební, velké\",První, kanál HD\nhttp://s/1.m3u8\n" +
            "#EXTINF:-1 group-title=\"Příroda\" tvg-shift=\"1\",CZ: Hory FHD\n#EXTVLCOPT:http-user-agent=Moje UA\nhttp://s/2\n" +
            "#EXTINF:-1,Bez skupiny\n#EXTGRP:Extra\nhttp://s/3|User-Agent=A%20B&Referer=http%3A%2F%2Fr\n" +
            "#EXTINF:-1 group-title=\"Film\",Film\nhttp://s/movie/u/p/4.mkv\n"
    }
    @After fun down() { web.shutdown() }

    private fun repo(): Repo { val c = ApplicationProvider.getApplicationContext<android.content.Context>(); c.deleteDatabase("zivak.db"); c.deleteDatabase("epg.db"); return Repo(c) }

    @Test fun m3uAProgram() = runBlocking {
        val r = repo()
        val s = r.saveSource(Source(kind = Kind.M3U, url = web.url("/a.m3u").toString()))
        assertTrue(r.refresh(null, false, 12, 6, 3))
        val st = r.sources().single()
        assertEquals("", st.error); assertEquals("", st.epgError); assertEquals(3, st.count)
        val l = r.channels().channels
        assertEquals(listOf("První, kanál HD", "CZ: Hory FHD", "Bez skupiny"), l.map { it.name })
        assertEquals(listOf("Zkušební, velké", "Příroda", "Extra"), l.map { it.group })
        assertEquals("Moje UA", l[1].ua); assertEquals("A B", l[2].ua); assertEquals("http://r", l[2].referer); assertEquals("http://s/3", l[2].url)
        assertEquals("Pořad 0 & spol.", l[0].now!!.title); assertEquals("Pořad 1 & spol.", l[0].next!!.title)
        assertEquals("posun +1 h z playlistu", "Pořad -1 & spol.", l[1].now!!.title)
        assertNull(l[2].now)
        assertEquals("Popis 0", r.desc(l[0].id, l[0].now!!)); assertEquals("Popis -1", r.desc(l[1].id, l[1].now!!))
        assertTrue(r.guide(now, 24)[l[0].id]!!.size >= 24)
        assertEquals(3, r.epgChannels().size)
        assertFalse("nic se nestahuje znovu", r.refresh(null, false, 12, 6, 3))

        // upravy preziji obnovu
        r.setFav(l[0].id, true); r.rename(l[1].id, "Hory"); r.setHidden(l[2].id, true); r.saveOrder(listOf(l[1].id, l[0].id)); r.setShift(l[1].id, -60)
        epgFail = true
        r.refresh(null, true, 12, 6, 3)
        val l2 = r.channels().channels
        assertEquals(listOf("Hory", "První, kanál HD"), l2.map { it.name }); assertTrue(l2[1].fav); assertEquals(1, l2[0].num)
        assertEquals("stary program zustal", "Pořad 0 & spol.", l2[0].now!!.title)
        assertTrue(r.sources().single().epgError.contains("500"))
        epgFail = false

        // rucni prirazeni programu, ktery se puvodne neukladal
        val k = r.epgChannels().first { it.name == "Cizí" }.id
        r.setEpg(l[0].id, k); assertTrue(r.epg(l[0].id).isEmpty())
        r.refresh(r.epgSourceOf(k), true, 12, 6, 3); assertFalse(r.epg(l[0].id).isEmpty())
        r.setEpg(l[0].id, ""); assertNull(r.channels().channels[1].now)
        r.setEpg(l[0].id, null); assertNotNull(r.channels().channels[1].now)

        r.setGroups(s.id, listOf("Příroda"), false); assertEquals(1, r.channels().channels.size); assertEquals(3, r.channels(all = true).channels.size)
        r.deleteSource(s.id); assertEquals(0, r.channels(all = true).channels.size); assertEquals(0, r.epgChannels().size)
    }

    @Test fun xtream() = runBlocking {
        val r = repo()
        val bad = r.saveSource(Source(kind = Kind.XTREAM, url = web.url("/").toString(), user = "u", pass = "spatne"))
        r.refresh(null, false, 12, 6, 3)
        assertTrue(r.sources().single().error.contains("heslo"))
        r.deleteSource(bad.id)
        val full = web.url("/get.php").toString() + "?username=u&password=he%20slo%261&type=m3u_plus"
        val s = r.saveSource(Source(kind = Kind.XTREAM, url = full))
        assertEquals("he slo&1", s.pass)
        r.refresh(null, false, 12, 6, 3)
        val st = r.sources().single(); assertEquals("", st.error); assertTrue(st.info, st.info.contains("2030"))
        val l = r.channels().channels
        assertEquals(listOf("Sport", "Ostatní"), l.map { it.group })
        assertTrue(l[0].url.endsWith("/live/u/he%20slo%261/77.m3u8"))
        assertEquals("Pořad 0 & spol.", l[0].now!!.title); assertEquals("Pořad 0 & spol.", l[1].now!!.title)
    }

    @Test fun prirazeniProgramu() = runBlocking {
        val r = repo()
        // program driv nez playlist: po pridani playlistu se musi projit znovu
        val e1 = r.saveSource(Source(kind = Kind.XMLTV, url = web.url("/epg1").toString())); r.refresh(null, false, 12, 6, 3)
        val bare = m3u.substringAfter("\n")
        m3u = "#EXTM3U\n$bare"
        val a = r.saveSource(Source(url = web.url("/a.m3u?1").toString())); val b = r.saveSource(Source(url = web.url("/a.m3u?2").toString()))
        r.refresh(null, false, 12, 6, 3)
        suspend fun maProgram(id: Long) = r.channels(all = true).channels.filter { it.id.startsWith("$id:") }.count { it.now != null }
        assertEquals(2, maProgram(a.id)); assertEquals(2, maProgram(b.id))
        r.saveSource(r.sources().first { it.id == e1.id }.copy(targets = "${b.id}"))
        assertEquals("jen pro druhy playlist", 0, maProgram(a.id)); assertEquals(2, maProgram(b.id))
        assertFalse("zmena prirazeni nic nestahuje", r.refresh(null, false, 12, 6, 3))
        // prirazeny program ma prednost pred obecnym
        val e2 = r.saveSource(Source(kind = Kind.XMLTV, url = web.url("/epg2").toString(), shiftMin = 60)); r.refresh(null, false, 12, 6, 3)
        assertEquals(2, maProgram(a.id))
        assertEquals("Pořad -1 & spol.", r.channels().channels.first { it.id.startsWith("${a.id}:") }.now!!.title)
        assertEquals("Pořad 0 & spol.", r.channels().channels.first { it.id.startsWith("${b.id}:") }.now!!.title)
        r.deleteSource(b.id); assertEquals("", r.sources().first { it.id == e1.id }.targets); r.deleteSource(e2.id); assertEquals(2, maProgram(a.id))
    }

    @Test fun prechodZeStareDatabaze() = runBlocking {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>(); c.deleteDatabase("zivak.db"); c.deleteDatabase("epg.db")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(c.getDatabasePath("zivak.db").also { it.parentFile!!.mkdirs() }, null).use { d ->
            d.execSQL("CREATE TABLE source(id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT, name TEXT, url TEXT, file TEXT, user TEXT, pass TEXT, ts INTEGER, epgurl TEXT, epgauto TEXT, shift INTEGER, enabled INTEGER, lastlist INTEGER, lastepg INTEGER, lasttry INTEGER, cnt INTEGER, err TEXT, epgerr TEXT, info TEXT)")
            d.execSQL("INSERT INTO source(kind,name,url,enabled) VALUES('M3U','Stary','http://x/a',1)"); d.version = 1
            d.execSQL("CREATE TABLE channel(src INTEGER, key TEXT, pos INTEGER, name TEXT, logo TEXT, grp TEXT, tvgid TEXT, url TEXT, ua TEXT, ref TEXT, shift INTEGER, PRIMARY KEY(src, key))")
            d.execSQL("CREATE TABLE tweak(id TEXT PRIMARY KEY, fav INTEGER DEFAULT 0, hidden INTEGER DEFAULT 0, name TEXT, epg TEXT, shift INTEGER DEFAULT 0, ord INTEGER)")
            d.execSQL("CREATE TABLE hiddengroup(grp TEXT PRIMARY KEY)"); d.execSQL("INSERT INTO hiddengroup VALUES('A')")
            for ((k, g) in listOf("1" to "A", "2" to "B")) d.execSQL("INSERT INTO channel VALUES(1,'$k',0,'K$k','','$g','','http://x/$k','','',0)")
        }
        val r = Repo(c); val s = r.sources().single(); assertEquals("Stary", s.name); assertEquals("", s.targets); assertTrue(s.newGroups)
        assertEquals("skryta skupina zustala skryta", listOf("K2"), r.channels().channels.map { it.name })
    }

    @Test fun coZobrazit() = runBlocking {
        val r = repo()
        m3u = "#EXTM3U\n" + listOf("Sport" to 3, "Film" to 2, "Hudba" to 1).joinToString("") { (g, n) -> (1..n).joinToString("") { "#EXTINF:-1 group-title=\"$g\",$g $it\nhttp://s/$g/$it\n" } }
        val a = r.saveSource(Source(url = web.url("/a.m3u?1").toString())).id; val b = r.saveSource(Source(url = web.url("/a.m3u?2").toString())).id
        r.refresh(null, false, 12, 6, 3)
        suspend fun vidim(id: Long) = r.channels().channels.filter { it.id.startsWith("$id:") }.map { it.name }
        // skryti ve zdroji A se netyka zdroje B
        r.setGroups(a, listOf("Sport"), false)
        assertEquals(listOf("Film 1", "Film 2", "Hudba 1"), vidim(a)); assertEquals(6, vidim(b).size)
        // skryt vse + zapnout jednu: nova skupina ze zdroje zustane skryta, v B se ukaze
        r.setGroups(a, r.pickGroups(a).map { it.name }, false); r.setNewGroups(a, false); r.setGroups(a, listOf("Film"), true)
        m3u += "#EXTINF:-1 group-title=\"Nova\",Nova 1\nhttp://s/n/1\n"
        r.refresh(null, true, 12, 6, 3)
        assertEquals(listOf("Film 1", "Film 2"), vidim(a)); assertEquals(7, vidim(b).size)
        assertEquals("zapnute jsou prvni", "Film", r.pickGroups(a).first().name)
        // zapnuti voleb "nove" nezmeni dnesni skupiny
        r.setNewGroups(a, true); assertEquals(2, vidim(a).size)
        // jeden kanal ze skryte skupiny
        val sp = r.pickChannels(a, "Sport"); assertTrue(sp.none { it.on })
        r.setChannelOn(a, "Sport", sp[1].id, true)
        assertEquals(listOf("Sport 2", "Film 1", "Film 2"), vidim(a)); assertEquals(1, r.pickGroups(a).first { it.name == "Sport" }.visible)
        // vypnuti posledniho kanalu vypne skupinu, jeji zapnuti ukaze vsechny
        r.setChannelOn(a, "Sport", sp[1].id, false); assertFalse(r.pickGroups(a).first { it.name == "Sport" }.on)
        r.setGroups(a, listOf("Sport"), true); assertEquals(5, vidim(a).size)
        r.setChannelsOn(a, "Sport", sp.take(2).map { it.id }, false); assertEquals(listOf("Sport 3", "Film 1", "Film 2"), vidim(a))
        val o = r.pickSources().first { it.id == a }; assertEquals(2, o.groupsOn); assertEquals(4, o.groups); assertEquals(3, o.chOn); assertEquals(7, o.ch)
        // prejmenovani zdroje volbu nezmeni
        r.setNewGroups(a, false); r.saveSource(r.sources().first { it.id == a }.copy(name = "Doma")); assertFalse(r.sources().first { it.id == a }.newGroups); assertEquals(3, vidim(a).size)
    }

    @Test fun chyby() = runBlocking {
        val r = repo()
        for (u in listOf("/html", "/nic")) r.saveSource(Source(url = web.url(u).toString()))
        r.saveSource(Source(url = "http://neexistuje.invalid/x")); r.saveSource(Source(url = "nesmysl adresa"))
        r.refresh(null, false, 12, 6, 3)
        r.sources().forEach { android.util.Log.i("ZKOUSKA", "CHYBA: " + it.error); assertTrue(it.error.isNotEmpty()); assertFalse(it.error.contains("invalid")) }
    }

    @Test fun zaznamBezAdres() {
        val t = Log.redact("IOException: unexpected end of stream on http://muj.server.cz:8080/live/jmeno/heslo/1.ts failed to connect to muj.server.cz/1.2.3.4 (port 80) Unable to resolve host \"muj.server.cz\": username=a&password=b")
        android.util.Log.i("ZKOUSKA", t)
        for (x in listOf("muj.server", "jmeno", "heslo", "1.2.3.4", "password=b")) assertFalse(x, t.contains(x))
    }

    @Test fun casy() {
        assertEquals(Xmltv.time("20261218200000 +0100"), Xmltv.time("20261218190000")); assertEquals(0L, Xmltv.time("x")); assertEquals(Xmltv.time("202612181900"), Xmltv.time("20261218190000 +0000"))
    }

    @Test fun velkyProgram() {
        // 30 MB XMLTV vyrabene za behu: overi, ze se nic nedrzi v pameti
        val one = "<programme start=\"${xt(now)}\" stop=\"${xt(now + 60)}\" channel=\"c\"><title>T</title><desc>${"lorem ipsum ".repeat(40)}</desc></programme>".toByteArray()
        val total = 30_000_000 / one.size
        val src = object : java.io.InputStream() {
            var n = -1; var buf = "<tv>".toByteArray(); var p = 0
            override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
            override fun read(b: ByteArray, o: Int, l: Int): Int {
                if (p >= buf.size) { n++; p = 0; buf = if (n < total) one else if (n == total) "</tv>".toByteArray() else return -1 }
                val k = minOf(l, buf.size - p); System.arraycopy(buf, p, b, o, k); p += k; return k
            }
        }
        var c = 0; val t = System.currentTimeMillis()
        Xmltv.parse(src, now - 100, now + 100, object : Xmltv.Sink { override fun channel(id: String, name: String) {}; override fun wanted(id: String) = true; override fun programme(id: String, p: Prog) { c++ } })
        android.util.Log.i("ZKOUSKA", "30 MB: $c poradu za ${System.currentTimeMillis() - t} ms"); assertEquals(total, c)
    }
}

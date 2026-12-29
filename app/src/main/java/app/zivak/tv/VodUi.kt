package app.zivak.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private val VodBg = Color(0xFF10141B)

internal fun hms(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60) else "%d:%02d".format(t / 60, t % 60)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(text: String, selected: Boolean = false, modifier: Modifier = Modifier, fr: FocusRequester? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Text(text, color = if (selected) Accent else Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = modifier.clip(RoundedCornerShape(10.dp))
            .background(if (f) Color(0x883A4658) else Color(0x22FFFFFF))
            .border(if (f) 2.dp else 0.dp, if (f) Accent else Color.Transparent, RoundedCornerShape(10.dp))
            .then(if (fr != null) Modifier.focusRequester(fr) else Modifier)
            .onFocusChanged { f = it.isFocused }
            .combinedClickable(onLongClick = onLong, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp))
}

@Composable
internal fun VodScreen(m: Model) {
    if (m.vodNow != null) { VodPlayerOverlay(m); return }
    val gridState = rememberLazyGridState()
    val firstFr = remember { FocusRequester() }
    val src = m.vodSrc
    LaunchedEffect(m.vodCats.size, m.vodTab, m.vodSrcId) { delay(120); try { firstFr.requestFocus() } catch (_: Exception) {} }
    Column(Modifier.fillMaxSize().background(VodBg).padding(horizontal = 24.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val topDet = m.vodDetail
            val topSer = m.vodSeries
            if (topDet != null || topSer != null) {
                Chip("‹ Zpět") { m.vodBack() }
                Text((topDet?.name ?: topSer?.name).orEmpty(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
                Chip(if (topDet != null) "Oblíbené, ke shlédnutí…" else "Seriál: oblíbené, shlédnuto…") { m.dialog = Dlg.VodItemMenu((topDet ?: topSer)!!) }
            } else {
                Text("Filmy a seriály", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp))
                Chip("Filmy", m.vodTab == 0) { m.chooseVodTab(0) }
                Chip("Seriály", m.vodTab == 1) { m.chooseVodTab(1) }
                Chip("Hledat…") { m.dialog = Dlg.VodSearch }
                if (m.vodSources.size > 1) Chip("Zdroj: ${src?.title() ?: ""}") { m.cycleVodSource() }
                Spacer(Modifier.weight(1f))
            }
            Chip("Zavřít") { m.closeVod() }
        }
        Spacer(Modifier.height(10.dp))
        if (m.vodBusy) Text("Načítám ze serveru...", color = Dim, fontSize = 15.sp)
        else if (m.vodErr.isNotEmpty()) Text(m.vodErr, color = Accent, fontSize = 15.sp)
        else if (m.vodDetail == null && m.vodSeries == null) Text("Držet OK na filmu nebo seriálu: oblíbené, ke shlédnutí, shlédnuto", color = Color(0xFF6C7482), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        val ser = m.vodSeries
        val det = m.vodDetail
        if (det != null) Detail(m, det)
        else if (ser != null) Episodes(m, ser)
        else Row(Modifier.fillMaxSize()) {
            val uniqCats = remember(m.vodCats) { m.vodCats.distinctBy { it.id } }
            val uniqItems = remember(m.vodItems) { m.vodItems.distinctBy { "${it.src}|${it.series}|${it.id}" } }
            LazyColumn(Modifier.width(250.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item { Chip("Naposledy sledované", m.vodCat == "#r", Modifier.fillMaxWidth(), firstFr) { m.pickVodCat("#r") } }
                item { Chip("★ Oblíbené", m.vodCat == "#f", Modifier.fillMaxWidth()) { m.pickVodCat("#f") } }
                item { Chip("Ke shlédnutí", m.vodCat == "#l", Modifier.fillMaxWidth()) { m.pickVodCat("#l") } }
                item { Chip("✓ Shlédnuto", m.vodCat == "#v", Modifier.fillMaxWidth()) { m.pickVodCat("#v") } }
                if (m.vodSearch.isNotEmpty()) item { Chip("Hledání: ${m.vodSearch}", m.vodCat == "#s", Modifier.fillMaxWidth()) { m.runVodSearch(m.vodSearch) } }
                items(uniqCats, key = { it.id }) { c -> Chip(c.name, m.vodCat == c.id, Modifier.fillMaxWidth()) { m.pickVodCat(c.id) } }
            }
            Spacer(Modifier.width(16.dp))
            if (m.vodItems.isEmpty() && !m.vodBusy && m.vodErr.isEmpty())
                Text(if (m.vodCat == "#r") "Tady se objeví, co jsi naposledy pustil. Vyber vlevo kategorii." else "", color = Dim, fontSize = 17.sp)
            LazyVerticalGrid(GridCells.Adaptive(138.dp), Modifier.fillMaxSize(), state = gridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(uniqItems, key = { "${it.src}|${it.series}|${it.id}" }) { it -> Poster(m, it) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Poster(m: Model, it: Xtream.VodItem) {
    var f by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.clip(shape)
        .background(if (f) Color(0x883A4658) else Color(0x22FFFFFF))
        .border(if (f) 2.dp else 0.dp, if (f) Accent else Color.Transparent, shape)
        .onFocusChanged { f = it.isFocused }
        .combinedClickable(onLongClick = { m.dialog = Dlg.VodItemMenu(it) }, onClick = { m.openVodItem(it) }).padding(5.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(Color(0xFF222A36)), contentAlignment = Alignment.Center) {
            Text(it.name.take(2).uppercase(), color = Dim, fontSize = 28.sp)
            if (it.poster.isNotEmpty()) AsyncImage(model = it.poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.TopStart).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (m.vodHas(0, it)) Badge("★")
                if (m.vodHas(2, it)) Badge("✓")
                if (m.vodHas(1, it)) Badge("později")
            }
        }
        Text(it.name, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Badge(t: String) {
    Text(t, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xCC000000)).padding(horizontal = 5.dp, vertical = 1.dp))
}

private fun metaLine(i: Xtream.VodInfo, rate: String): String {
    val parts = mutableListOf<String>()
    if (i.year.isNotBlank()) parts += i.year.let { y -> Regex("(\\d{4})-(\\d{2})-(\\d{2})").matchEntire(y)?.destructured?.let { (a, b, c) -> if (c == "01" && b == "01") a else "${c.trimStart('0')}. ${b.trimStart('0')}. $a" } ?: y }
    if (i.genre.isNotBlank()) parts += i.genre
    if (i.duration.isNotBlank()) parts += i.duration.let { d ->
        val t = Regex("(\\d+):(\\d{2}):\\d{2}").matchEntire(d)
        if (t != null) { val h = t.groupValues[1].toInt(); val mi = t.groupValues[2].toInt(); if (h > 0) "$h h $mi min" else "$mi min" }
        else if (d.all { it.isDigit() }) "$d min" else d }
    if (i.country.isNotBlank()) parts += i.country
    val r = i.rating.ifBlank { rate }
    if (r.isNotBlank()) parts += "hodnocení $r"
    return parts.joinToString("   ·   ")
}

/** Detail filmu: plakat a popis tak, jak je poslal server. */
@Composable
private fun Detail(m: Model, d: Xtream.VodItem) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(d.id) { delay(150); try { fr.requestFocus() } catch (_: Exception) {} }
    val info = m.vodInfo
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF222A36)), contentAlignment = Alignment.Center) {
            Text(d.name.take(2).uppercase(), color = Dim, fontSize = 36.sp)
            val pic = d.poster.ifEmpty { info?.cover.orEmpty() }
            if (pic.isNotEmpty()) AsyncImage(model = pic, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).padding(start = 24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                if (info != null) metaLine(info, d.rating).takeIf { it.isNotEmpty() }?.let { Text(it, color = Accent, fontSize = 13.sp, modifier = Modifier.padding(top = 0.dp)) }
                Spacer(Modifier.height(8.dp))
                when {
                    m.vodInfoBusy || info == null -> Text("Načítám popis ze serveru...", color = Dim, fontSize = 13.sp)
                    else -> {
                        if (info.director.isNotBlank()) Text("Režie: ${info.director}", color = Color(0xFFC9D1DC), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (info.cast.isNotBlank()) Text("Hrají: ${info.cast}", color = Color(0xFFC9D1DC), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        if (info.tech.isNotBlank()) Text("Soubor: ${info.tech}", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        Text(info.plot.ifBlank { "Server k tomuto filmu neposlal žádný popis." }, color = if (info.plot.isBlank()) Dim else Color(0xFFDDE2EA), fontSize = 14.sp,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val pos = m.vodWatchedPos(d)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip(if (pos > 30_000) "▶ Pokračovat / přehrát" else "▶ Přehrát", fr = fr) { m.playVodDetail(d) }
            }
        }
    }
}

@Composable
private fun Episodes(m: Model, ser: Xtream.VodItem) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(m.vodEps.size) { delay(120); try { fr.requestFocus() } catch (_: Exception) {} }
    Spacer(Modifier.height(8.dp))
    val inf = m.vodInfo
    if (inf != null && !inf.isEmpty()) Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        metaLine(inf, ser.rating).takeIf { it.isNotEmpty() }?.let { Text(it, color = Accent, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (inf.cast.isNotBlank()) Text("Hrají: ${inf.cast}", color = Color(0xFFC9D1DC), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (inf.plot.isNotBlank()) Text(inf.plot, color = Color(0xFFDDE2EA), fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
    val seasons = m.vodEps.groupBy { it.season }
    var firstDone = false
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        seasons.forEach { (s, eps) ->
            item(key = "s$s") { Text(if (s == 0) "Speciály" else "Sezóna $s", color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
            items(eps, key = { "e" + it.id }) { e ->
                val isFirst = !firstDone && eps.first() === e && seasons.keys.first() == s
                if (isFirst) firstDone = true
                val key = "${ser.src}|s|e${e.id}"
                val seen = key in m.vodEpSeen
                Chip("%d. %s%s".format(e.num, e.title.ifBlank { "Epizoda ${e.num}" }, if (seen) "   ✓ shlédnuto" else if (m.vodWatched(key)) "   ▶ rozkoukáno" else ""),
                    false, Modifier.fillMaxWidth(), if (isFirst) fr else null, onLong = { m.vodToggleEpSeen(key) }) { m.openVodEpisode(e) }
            }
        }
    }
}

@Composable
private fun VodPlayerOverlay(m: Model) {
    val n = m.vodNow ?: return
    LaunchedEffect(m.vodOverlayTick) { delay(5000); m.vodOverlay = false }
    val show = m.vodOverlay || m.paused || m.playError.isNotEmpty()
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        // dva prsty: priblizeni obrazu, pomer stran zustava (stejne jako u zive televize)
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var last = 0f; var pinched = false
            do {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val pts = ev.changes.filter { it.pressed }
                if (pts.size >= 2) {
                    val dist = (pts[0].position - pts[1].position).getDistance()
                    if (last > 0f && dist > 0f) m.pinch(dist / last)
                    last = dist; pinched = true
                    ev.changes.forEach { it.consume() }
                } else last = 0f
            } while (ev.changes.any { it.pressed })
            if (pinched) m.pinchEnd()
        }
    }.pointerInput(Unit) { detectTapGestures(onDoubleTap = { m.toggleZoom() }, onTap = { if (m.vodOverlay) m.vodOverlay = false else m.showVodOverlay() }) }) {
        if (m.playError.isNotEmpty()) Text(m.playError, color = Color.White, fontSize = 20.sp,
            modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0xCC000000)).padding(18.dp))
        if (show) {
            Text(n.title, color = Color.White, fontSize = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 28.dp, vertical = 14.dp))
            if (m.vodAudio.isNotEmpty()) Text(m.vodAudio, color = if (m.vodAudio.contains("nepřehraje") || m.vodAudio.contains("žádnou")) Accent else Dim, fontSize = 14.sp, maxLines = 2,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 56.dp, start = 28.dp, end = 28.dp))
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xBB000000)).padding(horizontal = 28.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(hms(m.vodPos), color = Color.White, fontSize = 16.sp)
                    Box(Modifier.weight(1f).padding(horizontal = 12.dp).height(26.dp).pointerInput(Unit) {
                        detectTapGestures { o -> m.vodSeekTo(o.x / size.width) }
                    }, contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF)))
                        val frac = if (m.vodDur > 0) (m.vodPos.toFloat() / m.vodDur).coerceIn(0f, 1f) else 0f
                        Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Accent))
                    }
                    Text(if (m.vodDur > 0) hms(m.vodDur) else "--:--", color = Color.White, fontSize = 16.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TouchBtn("−10 s") { m.vodSeek(-10_000) }
                    TouchBtn(if (m.paused) "▶ Přehrát" else "❚❚ Pauza") { m.vodTogglePause() }
                    TouchBtn("+10 s") { m.vodSeek(10_000) }
                    TouchBtn("Obraz") { m.cycleZoom() }
                    TouchBtn("Zvuk") { m.dialog = Dlg.Audio }
                    TouchBtn("Titulky") { m.dialog = Dlg.Subs }
                    TouchBtn("Info") { m.dialog = Dlg.FileInfo }
                    Spacer(Modifier.weight(1f))
                    Text("◀ ▶ ±10 s   ▲ ▼ ±1 min   OK pauza   držet OK = zvuk, titulky, obraz, info", color = Dim, fontSize = 13.sp, maxLines = 1)
                    TouchBtn("Zavřít") { m.vodBack() }
                }
            }
        }
    }
}

/** tlacitko jen pro dotyk: nebere fokus, aby dalkove sipky porad previjely */
@Composable
private fun TouchBtn(text: String, onClick: () -> Unit) {
    Text(text, color = Color.White, fontSize = 15.sp, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x33FFFFFF)).pointerInput(Unit) { detectTapGestures { onClick() } }.padding(horizontal = 12.dp, vertical = 7.dp))
}

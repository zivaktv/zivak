package app.zivak.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.Color as AColor
import android.view.View
import androidx.media3.common.text.Cue
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlin.math.sqrt
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput

internal val Accent = Color(0xFFFFB84D)
internal val Dim = Color(0xFFB0B7C3)
private val RowBg = Color(0x331F2733)
private val Panel = Color(0xFF12141F)

private val fmt = SimpleDateFormat("HH:mm", Locale("cs"))
internal fun hm(sec: Long) = fmt.format(Date(sec * 1000))
private val fmtDay = SimpleDateFormat("EEE HH:mm", Locale("cs"))
private val fmtDate = SimpleDateFormat("EEEE d. M.", Locale("cs"))
private val fmtChip = SimpleDateFormat("EEE d. M.", Locale("cs"))
private fun sameDay(a: Long, b: Long) = SimpleDateFormat("yyyyMMdd", Locale.US).let { it.format(Date(a * 1000)) == it.format(Date(b * 1000)) }
private fun dayTime(sec: Long, now: Long) = if (sameDay(sec, now)) hm(sec) else fmtDay.format(Date(sec * 1000))

@Composable
fun Root(m: Model) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, FONT_SCALE[m.fontIdx.coerceIn(0, 3)])) { RootInner(m) }
}

@Composable
private fun RootInner(m: Model) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val guide = m.mode == Mode.GUIDE
        if (guide) Box(Modifier.fillMaxSize().background(Panel))
        val pv = remember { arrayOfNulls<PlayerView>(1) }
        if (!guide && m.zoom == 2) LaunchedEffect(Unit) { watchBars(m, pv) }
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val ar = if (m.vidW > 0 && m.vidH > 0) m.vidW.toFloat() / m.vidH else 0f
        val sw = maxWidth.value; val sh = maxHeight.value
        val fw = if (ar > 0f) minOf(sw, sh * ar) else sw; val fh = if (ar > 0f) fw / ar else sh
        val frame: Pair<Dp, Dp>? = if (guide || ar <= 0f || m.zoom == 0 || m.zoom == 3) null else when (m.zoom) {
            1 -> {   // napul: sirka se vyplni, polovina rozdilu je orez a polovina roztazeni (stejny podil na obou)
                val r = (sw / fw).coerceIn(1f, 1.6f)
                if (r < 1.02f) null else (fw * r).dp to (fh * sqrt(r)).dp
            }
            2 -> {   // obraz v presnem pomeru stran, zvetseny tak, aby pruhy z vysilani zmizely, ale nic z obrazu
                val cw = fw * (1f - 2f * m.barH); val ch = fh * (1f - 2f * m.barV)
                val s = minOf(sw / cw, sh / ch).coerceIn(1f, 1.6f)
                (fw * s).dp to (fh * s).dp
            }
            else -> (fw * m.pz).dp to (fh * m.pz).dp   // vlastni priblizeni prsty, pomer stran zustava
        }
        m.curScale = if (frame != null && fh > 0f) frame.second.value / fh else if (m.zoom == 3) 1.25f else 1f
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    pv[0] = this
                    useController = false
                    player = m.player
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    isFocusable = false
                    isFocusableInTouchMode = false
                    keepScreenOn = true
                    subtitleView?.visibility = View.GONE      // titulky kresli vlastni vrstva nize (vyska, barva, pozadi z nastaveni)
                }
            },
            update = {
                it.player = m.player
                it.resizeMode = if (guide) AspectRatioFrameLayout.RESIZE_MODE_FIT else when {
                    m.zoom == 3 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    frame != null -> AspectRatioFrameLayout.RESIZE_MODE_FILL      // okno uz ma presny pomer stran
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT }
            },
            modifier = if (guide) Modifier.align(Alignment.TopEnd).padding(24.dp).size(384.dp, 216.dp).background(Color.Black)
            else if (frame != null) Modifier.align(Alignment.Center).requiredSize(frame.first, frame.second)
            else Modifier.fillMaxSize(),
        )
        }

        if (!guide) AndroidView(
            factory = { ctx -> SubtitleView(ctx).apply { isFocusable = false; setApplyEmbeddedStyles(false); setApplyEmbeddedFontSizes(false) } },
            update = { sv ->
                val bg = m.subBgInt()
                val edge = if (AColor.alpha(bg) < 0x40) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE
                sv.setStyle(CaptionStyleCompat(m.subColorInt(), bg, AColor.TRANSPARENT, edge, AColor.BLACK, null))
                sv.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * SUB_SIZE[m.subSize.coerceIn(0, SUB_SIZE.size - 1)])
                val ln = SUB_LINE[m.subPos.coerceIn(0, SUB_LINE.size - 1)]
                sv.setCues(m.subCues.map { c ->
                    if (c.bitmap != null) c
                    else c.buildUpon().setLine(ln, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_END).build()
                })
            },
            modifier = Modifier.fillMaxSize(),
        )

        // dotyk (telefon): klepnuti = seznam kanalu, podrzeni = nabidka
        if (m.mode == Mode.PLAY) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            // dva prsty: prirozene priblizeni obrazu (pomer stran zustava)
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
        }.pointerInput(Unit) {
            detectTapGestures(
                onLongPress = { m.dialog = Dlg.Quick },
                onDoubleTap = { if (m.channels.isNotEmpty()) m.toggleZoom() },
                // prvni klepnuti ukaze info listu, druhe (kdyz je videt) otevre seznam kanalu
                onTap = { if (m.sleepDone) m.wake() else if (m.sources.isEmpty()) m.dialog = Dlg.Welcome else if (m.overlay) m.openList() else m.ping() })
        })

        LaunchedEffect(m.overlayTick) {
            if (m.overlay) { delay(if (m.showDetail) 12000 else 5000); m.overlay = false; m.showDetail = false }
        }

        LaunchedEffect(m.showDetail) { while (m.showDetail) { m.refreshStreamInfo(); delay(1500) } }
        if (m.mode == Mode.PLAY && (m.overlay || m.clockAlways)) TvSmaller { ClockBox(m, Modifier.align(Alignment.TopStart)) }
        if (m.mode == Mode.PLAY && m.overlay) TvSmaller { InfoOverlay(m) }
        if (m.mode == Mode.PLAY && m.playError.isNotEmpty()) Banner(m.playError, Modifier.align(Alignment.Center))
        if (m.channels.isEmpty() && m.status.isNotEmpty() && m.busy.isEmpty() && m.dialog == null && m.mode == Mode.PLAY) Banner(m.status, Modifier.align(Alignment.Center))
        if (m.digits.isNotEmpty()) Text(m.digits, color = Accent, fontSize = 54.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(horizontal = 22.dp, vertical = 8.dp))
        if (m.message.isNotEmpty()) Banner(m.message, Modifier.align(Alignment.BottomCenter).padding(40.dp))
        if (m.busy.isNotEmpty() && m.mode != Mode.GUIDE) Text(m.busy, color = Color.White, fontSize = 15.sp, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomStart).padding(24.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xCC000000)).padding(horizontal = 14.dp, vertical = 8.dp))
        if (m.sleepEnd > 0 && m.sleepProg == 0f) {
            val left = ((m.sleepEnd - m.sleepNow) / 60 + 1).coerceAtLeast(1)
            Text("Usínám za $left min", color = Accent, fontSize = 16.sp, modifier = Modifier.align(Alignment.TopEnd).padding(24.dp))
        }
        when (m.mode) {
            Mode.LIST -> ChannelList(m)
            Mode.SETTINGS -> SettingsScreen(m)
            Mode.GUIDE -> GuideScreen(m)
            Mode.VOD -> VodScreen(m)
            else -> {}
        }
        m.dialog?.let { Dialogs(m, it) }

        // usinani: stmivani a ztiseni, po dokonceni cerna obrazovka
        if (m.sleepProg > 0f || m.sleepDone) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (m.sleepDone) 1f else (m.sleepProg * 0.9f))))
        if (m.sleepFading() && !m.sleepDone) Text("Usínám... Ještě koukáš? Stiskni libovolné tlačítko", color = Color.White, fontSize = 20.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(16.dp))
        if (m.sleepDone) Text("Dobrou noc. Stiskni libovolné tlačítko.", color = Color(0xFF3A4150), fontSize = 16.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(48.dp))
    }
}

/** na televizi (bez dotykove obrazovky) jsou info lista a hodiny zbytecne velke: zmensi se na asi 70 % */
@Composable
private fun TvSmaller(content: @Composable () -> Unit) {
    val touch = LocalContext.current.packageManager.hasSystemFeature("android.hardware.touchscreen")
    if (touch) content()
    else { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density * 0.7f, d.fontScale)) { content() } }
}

@Composable
private fun Banner(text: String, modifier: Modifier) {
    Text(text, color = Color.White, fontSize = 20.sp,
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCC000000)).padding(20.dp))
}

// ---------- hodiny v levem hornim rohu: cas, od - do, zbyva ----------
@Composable
private fun ClockBox(m: Model, modifier: Modifier) {
    val now = m.nowSec
    val p = m.current?.now
    Column(modifier.padding(32.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(hm(now), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (p != null && now < p.stop) {
            Text("${hm(p.start)} - ${hm(p.stop)}", color = Dim, fontSize = 18.sp)
            val left = ((p.stop - now) + 59) / 60
            Text("zbývá ${if (left >= 60) "${left / 60} h ${left % 60} min" else "$left min"}", color = Accent, fontSize = 18.sp)
        }
    }
}

// ---------- overlay prehravace ----------
@Composable
private fun InfoOverlay(m: Model) {
    val c = m.current ?: return
    val p = c.now
    Box(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF101218).copy(alpha = ALPHA_VAL[m.alphaIdx.coerceIn(0, 3)])).padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${c.num}", color = Dim, fontSize = 22.sp, modifier = Modifier.padding(end = 14.dp))
                Text(c.name, color = Accent, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (m.paused) Text("II  ", color = Color.White, fontSize = 22.sp)
                Text("i", color = Dim, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(p?.title ?: "Bez programu", color = Color.White, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val badge = remember(m.nowSec, c.id, m.paused) { m.badges() }
            if (badge.isNotEmpty()) Text(badge, color = Accent, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            if (p != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(hm(p.start), color = Dim, fontSize = 16.sp)
                    Box(Modifier.padding(horizontal = 12.dp).weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF))) {
                        Box(Modifier.fillMaxWidth(p.progress(m.nowSec)).height(5.dp).background(Accent))
                    }
                    Text(hm(p.stop), color = Dim, fontSize = 16.sp)
                }
            }
            c.next?.let {
                Spacer(Modifier.height(8.dp))
                Text("Potom ${hm(it.start)}  ${it.title}", color = Dim, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (m.showDetail) {
                val d = m.detail?.desc.orEmpty()
                Spacer(Modifier.height(10.dp))
                Text(if (d.isNotEmpty()) d else "Popis pořadu není k dispozici.", color = Color(0xFFDDE2EA), fontSize = 17.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                if (m.streamInfo.isNotEmpty()) Text(m.streamInfo, color = Accent, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
            }
            Text("Vpravo = program kanálu   Seznam = mřížka programu", color = Color(0xFF6C7482), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

// ---------- uzky panel vpravo: zbytek obrazovky je zivy obraz, prehravani bezi dal ----------
private val PanelW = 440.dp

@Composable
private fun SidePanel(m: Model, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxSize().then(modifier)) {
        Spacer(Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) { detectTapGestures { m.closeList() } })
        Column(Modifier.width(PanelW).fillMaxHeight().background(Panel.copy(alpha = ALPHA_VAL[m.alphaIdx.coerceIn(0, 3)])).padding(horizontal = 14.dp, vertical = 18.dp)) {
            content()
        }
    }
}

@Composable
private fun ChannelList(m: Model) {
    val groupNames = remember(m.groups, m.channels) { m.groupNames() }
    val shown = remember(m.channels, m.groupIdx, m.search, m.groups, m.recentIds) { m.shownChannels() }
    var target by remember { mutableStateOf(m.focusId ?: m.current?.id) }
    val fr = remember { FocusRequester() }
    val sfr = remember { FocusRequester() }
    var searchFocused by remember { mutableStateOf(false) }
    var btnRow by remember { mutableStateOf(false) }
    val tvOnly = !LocalContext.current.packageManager.hasSystemFeature("android.hardware.touchscreen")
    var editing by remember { mutableStateOf(!tvOnly) }
    LaunchedEffect(editing) { if (editing && tvOnly) { delay(60); try { sfr.requestFocus() } catch (_: Exception) {} } }
    val state = rememberLazyListState()
    var firstRun by remember { mutableStateOf(true) }

    LaunchedEffect(m.groupIdx) {
        if (firstRun) {
            firstRun = false
            val idx = shown.indexOfFirst { it.id == target }.coerceAtLeast(0)
            state.scrollToItem((idx - 3).coerceAtLeast(0))
        } else {
            target = shown.firstOrNull()?.id     // po prepnuti skupiny rovnou na prvni kanal
            state.scrollToItem(0)
        }
        delay(80)
        try { fr.requestFocus() } catch (_: Exception) {}
    }

    // zkratky v seznamu (barevna tlacitka, GUIDE, nastaveni, INFO): zadne proklikavani pres vsechny kanaly
    val keys = Modifier.onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) false
        else when (e.key) {
            Key.ProgramRed, Key.Guide -> { m.openGuide(); true }
            Key.ProgramGreen, Key.Info -> { if (tvOnly) editing = true else { try { sfr.requestFocus() } catch (_: Exception) {} }; true }
            Key.ProgramYellow -> { m.cycleGroup(); true }
            Key.ProgramBlue, Key.Settings -> { m.openSettings(); true }
            Key.DirectionLeft -> if (searchFocused || btnRow) false else { m.groupIdx = (m.groupIdx - 1 + groupNames.size) % groupNames.size; true }
            Key.DirectionRight -> if (searchFocused || btnRow) false else { m.cycleGroup(); true }
            else -> false
        }
    }

    SidePanel(m, keys) {
        var gf by remember { mutableStateOf(false) }
        val gName = groupNames.getOrNull(m.groupIdx) ?: "Všechny"
        Text("<   $gName   >  (${shown.size})", color = Accent, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(if (gf) Color(0x883A4658) else Color(0x22FFFFFF))
                .onFocusChanged { gf = it.isFocused }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when (e.key) {
                        Key.DirectionLeft -> { m.groupIdx = (m.groupIdx - 1 + groupNames.size) % groupNames.size; true }
                        Key.DirectionRight -> { m.groupIdx = (m.groupIdx + 1) % groupNames.size; true }
                        else -> false
                    }
                }
                .clickable { m.cycleGroup() }.padding(10.dp))
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().onFocusChanged { btnRow = it.hasFocus }) {
            Box(Modifier.weight(1f).padding(end = 4.dp)) { SideBtn("Program") { m.openGuide() } }
            if (m.vodSources.isNotEmpty()) Box(Modifier.weight(1f).padding(horizontal = 2.dp)) { SideBtn("Filmy") { m.openVod() } }
            Box(Modifier.weight(1f).padding(start = 4.dp)) { SideBtn("Nastavení") { m.openSettings() } }
        }
        var sf by remember { mutableStateOf(false) }
        if (tvOnly && !editing) {
            // na televizi se do pole nechodi sipkami (otevrela by se klavesnice): otevre se az na OK nebo zelenou
            Text(m.search.ifEmpty { "Hledat kanál..." }, color = if (m.search.isEmpty()) Dim else Color.White, fontSize = 16.sp, maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (sf) Color(0x553A4658) else Color(0x22FFFFFF))
                    .onFocusChanged { sf = it.isFocused }.clickable { editing = true }.padding(10.dp))
        } else BasicTextField(
            value = m.search, onValueChange = { m.search = it }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Accent),
            decorationBox = { inner -> Box { if (m.search.isEmpty()) Text("Hledat kanál...", color = Dim, fontSize = 16.sp); inner() } },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp))
                .background(if (sf) Color(0x553A4658) else Color(0x22FFFFFF))
                .focusRequester(sfr)
                .onFocusChanged { sf = it.isFocused; searchFocused = it.isFocused; if (tvOnly && !it.isFocused) editing = false }.padding(10.dp),
        )
        if (shown.isEmpty()) {
            Text(if (m.groupIdx == 1) "Zatím žádné oblíbené. Drž OK na kanálu a vyber Oblíbený." else if (m.groupIdx == 2) "Zatím nic nesledováno. Kanál se zapíše, když na něm chvíli zůstaneš." else "Žádné kanály",
                color = Dim, fontSize = 18.sp, modifier = Modifier.padding(12.dp))
        } else LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(shown, key = { it.id }) { c ->
                ChannelRow(m, c, if (c.id == target) Modifier.focusRequester(fr) else Modifier)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Červ. program", color = Color(0xFFFF6B6B), fontSize = 12.sp, maxLines = 1)
            Text("Zel. hledat", color = Color(0xFF5FD068), fontSize = 12.sp, maxLines = 1)
            Text("Žlut. skupina", color = Color(0xFFFFD166), fontSize = 12.sp, maxLines = 1)
            Text("Mod. nastavení", color = Color(0xFF6FA8FF), fontSize = 12.sp, maxLines = 1)
        }
        Text("<  > = skupina    držet OK = možnosti, program kanálu", color = Color(0xFF6C7482), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun SideBtn(text: String, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Text(text, color = Color.White, fontSize = 16.sp, maxLines = 1,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (f) Color(0x883A4658) else Color(0x22FFFFFF))
            .onFocusChanged { f = it.isFocused }.clickable { onClick() }.padding(10.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRow(m: Model, c: Ch, extra: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val cur = c.id == m.current?.id
    val ctx = LocalContext.current
    val req = remember(c.logo) { ImageRequest.Builder(ctx).data(c.logo).size(80).crossfade(false).build() }
    Row(
        extra.fillMaxWidth().height(60.dp)
            .background(if (focused) Color(0x773A4658) else if (cur) Color(0x33806020) else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                when {
                    e.key == Key.Menu && e.type == KeyEventType.KeyUp -> { m.dialog = Dlg.Options(c); true }
                    e.key == Key.DirectionRight && e.type == KeyEventType.KeyDown -> { m.openEpg(c); true }
                    e.key == Key.DirectionLeft && e.type == KeyEventType.KeyDown -> { m.mode = Mode.PLAY; m.closeList(); true }
                    ok && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0 -> { m.swallowOkUntilUp(); m.dialog = Dlg.Options(c); true }
                    ok && e.type == KeyEventType.KeyDown -> { m.okDown { m.dialog = Dlg.Options(c) }; true }
                    ok && e.type == KeyEventType.KeyUp -> when (m.okUp()) {
                        1 -> { m.play(c); m.mode = Mode.PLAY; true }
                        2 -> true
                        else -> false
                    }
                    else -> false
                }
            }
            .combinedClickable(onLongClick = { m.dialog = Dlg.Options(c) }) { m.play(c); m.mode = Mode.PLAY }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${c.num}", color = Dim, fontSize = 15.sp, maxLines = 1, modifier = Modifier.width(40.dp))
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            if (c.logo.isNotEmpty()) AsyncImage(model = req, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            else Text(c.name.take(2), color = Dim, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(c.name + if (c.fav) "  *" else "", color = if (cur) Accent else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.now?.title ?: "", color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------- jedno menu Nastaveni (uzky panel vpravo, vlevo bezi zivy obraz) ----------
@Composable
private fun SettingsScreen(m: Model) {
    fun onOff(b: Boolean) = if (b) "zapnuto" else "vypnuto"
    val rows = buildList<Triple<String, String, (() -> Unit)?>> {
        add(Triple("#Zdroje", "", null))
        add(Triple("Moje zdroje (playlisty a přihlášení)", "${m.sources.size}") { m.dialog = Dlg.Sources })
        if (m.sources.any { it.kind == Kind.XTREAM }) add(Triple("Filmy a seriály (Xtream)", if (m.vodSources.isEmpty()) "zapneš u zdroje" else "${m.vodSources.size} zdrojů") { m.openVod() })
        add(Triple("Obnovit kanály a program teď", m.busy) { m.refreshNow() })
        add(Triple("Interval obnovy", "každých ${m.refreshHours} h") { m.cycleRefreshHours() })
        add(Triple("Obnovit při každém spuštění", onOff(m.refreshOnStart)) { m.toggleRefreshOnStart() })
        add(Triple("Identifikace přehrávače (User-Agent)", UA_NAMES[m.uaMode.coerceIn(0, 2)] + if (m.uaMode == 2) ": ${m.uaOwn}" else "") { m.cycleUa() })
        add(Triple("#Přehrávání", "", null))
        add(Triple("Obraz na obrazovce", ZOOM_NAMES[m.zoom.coerceIn(0, 4)]) { m.cycleZoom() })
        add(Triple("Vyrovnávací paměť", BUFFER_NAMES[m.bufIdx.coerceIn(0, 3)]) { m.cycleBuffer() })
        add(Triple("Automatická snímková frekvence (AFR)", onOff(m.afr)) { m.toggleAfr() })
        add(Triple("Průchod zvuku (soundbar Dolby/DTS)", onOff(m.passthrough)) { m.togglePassthrough() })
        add(Triple("Filmy: automaticky vybrat zvuk a titulky", onOff(m.autoTracks)) { m.toggleAutoTracks() })
        add(Triple("Při otevření seznamu zastavit video", onOff(m.listStops)) { m.toggleListStops() })
        add(Triple("#Televizní program (EPG)", "", null))
        add(Triple("Stahovat program dopředu", pastName(m.futureDays * 24)) { m.cycleFutureDays() })
        add(Triple("Uchovat program zpětně", pastName(m.pastHours)) { m.cyclePastHours() })
        add(Triple("Archiv: posun času (když se pořad pouští jindy než v programu)", archOffName(m.archOffMin)) { m.cycleArchOff() })
        add(Triple("Náhled kanálu v mřížce programu", onOff(m.previewAuto)) { m.togglePreview() })
        add(Triple("#Vzhled", "", null))
        add(Triple("Velikost písma", FONT_NAMES[m.fontIdx.coerceIn(0, 3)]) { m.cycleFont() })
        add(Triple("Titulky: výška", SUB_POS_NAMES[m.subPos.coerceIn(0, SUB_POS_NAMES.size - 1)]) { m.cycleSubPos() })
        add(Triple("Titulky: barva", SUB_COLOR_NAMES[m.subColor.coerceIn(0, SUB_COLOR_NAMES.size - 1)]) { m.subFromStyle = false; m.cycleSubColor() })
        add(Triple("Titulky: pozadí", SUB_BG_NAMES[m.subBg.coerceIn(0, SUB_BG_NAMES.size - 1)]) { m.subFromStyle = false; m.cycleSubBg() })
        add(Triple("Titulky: velikost", SUB_SIZE_NAMES[m.subSize.coerceIn(0, SUB_SIZE.size - 1)]) { m.cycleSubSize() })
        add(Triple("Titulky: výchozí posun času", delayText(m.subDelayDef)) { m.cycleSubDelayDef() })
        add(Triple("Titulky: ukázka a doladění", "") { m.subFromStyle = true; m.dialog = Dlg.SubStyle })
        add(Triple("Průhlednost panelu", ALPHA_NAMES[m.alphaIdx.coerceIn(0, 3)]) { m.cycleAlpha() })
        add(Triple("Hodiny a čas pořadu v rohu", if (m.clockAlways) "pořád" else "jen s infem") { m.toggleClock() })
        add(Triple("#Kanály", "", null))
        add(Triple("Co zobrazit (zdroje, skupiny, kanály)", "${m.channels.size} zobrazených kanálů") { m.openPick() })
        add(Triple("Skryté kanály", "") { m.openHidden() })
        add(Triple("Řazení kanálů", if (m.alphabetical) "podle abecedy" else "podle zdroje") { m.toggleAlphabetical() })
        add(Triple("Zrušit ruční pořadí kanálů", "") { m.resetOrder() })
        add(Triple("#Usínání", "", null))
        add(Triple("Spustit usínání", if (m.sleepEnd > 0) "běží" else "") { m.dialog = Dlg.Sleep })
        add(Triple("Délka stmívání a ztišení na konci", "${m.fadeMin} min") { m.cycleFade() })
        add(Triple("#O aplikaci", "", null))
        add(Triple("Diagnostika kláves (co posílá ovladač)", "") { m.dialog = Dlg.Keys })
        add(Triple("Záznam událostí (log)", "") { m.logMsg = ""; m.dialog = Dlg.LogView })
        add(Triple("O aplikaci Živák", "verze ${BuildConfig.VERSION_NAME}") { m.dialog = Dlg.About })
        add(Triple("Smazat všechna data", "zdroje, hesla, program i nastavení") { m.dialog = Dlg.WipeAll })
    }
    val first = rows.indexOfFirst { it.third != null }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); try { fr.requestFocus() } catch (_: Exception) {} }
    SidePanel(m) {
        Text("Nastavení", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(rows) { i, r ->
                if (r.third == null) Text(r.first.removePrefix("#"), color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 3.dp))
                else SRow(r.first, r.second, if (i == first) Modifier.focusRequester(fr) else Modifier, r.third!!)
            }
        }
    }
}

@Composable
private fun SRow(title: String, value: String, extra: Modifier, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Column(
        extra.fillMaxWidth()
            .background(if (f) Color(0x883A4658) else Color.Transparent)
            .onFocusChanged { f = it.isFocused }.clickable { onClick() }.padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(title, color = Color.White, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (value.isNotEmpty()) Text(value, color = Accent, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- mrizka programu s nahledem v rohu ----------
private val NowRed = Color(0xFFE5484D)
private val DP_MIN = 4.dp
private val CH_W = 176.dp
private val ROW_H = 54.dp

@Composable
private fun GuideScreen(m: Model) {
    val hs = rememberScrollState()
    val touch = LocalContext.current.packageManager.hasSystemFeature("android.hardware.touchscreen")
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    var viewW by remember { mutableIntStateOf(0) }
    val t0 = m.guideT0
    val t1 = t0 + 24 * 3600
    val list = m.channels
    val sel = m.guideSel
    val state = rememberLazyListState()
    val fr = remember { FocusRequester() }
    val rest = m.guideRestore
    val curIdx = rest?.let { r -> list.indexOfFirst { it.id == r.first }.takeIf { it >= 0 } }
        ?: list.indexOfFirst { it.id == m.current?.id }.coerceAtLeast(0)
    val now = m.nowSec

    LaunchedEffect(m.guideT0) { hs.scrollTo(0) }
    // cil kurzoru: prave bezici porad prehravaneho kanalu (jinak nejblizsi nasledujici / prvni)
    val curProgs = list.getOrNull(curIdx)?.let { m.guide[it.id] }.orEmpty()
    val target: Prog? = if (rest != null) (curProgs.firstOrNull { rest.second in it.start until it.stop } ?: curProgs.minByOrNull { kotlin.math.abs(it.start - rest.second) })
        else if (m.guideDay == 0) curProgs.firstOrNull { now in it.start until it.stop } ?: curProgs.firstOrNull { it.start > now } ?: curProgs.lastOrNull()
        else curProgs.firstOrNull()
    LaunchedEffect(m.guideLoading, m.guide) {
        if (m.guideLoading) return@LaunchedEffect
        state.scrollToItem((curIdx - 1).coerceAtLeast(0))
        val startMin = if (target != null) (maxOf(target.start, t0) - t0) / 60f else 0f
        val px = with(density) { (DP_MIN * startMin).roundToPx() }
        for (n in 0 until 12) {
            delay(100)
            if (hs.maxValue >= px || n >= 8) {            // cekat, az je rozmerem znama sirka radku
                hs.scrollTo(px.coerceIn(0, hs.maxValue))
                try {
                    m.guideBusy = false
                    fr.requestFocus()
                    list.getOrNull(curIdx)?.let { m.guideFocus(it, target) }
                    return@LaunchedEffect
                } catch (_: Exception) {}
            }
        }
        m.guideBusy = false
    }

    fun ensureVisible(startMin: Float, endMin: Float) {
        val s = with(density) { (DP_MIN * startMin).roundToPx() }
        val e = with(density) { (DP_MIN * endMin).roundToPx() }
        val cur = hs.value
        val target = when {
            s < cur -> s
            e > cur + viewW -> (e - viewW).coerceAtLeast(0)
            else -> cur
        }
        if (target != cur) scope.launch { hs.animateScrollTo(target.coerceIn(0, hs.maxValue)) }
    }

    Column(Modifier.fillMaxSize().padding(start = 24.dp, top = 24.dp, bottom = 12.dp).onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) false
        else when (e.key) {
            Key.ProgramYellow, Key.ChannelDown, Key.MediaPrevious -> { m.guideShift(-1); true }
            Key.ProgramBlue, Key.ChannelUp, Key.MediaNext -> { m.guideShift(+1); true }
            Key.ProgramRed, Key.Guide -> { m.guideNow(); true }
            Key.DirectionRight, Key.DirectionLeft -> {
                val right = e.key == Key.DirectionRight
                if (m.guideLoading || m.guideBusy) true
                else if (fm.moveFocus(if (right) FocusDirection.Right else FocusDirection.Left)) true
                else { m.guideEdge(if (right) 1 else -1); true }
            }
            Key.DirectionUp, Key.DirectionDown -> {
                val ni = m.guideVertical(if (e.key == Key.DirectionUp) -1 else 1, list)
                if (ni != null) {
                    val vis = state.layoutInfo.visibleItemsInfo
                    if (vis.isNotEmpty()) {
                        if (ni <= vis.first().index) scope.launch { state.scrollToItem((ni - 1).coerceAtLeast(0)) }
                        else if (ni >= vis.last().index) scope.launch { state.scrollToItem((ni - (vis.size - 2)).coerceAtLeast(0)) }
                    }
                }
                true      // sipku nahoru/dolu vzdy ridime sami (na okraji seznamu zustane kurzor na miste)
            }
            else -> false
        }
    }) {
        // horni panel: info o vybranem poradu (vpravo je nahled kanalu)
        Box(Modifier.fillMaxWidth().height(216.dp).padding(end = 432.dp)) {
            Column {
                val chipScroll = rememberScrollState()
                val dMin = m.guideMinDay(); val dMax = m.guideMaxDay()
                // vybrany den musi byt videt: radek dnu se posune tak, aby vybrany cip nebyl za okrajem
                LaunchedEffect(m.guideDay, dMin, dMax) {
                    delay(60)
                    val n = (dMax - dMin).coerceAtLeast(1)
                    chipScroll.animateScrollTo((chipScroll.maxValue * (m.guideDay - dMin).toFloat() / n).toInt())
                }
                Row(Modifier.horizontalScroll(chipScroll), verticalAlignment = Alignment.CenterVertically) {
                    for (d in dMin..dMax) {
                        val dt = Date(m.dayStart(d) * 1000)
                        val wd = fmtChip.format(dt).replaceFirstChar { it.uppercase() }
                        val lbl = if (d == 0) "Dnes  $wd" else if (d < 0) "$wd (zpět)" else wd
                        val weekend = java.util.Calendar.getInstance().apply { time = dt }.get(java.util.Calendar.DAY_OF_WEEK).let { it == java.util.Calendar.SATURDAY || it == java.util.Calendar.SUNDAY }
                        val on = d == m.guideDay
                        Text(lbl, color = if (on) Color.Black else if (weekend) Color(0xFFE8A24B) else Color(0xFFC9D1DC), fontSize = 14.sp, maxLines = 1, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(end = 5.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Accent else Color(0x331F2733)).clickable { m.guideShift(d - m.guideDay) }.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                }
                Text("žlutá = den zpět   modrá = den dopředu   červená = teď", color = Color(0xFF6C7482), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp, bottom = 3.dp))
                Text(sel?.first?.let { "${it.num}  ${it.name}" } ?: "", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val p = sel?.second
                Text(p?.title ?: if (sel != null) "Bez programu" else "", color = Color.White, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (p != null) Text("${hm(p.start)} - ${hm(p.stop)}   (${(p.stop - p.start) / 60} min)" + (if (p.stop <= now && sel != null && m.canArchive(sel.first, p)) "   ·   OK = přehrát z archivu" else ""), color = Dim, fontSize = 16.sp)
                if (p != null && m.guideDesc.isNotEmpty()) Text(m.guideDesc, color = Color(0xFFDDE2EA), fontSize = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        // pravitko casu
        Row(Modifier.fillMaxWidth().padding(end = 24.dp)) {
            Spacer(Modifier.width(CH_W))
            Box(Modifier.weight(1f).horizontalScroll(hs, enabled = touch)) {
                Row {
                    for (i in 0 until 48) Text(hm(t0 + i * 1800L), color = Dim, fontSize = 15.sp, modifier = Modifier.width(DP_MIN * 30f))
                }
                if (now in t0 until t1) Text(hm(now), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.offset(x = DP_MIN * ((now - t0) / 60f) - 20.dp).clip(RoundedCornerShape(4.dp)).background(NowRed).padding(horizontal = 6.dp, vertical = 1.dp))
            }
        }
        if (m.guideLoading) Text("Načítám program...", color = Dim, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
        Box(Modifier.fillMaxSize()) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize().padding(end = 24.dp).alpha(if (m.guideBusy) 0f else 1f)) {
            itemsIndexed(list, key = { _, c -> c.id }) { idx, c ->
                val progs = m.guide[c.id].orEmpty()
                Row(Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 2.dp)) {
                    Row(Modifier.width(CH_W).fillMaxHeight().padding(end = 6.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x331F2733)).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.num}", color = Dim, fontSize = 14.sp, modifier = Modifier.width(34.dp))
                        Text(c.name, color = if (c.id == m.current?.id) Accent else Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { viewW = it.width }.horizontalScroll(hs, enabled = touch)) {
                        Row {
                            var cursor = t0
                            if (progs.isEmpty()) {
                                GCell(c, null, "Bez programu", 360f, idx == curIdx && target == null, fr, ::ensureVisible, 0f, m)
                            } else {
                                for (p in progs) {
                                    val s = maxOf(p.start, t0); val e = minOf(p.stop, t1)
                                    if (e <= s) continue
                                    if (s > cursor) Spacer(Modifier.width(DP_MIN * ((s - cursor) / 60f)))
                                    val isNow = now in p.start until p.stop
                                    GCell(c, p, p.title, (e - s) / 60f, idx == curIdx && p === target, fr, ::ensureVisible, (s - t0) / 60f, m)
                                    cursor = e
                                }
                            }
                        }
                    }
                }
            }
        }
        // svisla linka aktualniho casu pres celou mrizku (jen kdyz je "ted" v zobrazenem useku)
        if (now in t0 until t1 && !m.guideBusy) {
            Box(Modifier.offset {
                IntOffset((CH_W + DP_MIN * ((now - t0) / 60f)).roundToPx() - hs.value, 0)
            }.width(2.dp).fillMaxHeight().background(NowRed.copy(alpha = 0.9f)))
        }
        }
    }
}

@Composable
private fun GCell(c: Ch, p: Prog?, title: String, widthMin: Float, requester: Boolean, fr: FocusRequester,
                  ensure: (Float, Float) -> Unit, startMin: Float, m: Model) {
    var f by remember { mutableStateOf(false) }
    val live = p != null && m.nowSec in p.start until p.stop
    val past = p != null && p.stop <= m.nowSec
    val frac = if (live) ((m.nowSec - (m.guideT0 + startMin * 60f)) / (widthMin * 60f)).coerceIn(0f, 1f) else 0f
    val local = remember { FocusRequester() }
    val own = if (requester) fr else local
    val goto = m.guideGoto
    LaunchedEffect(goto) {
        if (goto != null && goto.first == c.id && goto.second == (p?.start ?: -1L)) {
            for (n in 0 until 5) { try { own.requestFocus(); m.guideGoto = null; break } catch (_: Exception) { delay(60) } }
        }
    }
    Box(
        Modifier.padding(end = 2.dp).width((DP_MIN * widthMin) - 2.dp).fillMaxHeight().clip(RoundedCornerShape(6.dp))
            .background(if (f) Color(0xAA3A4658) else if (live) Color(0x55735420) else Color(0x331F2733))
            .border(if (f) 2.dp else 0.dp, if (f) Accent else Color.Transparent, RoundedCornerShape(6.dp))
            .focusRequester(own)
            .onFocusChanged {
                f = it.isFocused
                if (it.isFocused) {
                    if (m.guideKeepAnchor) m.guideKeepAnchor = false
                    else m.guideAnchor = if (p == null) m.nowSec else if (m.nowSec in p.start until p.stop) m.nowSec else p.start
                    ensure(startMin, startMin + widthMin); m.guideFocus(c, p)
                }
            }
            .clickable { if (p != null && p.stop <= m.nowSec && m.canArchive(c, p)) m.playArchive(c, p) else m.guidePlay(c) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (live) Box(Modifier.align(Alignment.CenterStart).fillMaxWidth(frac).fillMaxHeight().background(Color(0x44FFB84D)))
        Text(title, color = if (past) Color(0xFF8A93A1) else Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (live) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(frac).height(3.dp).background(Accent))
    }
}

// ---------- dialogy ----------
@Composable
internal fun Popup(title: String, onClose: () -> Unit, width: Dp = 560.dp, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(vertical = 18.dp).widthIn(max = width).fillMaxWidth(0.95f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B2029)).padding(24.dp)) {
            Text(title, color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))
            if (scroll) Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() } else content()
        }
    }
}

@Composable
internal fun Btn(text: String, first: Boolean = false, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    if (first) LaunchedEffect(Unit) { delay(60); try { fr.requestFocus() } catch (_: Exception) {} }
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp))
            .background(if (f) Color(0x883A4658) else Color(0x22FFFFFF))
            .border(if (f) 2.dp else 0.dp, if (f) Accent else Color.Transparent, RoundedCornerShape(10.dp))
            .then(if (first) Modifier.focusRequester(fr) else Modifier)
            .onFocusChanged { f = it.isFocused; }
            .clickable { if (System.currentTimeMillis() - DialogClock.since > 800) onClick() else DialogClock.ignored++ }.padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(text, color = Color.White, fontSize = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TextInput(initial: String, hint: String, onDone: (String) -> Unit, onCancel: () -> Unit, title: String, secret: Boolean = false, url: Boolean = false) {
    var v by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val fr = remember { FocusRequester() }
    Popup(title, onCancel) {
        BasicTextField(
            value = v, onValueChange = { v = it }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 20.sp),
            cursorBrush = SolidColor(Accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(autoCorrectEnabled = !secret && !url,
                keyboardType = if (url) androidx.compose.ui.text.input.KeyboardType.Uri else if (secret) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Text,
                imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone(v.text) }),
            modifier = Modifier.fillMaxWidth().focusRequester(fr).clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF)).padding(14.dp),
        )
        Text(hint, color = Dim, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
        Btn("Uložit") { onDone(v.text) }
        Btn("Zrušit") { onCancel() }
        LaunchedEffect(Unit) { delay(80); try { fr.requestFocus() } catch (_: Exception) {} }
    }
}

@Composable
private fun Dialogs(m: Model, d: Dlg) {
    val close = { m.dialog = null }
    when (d) {
        is Dlg.Options -> {
            val c = (m.channels + m.allChannels).firstOrNull { it.id == d.ch.id } ?: d.ch
            Popup(if (c.num > 0) "${c.num}  ${c.name}" else c.name, close, scroll = true) {
                Btn("Program kanálu", first = true) { m.openEpg(c) }
                Btn(if (c.fav) "Odebrat z oblíbených" else "Přidat do oblíbených") { m.toggleFav(c) }
                Btn("Přejmenovat") { m.dialog = Dlg.Rename(c) }
                Btn("Posunout o místo výš") { m.move(c, -1) }
                Btn("Posunout o místo níž") { m.move(c, +1) }
                Btn("Program (EPG): ${c.epg ?: "žádný"}") { m.openEpgPicker(c) }
                Btn("Posun času programu: ${shiftName(c.shiftMin)}") { m.dialog = Dlg.Shift(c) }
                Btn("Dekodér: ${if (m.isSoftware(c.id)) "softwarový" else "hardwarový"} (když nejde zvuk nebo obraz)") { m.toggleSoftware(c) }
                Btn(if (c.hidden) "Zobrazit kanál" else "Skrýt kanál") { m.toggleHidden(c); close() }
                Btn("Zavřít") { close() }
            }
        }
        is Dlg.Rename -> TextInput(d.ch.name, "Prázdný název = původní (${d.ch.origName})",
            { m.rename(d.ch, it); m.dialog = Dlg.Options(d.ch) }, { m.dialog = Dlg.Options(d.ch) }, "Přejmenovat kanál")
        is Dlg.EpgPick -> EpgPicker(m, d.ch)
        is Dlg.Epg -> EpgDialog(m, d.ch)
        is Dlg.VodStart -> Popup(d.title, close) {
            Btn("Pokračovat od ${if (d.pos >= 3600000) "%d:%02d:%02d".format(d.pos / 3600000, d.pos / 60000 % 60, d.pos / 1000 % 60) else "%d:%02d".format(d.pos / 60000, d.pos / 1000 % 60)}", first = true) { m.vodStartChoice(false) }
            Btn("Od začátku") { m.vodStartChoice(true) }
            Btn("Zrušit") { close() }
        }
        is Dlg.VodItemMenu -> Popup(d.item.name, close) {
            Btn(if (m.vodHas(0, d.item)) "Odebrat z oblíbených" else "Přidat do oblíbených", first = true) { m.vodToggle(0, d.item); close() }
            Btn(if (m.vodHas(1, d.item)) "Odebrat z „Ke shlédnutí“" else "Přidat do „Ke shlédnutí“") { m.vodToggle(1, d.item); close() }
            Btn(if (m.vodHas(2, d.item)) "Označit jako neshlédnuté" else "Označit jako shlédnuté") { m.vodToggle(2, d.item); close() }
            Btn("Zavřít") { close() }
        }
        Dlg.VodSearch -> TextInput(m.vodSearch, "Hledá se v názvech ze serveru (celý katalog)", { m.dialog = null; m.runVodSearch(it) }, { m.dialog = null }, "Hledat film nebo seriál")
        Dlg.Quick -> Popup("Živák", close, scroll = true) {
            if (m.vodNow != null) {
                Btn("Zvuk (stopa)", first = true) { m.dialog = Dlg.Audio }
                Btn("Titulky") { m.dialog = Dlg.Subs }
                Btn("Obraz: ${ZOOM_NAMES[m.zoom.coerceIn(0, 4)]}") { m.cycleZoom() }
                Btn("Informace o souboru") { m.dialog = Dlg.FileInfo }
                Btn("Průchod zvuku (soundbar): ${if (m.passthrough) "zapnuto" else "vypnuto"}") { m.togglePassthrough(); close() }
                Btn("Ukončit přehrávání") { close(); m.vodBack() }
                Btn("Zavřít") { close() }
                return@Popup
            }
            val has = m.channels.isNotEmpty()
            if (has) {
                Btn("Program kanálu", first = true) { m.current?.let { m.openEpg(it) } }
                m.current?.let { c -> m.progFor(c)?.takeIf { m.canArchive(c, it) }?.let { p -> Btn("Pořad od začátku (archiv)") { m.playArchive(c, p) } } }
                Btn("Mřížka programu") { m.openGuide() }
                Btn("Seznam kanálů") { close(); m.openList() }
                Btn("Zvuk (stopa)") { m.dialog = Dlg.Audio }
                Btn("Titulky") { m.dialog = Dlg.Subs }
                Btn("Obraz: ${ZOOM_NAMES[m.zoom.coerceIn(0, 4)]}") { m.cycleZoom() }
                Btn("Usínání${if (m.sleepEnd > 0) " (běží)" else ""}") { m.dialog = Dlg.Sleep }
            }
            if (m.sources.any { it.kind == Kind.XTREAM }) Btn("Filmy a seriály") { m.openVod() }
            Btn("Zdroje", first = !has) { m.dialog = Dlg.Sources }
            if (m.sources.isNotEmpty()) Btn("Co zobrazit") { m.openPick() }
            Btn("Nastavení") { m.openSettings() }
            Btn("Zavřít") { close() }
        }
        Dlg.LogView -> Popup("Záznam událostí", close, width = 900.dp) {
            Text(Log.tail(14).ifBlank { "(prázdný)" }, color = Color.White, fontSize = 13.sp, maxLines = 14, overflow = TextOverflow.Ellipsis)
            if (m.logMsg.isNotEmpty()) Text(m.logMsg, color = Accent, fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
            Btn("Sdílet", first = true) { m.shareLog() }
            Btn("Uložit do Stažených") { m.saveLog() }
            Text("Záznam zůstává jen v zařízení. Adresy ani hesla v něm nejsou.", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
            Btn("Smazat záznam") { Log.clear(); m.logMsg = "Smazáno" }
            Btn("Zavřít") { close() }
        }
        Dlg.Sleep -> Popup("Usínání", close) {
            Btn("Vypnout", first = true) { m.setSleep(0); close() }
            for (min in listOf(15, 30, 45, 60, 90)) Btn("Za $min min") { m.setSleep(min); close() }
            Btn("Do konce pořadu") { m.sleepToEndOfShow(); close() }
            Text("Posledních ${m.fadeMin} min se obraz stmívá a zvuk ztišuje. Stisk libovolného tlačítka přidá 15 min. Pak přehrávání skončí a obrazovka zčerná.",
                color = Dim, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Dlg.Keys -> Popup("Poslední stisky kláves (nejnovější nahoře)", close) {
            val l = remember { m.keyLogLines() }
            if (l.isEmpty()) Text("Zatím nic.", color = Dim, fontSize = 16.sp)
            else LazyColumn(Modifier.heightIn(max = 340.dp)) {
                itemsIndexed(l) { _, s -> Text(s, color = Color.White, fontSize = 15.sp, maxLines = 1) }
            }
            Btn("Zavřít", first = true) { close() }
        }
        Dlg.Exit -> Popup("Opravdu chceš odejít?", close) {
            Btn("Zůstat", first = true) { close() }
            Btn("Odejít") { m.quit() }
        }
        Dlg.Welcome, Dlg.Sources, Dlg.SourceKind, Dlg.SourceEdit, is Dlg.SourceField, Dlg.SourceDelete, Dlg.SourceTargets -> SourceDialogs(m, d)
        is Dlg.Shift -> {
            val c = m.channels.firstOrNull { it.id == d.ch.id } ?: d.ch
            Popup("Posun programu: ${c.name}", { m.dialog = Dlg.Options(c) }) {
                Text("Teď: ${shiftName(c.shiftMin)}. Když program ukazuje o hodinu méně, dej +30 min dvakrát.", color = Dim, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
                Btn("+30 min", first = true) { m.shiftChannel(c, 30) }
                Btn("−30 min") { m.shiftChannel(c, -30) }
                Btn("Bez posunu") { m.shiftChannel(c, 0) }
                Btn("Hotovo") { m.dialog = Dlg.Options(c) }
            }
        }
        Dlg.UserAgent -> TextInput(m.uaOwn, "Prázdné = výchozí. Pro obvyklé servery není potřeba.", { m.setOwnUa(it) }, { m.setOwnUa(m.uaOwn) }, "Identifikace přehrávače", url = true)
        Dlg.About -> Popup("Živák ${BuildConfig.VERSION_NAME}", close, width = 700.dp) {
            Text("Obecný přehrávač živé televize. Neobsahuje ani nenabízí žádné kanály, playlisty ani odkazy. Přehraje jen to, co si do něj přidáš.\n\n" +
                "Používej jen zdroje, ke kterým máš právo. Za přidané zdroje odpovídáš ty.\n\n" +
                "Všechno zůstává v tomto zařízení. Aplikace nikam neposílá žádné údaje, připojuje se jen k adresám, které zadáš ty nebo které obsahuje tvůj playlist.",
                color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(bottom = 12.dp))
            Btn("Zavřít", first = true) { close() }
        }
        Dlg.WipeAll -> Popup("Smazat všechna data?", close) {
            Text("Smaže zdroje, hesla, oblíbené, program i nastavení. Nejde to vrátit. Aplikace se přitom ukončí.", color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(bottom = 10.dp))
            Btn("Nechat být", first = true) { close() }
            Btn("Smazat všechno") { m.wipeAll() }
        }
        Dlg.Audio -> TrackDialog(m, "Zvuk", androidx.media3.common.C.TRACK_TYPE_AUDIO)
        Dlg.Subs -> TrackDialog(m, "Titulky", androidx.media3.common.C.TRACK_TYPE_TEXT)
        Dlg.SubStyle -> SubStyleDialog(m)
        is Dlg.SubHex -> TextInput("", "Šest znaků RRGGBB, třeba FFD700 (žlutozlatá). Osm znaků AARRGGBB přidá průhlednost.", { m.setSubHex(d.bg, it) }, { m.dialog = if (m.subFromStyle) Dlg.SubStyle else null }, if (d.bg) "Vlastní barva pozadí" else "Vlastní barva titulků")
        Dlg.FileInfo -> FileInfoDialog(m)
        Dlg.Pick, Dlg.PickGroups, Dlg.PickChannels, is Dlg.PickSearch -> PickDialogs(m, d)
        Dlg.Hidden -> Popup("Skryté kanály", close) {
            val hid = m.allChannels.filter { it.hidden }
            if (hid.isEmpty()) Text("Žádné skryté kanály.", color = Dim, fontSize = 18.sp)
            else LazyColumn(Modifier.heightIn(max = 340.dp)) {
                items(hid, key = { it.id }) { c ->
                    Btn("Zobrazit: ${c.name}  (${c.group})") { m.toggleHidden(c); m.allChannels = m.allChannels.map { if (it.id == c.id) it.copy(hidden = false) else it } }
                }
            }
            Btn("Zavřít", first = hid.isEmpty()) { close() }
        }
    }
}

@Composable
private fun TrackDialog(m: Model, title: String, type: Int) {
    val opts = remember(type) { m.trackOptions(type) }
    Popup(title, { m.dialog = null }) {
        if (opts.isEmpty()) Text("Žádné další stopy.", color = Dim, fontSize = 18.sp)
        opts.forEachIndexed { i, o -> Btn((if (o.selected) "> " else "   ") + o.label, first = i == 0) { o.pick(); m.dialog = null } }
        if (type == androidx.media3.common.C.TRACK_TYPE_AUDIO && m.vodNow != null)
            Btn("Průchod zvuku (soundbar): ${if (m.passthrough) "zapnuto" else "vypnuto"}  (přepnutí přehrávání krátce přeruší)") { m.togglePassthrough(); m.dialog = null }
        if (type == androidx.media3.common.C.TRACK_TYPE_TEXT) Btn("Vzhled a časování titulků…") { m.subFromStyle = true; m.dialog = Dlg.SubStyle }
        if (m.vodNow != null) Btn("Info o souboru…") { m.dialog = Dlg.FileInfo }
        Btn("Zavřít", first = opts.isEmpty()) { m.dialog = null }
    }
}

/** Program jednoho kanalu: vlevo seznam poradu (zacatek, nazev), vpravo popis vybraneho poradu. */
@Composable
private fun EpgDialog(m: Model, c: Ch) {
    val close = { m.dialog = null }
    val list = m.epgProgs
    val now = m.nowSec
    var sel by remember { mutableStateOf<Prog?>(null) }
    val state = rememberLazyListState()
    val fr = remember { FocusRequester() }
    val nowIdx = list.indexOfFirst { now in it.start until it.stop }.coerceAtLeast(0)
    LaunchedEffect(list.size) {
        if (list.isNotEmpty()) {
            state.scrollToItem(nowIdx)
            delay(80)
            try { fr.requestFocus() } catch (_: Exception) {}
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(900.dp).heightIn(max = 520.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B2029)).padding(24.dp)) {
            Text("${c.num}  ${c.name}", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            when {
                m.epgLoading -> Text("Načítám program...", color = Dim, fontSize = 18.sp)
                list.isEmpty() -> {
                    Text("Pro tenhle kanál není žádný program. Drž OK v seznamu a vyber Program (EPG).", color = Dim, fontSize = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    Btn("Zavřít", first = true) { close() }
                }
                else -> Row(Modifier.weight(1f, fill = false)) {
                    LazyColumn(state = state, modifier = Modifier.weight(1.3f).heightIn(max = 430.dp)) {
                        itemsIndexed(list, key = { i, p -> "$i${p.start}" }) { i, p ->
                            var f by remember { mutableStateOf(false) }
                            val live = now in p.start until p.stop
                            val past = p.stop <= now
                            Row(
                                (if (i == nowIdx) Modifier.focusRequester(fr) else Modifier).fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (f) Color(0x883A4658) else if (live) Color(0x55735420) else Color(0x22FFFFFF))
                                    .border(if (f) 2.dp else 0.dp, if (f) Accent else Color.Transparent, RoundedCornerShape(8.dp))
                                    .onFocusChanged { f = it.isFocused; if (it.isFocused) sel = p }
                                    .clickable { if (past && m.canArchive(c, p)) m.playArchive(c, p) else { m.dialog = null; m.mode = Mode.PLAY; if (c.id != m.current?.id) m.play(c) } }.padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Text(dayTime(p.start, now), color = if (live) Accent else Dim, fontSize = 16.sp, modifier = Modifier.width(100.dp))
                                Text(p.title, color = if (past) Dim else Color.White, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (live) Text(" TEĎ", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                else if (past && m.canArchive(c, p)) Text(" ARCHIV", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 20.dp)) {
                        val p = sel
                        if (p != null) {
                            Text(p.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text("${hm(p.start)} - ${hm(p.stop)}   (${(p.stop - p.start) / 60} min)", color = Dim, fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
                            if (p.stop <= now && m.canArchive(c, p)) Text("OK = přehrát z archivu", color = Accent, fontSize = 15.sp, modifier = Modifier.padding(bottom = 6.dp))
                            Text(p.desc.ifEmpty { "Popis pořadu není k dispozici." }, color = Color(0xFFDDE2EA), fontSize = 16.sp, maxLines = 12, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpgPicker(m: Model, c: Ch) {
    var q by remember { mutableStateOf("") }
    val back = { m.dialog = Dlg.Options(c) }
    val list = remember(q) { m.epgList.filter { q.isBlank() || it.name.contains(q, true) || it.id.contains(q, true) } }
    Popup("Program pro: ${c.name}", back) {
        BasicTextField(
            value = q, onValueChange = { q = it }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 18.sp),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF)).padding(12.dp),
        )
        Text("Hledat v seznamu programů (${m.epgList.size}). OK na řádku ho přiřaď.", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
        LazyColumn(Modifier.heightIn(max = 300.dp)) {
            item { Btn("Automaticky (podle označení a názvu)", first = true) { m.assignEpg(c, null); back() } }
            item { Btn("Bez programu") { m.assignEpg(c, ""); back() } }
            items(list.take(300), key = { it.id }) { e -> Btn(e.name + if (e.name != e.id.substringAfter('|')) "  (${e.id.substringAfter('|')})" else "") { m.assignEpg(c, e.id); back() } }
        }
    }
}

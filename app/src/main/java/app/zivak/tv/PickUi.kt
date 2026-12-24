package app.zivak.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Radek vyberu: zaskrtavatko (nebo nic), nazev, pocet a pripadne sipka dal. Doprava = otevrit, doleva = zpet. */
@Composable
private fun PickRow(m: Model, id: String, text: String, on: Boolean?, sub: String = "", count: String = "", open: (() -> Unit)? = null, hold: Boolean = false, onMove: ((Int) -> Unit)? = null, onOk: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (m.pickFocus == id) { m.pickFocus = null; delay(80); try { fr.requestFocus() } catch (_: Exception) {} } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp))
            .background(if (hold) Color(0xAA7A5A10) else if (f) Color(0x883A4658) else Color(0x22FFFFFF))
            .border(if (f || hold) 2.dp else 0.dp, if (f || hold) Accent else Color.Transparent, RoundedCornerShape(10.dp))
            .onPreviewKeyEvent { e ->
                when {
                    hold && onMove != null && (e.key == Key.DirectionUp || e.key == Key.DirectionDown) -> { if (e.type == KeyEventType.KeyDown) onMove(if (e.key == Key.DirectionUp) -1 else 1); true }
                    hold && e.key == Key.DirectionLeft -> { if (e.type == KeyEventType.KeyDown) onOk(); true }
                    e.key == Key.DirectionRight && open != null -> { if (e.type == KeyEventType.KeyDown) open(); true }
                    e.key == Key.DirectionLeft -> { if (e.type == KeyEventType.KeyDown) m.pickBack(); true }
                    else -> false
                }
            }
            .focusRequester(fr).onFocusChanged { f = it.isFocused }.clickable { onOk() }
            .padding(start = 12.dp),
    ) {
        if (on != null) Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(if (on) Accent else Color.Transparent)
            .border(2.dp, if (on) Accent else Dim, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
            if (on) Text("✓", color = Color(0xFF12141F), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = if (on != null) 12.dp else 2.dp, top = 9.dp, bottom = 9.dp)) {
            Text(text, color = if (on == false) Color(0xFFB4BBC8) else Color.White, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onMove != null) {
            Text("▲", color = Accent, fontSize = 22.sp, modifier = Modifier.pointerInput(id) { detectTapGestures { onMove(-1) } }.padding(horizontal = 12.dp, vertical = 6.dp))
            Text("▼", color = Accent, fontSize = 22.sp, modifier = Modifier.pointerInput(id) { detectTapGestures { onMove(1) } }.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp))
        }
        if (count.isNotEmpty()) Text(count, color = Dim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 10.dp))
        // sipka je jen pro prst, ovladac pouzije tlacitko doprava
        if (open != null) Text("›", color = if (f) Accent else Dim, fontSize = 24.sp,
            modifier = Modifier.pointerInput(id) { detectTapGestures { open() } }.padding(start = 14.dp, end = 18.dp, top = 4.dp, bottom = 8.dp))
    }
}

@Composable
private fun Bar(m: Model, q: String, first: Boolean, channels: Boolean, all: (Boolean) -> Unit) {
    Row {
        Box(Modifier.weight(1f).padding(end = 4.dp)) { Btn(if (q.isBlank()) "Zobrazit vše" else "Zobrazit nalezené", first = first) { all(true) } }
        Box(Modifier.weight(1f).padding(end = 4.dp)) { Btn(if (q.isBlank()) "Skrýt vše" else "Skrýt nalezené") { all(false) } }
        Box(Modifier.weight(1f).padding(end = if (channels) 0.dp else 4.dp)) { Btn(if (q.isBlank()) "Hledat" else "Hledám: $q") { m.dialog = Dlg.PickSearch(channels) } }
        if (!channels) Box(Modifier.weight(1f)) { Btn("Řadit") { m.pickStartSort() } }
    }
}

@Composable
private fun Hint(t: String) = Text(t, color = Dim, fontSize = 13.sp, maxLines = 2, modifier = Modifier.padding(bottom = 6.dp))

@Composable
internal fun PickDialogs(m: Model, d: Dlg) {
    when (d) {
        Dlg.Pick -> Popup("Co zobrazit", { m.pickBack() }, width = 760.dp) {
            Hint("Vyber zdroj a nastav, které skupiny a kanály z něj chceš vidět.")
            if (m.pickSrcs.isEmpty()) Text("Zatím žádný zdroj s kanály.", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(vertical = 8.dp))
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(m.pickSrcs, key = { it.id }) { s ->
                    val sub = if (!s.enabled) "zdroj je vypnutý" else if (s.ch == 0) "kanály se ještě nestáhly" else "Skupiny: ${s.groupsOn} z ${s.groups}   ·   Kanály: ${s.chOn} z ${s.ch}"
                    val go = { if (s.ch > 0) m.openPickSource(s.id) }
                    PickRow(m, "${s.id}", s.title, null, sub, open = go, onOk = go)
                }
            }
            Btn("Zavřít", first = m.pickSrcs.isEmpty()) { m.pickBack() }
        }
        Dlg.PickGroups -> {
            val s = m.pickSrc ?: return
            val l = m.pickShownGroups()
            val start = remember { m.pickFocus?.let { f -> l.indexOfFirst { it.name == f } } ?: -1 }
            Popup(s.title, { m.pickBack() }, width = 760.dp) {
                if (m.pickSort) {
                    Hint("Řazení: OK na skupině ji uchopí, pak šipky nahoru a dolů ji posunou, OK ji pustí. Na dotyku tlačítka ▲ ▼. Pořadí platí pro všechny zdroje.")
                    Row {
                        Box(Modifier.weight(1f).padding(end = 4.dp)) { Btn("Seřadit A až Z") { m.pickSortAz() } }
                        Box(Modifier.weight(1f).padding(end = 4.dp)) { Btn("Pořadí ze zdroje") { m.pickSortReset() } }
                        Box(Modifier.weight(1f)) { Btn("Hotovo") { m.pickEndSort() } }
                    }
                } else {
                    Hint("Zapnuto ${m.pickGroups.count { it.on }} z ${m.pickGroups.size} skupin.  OK = zapnout / vypnout,  doprava = kanály ve skupině,  doleva = zpět")
                    Bar(m, m.pickQ, start < 0, false) { m.pickAll(it) }
                }
                if (l.isEmpty()) Text("Nic jsem nenašel.", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(vertical = 8.dp))
                LazyColumn(Modifier.heightIn(max = 260.dp).padding(vertical = 4.dp), state = rememberLazyListState(maxOf(0, start - 2))) {
                    items(l, key = { it.name }) { g ->
                        if (m.pickSort) PickRow(m, g.name, g.name, g.on, count = "${if (g.on) g.visible else 0} z ${g.total}", hold = m.pickHold == g.name,
                            onMove = { d -> m.pickMoveGroup(g.name, d) }) { m.pickHoldToggle(g.name) }
                        else PickRow(m, g.name, g.name, g.on, count = "${if (g.on) g.visible else 0} z ${g.total}", open = { m.openPickGroup(g.name) }) { m.pickToggle(g) }
                    }
                }
                PickRow(m, "\u0000nove", "Nové skupiny rovnou zobrazit", s.newGroups, "Když je zdroj časem přidá") { m.pickNew() }
            }
        }
        Dlg.PickChannels -> {
            val l = m.pickShownChs()
            Popup("${m.pickSrc?.title ?: ""}: ${m.pickGroup}", { m.pickBack() }, width = 760.dp) {
                Hint("Zapnuto ${m.pickChs.count { it.on }} z ${m.pickChs.size} kanálů.  OK = zapnout / vypnout,  doleva = zpět na skupiny")
                Bar(m, m.pickChQ, true, true) { m.pickAllChs(it) }
                if (l.isEmpty()) Text("Nic jsem nenašel.", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(vertical = 8.dp))
                LazyColumn(Modifier.heightIn(max = 310.dp).padding(top = 4.dp)) {
                    items(l, key = { it.id }) { c -> PickRow(m, c.id, c.name, c.on) { m.pickToggle(c) } }
                }
            }
        }
        is Dlg.PickSearch -> {
            val back = if (d.channels) Dlg.PickChannels else Dlg.PickGroups
            TextInput(if (d.channels) m.pickChQ else m.pickQ, "Stačí část názvu. Prázdné = zobrazit všechno.",
                { t -> if (d.channels) m.pickChQ = t.trim() else m.pickQ = t.trim(); m.dialog = back }, { m.dialog = back },
                if (d.channels) "Hledat kanál" else "Hledat skupinu")
        }
        else -> {}
    }
}

package app.zivak.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun shiftName(min: Int): String {
    if (min == 0) return "žádný"
    val a = kotlin.math.abs(min)
    val h = a / 60; val r = a % 60
    return (if (min > 0) "+" else "−") + listOfNotNull(if (h > 0) "$h h" else null, if (r > 0) "$r min" else null).joinToString(" ")
}

private fun cnt(n: Int) = "$n " + when (n) { 1 -> "kanál"; in 2..4 -> "kanály"; else -> "kanálů" }
private fun targetName(s: Source, all: List<Source>): String {
    val t = s.targetIds()
    return if (t.isEmpty()) "všechny zdroje" else all.filter { it.id in t }.joinToString(", ") { it.title() }
}
private val stamp = SimpleDateFormat("d. M. HH:mm", Locale("cs"))

private fun stateOf(s: Source): String = when {
    !s.enabled -> "vypnuto"
    s.error.isNotEmpty() -> "Chyba: ${s.error}"
    s.kind == Kind.XMLTV -> if (s.epgError.isNotEmpty()) "Chyba: ${s.epgError}" else if (s.lastEpg > 0) "program stažen ${stamp.format(Date(s.lastEpg * 1000))}" else "program se ještě nestáhl"
    s.lastList == 0L -> "ještě nestaženo"
    else -> listOf(cnt(s.count), s.info,
        if (s.epgError.isNotEmpty()) "program: ${s.epgError}" else if (s.lastEpg > 0) "program ${stamp.format(Date(s.lastEpg * 1000))}" else if (s.epgUrls().isEmpty()) "bez programu" else "program čeká na stažení",
    ).filter { it.isNotEmpty() }.joinToString("  ·  ")
}

@Composable
internal fun SourceDialogs(m: Model, d: Dlg) {
    when (d) {
        Dlg.Welcome -> Popup("Vítej v Živákovi", { m.dialog = null }, width = 700.dp) {
            Text("Živák je prázdný přehrávač. Žádné kanály v něm nejsou, přidej si vlastní zdroj. Používej jen zdroje, ke kterým máš právo.",
                color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(bottom = 12.dp))
            Btn("Přidat playlist M3U", first = true) { m.newSource(Kind.M3U) }
            Btn("Přihlásit se přes Xtream Codes") { m.newSource(Kind.XTREAM) }
            Btn("Později") { m.status = "Zatím tu není žádný zdroj. Dlouhé OK > Zdroje"; m.dialog = null }
        }
        Dlg.Sources -> Popup("Moje zdroje", { m.dialog = null }, width = 760.dp) {
            if (m.sources.isEmpty()) Text("Zatím žádný zdroj.", color = Dim, fontSize = 17.sp, modifier = Modifier.padding(bottom = 8.dp))
            LazyColumn(Modifier.heightIn(max = 300.dp)) {
                itemsIndexed(m.sources, key = { _, s -> s.id }) { i, s ->
                    Column {
                        Btn(s.title() + if (s.name.isNotBlank()) "  (${s.kind.title})" else "", first = i == 0) { m.editSource(s) }
                        Text(stateOf(s), color = if (s.error.isNotEmpty() || s.epgError.isNotEmpty()) Accent else Dim, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
                    }
                }
            }
            if (m.busy.isNotEmpty()) Text(m.busy, color = Accent, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(vertical = 4.dp))
            Row {
                Box(Modifier.weight(1f).padding(end = 4.dp)) { Btn("Přidat zdroj", first = m.sources.isEmpty()) { m.dialog = Dlg.SourceKind } }
                Box(Modifier.weight(1f).padding(start = 4.dp)) { Btn("Zavřít") { m.dialog = null } }
            }
        }
        Dlg.SourceKind -> Popup("Co chceš přidat?", { m.dialog = Dlg.Sources }) {
            Btn("Playlist M3U (adresa nebo soubor)", first = true) { m.newSource(Kind.M3U) }
            Btn("Xtream Codes (server, uživatel, heslo)") { m.newSource(Kind.XTREAM) }
            Btn("Televizní program (adresa XMLTV)") { m.newSource(Kind.XMLTV) }
            Btn("Zpět") { m.dialog = Dlg.Sources }
        }
        Dlg.SourceEdit -> SourceForm(m)
        Dlg.SourceTargets -> Popup("Pro které zdroje program platí?", { m.dialog = Dlg.SourceEdit }, width = 700.dp) {
            val t = m.draft.targetIds()
            Text("U vybraných zdrojů má tento program přednost a jinde se nepoužije. Ruční volba u kanálu platí vždy.", color = Dim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
            Btn((if (t.isEmpty()) "✓  " else "     ") + "Všechny zdroje (automaticky)", first = true) { m.toggleTarget(null) }
            LazyColumn(Modifier.heightIn(max = 230.dp)) {
                itemsIndexed(m.sources.filter { it.kind != Kind.XMLTV }, key = { _, s -> s.id }) { _, s ->
                    Btn((if (s.id in t) "✓  " else "     ") + s.title() + if (s.name.isNotBlank()) "  (${s.kind.title})" else "") { m.toggleTarget(s.id) }
                }
            }
            Btn("Hotovo") { m.dialog = Dlg.SourceEdit }
        }
        is Dlg.SourceField -> {
            val s = m.draft; val back = { m.dialog = Dlg.SourceEdit }
            when (d.f) {
                Field.NAME -> TextInput(s.name, "Jen pro tebe, ať zdroje poznáš. Může zůstat prázdný.", { m.setField(d.f, it) }, back, "Název zdroje")
                Field.URL -> TextInput(s.url, when (s.kind) {
                    Kind.M3U -> "Adresa playlistu, začíná http:// nebo https://"
                    Kind.XTREAM -> "Adresa serveru i s portem, když ho máš. Můžeš vložit i celý odkaz s přihlášením."
                    Kind.XMLTV -> "Adresa programu, obvykle končí .xml nebo .xml.gz"
                }, { m.setField(d.f, it) }, back, if (s.kind == Kind.XTREAM) "Server" else "Adresa", url = true)
                Field.USER -> TextInput(s.user, "Uživatelské jméno", { m.setField(d.f, it) }, back, "Uživatel", url = true)
                Field.PASS -> TextInput(s.pass, "Uloží se jen v tomto zařízení.", { m.setField(d.f, it) }, back, "Heslo", secret = true)
                Field.EPG -> TextInput(s.epgUrl, "Nepovinné. Prázdné = program ze zdroje, pokud ho má.", { m.setField(d.f, it) }, back, "Adresa programu (XMLTV)", url = true)
            }
        }
        Dlg.SourceDelete -> Popup("Smazat zdroj ${m.draft.title()}?", { m.dialog = Dlg.SourceEdit }) {
            Text("Smažou se i jeho kanály, program a tvoje úpravy kanálů.", color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(bottom = 10.dp))
            Btn("Nechat být", first = true) { m.dialog = Dlg.SourceEdit }
            Btn("Smazat") { m.deleteDraft() }
        }
        else -> {}
    }
}

@Composable
private fun SourceForm(m: Model) {
    val s = m.draft
    val act = LocalContext.current as? MainActivity
    fun v(t: String) = t.ifBlank { "nevyplněno" }
    Popup(if (s.id == 0L) "Nový zdroj: ${s.kind.title}" else "Upravit: ${s.title()}", { m.dialog = if (m.sources.isEmpty()) Dlg.Welcome else Dlg.Sources }, width = 760.dp, scroll = true) {
        if (m.draftMsg.isNotEmpty()) Text(m.draftMsg, color = Accent, fontSize = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
        if (s.kind == Kind.M3U && s.file.isNotEmpty()) Btn("Soubor: ${s.file}", first = true) { act?.pickFile() }
        else Btn((if (s.kind == Kind.XTREAM) "Server: " else "Adresa: ") + v(s.url), first = true) { m.dialog = Dlg.SourceField(Field.URL) }
        if (s.kind == Kind.M3U) {
            if (s.file.isEmpty()) Btn("Vybrat soubor místo adresy") { if (act?.pickFile() != true) m.draftMsg = "Zařízení nemá správce souborů. Použij adresu." }
            else Btn("Zadat adresu místo souboru") { m.dialog = Dlg.SourceField(Field.URL) }
        }
        if (s.kind == Kind.XTREAM) {
            Btn("Uživatel: ${v(s.user)}") { m.dialog = Dlg.SourceField(Field.USER) }
            Btn("Heslo: ${if (s.pass.isEmpty()) "nevyplněno" else "••••••"}") { m.dialog = Dlg.SourceField(Field.PASS) }
            Btn("Formát vysílání: ${if (s.ts) "TS" else "HLS (m3u8)"}") { m.draft = s.copy(ts = !s.ts) }
            Btn("Filmy a seriály ze serveru: ${if (s.vod) "zapnuto" else "vypnuto"}") { m.draft = s.copy(vod = !s.vod) }
        }
        Btn("Uložit") { m.saveDraft() }
        if (s.id != 0L && s.kind != Kind.XMLTV && s.count > 0) Btn("Co z něj zobrazit (skupiny a kanály)") { m.openPickSource(s.id, fromForm = true) }
        if (s.kind != Kind.XMLTV) Btn("Program XMLTV: ${s.epgUrl.ifBlank { if (s.kind == Kind.XTREAM) "ze serveru" else if (s.epgAuto.isNotBlank()) "z playlistu" else "nevyplněno" }}") { m.dialog = Dlg.SourceField(Field.EPG) }
        if (s.kind == Kind.XMLTV || s.id != 0L) Btn("Program použít pro: " + targetName(s, m.sources)) { m.dialog = Dlg.SourceTargets }
        Btn("Název: ${v(s.name)}") { m.dialog = Dlg.SourceField(Field.NAME) }
        Row {
            Box(Modifier.weight(2f).padding(end = 4.dp)) { Btn("Posun programu: ${shiftName(s.shiftMin)}") { m.shiftDraft(0) } }
            Box(Modifier.weight(1f).padding(end = 4.dp)) { Btn("−30 min") { m.shiftDraft(-30) } }
            Box(Modifier.weight(1f)) { Btn("+30 min") { m.shiftDraft(30) } }
        }
        if (s.id != 0L) {
            Btn(if (s.enabled) "Zdroj je zapnutý" else "Zdroj je vypnutý") { m.toggleSource() }
            Btn("Smazat zdroj") { m.dialog = Dlg.SourceDelete }
        }
        Btn("Zpět bez uložení") { m.dialog = if (m.sources.isEmpty()) Dlg.Welcome else Dlg.Sources }
    }
}

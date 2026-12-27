package app.zivak.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** male tlacitko do radku (ostatni Btn jsou pres celou sirku) */
@Composable
private fun SBtn(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(if (f) Color(0x883A4658) else Color(0x22FFFFFF))
        .border(if (f) 2.dp else 0.dp, if (f) Accent else Color.Transparent, RoundedCornerShape(10.dp))
        .onFocusChanged { f = it.isFocused }
        .clickable { if (System.currentTimeMillis() - DialogClock.since > 800) onClick() else DialogClock.ignored++ }
        .padding(horizontal = 6.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 16.sp, maxLines = 1)
    }
}

@Composable
internal fun SubStyleDialog(m: Model) {
    val close = { m.dialog = null }
    var tick by remember { mutableIntStateOf(0) }
    Popup("Titulky: vzhled a časování", close, width = 640.dp) {
        Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF59616B)), contentAlignment = Alignment.Center) {
            Text("Ukázka titulků 123", color = Color(m.subColorInt()), fontSize = (20f * SUB_SIZE[m.subSize.coerceIn(0, SUB_SIZE.size - 1)]).sp,
                modifier = Modifier.background(Color(m.subBgInt())).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Spacer8()
        val on = tick >= 0 && m.subsOn()
        Btn(if (on) "Titulky: zapnuto (klepnutím vypnout)" else "Titulky: vypnuto (klepnutím zapnout)") { m.subsToggle(); tick++ }
        Btn("Barva: ${SUB_COLOR_NAMES[m.subColor.coerceIn(0, SUB_COLOR_NAMES.size - 1)]}") { m.subFromStyle = true; m.cycleSubColor() }
        Btn("Pozadí: ${SUB_BG_NAMES[m.subBg.coerceIn(0, SUB_BG_NAMES.size - 1)]}") { m.subFromStyle = true; m.cycleSubBg() }
        Btn("Velikost: ${SUB_SIZE_NAMES[m.subSize.coerceIn(0, SUB_SIZE.size - 1)]}") { m.cycleSubSize() }
        Btn("Výška: ${SUB_POS_NAMES[m.subPos.coerceIn(0, SUB_POS_NAMES.size - 1)]}") { m.cycleSubPos() }
        Text("Posun času: ${delayText(m.subDelay)}     plus = titulky později, mínus = dříve", color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SBtn("−1 s", Modifier.weight(1f)) { m.subDelayStep(-1000) }
            SBtn("−0,1", Modifier.weight(1f)) { m.subDelayStep(-100) }
            SBtn("+0,1", Modifier.weight(1f)) { m.subDelayStep(100) }
            SBtn("+1 s", Modifier.weight(1f)) { m.subDelayStep(1000) }
            SBtn("0", Modifier.weight(0.6f)) { m.subDelayStep(0) }
        }
        Spacer8()
        Btn("Uložit tento posun jako výchozí pro další videa") { m.saveSubDelayDefault() }
        Btn("Hotovo", first = true) { close() }
    }
}

@Composable
private fun Spacer8() = androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))

@Composable
internal fun FileInfoDialog(m: Model) {
    val close = { m.dialog = null }
    val rows = m.fileInfo().also { m.vodSize }
    Popup("Info o souboru", close, width = 760.dp) {
        if (rows.isEmpty()) Text("Teď se nic nepřehrává.", color = Dim, fontSize = 16.sp)
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(k, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(120.dp))
                Text(v, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            }
        }
        if (rows.isNotEmpty() && m.vodSize <= 0) Text("Velikost souboru server zatím neposlal.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer8()
        Btn("Zavřít", first = true) { close() }
    }
}

package com.geolgo.app.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import com.geolgo.app.ui.components.IconText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geolgo.app.domain.Josa
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.TimeKeys
import com.geolgo.app.ui.GelgoViewModel
import com.geolgo.app.ui.ScreenColumn
import com.geolgo.app.ui.components.ChoiceChips
import com.geolgo.app.ui.components.GCard
import com.geolgo.app.ui.components.SectionTitle
import com.geolgo.app.ui.components.Stat
import com.geolgo.app.ui.components.fmtMin
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText
import java.time.LocalDate

private val WEEK = listOf("월", "화", "수", "목", "금", "토", "일")
fun dayLabel(d: LocalDate, today: LocalDate) = if (d == today) "오늘" else WEEK[d.dayOfWeek.value - 1]

/** 사용 현황 조회 (UC-08) — 자녀 화면: 앱별 내역까지 */
@Composable
fun HistoryScreen(vm: GelgoViewModel, s: FamilyState) {
    val now = vm.clockNow()
    val days = TimeKeys.lastDays(now, 7)
    val today = days.last()
    val report = vm.childReport(s) // UsageQueryService.getUsageReport(childId, period)
    val stats = report.days
    var mode by remember { mutableStateOf("토큰") }
    var sel by remember { mutableIntStateOf(6) }

    ScreenColumn {
        Text("사용 기록", style = com.geolgo.app.ui.theme.GText.display, modifier = Modifier.padding(bottom = 10.dp))
        ChoiceChips(listOf("토큰", "시간"), mode, { it }) { mode = it }
        Spacer16()
        GCard {
            BarChart(
                values = stats.map { if (mode == "토큰") it.tokens else it.minutes },
                labels = days.map { dayLabel(it, today) },
                selected = sel, onSelect = { sel = it },
            )
        }
        val d = stats[sel]
        val apps = report.appsByDay[d.date].orEmpty()
        SectionTitle("${dayLabel(days[sel], today)} 사용", days[sel].toString())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("쓴 토큰", "${d.tokens}")
            Stat("사용 시간", fmtMin(d.minutes))
        }
        SectionTitle("앱별 내역")
        GCard {
            val rows = apps.sortedByDescending { if (mode == "토큰") it.tokens else it.seconds }
            if (rows.isEmpty()) Text("이날은 기록이 없어요", style = GText.small)
            val max = rows.maxOfOrNull { if (mode == "토큰") it.tokens else it.seconds }?.coerceAtLeast(1) ?: 1
            rows.forEach { a ->
                val value = if (mode == "토큰") a.tokens else a.seconds
                Column(Modifier.padding(vertical = 7.dp)) {
                    Row {
                        Text(a.label, style = GText.bodyBold, modifier = Modifier.weight(1f))
                        Text(if (mode == "토큰") "${a.tokens}토큰" else fmtMin(a.seconds / 60), style = GText.body)
                    }
                    Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(G.NavySoft)) {
                        Box(Modifier.fillMaxWidth(value.toFloat() / max).height(8.dp).clip(RoundedCornerShape(99.dp)).background(G.Navy))
                    }
                }
            }
        }
        IconText(Icons.Rounded.Lock, "앱별 기록은 ${Josa.call(s.childName)}만 볼 수 있어요. ${s.parentName}에게는 하루 전체 시간만 보여요.",
            GText.tiny, Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun Spacer16() = Box(Modifier.height(12.dp))

/** 7일 막대 그래프 */
@Composable
fun BarChart(values: List<Int>, labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val max = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Row(Modifier.fillMaxWidth().height(170.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEachIndexed { i, v ->
            val on = i == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom,
            ) {
                Text("$v", fontSize = 12.sp, color = if (on) G.Navy else G.Muted, fontWeight = FontWeight.Bold)
                Box(
                    Modifier.padding(vertical = 4.dp).fillMaxWidth()
                        .fillMaxHeight(0.62f * (v.toFloat() / max).coerceAtLeast(0.03f))
                        .clip(RoundedCornerShape(8.dp)).background(if (on) G.Navy else G.NavySoft)
                )
                Text(labels[i], fontSize = 12.sp, color = if (on) G.Navy else G.Muted,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal)
            }
        }
    }
}

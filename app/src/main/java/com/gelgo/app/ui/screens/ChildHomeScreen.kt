package com.gelgo.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gelgo.app.device.DeviceControl
import com.gelgo.app.device.LockActivity
import com.gelgo.app.domain.AppRule
import com.gelgo.app.domain.DeviceStatus
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.RewardStatus
import com.gelgo.app.domain.SubmissionStatus
import com.gelgo.app.infra.AppContainer
import com.gelgo.app.ui.GelgoViewModel
import com.gelgo.app.ui.ScreenColumn
import com.gelgo.app.ui.Tab
import com.gelgo.app.ui.components.AppIcon
import com.gelgo.app.ui.components.BtnStyle
import com.gelgo.app.ui.components.Dalto
import com.gelgo.app.ui.components.DaltoTalk
import com.gelgo.app.ui.components.GButton
import com.gelgo.app.ui.components.GCard
import com.gelgo.app.ui.components.HeroCard
import com.gelgo.app.ui.components.LedgerRow
import com.gelgo.app.ui.components.Mood
import com.gelgo.app.ui.components.SectionTitle
import com.gelgo.app.ui.components.Warn
import com.gelgo.app.ui.components.ago
import com.gelgo.app.ui.components.fmtMin
import com.gelgo.app.ui.components.fmtNum
import com.gelgo.app.ui.components.fmtX
import com.gelgo.app.ui.components.rich
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText
import kotlinx.coroutines.delay

/** 자녀 홈 — 잔액, 지금 시간대 배수, 앱별 분당 토큰, 최근 내역 */
@Composable
fun ChildHomeScreen(vm: GelgoViewModel, s: FamilyState, go: (Tab) -> Unit, openSettings: () -> Unit) {
    val context = LocalContext.current
    val now = vm.clockNow()
    val bal = LedgerMath.balance(s)
    val today = LedgerMath.today(s, now)
    val hour = LedgerMath.currentHour(s, now)
    val slot = s.agreement.slotAt(hour)
    var agonyFor by remember { mutableStateOf<AppRule?>(null) }

    ScreenColumn {
        ChildDaltoTalk(s, bal, slot.multiplier, slot.label)

        // AD-07: [1~3] 경고 · [0 이하] 차단
        when {
            bal < 0 -> Warn("🌙 잔액이 ${bal}토큰이에요. 먼저 받은 공부 토큰을 돌려줘서 그래요. 공부 보상이 들어오면 먼저 메워져요.", 2)
            bal == 0 -> Warn("🌙 토큰을 다 썼어요. 공부하면 다시 벌 수 있어요.", 2)
            LedgerMath.isLow(bal) -> Warn("⚠️ 토큰이 ${bal}개 남았어요. 다 쓰면 약속한 앱이 잠겨요.", 2)
        }

        HeroCard(
            "지금 가진 토큰", bal, bal.coerceAtLeast(0).toFloat() / (bal.coerceAtLeast(0) + today.tokens).coerceAtLeast(1),
            listOf("⏰ 지금은 ${slot.label} 시간 · ${fmtX(slot.multiplier)}", "오늘 ${today.tokens}토큰 · ${fmtMin(today.minutes)} 사용"),
        )

        val dev = s.device
        if (dev != null && (dev.status == DeviceStatus.PENDING || !AppContainer.session.monitorEnabled)) {
            Spacer(Modifier.height(12.dp))
            GCard(background = G.ButterL, border = G.ButterD, onClick = openSettings) {
                Text("📱 ${s.parentName}가 이 폰을 관리 기기로 등록하려고 해요", style = GText.bodyBold)
                Text("권한 3개(사용 정보 · 접근성 · 다른 앱 위에 표시)를 허용하면 등록이 끝나요. 눌러서 설정하기 ›", style = GText.small)
            }
        }

        SectionTitle("앱 쓰러 가기", "앱 배수 × 시간대 배수")
        s.agreement.appRules.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { rule ->
                    val cost = LedgerMath.costPerMinute(s.agreement, rule.packageName, hour)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White)
                            .border(1.dp, if (cost == 0.0) Color(0xFFBFE6CF) else G.Line, RoundedCornerShape(18.dp))
                            .clickable {
                                when {
                                    cost == 0.0 -> {
                                        if (!DeviceControl.launchApp(context, rule.packageName)) vm.toast("이 폰에 설치돼 있지 않아요")
                                    }
                                    LedgerMath.isBlocked(bal) -> context.startActivity(LockActivity.intent(context))
                                    else -> agonyFor = rule
                                }
                            }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppIcon(rule.packageName, rule.label, rule.colorArgb)
                        Text(rule.label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = G.Ink, maxLines = 1,
                            modifier = Modifier.padding(top = 6.dp))
                        Text(if (cost == 0.0) "무료" else "분당 ${fmtNum(cost)}토큰", fontSize = 12.sp,
                            color = if (cost == 0.0) G.Green else G.Muted, fontWeight = if (cost == 0.0) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GButton("📖 공부하고 토큰 벌기", { go(Tab.STUDY) }, Modifier.weight(1f), BtnStyle.YELLOW)
            GButton("🎁 보상 마켓", { go(Tab.MARKET) }, Modifier.weight(1f), BtnStyle.GHOST)
        }

        SectionTitle("최근 내역")
        GCard {
            val recent = s.transactions.sortedByDescending { it.createdAt }.take(6)
            if (recent.isEmpty()) Text("아직 내역이 없어요", style = GText.small)
            recent.forEach { LedgerRow(it, ago(it.createdAt)) }
        }
    }

    agonyFor?.let { rule ->
        AgonyDialog(s, rule, bal, hour,
            onNo = { agonyFor = null; vm.toast("멋져! 토큰을 지켰어 ✨") },
            onYes = {
                agonyFor = null
                vm.confirmApp(rule.packageName)
                if (!DeviceControl.launchApp(context, rule.packageName)) vm.toast("이 폰에 설치돼 있지 않아요")
            })
    }
}

@Composable
private fun ChildDaltoTalk(s: FamilyState, bal: Int, slotMult: Double, slotLabel: String) {
    val c = s.childName
    val waiting = s.submissions.count { it.waitingForParent || it.status == SubmissionStatus.AI_CHECKING }
    val goal = s.rewards.filter { it.status == RewardStatus.ACTIVE && it.cost > bal }.minByOrNull { it.cost }
    when {
        bal <= 0 -> DaltoTalk(Mood.WORRY, rich("${c}야, 토큰을 다 썼어. **공부하고 다시 벌어 보자!** 내가 옆에서 응원할게."), 2)
        LedgerMath.isLow(bal) -> DaltoTalk(Mood.WORRY, rich("토큰이 **${bal}개**밖에 안 남았어! 꼭 필요한 앱만 쓰자."), 2)
        slotMult > 1 -> DaltoTalk(Mood.SLEEPY, rich("지금은 $slotLabel 시간이라 토큰이 **${fmtX(slotMult)}**로 빠져. 오늘은 여기까지 하고 쉬는 건 어때?"))
        waiting > 0 -> DaltoTalk(Mood.HAPPY, rich("공부 인증 **${waiting}건**을 ${s.parentName}가 확인하고 있어. 조금만 기다려!"))
        goal != null -> DaltoTalk(Mood.WAVE, rich("${c}야 안녕! **${goal.emoji} ${goal.name}**까지 **${goal.cost - bal}토큰** 남았어."))
        else -> DaltoTalk(Mood.WAVE, rich("${c}야 안녕! 오늘도 우리 약속 지켜 보자 🤙"))
    }
}

/** 앱 열기 전 3초 고민 (화면 캡처 04) */
@Composable
fun AgonyDialog(s: FamilyState, rule: AppRule, bal: Int, hour: Int, onNo: () -> Unit, onYes: () -> Unit) {
    val slot = s.agreement.slotAt(hour)
    val cost = rule.multiplier * slot.multiplier
    var left by remember { mutableIntStateOf(3) }
    LaunchedEffect(rule.packageName) { while (left > 0) { delay(1000); left-- } }
    Dialog(onDismissRequest = onNo) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Dalto(Mood.THINK, 110.dp)
                Text(if (left > 0) "$left" else "✓", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(G.Coral).padding(horizontal = 10.dp, vertical = 2.dp))
            }
            Text("잠깐! 정말 ${rule.label}을(를) 열까?", style = GText.section, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Text(
                rich("지금은 분당 **${fmtNum(cost)}토큰**이 빠져요 (앱 ${fmtX(rule.multiplier)} · ${slot.label} ${fmtX(slot.multiplier)}).\n" +
                    "남은 토큰 ${bal}개면 약 **${(bal / cost).toInt()}분** 쓸 수 있어요."),
                style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton("안 쓸래요", onNo, Modifier.weight(1f), BtnStyle.LINE)
                GButton(if (left > 0) "${left}초만 생각해요…" else "그래도 쓸래요", onYes, Modifier.weight(1f), enabled = left == 0)
            }
        }
    }
}

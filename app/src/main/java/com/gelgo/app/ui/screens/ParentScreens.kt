package com.gelgo.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gelgo.app.domain.ExchangeStatus
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.RewardStatus
import com.gelgo.app.domain.Role
import com.gelgo.app.domain.StudySubmission
import com.gelgo.app.domain.SubmissionStatus
import com.gelgo.app.domain.TimeKeys
import com.gelgo.app.ui.GelgoViewModel
import com.gelgo.app.ui.ScreenColumn
import com.gelgo.app.ui.Tab
import com.gelgo.app.ui.components.BtnStyle
import com.gelgo.app.ui.components.BytesImage
import com.gelgo.app.ui.components.DaltoTalk
import com.gelgo.app.ui.components.GButton
import com.gelgo.app.ui.components.GCard
import com.gelgo.app.ui.components.HeroCard
import com.gelgo.app.ui.components.Mood
import com.gelgo.app.ui.components.SectionTitle
import com.gelgo.app.ui.components.Tag
import com.gelgo.app.ui.components.TagKind
import com.gelgo.app.ui.components.ago
import com.gelgo.app.ui.components.fmtMin
import com.gelgo.app.ui.components.rich
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText

/** 보호자 홈 — 자녀 잔액, 할 일, 7일 전체 사용 시간(앱 이름 비공개), 칭찬 토큰(UC-06) */
@Composable
fun ParentHomeScreen(vm: GelgoViewModel, s: FamilyState, go: (Tab) -> Unit) {
    val now = System.currentTimeMillis()
    val bal = LedgerMath.balance(s)
    val today = LedgerMath.today(s, now)
    val nStudy = s.submissions.count { it.waitingForParent }
    val nEx = s.exchanges.count { it.status == ExchangeStatus.REQUESTED }
    val nIdea = s.rewards.count { it.status == RewardStatus.CHILD_IDEA }
    val req = s.pendingRequest
    val needSign = (req != null && !req.signedBy(Role.PARENT)) || (req == null && s.agreement.signedBy(Role.PARENT) == null)
    val todo = buildList {
        if (nStudy > 0) add(Tab.APPROVE to "📖 공부 인증 ${nStudy}건 확인하기")
        if (nEx > 0) add(Tab.APPROVE to "🎁 보상 교환 신청 ${nEx}건")
        if (nIdea > 0) add(Tab.MARKET to "💡 ${s.childName}의 보상 아이디어 ${nIdea}건")
        if (needSign) add(Tab.PROMISE to "✍️ 약속에 서명하기")
    }

    ScreenColumn {
        if (todo.isNotEmpty()) DaltoTalk(Mood.HAPPY, rich("안녕하세요, ${s.parentName}! **확인할 일이 ${todo.size}건** 있어요. ${s.childName}가 기다리고 있어요."))
        else DaltoTalk(Mood.WAVE, rich("안녕하세요, ${s.parentName}! ${s.childName}는 오늘 **${fmtMin(today.minutes)}** 썼고 **${bal}토큰**이 남았어요."))

        if (vm.isFirebase && !s.childLinked) {
            GCard(Modifier.padding(bottom = 12.dp), background = G.ButterL, border = G.ButterD) {
                Text("${s.childName}의 폰을 연결해 주세요", style = GText.bodyBold)
                Text("자녀폰에서 걸고를 설치하고 \"자녀로 시작하기\"에 이 코드를 입력해요.", style = GText.small)
                Text(s.inviteCode.chunked(3).joinToString(" "), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }

        val ref = (bal + today.tokens).coerceAtLeast(1)
        HeroCard("${s.childName}가 가진 토큰", bal, bal.toFloat() / ref,
            listOf("오늘 차감률 ${today.tokens * 100 / ref}%", "오늘 사용 ${fmtMin(today.minutes)}"))

        if (todo.isNotEmpty()) {
            SectionTitle("확인할 일", "${todo.size}건")
            todo.forEach { (tab, label) ->
                GCard(Modifier.padding(bottom = 8.dp), onClick = { go(tab) }) {
                    Row { Text(label, style = GText.bodyBold, modifier = Modifier.weight(1f)); Text("›", style = GText.bodyBold) }
                }
            }
        }

        SectionTitle("최근 7일 전체 사용 시간", "분")
        val days = TimeKeys.lastDays(now, 7)
        GCard {
            BarChart(days.map { LedgerMath.dayStats(s, it.toString()).minutes }, days.map { dayLabel(it, days.last()) }, 6) {}
        }
        Text("🔒 ${s.childName}의 사생활을 위해 앱 이름별 기록은 보호자에게 보여주지 않아요.", style = GText.tiny,
            modifier = Modifier.padding(top = 10.dp))

        SectionTitle("칭찬 토큰", "골라서 줄 수 있어요")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(10, 20, 30).forEach { n -> GButton("+$n", { vm.grantBonus(n) }, Modifier.weight(1f), BtnStyle.YELLOW) }
        }
    }
}

/** 확인하기 — 공부 인증 승인·거절, 보상 교환 처리 */
@Composable
fun ApproveScreen(vm: GelgoViewModel, s: FamilyState) {
    val now = System.currentTimeMillis()
    val subs = s.submissions.filter { it.waitingForParent }.sortedBy { it.submittedAt }
    val checking = s.submissions.filter { it.status == SubmissionStatus.AI_CHECKING }
    val ex = s.exchanges.filter { it.status == ExchangeStatus.REQUESTED }
    val done = s.submissions.filter { it.decidedAt != null }.sortedByDescending { it.decidedAt }.take(5)

    ScreenColumn {
        Text("확인하기", style = GText.display)
        Text("승인하면 남은 토큰이 지급되고, 거절하면 먼저 준 토큰을 회수해요. AI 통과 건은 24시간 안에 확인하지 않으면 자동으로 지급돼요.",
            style = GText.small, modifier = Modifier.padding(top = 4.dp))

        SectionTitle("공부 인증", "${subs.size}건")
        if (subs.isEmpty()) GCard { Text("확인할 공부 인증이 없어요", style = GText.small) }
        subs.forEach { SubmissionCard(vm, it, now) }
        if (checking.isNotEmpty()) Text("AI가 확인 중인 인증 ${checking.size}건", style = GText.tiny, modifier = Modifier.padding(top = 4.dp))

        SectionTitle("보상 교환 신청", "${ex.size}건")
        if (ex.isEmpty()) GCard { Text("새 교환 신청이 없어요", style = GText.small) }
        ex.forEach { x ->
            val rw = s.reward(x.rewardId)
            GCard(Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(rw?.emoji ?: "🎁", fontSize = 26.sp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(rw?.name ?: "보상", style = GText.bodyBold)
                        Text("${rw?.cost ?: 0}토큰 보관 중 · ${ago(x.requestedAt, now)}", style = GText.tiny)
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GButton("제공 불가 (반환)", { vm.refuseExchange(x.id) }, Modifier.weight(1f), BtnStyle.RED, small = true)
                    GButton("지급 완료", { vm.deliverExchange(x.id) }, Modifier.weight(1f), small = true)
                }
            }
        }

        if (done.isNotEmpty()) {
            SectionTitle("최근 처리")
            GCard {
                done.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${d.subject} ${fmtMin(d.studyMinutes)} · ${d.totalPaid}토큰", style = GText.body, modifier = Modifier.weight(1f))
                        SubmissionStatusTag(d)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubmissionCard(vm: GelgoViewModel, sub: StudySubmission, now: Long) {
    var photo by remember(sub.id) { mutableStateOf<ByteArray?>(null) }
    var loaded by remember(sub.id) { mutableStateOf(false) }
    LaunchedEffect(sub.id) {
        if (sub.hasPhoto) photo = vm.loadPhoto(sub.id)
        loaded = true
    }
    GCard(Modifier.padding(bottom = 10.dp)) {
        if (sub.hasPhoto) {
            if (photo != null) BytesImage(photo, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)))
            else Box(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(12.dp)).background(G.NavySoft), contentAlignment = Alignment.Center) {
                Text(if (loaded) "사진을 불러오지 못했어요" else "사진 불러오는 중…", style = GText.small)
            }
        } else {
            Box(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(12.dp)).background(G.NavySoft), contentAlignment = Alignment.Center) {
                Text("사진 없음", style = GText.small)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("${sub.subject} · ${fmtMin(sub.studyMinutes)}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = G.Ink)
        Text("${ago(sub.submittedAt, now)} · 보상 ${sub.reward}토큰", style = GText.tiny, modifier = Modifier.padding(vertical = 4.dp))
        when {
            sub.status == SubmissionStatus.ADVANCE_PAID -> {
                Tag("AI 통과 · ${sub.advancePaid}토큰 선지급됨", TagKind.GREEN)
                sub.autoPayDueAt?.let { due ->
                    val h = ((due - now).coerceAtLeast(0) + TimeKeys.HOUR_MS - 1) / TimeKeys.HOUR_MS
                    Text("⏳ ${h}시간 뒤 확인이 없으면 남은 ${sub.reward - sub.advancePaid}토큰 자동 지급", style = GText.tiny,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
            sub.aiResult != null -> Tag("AI 보류 · 직접 확인 필요", TagKind.ORANGE)
            else -> Tag("AI 미사용 · 직접 확인", TagKind.NEUTRAL)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GButton("거절" + if (sub.advancePaid > 0) " (−${sub.advancePaid} 회수)" else "", { vm.rejectStudy(sub.id) },
                Modifier.weight(1f), BtnStyle.RED)
            GButton("승인 (+${sub.reward - sub.advancePaid})", { vm.approveStudy(sub.id) }, Modifier.weight(1.4f))
        }
    }
}


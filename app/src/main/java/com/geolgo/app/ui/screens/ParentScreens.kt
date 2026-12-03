package com.geolgo.app.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassEmpty
import com.geolgo.app.ui.components.IconText
import com.geolgo.app.ui.components.RewardIcon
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.geolgo.app.domain.Josa
import com.geolgo.app.domain.ExchangeStatus
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.LedgerMath
import com.geolgo.app.domain.RewardStatus
import com.geolgo.app.domain.Role
import com.geolgo.app.domain.DeviceStatus
import com.geolgo.app.domain.HomeworkSubmission
import com.geolgo.app.domain.newId
import com.geolgo.app.domain.SubmissionStatus
import com.geolgo.app.domain.TimeKeys
import com.geolgo.app.ui.GelgoViewModel
import com.geolgo.app.ui.ScreenColumn
import com.geolgo.app.ui.Tab
import com.geolgo.app.ui.components.BtnStyle
import com.geolgo.app.ui.components.BytesImage
import com.geolgo.app.ui.components.ChoiceChips
import com.geolgo.app.ui.components.PinkyTalk
import com.geolgo.app.ui.components.GButton
import com.geolgo.app.ui.components.GCard
import com.geolgo.app.ui.components.HeroCard
import com.geolgo.app.ui.components.Mood
import com.geolgo.app.ui.components.SectionTitle
import com.geolgo.app.ui.components.Tag
import com.geolgo.app.ui.components.TagKind
import com.geolgo.app.ui.components.ago
import com.geolgo.app.ui.components.fmtMin
import com.geolgo.app.ui.components.rich
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText

/**
 * 보호자 홈 — 자녀 잔액, 할 일, 7일 전체 사용 시간, 관리 기기 등록(UC-04), 추가 토큰 지급(UC-06).
 * 사용량은 ParentUsageSummary(앱 이름 필드가 없는 DTO)만 쓴다 — NFR-PRV-03 · FR-DASH-04 (수용 기준 2-3).
 */
@Composable
fun ParentHomeScreen(vm: GelgoViewModel, s: FamilyState, go: (Tab) -> Unit) {
    val sum = vm.parentSummary(s)
    val bal = sum.balance
    val nStudy = s.submissions.count { it.waitingForParent }
    val nEx = s.exchanges.count { it.status == ExchangeStatus.REQUESTED }
    val req = s.pendingRequest
    val needSign = (req != null && !req.signedBy(Role.PARENT)) || (req == null && s.agreement.signedBy(Role.PARENT) == null)
    var grantOpen by remember { mutableStateOf(false) }
    val todo = buildList {
        if (nStudy > 0) add(Triple(Tab.APPROVE, Icons.AutoMirrored.Rounded.MenuBook, "공부 인증 ${nStudy}건 확인하기"))
        if (nEx > 0) add(Triple(Tab.APPROVE, Icons.Rounded.CardGiftcard, "보상 교환 신청 ${nEx}건"))
        if (needSign) add(Triple(Tab.PROMISE, Icons.Rounded.Edit, "약속에 서명하기"))
    }

    ScreenColumn {
        if (todo.isNotEmpty()) PinkyTalk(Mood.HAPPY, rich("안녕하세요, ${s.parentName}! **확인할 일이 ${todo.size}건** 있어요. ${Josa.call(s.childName)}가 기다리고 있어요."))
        else PinkyTalk(Mood.WAVE, rich("안녕하세요, ${s.parentName}! ${Josa.call(s.childName)}는 오늘 **${fmtMin(sum.todayMinutes)}** 썼고 **${bal}토큰**이 남았어요."))

        if (vm.isFirebase && !s.childLinked) {
            GCard(Modifier.padding(bottom = 12.dp), background = G.ButterL, border = G.ButterD) {
                Text("${Josa.call(s.childName)}의 폰을 연결해 주세요", style = GText.bodyBold)
                Text("자녀폰에서 걸고를 설치하고 \"자녀로 시작하기\"에 이 코드를 입력해요.", style = GText.small)
                Text(s.inviteCode.chunked(3).joinToString(" "), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }

        val ref = (bal.coerceAtLeast(0) + sum.todayTokens).coerceAtLeast(1)
        HeroCard("${Josa.call(s.childName)}가 가진 토큰", bal, bal.coerceAtLeast(0).toFloat() / ref,
            listOf("오늘 쓴 토큰 ${sum.todayTokens}", "오늘 사용 ${fmtMin(sum.todayMinutes)}"))
        if (bal < 0) Text("먼저 받은 공부 토큰을 회수해서 잔액이 0보다 적어요. 이후 지급으로 먼저 메워져요.", style = GText.tiny,
            modifier = Modifier.padding(top = 6.dp))

        if (todo.isNotEmpty()) {
            SectionTitle("확인할 일", "${todo.size}건")
            todo.forEach { (tab, icon, label) ->
                GCard(Modifier.padding(bottom = 8.dp), onClick = { go(tab) }) {
                    Row { IconText(icon, label, GText.bodyBold, Modifier.weight(1f), tint = G.Navy2); Text("›", style = GText.bodyBold) }
                }
            }
        }

        DeviceRegistrationCard(vm, s)

        SectionTitle("최근 7일 전체 사용 시간", "분")
        val days = TimeKeys.lastDays(vm.clockNow(), 7)
        GCard {
            BarChart(sum.days.map { it.minutes }, days.map { dayLabel(it, days.last()) }, 6) {}
        }
        IconText(Icons.Rounded.Lock, "${Josa.call(s.childName)}의 사생활을 위해 앱 이름별 기록은 보호자에게 보여주지 않아요.", GText.tiny,
            Modifier.padding(top = 10.dp))

        SectionTitle("추가 토큰 주기", "사유를 꼭 적어요")
        GButton("추가 토큰 주기", { grantOpen = true }, Modifier.fillMaxWidth(), BtnStyle.YELLOW, icon = Icons.Rounded.Favorite)
    }

    if (grantOpen) GrantDialog(vm, s.childName) { grantOpen = false }
}

/** UC-04 — 부모가 등록을 시작하고(registerDevice), 자녀 폰이 권한 3개를 허용하면 활성 */
@Composable
private fun DeviceRegistrationCard(vm: GelgoViewModel, s: FamilyState) {
    val d = s.device
    SectionTitle("관리 기기", "UC-04")
    GCard {
        when {
            d == null -> {
                Text("${Josa.call(s.childName)}의 폰을 관리 기기로 등록하면, 약속한 앱을 쓸 때 토큰이 빠지고 다 쓰면 잠겨요.", style = GText.small)
                Spacer(Modifier.height(8.dp))
                GButton("관리 기기 등록 시작", { vm.registerDevice() }, Modifier.fillMaxWidth())
            }
            d.status == DeviceStatus.PENDING -> {
                Tag("등록 대기 · 자녀 폰 권한 허용 필요", TagKind.ORANGE)
                Text("자녀 폰 걸고 → 설정에서 권한 3개(사용 정보 · 접근성 · 다른 앱 위에 표시)를 허용하면 등록이 끝나요.",
                    style = GText.small, modifier = Modifier.padding(top = 6.dp))
                if (d.deviceId.isNotEmpty()) Text(
                    "지금 상태: 사용 정보 ${ok(d.usageAccess)} · 접근성 ${ok(d.accessibility)} · 다른 앱 위에 표시 ${ok(d.overlay)}",
                    style = GText.tiny, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                GButton("등록 취소", { vm.unregisterDevice() }, Modifier.fillMaxWidth(), BtnStyle.LINE, small = true)
            }
            else -> {
                Tag("등록 완료", TagKind.GREEN)
                Text("권한 3개 허용됨 · 앱 ${s.deviceApps.size}개 목록 받음", style = GText.small, modifier = Modifier.padding(top = 6.dp))
                s.deviceCommands.lastOrNull()?.let {
                    Text("최근 차단 결과: ${it.osResult}", style = GText.tiny, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private fun ok(b: Boolean) = if (b) "✓" else "✗"

/** UC-06 — 토큰 · 사유 입력 후 확인. 사유가 없으면 지급 불가(4-9), 같은 창에서 두 번 눌러도 1회(4-10) */
@Composable
private fun GrantDialog(vm: GelgoViewModel, child: String, onClose: () -> Unit) {
    val key = remember { newId("g_") }
    var amount by remember { mutableIntStateOf(10) }
    var reason by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(18.dp)) {
            Text("${child}에게 추가 토큰", style = GText.section)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(listOf(10, 20, 30, 50), amount, { "+$it" }) { amount = it }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(reason, { reason = it.take(40) }, label = { Text("사유 (필수, 예: 동생 숙제를 도와줌)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            GButton("+$amount 토큰 보내기", { vm.grant(amount, reason, key, onClose) }, Modifier.fillMaxWidth(),
                enabled = reason.isNotBlank())
            if (reason.isBlank()) Text("사유를 적어야 보낼 수 있어요", style = GText.tiny, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** 확인하기 — 공부 인증 승인·거절(UC-05 후반), 보상 교환 제공·거부(UC-09) */
@Composable
fun ApproveScreen(vm: GelgoViewModel, s: FamilyState) {
    val now = vm.clockNow()
    val subs = s.submissions.filter { it.waitingForParent }.sortedBy { it.submittedAt }
    val checking = s.submissions.filter { it.status == SubmissionStatus.AI_CHECKING }
    val ex = s.exchanges.filter { it.status == ExchangeStatus.REQUESTED }
    val delivered = s.exchanges.filter { it.status == ExchangeStatus.DELIVERED }
    val done = s.submissions.filter { it.decidedAt != null && it.status != SubmissionStatus.SUPERSEDED }
        .sortedByDescending { it.decidedAt }.take(5)
    var rejecting by remember { mutableStateOf<HomeworkSubmission?>(null) }

    ScreenColumn {
        Text("확인하기", style = GText.display)
        Text("승인하면 남은 토큰이 지급되고, 거절하면 먼저 준 토큰을 회수해요(잔액이 모자라도 회수 — 0보다 적어질 수 있어요). " +
            "24시간 안에 확인하지 않으면 자동으로 지급돼요.", style = GText.small, modifier = Modifier.padding(top = 4.dp))

        SectionTitle("공부 인증", "${subs.size}건")
        if (subs.isEmpty()) GCard { Text("확인할 공부 인증이 없어요", style = GText.small) }
        subs.forEach { sub -> SubmissionCard(vm, sub, now) { rejecting = sub } }
        if (checking.isNotEmpty()) Text("AI가 확인 중인 인증 ${checking.size}건", style = GText.tiny, modifier = Modifier.padding(top = 4.dp))

        SectionTitle("보상 교환 신청", "${ex.size}건")
        if (ex.isEmpty()) GCard { Text("새 교환 신청이 없어요", style = GText.small) }
        ex.forEach { x ->
            val rw = s.reward(x.rewardId)
            GCard(Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RewardIcon(rw?.emoji, 44.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(rw?.name ?: "보상", style = GText.bodyBold)
                        Text("${rw?.cost ?: 0}토큰 차감됨 · ${ago(x.requestedAt, now)}", style = GText.tiny)
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GButton("거부 (+${rw?.cost ?: 0} 환불)", { vm.refuseExchange(x.id) }, Modifier.weight(1f), BtnStyle.RED, small = true)
                    GButton("제공함", { vm.reportProvided(x.id) }, Modifier.weight(1f), small = true)
                }
            }
        }
        if (delivered.isNotEmpty()) Text("${Josa.call(s.childName)}가 수령 확인을 기다리는 보상 ${delivered.size}건", style = GText.tiny,
            modifier = Modifier.padding(top = 4.dp))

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

    rejecting?.let { sub -> RejectDialog(sub, onClose = { rejecting = null }) { reason -> vm.rejectStudy(sub.id, reason); rejecting = null } }
}

/** 반려 [사유 있음] / −A 회수 (SM-07) */
@Composable
private fun RejectDialog(sub: HomeworkSubmission, onClose: () -> Unit, onReject: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(18.dp)) {
            Text("공부 인증 거절", style = GText.section)
            Text(rich(if (sub.advancePaid > 0) "먼저 준 **${sub.advancePaid}토큰**을 회수해요. 잔액이 모자라면 0보다 적어질 수 있어요."
                else "아직 준 토큰은 없어요."), style = GText.body, modifier = Modifier.padding(vertical = 8.dp))
            OutlinedTextField(reason, { reason = it.take(60) }, label = { Text("거절 사유 (필수)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            GButton("거절" + if (sub.advancePaid > 0) " (−${sub.advancePaid} 회수)" else "", { onReject(reason) },
                Modifier.fillMaxWidth(), BtnStyle.RED, enabled = reason.isNotBlank())
        }
    }
}

@Composable
private fun SubmissionCard(vm: GelgoViewModel, sub: HomeworkSubmission, now: Long, onReject: () -> Unit) {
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
        Text("${ago(sub.submittedAt, now)} · 보상 T ${sub.reward}토큰 · 선지급 A ${sub.advancePaid}토큰" +
            if (sub.replaces != null) " · 사진 교체됨" else "", style = GText.tiny, modifier = Modifier.padding(vertical = 4.dp))
        when {
            sub.status == SubmissionStatus.ADVANCE_PAID -> Tag("AI 통과 · ${sub.advancePaid}토큰 선지급됨", TagKind.GREEN)
            sub.aiResult != null -> Tag("AI 보류 · 직접 확인 필요", TagKind.ORANGE)
            else -> Tag("AI 미사용 · 직접 확인", TagKind.NEUTRAL)
        }
        sub.autoPayDueAt?.let { due ->
            val h = ((due - now).coerceAtLeast(0) + TimeKeys.HOUR_MS - 1) / TimeKeys.HOUR_MS
            IconText(Icons.Rounded.HourglassEmpty, "${h}시간 뒤 확인이 없으면 ${sub.reward - sub.advancePaid}토큰 자동 지급", GText.tiny,
                Modifier.padding(top = 4.dp))
        }
        // HCI 원리 3: 버튼에 결과를 미리 적는다
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GButton("거절" + if (sub.advancePaid > 0) " (−${sub.advancePaid} 회수)" else "", onReject, Modifier.weight(1f), BtnStyle.RED)
            GButton("승인 (+${sub.reward - sub.advancePaid})", { vm.approveStudy(sub.id) }, Modifier.weight(1.4f))
        }
    }
}

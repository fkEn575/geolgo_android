package com.geolgo.app.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Add
import com.geolgo.app.ui.components.IconText
import androidx.compose.material3.Icon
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.geolgo.app.domain.Josa
import com.geolgo.app.domain.AgreementVersion
import com.geolgo.app.domain.AppCategory
import com.geolgo.app.domain.AppRule
import com.geolgo.app.domain.Defaults
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.LedgerMath
import com.geolgo.app.domain.Role
import com.geolgo.app.domain.Signature
import com.geolgo.app.infra.AppContainer
import com.geolgo.app.ui.GelgoViewModel
import com.geolgo.app.ui.ScreenColumn
import com.geolgo.app.ui.components.AppIcon
import com.geolgo.app.ui.components.Base64Image
import com.geolgo.app.ui.components.BtnStyle
import com.geolgo.app.ui.components.ChoiceChips
import com.geolgo.app.ui.components.Pinky
import com.geolgo.app.ui.components.PinkyTalk
import com.geolgo.app.ui.components.GButton
import com.geolgo.app.ui.components.GCard
import com.geolgo.app.ui.components.Mood
import com.geolgo.app.ui.components.SectionTitle
import com.geolgo.app.ui.components.SignatureDialog
import com.geolgo.app.ui.components.Tag
import com.geolgo.app.ui.components.TagKind
import com.geolgo.app.ui.components.fmtNum
import com.geolgo.app.ui.components.fmtX
import com.geolgo.app.ui.components.rich
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SignAction { CURRENT, PROPOSE, PROPOSAL }

/**
 * 우리 가족 약속 (UC-03 사용 규칙 합의).
 * 약정 버전은 불변 — 바꾸려면 한쪽이 제안 + 서명, 다른 쪽이 서명하면 새 버전이 적용된다.
 */
@Composable
fun PromiseScreen(vm: GelgoViewModel, s: FamilyState, role: Role) {
    var editing by remember { mutableStateOf<AgreementVersion?>(null) }
    var signing by remember { mutableStateOf<SignAction?>(null) }
    var applied by remember { mutableStateOf<Int?>(null) }

    // 첫 약속(두 사람 서명 전, 온보딩)에는 제안이 없다: 보호자가 정하기 화면에서 바로 고치고(고칠 때마다 저장 → 자녀 폰에 실시간),
    // 자녀는 그 약속을 보고 서명한다. 두 사람이 서명한 뒤 [약속 다시 제안하기]부터 같은 화면으로 제안·합의한다.
    val firstSetup = !s.agreement.fullySigned
    val draft = editing
    if (firstSetup && role == Role.PARENT) {
        RuleEdit(vm, s, role, s.agreement, firstSetup = true,
            onChange = { vm.setupAgreement(it) }, onCancel = {}, onSend = { signing = SignAction.CURRENT })
    } else if (!firstSetup && draft != null) {
        RuleEdit(vm, s, role, draft, firstSetup = false,
            onChange = { editing = it }, onCancel = { editing = null }, onSend = { signing = SignAction.PROPOSE })
    } else {
        PromiseView(s, role,
            onEdit = { editing = s.agreement },
            onSignCurrent = { signing = SignAction.CURRENT },
            onSignProposal = { signing = SignAction.PROPOSAL },
            onWithdraw = { msg -> vm.withdrawProposal(msg) })
    }

    signing?.let { action ->
        SignatureDialog(
            when (action) {
                SignAction.CURRENT -> "약속에 서명하기"
                SignAction.PROPOSE -> "제안에 서명하기"
                SignAction.PROPOSAL -> "새 약속에 서명하기"
            },
            onDismiss = { signing = null },
        ) { png ->
            signing = null
            when (action) {
                SignAction.CURRENT -> vm.signCurrent(role, png)
                SignAction.PROPOSE -> editing?.let { vm.propose(role, it, png); editing = null }
                SignAction.PROPOSAL -> vm.signProposal(role, png) { v -> applied = v }
            }
        }
    }

    applied?.let { v ->
        Dialog(onDismissRequest = { applied = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Pinky(Mood.PROMISE, 130.dp)
                Text("새끼손가락 걸고, 약속 완료!", style = GText.section, modifier = Modifier.padding(top = 8.dp))
                Text("약속 v$v 이(가) 지금부터 적용돼요.", style = GText.body, modifier = Modifier.padding(vertical = 10.dp))
                GButton("확인", { applied = null }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PromiseView(
    s: FamilyState, role: Role,
    onEdit: () -> Unit, onSignCurrent: () -> Unit, onSignProposal: () -> Unit, onWithdraw: (String) -> Unit,
) {
    val cur = s.agreement
    val req = if (cur.fullySigned) s.pendingRequest else null // 첫 약속에는 제안이 없다
    val view = req?.proposal ?: cur
    val other = if (role == Role.CHILD) Role.PARENT else Role.CHILD
    val hour = LedgerMath.currentHour(s, System.currentTimeMillis())

    ScreenColumn {
        if (req == null) PinkyTalk(Mood.PROMISE, rich(
            if (!cur.fullySigned) "${Josa.pick(s.parentName, "이", "가")} 정한 첫 약속이야. 읽어 보고 **서명**해 줘! 바꾸고 싶은 건 둘 다 서명한 뒤에 제안할 수 있어."
            else if (role == Role.CHILD) "${Josa.pick(s.parentName, "이랑", "랑")} 새끼손가락 걸고 정한 약속이야. 바꾸고 싶으면 **제안**해 봐!"
            else "${Josa.call(s.childName)}와 함께 서명한 약속이에요. 바꿀 때도 두 사람 모두 서명해요."))
        Text("우리 가족 약속", style = GText.display, modifier = Modifier.padding(bottom = 10.dp))

        if (req != null) {
            val needMe = !req.signedBy(role)
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (needMe) G.Navy else G.Butter).padding(14.dp)
            ) {
                Text(if (needMe) "${s.nameOf(req.proposedBy)}의 약속 변경 제안" else "${s.nameOf(other)}의 서명을 기다리고 있어요",
                    fontWeight = FontWeight.ExtraBold, color = if (needMe) Color.White else G.Navy, fontSize = 15.sp)
                Text(if (needMe) "바뀐 부분(노란색)을 보고 서명하면 바로 적용돼요" else "두 사람 모두 서명해야 새 약속이 적용돼요",
                    color = if (needMe) Color(0xFFC9D3F4) else Color(0xFF6B5A1E), fontSize = 13.sp)
            }
        }

        GCard {
            Text(if (req != null) "새 약속 (제안 v${view.version})" else "약속 v${view.version}", style = GText.bodyBold)
            Text(rich("1분마다 **앱 배수 × 시간대 배수**만큼 토큰이 빠져요"), style = GText.small)
        }

        SectionTitle("하루 기본 토큰", "매일 자동 지급")
        GCard {
            ValueRow("매일 받는 토큰", "${view.dailyBaseTokens}토큰",
                if (req != null && view.dailyBaseTokens != cur.dailyBaseTokens) "${cur.dailyBaseTokens}토큰" else null)
            ConversionPreview(view, view.dailyBaseTokens)
        }

        SectionTitle("앱 배수", "0 = 무료(학습 앱)")
        GCard {
            view.appRules.forEach { a ->
                val old = cur.ruleFor(a.packageName)?.multiplier
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.packageName, a.label, a.colorArgb, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(a.label, style = GText.bodyBold)
                        Text(a.category.label, style = GText.tiny)
                    }
                    MultValue(if (a.multiplier == 0.0) "무료" else fmtX(a.multiplier),
                        if (req != null && old != a.multiplier) (old?.let { if (it == 0.0) "무료" else fmtX(it) } ?: "새 앱") else null)
                }
            }
            if (req != null) cur.appRules.filter { o -> view.appRules.none { it.packageName == o.packageName } }.forEach {
                Text("− ${it.label} (약속에서 빠짐)", style = GText.small.copy(textDecoration = TextDecoration.LineThrough))
            }
        }

        SectionTitle("시간대 배수")
        GCard {
            view.timeSlots.forEach { t ->
                val old = cur.timeSlots.firstOrNull { it.id == t.id }?.multiplier
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (t.id == "night") Icons.Rounded.Bedtime else Icons.Rounded.WbSunny, null, tint = G.Navy2, modifier = Modifier.padding(end = 10.dp).size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.label, style = GText.bodyBold)
                            if (t.contains(hour)) { Spacer(Modifier.size(6.dp)); Tag("지금", TagKind.YELLOW) }
                        }
                        Text(t.rangeText, style = GText.tiny)
                    }
                    MultValue(fmtX(t.multiplier), if (req != null && old != t.multiplier) old?.let(::fmtX) else null)
                }
            }
        }

        SectionTitle("공부 보상")
        GCard {
            ValueRow("공부 1분당", "${fmtNum(view.studyRewardRate)}토큰",
                if (req != null && view.studyRewardRate != cur.studyRewardRate) "${fmtNum(cur.studyRewardRate)}토큰" else null)
            IconText(Icons.AutoMirrored.Rounded.MenuBook, "30분 공부하면 +${LedgerMath.studyReward(30, view.studyRewardRate)}토큰 (스톱워치로 잰 시간 기준)",
                GText.small, Modifier.padding(top = 4.dp))
        }

        SectionTitle("서명")
        val sigP = if (req != null) req.records.firstOrNull { it.role == Role.PARENT } else cur.signedBy(Role.PARENT)
        val sigC = if (req != null) req.records.firstOrNull { it.role == Role.CHILD } else cur.signedBy(Role.CHILD)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SigBox(Modifier.weight(1f), "보호자 · ${s.parentName}", sigP)
            SigBox(Modifier.weight(1f), "자녀 · ${s.childName}", sigC)
        }
        Spacer(Modifier.height(14.dp))

        when {
            req != null && !req.signedBy(role) -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton("다시 이야기해요", { onWithdraw("지금 약속을 그대로 유지해요") }, Modifier.weight(1f), BtnStyle.LINE)
                GButton("서명하고 약속하기", onSignProposal, Modifier.weight(1.5f), icon = Icons.Rounded.Handshake)
            }
            req != null && req.proposedBy == role ->
                GButton("제안 취소하기", { onWithdraw("제안을 취소했어요") }, Modifier.fillMaxWidth(), BtnStyle.LINE)
            req == null -> {
                if (cur.signedBy(role) == null) {
                    GButton("이 약속에 서명하기", onSignCurrent, Modifier.fillMaxWidth(), icon = Icons.Rounded.Handshake)
                    Spacer(Modifier.height(8.dp))
                }
                if (cur.fullySigned) GButton("약속 다시 제안하기", onEdit, Modifier.fillMaxWidth(), BtnStyle.GHOST, icon = Icons.Rounded.Edit)
                else if (cur.signedBy(role) != null) Text("서명했어요. ${s.nameOf(other)}의 서명을 기다리고 있어요.", style = GText.body)
            }
        }
        Text("약속은 보호자와 자녀가 모두 서명해야 적용돼요. 바꿀 때도 다시 서명해요. 이전 약속은 지워지지 않고 버전으로 남아요.",
            style = GText.tiny, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun ValueRow(label: String, value: String, old: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = GText.bodyBold, modifier = Modifier.weight(1f))
        MultValue(value, old)
    }
}

/** 값 표시 — 바뀐 값은 옛 값 취소선 + 노란 배경 */
@Composable
private fun MultValue(value: String, old: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (old != null) Text(old, style = GText.small.copy(textDecoration = TextDecoration.LineThrough), modifier = Modifier.padding(end = 6.dp))
        Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = G.Navy,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (old != null) G.Butter else Color.Transparent)
                .padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** 환산 미리보기(D-164): 기본 토큰으로 가장 비싼 앱을 시간대별로 몇 분 쓸 수 있나 */
@Composable
private fun ConversionPreview(a: AgreementVersion, tokens: Int) {
    val app = a.appRules.maxByOrNull { it.multiplier } ?: return
    if (app.multiplier <= 0 || tokens <= 0) return
    val parts = a.timeSlots.joinToString(" · ") { t -> "${t.label} ${LedgerMath.minutesFor(tokens, a, app, t) ?: 0}분" }
    IconText(Icons.Rounded.Autorenew, "${tokens}토큰이면 ${app.label}(${fmtX(app.multiplier)}) — $parts", GText.small,
        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(G.ButterL).padding(8.dp))
}

@Composable
private fun SigBox(modifier: Modifier, who: String, sig: Signature?) {
    val fmt = remember { SimpleDateFormat("yyyy.M.d HH:mm", Locale.KOREA) }
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (sig != null) Color.White else G.NavySoft)
            .border(1.dp, if (sig != null) G.Green else G.Line, RoundedCornerShape(16.dp)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
            if (sig?.imagePngBase64 != null) Base64Image(sig.imagePngBase64, Modifier.fillMaxWidth().height(56.dp))
            else Icon(if (sig != null) Icons.Rounded.Check else Icons.Rounded.Edit, null, tint = if (sig != null) G.Green else G.Muted, modifier = Modifier.size(26.dp))
        }
        Text(who, style = GText.bodyBold.copy(fontSize = 13.sp), textAlign = TextAlign.Center)
        Text(if (sig != null) fmt.format(Date(sig.signedAt)) + " 서명" else "서명 전", style = GText.tiny)
        if (sig != null) Text("#" + sig.signatureHash.take(10), style = GText.tiny.copy(fontSize = 10.sp))
    }
}

// ───────────────────────── 약속 바꾸기 ─────────────────────────

@Composable
private fun RuleEdit(
    vm: GelgoViewModel, s: FamilyState, role: Role, d: AgreementVersion, firstSetup: Boolean,
    onChange: (AgreementVersion) -> Unit, onCancel: () -> Unit, onSend: () -> Unit,
) {
    var addOpen by remember { mutableStateOf(false) }
    val mySigned = firstSetup && s.agreement.signedBy(role) != null
    ScreenColumn {
        if (!firstSetup) Row(verticalAlignment = Alignment.CenterVertically) {
            GButton("‹ 취소", onCancel, style = BtnStyle.LINE, small = true)
        }
        Text(if (firstSetup) "약속 정하기" else "약속 다시 제안하기", style = GText.display, modifier = Modifier.padding(top = 10.dp))
        Text(if (firstSetup) "토큰, 제한할 앱, 시간대를 정하고 서명해요. ${Josa.call(s.childName)}는 보고 서명해요."
             else "바꾸고 싶은 값을 고른 뒤 서명해서 보내요. 상대도 서명하면 새 약속이 적용돼요.", style = GText.small)

        SectionTitle("1. 하루 기본 토큰")
        GCard {
            ChoiceChips(Defaults.BASE_OPTIONS, d.dailyBaseTokens, { "$it" }) { onChange(d.copy(dailyBaseTokens = it)) }
            ConversionPreview(d, d.dailyBaseTokens)
        }

        SectionTitle("2. 제한할 앱", "${Josa.call(s.childName)}의 폰 앱")
        GCard {
            GButton("제한할 앱 추가하기", { addOpen = true }, Modifier.fillMaxWidth(), BtnStyle.YELLOW, icon = Icons.Rounded.Add)
            Text("배수가 클수록 토큰이 빨리 줄어요. 무료(0)는 토큰을 안 써요. 필요 없는 앱은 [빼기]로 지워요.",
                style = GText.tiny, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            if (d.appRules.isEmpty()) Text("아직 넣은 앱이 없어요.", style = GText.body, modifier = Modifier.padding(vertical = 8.dp))
            d.appRules.forEachIndexed { i, a ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.packageName, a.label, a.colorArgb, 30.dp)
                        Text(a.label, style = GText.bodyBold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        GButton("빼기", { onChange(d.copy(appRules = d.appRules.filterIndexed { j, _ -> j != i })) },
                            style = BtnStyle.RED, small = true)
                    }
                    Spacer(Modifier.height(6.dp))
                    ChoiceChips(Defaults.APP_OPTIONS, a.multiplier, { if (it == 0.0) "무료" else fmtX(it) }) { m ->
                        onChange(d.copy(appRules = d.appRules.mapIndexed { j, r -> if (j == i) r.copy(multiplier = m) else r }))
                    }
                }
            }
        }

        SectionTitle("3. 시간대 배수")
        GCard {
            d.timeSlots.forEachIndexed { i, t ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text("${t.label}  ${t.rangeText}", style = GText.bodyBold)
                    Spacer(Modifier.height(6.dp))
                    ChoiceChips(Defaults.SLOT_OPTIONS, t.multiplier, ::fmtX) { m ->
                        onChange(d.copy(timeSlots = d.timeSlots.mapIndexed { j, x -> if (j == i) x.copy(multiplier = m) else x }))
                    }
                }
            }
        }

        SectionTitle("4. 공부 보상 (1분당 토큰)")
        GCard {
            ChoiceChips(Defaults.RATE_OPTIONS, d.studyRewardRate, ::fmtNum) { onChange(d.copy(studyRewardRate = it)) }
        }

        Spacer(Modifier.height(16.dp))
        if (firstSetup) {
            GButton(if (mySigned) "서명했어요" else "이 약속에 서명하기", onSend, Modifier.fillMaxWidth(),
                enabled = !mySigned, icon = Icons.Rounded.Handshake)
            Text(if (mySigned) "${Josa.call(s.childName)}의 서명을 기다리고 있어요. 여기서 고치면 두 사람 모두 다시 서명해요."
                 else "고친 내용은 ${Josa.call(s.childName)}의 폰에도 바로 보여요. 두 사람 모두 서명하면 약속이 시작돼요.",
                style = GText.tiny, modifier = Modifier.padding(top = 6.dp))
        } else {
            GButton("서명하고 제안 보내기", onSend, Modifier.fillMaxWidth(), enabled = !d.sameRulesAs(s.agreement), icon = Icons.Rounded.Edit)
            if (d.sameRulesAs(s.agreement)) Text("아직 바뀐 내용이 없어요", style = GText.tiny, modifier = Modifier.padding(top = 6.dp))
        }
    }

    if (addOpen) {
        val candidates = s.deviceApps.filter { app -> d.appRules.none { it.packageName == app.packageName } && app.packageName !in Defaults.ALWAYS_EXCLUDED }
        Dialog(onDismissRequest = { addOpen = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(18.dp)) {
                Text("약속에 넣을 앱", style = GText.section)
                Text("${Josa.call(s.childName)}의 폰에 설치된 앱이에요. 넣은 앱만 토큰이 빠지고 잠겨요.", style = GText.small,
                    modifier = Modifier.padding(vertical = 6.dp))
                if (candidates.isEmpty()) {
                    Text("아직 앱 목록이 없어요. ${Josa.call(s.childName)}의 폰에서 걸고를 열면 앱 목록이 자동으로 올라와요.", style = GText.body)
                    if (!vm.isFirebase || AppContainer.session.role == Role.CHILD.name) {
                        Spacer(Modifier.height(8.dp))
                        GButton("이 폰의 앱 목록 보내기", { vm.reportPermission() }, Modifier.fillMaxWidth(), BtnStyle.GHOST, small = true)
                    }
                }
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    candidates.forEach { app ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                onChange(d.copy(appRules = d.appRules + AppRule(app.packageName, app.label, AppCategory.OTHER, 1.0,
                                    Defaults.colorFor(app.packageName))))
                                addOpen = false
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(app.packageName, app.label, Defaults.colorFor(app.packageName), 32.dp)
                            Text(app.label, style = GText.body, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                GButton("닫기", { addOpen = false }, Modifier.fillMaxWidth(), BtnStyle.LINE, small = true)
            }
        }
    }
}

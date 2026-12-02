package com.geolgo.app.ui.screens

import com.geolgo.app.ui.components.RewardIcon
import com.geolgo.app.ui.components.REWARD_ICON_KEYS
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.geolgo.app.domain.Josa
import com.geolgo.app.domain.ExchangeStatus
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.LedgerMath
import com.geolgo.app.domain.RewardItem
import com.geolgo.app.domain.newId
import com.geolgo.app.domain.RewardStatus
import com.geolgo.app.domain.Role
import com.geolgo.app.ui.GelgoViewModel
import com.geolgo.app.ui.ScreenColumn
import com.geolgo.app.ui.components.BtnStyle
import com.geolgo.app.ui.components.ChoiceChips
import com.geolgo.app.ui.components.Coin
import com.geolgo.app.ui.components.PinkyTalk
import com.geolgo.app.ui.components.GButton
import com.geolgo.app.ui.components.GCard
import com.geolgo.app.ui.components.Mood
import com.geolgo.app.ui.components.SectionTitle
import com.geolgo.app.ui.components.Stat
import com.geolgo.app.ui.components.Tag
import com.geolgo.app.ui.components.TagKind
import com.geolgo.app.ui.components.ago
import com.geolgo.app.ui.components.rich
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText

/**
 * 보상 마켓 (기능 6 · UC-09, D-163).
 *  보호자: 자녀와 이야기해서 정한 보상을 등록 → 바로 마켓에 올라감 (자녀 동의 버튼 없음, 6-1)
 *          교환 신청 → [제공함] / [거부(환불)]
 *  자녀: 교환 신청(토큰 즉시 차감) → 부모 제공 → [받았어요] 수령 확인(6-5)
 */
@Composable
fun MarketScreen(vm: GelgoViewModel, s: FamilyState, role: Role) {
    var addOpen by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<RewardItem?>(null) }
    val bal = LedgerMath.balance(s)
    val active = s.rewards.filter { it.status == RewardStatus.ACTIVE }.sortedBy { it.cost }

    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Text(if (role == Role.CHILD) "보상 마켓" else "보상 마켓 관리", style = GText.display, modifier = Modifier.weight(1f))
            if (role == Role.PARENT) GButton("+ 보상 등록", { addOpen = true }, style = BtnStyle.PRIMARY, small = true)
        }

        if (role == Role.CHILD) {
            val can = active.count { it.cost <= bal }
            val goal = active.firstOrNull { it.cost > bal }
            when {
                can > 0 -> PinkyTalk(Mood.CHEER, rich("지금 바꿀 수 있는 보상이 **${can}개** 있어! 신청하면 토큰이 바로 빠지고, 못 받게 되면 돌려줄게."))
                goal != null -> PinkyTalk(Mood.HAPPY, rich("**${goal.name}**까지 **${goal.cost - bal.coerceAtLeast(0)}토큰**! ${Josa.pick(s.parentName, "이랑", "랑")} 같이 정한 보상만 여기 있어."))
                else -> PinkyTalk(Mood.WAVE, rich("갖고 싶은 보상이 있으면 ${s.parentName}에게 말해 봐. 같이 정해서 등록해 줄 거야."))
            }

            val ex = s.exchanges.sortedByDescending { it.requestedAt }.take(8)
            if (ex.isNotEmpty()) {
                SectionTitle("내 교환 신청")
                GCard {
                    ex.forEach { x ->
                        val rw = s.reward(x.rewardId)
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RewardIcon(rw?.emoji, 40.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(rw?.name ?: "보상", style = GText.bodyBold)
                                Text("${rw?.cost ?: 0}토큰 · ${ago(x.requestedAt)}", style = GText.tiny)
                            }
                            when (x.status) {
                                ExchangeStatus.REQUESTED -> Tag("${s.parentName} 확인 중", TagKind.ORANGE)
                                ExchangeStatus.DELIVERED -> GButton("받았어요", { vm.confirmReceipt(x.id) }, small = true)
                                ExchangeStatus.RECEIVED -> Tag("받음", TagKind.GREEN)
                                ExchangeStatus.REFUSED -> Tag("거부 · 환불됨", TagKind.RED)
                            }
                        }
                    }
                }
            }
            SectionTitle("함께 정한 보상", "${active.size}개")
            if (active.isEmpty()) GCard { Text("아직 정한 보상이 없어요", style = GText.small) }
            active.forEach { rw ->
                RewardCard(rw, bal, showProgress = true) {
                    // 6-2 잔액 부족이면 신청 자체가 안 된다
                    if (bal >= rw.cost) GButton("교환 신청", { confirm = rw }, small = true)
                    else Tag("${rw.cost - bal.coerceAtLeast(0)} 더 필요")
                }
            }
        } else {
            Text("${Josa.call(s.childName)}와 이야기해서 정한 보상을 등록하면 바로 마켓에 올라가요.", style = GText.small)
            SectionTitle("마켓에 있는 보상", "${active.size}개")
            if (active.isEmpty()) GCard { Text("보상을 등록해 보세요", style = GText.small) }
            active.forEach { rw ->
                RewardCard(rw, bal, showProgress = false) {
                    GButton("내리기", { vm.retireReward(rw.id, "마켓에서 내렸어요") }, style = BtnStyle.LINE, small = true)
                }
            }
        }
    }

    if (addOpen) AddRewardDialog(s.childName, onClose = { addOpen = false }) { name, cost, emoji ->
        vm.registerReward(name, cost, emoji); addOpen = false
    }

    confirm?.let { rw ->
        val key = remember(rw.id) { newId("rq_") } // 같은 창에서 두 번 눌러도 1회 (6-3)
        Dialog(onDismissRequest = { confirm = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RewardIcon(rw.emoji, 40.dp)
                    Text(rw.name, style = GText.section, modifier = Modifier.padding(start = 10.dp))
                }
                Text(rich("**${rw.cost}토큰**이 바로 빠지고 ${s.parentName}에게 알림이 가요. 줄 수 없게 되면 토큰을 그대로 돌려받아요."),
                    style = GText.body, modifier = Modifier.padding(vertical = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                    Stat("지금", "$bal")
                    Stat("신청 후", "${bal - rw.cost}")
                }
                GButton("교환 신청하기", { vm.requestExchange(rw.id, key); confirm = null }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RewardHeader(rw: RewardItem) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RewardIcon(rw.emoji, 46.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(rw.name, style = GText.bodyBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Coin(13.dp)
                Text("${rw.cost}토큰", fontSize = 13.sp, color = G.Navy, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun RewardCard(rw: RewardItem, bal: Int, showProgress: Boolean, action: @Composable () -> Unit) {
    GCard(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RewardHeader(rw) }
            action()
        }
        if (showProgress) {
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(G.NavySoft)) {
                Box(Modifier.fillMaxWidth((bal.toFloat() / rw.cost).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(99.dp)).background(G.ButterD))
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRewardDialog(child: String, onClose: () -> Unit, onSend: (String, Int, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("120") }
    var emoji by remember { mutableStateOf(REWARD_ICON_KEYS[0]) }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(18.dp)) {
            Text("보상 등록하기", style = GText.section)
            Text("${child}와 함께 정한 보상을 등록하면 바로 마켓에 올라가요.", style = GText.small, modifier = Modifier.padding(vertical = 6.dp))
            OutlinedTextField(name, { name = it.take(24) }, label = { Text("보상 이름 (예: 주말에 자전거 타기)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(cost, { cost = it.filter(Char::isDigit).take(6) }, label = { Text("필요한 토큰") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                REWARD_ICON_KEYS.forEach { k ->
                    Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { emoji = k }) { RewardIcon(k, 42.dp, selected = k == emoji) }
                }
            }
            Spacer(Modifier.height(14.dp))
            GButton("마켓에 올리기", { onSend(name, cost.toIntOrNull() ?: 0, emoji) }, Modifier.fillMaxWidth())
        }
    }
}

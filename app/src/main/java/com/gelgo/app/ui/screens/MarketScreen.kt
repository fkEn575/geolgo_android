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
import com.gelgo.app.domain.ExchangeStatus
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.RewardItem
import com.gelgo.app.domain.RewardStatus
import com.gelgo.app.domain.Role
import com.gelgo.app.ui.GelgoViewModel
import com.gelgo.app.ui.ScreenColumn
import com.gelgo.app.ui.components.BtnStyle
import com.gelgo.app.ui.components.ChoiceChips
import com.gelgo.app.ui.components.Coin
import com.gelgo.app.ui.components.DaltoTalk
import com.gelgo.app.ui.components.GButton
import com.gelgo.app.ui.components.GCard
import com.gelgo.app.ui.components.Mood
import com.gelgo.app.ui.components.SectionTitle
import com.gelgo.app.ui.components.Stat
import com.gelgo.app.ui.components.Tag
import com.gelgo.app.ui.components.TagKind
import com.gelgo.app.ui.components.ago
import com.gelgo.app.ui.components.rich
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText

/**
 * 보상 마켓 (UC-09, D-163).
 *  보호자: 자녀와 이야기해서 정한 보상을 등록 → 바로 마켓에 올라감 (자녀 동의 버튼 없음)
 *  자녀: 교환 신청(토큰 즉시 차감·보관) / 보상 아이디어 보내기
 */
@Composable
fun MarketScreen(vm: GelgoViewModel, s: FamilyState, role: Role) {
    var addOpen by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<RewardItem?>(null) }
    val bal = LedgerMath.balance(s)
    val active = s.rewards.filter { it.status == RewardStatus.ACTIVE }.sortedBy { it.cost }
    val ideas = s.rewards.filter { it.status == RewardStatus.CHILD_IDEA }

    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Text(if (role == Role.CHILD) "보상 마켓" else "보상 마켓 관리", style = GText.display, modifier = Modifier.weight(1f))
            GButton(if (role == Role.CHILD) "+ 보상 아이디어" else "+ 보상 등록", { addOpen = true },
                style = if (role == Role.CHILD) BtnStyle.GHOST else BtnStyle.PRIMARY, small = true)
        }

        if (role == Role.CHILD) {
            val can = active.count { it.cost <= bal }
            val goal = active.firstOrNull { it.cost > bal }
            when {
                can > 0 -> DaltoTalk(Mood.CHEER, rich("지금 바꿀 수 있는 보상이 **${can}개** 있어! 신청하면 토큰이 먼저 빠지고, 못 받게 되면 돌려줄게."))
                goal != null -> DaltoTalk(Mood.HAPPY, rich("**${goal.emoji} ${goal.name}**까지 **${goal.cost - bal}토큰**! ${s.parentName}랑 같이 정한 보상만 여기 있어."))
                else -> DaltoTalk(Mood.WAVE, rich("갖고 싶은 보상이 있으면 **+ 보상 아이디어**로 ${s.parentName}에게 보내 봐."))
            }

            val ex = s.exchanges.sortedByDescending { it.requestedAt }.take(8)
            if (ex.isNotEmpty()) {
                SectionTitle("내 교환 신청")
                GCard {
                    ex.forEach { x ->
                        val rw = s.reward(x.rewardId)
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(rw?.emoji ?: "🎁", fontSize = 22.sp)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(rw?.name ?: "보상", style = GText.bodyBold)
                                Text("${rw?.cost ?: 0}토큰 · ${ago(x.requestedAt)}", style = GText.tiny)
                            }
                            when (x.status) {
                                ExchangeStatus.REQUESTED -> Tag("확인 중 · 토큰 보관", TagKind.ORANGE)
                                ExchangeStatus.DELIVERED -> Tag("받았어요!", TagKind.GREEN)
                                ExchangeStatus.REFUSED -> Tag("제공 불가 · 반환", TagKind.RED)
                            }
                        }
                    }
                }
            }
            if (ideas.isNotEmpty()) {
                SectionTitle("내가 보낸 아이디어", "${s.parentName} 확인 중")
                ideas.forEach { RewardCard(it, bal, showProgress = false) { Tag("대기 중", TagKind.ORANGE) } }
            }
            SectionTitle("함께 정한 보상", "${active.size}개")
            if (active.isEmpty()) GCard { Text("아직 정한 보상이 없어요", style = GText.small) }
            active.forEach { rw ->
                RewardCard(rw, bal, showProgress = true) {
                    if (bal >= rw.cost) GButton("교환 신청", { confirm = rw }, small = true)
                    else Tag("${rw.cost - bal} 더 필요")
                }
            }
        } else {
            Text("${s.childName}와 이야기해서 정한 보상을 등록하면 바로 마켓에 올라가요.", style = GText.small)
            if (ideas.isNotEmpty()) {
                SectionTitle("${s.childName}의 보상 아이디어", "${ideas.size}건")
                ideas.forEach { rw ->
                    GCard(Modifier.padding(bottom = 8.dp), background = G.ButterL, border = G.ButterD) {
                        RewardHeader(rw)
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GButton("돌려보내기", { vm.retireReward(rw.id, "아이디어를 돌려보냈어요") }, Modifier.weight(1f), BtnStyle.LINE, small = true)
                            GButton("마켓에 올리기", { vm.acceptIdea(rw.id) }, Modifier.weight(1f), small = true)
                        }
                    }
                }
            }
            SectionTitle("마켓에 있는 보상", "${active.size}개")
            if (active.isEmpty()) GCard { Text("보상을 등록해 보세요", style = GText.small) }
            active.forEach { rw ->
                RewardCard(rw, bal, showProgress = false) {
                    GButton("내리기", { vm.retireReward(rw.id, "마켓에서 내렸어요") }, style = BtnStyle.LINE, small = true)
                }
            }
        }
    }

    if (addOpen) AddRewardDialog(role, if (role == Role.CHILD) s.parentName else s.childName,
        onClose = { addOpen = false }) { name, cost, emoji -> vm.addReward(role, name, cost, emoji); addOpen = false }

    confirm?.let { rw ->
        Dialog(onDismissRequest = { confirm = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(20.dp)) {
                Text("${rw.emoji} ${rw.name}", style = GText.section)
                Text(rich("**${rw.cost}토큰**이 바로 빠지고 ${s.parentName}에게 알림이 가요. 제공할 수 없으면 토큰을 그대로 돌려받아요."),
                    style = GText.body, modifier = Modifier.padding(vertical = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                    Stat("지금", "$bal")
                    Stat("신청 후", "${bal - rw.cost}")
                }
                GButton("교환 신청하기", { vm.requestExchange(rw.id); confirm = null }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RewardHeader(rw: RewardItem) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(G.ButterL), contentAlignment = Alignment.Center) {
            Text(rw.emoji, fontSize = 24.sp)
        }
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

private val EMOJIS = listOf("🎮", "🍦", "🎬", "📚", "🍕", "🎡", "🛍️", "⚽", "🎨", "🐶", "🍗", "🍝")

@Composable
private fun AddRewardDialog(role: Role, other: String, onClose: () -> Unit, onSend: (String, Int, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("120") }
    var emoji by remember { mutableStateOf(EMOJIS[0]) }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(18.dp)) {
            Text(if (role == Role.PARENT) "보상 등록하기" else "보상 아이디어 보내기", style = GText.section)
            Text(
                if (role == Role.PARENT) "${other}와 함께 정한 보상을 등록하면 바로 마켓에 올라가요."
                else "${other}가 보고 마켓에 올려 줄 거예요.",
                style = GText.small, modifier = Modifier.padding(vertical = 6.dp),
            )
            OutlinedTextField(name, { name = it.take(24) }, label = { Text("보상 이름 (예: 주말에 자전거 타기)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(cost, { cost = it.filter(Char::isDigit).take(6) }, label = { Text("필요한 토큰") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            ChoiceChips(EMOJIS, emoji, { it }) { emoji = it }
            Spacer(Modifier.height(14.dp))
            GButton(if (role == Role.PARENT) "마켓에 올리기" else "아이디어 보내기",
                { onSend(name, cost.toIntOrNull() ?: 0, emoji) }, Modifier.fillMaxWidth())
        }
    }
}

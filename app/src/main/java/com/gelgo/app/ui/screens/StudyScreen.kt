package com.gelgo.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.Plan
import com.gelgo.app.domain.StudySubmission
import com.gelgo.app.domain.SubmissionStatus
import com.gelgo.app.ui.GelgoViewModel
import com.gelgo.app.ui.GelgoViewModel.AiDialog
import com.gelgo.app.ui.ScreenColumn
import com.gelgo.app.ui.components.BtnStyle
import com.gelgo.app.ui.components.BytesImage
import com.gelgo.app.ui.components.ChoiceChips
import com.gelgo.app.ui.components.Dalto
import com.gelgo.app.ui.components.DaltoTalk
import com.gelgo.app.ui.components.GButton
import com.gelgo.app.ui.components.GCard
import com.gelgo.app.ui.components.Mood
import com.gelgo.app.ui.components.Photos
import com.gelgo.app.ui.components.SectionTitle
import com.gelgo.app.ui.components.Tag
import com.gelgo.app.ui.components.TagKind
import com.gelgo.app.ui.components.ago
import com.gelgo.app.ui.components.fmtMin
import com.gelgo.app.ui.components.fmtNum
import com.gelgo.app.ui.components.rich
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 공부 스톱워치 → 사진 인증 → AI 확인(50% 선지급) → 부모 승인 (UC-05) */
@Composable
fun StudyScreen(vm: GelgoViewModel, s: FamilyState) {
    val timer by vm.study.collectAsState()
    val ai by vm.aiDialog.collectAsState()
    var tickNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer.running) { while (timer.running) { tickNow = System.currentTimeMillis(); delay(500) } }
    val elapsed = timer.elapsedMs(if (timer.running) tickNow else System.currentTimeMillis())
    val minutes = (elapsed / 60_000).toInt()
    val rate = s.agreement.studyRewardRate
    val earn = LedgerMath.studyReward(minutes, rate)
    val now = System.currentTimeMillis()
    val left = s.subscription.llmLeft(now)
    var submitOpen by remember { mutableStateOf(false) }

    ScreenColumn {
        Text("공부", style = GText.display, modifier = Modifier.padding(bottom = 8.dp))
        DaltoTalk(
            if (timer.running) Mood.CHEER else Mood.HAPPY,
            rich(if (timer.running) "좋아, 집중하고 있어! 1분마다 **${fmtNum(rate)}토큰**씩 쌓여."
            else "공부 1분에 **${fmtNum(rate)}토큰**! 다 하면 공부한 페이지를 찍어서 인증해 줘."),
        )

        GCard {
            Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
                val secFrac = ((elapsed / 1000) % 60) / 60f
                Canvas(Modifier.size(230.dp)) {
                    val w = 14.dp.toPx()
                    val tl = Offset(w / 2, w / 2)
                    val sz = Size(size.width - w, size.height - w)
                    drawArc(G.NavySoft, -90f, 360f, false, tl, sz, style = Stroke(w))
                    drawArc(G.ButterD, -90f, 360f * secFrac, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(clock(elapsed), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy)
                    Text("+$earn 토큰", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = G.Green)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (timer.running) GButton("⏸ 잠깐 쉬기", vm::pauseStudy, Modifier.weight(1f), BtnStyle.LINE)
                else GButton(if (elapsed > 0) "▶ 이어서 하기" else "▶ 공부 시작", vm::startStudy, Modifier.weight(1f), BtnStyle.YELLOW)
                GButton("끝내고 인증하기", { vm.pauseStudy(); submitOpen = true }, Modifier.weight(1f), enabled = minutes >= 1)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton("+10분 (시연)", vm::skipStudy10, Modifier.weight(1f), BtnStyle.GHOST, small = true)
                GButton("처음부터", vm::resetStudy, Modifier.weight(1f), BtnStyle.LINE, small = true)
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            when {
                s.subscription.plan == Plan.PAID -> "✨ 유료 구독: AI가 바로 확인해요 (무제한)"
                left > 0 -> "✨ AI 확인 이번 주 ${left}회 남음 (무료 체험 주 3회)"
                s.subscription.plan == Plan.NONE -> "👀 구독이 없어서 ${s.parentName}가 직접 확인해요"
                else -> "👀 이번 주 AI 확인을 다 써서 ${s.parentName}가 직접 확인해요"
            }, style = GText.small,
        )

        val mine = s.submissions.sortedByDescending { it.submittedAt }.take(10)
        if (mine.isNotEmpty()) {
            SectionTitle("내 공부 인증")
            GCard { mine.forEach { SubmissionRow(it, now) } }
        }
    }

    if (submitOpen) SubmitDialog(vm, minutes, earn, left > 0, s.subscription.plan == Plan.TRIAL, left) { submitOpen = false }
    ai?.let { AiResultDialog(it, s.parentName, vm::closeAiDialog) }
}

private fun clock(ms: Long): String {
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

@Composable
fun SubmissionStatusTag(sub: StudySubmission) = when (sub.status) {
    SubmissionStatus.AI_CHECKING -> Tag("AI 확인 중", TagKind.NEUTRAL)
    SubmissionStatus.ADVANCE_PAID -> Tag("50% 받음 · 확인 대기", TagKind.YELLOW)
    SubmissionStatus.PARENT_REVIEW -> Tag("부모님 확인 대기", TagKind.ORANGE)
    SubmissionStatus.APPROVED -> Tag("승인 · 전부 받음", TagKind.GREEN)
    SubmissionStatus.AUTO_APPROVED -> Tag("24시간 지나 자동 지급", TagKind.GREEN)
    SubmissionStatus.REJECTED -> Tag("거절 · 회수됨", TagKind.RED)
}

@Composable
private fun SubmissionRow(sub: StudySubmission, now: Long) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${sub.subject} ${fmtMin(sub.studyMinutes)}", style = GText.bodyBold, modifier = Modifier.weight(1f))
            Text(ago(sub.submittedAt, now), style = GText.tiny)
        }
        Text("보상 ${sub.reward}토큰 · 받은 토큰 ${sub.totalPaid}", style = GText.small, modifier = Modifier.padding(vertical = 3.dp))
        SubmissionStatusTag(sub)
        // 3단계 진행 막대: 제출 → (AI 확인/50%) → 부모 승인
        val steps = when (sub.status) {
            SubmissionStatus.APPROVED, SubmissionStatus.AUTO_APPROVED -> listOf(1f, 1f, 1f)
            SubmissionStatus.REJECTED -> listOf(1f, 1f, 0f)
            SubmissionStatus.ADVANCE_PAID -> listOf(1f, .5f, 0f)
            else -> listOf(1f, 0f, 0f)
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            steps.forEach { f ->
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(G.NavySoft)) {
                    Box(Modifier.fillMaxWidth(f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(G.Green))
                }
            }
        }
    }
}

private val SUBJECTS = listOf("수학", "영어", "국어", "과학", "사회", "기타")

@Composable
private fun SubmitDialog(vm: GelgoViewModel, minutes: Int, reward: Int, ai: Boolean, trial: Boolean, left: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf(SUBJECTS[0]) }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var shotUri by remember { mutableStateOf<Uri?>(null) }

    fun load(uri: Uri) = scope.launch {
        val bytes = withContext(Dispatchers.IO) { Photos.compress(context, uri) }
        if (bytes == null) vm.toast("사진을 읽지 못했어요") else photo = bytes
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = shotUri
        if (ok && u != null) load(u)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) load(uri)
    }

    Dialog(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(18.dp)) {
            Text("공부 인증하기", style = GText.section)
            Text(
                rich("${fmtMin(minutes)} 공부했어요! 보상은 **${reward}토큰**. " +
                    if (ai) "AI가 사진을 먼저 확인해요${if (trial) " (이번 주 ${left}회 남음)" else ""}." else "이번엔 부모님이 직접 확인해요."),
                style = GText.body, modifier = Modifier.padding(vertical = 8.dp),
            )
            Text("과목", style = GText.small)
            Spacer(Modifier.height(4.dp))
            ChoiceChips(SUBJECTS, subject, { it }) { subject = it }
            Spacer(Modifier.height(12.dp))
            Text("공부한 사진", style = GText.small)
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(G.ButterL)
                    .border(1.dp, G.ButterD, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (photo != null) BytesImage(photo, Modifier.fillMaxWidth().height(170.dp))
                else Text("📷\n공부한 페이지가 다 보이게 찍어 주세요", style = GText.small, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GButton("📷 카메라", {
                    val dir = File(context.cacheDir, "photos").apply { mkdirs() }
                    val f = File(dir, "shot_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
                    shotUri = uri
                    runCatching { camera.launch(uri) }.onFailure { vm.toast("카메라를 열 수 없어요") }
                }, Modifier.weight(1f), BtnStyle.LINE, small = true)
                GButton("🖼 앨범에서", {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, Modifier.weight(1f), BtnStyle.LINE, small = true)
            }
            Spacer(Modifier.height(14.dp))
            GButton("인증 보내기", { vm.submitStudy(subject, photo); onClose() }, Modifier.fillMaxWidth())
            if (photo == null) Text("사진이 없으면 AI가 판단을 보류하고 부모님이 직접 확인해요.", style = GText.tiny,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun AiResultDialog(d: AiDialog, parent: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = { if (d !is AiDialog.Checking) onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Cream).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (d) {
                AiDialog.Checking -> {
                    Dalto(Mood.THINK, 110.dp)
                    Text("AI가 사진을 확인하고 있어요", style = GText.section, modifier = Modifier.padding(top = 8.dp))
                    Text("달토가 공부한 내용이 잘 보이는지 같이 살펴보는 중…", style = GText.small, textAlign = TextAlign.Center)
                }
                is AiDialog.Passed -> {
                    Dalto(Mood.CHEER, 120.dp)
                    Text("AI 확인 통과! 잘했어!", style = GText.section, modifier = Modifier.padding(top = 8.dp))
                    Text(rich("먼저 **${d.advance}토큰**을 받았어요. ${parent}가 승인하면 **${d.rest}토큰**을 더 받아요.\n24시간 안에 확인이 없으면 자동으로 받아요."),
                        style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                    GButton("좋아요", onClose, Modifier.fillMaxWidth())
                }
                AiDialog.Held -> {
                    Dalto(Mood.WORRY, 110.dp)
                    Text("AI가 판단을 보류했어요", style = GText.section, modifier = Modifier.padding(top = 8.dp))
                    Text("공부 내용을 확인하지 못했어요. ${parent}가 직접 확인한 뒤 토큰을 받을 수 있어요.",
                        style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                    GButton("알겠어요", onClose, Modifier.fillMaxWidth())
                }
                is AiDialog.SentToParent -> {
                    Dalto(Mood.HAPPY, 110.dp)
                    Text("${parent}에게 보냈어요", style = GText.section, modifier = Modifier.padding(top = 8.dp))
                    Text(rich((if (d.noSubscription) "구독이 없어서" else "이번 주 AI 확인 횟수를 다 써서") +
                        " ${parent}가 직접 확인해요. 승인되면 **${d.reward}토큰**을 받아요."),
                        style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
                    GButton("확인", onClose, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

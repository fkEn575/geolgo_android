package com.geolgo.app.ui.screens

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Image
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geolgo.app.R
import com.geolgo.app.domain.Role
import com.geolgo.app.ui.GelgoViewModel
import com.geolgo.app.ui.components.BtnStyle
import com.geolgo.app.ui.components.GButton
import com.geolgo.app.ui.components.GCard
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText
import com.geolgo.app.ui.theme.LogoFont

/**
 * 시작 화면 (UC-01 로그인 · UC-02 가족 연결 간소화).
 *  - 기기 안 저장: 이름 두 개 입력 → 한 폰에서 역할을 바꿔 가며 사용
 *  - Firebase: 보호자가 가족을 만들면 6자리 초대 코드가 나오고, 자녀폰에서 코드 입력
 * 실제 서비스의 카카오·구글 로그인(ILoginVerifier)은 이번 범위에서 뺐다.
 */
@Composable
fun OnboardingScreen(vm: GelgoViewModel) {
    var mode by rememberSaveable { mutableStateOf("start") }   // start / parent / child
    var parentName by rememberSaveable { mutableStateOf("엄마") }
    var childName by rememberSaveable { mutableStateOf("하윤") }
    var code by rememberSaveable { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        if (mode == "start") {
            StartContent(vm, onParent = { mode = "parent" }, onChild = { mode = if (vm.isFirebase) "child" else "parent" })
        } else {
            SetupContent(
                guide = if (mode == "parent") "보호자 호칭과 아이 이름을 적어 주세요" else "보호자 폰에 나온 초대 코드 6자리를 넣어 주세요",
                fields = {
                    if (mode == "parent") {
                        OutlinedTextField(parentName, { parentName = it.take(10) }, label = { Text("보호자 호칭 (예: 엄마)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(childName, { childName = it.take(10) }, label = { Text("자녀 이름") },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text(
                            if (vm.isFirebase) "가족을 만들면 초대 코드가 나와요. 자녀폰에서 그 코드를 입력하면 연결돼요."
                            else "이 폰을 처음에 누구 화면으로 볼지 골라요. 설정에서 언제든 바꿀 수 있어요.",
                            style = GText.small, modifier = Modifier.padding(top = 10.dp),
                        )
                    } else {
                        OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("초대 코드") },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(childName, { childName = it.take(10) }, label = { Text("내 이름") },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                },
                buttons = {
                    when {
                        mode == "child" ->
                            GButton("연결하기", { vm.joinFamily(code, childName) }, Modifier.fillMaxWidth(), enabled = code.length == 6)
                        vm.isFirebase ->
                            GButton("가족 만들기", { vm.createFamily(parentName, childName, Role.PARENT) }, Modifier.fillMaxWidth())
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GButton("보호자 화면", { vm.createFamily(parentName, childName, Role.PARENT) }, Modifier.weight(1f))
                            GButton("자녀 화면", { vm.createFamily(parentName, childName, Role.CHILD) }, Modifier.weight(1f), BtnStyle.YELLOW)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    GButton("뒤로", { mode = "start" }, Modifier.fillMaxWidth(), BtnStyle.LINE, small = true)
                },
            )
        }
    }
}

/** 가족 만들기 · 연결하기: 가운데 핑키와 한 줄 안내, 입력칸, 맨 아래 버튼 */
@Composable
private fun SetupContent(
    guide: String,
    fields: @Composable ColumnScope.() -> Unit,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 핑키 자리는 남는 공간만큼 커졌다 작아졌다 한다 (키보드가 올라와 화면이 줄어도 버튼이 보이게)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            FloatingMascot(Modifier.sizeIn(maxWidth = 210.dp, maxHeight = 210.dp).aspectRatio(1f))
        }
        Text(
            guide, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        GCard(content = fields)
        Spacer(Modifier.weight(.7f).heightIn(min = 20.dp))
        buttons()
    }
}

/** 첫 화면: 말풍선 + 큰 마스코트 + Geolgo 글씨, 아래쪽에 설명과 버튼 (배경은 앱 공통 그라데이션) */
@Composable
private fun StartContent(vm: GelgoViewModel, onParent: () -> Unit, onChild: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(.25f))
        SpeechBubble("새끼손가락 걸고,\n토큰 걸고!")
        Box(Modifier.weight(1f).fillMaxWidth().offset(y = (-10).dp), contentAlignment = Alignment.Center) {
            FloatingMascot(Modifier.sizeIn(maxWidth = 320.dp, maxHeight = 320.dp).aspectRatio(1f))
        }
        Text(
            "Geolgo", fontFamily = LogoFont, fontWeight = FontWeight.Bold, fontSize = 58.sp, color = G.Navy,
            lineHeight = 60.sp, modifier = Modifier.offset(y = (-14).dp),
        )
        Spacer(Modifier.weight(.45f))
        Text(
            "보호자와 자녀가 함께 약속을 걸고,\n지킬 때마다 토큰이 차곡차곡 쌓여요.",
            fontSize = 16.sp, fontWeight = FontWeight.Medium, color = G.Ink, lineHeight = 25.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        GButton("보호자로 시작하기", onParent, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        GButton(if (vm.isFirebase) "자녀로 시작하기 (초대 코드)" else "자녀로 시작하기", onChild, Modifier.fillMaxWidth(), BtnStyle.YELLOW)
        Spacer(Modifier.height(14.dp))
        Text("저장 방식: ${vm.backendName}", style = GText.tiny)
        if (!vm.isFirebase) {
            Text("한 폰에서 보호자·자녀 화면을 바꿔 가며 시연해요.\n(app/google-services.json 을 넣으면 두 폰 동기화)",
                style = GText.tiny, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** 둥실둥실 떠오르는 마스코트 + 뒤에서 은은하게 숨 쉬는 빛 */
@Composable
fun FloatingMascot(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "mascot")
    val float by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    val glow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "glow")
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize(.95f)
                .graphicsLayer { val k = .9f + .12f * glow; scaleX = k; scaleY = k; alpha = .55f + .35f * glow }
                .background(Brush.radialGradient(listOf(Color(0xFFFFF0C4), Color(0x00FFF6DC))), CircleShape),
        )
        Image(
            painterResource(R.drawable.mascot), "걸고 마스코트",
            Modifier.fillMaxSize(.86f).graphicsLayer {
                translationY = -14.dp.toPx() * float
                rotationZ = -2f + 4f * float
            },
            contentScale = ContentScale.Fit,
        )
    }
}

/** 아래로 꼬리가 달린 동글동글한 흰 말풍선 (글자보다 여백을 넉넉히) */
@Composable
private fun SpeechBubble(text: String) {
    val shape = RoundedCornerShape(percent = 50)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy, lineHeight = 25.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .shadow(8.dp, shape, ambientColor = G.Sky, spotColor = G.Navy2)
                .clip(shape)
                .background(Color.White)
                .padding(horizontal = 40.dp, vertical = 24.dp),
        )
        Canvas(Modifier.offset(y = (-1).dp).size(24.dp, 14.dp)) {
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, Color.White)
        }
    }
}

package com.gelgo.app.ui.screens

import androidx.compose.foundation.Image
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
import com.gelgo.app.R
import com.gelgo.app.domain.Role
import com.gelgo.app.ui.GelgoViewModel
import com.gelgo.app.ui.components.BtnStyle
import com.gelgo.app.ui.components.Dalto
import com.gelgo.app.ui.components.GButton
import com.gelgo.app.ui.components.GCard
import com.gelgo.app.ui.components.Mood
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText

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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Image(painterResource(R.drawable.logo), null, Modifier.size(96.dp).clip(RoundedCornerShape(26.dp)))
        Text("걸고", fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, color = G.Navy, modifier = Modifier.padding(top = 10.dp))
        Text("새끼손가락 걸고, 토큰 걸고", style = GText.small)
        Spacer(Modifier.height(8.dp))
        Dalto(Mood.PROMISE, 110.dp)
        Spacer(Modifier.height(8.dp))

        when (mode) {
            "start" -> {
                Text(
                    "보호자와 자녀가 함께 정한 약속으로\n앱 사용 시간을 토큰으로 관리해요.",
                    style = GText.body, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                GButton("보호자로 시작하기 (가족 만들기)", { mode = "parent" }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                if (vm.isFirebase) {
                    GButton("자녀로 시작하기 (초대 코드 입력)", { mode = "child" }, Modifier.fillMaxWidth(), BtnStyle.YELLOW)
                } else {
                    GButton("자녀로 시작하기", { mode = "parent" }, Modifier.fillMaxWidth(), BtnStyle.YELLOW)
                }
                Spacer(Modifier.height(18.dp))
                Text("저장 방식: ${vm.backendName}", style = GText.tiny)
                if (!vm.isFirebase) {
                    Text("한 폰에서 보호자·자녀 화면을 바꿔 가며 시연해요.\n(app/google-services.json 을 넣으면 두 폰 동기화)",
                        style = GText.tiny, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }

            "parent" -> GCard {
                Text("우리 가족 만들기", style = GText.section)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(parentName, { parentName = it.take(10) }, label = { Text("보호자 호칭 (예: 엄마)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(childName, { childName = it.take(10) }, label = { Text("자녀 이름") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                if (vm.isFirebase) {
                    Text("가족을 만들면 초대 코드가 나와요. 자녀폰에서 그 코드를 입력하면 연결돼요.", style = GText.small)
                    Spacer(Modifier.height(12.dp))
                    GButton("가족 만들기", { vm.createFamily(parentName, childName, Role.PARENT) }, Modifier.fillMaxWidth())
                } else {
                    Text("이 폰을 처음에 누구 화면으로 볼까요? (설정에서 언제든 바꿀 수 있어요)", style = GText.small)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GButton("보호자 화면", { vm.createFamily(parentName, childName, Role.PARENT) }, Modifier.weight(1f))
                        GButton("자녀 화면", { vm.createFamily(parentName, childName, Role.CHILD) }, Modifier.weight(1f), BtnStyle.YELLOW)
                    }
                }
                Spacer(Modifier.height(8.dp))
                GButton("뒤로", { mode = "start" }, Modifier.fillMaxWidth(), BtnStyle.LINE, small = true)
            }

            "child" -> GCard {
                Text("가족과 연결하기", style = GText.section)
                Text("보호자 화면 설정에 있는 6자리 초대 코드를 입력해요.", style = GText.small, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("초대 코드") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(childName, { childName = it.take(10) }, label = { Text("내 이름") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                GButton("연결하기", { vm.joinFamily(code, childName) }, Modifier.fillMaxWidth(), enabled = code.length == 6)
                Spacer(Modifier.height(8.dp))
                GButton("뒤로", { mode = "start" }, Modifier.fillMaxWidth(), BtnStyle.LINE, small = true)
            }
        }
    }
}

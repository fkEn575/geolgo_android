package com.geolgo.app.ui.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.geolgo.app.device.DeviceControl
import com.geolgo.app.infra.AppContainer
import com.geolgo.app.ui.GelgoViewModel
import com.geolgo.app.ui.components.BtnStyle
import com.geolgo.app.ui.components.GButton
import com.geolgo.app.ui.components.IconText
import com.geolgo.app.ui.components.PinkyFace
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GText

/** 권한 하나. required 가 아니면 건너뛸 수 있다. */
private enum class Perm(
    val label: String,
    val icon: ImageVector,
    val why: String,
    val how: String?,          // 설정 화면에서 사용자가 할 일. null 이면 시스템 확인 창이 바로 뜬다
    val required: Boolean,
) {
    USAGE(
        "사용 정보 접근", Icons.Rounded.BarChart,
        "약속한 앱을 얼마나 썼는지 세어서 토큰을 계산해요. 다른 정보는 보지 않아요.",
        "열리는 화면에서 '걸고'를 눌러 '사용 정보 접근 허용'을 켜 주세요.", true,
    ),
    ACCESSIBILITY(
        "접근성", Icons.Rounded.Accessibility,
        "앱이 바뀌는 순간을 알아채고, 토큰이 없으면 홈 화면으로 돌려보내요. 화면 내용은 읽지 않아요.",
        "열리는 화면에서 '설치된 앱'(또는 '다운로드한 앱') → '걸고'를 눌러 켜 주세요.", true,
    ),
    OVERLAY(
        "다른 앱 위에 표시", Icons.Rounded.Layers,
        "토큰이 얼마 안 남았을 때 알림 창과 쉬는 시간 화면을 띄워요.",
        "열리는 화면에서 '다른 앱 위에 표시 허용' 스위치를 켜 주세요.", true,
    ),
    NOTIFY(
        "알림", Icons.Rounded.Notifications,
        "공부 인증 결과나 보호자 메시지를 알려 줘요.", null, false,
    ),
    BATTERY(
        "배터리 최적화 예외", Icons.Rounded.BatteryChargingFull,
        "폰이 걸고를 멋대로 꺼서 시간이 안 세어지는 일을 막아요.", null, false,
    ),
}

private fun Perm.granted(ctx: Context): Boolean = when (this) {
    Perm.USAGE -> DeviceControl.hasUsageAccess()
    Perm.ACCESSIBILITY -> DeviceControl.hasAccessibility(ctx)
    Perm.OVERLAY -> DeviceControl.canDrawOverlays(ctx)
    Perm.NOTIFY -> DeviceControl.canNotify(ctx)
    Perm.BATTERY -> DeviceControl.ignoresBatteryOptimization(ctx)
}

/**
 * 권한 도우미 (UC-04): 권한마다 "걸고가 ○○ 권한을 써도 될까요?" 창을 띄우고, 버튼 한 번으로 해당 설정 화면을 연다.
 * 설정에서 돌아오면 다시 확인해서 허용됐으면 다음 권한으로 넘어간다.
 * 알림 · 배터리 최적화는 시스템 확인 창이 바로 떠서 한 번만 누르면 된다.
 * (사용 정보 · 접근성 · 다른 앱 위에 표시는 안드로이드가 앱 안에서 바로 켜는 것을 막아 두어서, 해당 설정 화면까지만 데려다준다.)
 */
@Composable
fun PermissionWizard(vm: GelgoViewModel, allowLater: Boolean = true, onClose: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    var skipped by remember { mutableStateOf(setOf<String>()) }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        skipped = skipped + Perm.NOTIFY.name   // 허용이든 거부든 한 번 물었으면 넘어간다
        refresh++
    }

    val all = Perm.entries
    val current = remember(refresh, skipped) { all.firstOrNull { !it.granted(context) && it.name !in skipped } }
    val requiredOk = remember(refresh) { all.filter { it.required }.all { it.granted(context) } }

    // 온보딩(allowLater = false)에서는 뒤로 가기·바깥 누르기로 닫히지 않는다
    Dialog(
        onDismissRequest = { if (allowLater) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = allowLater, dismissOnClickOutside = allowLater),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(G.Cream)
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 진행 점: 끝난 것 남색, 지금 것 연노랑, 남은 것 하늘색
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                all.forEach { p ->
                    val c = when {
                        p == current -> G.ButterD
                        p.granted(context) || p.name in skipped -> G.Navy
                        else -> G.Sky
                    }
                    Box(Modifier.size(if (p == current) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(c))
                }
            }
            Spacer(Modifier.height(18.dp))
            PinkyFace(84.dp)
            Spacer(Modifier.height(14.dp))

            if (current == null) {
                Text("준비 끝!", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy)
                Text(
                    "이제 약속한 앱을 쓰면 토큰이 빠지고,\n공부하면 다시 쌓여요.",
                    style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp),
                )
                GButton("시작하기", {
                    // 보호자가 관리 기기 등록을 시작한 뒤라면 바로 감시를 켜고 보고한다 (아니면 등록될 때 자동으로)
                    if (requiredOk && AppContainer.store.state.value?.device != null) {
                        DeviceControl.startMonitor(context); vm.reportPermission()
                    }
                    onClose()
                }, Modifier.fillMaxWidth())
            } else {
            val step = all.indexOf(current) + 1
            Text("${step} / ${all.size}" + if (current.required) "" else " · 선택", style = GText.tiny)
            Text(
                "걸고가 '${current.label}'\n권한을 써도 될까요?",
                fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy, lineHeight = 29.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
            IconText(
                current.icon, current.why, GText.body.copy(color = G.Ink),
                Modifier.padding(top = 14.dp).fillMaxWidth(), tint = G.Navy2,
            )
            current.how?.let {
                IconText(
                    Icons.Rounded.TouchApp, it + "\n켠 다음 뒤로 가기를 누르면 다음 단계로 넘어가요.",
                    GText.small.copy(color = G.Navy),
                    Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(G.ButterL).padding(12.dp),
                    tint = G.Navy2,
                )
            }
            Spacer(Modifier.height(22.dp))
            GButton(if (current.how == null) "허용하기" else "허용하러 가기", {
                when (current) {
                    Perm.USAGE -> DeviceControl.openUsageAccessSettings(context)
                    Perm.ACCESSIBILITY -> DeviceControl.openAccessibilitySettings(context)
                    Perm.OVERLAY -> DeviceControl.openOverlaySettings(context)
                    Perm.NOTIFY ->
                        if (Build.VERSION.SDK_INT >= 33) notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else skipped = skipped + Perm.NOTIFY.name
                    Perm.BATTERY ->
                        if (!DeviceControl.requestIgnoreBatteryOptimization(context)) skipped = skipped + Perm.BATTERY.name
                }
            }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (allowLater) GButton("나중에 할게요", onClose, Modifier.weight(1f), BtnStyle.LINE, small = true)
                if (!current.required) {
                    GButton("건너뛰기", { skipped = skipped + current.name }, Modifier.weight(1f), BtnStyle.GHOST, small = true)
                }
            }
            }
        }
    }
}

/** 자녀 폰: 보호자가 관리 기기 등록을 시작했을 때 크게 띄우는 안내 창 */
@Composable
fun DeviceRegisterPopup(parentCall: String, onStart: () -> Unit, onLater: () -> Unit) {
    Dialog(onDismissRequest = onLater, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(G.Cream)
                .padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PinkyFace(110.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                "$parentCall\n이 폰을 관리 기기로\n등록하려고 해요",
                fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy, lineHeight = 31.sp, textAlign = TextAlign.Center,
            )
            Text(
                "권한 몇 개만 허용하면 끝나요.\n하나씩 안내해 줄게요!",
                style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp),
            )
            GButton("지금 등록하기", onStart, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            GButton("나중에", onLater, Modifier.fillMaxWidth(), BtnStyle.LINE, small = true)
        }
    }
}

/** 자녀 온보딩: 초대 코드로 연결되자마자 필수 권한 3개를 허용해야 다음(약속)으로 넘어갈 수 있다 */
@Composable
fun ChildPermissionStep(vm: GelgoViewModel, onFinished: () -> Unit) {
    var wizardOpen by remember { mutableStateOf(true) }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(.6f))
        PinkyFace(120.dp)
        Text("가족과 연결됐어요!", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
            modifier = Modifier.padding(top = 18.dp))
        Text(
            "약속을 지키는 데 필요한 권한 3개를 먼저 허용해 주세요.\n하나씩 안내해 줄게요.",
            style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.weight(1f))
        GButton("권한 설정하기", { wizardOpen = true }, Modifier.fillMaxWidth())
    }
    if (wizardOpen) PermissionWizard(vm, allowLater = false) { wizardOpen = false; onFinished() }
}

package com.geolgo.app.ui

import com.geolgo.app.domain.DeviceStatus
import com.geolgo.app.ui.screens.ChildPermissionStep
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.size
import com.geolgo.app.domain.Josa
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import com.geolgo.app.ui.components.TagKind
import com.geolgo.app.ui.components.Tag
import com.geolgo.app.ui.components.PinkyFace
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geolgo.app.device.DeviceControl
import com.geolgo.app.domain.ExchangeStatus
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.LedgerMath
import com.geolgo.app.domain.Role
import com.geolgo.app.infra.AppContainer
import com.geolgo.app.ui.components.Coin
import com.geolgo.app.ui.components.GButton
import com.geolgo.app.ui.components.BtnStyle
import com.geolgo.app.ui.screens.ApproveScreen
import com.geolgo.app.ui.screens.ChildHomeScreen
import com.geolgo.app.ui.screens.HistoryScreen
import com.geolgo.app.ui.screens.MarketScreen
import com.geolgo.app.ui.screens.OnboardingScreen
import com.geolgo.app.ui.screens.ParentHomeScreen
import com.geolgo.app.ui.screens.PromiseScreen
import com.geolgo.app.ui.screens.SettingsScreen
import com.geolgo.app.ui.screens.StudyScreen
import com.geolgo.app.ui.theme.G
import com.geolgo.app.ui.theme.GBrush
import com.geolgo.app.ui.theme.GText

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("홈", Icons.Filled.Home),
    HISTORY("사용 기록", Icons.Filled.DateRange),
    STUDY("공부", Icons.Filled.Edit),
    APPROVE("확인하기", Icons.Filled.CheckCircle),
    MARKET("보상 마켓", Icons.Filled.ShoppingCart),
    PROMISE("약속", Icons.Filled.ThumbUp),
}

fun tabsFor(role: Role) = if (role == Role.CHILD)
    listOf(Tab.HOME, Tab.HISTORY, Tab.STUDY, Tab.MARKET, Tab.PROMISE)
else listOf(Tab.HOME, Tab.APPROVE, Tab.MARKET, Tab.PROMISE)

/** 탭 배지 — 내가 할 일이 몇 건인지 */
fun badgeCount(s: FamilyState, role: Role, tab: Tab): Int = when (tab) {
    Tab.APPROVE -> s.submissions.count { it.waitingForParent } + s.exchanges.count { it.status == ExchangeStatus.REQUESTED }
    Tab.MARKET -> if (role == Role.CHILD) s.exchanges.count { it.status == ExchangeStatus.DELIVERED } else 0
    Tab.PROMISE -> {
        val req = s.pendingRequest
        when {
            req != null -> if (req.signedBy(role)) 0 else 1
            s.agreement.signedBy(role) == null -> 1
            else -> 0
        }
    }
    else -> 0
}

@Composable
fun GelgoRoot(vm: GelgoViewModel, requestedTab: String?, onTabConsumed: () -> Unit) {
    val family by vm.family.collectAsState()
    val role by vm.role.collectAsState()
    val hasSession by vm.hasSession.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val s = family
    val r = role
    when {
        !hasSession || r == null -> Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = Color.Transparent) { pad ->
            Box(Modifier.background(GBrush.screen).padding(pad)) { OnboardingScreen(vm) }
        }
        s == null -> Loading(vm)
        else -> MainScaffold(vm, s, r, snackbar, requestedTab, onTabConsumed)
    }
}

@Composable
private fun Loading(vm: GelgoViewModel) {
    Column(Modifier.fillMaxSize().background(GBrush.screen).padding(32.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = G.Navy)
        Text("가족 정보를 불러오는 중이에요…", style = GText.body, modifier = Modifier.padding(top = 16.dp))
        Spacer(Modifier.height(24.dp))
        GButton("처음 화면으로", { vm.leaveFamily() }, style = BtnStyle.LINE)
    }
}

@Composable
private fun MainScaffold(
    vm: GelgoViewModel, s: FamilyState, role: Role, snackbar: SnackbarHostState,
    requestedTab: String?, onTabConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val tabs = tabsFor(role)
    var tabName by rememberSaveable(role) { mutableStateOf(Tab.HOME.name) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // 온보딩 마지막 단계: 보호자와 자녀가 모두 서명해서 약속이 활성화되기 전에는 약속 탭만 쓸 수 있다
    val promiseReady = s.agreement.fullySigned
    val tab = if (!promiseReady) Tab.PROMISE else Tab.valueOf(tabName).takeIf { it in tabs } ?: Tab.HOME
    var wasGated by rememberSaveable { mutableStateOf(!promiseReady) }
    // 온보딩 1단계(두 폰 모드 보호자): 가족을 만들면 먼저 초대 코드를 보여 준다. 자녀가 연결되거나 [다음]을 누르면 약속으로
    var inviteDone by rememberSaveable { mutableStateOf(false) }
    val showInvite = role == Role.PARENT && vm.isFirebase && !s.childLinked && !promiseReady && !inviteDone
    // 온보딩 1단계(두 폰 모드 자녀): 초대 코드로 연결되면 필수 권한 3개부터. 허용 전에는 빠져나갈 수 없다
    var permRefresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permRefresh++ }
    val childPermsOk = remember(permRefresh) {
        DeviceControl.hasUsageAccess() && DeviceControl.hasAccessibility(context) && DeviceControl.canDrawOverlays(context)
    }
    var permStepDone by rememberSaveable { mutableStateOf(childPermsOk) }
    // 조건: 자녀 역할 + 두 폰 모드 + 이 폰이 [자녀로 시작하기]에서 코드로 연결한 폰. 보호자 폰에서 시연용으로 자녀 화면으로 바꾸거나
    // 예전에 저장된 자녀 상태로 열렸을 때는 띄우지 않는다
    val showChildPerms = role == Role.CHILD && vm.isFirebase && vm.joinedAsChild && !(childPermsOk && permStepDone)
    // 온보딩 마지막(두 폰 모드 보호자): 약속 서명 뒤 관리 기기 등록 (UC-04 · D-170 부모 단독 등록). 등록 완료되면 홈으로
    var registerLater by rememberSaveable { mutableStateOf(false) }
    val dev = s.device
    val showRegister = role == Role.PARENT && vm.isFirebase && promiseReady &&
        (dev == null || (dev.status == DeviceStatus.PENDING && !registerLater))
    // 온보딩 마지막(두 폰 모드 자녀): 약속 서명 뒤 보호자가 관리 기기 등록을 끝낼 때까지 대기. 등록되면 자동으로 홈
    val showChildWait = role == Role.CHILD && vm.isFirebase && vm.joinedAsChild && promiseReady &&
        !showChildPerms && dev?.status != DeviceStatus.ACTIVE
    // 자녀 폰: 보호자가 등록을 시작했고 권한이 이미 다 있으면 바로 보고 → 등록 완료 + 차감 시작 (자녀는 누를 것 없음)
    LaunchedEffect(role, dev?.status, childPermsOk) {
        if (role == Role.CHILD && dev?.status == DeviceStatus.PENDING && childPermsOk) vm.reportPermission(quiet = true)
    }
    LaunchedEffect(promiseReady) {
        if (promiseReady && wasGated) {
            wasGated = false
            tabName = Tab.HOME.name; settingsOpen = false
            vm.toast("약속 완료! 이제 걸고를 시작해요")
        }
    }

    LaunchedEffect(requestedTab) {
        requestedTab?.let { t -> runCatching { Tab.valueOf(t.uppercase()) }.getOrNull()?.takeIf { it in tabs }?.let { tabName = it.name; settingsOpen = false } }
        onTabConsumed()
    }
    // 자녀 폰이 가족에 연결되면 곧바로(권한 설정 전에) 앱 아이콘을 올린다 → 보호자가 약속을 만들 때 아이콘이 보인다
    LaunchedEffect(role, s.familyId) { if (role == Role.CHILD && vm.isFirebase) vm.syncAppIcons() }
    // 자녀 폰이 관리 기기로 등록되고 권한 3개가 모두 허용되면 감시를 자동으로 켠다 (UC-04: 권한 허용 = 등록 완료)
    // 이미 켜 둔 폰은 앱을 열 때 서비스가 살아 있는지 다시 확인한다
    LaunchedEffect(role, s.device?.status) {
        val granted = DeviceControl.hasUsageAccess() && DeviceControl.hasAccessibility(context) && DeviceControl.canDrawOverlays(context)
        if (role == Role.CHILD && s.device != null &&
            (AppContainer.session.monitorEnabled || granted) && DeviceControl.hasUsageAccess()
        ) {
            runCatching { DeviceControl.startMonitor(context) }
        }
    }

    Scaffold(
        modifier = Modifier.background(GBrush.screen),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopBar(s, role, onSettings = { settingsOpen = !settingsOpen }) },
        bottomBar = {
            if (!showInvite && !showChildPerms && !showRegister && !showChildWait) NavigationBar(containerColor = Color.White.copy(alpha = .9f)) {
                tabs.forEach { t ->
                    val n = badgeCount(s, role, t)
                    NavigationBarItem(
                        enabled = promiseReady || t == Tab.PROMISE,
                        selected = !settingsOpen && t == tab,
                        onClick = { tabName = t.name; settingsOpen = false },
                        icon = {
                            BadgedBox(badge = { if (n > 0) Badge(containerColor = G.Coral) { Text("$n") } }) {
                                Icon(t.icon, t.label)
                            }
                        },
                        label = { Text(t.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = G.Navy, selectedTextColor = G.Navy, indicatorColor = G.Butter,
                            unselectedIconColor = G.Muted, unselectedTextColor = G.Muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad)) {
            val go: (Tab) -> Unit = { tabName = it.name; settingsOpen = false }
            if (settingsOpen) SettingsScreen(vm, s, role) { settingsOpen = false }
            else if (showInvite) InviteStep(s) { inviteDone = true }
            else if (showChildPerms) ChildPermissionStep(vm) { permStepDone = true; permRefresh++ }
            else if (showRegister) RegisterDeviceStep(vm, s) { registerLater = true }
            else if (showChildWait) ChildWaitRegisterStep(s)
            else when (tab) {
                Tab.HOME -> if (role == Role.CHILD) ChildHomeScreen(vm, s, go) { settingsOpen = true } else ParentHomeScreen(vm, s, go)
                Tab.HISTORY -> HistoryScreen(vm, s)
                Tab.STUDY -> StudyScreen(vm, s)
                Tab.APPROVE -> ApproveScreen(vm, s)
                Tab.MARKET -> MarketScreen(vm, s, role)
                Tab.PROMISE -> if (promiseReady) PromiseScreen(vm, s, role) else Column {
                    PromiseOnboardingBanner(s, role, vm.isFirebase)
                    Box(Modifier.weight(1f)) { PromiseScreen(vm, s, role) }
                }
            }
        }
    }
}

@Composable
private fun TopBar(s: FamilyState, role: Role, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 앱 로고·이름은 시작 화면에만 둔다 (UI 개편 1단계)
        Spacer(Modifier.weight(1f))
        if (role == Role.CHILD) {
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(G.Butter).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Coin(18.dp)
                Text("${LedgerMath.balance(s)}", fontWeight = FontWeight.ExtraBold, color = G.Navy, fontSize = 16.sp,
                    modifier = Modifier.padding(start = 6.dp))
            }
        } else {
            Text("보호자 · ${s.parentName}", fontWeight = FontWeight.Bold, color = G.Navy, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(G.NavySoft).padding(horizontal = 12.dp, vertical = 7.dp))
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Filled.Settings, "설정", tint = G.Muted,
            modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable(onClick = onSettings).padding(6.dp))
    }
}

/** 화면 공통 스크롤 컬럼 */
@Composable
fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PaddingValues(16.dp, 4.dp, 16.dp, 28.dp)),
        content = content,
    )
}

/** 가입 직후 약속 탭 위에 붙는 안내: 누가 서명했고 누가 남았는지 */
@Composable
private fun PromiseOnboardingBanner(s: FamilyState, role: Role, twoPhones: Boolean) {
    val parentOk = s.agreement.signedBy(Role.PARENT) != null
    val childOk = s.agreement.signedBy(Role.CHILD) != null
    val mineOk = if (role == Role.PARENT) parentOk else childOk
    val other = if (role == Role.PARENT) s.childName else s.parentName
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .92f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PinkyFace(46.dp)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text("먼저 약속을 정해요", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = G.Navy)
            Text(
                when {
                    !mineOk -> "약속을 확인하고 서명하면, ${other}의 서명까지 받은 뒤 홈으로 갈 수 있어요."
                    twoPhones -> "내 서명은 끝났어요. ${other}의 폰에서 서명하면 바로 시작돼요."
                    else -> "내 서명은 끝났어요. 설정 → 화면 바꾸기에서 ${other} 화면으로 바꿔 서명해 주세요."
                },
                style = GText.small, modifier = Modifier.padding(top = 2.dp),
            )
            if (role == Role.PARENT && twoPhones && !s.childLinked) {
                Text("초대 코드 ${s.inviteCode} · ${s.childName} 연결 기다리는 중", style = GText.small.copy(color = G.Navy, fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(top = 4.dp))
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(if (parentOk) "보호자 서명 완료" else "보호자 서명 전", if (parentOk) TagKind.GREEN else TagKind.NEUTRAL)
                Tag(if (childOk) "자녀 서명 완료" else "자녀 서명 전", if (childOk) TagKind.GREEN else TagKind.NEUTRAL)
            }
        }
    }
}

/** 가족을 만든 직후: 초대 코드를 크게 보여 주고, 자녀 폰이 연결되면 자동으로 약속 단계로 넘어간다 */
@Composable
private fun InviteStep(s: FamilyState, onNext: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(s.childLinked) { if (s.childLinked) onNext() }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(.5f))
        PinkyFace(110.dp)
        Text("우리 가족이 만들어졌어요!", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
            modifier = Modifier.padding(top = 16.dp))
        Text("${Josa.call(s.childName)}의 폰에서 걸고를 열고 [자녀로 시작하기]에\n아래 코드를 넣어 주세요.",
            style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp))
        Text(
            s.inviteCode.chunked(3).joinToString(" "), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
            letterSpacing = 4.sp,
            modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White).padding(horizontal = 28.dp, vertical = 14.dp),
        )
        Spacer(Modifier.height(12.dp))
        GButton(if (copied) "복사했어요" else "코드 복사하기", {
            clipboard.setText(AnnotatedString(s.inviteCode)); copied = true
        }, style = BtnStyle.GHOST, small = true)
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), color = G.Navy2, strokeWidth = 2.dp)
            Text("${Josa.call(s.childName)}의 폰 연결을 기다리는 중…", style = GText.small, modifier = Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.weight(1f))
        Text("연결되면 다음 단계(약속 정하기)로 자동으로 넘어가요.", style = GText.tiny, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        GButton("먼저 약속 정하러 가기", onNext, Modifier.fillMaxWidth(), BtnStyle.LINE)
    }
}

/** 보호자 온보딩 마지막: 자녀 폰을 관리 기기로 등록. 자녀가 권한을 이미 허용했으면 누르자마자 끝난다 */
@Composable
private fun RegisterDeviceStep(vm: GelgoViewModel, s: FamilyState, onLater: () -> Unit) {
    val pending = s.device?.status == DeviceStatus.PENDING
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(.5f))
        PinkyFace(110.dp)
        Text(if (pending) "거의 다 됐어요!" else "마지막 단계예요", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
            modifier = Modifier.padding(top = 16.dp))
        Text(
            if (pending) "${Josa.call(s.childName)}의 폰에서 확인하고 있어요.\n걸고가 열려 있으면 곧 등록이 끝나요."
            else "${Josa.call(s.childName)}의 폰을 관리 기기로 등록하면\n약속한 앱을 쓸 때 토큰이 빠지기 시작해요.",
            style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
        if (pending) {
            Spacer(Modifier.height(18.dp))
            CircularProgressIndicator(Modifier.size(22.dp), color = G.Navy2, strokeWidth = 2.5.dp)
        }
        Spacer(Modifier.weight(1f))
        if (!pending) {
            GButton("관리 기기로 등록하기", { vm.registerDevice() }, Modifier.fillMaxWidth())
        } else {
            Text("자녀 폰을 지금 쓸 수 없으면 먼저 홈으로 가도 돼요. 등록은 자동으로 끝나요.", style = GText.tiny, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            GButton("홈으로 먼저 가기", onLater, Modifier.fillMaxWidth(), BtnStyle.LINE)
        }
    }
}

/** 자녀 온보딩 마지막: 보호자가 이 폰을 관리 기기로 등록할 때까지 기다린다 (등록되면 바로 홈) */
@Composable
private fun ChildWaitRegisterStep(s: FamilyState) {
    val pending = s.device?.status == DeviceStatus.PENDING
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(.6f))
        PinkyFace(120.dp)
        Text("조금만 기다려 줘!", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = G.Navy,
            modifier = Modifier.padding(top = 18.dp))
        Text(
            if (pending) "${Josa.pick(s.parentName, "이", "가")} 등록을 시작했어요.\n곧 끝나요!"
            else "${Josa.pick(s.parentName, "이", "가")} 이 폰을 관리 기기로 등록하면\n바로 걸고를 쓸 수 있어요.",
            style = GText.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(20.dp))
        CircularProgressIndicator(Modifier.size(22.dp), color = G.Navy2, strokeWidth = 2.5.dp)
        Spacer(Modifier.weight(1f))
        Text("${s.parentName} 폰의 걸고에서 [관리 기기로 등록하기]를 누르면 돼요.", style = GText.tiny, textAlign = TextAlign.Center)
    }
}

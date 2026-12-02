package com.gelgo.app.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gelgo.app.R
import com.gelgo.app.device.DeviceControl
import com.gelgo.app.domain.ExchangeStatus
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.Role
import com.gelgo.app.infra.AppContainer
import com.gelgo.app.ui.components.Coin
import com.gelgo.app.ui.components.GButton
import com.gelgo.app.ui.components.BtnStyle
import com.gelgo.app.ui.screens.ApproveScreen
import com.gelgo.app.ui.screens.ChildHomeScreen
import com.gelgo.app.ui.screens.HistoryScreen
import com.gelgo.app.ui.screens.MarketScreen
import com.gelgo.app.ui.screens.OnboardingScreen
import com.gelgo.app.ui.screens.ParentHomeScreen
import com.gelgo.app.ui.screens.PromiseScreen
import com.gelgo.app.ui.screens.SettingsScreen
import com.gelgo.app.ui.screens.StudyScreen
import com.gelgo.app.ui.theme.G
import com.gelgo.app.ui.theme.GText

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
        !hasSession || r == null -> Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = G.Cream) { pad ->
            Box(Modifier.padding(pad)) { OnboardingScreen(vm) }
        }
        s == null -> Loading(vm)
        else -> MainScaffold(vm, s, r, snackbar, requestedTab, onTabConsumed)
    }
}

@Composable
private fun Loading(vm: GelgoViewModel) {
    Column(Modifier.fillMaxSize().background(G.Cream).padding(32.dp), verticalArrangement = Arrangement.Center,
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
    val tab = Tab.valueOf(tabName).takeIf { it in tabs } ?: Tab.HOME

    LaunchedEffect(requestedTab) {
        requestedTab?.let { t -> runCatching { Tab.valueOf(t.uppercase()) }.getOrNull()?.takeIf { it in tabs }?.let { tabName = it.name; settingsOpen = false } }
        onTabConsumed()
    }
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
        containerColor = G.Cream,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopBar(s, role, onSettings = { settingsOpen = !settingsOpen }) },
        bottomBar = {
            NavigationBar(containerColor = androidx.compose.ui.graphics.Color.White) {
                tabs.forEach { t ->
                    val n = badgeCount(s, role, t)
                    NavigationBarItem(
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
            else when (tab) {
                Tab.HOME -> if (role == Role.CHILD) ChildHomeScreen(vm, s, go) { settingsOpen = true } else ParentHomeScreen(vm, s, go)
                Tab.HISTORY -> HistoryScreen(vm, s)
                Tab.STUDY -> StudyScreen(vm, s)
                Tab.APPROVE -> ApproveScreen(vm, s)
                Tab.MARKET -> MarketScreen(vm, s, role)
                Tab.PROMISE -> PromiseScreen(vm, s, role)
            }
        }
    }
}

@Composable
private fun TopBar(s: FamilyState, role: Role, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(G.Cream).statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)))
        Text("걸고", fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = G.Navy, modifier = Modifier.padding(start = 8.dp))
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

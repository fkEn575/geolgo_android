package com.gelgo.app.device

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.gelgo.app.domain.AgreementVersion
import com.gelgo.app.domain.Defaults
import com.gelgo.app.domain.FamilyCommands
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.TimeKeys
import com.gelgo.app.infra.AppContainer
import com.gelgo.app.infra.LocalPolicyCache
import com.gelgo.app.infra.OfflineEventQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.floor

/**
 * 자녀 기기 감시 서비스 (기능 5 · UC-07 사용시간 관리). device 계층은 원장에 직접 쓰지 않는다(§4-1 금지 5):
 *  1초마다: 지금 켜진 앱 확인 → 약속에 있는 앱이면 (앱 배수 × 시간대 배수 ÷ 60) 토큰을 **잠정** 누적
 *  1분마다: 누적분을 배치로 OfflineEventQueue 에 넣고 → flush() → UsageService.receiveBatch (확정 정산)
 *  고차감 앱(앱 배수 ×2 이상)을 새로 열면 → 3초 고뇌 팝업 (FR-TOK-04)
 *  잔액 1~3 → 경고 팝업 (PPT UC-07 4단계) / 잔액 0 이하 → DeviceControlService.requestBlock (홈 복귀 + 차단 화면)
 *  서버 상태가 없으면(오프라인) 24시간 안에 검증된 LocalPolicyCache 로 잠정 판단 (§4-3)
 */
class UsageMonitorService : Service() {

    private class Acc(val label: String, var startedAt: Long) {
        var endedAt = startedAt
        var seconds = 0
        var cost = 0.0  // 아직 정산하지 않은 토큰(소수 포함) — 잠정 차감
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private val acc = mutableMapOf<String, Acc>()
    private var lastFlushAt = 0L
    private var lastReportAt = 0L
    private var lastNotifyAt = 0L
    private var lastBlockAt = 0L
    private var lastPauseAt = 0L
    private var prevFg: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppContainer.init(this)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifications.ID_MONITOR, Notifications.monitor(this, "준비 중…"), type)
        if (loop?.isActive != true) {
            lastFlushAt = System.currentTimeMillis()
            loop = scope.launch {
                while (isActive) {
                    runCatching { tick() }
                    delay(1_000)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        // 남은 사용분을 큐에 넣고 종료 (다음에 연결되면 정산)
        val batches = drainAcc(System.currentTimeMillis())
        scope.launch { batches.forEach { OfflineEventQueue.enqueue(it) } }.invokeOnCompletion { scope.cancel() }
        super.onDestroy()
    }

    private fun isUnmanaged(pkg: String) =
        pkg == packageName || pkg in Defaults.ALWAYS_EXCLUDED || pkg.contains("launcher") || pkg.contains("dialer")

    private suspend fun tick() {
        val usage = AppContainer.usage
        if (!usage.hasPermission()) {
            notifyStatus("사용 정보 접근 권한이 꺼져 있어요")
            return
        }
        val st = AppContainer.store.state.value
        val now = AppContainer.ledger.clock.now()
        if (st != null) LocalPolicyCache.remember(st.agreement, LedgerMath.balance(st))
        val agreement: AgreementVersion = st?.agreement
            ?: LocalPolicyCache.agreement?.takeIf { LocalPolicyCache.isValid() } ?: return
        val serverBalance = st?.let(LedgerMath::balance) ?: LocalPolicyCache.balance

        // 1) 지금 켜진 앱 — 화면이 꺼졌으면 사용 없음(5-10). 앱 전환은 접근성 신호가 더 빠르다
        val screenFg = usage.currentForegroundPackage()
        val fast = if (GelgoAccessibilityService.instance != null) ForegroundSignal.packageName else null
        val fg = (if (screenFg == null) null else fast ?: screenFg)?.takeUnless(::isUnmanaged)
        val hour = st?.let { LedgerMath.currentHour(it, now) } ?: TimeKeys.hourOf(now)
        val rule = agreement.ruleFor(fg)
        val cost = agreement.getMultiplier(fg, hour).toDouble()

        // 2) 1초 사용 누적 (약속에 있는 앱만 — 승인되지 않은 앱은 측정·차단하지 않음, 5-9)
        if (fg != null && rule != null) {
            val a = acc.getOrPut(fg) { Acc(rule.label, now) }
            if (a.seconds == 0) a.startedAt = now
            a.seconds += 1
            a.cost += cost / 60.0
            a.endedAt = now
        }
        val provisional = serverBalance - floor(acc.values.sumOf { it.cost }).toInt() // 잠정 잔액

        // 3) 고차감 앱을 새로 열면 → 3초 고뇌 팝업
        if (fg != prevFg && fg != null && rule != null && rule.multiplier >= 2 && provisional > 0 &&
            !LocalPolicyCache.isConfirmed(fg, now) && now - lastPauseAt > 3_000 && DeviceControl.canDrawOverlays(this)
        ) {
            lastPauseAt = now
            startActivity(PauseActivity.intent(this, fg, rule.label, cost, provisional))
        }
        prevFg = fg

        // 4) 1분 정산 (잠정 잔액이 바닥나면 바로 정산)
        val runsOut = cost > 0 && provisional <= 0
        var balance = provisional
        if (now - lastFlushAt >= 60_000 || runsOut) {
            lastFlushAt = now
            drainAcc(now).forEach { OfflineEventQueue.enqueue(it) }
            OfflineEventQueue.flush(AppContainer.usageService)?.let { balance = it.balance }
        }

        // 5) 경고 / 차단 (AD-07: [1~3] 경고 · [3 초과] 계속 · [0] 차단)
        if (balance > LedgerMath.LOW_BALANCE) LocalPolicyCache.lowWarned = false
        if (LedgerMath.isLow(balance) && !LocalPolicyCache.lowWarned) {
            LocalPolicyCache.lowWarned = true
            Notifications.warn(this, "토큰이 ${balance}개 남았어요", "곧 잠겨요. 꼭 필요한 앱만 써요.")
            if (DeviceControl.canDrawOverlays(this)) startActivity(WarnActivity.intent(this, balance))
        }
        if (fg != null && cost > 0 && LedgerMath.isBlocked(balance) && now - lastBlockAt > 2_000) {
            lastBlockAt = now
            AppContainer.deviceControl.requestBlock(AppContainer.session.installId, fg)
        }

        // 6) 권한 상태 + 설치 앱 목록 보고 (10분마다, 부모가 등록을 시작한 뒤에만) — UC-04 reportPermission
        if (st?.device != null && now - lastReportAt > 10 * 60_000) {
            lastReportAt = now
            runCatching {
                AppContainer.deviceManagement.reportPermission(
                    AppContainer.session.installId, usage.hasPermission(),
                    GelgoAccessibilityService.isEnabled(this), DeviceControl.canDrawOverlays(this), usage.installedApps(),
                )
            }
        }

        notifyStatus(if (fg != null && rule != null) "${rule.label} 사용 중 · 분당 ${fmt(cost)}토큰 · 잔액 $balance" else "잔액 ${balance}토큰")
    }

    /** 배치 키 `b-{deviceId}-{시작 epoch초}-{앱}` — 같은 배치를 다시 보내도 차감 1회 (5-7) */
    private fun drainAcc(now: Long): List<FamilyCommands.UsageBatch> {
        val device = AppContainer.session.installId
        val out = mutableListOf<FamilyCommands.UsageBatch>()
        for ((pkg, a) in acc) {
            if (a.seconds <= 0) continue
            val tokens = floor(a.cost).toInt()
            a.cost -= tokens
            out += FamilyCommands.UsageBatch("b-$device-${a.startedAt / 1000}-$pkg", pkg, a.label, a.startedAt, a.endedAt, a.seconds, tokens)
            a.seconds = 0
            a.startedAt = now
        }
        return out
    }

    private fun notifyStatus(text: String) {
        val now = System.currentTimeMillis()
        if (now - lastNotifyAt < 15_000) return
        lastNotifyAt = now
        if (DeviceControl.canNotify(this)) {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(this).notify(Notifications.ID_MONITOR, Notifications.monitor(this, text))
        }
    }

    private fun fmt(d: Double) = if (d == floor(d)) d.toInt().toString() else "%.1f".format(d)
}

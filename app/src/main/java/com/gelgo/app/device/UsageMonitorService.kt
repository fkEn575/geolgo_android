package com.gelgo.app.device

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.gelgo.app.domain.Defaults
import com.gelgo.app.domain.FamilyCommands
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.TimeKeys
import com.gelgo.app.domain.newId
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
 * 자녀 기기 감시 서비스 (UC-07 사용시간 관리).
 *  1초마다: 지금 켜진 앱 확인 → 약속에 있는 앱이면 (앱 배수 × 시간대 배수 ÷ 60) 토큰을 쌓는다.
 *  1분마다: 쌓인 사용을 배치 하나로 저장(오프라인 큐 경유, 배치 ID = 멱등 키). (D-159 1분 = 전송 주기)
 *  새로 연 유료 앱 → "3초만 생각해요" 화면, 잔액 0 → 잠금 화면.
 */
class UsageMonitorService : Service() {

    private class Acc(val label: String, var startedAt: Long) {
        var endedAt = startedAt
        var seconds = 0
        var cost = 0.0  // 아직 차감하지 않은 토큰(소수 포함)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private val acc = mutableMapOf<String, Acc>()
    private var lastFlushAt = 0L
    private var lastAppsUploadAt = 0L
    private var lastNotifyAt = 0L
    private var lastLockAt = 0L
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
        // 남은 사용분을 큐에 넣고 종료
        val now = System.currentTimeMillis()
        val batches = drainAcc(now)
        scope.launch { batches.forEach { OfflineEventQueue.enqueue(it) } }.invokeOnCompletion { scope.cancel() }
        super.onDestroy()
    }

    private suspend fun tick() {
        val store = AppContainer.store
        val st = store.state.value ?: return
        val usage = AppContainer.usage
        if (!usage.hasPermission()) {
            notifyStatus("사용정보 접근 권한이 꺼져 있어요", force = false)
            return
        }
        val now = System.currentTimeMillis()

        // 1) 지금 켜진 앱
        val fg = usage.currentForegroundPackage()?.takeUnless { it == packageName || it in Defaults.ALWAYS_EXCLUDED }
        val hour = LedgerMath.currentHour(st, now)
        val rule = st.agreement.ruleFor(fg)
        val cost = LedgerMath.costPerMinute(st.agreement, fg, hour)

        // 2) 1초 사용 누적 (약속에 있는 앱만 — 승인되지 않은 앱은 측정·차단하지 않음)
        if (fg != null && rule != null) {
            val a = acc.getOrPut(fg) { Acc(rule.label, now) }
            if (a.seconds == 0) a.startedAt = now
            a.seconds += 1
            a.cost += cost / 60.0
            a.endedAt = now
        }

        val balance = LedgerMath.balance(st)
        val pending = acc.values.sumOf { it.cost }

        // 3) 새로 연 유료 앱 → 3초 고민 화면
        if (fg != prevFg && fg != null && rule != null && cost > 0 && balance - pending > 0 &&
            !LocalPolicyCache.isConfirmed(fg, now) && now - lastPauseAt > 3_000
        ) {
            lastPauseAt = now
            startActivity(PauseActivity.intent(this, fg, rule.label, cost, balance))
        }
        prevFg = fg

        // 4) 1분 정산 (잔액을 다 쓰게 되면 바로 정산)
        val runsOut = cost > 0 && balance - pending <= 0
        if (now - lastFlushAt >= 60_000 || runsOut) {
            lastFlushAt = now
            drainAcc(now).forEach { OfflineEventQueue.enqueue(it) }
            OfflineEventQueue.flush(store)
        }

        // 5) 잔액 0 + 유료 앱 → 잠금 화면
        val after = store.state.value ?: st
        val balAfter = LedgerMath.balance(after)
        if (fg != null && cost > 0 && balAfter <= 0 && now - lastLockAt > 2_000) {
            lastLockAt = now
            if (DeviceControl.canDrawOverlays(this)) {
                startActivity(LockActivity.intent(this))
            } else {
                Notifications.warn(this, "오늘 토큰을 다 썼어요", "공부로 토큰을 벌면 다시 쓸 수 있어요")
            }
        }

        // 6) 잔액 20%·10% 경고 (하루 한 번씩)
        warnIfLow(after, now)

        // 7) 설치된 앱 목록 올리기 (10분마다) — 부모가 약속에 앱을 추가할 때 씀
        if (now - lastAppsUploadAt > 10 * 60_000) {
            lastAppsUploadAt = now
            val apps = usage.installedApps()
            runCatching { store.update { FamilyCommands.updateDeviceApps(it, apps) } }
        }

        notifyStatus(
            if (fg != null && rule != null) "${rule.label} 사용 중 · 분당 ${fmt(cost)}토큰 · 잔액 $balAfter"
            else "잔액 ${balAfter}토큰", force = false
        )
    }

    private fun drainAcc(now: Long): List<FamilyCommands.UsageBatch> {
        val out = mutableListOf<FamilyCommands.UsageBatch>()
        for ((pkg, a) in acc) {
            if (a.seconds <= 0) continue
            val tokens = floor(a.cost).toInt()
            a.cost -= tokens
            out += FamilyCommands.UsageBatch(newId("ub_"), pkg, a.label, a.startedAt, a.endedAt, a.seconds, tokens)
            a.seconds = 0
            a.startedAt = now
        }
        return out
    }

    private fun warnIfLow(st: com.gelgo.app.domain.FamilyState, now: Long) {
        val day = TimeKeys.dayKey(now)
        if (LocalPolicyCache.warnedDay != day) {
            LocalPolicyCache.warnedDay = day
            LocalPolicyCache.warnedLevel = 100
        }
        val bal = LedgerMath.balance(st)
        if (bal <= 0) return
        val pct = LedgerMath.remainingPercent(st, now)
        if (pct <= 10 && LocalPolicyCache.warnedLevel > 10) {
            LocalPolicyCache.warnedLevel = 10
            Notifications.warn(this, "남은 토큰이 10%뿐이에요", "곧 잠겨요. 꼭 필요한 앱만 써요. (잔액 ${bal}토큰)")
        } else if (pct <= 20 && LocalPolicyCache.warnedLevel > 20) {
            LocalPolicyCache.warnedLevel = 20
            Notifications.warn(this, "남은 토큰이 20% 아래예요", "아껴 쓰면 보상에 더 가까워져요. (잔액 ${bal}토큰)")
        }
    }

    private fun notifyStatus(text: String, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifyAt < 15_000) return
        lastNotifyAt = now
        if (DeviceControl.canNotify(this)) {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(this).notify(Notifications.ID_MONITOR, Notifications.monitor(this, text))
        }
    }

    private fun fmt(d: Double) = if (d == floor(d)) d.toInt().toString() else "%.1f".format(d)
}

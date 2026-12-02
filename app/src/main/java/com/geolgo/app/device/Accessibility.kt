package com.geolgo.app.device

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.geolgo.app.domain.OsResult

/**
 * 앞에 나온 앱 신호 — 접근성 이벤트로 앱 전환을 즉시(3초 이내, NFR-PERF-01) 받는다.
 * 감시 서비스와 공부 스톱워치(3-2: 다른 앱으로 나가면 정지)가 같이 쓴다. 별도 감지를 만들지 않는다.
 */
object ForegroundSignal {
    @Volatile var packageName: String? = null
        private set
    @Volatile var at: Long = 0L
        private set

    private val listeners = mutableSetOf<(String) -> Unit>()

    fun update(pkg: String, now: Long = System.currentTimeMillis()) {
        if (pkg == packageName) return
        packageName = pkg
        at = now
        synchronized(listeners) { listeners.toList() }.forEach { runCatching { it(pkg) } }
    }

    fun addListener(l: (String) -> Unit) = synchronized(listeners) { listeners += l }
    fun removeListener(l: (String) -> Unit) = synchronized(listeners) { listeners -= l }
}

/**
 * 접근성 서비스 (권한 3종 중 하나, 기준서 §2-5).
 *  ① 앱 전환 즉시 감지 → ForegroundSignal
 *  ② 차단 시 홈 강제 복귀 — performGlobalAction(GLOBAL_ACTION_HOME)
 * 화면 내용은 읽지 않는다(이벤트의 패키지 이름만 쓴다). 숏폼 분리 감지(FR-TOK-03)는 범위 밖.
 */
class GelgoAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui") return
        // 우리가 띄운 팝업·차단 창이 앱 전환으로 잡히면 유튜브 사용이 끊긴 것처럼 보인다
        if (pkg == packageName && OverlayUi.showing) return
        // 키보드 창은 앱 전환이 아니다 (유튜브 검색 중 키보드가 떠도 유튜브 사용으로 본다)
        val cls = event.className?.toString().orEmpty()
        if ("inputmethod" in pkg.lowercase() || "keyboard" in pkg.lowercase() || "InputMethod" in cls) return
        ForegroundSignal.update(pkg)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: GelgoAccessibilityService? = null
            private set

        /** 홈 화면으로 강제 복귀. 접근성 서비스가 꺼져 있으면 false */
        fun goHome(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false

        fun isEnabled(ctx: Context): Boolean {
            if (instance != null) return true
            val me = ComponentName(ctx, GelgoAccessibilityService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}

/**
 * 차단 실행 — AndroidUsageStatsAdapter.sendBlockCommand 가 이것을 부른다.
 * 일반 Play 설치 앱은 OS 수준 앱 정지(setPackagesSuspended)를 쓸 수 없어서(PoC B-3)
 * ① 접근성 홈 복귀 ② 오버레이 차단 화면 두 수단을 함께 쓰고, 결과를 osResult 로 돌려준다.
 *   둘 다 됨 → SUCCESS / 하나만 됨 → PENDING / 둘 다 안 됨 → FAILED
 */
object BlockController {
    private const val TAG = "GelgoMonitor"

    fun block(ctx: Context, packageName: String): OsResult {
        val home = GelgoAccessibilityService.goHome()
        // 접근성 창을 우선(백그라운드 Activity 실행 제약을 받지 않음), 안 되면 Activity 로 대신
        val overlay = if (OverlayUi.canShow()) OverlayUi.showLock()
        else DeviceControl.canDrawOverlays(ctx) && runCatching { ctx.startActivity(LockActivity.intent(ctx)) }.isSuccess
        Log.d(TAG, "block pkg=$packageName home=$home overlay=$overlay (a11y=${OverlayUi.canShow()})")
        return when {
            home && overlay -> OsResult.SUCCESS
            home || overlay -> OsResult.PENDING
            else -> OsResult.FAILED
        }
    }
}

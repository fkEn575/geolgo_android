package com.gelgo.app.infra

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.Process
import com.gelgo.app.domain.AiResult
import com.gelgo.app.domain.DeviceApp
import com.gelgo.app.domain.IPaymentVerifier
import com.gelgo.app.domain.IUsageCollector
import com.gelgo.app.domain.IVisionJudge
import com.gelgo.app.domain.Plan
import kotlinx.coroutines.delay

/*
 * [어댑터 패턴] 외부 시스템 API를 도메인 포트 인터페이스 모양으로 맞춘다.
 * 외부 API에만 쓴다(교수님 피드백).
 */

/**
 * Vision LLM 자리. 실제 API 키가 없어서 가짜로 판독한다:
 * 약 2초 뒤, 사진이 있으면 "통과", 없으면 "보류"(부모 직접 확인).
 * 실제 LLM으로 바꿀 때는 이 클래스만 교체하면 된다.
 */
class FakeVisionJudgeAdapter : IVisionJudge {
    override suspend fun judge(photoJpeg: ByteArray?, subject: String): AiResult {
        delay(2200)
        return if (photoJpeg != null && photoJpeg.size > 2_000) AiResult.PASS else AiResult.HOLD
    }
}

/** Google Play 결제 자리. 항상 성공으로 응답한다 */
class FakePaymentAdapter : IPaymentVerifier {
    override suspend fun verify(plan: Plan): Boolean {
        delay(300)
        return true
    }
}

/**
 * Android UsageStatsManager 어댑터.
 * OS 사용 이벤트에서 마지막으로 앞에 나온(RESUMED) 앱을 "지금 켜진 앱"으로 본다.
 * 화면이 꺼졌거나 잠금 화면이면 사용 중이 아닌 것으로 본다(미측정 구간을 차감하지 않음).
 */
class AndroidUsageStatsAdapter(private val context: Context) : IUsageCollector {
    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private var lastQueryAt = 0L
    private var lastFgAt = 0L
    private var lastFg: String? = null

    override fun hasPermission(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    @Suppress("DEPRECATION")
    @Synchronized
    override fun currentForegroundPackage(): String? {
        val now = System.currentTimeMillis()
        val begin = if (lastQueryAt == 0L) now - 10 * 60_000 else lastQueryAt - 2_000
        runCatching {
            val events = usm.queryEvents(begin, now)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                // MOVE_TO_FOREGROUND(=ACTIVITY_RESUMED, 1)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.timeStamp >= lastFgAt) {
                    lastFg = e.packageName
                    lastFgAt = e.timeStamp
                }
            }
        }
        lastQueryAt = now
        if (!power.isInteractive || keyguard.isKeyguardLocked) return null
        return lastFg
    }

    @Suppress("DEPRECATION")
    override fun installedApps(): List<DeviceApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { DeviceApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
    }
}

package com.geolgo.app.infra

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log
import com.geolgo.app.domain.AiResult
import com.geolgo.app.domain.DeviceApp
import com.geolgo.app.domain.ForegroundEvent
import com.geolgo.app.domain.IPaymentVerifier
import com.geolgo.app.domain.IPushSender
import com.geolgo.app.domain.IUsageCollector
import com.geolgo.app.domain.IVisionJudge
import com.geolgo.app.domain.OsResult
import com.geolgo.app.domain.Plan
import com.geolgo.app.domain.Role
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

/*
 * [어댑터 패턴] 외부 시스템 API를 도메인 포트 인터페이스 모양으로 맞춘다.
 * 외부 API에만 쓴다(교수님 피드백): Vision LLM · 결제 · 푸시 · UsageStats 4종.
 */

/** 외부 Vision LLM API 자리 (adaptee). 실제 키가 없어 가짜로 판독한다 */
interface VisionLlmApi {
    suspend fun analyze(jpeg: ByteArray, prompt: String): String
}

/** 가짜 Vision LLM — 약 2초 뒤, 사진이 충분히 크면 "PASS", 아니면 "UNSURE" */
class FakeVisionLlmApi : VisionLlmApi {
    override suspend fun analyze(jpeg: ByteArray, prompt: String): String {
        delay(2200)
        return if (jpeg.size > 2_000) "PASS" else "UNSURE"
    }
}

/**
 * LLMReviewAdapter { adaptee: VisionLlmApi } — IVisionJudge 구현.
 * 보내기 전에 stripExif(image)로 사진 위치정보 등 메타데이터를 지운다.
 * 응답이 PASS 가 아니면 전부 HOLD (AI는 거절하지 않는다).
 */
class LLMReviewAdapter(private val adaptee: VisionLlmApi = FakeVisionLlmApi()) : IVisionJudge {
    override suspend fun judge(image: ByteArray?, subject: String): AiResult {
        val clean = image?.let(::stripExif) ?: return AiResult.HOLD
        val answer = adaptee.analyze(clean, "이 사진이 '$subject' 공부를 한 흔적인지 PASS / UNSURE 로만 답하세요")
        return if (answer.trim().uppercase() == "PASS") AiResult.PASS else AiResult.HOLD
    }

    /** 사진을 다시 인코딩해 EXIF(위치·기기 정보)를 버린다 */
    fun stripExif(image: ByteArray): ByteArray = runCatching {
        val bmp = BitmapFactory.decodeByteArray(image, 0, image.size) ?: return image
        ByteArrayOutputStream().use { os ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, os)
            os.toByteArray()
        }
    }.getOrDefault(image)
}

/** Google Play 결제 자리 (PaymentVerificationAdapter). 항상 성공으로 응답한다 */
class FakePaymentAdapter : IPaymentVerifier {
    override suspend fun verify(plan: Plan): Boolean {
        delay(300)
        return true
    }
}

/**
 * PushAdapter 자리. FCM 푸시는 이번 범위에서 제외(기준서 §1-3) —
 * 받는 쪽 폰은 Firestore 실시간 구독으로 화면·배지가 바로 바뀐다. 앱이 꺼져 있으면 알림이 없다.
 */
class RealtimeOnlyPushAdapter : IPushSender {
    override fun send(to: Role, message: String) {
        runCatching { Log.d("GelgoPush", "[$to] $message (FCM 제외 — 실시간 구독으로 대체)") }
    }
}

/**
 * AndroidUsageStatsAdapter { adaptee: UsageStatsManager }.
 * OS 사용 이벤트에서 마지막으로 앞에 나온(RESUMED) 앱을 "지금 켜진 앱"으로 본다.
 * 화면이 꺼졌거나 잠금 화면이면 사용 중이 아닌 것으로 본다(5-10, 미측정 구간을 차감하지 않음).
 * 차단(sendBlockCommand)은 기기 계층이 넣어 주는 blockHandler(접근성 홈 복귀 + 오버레이)에 맡긴다.
 */
class AndroidUsageStatsAdapter(private val context: Context) : IUsageCollector {
    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private var lastQueryAt = 0L
    private var lastFgAt = 0L
    private var lastFg: String? = null

    /** device 계층이 앱 시작 때 넣는다 (BlockController.block) */
    @Volatile var blockHandler: ((String) -> OsResult)? = null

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
    override fun getUsageEvents(from: Long, to: Long): List<ForegroundEvent> {
        val out = mutableListOf<ForegroundEvent>()
        runCatching {
            val events = usm.queryEvents(from, to)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                // MOVE_TO_FOREGROUND(= ACTIVITY_RESUMED, 1)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) out += ForegroundEvent(e.packageName, e.timeStamp)
            }
        }
        return out
    }

    @Synchronized
    override fun currentForegroundPackage(): String? {
        val now = System.currentTimeMillis()
        val begin = if (lastQueryAt == 0L) now - 10 * 60_000 else lastQueryAt - 2_000
        getUsageEvents(begin, now).forEach { if (it.at >= lastFgAt) { lastFg = it.packageName; lastFgAt = it.at } }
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

    override fun sendBlockCommand(deviceId: String, packageName: String): OsResult =
        blockHandler?.invoke(packageName) ?: OsResult.FAILED
}

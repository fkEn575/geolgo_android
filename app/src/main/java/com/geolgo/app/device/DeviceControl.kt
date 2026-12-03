package com.geolgo.app.device

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.geolgo.app.R
import com.geolgo.app.infra.AppContainer
import com.geolgo.app.ui.MainActivity

/** 기기 권한 3종(사용 정보 · 접근성 · 다른 앱 위에 표시) 확인·설정 화면 열기·앱 실행 같은 Android 쪽 잡일 */
object DeviceControl {
    fun hasUsageAccess(): Boolean = AppContainer.usage.hasPermission()
    fun canDrawOverlays(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun canNotify(ctx: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun hasAccessibility(ctx: Context): Boolean = GelgoAccessibilityService.isEnabled(ctx)

    /** Android 10+ 는 package: 를 붙이면 걸고 항목이 바로 열린다. 안 되는 기기는 목록 화면으로 */
    fun openUsageAccessSettings(ctx: Context) =
        safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) ||
            safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    /** 배터리 최적화 예외: 시스템이 "허용 / 거부" 창을 바로 띄워 준다 (감시 서비스가 꺼지지 않게) */
    fun ignoresBatteryOptimization(ctx: Context): Boolean =
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    fun requestIgnoreBatteryOptimization(ctx: Context) =
        safeStart(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))

    fun openAccessibilitySettings(ctx: Context) = safeStart(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openOverlaySettings(ctx: Context) = safeStart(ctx,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))

    fun startMonitor(ctx: Context) {
        AppContainer.session.monitorEnabled = true
        ContextCompat.startForegroundService(ctx, Intent(ctx, UsageMonitorService::class.java))
    }

    fun stopMonitor(ctx: Context) {
        AppContainer.session.monitorEnabled = false
        ctx.stopService(Intent(ctx, UsageMonitorService::class.java))
    }

    fun goHome(ctx: Context) = safeStart(ctx,
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))

    /** 설치된 앱 실행. 설치돼 있지 않으면 false */
    fun launchApp(ctx: Context, pkg: String): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return safeStart(ctx, intent)
    }

    fun isInstalled(ctx: Context, pkg: String): Boolean = ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    /** 긴급 전화는 잠금 중에도 항상 허용 — 전화 앱의 다이얼 화면만 연다 */
    fun dial(ctx: Context, number: String?) = safeStart(ctx,
        Intent(Intent.ACTION_DIAL, if (number != null) Uri.parse("tel:$number") else null))

    fun openGelgo(ctx: Context, tab: String? = null) = safeStart(ctx,
        Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))

    private fun safeStart(ctx: Context, intent: Intent): Boolean = runCatching {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

object Notifications {
    const val CH_MONITOR = "monitor"
    const val CH_WARN = "warn"
    const val ID_MONITOR = 1
    const val ID_WARN = 2

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, "약속 지키는 중", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_WARN, "토큰 알림", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun monitor(ctx: Context, text: String) = NotificationCompat.Builder(ctx, CH_MONITOR)
        .setSmallIcon(R.drawable.ic_stat_gelgo)
        .setContentTitle("걸고가 약속을 지키고 있어요")
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(openApp(ctx))
        .build()

    fun warn(ctx: Context, title: String, body: String) {
        if (!DeviceControl.canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_WARN)
            .setSmallIcon(R.drawable.ic_stat_gelgo)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(ctx).notify(ID_WARN, n)
    }
}

/** 기기를 다시 켰을 때 감시 서비스 다시 시작 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AppContainer.init(context)
        if (AppContainer.session.monitorEnabled && AppContainer.session.role == "CHILD") {
            runCatching { DeviceControl.startMonitor(context) }
        }
    }
}

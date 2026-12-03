package com.geolgo.app.device

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import com.geolgo.app.infra.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * 자녀 폰에 설치된 앱 아이콘을 작게(96px WebP) 줄여서 올린다 → 보호자 폰에 그 앱이 없어도 아이콘이 보인다.
 * 앱 목록을 보고할 때(reportPermission) 같이 부르고, 목록이 그대로면 다시 올리지 않는다.
 * 전체 크기는 Firestore 문서 한도(1MiB)보다 넉넉히 작게 자른다. 약속에 들어 있는 앱을 먼저 넣는다.
 */
object AppIconSync {
    private const val PX = 96
    private const val QUALITY = 75
    private const val MAX_TOTAL_BYTES = 800_000

    @Volatile private var lastSignature: String? = null

    suspend fun upload(ctx: Context) = withContext(Dispatchers.Default) {
        val apps = AppContainer.usage.installedApps()
        if (apps.isEmpty()) return@withContext
        val signature = apps.map { it.packageName }.sorted().joinToString(",")
        if (signature == lastSignature) return@withContext

        val inRules = AppContainer.store.state.value?.agreement?.appRules?.map { it.packageName }?.toSet().orEmpty()
        val ordered = apps.sortedBy { if (it.packageName in inRules) 0 else 1 }
        val pm = ctx.packageManager
        val out = LinkedHashMap<String, ByteArray>()
        var total = 0
        for (a in ordered) {
            val bytes = runCatching { encode(pm.getApplicationIcon(a.packageName).toBitmap(PX, PX)) }.getOrNull() ?: continue
            if (total + bytes.size > MAX_TOTAL_BYTES) break
            out[a.packageName] = bytes
            total += bytes.size
        }
        AppContainer.store.putAppIcons(out)
        lastSignature = signature
    }

    private fun encode(b: Bitmap): ByteArray = ByteArrayOutputStream().use { os ->
        @Suppress("DEPRECATION")
        val fmt = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        b.compress(fmt, QUALITY, os)
        os.toByteArray()
    }
}

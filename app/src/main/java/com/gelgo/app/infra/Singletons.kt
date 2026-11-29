package com.gelgo.app.infra

import android.content.Context
import com.gelgo.app.domain.FamilyCommands
import com.gelgo.app.domain.IFamilyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/*
 * [싱글톤 패턴] 기기 안에 하나만 있어야 하는 것들 (Kotlin object).
 */

/**
 * 오프라인 이벤트 큐 — 1분 사용 배치를 먼저 파일에 넣고, 저장소로 보내는 데 성공하면 뺀다.
 * 네트워크가 끊겨도 사용 기록을 잃지 않고, 배치 ID(멱등 키)로 두 번 차감되지 않는다.
 */
object OfflineEventQueue {
    private val mutex = Mutex()
    private lateinit var file: File
    private val serializer = ListSerializer(FamilyCommands.UsageBatch.serializer())

    fun init(context: Context) {
        file = File(context.filesDir, "offline_usage.json")
    }

    private fun read(): List<FamilyCommands.UsageBatch> =
        runCatching { if (file.exists()) JsonCodec.json.decodeFromString(serializer, file.readText()) else emptyList() }
            .getOrDefault(emptyList())

    private fun write(list: List<FamilyCommands.UsageBatch>) = file.writeText(JsonCodec.json.encodeToString(serializer, list))

    suspend fun enqueue(batch: FamilyCommands.UsageBatch) = mutex.withLock {
        withContext(Dispatchers.IO) { write(read() + batch) }
    }

    suspend fun size(): Int = mutex.withLock { withContext(Dispatchers.IO) { read().size } }

    /** 보낼 수 있는 만큼 보낸다. 실패하면 남겨 두고 다음 주기에 다시 시도 */
    suspend fun flush(store: IFamilyStore): Int = mutex.withLock {
        val pending = withContext(Dispatchers.IO) { read() }
        var sent = 0
        for (b in pending) {
            val ok = runCatching { store.update { FamilyCommands.recordUsage(it, b) } }.isSuccess
            if (!ok) break
            sent++
        }
        if (sent > 0) withContext(Dispatchers.IO) { write(pending.drop(sent)) }
        sent
    }
}

/** 로컬 정책 캐시 — "그래도 쓸래요"를 누른 앱, 오늘 보낸 잔액 경고 단계 */
object LocalPolicyCache {
    private val confirmedUntil = ConcurrentHashMap<String, Long>()
    private const val CONFIRM_MS = 10 * 60_000L

    fun confirm(pkg: String, now: Long = System.currentTimeMillis()) {
        confirmedUntil[pkg] = now + CONFIRM_MS
    }

    fun isConfirmed(pkg: String, now: Long = System.currentTimeMillis()) = (confirmedUntil[pkg] ?: 0L) > now

    @Volatile var warnedDay: String = ""
    @Volatile var warnedLevel: Int = 100
}

/** 이 기기가 어느 가족의 누구인지 (SharedPreferences) */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("gelgo_session", Context.MODE_PRIVATE)

    var familyId: String?
        get() = prefs.getString("familyId", null)
        set(v) = prefs.edit().putString("familyId", v).apply()

    /** "PARENT" / "CHILD" */
    var role: String?
        get() = prefs.getString("role", null)
        set(v) = prefs.edit().putString("role", v).apply()

    /** 이 폰을 자녀 관리 기기로 감시할지 */
    var monitorEnabled: Boolean
        get() = prefs.getBoolean("monitor", false)
        set(v) = prefs.edit().putBoolean("monitor", v).apply()

    fun clear() = prefs.edit().clear().apply()
}

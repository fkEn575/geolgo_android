package com.geolgo.app.infra

import android.content.Context
import com.geolgo.app.domain.AgreementVersion
import com.geolgo.app.domain.FamilyCommands
import com.geolgo.app.domain.TimeKeys
import com.geolgo.app.service.BatchResult
import com.geolgo.app.service.UsageService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/*
 * [싱글톤 패턴] 기기 프로세스당 하나만 있어야 하는 것 — 이 두 개만 (기준서 §4-4).
 * 원장·도메인 서비스에는 싱글톤을 쓰지 않는다.
 */

/**
 * OfflineEventQueue — 1분 사용 배치를 먼저 파일에 넣고, UsageService.receiveBatch 에 성공하면 뺀다.
 * 네트워크가 끊겨도 사용 기록을 잃지 않고(5-6), 배치 키(멱등)로 두 번 차감되지 않는다(5-7).
 */
object OfflineEventQueue {
    private val mutex = Mutex()
    private lateinit var file: File
    private val serializer = ListSerializer(FamilyCommands.UsageBatch.serializer())

    fun instance(): OfflineEventQueue = this

    fun init(context: Context) {
        file = File(context.filesDir, "offline_usage.json")
    }

    private fun read(): List<FamilyCommands.UsageBatch> =
        runCatching { if (file.exists()) JsonCodec.json.decodeFromString(serializer, file.readText()) else emptyList() }
            .getOrDefault(emptyList())

    private fun write(list: List<FamilyCommands.UsageBatch>) = file.writeText(JsonCodec.json.encodeToString(serializer, list))

    /** enqueue(e, key) — 키는 배치 id. 같은 키는 한 번만 넣는다 */
    suspend fun enqueue(batch: FamilyCommands.UsageBatch) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val cur = read()
            if (cur.none { it.id == batch.id }) write(cur + batch)
        }
    }

    suspend fun size(): Int = mutex.withLock { withContext(Dispatchers.IO) { read().size } }

    /** flush() — 보낼 수 있는 만큼 보낸다. 실패하면 남겨 두고 다음 주기에 다시 시도 */
    suspend fun flush(usage: UsageService): BatchResult? = mutex.withLock {
        val pending = withContext(Dispatchers.IO) { read() }
        var sent = 0
        var last: BatchResult? = null
        for (b in pending) {
            val r = runCatching { usage.receiveBatch(listOf(b)) }.getOrNull() ?: break
            last = r
            sent++
        }
        if (sent > 0) withContext(Dispatchers.IO) { write(pending.drop(sent)) }
        last
    }
}

/**
 * LocalPolicyCache — 마지막으로 받은 약정과 잔액을 보관 → 오프라인에서도 잠정 차단 판단(기준서 §4-3).
 * "그래도 쓸래요"를 누른 앱, 오늘 보낸 잔액 경고도 여기에 둔다.
 */
object LocalPolicyCache {
    private const val VALID_MS = 24 * TimeKeys.HOUR_MS
    private val confirmedUntil = ConcurrentHashMap<String, Long>()
    private const val CONFIRM_MS = 10 * 60_000L

    @Volatile var agreement: AgreementVersion? = null
        private set
    @Volatile var balance: Int = 0
        private set
    @Volatile private var cachedAt = 0L

    fun instance(): LocalPolicyCache = this

    fun remember(a: AgreementVersion, bal: Int, now: Long = System.currentTimeMillis()) {
        agreement = a; balance = bal; cachedAt = now
    }

    /** isValid(): 24시간 안에 서버 상태로 검증된 캐시만 잠정 판단에 쓴다 */
    fun isValid(now: Long = System.currentTimeMillis()): Boolean = agreement != null && now - cachedAt < VALID_MS

    fun confirm(pkg: String, now: Long = System.currentTimeMillis()) {
        confirmedUntil[pkg] = now + CONFIRM_MS
    }

    fun isConfirmed(pkg: String, now: Long = System.currentTimeMillis()) = (confirmedUntil[pkg] ?: 0L) > now

    /** 잔액 경고는 3토큰 이하로 내려갈 때 한 번. 다시 3 초과가 되면 다시 켠다 */
    @Volatile var lowWarned: Boolean = false
}

/** 이 기기가 어느 가족의 누구인지 (SharedPreferences) */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("gelgo_session", Context.MODE_PRIVATE)

    /** 이 설치본의 기기 ID — 배치 키 `b-{deviceId}-{분}` 와 ManagedDevice.deviceId 에 쓴다 */
    val installId: String
        get() = prefs.getString("installId", null) ?: ("dev-" + UUID.randomUUID().toString().take(8)).also {
            prefs.edit().putString("installId", it).apply()
        }

    var familyId: String?
        get() = prefs.getString("familyId", null)
        set(v) = prefs.edit().putString("familyId", v).apply()

    /** "PARENT" / "CHILD" */
    var role: String?
        get() = prefs.getString("role", null)
        set(v) = prefs.edit().putString("role", v).apply()

    /** 이 폰이 [자녀로 시작하기]에서 초대 코드로 연결한 진짜 자녀 폰인지 (권한 온보딩은 이 폰에서만) */
    var joinedAsChild: Boolean
        get() = prefs.getBoolean("joinedAsChild", false)
        set(v) = prefs.edit().putBoolean("joinedAsChild", v).apply()

    /** 이 폰을 자녀 관리 기기로 감시할지 */
    var monitorEnabled: Boolean
        get() = prefs.getBoolean("monitor", false)
        set(v) = prefs.edit().putBoolean("monitor", v).apply()

    /** 가족 연결만 끊는다 (installId 는 유지) */
    fun clear() {
        val id = installId
        prefs.edit().clear().putString("installId", id).apply()
    }
}

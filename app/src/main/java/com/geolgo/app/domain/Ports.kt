package com.geolgo.app.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * 포트 인터페이스 — 도메인이 소유하고 기반 계층(infra)·기기 계층(device)이 구현한다 (의존 역전).
 * domain 패키지는 android.* · com.google.firebase.* · ui · service · infra · device 를 import 하지 않는다.
 */

/**
 * 가족 상태 저장소 = [브리지] 구현자(LedgerStoreImplementor).
 * 구현: LocalFamilyStore(스텁, 기기 안 JSON) · FirestoreFamilyStore(운영, Firestore 트랜잭션)
 */
interface IFamilyStore {
    /** [옵서버] 화면·감시 서비스가 구독한다. 커밋이 끝난 상태만 흘려보낸다 */
    val state: StateFlow<FamilyState?>
    val backendName: String

    /** 거래 시각에 쓰는 시계. 운영은 서버 시각(FR-BYP-03), 스텁은 기기 시각 */
    val clock: IClock

    /** 지정한 가족 문서를 구독 시작 (familyId 가 null 이면 해제) */
    fun attach(familyId: String?)

    /** 읽기 → 규칙 적용 → 쓰기를 원자적으로 실행. 규칙 위반은 DomainException */
    suspend fun update(command: (FamilyState) -> FamilyState): FamilyState

    /** LedgerStoreImplementor.appendTransaction(tx) — 같은 키면 생략 */
    suspend fun appendTransaction(tx: TokenTransaction): FamilyState = update { FamilyCommands.postOnce(it, tx) }

    /** 오래된 거래를 보관함에 원본 그대로 쓴다 (지우지 않음). 키가 같으면 덮어써도 같은 내용 */
    suspend fun archiveTransactions(key: String, txs: List<TokenTransaction>)

    suspend fun createFamily(parentName: String, childName: String, childLinked: Boolean): FamilyState

    /** 초대 코드로 가족 찾기 → familyId */
    suspend fun findFamilyByInvite(code: String): String?

    suspend fun putPhoto(submissionId: String, jpeg: ByteArray)
    suspend fun getPhoto(submissionId: String): ByteArray?

    /**
     * 자녀 폰 앱 아이콘 (패키지 이름 → 작은 WebP). 보호자 폰에 그 앱이 없을 때 대신 보여 준다.
     * 가족 문서와 따로 둔다 (가족 문서 1MiB 한도와 트랜잭션을 무겁게 하지 않게). 기본 구현은 저장하지 않는다.
     */
    val appIcons: StateFlow<Map<String, ByteArray>> get() = NO_APP_ICONS
    suspend fun putAppIcons(icons: Map<String, ByteArray>) {}
}

private val NO_APP_ICONS: StateFlow<Map<String, ByteArray>> = MutableStateFlow(emptyMap())

/** 제출본 v26 이름. 브리지의 구현자 쪽 */
typealias LedgerStoreImplementor = IFamilyStore

/** 시계 포트 */
fun interface IClock {
    fun now(): Long
}

/** Vision LLM 판독 — [어댑터] 인터페이스 (외부 API) */
interface IVisionJudge {
    suspend fun judge(image: ByteArray?, subject: String): AiResult
}

/** 앞에 나온 앱 1건 */
data class ForegroundEvent(val packageName: String, val at: Long)

/** 기기의 앱 사용 감지·차단 — [어댑터] 인터페이스 (Android UsageStatsManager) */
interface IUsageCollector {
    fun hasPermission(): Boolean
    /** getUsageEvents(from, to): 그 사이에 앞으로 나온 앱 */
    fun getUsageEvents(from: Long, to: Long): List<ForegroundEvent>
    /** 지금 화면에 떠 있는 앱 패키지. 화면 꺼짐·잠금이면 null (5-10: 사용 없음) */
    fun currentForegroundPackage(): String?
    fun installedApps(): List<DeviceApp>
    /** sendBlockCommand(deviceId) — OS 수준 정지는 불가(PoC B-3). 홈 복귀 + 차단 화면의 결과를 돌려준다 */
    fun sendBlockCommand(deviceId: String, packageName: String): OsResult
}

/** 결제 검증 — [어댑터] 인터페이스 (Google Play) */
interface IPaymentVerifier {
    suspend fun verify(plan: Plan): Boolean
}

/** 알림 — [어댑터] 인터페이스 (FCM 자리. 이번 구현은 Firestore 실시간 구독으로 대체) */
fun interface IPushSender {
    fun send(to: Role, message: String)
}

/**
 * [브리지] 원장(추상 쪽) ↔ 저장 구현(구현자 쪽, LedgerStoreImplementor).
 * 원장 규칙은 FamilyCommands·LedgerMath에 있고, 저장 기술은 IFamilyStore 구현이 맡는다.
 * 저장을 스텁 ↔ Firestore로 바꿔도 이 클래스와 규칙은 바뀌지 않는다.
 */
class TokenLedger(private val store: LedgerStoreImplementor) {
    val state: StateFlow<FamilyState?> get() = store.state
    val clock: IClock get() = store.clock

    fun balance(): Int = store.state.value?.let(LedgerMath::balance) ?: 0

    fun isKeyUsed(key: String): Boolean = store.state.value?.let { FamilyCommands.isKeyUsed(it, key) } ?: false

    /** postOnce(amount, key): 같은 키면 생략 */
    suspend fun postOnce(tx: TokenTransaction): FamilyState = store.appendTransaction(tx)

    /** 규칙 하나를 한 트랜잭션으로 실행. 시각은 저장소 시계(운영 = 서버 시각) */
    suspend fun execute(command: (FamilyState, Long) -> FamilyState): FamilyState {
        val now = store.clock.now()
        return store.update { s -> command(s, now) }
    }
}

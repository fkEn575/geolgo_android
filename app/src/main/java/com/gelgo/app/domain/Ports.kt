package com.gelgo.app.domain

import kotlinx.coroutines.flow.StateFlow

/*
 * 포트 인터페이스 — 도메인이 소유하고 기반 계층(infra)이 구현한다 (의존 역전).
 */

/** 가족 상태 저장소. 구현: LocalFamilyStore(기기 안 저장), FirestoreFamilyStore(Firebase) */
interface IFamilyStore {
    /** [옵서버] 화면·감시 서비스가 구독한다 */
    val state: StateFlow<FamilyState?>
    val backendName: String

    /** 지정한 가족 문서를 구독 시작 (familyId 가 null 이면 해제) */
    fun attach(familyId: String?)

    /** 읽기 → 규칙 적용 → 쓰기를 원자적으로 실행. 규칙 위반은 DomainException */
    suspend fun update(command: (FamilyState) -> FamilyState): FamilyState

    suspend fun createFamily(parentName: String, childName: String, childLinked: Boolean): FamilyState

    /** 초대 코드로 가족 찾기 → familyId */
    suspend fun findFamilyByInvite(code: String): String?

    suspend fun putPhoto(submissionId: String, jpeg: ByteArray)
    suspend fun getPhoto(submissionId: String): ByteArray?
}

/** Vision LLM 판독 (외부 API 자리) */
interface IVisionJudge {
    suspend fun judge(photoJpeg: ByteArray?, subject: String): AiResult
}

/** 기기의 앱 사용 감지 (Android UsageStats 자리) */
interface IUsageCollector {
    fun hasPermission(): Boolean
    /** 지금 화면에 떠 있는 앱 패키지. 화면 꺼짐·잠금이면 null */
    fun currentForegroundPackage(): String?
    fun installedApps(): List<DeviceApp>
}

/** 결제 검증 (Google Play 결제 자리) */
interface IPaymentVerifier {
    suspend fun verify(plan: Plan): Boolean
}

/**
 * [브리지] 원장(추상 쪽) ↔ 저장 구현(구현 쪽, IFamilyStore).
 * 원장 규칙은 FamilyCommands·LedgerMath에 있고, 저장 기술은 IFamilyStore 구현이 맡는다.
 * 저장을 로컬 ↔ Firestore로 바꿔도 이 클래스와 규칙은 바뀌지 않는다.
 */
class TokenLedger(private val store: IFamilyStore) {
    val state: StateFlow<FamilyState?> get() = store.state

    fun balance(): Int = store.state.value?.let(LedgerMath::balance) ?: 0

    suspend fun execute(command: (FamilyState, Long) -> FamilyState): FamilyState {
        return store.update { s -> command(s, System.currentTimeMillis()) }
    }
}

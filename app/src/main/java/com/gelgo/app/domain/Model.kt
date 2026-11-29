package com.gelgo.app.domain

import kotlinx.serialization.Serializable

/*
 * 도메인 모델 — 논리 ERD v6.0(27개 엔티티) 중 이번 구현 범위에 해당하는 엔티티.
 * 물리 저장은 "가족 문서 하나"(FamilyState)로 묶지만, 엔티티와 칸 이름은 ERD를 따른다.
 *   - 토큰 잔액 칸은 없다(3NF): 잔액 = 토큰 거래 금액의 합계 (TokenLedger.balance)
 *   - 약정 버전·보상은 불변: 바꾸면 새 버전 / 새 보상
 */

@Serializable
enum class Role { PARENT, CHILD }

/** 토큰 거래.txType (ERD v6.0) */
@Serializable
enum class TxType {
    DAILY_BASE,      // 하루 기본 지급 (D-164)
    USAGE_DEBIT,     // 앱 사용 차감 (1분 배치)
    STUDY_ADVANCE,   // AI 통과 50% 선지급 (D-158)
    STUDY_FINAL,     // 부모 승인 잔여 지급
    STUDY_AUTO,      // 24시간 미확인 잔여 자동 지급 (D-162)
    STUDY_RECLAIM,   // 부모 거절 시 선지급 회수
    REWARD_DEBIT,    // 보상 교환 신청 차감
    REWARD_REFUND,   // 보상 제공 불가 반환
    PARENT_GRANT,    // 부모 추가 지급(칭찬 토큰, UC-06)
    CARRY_OVER,      // 오래된 거래를 합친 이월 잔액
    DEMO_ADJUST,     // 시연용 조정
}

@Serializable
data class TokenTransaction(
    val id: String,
    val txType: TxType,
    val amount: Int,
    val description: String,
    val createdAt: Long,
    val actor: Role? = null,
    val refId: String? = null,
)

/** 앱 목록.category (ERD v6.0 AppCatalog) — 숏폼만 따로 관리(FR-TOK-03) */
@Serializable
enum class AppCategory(val label: String) {
    SHORT_FORM("SNS · 숏폼"),
    VIDEO("동영상"),
    GAME("게임"),
    MESSENGER("메신저"),
    COMIC("만화"),
    STUDY("학습"),
    OTHER("기타"),
}

/** 앱 배수 (AppRule). multiplier 0 = 무료(학습 앱) */
@Serializable
data class AppRule(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    val multiplier: Double,
    val colorArgb: Long,
)

/** 시간대 배수 (TimeSlotRule). startHour > endHour 이면 자정을 넘는 구간(밤) */
@Serializable
data class TimeSlotRule(
    val id: String,
    val label: String,
    val startHour: Int,
    val endHour: Int,
    val multiplier: Double,
) {
    fun contains(hour: Int): Boolean =
        if (startHour < endHour) hour in startHour until endHour
        else hour >= startHour || hour < endHour

    val rangeText: String get() = "%02d:00 – %02d:00".format(startHour, endHour)
}

/** 서명 기록 (ApprovalRecord) */
@Serializable
data class Signature(
    val role: Role,
    val signedAt: Long,
    val signatureHash: String,
    val imagePngBase64: String? = null,
)

/** 약정 버전 (AgreementVersion) — 불변. 바꾸면 version + 1 */
@Serializable
data class AgreementVersion(
    val version: Int,
    val dailyBaseTokens: Int,
    val studyRewardRate: Double,
    val appRules: List<AppRule>,
    val timeSlots: List<TimeSlotRule>,
    val createdAt: Long,
    val signatures: List<Signature> = emptyList(),
) {
    fun signedBy(role: Role): Signature? = signatures.firstOrNull { it.role == role }
    val fullySigned: Boolean get() = signedBy(Role.PARENT) != null && signedBy(Role.CHILD) != null
    fun ruleFor(pkg: String?): AppRule? = appRules.firstOrNull { it.packageName == pkg }
    fun slotAt(hour: Int): TimeSlotRule = timeSlots.firstOrNull { it.contains(hour) } ?: timeSlots.first()

    /** 서명·버전·시각을 뺀 "규칙 내용"만 비교 */
    fun sameRulesAs(o: AgreementVersion): Boolean =
        dailyBaseTokens == o.dailyBaseTokens && studyRewardRate == o.studyRewardRate &&
            appRules == o.appRules && timeSlots == o.timeSlots
}

@Serializable
enum class RequestStatus { PENDING, APPROVED, REJECTED, CANCELLED }

/** 합의 요청 (ApprovalRequest). 이번 구현은 requestType = RULE_CHANGE 만 사용 */
@Serializable
data class ApprovalRequest(
    val id: String,
    val requestType: String = "RULE_CHANGE",
    val proposedBy: Role,
    val proposal: AgreementVersion,
    val records: List<Signature>,
    val status: RequestStatus = RequestStatus.PENDING,
    val createdAt: Long,
) {
    fun signedBy(role: Role) = records.any { it.role == role }
}

/** 사용 기록 (UsageRecord) — 1분 배치 단위. id = 배치 ID(멱등 키) */
@Serializable
data class UsageRecord(
    val id: String,
    val packageName: String,
    val label: String,
    val startedAt: Long,
    val endedAt: Long,
    val seconds: Int,
    val tokens: Int,
    val dayKey: String,
    val txId: String? = null,
)

@Serializable
enum class SubmissionStatus { AI_CHECKING, ADVANCE_PAID, PARENT_REVIEW, APPROVED, AUTO_APPROVED, REJECTED }

@Serializable
enum class ReviewMode { AI, PARENT }

@Serializable
enum class AiResult { PASS, HOLD }

/** 인증 제출 (HomeworkSubmission) */
@Serializable
data class StudySubmission(
    val id: String,
    val subject: String,
    val studyMinutes: Int,
    val reward: Int,
    val hasPhoto: Boolean,
    val reviewMode: ReviewMode,
    val status: SubmissionStatus,
    val submittedAt: Long,
    val aiResult: AiResult? = null,
    val advancePaid: Int = 0,
    val totalPaid: Int = 0,
    val autoPayDueAt: Long? = null,
    val decidedAt: Long? = null,
) {
    val waitingForParent: Boolean
        get() = status == SubmissionStatus.ADVANCE_PAID || status == SubmissionStatus.PARENT_REVIEW
}

@Serializable
enum class RewardStatus { ACTIVE, CHILD_IDEA, RETIRED }

/** 보상 (RewardItem) — 가격을 바꾸면 새 보상 */
@Serializable
data class RewardItem(
    val id: String,
    val name: String,
    val cost: Int,
    val emoji: String,
    val status: RewardStatus,
    val createdBy: Role,
    val createdAt: Long,
)

@Serializable
enum class ExchangeStatus { REQUESTED, DELIVERED, REFUSED }

/** 보상 교환 (RewardExchange) — 자녀 ID·보상 이름을 두지 않음(3NF) */
@Serializable
data class RewardExchange(
    val id: String,
    val rewardId: String,
    val status: ExchangeStatus,
    val debitTxId: String,
    val requestedAt: Long,
    val refundTxId: String? = null,
    val closedAt: Long? = null,
)

@Serializable
enum class Plan(val label: String) {
    TRIAL("무료 체험 · AI 확인 주 3회"),
    PAID("유료 구독 · AI 확인 무제한"),
    NONE("구독 없음 · 부모님 직접 확인"),
}

/** 구독 (Subscription) — D-158 LLM 이용 자격 */
@Serializable
data class Subscription(
    val plan: Plan = Plan.TRIAL,
    val trialUntil: Long = 0,
    val llmWeekKey: String = "",
    val weeklyLLMCount: Int = 0,
) {
    fun usedThisWeek(now: Long): Int = if (llmWeekKey == TimeKeys.weekKey(now)) weeklyLLMCount else 0

    /** 남은 AI 확인 횟수. 무제한이면 Int.MAX_VALUE */
    fun llmLeft(now: Long): Int = when {
        plan == Plan.PAID -> Int.MAX_VALUE
        plan == Plan.TRIAL && now <= trialUntil -> (TRIAL_WEEKLY_LIMIT - usedThisWeek(now)).coerceAtLeast(0)
        else -> 0
    }

    fun canUseLLM(now: Long) = llmLeft(now) > 0

    companion object { const val TRIAL_WEEKLY_LIMIT = 3 }
}

/** 자녀 기기에 설치된 앱 (관리 기기에서 올림) */
@Serializable
data class DeviceApp(val packageName: String, val label: String)

/** 시연용 설정 — 가족 전체가 같이 본다 */
@Serializable
data class DemoSettings(val hourOverride: Int? = null)

/** 가족 하나의 전체 상태 = 저장 단위(Firestore families/{familyId}) */
@Serializable
data class FamilyState(
    val familyId: String,
    val revision: Long = 0,
    val parentName: String,
    val childName: String,
    val inviteCode: String,
    val childLinked: Boolean,
    val createdAt: Long,
    val agreement: AgreementVersion,
    val agreementHistory: List<AgreementVersion> = emptyList(),
    val pendingRequest: ApprovalRequest? = null,
    val subscription: Subscription = Subscription(),
    val transactions: List<TokenTransaction> = emptyList(),
    val usage: List<UsageRecord> = emptyList(),
    val submissions: List<StudySubmission> = emptyList(),
    val rewards: List<RewardItem> = emptyList(),
    val exchanges: List<RewardExchange> = emptyList(),
    val deviceApps: List<DeviceApp> = emptyList(),
    val demo: DemoSettings = DemoSettings(),
) {
    fun reward(id: String) = rewards.firstOrNull { it.id == id }
    fun nameOf(role: Role) = if (role == Role.PARENT) parentName else childName
}

/** 업무 규칙 위반 — 화면에 그대로 보여 줄 문장 */
class DomainException(message: String) : Exception(message)

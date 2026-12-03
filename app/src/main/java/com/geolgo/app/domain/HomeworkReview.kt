package com.geolgo.app.domain

/*
 * [전략 패턴] 숙제(공부) 인증 검토 방식 — 제출본 v26 클래스 ③.
 * 구독·한도·장애(D-158)에 따라 실행 중에 AI 검토 / 부모 직접 검토 전략을 고른다.
 * AI는 "통과" 또는 "보류"만 낸다 — 거절은 항상 부모가 한다.
 */
interface ReviewStrategy {
    val mode: ReviewMode

    /** 제출을 상태에 반영한다 (AI면 이용 횟수 +1 · AI 판독 중 / 부모면 A = 0 부모 확인 대기) */
    fun startReview(s: FamilyState, sub: HomeworkSubmission, now: Long): FamilyState

    /** AI를 쓸 수 없을 때 넘어갈 전략 */
    fun fallback(): ReviewStrategy = ParentOnlyReview
}

object AIAssistedReview : ReviewStrategy {
    override val mode = ReviewMode.AI

    override fun startReview(s: FamilyState, sub: HomeworkSubmission, now: Long): FamilyState {
        val used = s.subscription.usedThisWeek(now)
        val subscription = s.subscription.copy(llmWeekKey = TimeKeys.weekKey(now), weeklyLLMCount = used + 1)
        val added = sub.copy(reviewMode = ReviewMode.AI, status = SubmissionStatus.AI_CHECKING, autoPayDueAt = null)
        return s.copy(subscription = subscription, submissions = s.submissions + added)
    }
}

object ParentOnlyReview : ReviewStrategy {
    override val mode = ReviewMode.PARENT

    override fun startReview(s: FamilyState, sub: HomeworkSubmission, now: Long): FamilyState {
        val added = sub.copy(reviewMode = ReviewMode.PARENT).markParentReview(now, null)
        return s.copy(submissions = s.submissions + added)
    }
}

/** 전략 문맥 (HomeworkReviewContext { strategy }) */
object HomeworkReviewContext {
    /** [LLM 자격 있음] = Subscription.canUseLLM(now) → AI, 아니면 부모 직접 확인 */
    fun strategyFor(subscription: Subscription, now: Long): ReviewStrategy =
        if (subscription.canUseLLM(now)) AIAssistedReview else AIAssistedReview.fallback()

    /** requestReview(submissionId) */
    fun requestReview(s: FamilyState, sub: HomeworkSubmission, now: Long): FamilyState =
        strategyFor(s.subscription, now).startReview(s, sub, now)

    /** onResult(result) — 워커가 판독을 끝내면 호출 */
    fun onResult(s: FamilyState, submissionId: String, result: AiResult, now: Long): FamilyState =
        FamilyCommands.applyAiResult(s, submissionId, result, now)
}

package com.gelgo.app.domain

/*
 * [전략 패턴] 숙제(공부) 인증 검토 방식.
 * 구독 상태(D-158)에 따라 실행 중에 AI 검토 / 부모 직접 검토 전략을 고른다.
 * AI는 "통과" 또는 "보류"만 낸다 — 거절 확정은 항상 부모가 한다.
 */
interface HomeworkReviewStrategy {
    val mode: ReviewMode

    /** 제출을 원장 상태에 반영한다 (AI면 이용 횟수 차감 + "AI 확인 중") */
    fun onSubmit(s: FamilyState, sub: StudySubmission, now: Long): FamilyState
}

object AiReviewStrategy : HomeworkReviewStrategy {
    override val mode = ReviewMode.AI

    override fun onSubmit(s: FamilyState, sub: StudySubmission, now: Long): FamilyState {
        val week = TimeKeys.weekKey(now)
        val used = s.subscription.usedThisWeek(now)
        val subscription = s.subscription.copy(llmWeekKey = week, weeklyLLMCount = used + 1)
        val added = sub.copy(reviewMode = ReviewMode.AI, status = SubmissionStatus.AI_CHECKING)
        return s.copy(subscription = subscription, submissions = s.submissions + added)
    }
}

object ParentReviewStrategy : HomeworkReviewStrategy {
    override val mode = ReviewMode.PARENT

    override fun onSubmit(s: FamilyState, sub: StudySubmission, now: Long): FamilyState {
        val added = sub.copy(reviewMode = ReviewMode.PARENT, status = SubmissionStatus.PARENT_REVIEW)
        return s.copy(submissions = s.submissions + added)
    }
}

/** 전략을 고르는 문맥(Context) */
object HomeworkReviewContext {
    fun select(subscription: Subscription, now: Long): HomeworkReviewStrategy =
        if (subscription.canUseLLM(now)) AiReviewStrategy else ParentReviewStrategy
}

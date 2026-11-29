package com.gelgo.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 도메인 규칙 단위 시험 — PoC 2단계 불변식(중복 차감 0건, 음수 잔액 0건)과
 * 최신 결정(D-158 50% 선지급·체험 주 3회, D-162 24시간 자동 지급, D-163 보상 등록, D-164 기본 토큰)을 확인한다.
 * Android 없이 JVM에서 돈다: ./gradlew test
 */
class FamilyCommandsTest {
    private val t0 = 1_795_000_000_000L // 고정 시각
    private val yt = "com.google.android.youtube"

    private fun fresh(plan: Plan = Plan.TRIAL): FamilyState =
        Defaults.newFamily("fam_test", "엄마", "하윤", "123456", true, t0).let {
            FamilyCommands.setPlan(it, plan, t0)
        }

    private fun withBalance(s: FamilyState, n: Int) = FamilyCommands.demoSetBalance(s, n, t0)
    private fun bal(s: FamilyState) = LedgerMath.balance(s)

    private fun expectDomainError(block: () -> Unit) {
        try { block(); fail("DomainException 이 나야 함") } catch (_: DomainException) { }
    }

    @Test fun 하루_기본_토큰은_하루에_한_번만() {
        var s = FamilyCommands.grantDailyBase(fresh(), t0)
        assertEquals(60, bal(s))
        val again = FamilyCommands.grantDailyBase(s, t0 + 1000)
        assertSame(s, again) // 바뀐 것 없음
        s = FamilyCommands.grantDailyBase(s, t0 + TimeKeys.DAY_MS)
        assertEquals(120, bal(s))
    }

    @Test fun 사용_차감은_멱등이고_잔액을_넘지_않는다() {
        var s = withBalance(fresh(), 5)
        val b = FamilyCommands.UsageBatch("ub_1", yt, "유튜브", t0, t0 + 60_000, 60, 2)
        s = FamilyCommands.recordUsage(s, b)
        assertEquals(3, bal(s))
        assertSame(s, FamilyCommands.recordUsage(s, b)) // 같은 배치 두 번 → 한 번만
        s = FamilyCommands.recordUsage(s, b.copy(id = "ub_2", tokensRequested = 10))
        assertEquals(0, bal(s)) // 음수 잔액 없음
        assertEquals(3, s.usage.last().tokens)
    }

    @Test fun 시간대_배수_밤은_두_배() {
        val a = fresh().agreement
        assertEquals(2.0, LedgerMath.costPerMinute(a, yt, 10), 0.0)
        assertEquals(4.0, LedgerMath.costPerMinute(a, yt, 23), 0.0)
        assertEquals(0.0, LedgerMath.costPerMinute(a, "com.unknown.app", 23), 0.0) // 약속에 없는 앱은 관리 안 함
    }

    @Test fun AI_통과면_50퍼센트_선지급_후_승인시_나머지() {
        var s = FamilyCommands.submitStudy(fresh(), "hw1", "수학", 41, true, t0)
        assertEquals(SubmissionStatus.AI_CHECKING, s.submissions[0].status)
        s = FamilyCommands.applyAiResult(s, "hw1", AiResult.PASS, t0 + 3000)
        assertEquals(20, bal(s)) // 41토큰의 절반(내림)
        assertEquals(SubmissionStatus.ADVANCE_PAID, s.submissions[0].status)
        s = FamilyCommands.approveStudy(s, "hw1", t0 + 5000)
        assertEquals(41, bal(s))
        expectDomainError { FamilyCommands.approveStudy(s, "hw1", t0 + 6000) } // 두 번 승인 불가
    }

    @Test fun AI는_거절하지_않고_보류만_한다() {
        var s = FamilyCommands.submitStudy(fresh(), "hw1", "영어", 30, false, t0)
        s = FamilyCommands.applyAiResult(s, "hw1", AiResult.HOLD, t0 + 3000)
        assertEquals(SubmissionStatus.PARENT_REVIEW, s.submissions[0].status)
        assertEquals(0, bal(s))
    }

    @Test fun 거절하면_선지급을_회수하되_잔액만큼만() {
        var s = FamilyCommands.submitStudy(fresh(), "hw1", "수학", 40, true, t0)
        s = FamilyCommands.applyAiResult(s, "hw1", AiResult.PASS, t0)
        assertEquals(20, bal(s))
        s = FamilyCommands.recordUsage(s, FamilyCommands.UsageBatch("u", yt, "유튜브", t0, t0, 60, 15))
        assertEquals(5, bal(s))
        s = FamilyCommands.rejectStudy(s, "hw1", t0)
        assertEquals(0, bal(s)) // 20을 회수해야 하지만 5만 회수
        assertEquals(SubmissionStatus.REJECTED, s.submissions[0].status)
    }

    @Test fun D162_24시간_미확인이면_자동_지급() {
        var s = FamilyCommands.submitStudy(fresh(), "hw1", "과학", 30, true, t0)
        s = FamilyCommands.applyAiResult(s, "hw1", AiResult.PASS, t0)
        assertSame(s, FamilyCommands.autoApproveOnTimeout(s, t0 + TimeKeys.DAY_MS - 1))
        s = FamilyCommands.autoApproveOnTimeout(s, t0 + TimeKeys.DAY_MS)
        assertEquals(30, bal(s))
        assertEquals(SubmissionStatus.AUTO_APPROVED, s.submissions[0].status)
        assertSame(s, FamilyCommands.autoApproveOnTimeout(s, t0 + 2 * TimeKeys.DAY_MS)) // 중복 지급 없음
    }

    @Test fun D158_체험은_주_3회_그다음은_부모_확인() {
        var s = fresh(Plan.TRIAL)
        repeat(3) { i -> s = FamilyCommands.submitStudy(s, "hw$i", "수학", 10, true, t0 + i) }
        assertTrue(s.submissions.all { it.reviewMode == ReviewMode.AI })
        s = FamilyCommands.submitStudy(s, "hw4", "수학", 10, true, t0 + 10)
        assertEquals(ReviewMode.PARENT, s.submissions.last().reviewMode)
        assertEquals(SubmissionStatus.PARENT_REVIEW, s.submissions.last().status)
        // 다음 주에는 다시 3회
        s = FamilyCommands.submitStudy(s, "hw5", "수학", 10, true, t0 + 7 * TimeKeys.DAY_MS)
        assertEquals(ReviewMode.AI, s.submissions.last().reviewMode)
    }

    @Test fun D158_구독_없으면_부모_확인_유료는_무제한() {
        var s = FamilyCommands.submitStudy(fresh(Plan.NONE), "a", "수학", 10, true, t0)
        assertEquals(ReviewMode.PARENT, s.submissions[0].reviewMode)
        s = fresh(Plan.PAID)
        repeat(10) { i -> s = FamilyCommands.submitStudy(s, "p$i", "수학", 10, true, t0 + i) }
        assertTrue(s.submissions.all { it.reviewMode == ReviewMode.AI })
    }

    @Test fun 보상_교환_차감과_제공불가_반환() {
        var s = withBalance(fresh(), 100)
        val cheap = s.rewards.minBy { it.cost } // 150토큰
        expectDomainError { FamilyCommands.requestExchange(s, cheap.id, t0) }
        s = FamilyCommands.demoAdjust(s, 100, t0)
        s = FamilyCommands.requestExchange(s, cheap.id, t0)
        assertEquals(50, bal(s))
        val ex = s.exchanges.single()
        s = FamilyCommands.refuseExchange(s, ex.id, t0)
        assertEquals(200, bal(s))
        assertNotNull(s.exchanges.single().refundTxId)
        assertSame(s, FamilyCommands.refuseExchange(s, ex.id, t0)) // 두 번 반환 없음
    }

    @Test fun D163_부모_등록은_바로_마켓_자녀는_아이디어() {
        var s = FamilyCommands.addReward(fresh(), Role.PARENT, "자전거", 100, "🚲", t0)
        assertEquals(RewardStatus.ACTIVE, s.rewards.last().status)
        s = FamilyCommands.addReward(s, Role.CHILD, "레고", 500, "🧱", t0)
        val idea = s.rewards.last()
        assertEquals(RewardStatus.CHILD_IDEA, idea.status)
        expectDomainError { FamilyCommands.requestExchange(withBalance(s, 999), idea.id, t0) }
        s = FamilyCommands.acceptIdea(s, idea.id)
        assertEquals(RewardStatus.ACTIVE, s.reward(idea.id)!!.status)
    }

    @Test fun 약속은_양쪽_서명해야_새_버전() {
        var s = fresh()
        val draft = s.agreement.copy(dailyBaseTokens = 90)
        expectDomainError { FamilyCommands.proposeAgreement(s, Role.CHILD, s.agreement, null, t0) } // 바뀐 것 없음
        s = FamilyCommands.proposeAgreement(s, Role.CHILD, draft, null, t0)
        assertEquals(1, s.agreement.version)
        assertNotNull(s.pendingRequest)
        expectDomainError { FamilyCommands.proposeAgreement(s, Role.PARENT, draft, null, t0) } // 대기 중 제안 있음
        s = FamilyCommands.signProposal(s, Role.PARENT, null, t0 + 1)
        assertNull(s.pendingRequest)
        assertEquals(2, s.agreement.version)
        assertEquals(90, s.agreement.dailyBaseTokens)
        assertTrue(s.agreement.fullySigned)
        assertEquals(1, s.agreementHistory.single().version) // 이전 버전 보존(불변)
        assertEquals(64, s.agreement.signatures[0].signatureHash.length)
    }

    @Test fun 정리해도_잔액은_그대로() {
        var s = fresh()
        repeat(5) { i -> s = FamilyCommands.grantBonus(s, 10, t0 + i) }
        val later = t0 + 40 * TimeKeys.DAY_MS
        s = FamilyCommands.grantBonus(s, 7, later)
        val c = FamilyCommands.compact(s, later)
        assertEquals(bal(s), bal(c))
        assertEquals(TxType.CARRY_OVER, c.transactions.first().txType)
        assertEquals(2, c.transactions.size)
    }
}

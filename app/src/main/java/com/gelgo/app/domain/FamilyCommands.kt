package com.gelgo.app.domain

import kotlinx.serialization.Serializable

/*
 * 업무 규칙(도메인). 모든 함수는 "지금 상태 → 다음 상태"를 돌려주는 순수 함수다.
 *  - 저장 구현(기기 안 저장 / Firestore)은 이 함수를 하나의 트랜잭션 안에서 실행한다.
 *    → 원장이 바뀌는 일(차감·지급·회수·보상)은 상태 변경과 같은 트랜잭션(아키텍처 결정 §2)
 *  - 바뀐 것이 없으면 같은 객체를 그대로 돌려준다(저장 생략).
 *  - 규칙 위반은 DomainException.
 */
object FamilyCommands {

    private const val KEEP_DAYS = 30
    private const val KEEP_HISTORY = 5

    private fun FamilyState.withTx(tx: TokenTransaction) = copy(transactions = transactions + tx)

    private fun tx(type: TxType, amount: Int, desc: String, now: Long, actor: Role?, ref: String? = null,
                   id: String = newId("tx_")) = TokenTransaction(id, type, amount, desc, now, actor, ref)

    // ───────────────────────── 하루 기본 토큰 (D-164) ─────────────────────────

    /** 오늘 기본 토큰이 아직 없으면 지급. 거래 ID를 날짜로 정해 두 기기가 동시에 해도 한 번만 들어간다 */
    fun grantDailyBase(s: FamilyState, now: Long): FamilyState {
        val base = s.agreement.dailyBaseTokens
        if (base <= 0) return s
        val id = "daily_" + TimeKeys.dayKey(now)
        if (s.transactions.any { it.id == id }) return s
        return s.withTx(tx(TxType.DAILY_BASE, base, "오늘의 기본 토큰 (약속 v${s.agreement.version})", now, null, id = id))
    }

    // ───────────────────────── 앱 사용 차감 (UC-07, D-159) ─────────────────────────

    @Serializable
    data class UsageBatch(
        val id: String,
        val packageName: String,
        val label: String,
        val startedAt: Long,
        val endedAt: Long,
        val seconds: Int,
        val tokensRequested: Int,
    )

    /**
     * 1분 배치 기록. 같은 배치 ID가 다시 오면 무시(멱등).
     * 차감은 잔액을 넘지 않는다 → 일반 사용 차감으로 음수 잔액이 생기지 않음.
     */
    fun recordUsage(s: FamilyState, b: UsageBatch): FamilyState {
        if (s.usage.any { it.id == b.id }) return s
        val tokens = b.tokensRequested.coerceIn(0, LedgerMath.balance(s).coerceAtLeast(0))
        val txId = if (tokens > 0) "use_" + b.id else null
        val rec = UsageRecord(b.id, b.packageName, b.label, b.startedAt, b.endedAt, b.seconds, tokens,
            TimeKeys.dayKey(b.startedAt), txId)
        var next = s.copy(usage = s.usage + rec)
        if (txId != null) {
            next = next.withTx(tx(TxType.USAGE_DEBIT, -tokens, "앱 사용 차감 · ${b.label} ${(b.seconds + 30) / 60}분",
                b.endedAt, Role.CHILD, b.id, id = txId))
        }
        return next
    }

    // ───────────────────────── 부모 추가 지급 (UC-06) ─────────────────────────

    fun grantBonus(s: FamilyState, amount: Int, now: Long): FamilyState {
        if (amount !in 1..1000) throw DomainException("1~1000토큰 사이로 줄 수 있어요")
        return s.withTx(tx(TxType.PARENT_GRANT, amount, "${s.parentName}의 칭찬 토큰", now, Role.PARENT))
    }

    // ───────────────────────── 숙제 인증 (UC-05) ─────────────────────────

    fun submitStudy(s: FamilyState, id: String, subject: String, minutes: Int, hasPhoto: Boolean, now: Long): FamilyState {
        if (s.submissions.any { it.id == id }) return s
        if (minutes < 1) throw DomainException("1분 이상 공부해야 인증할 수 있어요")
        val reward = LedgerMath.studyReward(minutes, s.agreement.studyRewardRate)
        val strategy = HomeworkReviewContext.select(s.subscription, now)
        val sub = StudySubmission(
            id = id, subject = subject, studyMinutes = minutes, reward = reward, hasPhoto = hasPhoto,
            reviewMode = strategy.mode, status = SubmissionStatus.PARENT_REVIEW, submittedAt = now,
        )
        return strategy.onSubmit(s, sub, now)
    }

    /** AI 판독 결과 반영. 통과 → 50% 선지급 + 24시간 자동 지급 예약 / 보류 → 부모 직접 확인 */
    fun applyAiResult(s: FamilyState, subId: String, result: AiResult, now: Long): FamilyState {
        val sub = s.submissions.firstOrNull { it.id == subId } ?: return s
        if (sub.status != SubmissionStatus.AI_CHECKING) return s
        return when (result) {
            AiResult.PASS -> {
                val advance = sub.reward / 2
                val updated = sub.copy(
                    aiResult = AiResult.PASS, status = SubmissionStatus.ADVANCE_PAID,
                    advancePaid = advance, totalPaid = advance, autoPayDueAt = now + TimeKeys.DAY_MS,
                )
                s.replace(updated).let {
                    if (advance > 0) it.withTx(tx(TxType.STUDY_ADVANCE, advance,
                        "AI 확인 통과 · ${sub.subject} ${sub.studyMinutes}분 (50% 먼저)", now, null, sub.id))
                    else it
                }
            }
            AiResult.HOLD -> s.replace(sub.copy(aiResult = AiResult.HOLD, status = SubmissionStatus.PARENT_REVIEW))
        }
    }

    fun approveStudy(s: FamilyState, subId: String, now: Long): FamilyState {
        val sub = s.submissions.firstOrNull { it.id == subId } ?: throw DomainException("인증을 찾을 수 없어요")
        if (!sub.waitingForParent) throw DomainException("이미 처리된 인증이에요")
        val rest = sub.reward - sub.advancePaid
        val next = s.replace(sub.copy(status = SubmissionStatus.APPROVED, totalPaid = sub.reward, decidedAt = now))
        return if (rest > 0) next.withTx(tx(TxType.STUDY_FINAL, rest,
            "공부 인증 승인 · ${sub.subject} ${sub.studyMinutes}분", now, Role.PARENT, sub.id)) else next
    }

    /** 거절: 먼저 준 토큰을 회수하되, 잔액을 넘겨 회수하지 않는다 */
    fun rejectStudy(s: FamilyState, subId: String, now: Long): FamilyState {
        val sub = s.submissions.firstOrNull { it.id == subId } ?: throw DomainException("인증을 찾을 수 없어요")
        if (!sub.waitingForParent) throw DomainException("이미 처리된 인증이에요")
        val back = sub.advancePaid.coerceAtMost(LedgerMath.balance(s).coerceAtLeast(0))
        val next = s.replace(sub.copy(status = SubmissionStatus.REJECTED, totalPaid = sub.advancePaid - back, decidedAt = now))
        return if (back > 0) next.withTx(tx(TxType.STUDY_RECLAIM, -back,
            "공부 인증 거절 · 먼저 준 토큰 회수", now, Role.PARENT, sub.id)) else next
    }

    /** D-162: AI 통과 건을 부모가 24시간 안에 확인하지 않으면 잔여 50% 자동 지급 */
    fun autoApproveOnTimeout(s: FamilyState, now: Long): FamilyState {
        var next = s
        s.submissions.filter { it.status == SubmissionStatus.ADVANCE_PAID && (it.autoPayDueAt ?: Long.MAX_VALUE) <= now }
            .forEach { sub ->
                val rest = sub.reward - sub.advancePaid
                next = next.replace(sub.copy(status = SubmissionStatus.AUTO_APPROVED, totalPaid = sub.reward, decidedAt = now))
                if (rest > 0) next = next.withTx(tx(TxType.STUDY_AUTO, rest,
                    "24시간 지나 자동 지급 · ${sub.subject} ${sub.studyMinutes}분", now, null, sub.id))
            }
        return next
    }

    private fun FamilyState.replace(sub: StudySubmission) =
        copy(submissions = submissions.map { if (it.id == sub.id) sub else it })

    // ───────────────────────── 보상 (UC-09, D-163) ─────────────────────────

    /** 부모가 등록하면 바로 마켓에 오른다. 자녀가 보내면 "보상 아이디어"로 부모에게 간다 */
    fun addReward(s: FamilyState, by: Role, name: String, cost: Int, emoji: String, now: Long): FamilyState {
        val n = name.trim()
        if (n.isEmpty()) throw DomainException("보상 이름을 적어 주세요")
        if (cost !in 1..100_000) throw DomainException("필요한 토큰 수를 확인해 주세요")
        val status = if (by == Role.PARENT) RewardStatus.ACTIVE else RewardStatus.CHILD_IDEA
        return s.copy(rewards = s.rewards + RewardItem(newId("rw_"), n, cost, emoji, status, by, now))
    }

    fun acceptIdea(s: FamilyState, rewardId: String): FamilyState =
        s.copy(rewards = s.rewards.map { if (it.id == rewardId && it.status == RewardStatus.CHILD_IDEA) it.copy(status = RewardStatus.ACTIVE) else it })

    /** 아이디어 돌려보내기 / 마켓에서 내리기 — 교환 기록이 가리킬 수 있으니 지우지 않고 RETIRED */
    fun retireReward(s: FamilyState, rewardId: String): FamilyState =
        s.copy(rewards = s.rewards.map { if (it.id == rewardId) it.copy(status = RewardStatus.RETIRED) else it })

    fun requestExchange(s: FamilyState, rewardId: String, now: Long): FamilyState {
        val rw = s.reward(rewardId) ?: throw DomainException("보상을 찾을 수 없어요")
        if (rw.status != RewardStatus.ACTIVE) throw DomainException("지금은 교환할 수 없는 보상이에요")
        val bal = LedgerMath.balance(s)
        if (bal < rw.cost) throw DomainException("토큰이 ${rw.cost - bal}개 더 필요해요")
        val exId = newId("ex_")
        val debit = tx(TxType.REWARD_DEBIT, -rw.cost, "보상 교환 신청 · ${rw.name}", now, Role.CHILD, exId)
        return s.withTx(debit).copy(exchanges = s.exchanges + RewardExchange(exId, rw.id, ExchangeStatus.REQUESTED, debit.id, now))
    }

    fun deliverExchange(s: FamilyState, exId: String, now: Long): FamilyState {
        val ex = s.exchanges.firstOrNull { it.id == exId } ?: throw DomainException("교환 신청을 찾을 수 없어요")
        if (ex.status != ExchangeStatus.REQUESTED) return s
        return s.copy(exchanges = s.exchanges.map { if (it.id == exId) it.copy(status = ExchangeStatus.DELIVERED, closedAt = now) else it })
    }

    fun refuseExchange(s: FamilyState, exId: String, now: Long): FamilyState {
        val ex = s.exchanges.firstOrNull { it.id == exId } ?: throw DomainException("교환 신청을 찾을 수 없어요")
        if (ex.status != ExchangeStatus.REQUESTED) return s
        val rw = s.reward(ex.rewardId)
        val amount = -(s.transactions.firstOrNull { it.id == ex.debitTxId }?.amount ?: -(rw?.cost ?: 0))
        val refund = tx(TxType.REWARD_REFUND, amount, "보상 제공 불가 · ${rw?.name ?: "보상"} 반환", now, Role.PARENT, exId)
        return s.withTx(refund).copy(exchanges = s.exchanges.map {
            if (it.id == exId) it.copy(status = ExchangeStatus.REFUSED, refundTxId = refund.id, closedAt = now) else it
        })
    }

    // ───────────────────────── 약속(사용 규칙) 합의 (UC-03) ─────────────────────────

    /** 처음 약속(v1)처럼 아직 서명이 없는 현재 약정에 서명 */
    fun signCurrentAgreement(s: FamilyState, role: Role, imagePng: String?, now: Long): FamilyState {
        if (s.agreement.signedBy(role) != null) return s
        val sig = Signatures.create(role, s.agreement, imagePng, now)
        return s.copy(agreement = s.agreement.copy(signatures = s.agreement.signatures + sig))
    }

    fun proposeAgreement(s: FamilyState, by: Role, draft: AgreementVersion, imagePng: String?, now: Long): FamilyState {
        if (s.pendingRequest != null) throw DomainException("이미 서명을 기다리는 제안이 있어요")
        if (draft.sameRulesAs(s.agreement)) throw DomainException("바뀐 내용이 없어요")
        validate(draft)
        val proposal = draft.copy(version = s.agreement.version + 1, createdAt = now, signatures = emptyList())
        val req = ApprovalRequest(newId("ar_"), proposedBy = by, proposal = proposal,
            records = listOf(Signatures.create(by, proposal, imagePng, now)), createdAt = now)
        return s.copy(pendingRequest = req)
    }

    /** 상대방 서명. 두 사람이 모두 서명하면 새 약정 버전이 바로 적용된다 */
    fun signProposal(s: FamilyState, role: Role, imagePng: String?, now: Long): FamilyState {
        val req = s.pendingRequest ?: throw DomainException("서명할 제안이 없어요")
        if (req.signedBy(role)) return s
        val records = req.records + Signatures.create(role, req.proposal, imagePng, now)
        val bothSigned = records.any { it.role == Role.PARENT } && records.any { it.role == Role.CHILD }
        if (!bothSigned) return s.copy(pendingRequest = req.copy(records = records))
        val newVersion = req.proposal.copy(signatures = records, createdAt = now)
        return s.copy(
            agreement = newVersion,
            agreementHistory = (s.agreementHistory + s.agreement).takeLast(KEEP_HISTORY),
            pendingRequest = null,
        )
    }

    fun withdrawProposal(s: FamilyState): FamilyState = s.copy(pendingRequest = null)

    private fun validate(a: AgreementVersion) {
        if (a.dailyBaseTokens !in 0..1000) throw DomainException("하루 기본 토큰은 0~1000 사이예요")
        if (a.studyRewardRate <= 0) throw DomainException("공부 환산율은 0보다 커야 해요")
        if (a.appRules.any { it.multiplier < 0 }) throw DomainException("앱 배수는 0 이상이어야 해요")
        if (a.timeSlots.any { it.multiplier <= 0 }) throw DomainException("시간대 배수는 0보다 커야 해요")
    }

    // ───────────────────────── 관리 기기 (UC-04) ─────────────────────────

    fun updateDeviceApps(s: FamilyState, apps: List<DeviceApp>): FamilyState {
        val sorted = apps.distinctBy { it.packageName }.sortedBy { it.label }
        return if (sorted == s.deviceApps) s else s.copy(deviceApps = sorted)
    }

    fun linkChild(s: FamilyState, childName: String?): FamilyState =
        s.copy(childLinked = true, childName = childName?.takeIf { it.isNotBlank() } ?: s.childName)

    // ───────────────────────── 구독 (UC-10, 결제는 가짜) ─────────────────────────

    fun setPlan(s: FamilyState, plan: Plan, now: Long): FamilyState = s.copy(
        subscription = s.subscription.copy(
            plan = plan,
            trialUntil = if (plan == Plan.TRIAL && s.subscription.trialUntil < now) now + 30 * TimeKeys.DAY_MS else s.subscription.trialUntil,
        )
    )

    // ───────────────────────── 정리 작업 ─────────────────────────

    /** 30일 지난 거래는 "이월 잔액" 하나로 합치고, 사용 기록은 지운다 — 잔액(합계)은 그대로 */
    fun compact(s: FamilyState, now: Long): FamilyState {
        val cut = now - KEEP_DAYS * TimeKeys.DAY_MS
        val old = s.transactions.filter { it.createdAt < cut }
        val oldUsage = s.usage.any { it.startedAt < cut }
        if (old.size < 2 && !oldUsage) return s
        var txs = s.transactions
        if (old.size >= 2) {
            val carry = TokenTransaction(newId("tx_"), TxType.CARRY_OVER, old.sumOf { it.amount },
                "이월 잔액 (${KEEP_DAYS}일 이전 거래 ${old.size}건)", cut - 1)
            txs = listOf(carry) + s.transactions.filter { it.createdAt >= cut }
        }
        return s.copy(transactions = txs, usage = s.usage.filter { it.startedAt >= cut })
    }

    /** 비동기 워커가 주기적으로 실행하는 묶음 */
    fun housekeeping(s: FamilyState, now: Long): FamilyState =
        compact(autoApproveOnTimeout(grantDailyBase(s, now), now), now)

    // ───────────────────────── 시연용 ─────────────────────────

    fun demoAdjust(s: FamilyState, delta: Int, now: Long): FamilyState {
        if (delta == 0) return s
        return s.withTx(tx(TxType.DEMO_ADJUST, delta, if (delta > 0) "시연: 토큰 추가" else "시연: 토큰 빼기", now, null))
    }

    fun demoSetBalance(s: FamilyState, target: Int, now: Long) =
        demoAdjust(s, target.coerceAtLeast(0) - LedgerMath.balance(s), now)

    fun demoSetHour(s: FamilyState, hour: Int?) = s.copy(demo = s.demo.copy(hourOverride = hour))

    fun demoResetLlm(s: FamilyState) = s.copy(subscription = s.subscription.copy(weeklyLLMCount = 0))

    /** 24시간이 지났다고 치고 자동 지급 시각을 지금으로 당긴다 */
    fun demoExpireAutoPay(s: FamilyState, now: Long) = s.copy(submissions = s.submissions.map {
        if (it.status == SubmissionStatus.ADVANCE_PAID) it.copy(autoPayDueAt = now) else it
    })

    fun demoReset(s: FamilyState, now: Long): FamilyState =
        Defaults.newFamily(s.familyId, s.parentName, s.childName, s.inviteCode, s.childLinked, now)
            .copy(revision = s.revision, deviceApps = s.deviceApps)
}

package com.geolgo.app.service

import com.geolgo.app.domain.AiResult
import com.geolgo.app.domain.AsyncJobWorker
import com.geolgo.app.domain.Decision
import com.geolgo.app.domain.Defaults
import com.geolgo.app.domain.DeviceApp
import com.geolgo.app.domain.DomainException
import com.geolgo.app.domain.FamilyCommands
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.ForegroundEvent
import com.geolgo.app.domain.IClock
import com.geolgo.app.domain.IFamilyStore
import com.geolgo.app.domain.IPushSender
import com.geolgo.app.domain.IUsageCollector
import com.geolgo.app.domain.IVisionJudge
import com.geolgo.app.domain.LedgerMath
import com.geolgo.app.domain.OsResult
import com.geolgo.app.domain.Plan
import com.geolgo.app.domain.Role
import com.geolgo.app.domain.SubmissionStatus
import com.geolgo.app.domain.TimeKeys
import com.geolgo.app.domain.TokenLedger
import com.geolgo.app.domain.TokenTransaction
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** 서비스(«control») 계층 시험 — 메모리 저장소로 Android 없이 돈다 */
class ServicesTest {
    private var clockNow = 1_795_000_000_000L

    private inner class MemStore : IFamilyStore {
        private val m = Mutex()
        private val _s = MutableStateFlow<FamilyState?>(
            FamilyCommands.setPlan(Defaults.newFamily("f", "엄마", "하윤", "123456", true, clockNow), Plan.TRIAL, clockNow))
        val archive = mutableMapOf<String, List<TokenTransaction>>()
        override val state: StateFlow<FamilyState?> = _s
        override val backendName = "mem"
        override val clock = IClock { clockNow }
        override fun attach(familyId: String?) {}
        override suspend fun update(command: (FamilyState) -> FamilyState): FamilyState = m.withLock {
            val cur = _s.value!!
            val next = command(cur)
            if (next === cur) cur else next.copy(revision = cur.revision + 1).also { _s.value = it }
        }
        override suspend fun archiveTransactions(key: String, txs: List<TokenTransaction>) { archive[key] = txs }
        override suspend fun createFamily(parentName: String, childName: String, childLinked: Boolean) = _s.value!!
        override suspend fun findFamilyByInvite(code: String): String? = null
        override suspend fun putPhoto(submissionId: String, jpeg: ByteArray) {}
        override suspend fun getPhoto(submissionId: String): ByteArray? = byteArrayOf(1)
    }

    private val sent = mutableListOf<Pair<Role, String>>()
    private val push = IPushSender { to, msg -> sent += to to msg }

    @Test fun `2-3 부모_요약_DTO에는_앱이름_필드가_없다`() {
        val names = ParentUsageSummary::class.java.declaredFields.map { it.name.lowercase() } +
            DayUsage::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(names.any { "package" in it || "app" in it || "label" in it })
        // 자녀 보고서에는 있다
        assertTrue(AppUsage::class.java.declaredFields.any { it.name == "packageName" })
    }

    @Test fun `2-4 7일_합계가_원장_사용_차감_합계와_같다`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        ledger.execute { s, now -> FamilyCommands.demoSetBalance(s, 500, now) }
        val usage = UsageService(ledger)
        usage.receiveBatch((0 until 5).map { i ->
            FamilyCommands.UsageBatch("b-d-$i", "com.google.android.youtube", "유튜브", clockNow - i * TimeKeys.DAY_MS, clockNow, 600, 7 + i)
        })
        val q = UsageQueryService(ledger)
        val s = store.state.value!!
        val parent = q.getParentSummary(s, clockNow)
        val debit = -s.transactions.filter { it.txType.name == "USAGE_DEBIT" }.sumOf { it.amount }
        assertEquals(debit, parent.days.sumOf { it.tokens })
        assertEquals(parent.days.sumOf { it.tokens }, q.getUsageReport(s, clockNow).days.sumOf { it.tokens })
    }

    @Test fun `5-1b receiveBatch가_경고와_차단을_알려준다`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        ledger.execute { s, now -> FamilyCommands.demoSetBalance(s, 5, now) }
        val us = UsageService(ledger)
        var r = us.receiveBatch(listOf(FamilyCommands.UsageBatch("b1", "x", "x", clockNow, clockNow, 60, 2)))
        assertTrue(r.warn); assertFalse(r.block)
        r = us.receiveBatch(listOf(FamilyCommands.UsageBatch("b2", "x", "x", clockNow, clockNow, 60, 9)))
        assertTrue(r.block); assertEquals(0, r.balance)
    }

    @Test fun `거래_시각은_저장소_시계를_쓴다_FR-BYP-03`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        clockNow += 12_345
        TokenGrantService(ledger, push).grant(3, "칭찬", "k")
        assertEquals(clockNow, store.state.value!!.transactions.single().createdAt)
    }

    @Test fun `requestBlock은_osResult를_기록한다`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        val collector = object : IUsageCollector {
            override fun hasPermission() = true
            override fun getUsageEvents(from: Long, to: Long) = emptyList<ForegroundEvent>()
            override fun currentForegroundPackage(): String? = null
            override fun installedApps() = emptyList<DeviceApp>()
            override fun sendBlockCommand(deviceId: String, packageName: String) = OsResult.SUCCESS
        }
        assertEquals(OsResult.SUCCESS, DeviceControlService(ledger, collector).requestBlock("dev1", "com.x"))
        assertEquals(OsResult.SUCCESS, store.state.value!!.deviceCommands.single().osResult)
    }

    @Test fun `4-4 AI가_30초_안에_답하지_않으면_보류_A_0`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        val slow = object : IVisionJudge {
            override suspend fun judge(image: ByteArray?, subject: String): AiResult { delay(5_000); return AiResult.PASS }
        }
        val worker = AsyncJobWorker(store, slow, this, aiTimeoutMs = 50)
        val hs = HomeworkService(ledger, worker, push)
        hs.submitHomework("hw1", "수학", 30, true)
        worker.runNext()
        val sub = store.state.value!!.submissions.single()
        assertEquals(SubmissionStatus.PARENT_REVIEW, sub.status)
        assertEquals(AiResult.HOLD, sub.aiResult)
        assertEquals(0, LedgerMath.balance(store.state.value!!))
    }

    @Test fun `4-7 자동_지급은_워커가_스스로_시작한다`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        val pass = object : IVisionJudge { override suspend fun judge(image: ByteArray?, subject: String) = AiResult.PASS }
        val worker = AsyncJobWorker(store, pass, this)
        HomeworkService(ledger, worker, push).submitHomework("hw1", "수학", 30, true)
        worker.runNext()
        assertEquals(15, LedgerMath.balance(store.state.value!!))
        clockNow += TimeKeys.DAY_MS
        worker.autoPayOnTimeout("hw1")
        assertEquals(SubmissionStatus.AUTO_APPROVED, store.state.value!!.submissions.single().status)
        assertEquals(30, LedgerMath.balance(store.state.value!!))
    }

    @Test fun `UC06 지급하면_자녀에게_알림_같은_키_두번째는_알림_없음`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        val g = TokenGrantService(ledger, push)
        g.grant(10, "칭찬", "k1"); g.grant(10, "칭찬", "k1")
        assertEquals(1, sent.count { it.first == Role.CHILD })
        assertEquals(10, LedgerMath.balance(store.state.value!!))
        try { g.grant(10, "", "k2"); fail() } catch (_: DomainException) {}
    }

    @Test fun `UC09 서비스_흐름_신청_제공_수령`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        ledger.execute { s, now -> FamilyCommands.demoSetBalance(s, 300, now) }
        val rs = RewardService(ledger, push)
        val rw = store.state.value!!.rewards.minBy { it.cost }
        rs.requestRedemption(rw.id, "key1")
        rs.requestRedemption(rw.id, "key1")
        assertEquals(150, LedgerMath.balance(store.state.value!!))
        val id = store.state.value!!.exchanges.single().id
        rs.reportProvided(id); rs.confirmReceipt(id)
        assertEquals("RECEIVED", store.state.value!!.exchanges.single().status.name)
    }

    @Test fun `UC03 서비스_흐름_제안_승인`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        PolicyService(ledger, push).signCurrent(Role.PARENT, null)
        PolicyService(ledger, push).signCurrent(Role.CHILD, null) // 첫 약속 서명 뒤부터 제안
        val draft = store.state.value!!.agreement.copy(dailyBaseTokens = 90)
        PolicyService(ledger, push).proposeRule(Role.PARENT, draft, null)
        val req = store.state.value!!.pendingRequest!!
        ApprovalService(ledger, push).approve(req.id, req.version, Role.CHILD, null)
        assertEquals(90, store.state.value!!.agreement.dailyBaseTokens)
    }

    @Test fun `반려_서비스_사유_필수`() = runBlocking {
        val store = MemStore(); val ledger = TokenLedger(store)
        val hs = HomeworkService(ledger, null, push)
        hs.submitHomework("hw1", "수학", 10, true) // 워커 없음 → AI_CHECKING 그대로
        ledger.execute { s, now -> FamilyCommands.applyAiResult(s, "hw1", AiResult.HOLD, now) }
        try { hs.recordParentDecision("hw1", Decision.REJECT, null); fail() } catch (_: DomainException) {}
        hs.recordParentDecision("hw1", Decision.REJECT, "다시 찍어 줘")
        assertEquals(SubmissionStatus.REJECTED, store.state.value!!.submissions.single().status)
    }
}

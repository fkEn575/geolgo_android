package com.geolgo.app.infra

import android.content.Context
import com.geolgo.app.domain.AsyncJobWorker
import com.geolgo.app.domain.IFamilyStore
import com.geolgo.app.domain.IPaymentVerifier
import com.geolgo.app.domain.IPushSender
import com.geolgo.app.domain.IUsageCollector
import com.geolgo.app.domain.IVisionJudge
import com.geolgo.app.domain.TokenLedger
import com.geolgo.app.service.ApprovalService
import com.geolgo.app.service.DeviceControlService
import com.geolgo.app.service.DeviceManagementService
import com.geolgo.app.service.FamilyLinkService
import com.geolgo.app.service.HomeworkService
import com.geolgo.app.service.PolicyService
import com.geolgo.app.service.RewardService
import com.geolgo.app.service.SubscriptionService
import com.geolgo.app.service.TokenGrantService
import com.geolgo.app.service.UsageQueryService
import com.geolgo.app.service.UsageService
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/*
 * [추상 팩토리 패턴] ExternalServiceFactory — 함께 쓰는 구현 묶음
 * (저장소 + 판독기 + 결제 + 푸시 + 사용 감지)을 한 번에 고른다.
 * google-services.json 이 있으면 운영, 없으면 스텁으로 자동 선택 (기준서 §4-6).
 */
interface ExternalServiceFactory {
    val name: String
    fun createStore(context: Context, installId: String): IFamilyStore
    fun createVisionJudge(): IVisionJudge
    fun createPaymentVerifier(): IPaymentVerifier
    fun createPushSender(): IPushSender
    fun createUsageCollector(context: Context): IUsageCollector
}

/** 운영 묶음 — Firestore 동기화 (판독·결제는 키가 없어 가짜 어댑터, 푸시는 실시간 구독으로 대체) */
object ProductionServiceFactory : ExternalServiceFactory {
    override val name = "Firebase 동기화"
    override fun createStore(context: Context, installId: String): IFamilyStore = FirestoreFamilyStore(installId)
    override fun createVisionJudge(): IVisionJudge = LLMReviewAdapter()
    override fun createPaymentVerifier(): IPaymentVerifier = FakePaymentAdapter()
    override fun createPushSender(): IPushSender = RealtimeOnlyPushAdapter()
    override fun createUsageCollector(context: Context): IUsageCollector = AndroidUsageStatsAdapter(context)
}

/** 스텁 묶음 — 서버 없이 기기 안에서만 (폰 1대 시연) */
object StubServiceFactory : ExternalServiceFactory {
    override val name = "기기 안 저장"
    override fun createStore(context: Context, installId: String): IFamilyStore = LocalFamilyStore(context)
    override fun createVisionJudge(): IVisionJudge = LLMReviewAdapter()
    override fun createPaymentVerifier(): IPaymentVerifier = FakePaymentAdapter()
    override fun createPushSender(): IPushSender = RealtimeOnlyPushAdapter()
    override fun createUsageCollector(context: Context): IUsageCollector = AndroidUsageStatsAdapter(context)
}

/** 앱 전체에서 같이 쓰는 객체 (화면·감시 서비스가 같은 저장소와 서비스를 본다) */
object AppContainer {
    @Volatile private var ready = false
    lateinit var factory: ExternalServiceFactory
        private set
    lateinit var store: IFamilyStore
        private set
    lateinit var ledger: TokenLedger
        private set
    lateinit var worker: AsyncJobWorker
        private set
    lateinit var usage: IUsageCollector
        private set
    lateinit var session: SessionStore
        private set

    // «control» 서비스 (제출본 클래스 ②)
    lateinit var policy: PolicyService
        private set
    lateinit var approval: ApprovalService
        private set
    lateinit var usageService: UsageService
        private set
    lateinit var usageQuery: UsageQueryService
        private set
    lateinit var homework: HomeworkService
        private set
    lateinit var tokenGrant: TokenGrantService
        private set
    lateinit var deviceControl: DeviceControlService
        private set
    lateinit var deviceManagement: DeviceManagementService
        private set
    lateinit var reward: RewardService
        private set
    lateinit var subscription: SubscriptionService
        private set
    lateinit var familyLink: FamilyLinkService
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val isFirebase: Boolean get() = factory === ProductionServiceFactory

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        session = SessionStore(app)
        factory = if (FirebaseApp.getApps(app).isNotEmpty()) ProductionServiceFactory else StubServiceFactory
        store = factory.createStore(app, session.installId)
        ledger = TokenLedger(store)
        usage = factory.createUsageCollector(app)
        val push = factory.createPushSender()
        worker = AsyncJobWorker(store, factory.createVisionJudge(), scope)

        policy = PolicyService(ledger, push)
        approval = ApprovalService(ledger, push)
        usageService = UsageService(ledger)
        usageQuery = UsageQueryService(ledger)
        homework = HomeworkService(ledger, worker, push)
        tokenGrant = TokenGrantService(ledger, push)
        deviceControl = DeviceControlService(ledger, usage)
        deviceManagement = DeviceManagementService(ledger, push)
        reward = RewardService(ledger, push)
        subscription = SubscriptionService(ledger, factory.createPaymentVerifier())
        familyLink = FamilyLinkService(store, ledger)

        OfflineEventQueue.init(app)
        store.attach(session.familyId)
        worker.start()
        ready = true
    }
}

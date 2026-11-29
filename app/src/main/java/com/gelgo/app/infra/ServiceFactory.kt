package com.gelgo.app.infra

import android.content.Context
import com.gelgo.app.domain.AsyncJobWorker
import com.gelgo.app.domain.IFamilyStore
import com.gelgo.app.domain.IPaymentVerifier
import com.gelgo.app.domain.IUsageCollector
import com.gelgo.app.domain.IVisionJudge
import com.gelgo.app.domain.TokenLedger
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/*
 * [추상 팩토리 패턴] 함께 쓰는 구현 묶음(저장소 + 판독기 + 결제 + 사용 감지)을 한 번에 고른다.
 */
interface ServiceFactory {
    val name: String
    fun createStore(context: Context): IFamilyStore
    fun createVisionJudge(): IVisionJudge
    fun createPaymentVerifier(): IPaymentVerifier
    fun createUsageCollector(context: Context): IUsageCollector
}

/** 운영 묶음 — Firebase 동기화 (판독·결제는 키가 없어 가짜 어댑터) */
object ProductionFactory : ServiceFactory {
    override val name = "Firebase 동기화"
    override fun createStore(context: Context): IFamilyStore = FirestoreFamilyStore()
    override fun createVisionJudge(): IVisionJudge = FakeVisionJudgeAdapter()
    override fun createPaymentVerifier(): IPaymentVerifier = FakePaymentAdapter()
    override fun createUsageCollector(context: Context): IUsageCollector = AndroidUsageStatsAdapter(context)
}

/** 스텁 묶음 — 서버 없이 기기 안에서만 */
object StubFactory : ServiceFactory {
    override val name = "기기 안 저장"
    override fun createStore(context: Context): IFamilyStore = LocalFamilyStore(context)
    override fun createVisionJudge(): IVisionJudge = FakeVisionJudgeAdapter()
    override fun createPaymentVerifier(): IPaymentVerifier = FakePaymentAdapter()
    override fun createUsageCollector(context: Context): IUsageCollector = AndroidUsageStatsAdapter(context)
}

/** 앱 전체에서 같이 쓰는 객체 (화면·감시 서비스가 같은 저장소를 본다) */
object AppContainer {
    @Volatile private var ready = false
    lateinit var factory: ServiceFactory
        private set
    lateinit var store: IFamilyStore
        private set
    lateinit var ledger: TokenLedger
        private set
    lateinit var worker: AsyncJobWorker
        private set
    lateinit var usage: IUsageCollector
        private set
    lateinit var payment: IPaymentVerifier
        private set
    lateinit var session: SessionStore
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val isFirebase: Boolean get() = factory === ProductionFactory

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        factory = if (FirebaseApp.getApps(app).isNotEmpty()) ProductionFactory else StubFactory
        store = factory.createStore(app)
        ledger = TokenLedger(store)
        usage = factory.createUsageCollector(app)
        payment = factory.createPaymentVerifier()
        worker = AsyncJobWorker(store, factory.createVisionJudge(), scope)
        session = SessionStore(app)
        OfflineEventQueue.init(app)
        store.attach(session.familyId)
        worker.start()
        ready = true
    }
}

package com.gelgo.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gelgo.app.device.DeviceControl
import com.gelgo.app.domain.AgreementVersion
import com.gelgo.app.domain.AiResult
import com.gelgo.app.domain.DomainException
import com.gelgo.app.domain.FamilyCommands
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.LedgerMath
import com.gelgo.app.domain.Plan
import com.gelgo.app.domain.ReviewMode
import com.gelgo.app.domain.Role
import com.gelgo.app.domain.newId
import com.gelgo.app.infra.AppContainer
import com.gelgo.app.infra.LocalPolicyCache
import com.gelgo.app.infra.OfflineEventQueue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 화면 상태 + 사용자 동작 → 도메인 명령 (MVC의 Controller 역할) */
class GelgoViewModel(app: Application) : AndroidViewModel(app) {
    private val store = AppContainer.store
    private val ledger = AppContainer.ledger
    private val session = AppContainer.session

    /** [옵서버] 가족 상태가 바뀌면 모든 화면이 다시 그려진다 */
    val family: StateFlow<FamilyState?> = store.state
    val isFirebase = AppContainer.isFirebase
    val backendName = store.backendName

    private val _role = MutableStateFlow(session.role?.let { runCatching { Role.valueOf(it) }.getOrNull() })
    val role: StateFlow<Role?> = _role.asStateFlow()

    private val _hasSession = MutableStateFlow(session.familyId != null)
    val hasSession: StateFlow<Boolean> = _hasSession.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    /** 화면용 시계 (자동 지급 남은 시간 등) */
    val now: StateFlow<Long> = flow {
        while (true) { emit(System.currentTimeMillis()); delay(10_000) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, System.currentTimeMillis())

    fun toast(msg: String) { _messages.tryEmit(msg) }

    /** 도메인 명령 실행. 규칙 위반은 문장 그대로, 그 밖의 실패는 연결 안내 */
    fun exec(ok: String? = null, onOk: (FamilyState) -> Unit = {}, cmd: (FamilyState, Long) -> FamilyState) {
        viewModelScope.launch {
            try {
                val s = ledger.execute(cmd)
                ok?.let(::toast)
                onOk(s)
            } catch (e: DomainException) {
                toast(e.message ?: "할 수 없어요")
            } catch (e: Exception) {
                toast("저장하지 못했어요. 인터넷 연결을 확인해 주세요")
            }
        }
    }

    // ───────────── 시작 · 가족 연결 (UC-01 · UC-02 간소화) ─────────────

    fun createFamily(parentName: String, childName: String, myRole: Role) {
        viewModelScope.launch {
            try {
                // 기기 안 저장: 한 폰에 보호자·자녀가 함께 있으니 바로 연결됨
                val s = store.createFamily(parentName, childName, childLinked = !isFirebase)
                session.familyId = s.familyId
                setRole(myRole)
                _hasSession.value = true
                AppContainer.worker.tick()
            } catch (e: Exception) {
                toast("가족을 만들지 못했어요: ${e.message ?: "연결 확인"}")
            }
        }
    }

    fun joinFamily(code: String, childName: String) {
        viewModelScope.launch {
            try {
                val id = store.findFamilyByInvite(code.trim()) ?: return@launch toast("초대 코드를 찾을 수 없어요")
                session.familyId = id
                store.attach(id)
                withTimeoutOrNull(10_000) { store.state.filterNotNull().first() }
                    ?: return@launch toast("가족 정보를 불러오지 못했어요")
                ledger.execute { s, _ -> FamilyCommands.linkChild(s, childName) }
                setRole(Role.CHILD)
                _hasSession.value = true
                toast("가족과 연결됐어요!")
            } catch (e: Exception) {
                toast("연결하지 못했어요: ${e.message ?: "연결 확인"}")
            }
        }
    }

    fun setRole(r: Role) {
        session.role = r.name
        _role.value = r
    }

    fun leaveFamily() {
        DeviceControl.stopMonitor(getApplication())
        session.clear()
        store.attach(null)
        _role.value = null
        _hasSession.value = false
    }

    // ───────────── 공부 인증 (UC-05) ─────────────

    data class StudyTimer(val running: Boolean = false, val accumulatedMs: Long = 0, val startedAt: Long = 0) {
        fun elapsedMs(now: Long): Long = accumulatedMs + if (running) now - startedAt else 0L
    }

    private val _study = MutableStateFlow(StudyTimer())
    val study: StateFlow<StudyTimer> = _study.asStateFlow()

    fun startStudy() {
        val t = _study.value
        if (!t.running) _study.value = t.copy(running = true, startedAt = System.currentTimeMillis())
    }

    fun pauseStudy() {
        val t = _study.value
        if (t.running) _study.value = StudyTimer(false, t.elapsedMs(System.currentTimeMillis()))
    }

    fun resetStudy() { _study.value = StudyTimer() }

    /** 시연용: 공부 시간 10분 더하기 */
    fun skipStudy10() { _study.value = _study.value.let { it.copy(accumulatedMs = it.accumulatedMs + 10 * 60_000) } }

    sealed interface AiDialog {
        data object Checking : AiDialog
        data class Passed(val advance: Int, val rest: Int) : AiDialog
        data object Held : AiDialog
        data class SentToParent(val noSubscription: Boolean, val reward: Int) : AiDialog
    }

    private val _aiDialog = MutableStateFlow<AiDialog?>(null)
    val aiDialog: StateFlow<AiDialog?> = _aiDialog.asStateFlow()
    fun closeAiDialog() { _aiDialog.value = null }

    fun submitStudy(subject: String, photo: ByteArray?) {
        val minutes = (_study.value.elapsedMs(System.currentTimeMillis()) / 60_000).toInt()
        if (minutes < 1) return toast("1분 이상 공부해야 인증할 수 있어요")
        val id = newId("hw_")
        viewModelScope.launch {
            try {
                if (photo != null) store.putPhoto(id, photo)
                val s = ledger.execute { st, now -> FamilyCommands.submitStudy(st, id, subject, minutes, photo != null, now) }
                resetStudy()
                val sub = s.submissions.first { it.id == id }
                if (sub.reviewMode == ReviewMode.AI) {
                    _aiDialog.value = AiDialog.Checking
                    AppContainer.worker.runAiReview(id, subject) { result ->
                        val half = sub.reward / 2
                        _aiDialog.value = if (result == AiResult.PASS) AiDialog.Passed(half, sub.reward - half) else AiDialog.Held
                    }
                } else {
                    _aiDialog.value = AiDialog.SentToParent(s.subscription.plan == Plan.NONE, sub.reward)
                }
            } catch (e: DomainException) {
                toast(e.message ?: "")
            } catch (e: Exception) {
                toast("보내지 못했어요. 인터넷 연결을 확인해 주세요")
            }
        }
    }

    suspend fun loadPhoto(submissionId: String): ByteArray? = runCatching { store.getPhoto(submissionId) }.getOrNull()

    fun approveStudy(id: String) = exec("승인했어요 · 남은 토큰을 지급해요") { s, now -> FamilyCommands.approveStudy(s, id, now) }

    fun rejectStudy(id: String) = exec("거절했어요 · 먼저 준 토큰을 회수했어요") { s, now -> FamilyCommands.rejectStudy(s, id, now) }

    // ───────────── 보상 (UC-09) ─────────────

    fun addReward(by: Role, name: String, cost: Int, emoji: String) = exec(
        if (by == Role.PARENT) "보상 마켓에 올렸어요" else "보상 아이디어를 보냈어요"
    ) { s, now -> FamilyCommands.addReward(s, by, name, cost, emoji, now) }

    fun acceptIdea(id: String) = exec("마켓에 올렸어요 🤙") { s, _ -> FamilyCommands.acceptIdea(s, id) }
    fun retireReward(id: String, msg: String) = exec(msg) { s, _ -> FamilyCommands.retireReward(s, id) }
    fun requestExchange(id: String) = exec("신청했어요! 확인하면 알려 줄게요 🎁") { s, now -> FamilyCommands.requestExchange(s, id, now) }
    fun deliverExchange(id: String) = exec("지급 완료로 표시했어요") { s, now -> FamilyCommands.deliverExchange(s, id, now) }
    fun refuseExchange(id: String) = exec("토큰을 돌려줬어요") { s, now -> FamilyCommands.refuseExchange(s, id, now) }

    // ───────────── 추가 토큰 (UC-06) ─────────────

    fun grantBonus(n: Int) = exec("칭찬 토큰 ${n}개를 보냈어요 💛") { s, now -> FamilyCommands.grantBonus(s, n, now) }

    // ───────────── 약속 (UC-03) ─────────────

    fun signCurrent(role: Role, png: String?) = exec("서명했어요") { s, now -> FamilyCommands.signCurrentAgreement(s, role, png, now) }
    fun propose(role: Role, draft: AgreementVersion, png: String?) =
        exec("약속 변경을 제안했어요") { s, now -> FamilyCommands.proposeAgreement(s, role, draft, png, now) }

    fun signProposal(role: Role, png: String?, onApplied: (Int) -> Unit) = exec(onOk = { s ->
        if (s.pendingRequest == null) onApplied(s.agreement.version)
    }) { s, now -> FamilyCommands.signProposal(s, role, png, now) }

    fun withdrawProposal(msg: String) = exec(msg) { s, _ -> FamilyCommands.withdrawProposal(s) }

    // ───────────── 기기 · 구독 · 시연 ─────────────

    fun uploadDeviceApps() {
        val apps = AppContainer.usage.installedApps()
        exec { s, _ -> FamilyCommands.updateDeviceApps(s, apps) }
    }

    fun setPlan(plan: Plan) {
        viewModelScope.launch {
            if (AppContainer.payment.verify(plan)) exec("구독 상태를 바꿨어요") { s, now -> FamilyCommands.setPlan(s, plan, now) }
        }
    }

    fun demoHour(h: Int?) = exec { s, _ -> FamilyCommands.demoSetHour(s, h) }
    fun demoAdd(n: Int) = exec { s, now -> FamilyCommands.demoAdjust(s, n, now) }
    fun demoSetBalance(n: Int) = exec { s, now -> FamilyCommands.demoSetBalance(s, n, now) }
    fun demoResetLlm() = exec("AI 확인 횟수를 초기화했어요") { s, _ -> FamilyCommands.demoResetLlm(s) }
    fun demoExpire24h() = exec("24시간이 지난 것으로 처리했어요") { s, now ->
        FamilyCommands.autoApproveOnTimeout(FamilyCommands.demoExpireAutoPay(s, now), now)
    }
    fun demoUsage10(pkg: String, label: String) = exec("가상 사용 10분을 기록했어요") { s, now ->
        val hour = LedgerMath.currentHour(s, now)
        val tokens = (LedgerMath.costPerMinute(s.agreement, pkg, hour) * 10).toInt()
        FamilyCommands.recordUsage(s, FamilyCommands.UsageBatch(newId("ub_"), pkg, label, now - 600_000, now, 600, tokens))
    }
    fun demoReset() = exec("처음 상태로 되돌렸어요") { s, now -> FamilyCommands.demoReset(s, now) }

    suspend fun offlineQueueSize() = OfflineEventQueue.size()

    fun confirmApp(pkg: String) = LocalPolicyCache.confirm(pkg)
}

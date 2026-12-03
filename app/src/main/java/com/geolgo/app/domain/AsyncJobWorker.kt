package com.geolgo.app.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/*
 * 비동기 워커 (작업 큐) — 제출본 v26 UC-05 시퀀스의 AsyncJobWorker.
 *  - enqueue(job) / runNext(): AI 판독. 제출은 바로 "AI 판독 중"으로 응답하고, 판독은 여기서 따로 실행한다.
 *    30초 안에 결과가 없거나 실패하면 HOLD → A = 0 부모 확인 (NFR-PERF-03 · NFR-AVL-01, 수용 기준 4-4)
 *  - autoPayOnTimeout(id): 24시간 부모 미결정 자동 지급. 부모 메시지가 아니라 워커가 스스로 시작한다.
 *    시각은 저장소 시계(운영 = 서버 시각)라 기기 시간을 바꿔도 앞당겨지지 않는다 (FR-BYP-03).
 *  - 하루 기본 토큰, 오래된 거래 보관.
 * 모든 작업은 멱등이라 부모·자녀 기기에서 동시에 돌아도 한 번만 반영된다.
 */
class AsyncJobWorker(
    private val store: IFamilyStore,
    private val judge: IVisionJudge,
    private val scope: CoroutineScope,
    private val aiTimeoutMs: Long = AI_TIMEOUT_MS,
) {
    sealed interface WorkerJob {
        data class AiReview(val submissionId: String, val subject: String) : WorkerJob
    }

    private val queue = Channel<WorkerJob>(Channel.UNLIMITED)
    private val queued = ConcurrentHashMap.newKeySet<String>()
    private val listeners = ConcurrentHashMap<String, (AiResult) -> Unit>()
    private var loops: List<Job> = emptyList()

    fun start() {
        if (loops.any { it.isActive }) return
        loops = listOf(
            scope.launch { while (isActive) { runNext() } },
            scope.launch {
                while (isActive) {
                    runCatching { tick() }
                    delay(30_000)
                }
            },
        )
    }

    /** enqueue(job). 같은 제출은 한 번만 큐에 들어간다 */
    fun enqueue(job: WorkerJob, onDone: (AiResult) -> Unit = {}) {
        val id = (job as WorkerJob.AiReview).submissionId
        listeners[id] = onDone
        if (queued.add(id)) queue.trySend(job)
    }

    /** runNext(): 큐에서 하나 꺼내 처리 */
    suspend fun runNext() {
        val job = queue.receive()
        when (job) {
            is WorkerJob.AiReview -> try {
                val result = review(job)
                listeners.remove(job.submissionId)?.invoke(result)
            } finally {
                queued.remove(job.submissionId)
            }
        }
    }

    private suspend fun review(job: WorkerJob.AiReview): AiResult {
        val photo = runCatching { store.getPhoto(job.submissionId) }.getOrNull()
        val result = withTimeoutOrNull(aiTimeoutMs) {
            runCatching { judge.judge(photo, job.subject) }.getOrDefault(AiResult.HOLD)
        } ?: AiResult.HOLD
        runCatching {
            store.update { HomeworkReviewContext.onResult(it, job.submissionId, result, store.clock.now()) }
        }
        return result
    }

    /** autoPayOnTimeout(id): 24시간이 지난 부모 확인 대기 1건 자동 지급 */
    suspend fun autoPayOnTimeout(submissionId: String): FamilyState =
        store.update { FamilyCommands.autoPayOnTimeout(it, submissionId, store.clock.now()) }

    suspend fun tick() {
        val s = store.state.value ?: return
        val now = store.clock.now()
        store.update { FamilyCommands.grantDailyBase(it, now) }
        s.submissions.filter { it.waitingForParent && (it.autoPayDueAt ?: Long.MAX_VALUE) <= now }
            .forEach { runCatching { autoPayOnTimeout(it.id) } }
        // 앱이 꺼져서 판독이 끊긴 제출 다시 실행
        s.submissions.filter { it.status == SubmissionStatus.AI_CHECKING && now - it.submittedAt > aiTimeoutMs }
            .forEach { enqueue(WorkerJob.AiReview(it.id, it.subject)) }
        // 오래된 거래 보관 (보관함 쓰기 → 원장에서 합계로 대체)
        FamilyCommands.compactionPlan(s, now)?.let { plan ->
            store.archiveTransactions(plan.carryKey, plan.archived)
            store.update { FamilyCommands.applyCompaction(it, plan) }
        }
    }

    companion object { const val AI_TIMEOUT_MS = 30_000L }
}

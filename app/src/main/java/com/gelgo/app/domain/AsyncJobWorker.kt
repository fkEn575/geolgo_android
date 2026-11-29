package com.gelgo.app.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/*
 * 비동기 워커 (이벤트 + 작업 큐).
 *  - AI 판독: 제출은 바로 "AI 확인 중"으로 응답하고, 판독은 여기서 따로 실행한다.
 *    판독기가 실패하면 부모 직접 확인으로 전환(보류).
 *  - autoApproveOnTimeout(): 24시간 미확인 자동 지급(D-162) — 서버 시각 대신 기기 시각을 쓴다.
 *  - 하루 기본 토큰 지급, 오래된 기록 정리.
 * 모든 작업은 멱등이라 부모·자녀 기기에서 동시에 돌아도 한 번만 반영된다.
 */
class AsyncJobWorker(
    private val store: IFamilyStore,
    private val judge: IVisionJudge,
    private val scope: CoroutineScope,
) {
    private val running = ConcurrentHashMap.newKeySet<String>()
    private var loop: Job? = null

    fun start() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (isActive) {
                runCatching { tick() }
                delay(30_000)
            }
        }
    }

    suspend fun tick() {
        val s = store.state.value ?: return
        val now = System.currentTimeMillis()
        store.update { FamilyCommands.housekeeping(it, now) }
        // 앱이 꺼져서 판독이 끊긴 제출 다시 실행
        s.submissions.filter { it.status == SubmissionStatus.AI_CHECKING && now - it.submittedAt > 20_000 }
            .forEach { runAiReview(it.id, it.subject) }
    }

    fun autoApproveOnTimeout() = scope.launch {
        runCatching { store.update { FamilyCommands.autoApproveOnTimeout(it, System.currentTimeMillis()) } }
    }

    fun runAiReview(submissionId: String, subject: String, onDone: (AiResult) -> Unit = {}) {
        if (!running.add(submissionId)) return
        scope.launch {
            try {
                val photo = runCatching { store.getPhoto(submissionId) }.getOrNull()
                val result = runCatching { judge.judge(photo, subject) }.getOrDefault(AiResult.HOLD)
                store.update { FamilyCommands.applyAiResult(it, submissionId, result, System.currentTimeMillis()) }
                onDone(result)
            } catch (_: Exception) {
                onDone(AiResult.HOLD)
            } finally {
                running.remove(submissionId)
            }
        }
    }
}

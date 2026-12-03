package com.geolgo.app.service

import com.geolgo.app.domain.FamilyCommands
import kotlin.math.floor

/**
 * 사용 시간 → 토큰 계산기 (UC-08). 안드로이드 코드가 없는 순수 코틀린이라 기기 없이 시험한다.
 *
 * 규칙
 *  - 1초마다 tick(): 분당 N토큰 → 1초에 N/60토큰을 소수로 쌓는다 (잠정 차감)
 *  - 정산(drain): 쌓인 값을 **반올림**해 정수 토큰으로 확정하고, 남은 소수(−0.5 이상 0.5 미만)는 다음으로 넘긴다
 *    → 20초(분당 2토큰 = 0.67)도 1토큰으로 정산돼 짧게 써도 차감이 눈에 보이고, 길게 보면 오차가 쌓이지 않는다
 *  - 약속된 앱에서 나가는 순간 tick() 이 true 를 돌려준다 → 호출한 쪽이 바로 정산한다 (1분을 기다리지 않는다)
 */
class UsageMeter {
    private class Acc(val label: String, var startedAt: Long) {
        var endedAt = startedAt
        var seconds = 0
        var cost = 0.0
    }

    private val acc = LinkedHashMap<String, Acc>()

    /** 지금 쓰고 있는 약속된 앱 (없으면 null) */
    var current: String? = null
        private set

    /**
     * 1초 기록. [pkg] 는 약속된 앱을 쓰고 있을 때만 넘긴다(아니면 null).
     * 쌓는 건 분당 차감이 0보다 클 때만. **앱을 바꾸거나 나갔으면 true**.
     */
    fun tick(pkg: String?, label: String?, perMinute: Double, now: Long): Boolean {
        val left = current != null && current != pkg
        current = pkg
        if (pkg != null && label != null && perMinute > 0) {
            val a = acc.getOrPut(pkg) { Acc(label, now) }
            if (a.seconds == 0) a.startedAt = now
            a.seconds += 1
            a.cost += perMinute / 60.0
            a.endedAt = now
        }
        return left
    }

    /** 아직 정산하지 않은 토큰 (소수 포함) */
    fun pendingCost(): Double = acc.values.sumOf { it.cost }

    /** 지금 정산하면 빠질 정수 토큰 — 잠정 잔액 = 서버 잔액 − 이 값 */
    fun pendingTokens(): Int = tokensOf(pendingCost())

    /** 쌓인 사용분을 배치로 확정. id = `b-{deviceId}-{시작 epoch초}-{앱}` (같은 배치를 다시 보내도 1회 차감) */
    fun drain(deviceId: String, now: Long): List<FamilyCommands.UsageBatch> {
        val out = mutableListOf<FamilyCommands.UsageBatch>()
        for ((pkg, a) in acc) {
            if (a.seconds <= 0) continue
            val tokens = tokensOf(a.cost)
            a.cost -= tokens
            out += FamilyCommands.UsageBatch("b-$deviceId-${a.startedAt / 1000}-$pkg", pkg, a.label, a.startedAt, a.endedAt, a.seconds, tokens)
            a.seconds = 0
            a.startedAt = now
        }
        return out
    }

    companion object {
        /** 반올림 (0.5 이상이면 1). 음수 이월분이 있어도 0 아래로 내려가지 않는다 */
        fun tokensOf(cost: Double): Int = floor(cost + 0.5).toInt().coerceAtLeast(0)
    }
}

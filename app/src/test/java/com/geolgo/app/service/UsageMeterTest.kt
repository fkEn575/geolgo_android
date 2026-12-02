package com.geolgo.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 사용 시간 → 토큰 계산 (UC-08). 안드로이드 없이 돌아간다 — 실기기에서 "차감이 안 보임"을 막는 시험 */
class UsageMeterTest {
    private val yt = "com.google.android.youtube"

    private fun use(m: UsageMeter, seconds: Int, perMinute: Double, from: Long = 1_000_000L): Long {
        var t = from
        repeat(seconds) { m.tick(yt, "유튜브", perMinute, t); t += 1000 }
        return t
    }

    @Test fun `5-A 20초만 써도 앱에서 나가는 순간 1토큰이 정산된다`() {
        val m = UsageMeter()
        val end = use(m, 20, 2.0)
        assertTrue("나감 신호", m.tick(null, null, 0.0, end))
        val b = m.drain("dev1", end)
        assertEquals(1, b.size)
        assertEquals(20, b[0].seconds)
        assertEquals(1, b[0].tokensRequested)
    }

    @Test fun `5-B 앱을 나갔다는 신호는 한 번만 온다`() {
        val m = UsageMeter()
        val end = use(m, 5, 2.0)
        assertTrue(m.tick(null, null, 0.0, end))
        assertFalse(m.tick(null, null, 0.0, end + 1000))
        assertFalse(m.tick(null, null, 0.0, end + 2000))
    }

    @Test fun `5-C 앱을 갈아타도 나감 신호가 온다`() {
        val m = UsageMeter()
        use(m, 3, 2.0)
        assertTrue(m.tick("com.kakao.talk", "카카오톡", 1.0, 2_000_000L))
    }

    @Test fun `5-D 짧게 여러 번 써도 오차가 쌓이지 않는다 (10초씩 3번 = 30초 = 1토큰)`() {
        val m = UsageMeter()
        var total = 0
        var t = 1_000_000L
        repeat(3) {
            t = use(m, 10, 2.0, t)
            m.tick(null, null, 0.0, t)
            total += m.drain("dev1", t).sumOf { it.tokensRequested }
            t += 5_000
        }
        assertEquals(1, total)
    }

    @Test fun `5-E 1분 연속 사용은 분당 값 그대로 (2배 앱 x 시간대 3배 = 6토큰)`() {
        val m = UsageMeter()
        val end = use(m, 60, 6.0)
        assertEquals(6, m.drain("dev1", end).sumOf { it.tokensRequested })
    }

    @Test fun `5-F 무료 앱(분당 0)은 쌓이지 않는다`() {
        val m = UsageMeter()
        repeat(30) { m.tick("com.example.study", "학습앱", 0.0, 1_000_000L + it * 1000L) }
        assertEquals(0.0, m.pendingCost(), 0.0)
        assertTrue(m.drain("dev1", 2_000_000L).isEmpty())
    }

    @Test fun `5-G 약속에 없는 앱은 세지 않는다 (pkg null)`() {
        val m = UsageMeter()
        repeat(30) { m.tick(null, null, 0.0, 1_000_000L + it * 1000L) }
        assertTrue(m.drain("dev1", 2_000_000L).isEmpty())
    }

    @Test fun `5-H 정산 전에도 잠정 잔액에 반영된다`() {
        val m = UsageMeter()
        use(m, 30, 2.0)      // 1.0토큰
        assertEquals(1, m.pendingTokens())
    }

    @Test fun `5-I 배치 키는 deviceId 시작초 앱 — 같은 배치를 두 번 만들지 않는다`() {
        val m = UsageMeter()
        val end = use(m, 60, 2.0, 5_000_000L)
        val b = m.drain("dev1", end)
        assertEquals("b-dev1-5000-$yt", b[0].id)
        assertTrue(m.drain("dev1", end).isEmpty())
    }

    @Test fun `5-J 반올림 이월은 0 아래로 내려가지 않는다`() {
        assertEquals(0, UsageMeter.tokensOf(-0.33))
        assertEquals(0, UsageMeter.tokensOf(0.49))
        assertEquals(1, UsageMeter.tokensOf(0.5))
        assertEquals(1, UsageMeter.tokensOf(0.67))
    }
}

package com.geolgo.app.domain

/** 한글 이름 뒤 조사 처리. 받침이 있는지로 고른다 (하윤 → 받침 있음, 지우 → 없음). */
object Josa {
    private fun hasBatchim(word: String): Boolean {
        val ch = word.trimEnd().lastOrNull() ?: return false
        return ch in '가'..'힣' && (ch - '가') % 28 != 0
    }

    /** 아이 이름을 부르는 꼴: 하윤 → 하윤이, 지우 → 지우. 뒤에는 받침 없는 조사(가·는·의·와·만)를 붙인다. */
    fun call(name: String) = if (hasBatchim(name)) name + "이" else name

    /** 부르는 말: 하윤아, 지우야 */
    fun hey(name: String) = name + if (hasBatchim(name)) "아" else "야"

    /** 일반 조사: pick("엄마", "이", "가") → 엄마가, pick("선생님", "이", "가") → 선생님이 */
    fun pick(word: String, withBatchim: String, without: String) = word + if (hasBatchim(word)) withBatchim else without
}

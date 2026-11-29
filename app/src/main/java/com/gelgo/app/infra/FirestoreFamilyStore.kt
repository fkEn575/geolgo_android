package com.gelgo.app.infra

import com.gelgo.app.domain.Defaults
import com.gelgo.app.domain.DomainException
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.IFamilyStore
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/**
 * [브리지 구현 쪽 ②] Firebase Firestore.
 *   families/{familyId}                — 가족 상태 문서 하나 (FamilyState)
 *   families/{familyId}/photos/{subId} — 공부 인증 사진 (JPEG, 1MB 미만)
 *   invites/{code}                     — 초대 코드 → familyId
 * 모든 변경은 Firestore 트랜잭션: 읽기 → 도메인 규칙 → 쓰기. 두 폰이 동시에 바꾸면 Firestore가 재시도한다.
 *
 * 과목 프로젝트용 단순화: 로그인·보안 규칙 없이 테스트 모드로 쓴다.
 */
class FirestoreFamilyStore : IFamilyStore {
    private val db = FirebaseFirestore.getInstance()
    private val _state = MutableStateFlow<FamilyState?>(null)
    private var registration: ListenerRegistration? = null
    private var familyId: String? = null

    override val state: StateFlow<FamilyState?> = _state
    override val backendName = "Firebase"

    private fun familyRef(id: String) = db.collection("families").document(id)

    private fun publish(s: FamilyState) {
        val cur = _state.value
        if (cur == null || cur.familyId != s.familyId || s.revision >= cur.revision) _state.value = s
    }

    override fun attach(familyId: String?) {
        if (familyId == this.familyId && registration != null) return
        registration?.remove()
        registration = null
        this.familyId = familyId
        _state.value = null
        if (familyId == null) return
        registration = familyRef(familyId).addSnapshotListener { snap, _ ->
            val data = snap?.data ?: return@addSnapshotListener
            runCatching { JsonCodec.fromFirestore(data) }.onSuccess { publish(it) }
        }
    }

    override suspend fun update(command: (FamilyState) -> FamilyState): FamilyState {
        val id = familyId ?: throw DomainException("가족 정보가 아직 없어요")
        val ref = familyRef(id)
        var domainError: DomainException? = null
        val result = db.runTransaction { tx ->
            domainError = null
            val data = tx.get(ref).data ?: throw IllegalStateException("가족 문서가 없어요")
            val cur = JsonCodec.fromFirestore(data)
            try {
                val next = command(cur)
                if (next === cur) {
                    cur
                } else {
                    val saved = next.copy(revision = cur.revision + 1)
                    tx.set(ref, JsonCodec.toFirestore(saved))
                    saved
                }
            } catch (e: DomainException) {
                domainError = e
                cur
            }
        }.await()
        domainError?.let { throw it }
        publish(result)
        return result
    }

    override suspend fun createFamily(parentName: String, childName: String, childLinked: Boolean): FamilyState {
        val ref = db.collection("families").document()
        var code = InviteCodes.random()
        var tries = 0
        while (tries < 5 && db.collection("invites").document(code).get().await().exists()) {
            code = InviteCodes.random()
            tries++
        }
        val s = Defaults.newFamily(ref.id, parentName, childName, code, childLinked, System.currentTimeMillis())
        db.batch()
            .set(ref, JsonCodec.toFirestore(s))
            .set(db.collection("invites").document(code), mapOf("familyId" to ref.id))
            .commit().await()
        attach(ref.id)
        publish(s)
        return s
    }

    override suspend fun findFamilyByInvite(code: String): String? =
        db.collection("invites").document(code.trim()).get().await().getString("familyId")

    override suspend fun putPhoto(submissionId: String, jpeg: ByteArray) {
        val id = familyId ?: return
        familyRef(id).collection("photos").document(submissionId)
            .set(mapOf("jpeg" to Blob.fromBytes(jpeg))).await()
    }

    override suspend fun getPhoto(submissionId: String): ByteArray? {
        val id = familyId ?: return null
        return familyRef(id).collection("photos").document(submissionId).get().await()
            .getBlob("jpeg")?.toBytes()
    }
}

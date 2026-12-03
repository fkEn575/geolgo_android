package com.geolgo.app.infra

import com.geolgo.app.domain.Defaults
import com.geolgo.app.domain.DomainException
import com.geolgo.app.domain.FamilyState
import com.geolgo.app.domain.IClock
import com.geolgo.app.domain.IFamilyStore
import com.geolgo.app.domain.TokenTransaction
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/**
 * [브리지 구현자 ②] 운영 저장소(FirestoreLedgerStore) — Firebase Firestore.
 *   families/{familyId}                      — 가족 상태 문서 하나 (FamilyState)
 *   families/{familyId}/photos/{subId}       — 공부 인증 사진 (JPEG, 1MB 미만)
 *   families/{familyId}/ledgerArchive/{key}  — 보관함으로 옮긴 오래된 거래 원본
 *   families/{familyId}/meta/appIcons        — 자녀 폰 앱 아이콘 (작은 WebP 목록, 1MiB 미만)
 *   invites/{code}                           — 초대 코드 → familyId
 * 모든 변경은 Firestore 트랜잭션: 읽기 → 도메인 규칙 → 쓰기. 두 폰이 동시에 바꾸면 Firestore가 재시도한다.
 *
 * 서버 시각 (FR-BYP-03): 쓸 때마다 `_serverAt = serverTimestamp()` 와 `_clientAt = 기기 시각`을 같이 쓰고,
 * 내가 쓴 스냅샷에서 둘의 차이로 기기 시계의 어긋남을 잰다. 거래 시각은 기기 시각 + 어긋남 = 서버 시각.
 * 자녀가 폰 시간을 바꿔도 24시간 자동 지급·하루 기본 토큰이 앞당겨지지 않는다.
 *
 * 과목 프로젝트용 단순화: 로그인·보안 규칙 없이 테스트 모드로 쓴다 (기준서 §4-6 한계).
 */
class FirestoreFamilyStore(private val installId: String) : IFamilyStore {
    private val db = FirebaseFirestore.getInstance()
    private val _state = MutableStateFlow<FamilyState?>(null)
    private var registration: ListenerRegistration? = null
    private var familyId: String? = null

    @Volatile private var offsetMs = 0L

    override val state: StateFlow<FamilyState?> = _state
    override val backendName = "Firebase"
    override val clock = IClock { System.currentTimeMillis() + offsetMs }

    private fun familyRef(id: String) = db.collection("families").document(id)
    private fun iconsRef(id: String) = familyRef(id).collection("meta").document("appIcons")

    private val _icons = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    override val appIcons: StateFlow<Map<String, ByteArray>> = _icons
    private var iconRegistration: ListenerRegistration? = null

    private fun publish(s: FamilyState) {
        val cur = _state.value
        if (cur == null || cur.familyId != s.familyId || s.revision >= cur.revision) _state.value = s
    }

    /** 내가 쓴 스냅샷에서만 잰다 (다른 폰이 쓴 _clientAt 은 그 폰의 시계라 쓸 수 없다) */
    private fun measureOffset(data: Map<String, Any?>) {
        if (data[WRITER] != installId) return
        val server = (data[SERVER_AT] as? Timestamp)?.toDate()?.time ?: return
        val client = (data[CLIENT_AT] as? Number)?.toLong() ?: return
        offsetMs = server - client
    }

    override fun attach(familyId: String?) {
        if (familyId == this.familyId && registration != null) return
        registration?.remove()
        registration = null
        iconRegistration?.remove()
        iconRegistration = null
        this.familyId = familyId
        _state.value = null
        _icons.value = emptyMap()
        if (familyId == null) return
        iconRegistration = iconsRef(familyId).addSnapshotListener { snap, _ ->
            @Suppress("UNCHECKED_CAST")
            val list = snap?.get("apps") as? List<Map<String, Any?>> ?: return@addSnapshotListener
            _icons.value = list.mapNotNull { m ->
                val p = m["p"] as? String ?: return@mapNotNull null
                val b = (m["i"] as? Blob)?.toBytes() ?: return@mapNotNull null
                p to b
            }.toMap()
        }
        registration = familyRef(familyId).addSnapshotListener { snap, _ ->
            val data = snap?.data ?: return@addSnapshotListener
            if (snap.metadata.hasPendingWrites().not()) measureOffset(data)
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
                    tx.set(ref, JsonCodec.toFirestore(saved) + stamp())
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

    private fun stamp(): Map<String, Any> = mapOf(SERVER_AT to FieldValue.serverTimestamp(), CLIENT_AT to System.currentTimeMillis(), WRITER to installId)

    override suspend fun archiveTransactions(key: String, txs: List<TokenTransaction>) {
        val id = familyId ?: return
        familyRef(id).collection("ledgerArchive").document(key)
            .set(mapOf("transactions" to txs.map { JsonCodec.txToFirestore(it) }), SetOptions.merge()).await()
    }

    override suspend fun createFamily(parentName: String, childName: String, childLinked: Boolean): FamilyState {
        val ref = db.collection("families").document()
        var code = InviteCodes.random()
        var tries = 0
        while (tries < 5 && db.collection("invites").document(code).get().await().exists()) {
            code = InviteCodes.random()
            tries++
        }
        val s = Defaults.newFamily(ref.id, parentName, childName, code, childLinked, clock.now())
        db.batch()
            .set(ref, JsonCodec.toFirestore(s) + stamp())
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

    override suspend fun putAppIcons(icons: Map<String, ByteArray>) {
        val id = familyId ?: return
        val apps = icons.map { (p, b) -> mapOf("p" to p, "i" to Blob.fromBytes(b)) }
        iconsRef(id).set(mapOf("apps" to apps, "at" to System.currentTimeMillis())).await()
    }

    companion object {
        const val SERVER_AT = "_serverAt"
        const val CLIENT_AT = "_clientAt"
        const val WRITER = "_writer"
    }
}

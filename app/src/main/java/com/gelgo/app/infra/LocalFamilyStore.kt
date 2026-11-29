package com.gelgo.app.infra

import android.content.Context
import com.gelgo.app.domain.Defaults
import com.gelgo.app.domain.DomainException
import com.gelgo.app.domain.FamilyState
import com.gelgo.app.domain.IFamilyStore
import com.gelgo.app.domain.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [브리지 구현 쪽 ①] 기기 안 저장 — 앱 내부 파일 family.json.
 * 한 폰에서 보호자/자녀 역할을 바꿔 가며 시연할 때 쓴다. 같은 프로세스 안에서 Mutex로 원자성 보장.
 */
class LocalFamilyStore(context: Context) : IFamilyStore {
    private val dir = context.filesDir
    private val file = File(dir, "family.json")
    private val photoDir = File(dir, "photos").apply { mkdirs() }
    private val mutex = Mutex()
    private val _state = MutableStateFlow<FamilyState?>(null)

    override val state: StateFlow<FamilyState?> = _state
    override val backendName = "기기 안 저장"

    private fun readFile(): FamilyState? =
        runCatching { if (file.exists()) JsonCodec.fromJson(file.readText()) else null }.getOrNull()

    private fun writeFile(s: FamilyState) {
        val tmp = File(dir, "family.json.tmp")
        tmp.writeText(JsonCodec.toJson(s))
        tmp.renameTo(file)
    }

    override fun attach(familyId: String?) {
        _state.value = if (familyId == null) null else readFile()?.takeIf { it.familyId == familyId }
    }

    override suspend fun update(command: (FamilyState) -> FamilyState): FamilyState = mutex.withLock {
        val cur = _state.value ?: throw DomainException("가족 정보가 아직 없어요")
        val next = command(cur)
        if (next === cur) return@withLock cur
        val saved = next.copy(revision = cur.revision + 1)
        withContext(Dispatchers.IO) { writeFile(saved) }
        _state.value = saved
        saved
    }

    override suspend fun createFamily(parentName: String, childName: String, childLinked: Boolean): FamilyState =
        mutex.withLock {
            val s = Defaults.newFamily(newId("fam_"), parentName, childName, InviteCodes.random(), childLinked,
                System.currentTimeMillis())
            withContext(Dispatchers.IO) { writeFile(s) }
            _state.value = s
            s
        }

    override suspend fun findFamilyByInvite(code: String): String? =
        readFile()?.takeIf { it.inviteCode == code }?.familyId

    override suspend fun putPhoto(submissionId: String, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        File(photoDir, "$submissionId.jpg").writeBytes(jpeg)
    }

    override suspend fun getPhoto(submissionId: String): ByteArray? = withContext(Dispatchers.IO) {
        File(photoDir, "$submissionId.jpg").takeIf { it.exists() }?.readBytes()
    }
}

object InviteCodes {
    fun random(): String = (100000..999999).random().toString()
}

package com.example.sms

import android.content.Context
import com.example.data.Member
import com.example.data.SmsLogRecord
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date

/**
 * Offline-first local persistence for Direct SIM SMS history, queue state, and cached member contacts.
 * Allows Super Admin to compose, select society members, and send SIM SMS even with zero internet connectivity.
 */
class LocalSmsStore(context: Context) {

    private val storeDir = File(context.applicationContext.filesDir, "sms_store").apply {
        if (!exists()) mkdirs()
    }
    private val smsHistoryFile = File(storeDir, "sms_history.json")
    private val memberCacheFile = File(storeDir, "cached_members.json")
    private val mutex = Mutex()

    suspend fun loadSmsRecords(): List<SmsLogRecord> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!smsHistoryFile.exists()) return@withContext emptyList()
            runCatching {
                val raw = smsHistoryFile.readText(Charsets.UTF_8)
                if (raw.isBlank()) return@withContext emptyList()
                val arr = JSONArray(raw)
                val list = ArrayList<SmsLogRecord>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val createdMs = obj.optLong("createdAtEpochMs", 0L)
                    val updatedMs = obj.optLong("updatedAtEpochMs", createdMs)
                    list.add(
                        SmsLogRecord(
                            id = obj.optString("smsCode", ""),
                            smsCode = obj.optString("smsCode", ""),
                            batchId = obj.optString("batchId", ""),
                            recipientMemberId = obj.optString("recipientMemberId", ""),
                            recipientMemberCode = obj.optString("recipientMemberCode", ""),
                            recipientName = obj.optString("recipientName", ""),
                            phoneNumber = obj.optString("phoneNumber", ""),
                            subject = obj.optString("subject", ""),
                            message = obj.optString("message", ""),
                            simSlotIndex = obj.optInt("simSlotIndex", 0),
                            simDisplayName = obj.optString("simDisplayName", "ডিফল্ট সিম"),
                            segmentCount = obj.optInt("segmentCount", 1).coerceAtLeast(1),
                            status = obj.optString("status", "PENDING"),
                            errorMessage = obj.optString("errorMessage", ""),
                            attemptCount = obj.optInt("attemptCount", 0),
                            sentDateTime = obj.optString("sentDateTime", ""),
                            sentBy = obj.optString("sentBy", ""),
                            sentByName = obj.optString("sentByName", ""),
                            createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null,
                            updatedAt = if (updatedMs > 0L) Timestamp(Date(updatedMs)) else null,
                            isSyncedToCloud = obj.optBoolean("isSyncedToCloud", false),
                            localCreatedAtMs = createdMs
                        )
                    )
                }
                list.sortedByDescending { it.effectiveSortMillis() }
            }.getOrElse { emptyList() }
        }
    }

    suspend fun upsertSmsRecord(record: SmsLogRecord): List<SmsLogRecord> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readRecordsUnlocked().toMutableList()
            val idx = current.indexOfFirst { it.smsCode == record.smsCode }
            val nowMs = System.currentTimeMillis()
            val prepared = record.copy(
                id = record.smsCode,
                localCreatedAtMs = if (record.localCreatedAtMs > 0L) record.localCreatedAtMs else nowMs,
                createdAt = record.createdAt ?: Timestamp(Date(if (record.localCreatedAtMs > 0L) record.localCreatedAtMs else nowMs)),
                updatedAt = Timestamp(Date(nowMs))
            )
            if (idx >= 0) {
                val existing = current[idx]
                current[idx] = prepared.copy(
                    localCreatedAtMs = if (existing.localCreatedAtMs > 0L) existing.localCreatedAtMs else prepared.localCreatedAtMs,
                    createdAt = existing.createdAt ?: prepared.createdAt
                )
            } else {
                current.add(0, prepared)
            }
            val sorted = current.sortedByDescending { it.effectiveSortMillis() }.take(500)
            writeRecordsUnlocked(sorted)
            sorted
        }
    }

    suspend fun markSynced(smsCode: String): List<SmsLogRecord> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = readRecordsUnlocked().toMutableList()
            val idx = current.indexOfFirst { it.smsCode == smsCode }
            if (idx >= 0) {
                current[idx] = current[idx].copy(isSyncedToCloud = true)
                writeRecordsUnlocked(current)
            }
            current
        }
    }

    suspend fun saveCachedMembers(members: List<Member>) = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val arr = JSONArray()
                members.forEach { m ->
                    val obj = JSONObject().apply {
                        put("id", m.id)
                        put("userId", m.userId)
                        put("memberCode", m.memberCode)
                        put("name", m.name)
                        put("email", m.email)
                        put("phone", m.phone)
                        put("address", m.address)
                        put("role", m.role)
                        put("status", m.status)
                        put("joiningDate", m.joiningDate)
                    }
                    arr.put(obj)
                }
                atomicWrite(memberCacheFile, arr.toString())
            }
        }
    }

    suspend fun loadCachedMembers(): List<Member> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!memberCacheFile.exists()) return@withContext emptyList()
            runCatching {
                val raw = memberCacheFile.readText(Charsets.UTF_8)
                if (raw.isBlank()) return@withContext emptyList()
                val arr = JSONArray(raw)
                val list = ArrayList<Member>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    list.add(
                        Member(
                            id = obj.optString("id", ""),
                            userId = obj.optString("userId", ""),
                            memberCode = obj.optString("memberCode", ""),
                            name = obj.optString("name", ""),
                            email = obj.optString("email", ""),
                            phone = obj.optString("phone", ""),
                            address = obj.optString("address", ""),
                            role = obj.optString("role", "MEMBER"),
                            status = obj.optString("status", "ACTIVE"),
                            joiningDate = obj.optString("joiningDate", "")
                        )
                    )
                }
                list
            }.getOrElse { emptyList() }
        }
    }

    private fun readRecordsUnlocked(): List<SmsLogRecord> {
        if (!smsHistoryFile.exists()) return emptyList()
        return runCatching {
            val raw = smsHistoryFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            val list = ArrayList<SmsLogRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val createdMs = obj.optLong("createdAtEpochMs", 0L)
                val updatedMs = obj.optLong("updatedAtEpochMs", createdMs)
                list.add(
                    SmsLogRecord(
                        id = obj.optString("smsCode", ""),
                        smsCode = obj.optString("smsCode", ""),
                        batchId = obj.optString("batchId", ""),
                        recipientMemberId = obj.optString("recipientMemberId", ""),
                        recipientMemberCode = obj.optString("recipientMemberCode", ""),
                        recipientName = obj.optString("recipientName", ""),
                        phoneNumber = obj.optString("phoneNumber", ""),
                        subject = obj.optString("subject", ""),
                        message = obj.optString("message", ""),
                        simSlotIndex = obj.optInt("simSlotIndex", 0),
                        simDisplayName = obj.optString("simDisplayName", "ডিফল্ট সিম"),
                        segmentCount = obj.optInt("segmentCount", 1).coerceAtLeast(1),
                        status = obj.optString("status", "PENDING"),
                        errorMessage = obj.optString("errorMessage", ""),
                        attemptCount = obj.optInt("attemptCount", 0),
                        sentDateTime = obj.optString("sentDateTime", ""),
                        sentBy = obj.optString("sentBy", ""),
                        sentByName = obj.optString("sentByName", ""),
                        createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null,
                        updatedAt = if (updatedMs > 0L) Timestamp(Date(updatedMs)) else null,
                        isSyncedToCloud = obj.optBoolean("isSyncedToCloud", false),
                        localCreatedAtMs = createdMs
                    )
                )
            }
            list
        }.getOrElse { emptyList() }
    }

    private fun writeRecordsUnlocked(records: List<SmsLogRecord>) {
        val arr = JSONArray()
        records.forEach { rec ->
            val createdMs = rec.effectiveSortMillis()
            val updatedMs = rec.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            val obj = JSONObject().apply {
                put("smsCode", rec.smsCode)
                put("batchId", rec.batchId)
                put("recipientMemberId", rec.recipientMemberId)
                put("recipientMemberCode", rec.recipientMemberCode)
                put("recipientName", rec.recipientName)
                put("phoneNumber", rec.phoneNumber)
                put("subject", rec.subject)
                put("message", rec.message)
                put("simSlotIndex", rec.simSlotIndex)
                put("simDisplayName", rec.simDisplayName)
                put("segmentCount", rec.segmentCount)
                put("status", rec.status)
                put("errorMessage", rec.errorMessage)
                put("attemptCount", rec.attemptCount)
                put("sentDateTime", rec.sentDateTime)
                put("sentBy", rec.sentBy)
                put("sentByName", rec.sentByName)
                put("createdAtEpochMs", createdMs)
                put("updatedAtEpochMs", updatedMs)
                put("isSyncedToCloud", rec.isSyncedToCloud)
            }
            arr.put(obj)
        }
        atomicWrite(smsHistoryFile, arr.toString())
    }

    private fun atomicWrite(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }
}

package com.example

import com.example.data.ClassifiedErrorKind
import com.example.data.GoogleMemberClaimResult
import com.example.data.GoogleMemberMatcher
import com.example.data.Member
import com.example.data.classifyFirestoreError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GoogleMemberMatcherAndErrorTest {

    @Test
    fun normalizeEmail_trimsAndLowercases() {
        assertEquals("member@gmail.com", GoogleMemberMatcher.normalizeEmail("  Member@Gmail.COM  "))
        assertEquals("", GoogleMemberMatcher.normalizeEmail("   "))
    }

    @Test
    fun evaluateCandidates_matchesCaseInsensitiveAndLegacyEmailField() {
        val candidate = Member(
            id = "mem_1",
            memberCode = "BMAS-001",
            name = "রহিম উদ্দিন",
            email = "Rahim.User@gmail.com",
            normalizedEmail = "",
            loginEnabled = true,
            status = "ACTIVE"
        )
        val result = GoogleMemberMatcher.evaluateCandidates(
            uid = "uid_123",
            normalizedEmail = "rahim.user@gmail.com",
            candidates = listOf(candidate)
        )
        assertTrue(result is GoogleMemberClaimResult.Matched)
        val matched = result as GoogleMemberClaimResult.Matched
        assertEquals("mem_1", matched.member.id)
    }

    @Test
    fun evaluateCandidates_skipsSuperAdminAndReturnsNotFound() {
        val adminMember = Member(
            id = "admin_1",
            memberCode = "ADMIN-1",
            email = "admin@gmail.com",
            normalizedEmail = "admin@gmail.com",
            role = "SUPER_ADMIN"
        )
        val result = GoogleMemberMatcher.evaluateCandidates(
            uid = "uid_abc",
            normalizedEmail = "admin@gmail.com",
            candidates = listOf(adminMember)
        )
        assertTrue(result is GoogleMemberClaimResult.NotFound)
    }

    @Test
    fun evaluateCandidates_detectsDuplicateEmailConflict() {
        val m1 = Member(id = "m1", memberCode = "BMAS-1", email = "dup@gmail.com")
        val m2 = Member(id = "m2", memberCode = "BMAS-2", normalizedEmail = "dup@gmail.com")
        val result = GoogleMemberMatcher.evaluateCandidates(
            uid = "uid_x",
            normalizedEmail = "DUP@gmail.com",
            candidates = listOf(m1, m2)
        )
        assertTrue(result is GoogleMemberClaimResult.DuplicateConflict)
    }

    @Test
    fun evaluateCandidates_detectsAlreadyLinkedOtherUidAndDisabledLogin() {
        val otherLinked = Member(
            id = "m1",
            memberCode = "BMAS-10",
            email = "test@gmail.com",
            userId = "old_uid"
        )
        val uidConflict = GoogleMemberMatcher.evaluateCandidates(
            uid = "new_uid",
            normalizedEmail = "test@gmail.com",
            candidates = listOf(otherLinked)
        )
        assertTrue(uidConflict is GoogleMemberClaimResult.AlreadyLinkedToOtherAccount)
        assertEquals("old_uid", (uidConflict as GoogleMemberClaimResult.AlreadyLinkedToOtherAccount).linkedUid)

        val disabledMember = otherLinked.copy(userId = "new_uid", loginEnabled = false)
        val disabledRes = GoogleMemberMatcher.evaluateCandidates(
            uid = "new_uid",
            normalizedEmail = "test@gmail.com",
            candidates = listOf(disabledMember)
        )
        assertTrue(disabledRes is GoogleMemberClaimResult.LoginDisabled)
    }

    @Test
    fun classifyFirestoreError_separatesPermissionVsNetworkVsUnknown() {
        val permErr = classifyFirestoreError(
            RuntimeException("PERMISSION_DENIED: Missing or insufficient permissions.")
        )
        assertEquals(ClassifiedErrorKind.PERMISSION, permErr.kind)
        assertTrue(permErr.userMessageBn.contains("অনুমতি"))

        val ioErr = classifyFirestoreError(IOException("timeout"))
        assertEquals(ClassifiedErrorKind.NETWORK, ioErr.kind)
        assertTrue(ioErr.userMessageBn.contains("নেটওয়ার্ক"))

        val hostErr = classifyFirestoreError(UnknownHostException("firestore.googleapis.com"))
        assertEquals(ClassifiedErrorKind.NETWORK, hostErr.kind)

        val socketErr = classifyFirestoreError(SocketTimeoutException("read timed out"))
        assertEquals(ClassifiedErrorKind.NETWORK, socketErr.kind)

        val unknownErr = classifyFirestoreError(IllegalStateException("সাধারণ ত্রুটি"))
        assertEquals(ClassifiedErrorKind.UNKNOWN, unknownErr.kind)

        val quotaErr = classifyFirestoreError(
            RuntimeException("RESOURCE_EXHAUSTED: Quota limit exceeded. Free daily read units per project exceeded.")
        )
        assertEquals(ClassifiedErrorKind.QUOTA_EXCEEDED, quotaErr.kind)
        assertEquals(
            "সার্ভারে সাময়িক সীমাবদ্ধতার কারণে তথ্য লোড করা যাচ্ছে না। অনুগ্রহ করে কিছুক্ষণ পর আবার চেষ্টা করুন। আপনার পূর্বের লেনদেনের তথ্য নিরাপদে সংরক্ষিত থাকবে।",
            quotaErr.userMessageBn
        )
    }
}

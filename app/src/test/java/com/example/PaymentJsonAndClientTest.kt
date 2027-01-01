package com.example.payment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentJsonAndClientTest {

    @Test
    fun paymentJson_roundTripWithEscapedBengaliAndSpecialChars() {
        val input = linkedMapOf<String, Any?>(
            "amount" to 2500.5,
            "provider" to "BKASH",
            "flowType" to "MANUAL",
            "senderAccount" to "01791052364",
            "note" to "সঞ্চয় জমা \"মাসিক\"\nনতুন লাইন \\ স্ল্যাশ",
            "verified" to true,
            "optionalNull" to null
        )

        val serialized = PaymentJson.serializeObject(input)
        val parsed = PaymentJson.parseObject(serialized)

        assertEquals(2500.5, (parsed["amount"] as Number).toDouble(), 0.001)
        assertEquals("BKASH", parsed["provider"])
        assertEquals("MANUAL", parsed["flowType"])
        assertEquals("01791052364", parsed["senderAccount"])
        assertEquals("সঞ্চয় জমা \"মাসিক\"\nনতুন লাইন \\ স্ল্যাশ", parsed["note"])
        assertEquals(true, parsed["verified"])
        assertTrue(parsed.containsKey("optionalNull"))
        assertEquals(null, parsed["optionalNull"])
    }

    @Test
    fun paymentJson_parsesNestedObjectsAndArrays() {
        val raw = """
            {
              "bkashDirectConfigured": true,
              "sslcommerzConfigured": false,
              "autoGatewayProviders": ["BKASH", "NAGAD", "ROCKET"],
              "meta": {"retry": 2, "mode": "GATEWAY"}
            }
        """.trimIndent()

        val parsed = PaymentJson.parseObject(raw)
        assertEquals(true, parsed["bkashDirectConfigured"])
        assertEquals(false, parsed["sslcommerzConfigured"])
        val providers = parsed["autoGatewayProviders"] as? List<*>
        assertEquals(listOf("BKASH", "NAGAD", "ROCKET"), providers)
        val meta = parsed["meta"] as? Map<*, *>
        assertEquals(2L, meta?.get("retry"))
        assertEquals("GATEWAY", meta?.get("mode"))
    }

    @Test
    fun paymentApiClient_parseInitAndVerifyResultsWorkCleanly() {
        val client = PaymentApiClient(baseUrlProvider = { "https://example.cloudfunctions.net/authApi" })
        assertTrue(client.isConfigured())

        val initMap = PaymentJson.parseObject(
            """
            {
              "mode": "GATEWAY",
              "paymentId": "PAY-2026-0042",
              "status": "PENDING",
              "checkoutUrl": "https://checkout.bkash.com/session/abc",
              "gatewaySessionId": "SES-9911",
              "gatewayProvider": "BKASH",
              "transactionId": "BKX123456",
              "message": "পেমেন্ট গেটওয়ে প্রস্তুত"
            }
            """.trimIndent()
        )
        val initRes = client.parseInitResult(initMap)
        assertEquals("GATEWAY", initRes.mode)
        assertEquals("PAY-2026-0042", initRes.paymentId)
        assertEquals("PENDING", initRes.status)
        assertEquals("https://checkout.bkash.com/session/abc", initRes.checkoutUrl)
        assertEquals("SES-9911", initRes.gatewaySessionId)
        assertEquals("BKASH", initRes.gatewayProvider)
        assertEquals("BKX123456", initRes.transactionId)
        assertEquals("পেমেন্ট গেটওয়ে প্রস্তুত", initRes.message)

        val verifyMap = PaymentJson.parseObject(
            """
            {
              "ok": true,
              "paymentId": "PAY-2026-0042",
              "status": "SUCCESS",
              "alreadyCredited": false,
              "receiptNumber": "RCP-2026-0042",
              "savingsTransactionId": "SAV-2026-0199",
              "amount": 5000.0,
              "newSavingsTotal": 17500.0,
              "message": "পেমেন্ট সফল ও সঞ্চয়ে যুক্ত হয়েছে"
            }
            """.trimIndent()
        )
        val verifyRes = client.parseVerifyResult(verifyMap, fallbackPaymentId = "FALLBACK")
        assertTrue(verifyRes.ok)
        assertFalse(verifyRes.alreadyCredited)
        assertEquals("PAY-2026-0042", verifyRes.paymentId)
        assertEquals("SUCCESS", verifyRes.status)
        assertEquals("RCP-2026-0042", verifyRes.receiptNumber)
        assertEquals("SAV-2026-0199", verifyRes.savingsTransactionId)
        assertEquals(5000.0, verifyRes.amount, 0.01)
        assertEquals(17500.0, verifyRes.newSavingsTotal, 0.01)
    }

    @Test
    fun paymentApiClient_isConfiguredRejectsBlankOrPlainHttpPublicUrls() {
        assertFalse(PaymentApiClient(baseUrlProvider = { "" }).isConfigured())
        assertFalse(PaymentApiClient(baseUrlProvider = { "http://example.com" }).isConfigured())
        assertTrue(PaymentApiClient(baseUrlProvider = { "http://10.0.2.2:5001/proj/us-central1/api" }).isConfigured())
    }
}

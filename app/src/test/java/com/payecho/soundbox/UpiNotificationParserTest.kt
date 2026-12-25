package com.payecho.soundbox

import com.payecho.soundbox.data.AppSettings
import com.payecho.soundbox.data.PaymentDeduplicator
import com.payecho.soundbox.data.UpiNotificationParser
import com.payecho.soundbox.data.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiNotificationParserTest {

    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val phonePe = "com.phonepe.app"
    private val paytm = "net.one97.paytm"
    private val bhim = "in.org.npci.upiapp"
    private val amazon = "in.amazon.mShop.android.shopping"
    private val whatsapp = "com.whatsapp"

    @Test
    fun parsesGooglePayPaidYou() {
        val result = UpiNotificationParser.parse(
            packageName = gpay,
            title = "Rahul Sharma",
            text = "Paid you ₹500",
            bigText = null
        )
        assertNotNull(result)
        assertEquals("Rahul Sharma", result!!.senderName)
        assertEquals(500_00L, result.amountPaise)
        assertEquals("₹500", result.formattedAmount)
    }

    @Test
    fun parsesGooglePayBodyFormatWithPaiseAndCommas() {
        val result = UpiNotificationParser.parse(
            packageName = gpay,
            title = "Payment received",
            text = "You received ₹1,25,000.50 from PRIYA VERMA via UPI",
            bigText = null
        )
        assertNotNull(result)
        assertEquals("Priya Verma", result!!.senderName)
        assertEquals(125000_50L, result.amountPaise)
        assertEquals("₹1,25,000.50", result.formattedAmount)
    }

    @Test
    fun parsesPhonePeReceived() {
        val result = UpiNotificationParser.parse(
            packageName = phonePe,
            title = "Money Received!",
            text = "You have received Rs. 1,500.00 from Amit Kumar in your bank account ending 1234",
            bigText = null
        )
        assertNotNull(result)
        assertEquals("Amit Kumar", result!!.senderName)
        assertEquals(1500_00L, result.amountPaise)
        assertEquals("₹1,500", result.formattedAmount)
    }

    @Test
    fun parsesPaytmReceived() {
        val result = UpiNotificationParser.parse(
            packageName = paytm,
            title = "Received ₹750 from Neha Singh",
            text = "Credited to your bank account via UPI",
            bigText = null
        )
        assertNotNull(result)
        assertEquals("Neha Singh", result!!.senderName)
        assertEquals(750_00L, result.amountPaise)
    }

    @Test
    fun parsesBhimAndAmazonPay() {
        val bhimResult = UpiNotificationParser.parse(
            packageName = bhim,
            title = "BHIM",
            text = "INR 250.25 credited from Suresh Raina via UPI Ref 123456",
            bigText = null
        )
        assertNotNull(bhimResult)
        assertEquals("Suresh Raina", bhimResult!!.senderName)
        assertEquals(250_25L, bhimResult.amountPaise)

        val amazonResult = UpiNotificationParser.parse(
            packageName = amazon,
            title = "Amazon Pay UPI",
            text = "You received ₹99 from Kavita Joshi",
            bigText = null
        )
        assertNotNull(amazonResult)
        assertEquals("Kavita Joshi", amazonResult!!.senderName)
        assertEquals(99_00L, amazonResult.amountPaise)
    }

    @Test
    fun rejectsUnknownSpoofedPackage() {
        val result = UpiNotificationParser.parse(
            packageName = "com.evil.fakesms",
            title = "Rahul Sharma",
            text = "Paid you ₹5000",
            bigText = null
        )
        assertNull(result)
    }

    @Test
    fun rejectsOutgoingFailedRequestsAndPromos() {
        assertNull(
            UpiNotificationParser.parse(gpay, "Rahul Sharma", "You paid ₹500 to Rahul Sharma", null)
        )
        assertNull(
            UpiNotificationParser.parse(phonePe, "Payment Failed", "Received ₹500 failed", null)
        )
        assertNull(
            UpiNotificationParser.parse(paytm, "Payment Request", "Rohit has requested ₹500 from you", null)
        )
        assertNull(
            UpiNotificationParser.parse(gpay, "Cashback!", "You received ₹50 cashback scratch card!", null)
        )
        assertNull(
            UpiNotificationParser.parse(phonePe, "Offer", "You received a ₹200 voucher reward", null)
        )
        assertNull(
            UpiNotificationParser.parse(paytm, "Refund", "Refund initiated for ₹500", null)
        )
    }

    @Test
    fun whatsappIgnoresCasualChatsButAcceptsPayments() {
        assertNull(
            UpiNotificationParser.parse(whatsapp, "Family Group @ Home", "Did you received ₹500?", null)
        )
        assertNull(
            UpiNotificationParser.parse(whatsapp, "Amit", "Hey I received ₹500 yesterday from work", null)
        )
        assertNull(
            UpiNotificationParser.parse(whatsapp, "Amit", "I received ₹500 yesterday", null)
        )
        val valid = UpiNotificationParser.parse(whatsapp, "Rohan", "Rohan paid you ₹300", null)
        assertNotNull(valid)
        assertEquals("Rohan", valid!!.senderName)
        assertEquals(300_00L, valid.amountPaise)
    }

    @Test
    fun buildsSpokenPhrasesInAllLanguages() {
        val parsed = UpiNotificationParser.parse(gpay, "Rahul Sharma", "Paid you ₹500.50", null)!!

        val en = UpiNotificationParser.buildSpokenText(
            parsed,
            AppSettings(voiceLanguage = VoiceLanguage.ENGLISH_IN, speakSenderName = true, speakAppName = true)
        )
        assertEquals("Payment received of 500 rupees and 50 paise from Rahul Sharma on GPay", en)

        val hi = UpiNotificationParser.buildSpokenText(
            parsed,
            AppSettings(voiceLanguage = VoiceLanguage.HINDI, speakSenderName = true, speakAppName = false)
        )
        assertEquals("Rahul Sharma से 500 रुपये और 50 पैसे प्राप्त हुए", hi)

        val hinglish = UpiNotificationParser.buildSpokenText(
            parsed,
            AppSettings(voiceLanguage = VoiceLanguage.HINGLISH, speakSenderName = false, speakAppName = false)
        )
        assertEquals("500 rupees and 50 paise received", hinglish)
    }

    @Test
    fun deduplicatorBlocksRapidDuplicatesAndAllowsLaterPayment() {
        val dedup = PaymentDeduplicator(windowMillis = 30_000L)
        val parsed = UpiNotificationParser.parse(gpay, "Rahul", "Paid you ₹100", null)!!

        assertFalse(dedup.isDuplicate("k1", 1000L, parsed, nowMillis = 10_000L))
        // Exact re-post
        assertTrue(dedup.isDuplicate("k1", 1000L, parsed, nowMillis = 11_000L))
        // Different key, same amount + sender within window
        assertTrue(dedup.isDuplicate("k2", 2000L, parsed, nowMillis = 20_000L))
        // Same payment after window expires is allowed
        assertFalse(dedup.isDuplicate("k3", 45000L, parsed, nowMillis = 45_000L))
    }
}

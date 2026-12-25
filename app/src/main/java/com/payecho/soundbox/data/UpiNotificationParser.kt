package com.payecho.soundbox.data

import java.util.Locale

/**
 * Parses incoming UPI payment notifications strictly for verified received payments.
 *
 * Design principles:
 * - Rejects outgoing/sent/debited, failed, pending, collect/request, OTP, and promo/cashback alerts.
 * - Handles Indian currency formatting (₹, Rs., INR, lakhs/crores comma grouping, paise).
 * - Specially guards chat apps (WhatsApp) so regular chat messages mentioning "₹500" are never spoken.
 * - Zero external network calls or regex backtracking traps.
 */
object UpiNotificationParser {

    // Match currency symbol/prefix followed by a valid numeric amount
    private val AMOUNT_REGEX = Regex(
        """(?:₹|INR\.?|Rs\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Strong positive indicators that money was genuinely received
    private val RECEIVED_INDICATORS = listOf(
        "received",
        "paid you",
        "sent you",
        "credited",
        "deposited",
        "transferred to you",
        "added to your bank",
        "received a payment",
        "payment received",
        "you got",
        "money received",
        "credited to your",
        "प्राप्त हुए",
        "जमा हुए"
    )

    // Reject notifications that are outgoing, failed, pending, requests, or promos
    private val REJECT_PHRASES = listOf(
        "you paid",
        "you sent",
        "sent to ",
        "paid to ",
        "debited",
        "withdrawn",
        "failed",
        "declined",
        "unsuccessful",
        "pending",
        "processing",
        "cancelled",
        "canceled",
        "reversed",
        "has requested",
        "requested ",
        "payment request",
        "collect request",
        "approve request",
        "request from",
        "approve to pay",
        "upi pin",
        "otp",
        "one time password",
        "cashback",
        "scratch card",
        "reward",
        "coupon",
        "voucher",
        "offer",
        "discount",
        "win up to",
        "win upto",
        "assured",
        "refer and earn",
        "referral",
        "loan",
        "emi",
        "bill due",
        "due date",
        "reminder",
        "autopay",
        "mandate",
        "subscription",
        "limit increased",
        "credit card bill",
        "statement generated",
        "balance is",
        "available balance",
        "low balance",
        "expired",
        "refund initiated"
    )

    // Trailing noise tokens to strip from extracted sender names
    private val SENDER_TRAILING_SPLIT = Regex(
        """\s+(?:via|through|using|on|into|in|to|for|from|ref|utr|upi|a/c|acct|account|ending|bank|at|with)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    private val NON_NAME_WORDS = setOf(
        "you", "your", "upi", "payment", "money", "account", "bank", "a/c",
        "rs", "inr", "rupees", "rupee", "credited", "received", "sent", "paid",
        "wallet", "paytm", "phonepe", "google", "gpay", "bhim", "amazon",
        "unknown", "merchant", "bank account", "savings", "checking"
    )

    // Ordered from most specific to most general sender extraction patterns
    private val SENDER_PATTERNS: List<Regex> = listOf(
        // "Rahul Sharma paid you ₹500" / "Rahul sent you Rs. 500"
        Regex("""^([A-Za-z][A-Za-z0-9 .'&-]{1,42}?)\s+(?:has\s+)?(?:paid|sent|transferred)\s+you\b""", RegexOption.IGNORE_CASE),
        // "Payment of ₹500 received from Rahul Sharma" / "Received ₹500 from Rahul"
        Regex("""(?:received|credited|deposited|got)\b[^.\n]{0,45}?\bfrom\s+([A-Za-z][A-Za-z0-9 .'&-]{1,42})""", RegexOption.IGNORE_CASE),
        // "₹500 received from Rahul" / "Rs 500 from Rahul"
        Regex("""(?:₹|INR\.?|Rs\.?)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+(?:received\s+|credited\s+)?from\s+([A-Za-z][A-Za-z0-9 .'&-]{1,42})""", RegexOption.IGNORE_CASE),
        // "from Rahul Sharma" anywhere in body
        Regex("""\bfrom\s+([A-Za-z][A-Za-z0-9 .'&-]{1,42})""", RegexOption.IGNORE_CASE),
        // "by Rahul Sharma" (e.g., "credited by Rahul Sharma" / "payment by Rahul")
        Regex("""\b(?:credited|paid|sent|received)\s+by\s+([A-Za-z][A-Za-z0-9 .'&-]{1,42})""", RegexOption.IGNORE_CASE)
    )

    // Strict WhatsApp Pay guard: ignore regular chat messages mentioning money
    // Real WhatsApp Pay alerts follow system templates without conversational prefixes/questions.
    private val WHATSAPP_PAY_REGEX = Regex(
        """^(?:[A-Za-z][A-Za-z0-9 .'&-]{1,40}\s+(?:paid|sent)\s+you|you\s+received|received|payment\s+received)\s+(?:₹|INR\.?|Rs\.?)\s*[0-9]|^(?:₹|INR\.?|Rs\.?)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+received\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        packageName: String,
        title: String?,
        text: String?,
        bigText: String?,
        subText: String? = null
    ): ParsedPayment? {
        val appInfo = UpiAppRegistry.findByPackage(packageName) ?: return null

        val cleanTitle = title?.trim().orEmpty()
        val body = when {
            !bigText.isNullOrBlank() -> bigText.trim()
            !text.isNullOrBlank() -> text.trim()
            else -> ""
        }

        if (cleanTitle.isBlank() && body.isBlank()) return null

        val combined = listOf(cleanTitle, body, subText?.trim().orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        val normalized = combined.lowercase(Locale.ROOT)
            .replace(Regex("""\s+"""), " ")

        // 1. Reject lockscreen redacted / non-payment notices
        if (normalized.contains("contents hidden") || normalized.contains("sensitive notification")) {
            return null
        }

        // 2. Reject any outgoing / failed / request / promotional text
        if (REJECT_PHRASES.any { normalized.contains(it) }) {
            return null
        }

        // Special guard for WhatsApp so casual chats like "Hey I received ₹500" don't fire
        if (appInfo.isChatApp) {
            if (combined.contains("?")) return null
            if (cleanTitle.contains("@") || body.startsWith("You:") || body.startsWith("Hey ", ignoreCase = true)) {
                return null
            }
            if (!WHATSAPP_PAY_REGEX.containsMatchIn(body) &&
                !WHATSAPP_PAY_REGEX.containsMatchIn(cleanTitle)
            ) return null
        }

        // 3. Require at least one positive "received" signal
        if (RECEIVED_INDICATORS.none { normalized.contains(it) }) {
            return null
        }

        // Special guard against ambiguous bank titles like "Amount credited to..." without "₹"
        val amountMatch = AMOUNT_REGEX.find(combined) ?: return null
        val amountPaise = parseAmountToPaise(amountMatch.groupValues[1]) ?: return null
        if (amountPaise <= 0L || amountPaise > 100_000_000_00L) {
            // Reject 0 or implausibly large values (> ₹10 crore)
            return null
        }

        val senderName = extractSenderName(cleanTitle, body, combined, appInfo)
        val formattedAmount = formatRupees(amountPaise)

        return ParsedPayment(
            packageName = appInfo.packageName,
            appName = appInfo.displayName,
            senderName = senderName,
            amountPaise = amountPaise,
            formattedAmount = formattedAmount
        )
    }

    internal fun parseAmountToPaise(rawNumber: String): Long? {
        val clean = rawNumber.replace(",", "").trim()
        if (clean.isEmpty()) return null
        val parts = clean.split(".")
        if (parts.size > 2) return null
        val rupees = parts[0].toLongOrNull() ?: return null
        val paise = if (parts.size == 2) {
            val p = parts[1].padEnd(2, '0').take(2)
            p.toLongOrNull() ?: return null
        } else {
            0L
        }
        return try {
            Math.addExact(Math.multiplyExact(rupees, 100L), paise)
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun extractSenderName(
        title: String,
        body: String,
        combined: String,
        appInfo: UpiAppInfo
    ): String? {
        val candidates = listOf(title, body, combined.replace(" | ", ". "))
        for (source in candidates) {
            if (source.isBlank()) continue
            for (pattern in SENDER_PATTERNS) {
                val match = pattern.find(source) ?: continue
                val cleaned = sanitizeSenderName(match.groupValues[1], appInfo)
                if (cleaned != null) return cleaned
            }
        }

        // GPay / PhonePe sometimes put ONLY the sender's name as the notification title
        // e.g. title="Rahul Sharma", text="Paid you ₹500"
        if (title.isNotBlank() &&
            !AMOUNT_REGEX.containsMatchIn(title) &&
            !title.equals(appInfo.displayName, ignoreCase = true) &&
            !title.equals(appInfo.shortName, ignoreCase = true) &&
            RECEIVED_INDICATORS.none { title.lowercase(Locale.ROOT).contains(it) }
        ) {
            val fallback = sanitizeSenderName(title, appInfo)
            if (fallback != null) return fallback
        }

        return null
    }

    private fun sanitizeSenderName(raw: String, appInfo: UpiAppInfo): String? {
        var name = raw
            .replace(SENDER_TRAILING_SPLIT, "")
            .replace(Regex("""[|•:,\-–—]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Strip trailing currency tokens or punctuation
        name = name.trim('.', ' ', ',', '-', ':', ';', '!', '"', '\'')

        if (name.length < 2 || name.length > 42) return null
        if (name.any { it == '@' }) return null // VPA handles are ugly to speak verbatim

        val lower = name.lowercase(Locale.ROOT)
        if (lower in NON_NAME_WORDS) return null
        if (lower == appInfo.displayName.lowercase(Locale.ROOT) ||
            lower == appInfo.shortName.lowercase(Locale.ROOT)
        ) return null
        if (lower.startsWith("payment") || lower.startsWith("received") ||
            lower.startsWith("credited") || lower.startsWith("alert") ||
            lower.startsWith("notification") || lower.startsWith("transaction") ||
            lower.startsWith("upi") || lower.startsWith("dear") ||
            lower.startsWith("your ") || lower.startsWith("you ")
        ) return null

        // Format ALL CAPS bank names like "RAHUL SHARMA" -> "Rahul Sharma" for cleaner UI & TTS
        return if (name.length > 3 && name == name.uppercase(Locale.ROOT)) {
            name.lowercase(Locale.ROOT)
                .split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { it.titlecase(Locale.ROOT) }
                }
        } else {
            name
        }
    }

    fun formatRupees(amountPaise: Long): String {
        val rupees = amountPaise / 100
        val paise = (amountPaise % 100).toInt()
        val indianFormatted = formatIndianInteger(rupees)
        return if (paise == 0) {
            "₹$indianFormatted"
        } else {
            "₹$indianFormatted.${paise.toString().padStart(2, '0')}"
        }
    }

    fun formatIndianInteger(value: Long): String {
        val s = value.toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        val rest = s.dropLast(3)
        val grouped = rest.reversed().chunked(2).joinToString(",").reversed()
        return "$grouped,$last3"
    }

    /**
     * Generates a natural spoken phrase for TTS in the user's chosen language.
     */
    fun buildSpokenText(
        parsed: ParsedPayment,
        settings: AppSettings
    ): String {
        val rupees = parsed.amountPaise / 100
        val paise = (parsed.amountPaise % 100).toInt()
        val sender = parsed.senderName?.takeIf { settings.speakSenderName && it.isNotBlank() }
        val app = UpiAppRegistry.findByPackage(parsed.packageName)?.shortName ?: parsed.appName
        val appSuffix = if (settings.speakAppName) {
            when (settings.voiceLanguage) {
                VoiceLanguage.ENGLISH_IN -> " on $app"
                VoiceLanguage.HINDI -> " $app पर"
                VoiceLanguage.HINGLISH -> " $app par"
            }
        } else {
            ""
        }

        val amountEn = amountForSpeechEnglish(rupees, paise)
        val amountHi = amountForSpeechHindi(rupees, paise)

        return when (settings.voiceLanguage) {
            VoiceLanguage.ENGLISH_IN -> {
                if (sender != null) {
                    "Payment received of $amountEn from $sender$appSuffix"
                } else {
                    "Received $amountEn$appSuffix"
                }
            }
            VoiceLanguage.HINDI -> {
                if (sender != null) {
                    "$sender से $amountHi प्राप्त हुए$appSuffix"
                } else {
                    "$amountHi प्राप्त हुए$appSuffix"
                }
            }
            VoiceLanguage.HINGLISH -> {
                if (sender != null) {
                    "$sender se $amountEn received$appSuffix"
                } else {
                    "$amountEn received$appSuffix"
                }
            }
        }
    }

    private fun amountForSpeechEnglish(rupees: Long, paise: Int): String {
        val rupeeUnit = if (rupees == 1L) "rupee" else "rupees"
        val paiseUnit = if (paise == 1) "paisa" else "paise"
        return when {
            rupees > 0L && paise > 0 -> "$rupees $rupeeUnit and $paise $paiseUnit"
            rupees > 0L -> "$rupees $rupeeUnit"
            else -> "$paise $paiseUnit"
        }
    }

    private fun amountForSpeechHindi(rupees: Long, paise: Int): String {
        return when {
            rupees > 0L && paise > 0 -> "$rupees रुपये और $paise पैसे"
            rupees > 0L -> "$rupees रुपये"
            else -> "$paise पैसे"
        }
    }
}

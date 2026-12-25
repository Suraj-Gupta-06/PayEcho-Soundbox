package com.payecho.soundbox.data

import java.util.Locale

/**
 * Prevents duplicate announcements when UPI apps re-post, update, or summarize
 * the same payment notification within a short window.
 */
class PaymentDeduplicator(
    private val windowMillis: Long = 45_000L,
    private val maxEntries: Int = 128
) {
    private val seenByNotificationKey = LinkedHashMap<String, Long>()
    private val seenByFingerprint = LinkedHashMap<String, Long>()

    @Synchronized
    fun isDuplicate(
        notificationKey: String,
        postTimeMillis: Long,
        parsed: ParsedPayment,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        prune(nowMillis)

        val keyToken = "$notificationKey|$postTimeMillis|${parsed.amountPaise}"
        if (seenByNotificationKey.containsKey(keyToken)) {
            return true
        }

        val senderKey = parsed.senderName
            ?.lowercase(Locale.ROOT)
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            .orEmpty()
        val fingerprint = "${parsed.packageName}|${parsed.amountPaise}|$senderKey"
        val lastSeen = seenByFingerprint[fingerprint]
        if (lastSeen != null && (nowMillis - lastSeen) in 0..windowMillis) {
            return true
        }

        seenByNotificationKey[keyToken] = nowMillis
        seenByFingerprint[fingerprint] = nowMillis
        trimSize(seenByNotificationKey)
        trimSize(seenByFingerprint)
        return false
    }

    @Synchronized
    fun clear() {
        seenByNotificationKey.clear()
        seenByFingerprint.clear()
    }

    private fun prune(nowMillis: Long) {
        val cutoff = nowMillis - windowMillis
        seenByNotificationKey.entries.removeIf { it.value < cutoff }
        seenByFingerprint.entries.removeIf { it.value < cutoff }
    }

    private fun trimSize(map: LinkedHashMap<String, Long>) {
        while (map.size > maxEntries) {
            val oldest = map.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            } else {
                break
            }
        }
    }
}

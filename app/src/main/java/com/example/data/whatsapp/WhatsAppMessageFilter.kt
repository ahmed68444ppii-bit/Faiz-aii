package com.example.data.whatsapp

import java.util.concurrent.ConcurrentHashMap

private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u00A0]")
private val TRAILING_COUNT_REGEX = Regex("\\s*\\([0-9٠-٩]+\\s+[^)]+\\)$")
private val SUMMARY_MESSAGE_REGEX = Regex(
    "^[0-9٠-٩]+\\s+(new messages|messages from [0-9٠-٩]+ chats|رسائل جديدة|رسالة جديدة|رسالتان جديدتان)$",
    RegexOption.IGNORE_CASE
)
private val MEDIA_ONLY_REGEX = Regex(
    "^(?:[\\p{So}\\p{Sk}\\s]*)(photo|image|video|voice message|audio|sticker|gif|document|location|contact card|صورة|فيديو|رسالة صوتية|مقطع صوتي|ملصق|مستند|موقع|جهة اتصال)$",
    RegexOption.IGNORE_CASE
)

private val SELF_SENDER_NAMES = setOf("you", "أنت", "انت", "أنا", "انا", "me")

private val IGNORED_SYSTEM_SNIPPETS = listOf(
    "checking for new messages",
    "جاري التحقق من وجود رسائل",
    "incoming voice call",
    "incoming video call",
    "مكالمة صوتية واردة",
    "مكالمة فيديو واردة",
    "missed voice call",
    "missed video call",
    "مكالمة فائتة",
    "ongoing voice call",
    "ongoing video call",
    "backup in progress",
    "جاري النسخ الاحتياطي",
    "whatsapp web is currently active",
    "واتساب ويب نشط",
    "waiting for this message",
    "في انتظار هذه الرسالة",
    "this message was deleted",
    "تم حذف هذه الرسالة",
    "you deleted this message",
    "لقد حذفت هذه الرسالة",
    "this message was edited",
    "تم تعديل هذه الرسالة",
    "end-to-end encrypted",
    "مشفرة تماماً بين الطرفين",
    "security code changed",
    "تغير رمز الأمان",
    "reacted ",
    "تفاعل بـ",
    "تفاعلت بـ",
    "recording audio",
    "يسجل مقطعاً صوتياً",
    "typing...",
    "يكتب الآن",
    "جاري الكتابة"
)

/**
 * Pure filtering, normalization, and deduplication logic for incoming WhatsApp notifications.
 * Prevents spam replies to dots/punctuation, media labels, self-echoes, stale reconnect dumps,
 * and repeated notification updates.
 */
object WhatsAppMessageFilter {

    const val EXACT_DUP_WINDOW_MS = 90_000L
    const val BURST_DEBOUNCE_MS = 1_400L
    const val MAX_BURST_WAIT_MS = 4_000L
    const val MIN_REPLY_INTERVAL_MS = 3_500L
    const val STALE_CLOCK_TOLERANCE_MS = 3_000L

    fun stripInvisibleAndTrim(raw: String): String {
        return raw.replace(INVISIBLE_CHARS_REGEX, "").trim()
    }

    fun cleanSenderName(raw: String): String {
        return stripInvisibleAndTrim(raw).replace(TRAILING_COUNT_REGEX, "").trim()
    }

    fun isSelfSender(sender: String, selfDisplayName: String = ""): Boolean {
        val cleaned = stripInvisibleAndTrim(sender).lowercase()
        if (cleaned.isEmpty()) return false
        if (cleaned in SELF_SENDER_NAMES) return true
        val selfClean = stripInvisibleAndTrim(selfDisplayName).lowercase()
        return selfClean.isNotEmpty() && cleaned == selfClean
    }

    fun isSystemNoise(value: String): Boolean {
        val cleaned = stripInvisibleAndTrim(value)
        if (cleaned.isEmpty()) return true
        val lower = cleaned.lowercase()
        return SUMMARY_MESSAGE_REGEX.matches(lower) ||
            MEDIA_ONLY_REGEX.matches(lower) ||
            IGNORED_SYSTEM_SNIPPETS.any { lower.contains(it) }
    }

    /**
     * Returns false for dots (".", "..", "..."), punctuation, emojis only,
     * single isolated characters, or pure filler noise that should never trigger an AI reply.
     */
    fun isMeaningfulText(raw: String): Boolean {
        val cleaned = stripInvisibleAndTrim(raw)
        if (cleaned.isEmpty()) return false
        if (isSystemNoise(cleaned)) return false

        val alnumChars = cleaned.filter { it.isLetterOrDigit() }
        if (alnumChars.length < 2) return false

        // Reject repeated identical letters like "ااا" or "سسس" (allow numeric choices like "11")
        val allLetters = alnumChars.all { it.isLetter() }
        if (allLetters && alnumChars.toSet().size < 2) return false

        return true
    }

    /**
     * Combines rapid consecutive messages from the same customer into a single prompt,
     * removing exact duplicate lines so Gemini sends one concise, on-topic reply.
     */
    fun combineBurstMessages(messages: List<String>): String {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<String>(messages.size)
        for (raw in messages) {
            val cleaned = stripInvisibleAndTrim(raw)
            if (cleaned.isEmpty()) continue
            val key = cleaned.lowercase()
            if (seen.add(key)) {
                result.add(cleaned)
            }
        }
        return result.joinToString("\n")
    }

    fun isEchoOfLastReply(incomingText: String, lastSentReply: String?): Boolean {
        if (lastSentReply.isNullOrBlank()) return false
        val a = stripInvisibleAndTrim(incomingText).lowercase()
        val b = stripInvisibleAndTrim(lastSentReply).lowercase()
        return a.isNotEmpty() && a == b
    }

    fun isStaleNotification(messageTimeMs: Long, listenerConnectedAtMs: Long): Boolean {
        if (messageTimeMs <= 0L || listenerConnectedAtMs <= 0L) return false
        return messageTimeMs < (listenerConnectedAtMs - STALE_CLOCK_TOLERANCE_MS)
    }

    fun shouldAcceptAndRecordExactDup(
        recentMap: ConcurrentHashMap<String, Long>,
        dedupKey: String,
        nowMs: Long,
        windowMs: Long = EXACT_DUP_WINDOW_MS
    ): Boolean {
        val prev = recentMap[dedupKey]
        if (prev != null && (nowMs - prev) < windowMs) {
            return false
        }
        recentMap[dedupKey] = nowMs
        return true
    }
}

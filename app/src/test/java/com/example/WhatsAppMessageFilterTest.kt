package com.example.data.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class WhatsAppMessageFilterTest {

    @Test
    fun ignoresDotsPunctuationEmojisAndSingleChars() {
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("."))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText(".."))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("..."))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("؟"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("!!"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("😀👍"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("ا"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("اااا"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("   \u200F . \u200E "))
    }

    @Test
    fun ignoresMediaLabelsAndSystemNoise() {
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("📷 صورة"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("Photo"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("رسالة صوتية"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("3 new messages"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("٣ رسائل جديدة"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("تم حذف هذه الرسالة"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("في انتظار هذه الرسالة"))
        assertFalse(WhatsAppMessageFilter.isMeaningfulText("يكتب الآن"))
    }

    @Test
    fun acceptsRealShortAndLongMessages() {
        assertTrue(WhatsAppMessageFilter.isMeaningfulText("هلا"))
        assertTrue(WhatsAppMessageFilter.isMeaningfulText("كم"))
        assertTrue(WhatsAppMessageFilter.isMeaningfulText("أريد أحمد"))
        assertTrue(WhatsAppMessageFilter.isMeaningfulText("السلام عليكم كم السعر"))
        assertTrue(WhatsAppMessageFilter.isMeaningfulText("ok"))
        assertTrue(WhatsAppMessageFilter.isMeaningfulText("12"))
    }

    @Test
    fun detectsSelfSenderAndReplyEcho() {
        assertTrue(WhatsAppMessageFilter.isSelfSender("You"))
        assertTrue(WhatsAppMessageFilter.isSelfSender("أنت"))
        assertTrue(WhatsAppMessageFilter.isSelfSender("Ahmed", selfDisplayName = "ahmed"))
        assertFalse(WhatsAppMessageFilter.isSelfSender("محمد", selfDisplayName = "أحمد"))

        assertTrue(WhatsAppMessageFilter.isEchoOfLastReply("أهلاً بك!", "أهلاً بك!"))
        assertFalse(WhatsAppMessageFilter.isEchoOfLastReply("كم السعر؟", "أهلاً بك!"))
    }

    @Test
    fun combinesBurstMessagesAndRemovesDuplicateLines() {
        val combined = WhatsAppMessageFilter.combineBurstMessages(
            listOf("سلام", "سلام", "كم سعر الباقة", "المتوسطة؟")
        )
        assertEquals("سلام\nكم سعر الباقة\nالمتوسطة؟", combined)
    }

    @Test
    fun rejectsStaleNotificationsAndExactDuplicates() {
        val connectedAt = 100_000L
        assertTrue(WhatsAppMessageFilter.isStaleNotification(connectedAt - 10_000L, connectedAt))
        assertFalse(WhatsAppMessageFilter.isStaleNotification(connectedAt - 1_000L, connectedAt))
        assertFalse(WhatsAppMessageFilter.isStaleNotification(connectedAt + 5_000L, connectedAt))

        val map = ConcurrentHashMap<String, Long>()
        assertTrue(WhatsAppMessageFilter.shouldAcceptAndRecordExactDup(map, "k1", 10_000L))
        assertFalse(WhatsAppMessageFilter.shouldAcceptAndRecordExactDup(map, "k1", 25_000L))
        assertTrue(WhatsAppMessageFilter.shouldAcceptAndRecordExactDup(map, "k1", 110_000L))
    }
}

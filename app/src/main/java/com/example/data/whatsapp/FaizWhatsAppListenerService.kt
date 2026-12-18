package com.example.data.whatsapp

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.R
import com.example.auth.configureAppCheck
import com.example.data.ai.FaizAiEngine
import com.example.data.model.AssistantSettings
import com.example.data.model.BusinessProfile
import com.example.data.model.ChatMessage
import com.example.data.model.ComplaintPriority
import com.example.data.model.DeliveryStatus
import com.example.data.model.KnowledgeItem
import com.example.data.model.LogEventType
import com.example.data.model.LogStatus
import com.example.data.model.MessageDirection
import com.example.data.model.SenderType
import com.example.data.repository.FaizRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "FaizWaListener"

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
    "new messages",
    "رسائل جديدة",
    "whatsapp web is currently active",
    "واتساب ويب نشط"
)

private data class ExtractedMessage(
    val senderName: String,
    val text: String,
    val isGroup: Boolean
)

class FaizWhatsAppListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val aiEngine by lazy { FaizAiEngine() }
    private val recentProcessedKeys = ConcurrentHashMap<String, Long>()
    private val lastSenderReplyAt = ConcurrentHashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        DirectWhatsAppPrefs.refresh(applicationContext)
        ensureFirebaseReady()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "WhatsApp notification listener connected")
        DirectWhatsAppPrefs.setServiceBound(applicationContext, true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.i(TAG, "WhatsApp notification listener disconnected")
        DirectWhatsAppPrefs.setServiceBound(applicationContext, false)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return

        val config = DirectWhatsAppPrefs.refresh(applicationContext)
        if (!config.autoReplyEnabled) return
        val isPersonal = pkg == PKG_WHATSAPP_PERSONAL && config.replyWhatsAppPersonal
        val isBusiness = pkg == PKG_WHATSAPP_BUSINESS && config.replyWhatsAppBusiness
        if (!isPersonal && !isBusiness) return

        val notification = sbn.notification ?: return
        // Skip summaries, ongoing calls, and background sync notices
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val replyAction = findReplyAction(notification) ?: return
        val extracted = extractMessage(notification) ?: return
        if (extracted.isGroup && config.ignoreGroups) return

        val textTrimmed = extracted.text.trim()
        val senderTrimmed = extracted.senderName.trim()
        if (textTrimmed.isBlank() || senderTrimmed.isBlank()) return
        if (isSystemNoise(textTrimmed) || isSystemNoise(senderTrimmed)) return

        val now = System.currentTimeMillis()
        cleanupCaches(now)

        // Prevent duplicate processing when WhatsApp re-posts stacked notifications
        val dedupBucket = sbn.postTime / 10_000L
        val dedupKey = "$pkg|$senderTrimmed|$textTrimmed|$dedupBucket"
        if (recentProcessedKeys.putIfAbsent(dedupKey, now) != null) {
            return
        }

        // Apply per-sender cooldown
        val senderKey = "$pkg|$senderTrimmed"
        val lastAt = lastSenderReplyAt[senderKey] ?: 0L
        val cooldownMs = config.cooldownSeconds * 1000L
        if (cooldownMs > 0 && (now - lastAt) < cooldownMs) {
            return
        }
        lastSenderReplyAt[senderKey] = now

        serviceScope.launch {
            handleIncomingMessage(
                pkg = pkg,
                senderName = senderTrimmed,
                incomingText = textTrimmed,
                replyAction = replyAction
            )
        }
    }

    private fun ensureFirebaseReady(): Boolean {
        return try {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            configureAppCheck(applicationContext, null)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase initialization failed in listener service", t)
            DirectWhatsAppPrefs.recordError(applicationContext, "تعذر تهيئة خدمات السحابة: ${t.localizedMessage}")
            false
        }
    }

    private suspend fun handleIncomingMessage(
        pkg: String,
        senderName: String,
        incomingText: String,
        replyAction: Notification.Action
    ) {
        if (!ensureFirebaseReady()) return

        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (currentUser == null) {
            DirectWhatsAppPrefs.recordError(
                applicationContext,
                "يرجى فتح تطبيق FAIZ AI وتسجيل الدخول بحساب Google لتفعيل الرد بالذكاء الاصطناعي."
            )
            return
        }

        val userId = currentUser.uid
        val db = try {
            FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
        } catch (t: Throwable) {
            DirectWhatsAppPrefs.recordError(applicationContext, "تعذر الاتصال بقاعدة البيانات: ${t.localizedMessage}")
            return
        }
        val repository = FaizRepository(db)
        val userRef = db.collection("users").document(userId)

        try {
            // Check per-user settings and excluded numbers
            val settingsSnap = userRef.collection("assistantSettings").document("main").get().await()
            val settings = if (settingsSnap.exists()) {
                settingsSnap.toObject(AssistantSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: AssistantSettings()
            } else {
                AssistantSettings()
            }

            if (!settings.autoReplyEnabled) {
                return
            }

            val normalizedPhone = normalizeSenderKey(senderName)
            val excludedTokens = settings.excludedNumbers
                .split(",", "،", "\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (excludedTokens.any { token ->
                    val cleanToken = token.replace(Regex("[^0-9]"), "")
                    val cleanSender = senderName.replace(Regex("[^0-9]"), "")
                    senderName.equals(token, ignoreCase = true) ||
                        (cleanToken.length >= 4 && cleanSender.contains(cleanToken))
                }
            ) {
                return
            }

            // Record incoming WhatsApp message
            val customerIdResult = repository.recordMessageAndCustomer(
                userId = userId,
                phoneNumber = normalizedPhone,
                displayName = senderName,
                text = incomingText,
                direction = MessageDirection.INCOMING,
                senderType = SenderType.CUSTOMER,
                deliveryStatus = DeliveryStatus.RECEIVED
            )
            val customerId = customerIdResult.getOrNull() ?: normalizedPhone

            // Check if customer has AI paused individually
            val customerSnap = userRef.collection("customers").document(customerId).get().await()
            val aiPausedForCustomer = customerSnap.getBoolean("aiPaused") == true

            // Automatically detect & record WhatsApp customer complaints
            var complaintLogged = false
            if (aiEngine.isComplaintKeyword(incomingText)) {
                repository.createComplaint(
                    userId = userId,
                    phoneNumber = normalizedPhone,
                    customerName = senderName,
                    subject = incomingText.take(80),
                    messageText = incomingText,
                    category = aiEngine.inferComplaintCategory(incomingText),
                    priority = ComplaintPriority.HIGH,
                    source = "WHATSAPP"
                ).onSuccess { complaintLogged = true }
            }

            if (aiPausedForCustomer) {
                return
            }

            // Load Business Profile, Knowledge Base, and recent chat history
            val bpSnap = userRef.collection("businessProfile").document("main").get().await()
            val businessProfile = if (bpSnap.exists()) {
                bpSnap.toObject(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }

            val kbSnap = userRef.collection("knowledgeItems").get().await()
            val knowledgeItems = kbSnap.toObjects(
                KnowledgeItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            val historySnap = userRef.collection("customers").document(customerId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(12)
                .get()
                .await()
            val history = historySnap.toObjects(
                ChatMessage::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).reversed().dropLast(1) // Drop the just-inserted incoming message

            val aiOutput = aiEngine.generateCustomerReply(
                incomingMessage = incomingText,
                history = history,
                businessProfile = businessProfile,
                knowledgeItems = knowledgeItems,
                settings = settings,
                customerName = senderName
            )

            if (aiOutput.complaintDetected && !complaintLogged) {
                repository.createComplaint(
                    userId = userId,
                    phoneNumber = normalizedPhone,
                    customerName = senderName,
                    subject = incomingText.take(80),
                    messageText = incomingText,
                    category = aiOutput.suggestedComplaintCategory,
                    priority = ComplaintPriority.HIGH,
                    source = "WHATSAPP"
                ).onSuccess { complaintLogged = true }
            }

            val sent = sendDirectReply(replyAction, aiOutput.replyText)
            if (sent) {
                DirectWhatsAppPrefs.recordReplySuccess(
                    context = applicationContext,
                    senderName = senderName,
                    replyPreview = aiOutput.replyText
                )
            } else {
                DirectWhatsAppPrefs.recordError(
                    applicationContext,
                    "تعذر إرسال الرد عبر إشعار واتساب للمرسل: $senderName"
                )
            }

            repository.recordMessageAndCustomer(
                userId = userId,
                phoneNumber = normalizedPhone,
                displayName = senderName,
                text = aiOutput.replyText,
                direction = MessageDirection.OUTGOING,
                senderType = SenderType.AI,
                deliveryStatus = if (sent) DeliveryStatus.SENT else DeliveryStatus.FAILED,
                whatsappMessageId = if (sent) "direct_$pkg" else "",
                errorMessage = if (sent) "" else "فشل إرسال الرد عبر Notification RemoteInput",
                needsHuman = aiOutput.shouldHandoffToHuman || complaintLogged
            )

            repository.logActivity(
                userId = userId,
                eventType = if (aiOutput.shouldHandoffToHuman) LogEventType.HANDOFF else LogEventType.AI_REPLY,
                title = if (sent) "رد مباشر على واتساب: $senderName" else "فشل إرسال رد مباشر: $senderName",
                details = "النموذج: ${aiOutput.modelUsed}",
                status = if (sent) LogStatus.SUCCESS else LogStatus.ERROR
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error handling incoming WhatsApp notification", e)
            val errMsg = e.localizedMessage ?: "خطأ غير متوقع أثناء الرد التلقائي"
            DirectWhatsAppPrefs.recordError(applicationContext, errMsg)
            runCatching {
                repository.logActivity(
                    userId = userId,
                    eventType = LogEventType.ERROR,
                    title = "خطأ في الرد التلقائي المباشر",
                    details = errMsg,
                    status = LogStatus.ERROR
                )
            }
        }
    }

    private fun findReplyAction(notification: Notification): Notification.Action? {
        val primaryActions = notification.actions
        if (primaryActions != null) {
            for (action in primaryActions) {
                if (action?.remoteInputs?.isNotEmpty() == true && action.actionIntent != null) {
                    return action
                }
            }
        }
        val wearableActions = Notification.WearableExtender(notification).actions
        for (action in wearableActions) {
            if (action?.remoteInputs?.isNotEmpty() == true && action.actionIntent != null) {
                return action
            }
        }
        return null
    }

    private fun sendDirectReply(action: Notification.Action, replyText: String): Boolean {
        val remoteInputs = action.remoteInputs ?: return false
        val pendingIntent = action.actionIntent ?: return false
        return try {
            val replyIntent = Intent()
            val bundle = Bundle()
            for (remoteInput in remoteInputs) {
                bundle.putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(remoteInputs, replyIntent, bundle)
            pendingIntent.send(applicationContext, 0, replyIntent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dispatch RemoteInput reply", e)
            false
        }
    }

    private fun extractMessage(notification: Notification): ExtractedMessage? {
        val extras = notification.extras ?: return null
        val isGroupExtra = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        // Prefer MessagingStyle last message when available
        val messagesArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        if (messagesArray != null && messagesArray.isNotEmpty()) {
            val lastBundle = messagesArray.lastOrNull() as? Bundle
            val msgText = lastBundle?.getCharSequence("text")?.toString()?.trim().orEmpty()
            val msgSender = lastBundle?.getCharSequence("sender")?.toString()?.trim().orEmpty()
            if (msgText.isNotBlank()) {
                val isGroup = isGroupExtra || !conversationTitle.isNullOrBlank()
                val sender = when {
                    msgSender.isNotBlank() && !isGroup -> msgSender
                    rawTitle.isNotBlank() -> rawTitle
                    else -> conversationTitle.orEmpty()
                }
                if (sender.isNotBlank()) {
                    return ExtractedMessage(senderName = sender, text = msgText, isGroup = isGroup)
                }
            }
        }

        if (rawTitle.isBlank() || rawText.isBlank()) return null

        // Heuristic: WhatsApp formats group titles as "Group Name: Sender" or "Group (X messages): Sender"
        val looksLikeGroup = isGroupExtra ||
            !conversationTitle.isNullOrBlank() ||
            (rawTitle.contains(": ") && !rawTitle.startsWith("+"))

        return ExtractedMessage(
            senderName = rawTitle.replace(Regex("\\s*\\(\\d+\\s+[^)]+\\)$"), "").trim(),
            text = rawText,
            isGroup = looksLikeGroup
        )
    }

    private fun isSystemNoise(value: String): Boolean {
        val lower = value.lowercase()
        return IGNORED_SYSTEM_SNIPPETS.any { lower.contains(it) }
    }

    private fun normalizeSenderKey(senderName: String): String {
        val digits = senderName.replace(Regex("[^0-9+]"), "")
        return if (digits.count { it.isDigit() } >= 6) {
            digits.take(32)
        } else {
            // Firestore doc IDs only allow [a-zA-Z0-9_-]
            val safe = senderName.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            if (safe.length >= 3) {
                safe.take(32)
            } else {
                val hash = (senderName.hashCode().toLong() and 0xffffffffL).toString(16)
                "wa_$hash"
            }
        }
    }

    private fun cleanupCaches(now: Long) {
        if (recentProcessedKeys.size > 150) {
            recentProcessedKeys.entries.removeIf { now - it.value > 120_000L }
        }
        if (lastSenderReplyAt.size > 150) {
            lastSenderReplyAt.entries.removeIf { now - it.value > 300_000L }
        }
    }
}

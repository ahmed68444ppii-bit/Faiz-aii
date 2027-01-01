package com.example.data.whatsapp

import android.app.Notification
import android.app.Person
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.R
import com.example.auth.configureAppCheck
import com.example.data.ai.FaizAiEngine
import com.example.data.model.AssistantSettings
import com.example.data.model.BusinessProfile
import com.example.data.model.ChatMessage
import com.example.data.model.ComplaintCategory
import com.example.data.model.ComplaintPriority
import com.example.data.model.CustomerStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.KnowledgeItem
import com.example.data.model.LinkedDeviceStatus
import com.example.data.model.LogEventType
import com.example.data.model.LogStatus
import com.example.data.model.MessageDirection
import com.example.data.model.OrderItemType
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.SenderType
import com.example.data.model.ServiceItem
import com.example.data.model.SubscriptionPlan
import com.example.data.repository.CommerceRepository
import com.example.data.repository.FaizRepository
import com.example.data.util.BusinessCommerceUtils
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "FaizWaListener"
private const val MAX_MEMORY_HISTORY_ITEMS = 12
private const val WAKE_LOCK_TIMEOUT_MS = 25_000L

private data class ExtractedMessage(
    val senderName: String,
    val text: String,
    val isGroup: Boolean,
    val messageTimeMs: Long
)

private class PendingBurst(
    val pkg: String,
    var senderName: String,
    var replyAction: Notification.Action,
    val firstQueuedAtMs: Long,
    var latestMessageTimeMs: Long,
    val messages: MutableList<String> = mutableListOf(),
    var flushJob: Job? = null
)

class FaizWhatsAppListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val aiEngine by lazy { FaizAiEngine() }

    @Volatile private var listenerConnectedAtMs: Long = System.currentTimeMillis()

    // Deduplicate identical (pkg, sender, text) echoes over a 90s window
    private val recentMessageTimestamps = ConcurrentHashMap<String, Long>()
    // Track newest WhatsApp message timestamp already replied to per sender
    private val lastRepliedMsgTimeMs = ConcurrentHashMap<String, Long>()
    // Track last reply wall-clock time per sender to enforce humane pacing
    private val lastRepliedWallClockMs = ConcurrentHashMap<String, Long>()
    // Track last sent reply text per sender to suppress self-echo notifications
    private val lastSentReplyBySender = ConcurrentHashMap<String, String>()
    // Pending rapid-message burst buffers keyed by "$pkg|$senderKey"
    private val pendingBursts = ConcurrentHashMap<String, PendingBurst>()
    private val burstLock = Any()
    // Serialize reply execution per sender so replies never race out of order
    private val senderMutexes = ConcurrentHashMap<String, Mutex>()
    // Fast in-memory conversation memory so replies never wait for Firestore reads
    private val memoryHistory = ConcurrentHashMap<String, ArrayDeque<ChatMessage>>()

    // Live cached workspace context hydrated by Firestore snapshot listeners (~0ms reply latency)
    @Volatile private var cachedUserId: String? = null
    @Volatile private var cachedBusinessProfile: BusinessProfile? = null
    @Volatile private var cachedKnowledgeItems: List<KnowledgeItem> = emptyList()
    @Volatile private var cachedServices: List<ServiceItem> = emptyList()
    @Volatile private var cachedSubscriptions: List<SubscriptionPlan> = emptyList()
    @Volatile private var cachedPaymentMethods: List<PaymentMethodConfig> = emptyList()
    @Volatile private var cachedSettings: AssistantSettings = AssistantSettings()
    @Volatile private var cachedLinkedDeviceConnected: Boolean = false
    // Only customers MANUALLY paused by the owner (status == PAUSED && aiPaused == true)
    private val manuallyPausedCustomerIds = ConcurrentHashMap.newKeySet<String>()
    private val activeListeners = mutableListOf<ListenerRegistration>()

    override fun onCreate() {
        super.onCreate()
        listenerConnectedAtMs = System.currentTimeMillis()
        DirectWhatsAppPrefs.refresh(applicationContext)
        ensureFirebaseReady()
        attachWorkspaceListenersIfNeeded()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        listenerConnectedAtMs = System.currentTimeMillis()
        Log.i(TAG, "WhatsApp notification listener connected")
        DirectWhatsAppPrefs.setServiceBound(applicationContext, true)
        ensureFirebaseReady()
        attachWorkspaceListenersIfNeeded()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "WhatsApp notification listener disconnected; requesting rebind")
        DirectWhatsAppPrefs.setServiceBound(applicationContext, false)
        runCatching {
            requestRebind(ComponentName(applicationContext, FaizWhatsAppListenerService::class.java))
        }.onFailure { err ->
            Log.w(TAG, "requestRebind on disconnect failed", err)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        synchronized(burstLock) {
            pendingBursts.values.forEach { it.flushJob?.cancel() }
            pendingBursts.clear()
        }
        detachWorkspaceListeners()
        serviceScope.cancel()
    }

    @Synchronized
    private fun detachWorkspaceListeners() {
        activeListeners.forEach { reg -> runCatching { reg.remove() } }
        activeListeners.clear()
        cachedUserId = null
        cachedLinkedDeviceConnected = false
    }

    @Synchronized
    private fun attachWorkspaceListenersIfNeeded() {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        val uid = currentUser.uid
        if (cachedUserId == uid && activeListeners.isNotEmpty()) return

        detachWorkspaceListeners()
        cachedUserId = uid
        val db = runCatching {
            FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
        }.getOrNull() ?: return
        val userRef = db.collection("users").document(uid)

        activeListeners += userRef.collection("assistantSettings").document("main")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Settings cache listener error", err)
                    return@addSnapshotListener
                }
                if (snap != null && snap.exists()) {
                    cachedSettings = snap.toObject(
                        AssistantSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: AssistantSettings()
                }
            }

        activeListeners += userRef.collection("businessProfile").document("main")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "BusinessProfile cache listener error", err)
                    return@addSnapshotListener
                }
                cachedBusinessProfile = if (snap != null && snap.exists()) {
                    snap.toObject(
                        BusinessProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }

        activeListeners += userRef.collection("knowledgeItems")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "KnowledgeItems cache listener error", err)
                    return@addSnapshotListener
                }
                if (snap != null) {
                    cachedKnowledgeItems = snap.toObjects(
                        KnowledgeItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

        activeListeners += userRef.collection("customers")
            .whereEqualTo("aiPaused", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Paused customers cache listener error", err)
                    return@addSnapshotListener
                }
                manuallyPausedCustomerIds.clear()
                snap?.documents?.forEach { doc ->
                    // Respect ONLY explicit manual pauses so auto-flagged handoffs keep replying!
                    if (doc.getString("status") == CustomerStatus.PAUSED.name) {
                        manuallyPausedCustomerIds.add(doc.id)
                    }
                }
            }

        activeListeners += userRef.collection("whatsappConfig").document("main")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "WhatsAppConfig cache listener error", err)
                    return@addSnapshotListener
                }
                cachedLinkedDeviceConnected =
                    snap?.getString("linkedStatus") == LinkedDeviceStatus.CONNECTED.name
            }

        activeListeners += userRef.collection("services")
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    cachedServices = snap.toObjects(
                        ServiceItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

        activeListeners += userRef.collection("subscriptions")
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    cachedSubscriptions = snap.toObjects(
                        SubscriptionPlan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }

        activeListeners += userRef.collection("paymentMethods")
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    cachedPaymentMethods = snap.toObjects(
                        PaymentMethodConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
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
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val replyAction = findReplyAction(notification) ?: return
        val extracted = extractMessage(notification, sbn.postTime) ?: return
        if (extracted.isGroup && config.ignoreGroups) return

        val textTrimmed = WhatsAppMessageFilter.stripInvisibleAndTrim(extracted.text)
        val senderTrimmed = WhatsAppMessageFilter.cleanSenderName(extracted.senderName)
        if (senderTrimmed.isBlank() || WhatsAppMessageFilter.isSelfSender(senderTrimmed)) return
        if (WhatsAppMessageFilter.isSystemNoise(senderTrimmed)) return
        // Ignore dots (".", ".."), punctuation, emojis only, single chars, media placeholders, etc.
        if (!WhatsAppMessageFilter.isMeaningfulText(textTrimmed)) return

        // Ignore stale notifications replayed on listener reconnect or app restart
        if (WhatsAppMessageFilter.isStaleNotification(extracted.messageTimeMs, listenerConnectedAtMs)) {
            return
        }

        val senderKey = "$pkg|${normalizeSenderKey(senderTrimmed)}"

        // Ignore echoes of our own last reply
        if (WhatsAppMessageFilter.isEchoOfLastReply(textTrimmed, lastSentReplyBySender[senderKey])) {
            return
        }

        // Ignore WhatsApp notification re-posts for messages at or before the last message we answered
        val lastMsgTime = lastRepliedMsgTimeMs[senderKey] ?: 0L
        if (extracted.messageTimeMs > 0L && lastMsgTime > 0L && extracted.messageTimeMs <= lastMsgTime) {
            return
        }

        val now = System.currentTimeMillis()
        cleanupCaches(now)

        // Deduplicate exact same (pkg, sender, text) over a 90-second window
        val dedupKey = "$senderKey|${textTrimmed.lowercase()}"
        if (!WhatsAppMessageFilter.shouldAcceptAndRecordExactDup(recentMessageTimestamps, dedupKey, now)) {
            return
        }

        enqueueBurstMessage(
            senderKey = senderKey,
            pkg = pkg,
            senderName = senderTrimmed,
            text = textTrimmed,
            messageTimeMs = extracted.messageTimeMs,
            replyAction = replyAction,
            nowMs = now
        )
    }

    private fun enqueueBurstMessage(
        senderKey: String,
        pkg: String,
        senderName: String,
        text: String,
        messageTimeMs: Long,
        replyAction: Notification.Action,
        nowMs: Long
    ) {
        synchronized(burstLock) {
            val burst = pendingBursts[senderKey]
            val targetBurst = if (burst == null) {
                PendingBurst(
                    pkg = pkg,
                    senderName = senderName,
                    replyAction = replyAction,
                    firstQueuedAtMs = nowMs,
                    latestMessageTimeMs = messageTimeMs
                ).also { pendingBursts[senderKey] = it }
            } else {
                burst.senderName = senderName
                burst.replyAction = replyAction
                if (messageTimeMs > burst.latestMessageTimeMs) {
                    burst.latestMessageTimeMs = messageTimeMs
                }
                burst
            }

            if (targetBurst.messages.size < 6) {
                targetBurst.messages.add(text)
            }

            val elapsedSinceFirst = nowMs - targetBurst.firstQueuedAtMs
            val remainingCapMs = (WhatsAppMessageFilter.MAX_BURST_WAIT_MS - elapsedSinceFirst).coerceAtLeast(0L)
            val delayMs = minOf(WhatsAppMessageFilter.BURST_DEBOUNCE_MS, remainingCapMs)

            targetBurst.flushJob?.cancel()
            targetBurst.flushJob = serviceScope.launch {
                if (delayMs > 0L) delay(delayMs)
                flushBurst(senderKey)
            }
        }
    }

    private suspend fun flushBurst(senderKey: String) {
        val snapshot = synchronized(burstLock) {
            pendingBursts.remove(senderKey)
        } ?: return

        val combinedText = WhatsAppMessageFilter.combineBurstMessages(snapshot.messages)
        if (!WhatsAppMessageFilter.isMeaningfulText(combinedText)) return

        val senderLock = senderMutexes.computeIfAbsent(senderKey) { Mutex() }
        senderLock.withLock {
            // Respect natural minimum spacing between back-to-back replies to the same sender
            val lastReplyAt = lastRepliedWallClockMs[senderKey] ?: 0L
            val sinceLastReply = System.currentTimeMillis() - lastReplyAt
            if (lastReplyAt > 0L && sinceLastReply < WhatsAppMessageFilter.MIN_REPLY_INTERVAL_MS) {
                delay(WhatsAppMessageFilter.MIN_REPLY_INTERVAL_MS - sinceLastReply)
            }

            handleIncomingMessageFast(
                senderKey = senderKey,
                pkg = snapshot.pkg,
                senderName = snapshot.senderName,
                incomingText = combinedText,
                messageTimeMs = snapshot.latestMessageTimeMs,
                replyAction = snapshot.replyAction
            )
        }
    }

    private fun acquireWakeLock(): PowerManager.WakeLock? {
        return runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FaizAI:WhatsAppReply").apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }.getOrNull()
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

    private suspend fun handleIncomingMessageFast(
        senderKey: String,
        pkg: String,
        senderName: String,
        incomingText: String,
        messageTimeMs: Long,
        replyAction: Notification.Action
    ) {
        val wakeLock = acquireWakeLock()
        try {
            if (!ensureFirebaseReady()) return

            val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            if (currentUser == null) {
                DirectWhatsAppPrefs.recordError(
                    applicationContext,
                    "يرجى فتح تطبيق FAIZ AI وتسجيل الدخول بحساب Google لتفعيل الرد بالذكاء الاصطناعي."
                )
                return
            }

            attachWorkspaceListenersIfNeeded()

            val userId = currentUser.uid
            val settings = cachedSettings
            if (!settings.autoReplyEnabled) return
            // Linked Devices Cloud mode handles incoming replies with live "يكتب الآن" indicator
            if (cachedLinkedDeviceConnected) return

            val normalizedPhone = normalizeSenderKey(senderName)
            val customerIdClean = normalizedPhone.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            // Only skip if the owner MANUALLY paused this customer inside the app
            if (customerIdClean in manuallyPausedCustomerIds) return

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

            // 1. Grab instant in-memory history (0ms)
            val historyDeque = memoryHistory.computeIfAbsent(customerIdClean) { ArrayDeque() }
            val recentHistory = synchronized(historyDeque) { historyDeque.toList() }

            // 2. Call fast Gemini model FIRST with automatic failover & full catalog/payment context
            val aiOutput = aiEngine.generateCustomerReply(
                incomingMessage = incomingText,
                history = recentHistory,
                businessProfile = cachedBusinessProfile,
                knowledgeItems = cachedKnowledgeItems,
                settings = settings,
                customerName = senderName,
                services = cachedServices,
                subscriptions = cachedSubscriptions,
                paymentMethods = cachedPaymentMethods,
                useFastModelFirst = true
            )

            // 3. Send WhatsApp reply IMMEDIATELY before doing any Firestore writes
            var sent = sendDirectReply(replyAction, aiOutput.replyText)
            if (!sent) {
                delay(250L)
                sent = sendDirectReply(replyAction, aiOutput.replyText)
            }

            if (sent) {
                val replyWallNow = System.currentTimeMillis()
                lastRepliedWallClockMs[senderKey] = replyWallNow
                lastSentReplyBySender[senderKey] = aiOutput.replyText
                if (messageTimeMs > 0L) {
                    val prevMax = lastRepliedMsgTimeMs[senderKey] ?: 0L
                    lastRepliedMsgTimeMs[senderKey] = maxOf(prevMax, messageTimeMs)
                }

                synchronized(historyDeque) {
                    historyDeque.addLast(
                        ChatMessage(
                            customerId = customerIdClean,
                            direction = MessageDirection.INCOMING.name,
                            senderType = SenderType.CUSTOMER.name,
                            text = incomingText
                        )
                    )
                    historyDeque.addLast(
                        ChatMessage(
                            customerId = customerIdClean,
                            direction = MessageDirection.OUTGOING.name,
                            senderType = SenderType.AI.name,
                            text = aiOutput.replyText
                        )
                    )
                    while (historyDeque.size > MAX_MEMORY_HISTORY_ITEMS) {
                        historyDeque.removeFirst()
                    }
                }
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

            // 4. Persist messages, complaints, and activity logs asynchronously AFTER replying
            // Note: needsHuman flags the owner's inbox WITHOUT pausing auto-reply!
            serviceScope.launch {
                persistConversationToFirestore(
                    userId = userId,
                    pkg = pkg,
                    normalizedPhone = normalizedPhone,
                    senderName = senderName,
                    incomingText = incomingText,
                    replyText = aiOutput.replyText,
                    modelUsed = aiOutput.modelUsed,
                    sent = sent,
                    needsHuman = aiOutput.shouldHandoffToHuman,
                    aiComplaintDetected = aiOutput.complaintDetected,
                    suggestedCategory = aiOutput.suggestedComplaintCategory,
                    orderServiceName = aiOutput.orderIntent?.serviceName,
                    orderAgreedPrice = aiOutput.orderIntent?.agreedPrice,
                    orderPaymentMethod = aiOutput.orderIntent?.paymentMethodName
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error handling incoming WhatsApp notification", e)
            val errMsg = e.localizedMessage ?: "خطأ غير متوقع أثناء الرد التلقائي"
            DirectWhatsAppPrefs.recordError(applicationContext, errMsg)
            runCatching {
                val uid = Firebase.auth.currentUser?.uid ?: return@runCatching
                val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                FaizRepository(db).logActivity(
                    userId = uid,
                    eventType = LogEventType.ERROR,
                    title = "خطأ في الرد التلقائي المباشر",
                    details = errMsg,
                    status = LogStatus.ERROR
                )
            }
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock.release()
            }
        }
    }

    private suspend fun persistConversationToFirestore(
        userId: String,
        pkg: String,
        normalizedPhone: String,
        senderName: String,
        incomingText: String,
        replyText: String,
        modelUsed: String,
        sent: Boolean,
        needsHuman: Boolean,
        aiComplaintDetected: Boolean,
        suggestedCategory: ComplaintCategory,
        orderServiceName: String? = null,
        orderAgreedPrice: Double? = null,
        orderPaymentMethod: String? = null
    ) {
        try {
            val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
            val repository = FaizRepository(db)

            repository.recordMessageAndCustomer(
                userId = userId,
                phoneNumber = normalizedPhone,
                displayName = senderName,
                text = incomingText,
                direction = MessageDirection.INCOMING,
                senderType = SenderType.CUSTOMER,
                deliveryStatus = DeliveryStatus.RECEIVED
            )

            val isComplaint = aiEngine.isComplaintKeyword(incomingText) || aiComplaintDetected
            if (isComplaint) {
                repository.createComplaint(
                    userId = userId,
                    phoneNumber = normalizedPhone,
                    customerName = senderName,
                    subject = incomingText.take(80),
                    messageText = incomingText,
                    category = if (aiComplaintDetected) suggestedCategory else aiEngine.inferComplaintCategory(incomingText),
                    priority = ComplaintPriority.HIGH,
                    source = "WHATSAPP"
                )
            }

            if (!orderServiceName.isNullOrBlank()) {
                val matchedSrv = cachedServices.firstOrNull { it.name.equals(orderServiceName, ignoreCase = true) }
                val matchedSub = cachedSubscriptions.firstOrNull { it.name.equals(orderServiceName, ignoreCase = true) }
                val buy = matchedSrv?.buyPrice ?: matchedSub?.buyPrice ?: 0.0
                val sell = (orderAgreedPrice ?: 0.0).takeIf { it > 0.0 } ?: matchedSrv?.sellPrice ?: matchedSub?.sellPrice ?: 0.0
                CommerceRepository(db).saveOrder(
                    userId = userId,
                    order = OrderRecord(
                        orderNumber = BusinessCommerceUtils.generateOrderNumber(),
                        customerId = repository.normalizeCustomerId(normalizedPhone),
                        customerName = senderName,
                        customerPhone = normalizedPhone,
                        itemType = if (matchedSub != null) OrderItemType.SUBSCRIPTION.name else OrderItemType.SERVICE.name,
                        itemId = matchedSrv?.id ?: matchedSub?.id.orEmpty(),
                        serviceName = orderServiceName,
                        buyPrice = buy,
                        finalSellPrice = sell,
                        profit = BusinessCommerceUtils.calculateProfit(buy, sell),
                        paymentMethodName = orderPaymentMethod.orEmpty(),
                        supplierId = matchedSrv?.supplierId.orEmpty(),
                        supplierName = matchedSrv?.supplierName ?: matchedSub?.supplierInfo.orEmpty(),
                        status = OrderStatus.AWAITING_PAYMENT.name
                    )
                )
            }

            repository.recordMessageAndCustomer(
                userId = userId,
                phoneNumber = normalizedPhone,
                displayName = senderName,
                text = replyText,
                direction = MessageDirection.OUTGOING,
                senderType = SenderType.AI,
                deliveryStatus = if (sent) DeliveryStatus.SENT else DeliveryStatus.FAILED,
                whatsappMessageId = if (sent) "direct_$pkg" else "",
                errorMessage = if (sent) "" else "فشل إرسال الرد عبر Notification RemoteInput",
                needsHuman = if (needsHuman || isComplaint) true else null
            )

            repository.logActivity(
                userId = userId,
                eventType = if (needsHuman) LogEventType.HANDOFF else LogEventType.AI_REPLY,
                title = if (sent) "رد فوري على واتساب: $senderName" else "فشل إرسال رد مباشر: $senderName",
                details = "النموذج السريع: $modelUsed",
                status = if (sent) LogStatus.SUCCESS else LogStatus.ERROR
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background Firestore log failed after reply", e)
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                RemoteInput.setResultsSource(replyIntent, RemoteInput.SOURCE_FREE_FORM_INPUT)
            }
            pendingIntent.send(applicationContext, 0, replyIntent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dispatch RemoteInput reply", e)
            false
        }
    }

    private fun extractMessage(notification: Notification, postTimeMs: Long): ExtractedMessage? {
        val extras = notification.extras ?: return null
        val isGroupExtra = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val selfDisplayName = extras.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME)?.toString().orEmpty()
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val fallbackTimeMs = notification.`when`.takeIf { it > 0L } ?: postTimeMs

        val messagesArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        if (messagesArray != null && messagesArray.isNotEmpty()) {
            val lastBundle = messagesArray.lastOrNull() as? Bundle ?: return null
            val msgText = lastBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            val msgTime = lastBundle.getLong("time", 0L).takeIf { it > 0L } ?: fallbackTimeMs
            val msgSenderString = lastBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
            val personName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lastBundle.getParcelable("sender_person", Person::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    lastBundle.getParcelable("sender_person")
                }
                person?.name?.toString()?.trim().orEmpty()
            } else {
                ""
            }
            val msgSender = msgSenderString.ifBlank { personName }

            // In MessagingStyle notifications, a blank sender/person indicates your own outgoing reply.
            // Return null here instead of falling back to stale EXTRA_TEXT.
            if (msgText.isBlank()) return null
            if (msgSender.isBlank() || WhatsAppMessageFilter.isSelfSender(msgSender, selfDisplayName)) {
                return null
            }

            val isGroup = isGroupExtra || !conversationTitle.isNullOrBlank()
            val sender = when {
                !isGroup -> msgSender
                rawTitle.isNotBlank() -> rawTitle
                else -> conversationTitle.orEmpty()
            }
            if (sender.isBlank()) return null

            return ExtractedMessage(
                senderName = WhatsAppMessageFilter.cleanSenderName(sender),
                text = msgText,
                isGroup = isGroup,
                messageTimeMs = msgTime
            )
        }

        if (rawTitle.isBlank() || rawText.isBlank()) return null
        if (WhatsAppMessageFilter.isSelfSender(rawTitle, selfDisplayName)) return null

        val looksLikeGroup = isGroupExtra ||
            !conversationTitle.isNullOrBlank() ||
            (rawTitle.contains(": ") && !rawTitle.startsWith("+"))

        return ExtractedMessage(
            senderName = WhatsAppMessageFilter.cleanSenderName(rawTitle),
            text = rawText,
            isGroup = looksLikeGroup,
            messageTimeMs = fallbackTimeMs
        )
    }

    private fun normalizeSenderKey(senderName: String): String {
        val digits = senderName.replace(Regex("[^0-9+]"), "")
        return if (digits.count { it.isDigit() } >= 6) {
            digits.take(32)
        } else {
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
        if (recentMessageTimestamps.size > 250) {
            recentMessageTimestamps.entries.removeIf { now - it.value > WhatsAppMessageFilter.EXACT_DUP_WINDOW_MS * 2 }
        }
        if (lastRepliedMsgTimeMs.size > 250) {
            lastRepliedMsgTimeMs.entries.removeIf { now - it.value > 3_600_000L }
        }
        if (lastRepliedWallClockMs.size > 250) {
            lastRepliedWallClockMs.entries.removeIf { now - it.value > 3_600_000L }
        }
        if (lastSentReplyBySender.size > 200) {
            lastSentReplyBySender.clear()
        }
        if (senderMutexes.size > 150) {
            val activeKeys = synchronized(burstLock) { pendingBursts.keys.toSet() }
            senderMutexes.keys.removeIf { it !in activeKeys }
        }
    }
}

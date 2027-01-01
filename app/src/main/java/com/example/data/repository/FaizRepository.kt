package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ActivityLog
import com.example.data.model.AssistantSettings
import com.example.data.model.BusinessProfile
import com.example.data.model.ChatMessage
import com.example.data.model.ComplaintCategory
import com.example.data.model.ComplaintPriority
import com.example.data.model.ComplaintStatus
import com.example.data.model.ConnectionStatus
import com.example.data.model.Customer
import com.example.data.model.CustomerComplaint
import com.example.data.model.CustomerStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.KnowledgeItem
import com.example.data.model.LogEventType
import com.example.data.model.LogStatus
import com.example.data.model.MessageDirection
import com.example.data.model.SenderType
import com.example.data.model.WhatsAppConfig
import com.example.data.model.WorkspaceProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FaizRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google قبل الوصول إلى قاعدة البيانات.")
    }

    private fun verifyOwner(userId: String) {
        val uid = requireUserId()
        check(uid == userId) { "تغير المستخدم المسجل؛ تم رفض عملية عبر حساب آخر." }
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    private fun <T> Flow<T>.withFirestoreErrorLogging(
        userId: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeWorkspaceProfile(userId: String): Flow<WorkspaceProfile?> = flow {
        verifyOwner(userId)
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WorkspaceProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .withFirestoreErrorLogging(userId, OperationType.GET, path)
        )
    }

    suspend fun ensureWorkspaceInitialized(
        userId: String,
        ownerName: String,
        email: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            verifyOwner(userId)
            val snap = userDoc(userId).get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to userId,
                    "ownerName" to ownerName.take(120),
                    "email" to email.take(160),
                    "assistantActive" to false,
                    "whatsappConnected" to false,
                    "whatsappDisplayPhone" to "",
                    "whatsappVerifiedName" to "",
                    "themeAccent" to "GOLD",
                    "businessDisplayName" to "",
                    "businessLogoData" to "",
                    "totalCustomers" to 0L,
                    "totalMessagesReceived" to 0L,
                    "totalAutoReplies" to 0L,
                    "activeConversations" to 0L,
                    "totalOrders" to 0L,
                    "totalSales" to 0.0,
                    "totalProfit" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDoc(userId).set(payload).await()
            }
            // Initialize assistant settings singleton if absent
            val settingsRef = userDoc(userId).collection("assistantSettings").document("main")
            if (!settingsRef.get().await().exists()) {
                val defaults = AssistantSettings()
                settingsRef.set(
                    mapOf(
                        "autoReplyEnabled" to defaults.autoReplyEnabled,
                        "replyStyle" to defaults.replyStyle,
                        "personaName" to defaults.personaName,
                        "replyLength" to defaults.replyLength,
                        "welcomeMessage" to defaults.welcomeMessage,
                        "outOfHoursMessage" to defaults.outOfHoursMessage,
                        "excludedNumbers" to defaults.excludedNumbers,
                        "workingHoursEnabled" to defaults.workingHoursEnabled,
                        "workStartHour" to defaults.workStartHour,
                        "workEndHour" to defaults.workEndHour,
                        "humanHandoffEnabled" to defaults.humanHandoffEnabled,
                        "handoffKeywords" to defaults.handoffKeywords,
                        "supportArabicDialects" to defaults.supportArabicDialects,
                        "negotiationEnabled" to defaults.negotiationEnabled,
                        "maxDiscountPercent" to defaults.maxDiscountPercent,
                        "specialOffersRules" to defaults.specialOffersRules,
                        "voiceReplyEnabled" to defaults.voiceReplyEnabled,
                        "voiceTranscriptionEnabled" to defaults.voiceTranscriptionEnabled,
                        "allowedDialects" to defaults.allowedDialects,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setAssistantActive(userId: String, active: Boolean): Result<Unit> {
        val path = "users/$userId"
        return try {
            verifyOwner(userId)
            userDoc(userId).update(
                mapOf(
                    "assistantActive" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(
                userId = userId,
                eventType = LogEventType.SYSTEM,
                title = if (active) "تم تشغيل المساعد الذكي" else "تم إيقاف المساعد الذكي",
                details = if (active) "المساعد جاهز للرد التلقائي على رسائل العملاء" else "تم إيقاف الرد التلقائي مؤقتاً",
                status = LogStatus.SUCCESS
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeBusinessProfile(userId: String): Flow<BusinessProfile?> = flow {
        verifyOwner(userId)
        val path = "users/$userId/businessProfile/main"
        emitAll(
            userDoc(userId).collection("businessProfile").document("main").snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .withFirestoreErrorLogging(userId, OperationType.GET, path)
        )
    }

    suspend fun saveBusinessProfile(userId: String, profile: BusinessProfile): Result<Unit> {
        val path = "users/$userId/businessProfile/main"
        return try {
            verifyOwner(userId)
            require(profile.businessName.isNotBlank()) { "يرجى إدخال اسم النشاط التجاري" }
            val ref = userDoc(userId).collection("businessProfile").document("main")
            val exists = ref.get().await().exists()
            val validAccent = if (profile.themeAccent in listOf("GOLD", "EMERALD", "CYAN", "ROYAL_PURPLE")) profile.themeAccent else "GOLD"
            val fields = mutableMapOf<String, Any>(
                "ownerName" to profile.ownerName.trim().take(120),
                "businessName" to profile.businessName.trim().take(160),
                "businessDescription" to profile.businessDescription.trim().take(2000),
                "servicesSummary" to profile.servicesSummary.trim().take(4000),
                "pricingSummary" to profile.pricingSummary.trim().take(4000),
                "offersSummary" to profile.offersSummary.trim().take(2000),
                "workingHours" to profile.workingHours.trim().take(500),
                "location" to profile.location.trim().take(500),
                "contactMethods" to profile.contactMethods.trim().take(1000),
                "paymentMethods" to profile.paymentMethods.trim().take(1000),
                "returnPolicy" to profile.returnPolicy.trim().take(2000),
                "purchaseTerms" to profile.purchaseTerms.trim().take(2000),
                "warrantyPolicy" to profile.warrantyPolicy.trim().take(2000),
                "fulfillmentDuration" to profile.fulfillmentDuration.trim().take(500),
                "specialInstructions" to profile.specialInstructions.trim().take(4000),
                "logoData" to profile.logoData.take(450000),
                "themeAccent" to validAccent,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                ref.update(fields).await()
            } else {
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields).await()
            }
            // Mirror brand identity onto WorkspaceProfile for fast app shell theming
            runCatching {
                userDoc(userId).update(
                    mapOf(
                        "businessDisplayName" to profile.businessName.trim().take(160),
                        "businessLogoData" to profile.logoData.take(450000),
                        "themeAccent" to validAccent,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeKnowledgeItems(userId: String): Flow<List<KnowledgeItem>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/knowledgeItems"
        emitAll(
            userDoc(userId).collection("knowledgeItems")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(KnowledgeItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .withFirestoreErrorLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveKnowledgeItem(userId: String, item: KnowledgeItem): Result<Unit> {
        val col = userDoc(userId).collection("knowledgeItems")
        val path = if (item.id.isBlank()) "users/$userId/knowledgeItems" else "users/$userId/knowledgeItems/${item.id}"
        return try {
            verifyOwner(userId)
            require(item.title.isNotBlank()) { "عنوان المعلومة مطلوب" }
            require(item.content.isNotBlank()) { "محتوى المعلومة مطلوب" }
            val fields = mutableMapOf<String, Any>(
                "title" to item.title.trim().take(200),
                "content" to item.content.trim().take(4000),
                "answer" to item.answer.trim().take(4000),
                "category" to item.categoryEnum().name,
                "active" to item.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (item.id.isBlank()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                col.document().set(fields).await()
            } else {
                col.document(item.id).update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteKnowledgeItem(userId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/knowledgeItems/$itemId"
        return try {
            verifyOwner(userId)
            require(itemId.isNotBlank())
            userDoc(userId).collection("knowledgeItems").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeWhatsAppConfig(userId: String): Flow<WhatsAppConfig?> = flow {
        verifyOwner(userId)
        val path = "users/$userId/whatsappConfig/main"
        emitAll(
            userDoc(userId).collection("whatsappConfig").document("main").snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WhatsAppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .withFirestoreErrorLogging(userId, OperationType.GET, path)
        )
    }

    suspend fun saveWhatsAppConfig(userId: String, config: WhatsAppConfig): Result<Unit> {
        val path = "users/$userId/whatsappConfig/main"
        return try {
            verifyOwner(userId)
            val ref = userDoc(userId).collection("whatsappConfig").document("main")
            val exists = ref.get().await().exists()
            val status = config.statusEnum()
            val linkedStatus = config.linkedStatusEnum()
            val fields = mutableMapOf<String, Any>(
                "phoneNumberId" to config.phoneNumberId.trim().take(80),
                "wabaId" to config.wabaId.trim().take(80),
                "accessToken" to config.accessToken.trim().take(600),
                "appSecret" to config.appSecret.trim().take(200),
                "webhookVerifyToken" to config.webhookVerifyToken.trim().take(200),
                "webhookUrl" to config.webhookUrl.trim().take(500),
                "backendUrl" to config.backendUrl.trim().take(500),
                "connectionStatus" to status.name,
                "verifiedPhoneName" to config.verifiedPhoneName.trim().take(160),
                "verifiedDisplayNumber" to config.verifiedDisplayNumber.trim().take(40),
                "lastError" to config.lastError.trim().take(1000),
                "connectionMode" to config.modeEnum().name,
                "linkedPhoneNumber" to config.linkedPhoneNumber.trim().take(32),
                "linkedStatus" to linkedStatus.name,
                "linkedPairingCode" to config.linkedPairingCode.trim().take(24),
                "linkedDeviceName" to config.linkedDeviceName.trim().take(160),
                "linkedError" to config.linkedError.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                ref.update(fields).await()
            } else {
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields).await()
            }

            val anyCloudConnected = status == ConnectionStatus.CONNECTED ||
                linkedStatus == com.example.data.model.LinkedDeviceStatus.CONNECTED
            val displayPhone = config.verifiedDisplayNumber.ifBlank { config.linkedPhoneNumber }.trim().take(40)
            val verifiedName = config.verifiedPhoneName.ifBlank { config.linkedDeviceName }.trim().take(120)

            userDoc(userId).update(
                mapOf(
                    "whatsappConnected" to anyCloudConnected,
                    "whatsappDisplayPhone" to displayPhone,
                    "whatsappVerifiedName" to verifiedName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAssistantSettings(userId: String): Flow<AssistantSettings?> = flow {
        verifyOwner(userId)
        val path = "users/$userId/assistantSettings/main"
        emitAll(
            userDoc(userId).collection("assistantSettings").document("main").snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AssistantSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .withFirestoreErrorLogging(userId, OperationType.GET, path)
        )
    }

    suspend fun saveAssistantSettings(userId: String, settings: AssistantSettings): Result<Unit> {
        val path = "users/$userId/assistantSettings/main"
        return try {
            verifyOwner(userId)
            val ref = userDoc(userId).collection("assistantSettings").document("main")
            val exists = ref.get().await().exists()
            val fields = mutableMapOf<String, Any>(
                "autoReplyEnabled" to settings.autoReplyEnabled,
                "replyStyle" to settings.styleEnum().name,
                "personaName" to settings.personaName.trim().take(80),
                "replyLength" to settings.lengthEnum().name,
                "welcomeMessage" to settings.welcomeMessage.trim().take(1000),
                "outOfHoursMessage" to settings.outOfHoursMessage.trim().take(1000),
                "excludedNumbers" to settings.excludedNumbers.trim().take(2000),
                "workingHoursEnabled" to settings.workingHoursEnabled,
                "workStartHour" to settings.workStartHour.trim().take(10),
                "workEndHour" to settings.workEndHour.trim().take(10),
                "humanHandoffEnabled" to settings.humanHandoffEnabled,
                "handoffKeywords" to settings.handoffKeywords.trim().take(500),
                "supportArabicDialects" to settings.supportArabicDialects,
                "negotiationEnabled" to settings.negotiationEnabled,
                "maxDiscountPercent" to settings.maxDiscountPercent.coerceIn(0, 100),
                "specialOffersRules" to settings.specialOffersRules.trim().take(2000),
                "voiceReplyEnabled" to settings.voiceReplyEnabled,
                "voiceTranscriptionEnabled" to settings.voiceTranscriptionEnabled,
                "allowedDialects" to settings.allowedDialects.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                ref.update(fields).await()
            } else {
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeCustomers(userId: String): Flow<List<Customer>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/customers"
        emitAll(
            userDoc(userId).collection("customers")
                .orderBy("lastContactAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .withFirestoreErrorLogging(userId, OperationType.LIST, path)
        )
    }

    fun observeMessages(userId: String, customerId: String): Flow<List<ChatMessage>> = flow {
        verifyOwner(userId)
        require(customerId.isNotBlank())
        val path = "users/$userId/customers/$customerId/messages"
        emitAll(
            userDoc(userId).collection("customers").document(customerId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .withFirestoreErrorLogging(userId, OperationType.LIST, path)
        )
    }

    fun normalizeCustomerId(phoneNumber: String): String {
        val cleaned = phoneNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        return cleaned.ifBlank { "cust_${System.currentTimeMillis()}" }.take(128)
    }

    suspend fun recordMessageAndCustomer(
        userId: String,
        phoneNumber: String,
        displayName: String,
        text: String,
        direction: MessageDirection,
        senderType: SenderType,
        deliveryStatus: DeliveryStatus,
        whatsappMessageId: String = "",
        errorMessage: String = "",
        needsHuman: Boolean? = null
    ): Result<String> {
        val customerId = normalizeCustomerId(phoneNumber)
        val customerRef = userDoc(userId).collection("customers").document(customerId)
        return try {
            verifyOwner(userId)
            require(phoneNumber.trim().length >= 3) { "رقم الهاتف قصير جداً" }
            require(text.isNotBlank()) { "نص الرسالة مطلوب" }

            val existingSnap = customerRef.get().await()
            val isNewCustomer = !existingSnap.exists()
            val currentMsgCount = existingSnap.getLong("messageCount") ?: 0L
            val currentAiCount = existingSnap.getLong("autoReplyCount") ?: 0L

            val nextAiCount = if (senderType == SenderType.AI) currentAiCount + 1 else currentAiCount
            val isManuallyPaused = existingSnap.exists() &&
                existingSnap.getBoolean("aiPaused") == true &&
                existingSnap.getString("status") == CustomerStatus.PAUSED.name
            val nextStatus = when {
                isManuallyPaused -> CustomerStatus.PAUSED.name
                needsHuman == true -> CustomerStatus.HANDOFF.name
                existingSnap.exists() -> existingSnap.getString("status") ?: CustomerStatus.ACTIVE.name
                else -> CustomerStatus.ACTIVE.name
            }

            if (isNewCustomer) {
                customerRef.set(
                    mapOf(
                        "phoneNumber" to phoneNumber.trim().take(32),
                        "displayName" to displayName.trim().ifBlank { phoneNumber.trim() }.take(120),
                        "status" to nextStatus,
                        "aiPaused" to false,
                        "needsHuman" to (needsHuman == true),
                        "adminNotes" to "",
                        "lastMessage" to text.trim().take(2000),
                        "lastSenderType" to senderType.name,
                        "messageCount" to 1L,
                        "autoReplyCount" to nextAiCount,
                        "firstContactAt" to FieldValue.serverTimestamp(),
                        "lastContactAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "status" to nextStatus,
                    "lastMessage" to text.trim().take(2000),
                    "lastSenderType" to senderType.name,
                    "messageCount" to currentMsgCount + 1,
                    "autoReplyCount" to nextAiCount,
                    "lastContactAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (needsHuman != null) {
                    updateMap["needsHuman"] = needsHuman
                }
                customerRef.update(updateMap).await()
            }

            val msgRef = customerRef.collection("messages").document()
            msgRef.set(
                mapOf(
                    "customerId" to customerId,
                    "direction" to direction.name,
                    "senderType" to senderType.name,
                    "text" to text.trim().take(4096),
                    "whatsappMessageId" to whatsappMessageId.take(160),
                    "deliveryStatus" to deliveryStatus.name,
                    "errorMessage" to errorMessage.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Update workspace aggregate counters
            val workspaceUpdates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNewCustomer) {
                workspaceUpdates["totalCustomers"] = FieldValue.increment(1)
                workspaceUpdates["activeConversations"] = FieldValue.increment(1)
            }
            if (direction == MessageDirection.INCOMING) {
                workspaceUpdates["totalMessagesReceived"] = FieldValue.increment(1)
            }
            if (senderType == SenderType.AI) {
                workspaceUpdates["totalAutoReplies"] = FieldValue.increment(1)
            }
            userDoc(userId).update(workspaceUpdates).await()

            Result.success(customerId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, customerRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerControl(
        userId: String,
        customerId: String,
        aiPaused: Boolean? = null,
        needsHuman: Boolean? = null,
        status: CustomerStatus? = null,
        adminNotes: String? = null,
        displayName: String? = null
    ): Result<Unit> {
        val path = "users/$userId/customers/$customerId"
        return try {
            verifyOwner(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (aiPaused != null) updates["aiPaused"] = aiPaused
            if (needsHuman != null) updates["needsHuman"] = needsHuman
            if (status != null) updates["status"] = status.name
            if (adminNotes != null) updates["adminNotes"] = adminNotes.take(2000)
            if (displayName != null && displayName.isNotBlank()) updates["displayName"] = displayName.trim().take(120)
            userDoc(userId).collection("customers").document(customerId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomerAndMessages(userId: String, customerId: String): Result<Unit> {
        val customerRef = userDoc(userId).collection("customers").document(customerId)
        return try {
            verifyOwner(userId)
            val messages = customerRef.collection("messages").get().await()
            for (doc in messages.documents) {
                doc.reference.delete().await()
            }
            customerRef.delete().await()
            logActivity(
                userId = userId,
                eventType = LogEventType.SYSTEM,
                title = "تم حذف بيانات العميل بناءً على الطلب",
                details = "Customer ID: $customerId",
                status = LogStatus.SUCCESS
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, customerRef.path)
            Result.failure(e)
        }
    }

    fun observeActivityLogs(userId: String): Flow<List<ActivityLog>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/activityLogs"
        emitAll(
            userDoc(userId).collection("activityLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .withFirestoreErrorLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun logActivity(
        userId: String,
        eventType: LogEventType,
        title: String,
        details: String,
        status: LogStatus
    ): Result<Unit> {
        val path = "users/$userId/activityLogs"
        return try {
            verifyOwner(userId)
            userDoc(userId).collection("activityLogs").document().set(
                mapOf(
                    "eventType" to eventType.name,
                    "title" to title.trim().take(160),
                    "details" to details.trim().take(1000),
                    "status" to status.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeComplaints(userId: String): Flow<List<CustomerComplaint>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/complaints"
        emitAll(
            userDoc(userId).collection("complaints")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomerComplaint::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .withFirestoreErrorLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun createComplaint(
        userId: String,
        phoneNumber: String,
        customerName: String,
        subject: String,
        messageText: String,
        category: ComplaintCategory = ComplaintCategory.SERVICE,
        priority: ComplaintPriority = ComplaintPriority.HIGH,
        source: String = "WHATSAPP"
    ): Result<String> {
        val col = userDoc(userId).collection("complaints")
        val path = "users/$userId/complaints"
        return try {
            verifyOwner(userId)
            val cleanPhone = phoneNumber.trim()
            require(cleanPhone.length >= 3) { "رقم هاتف العميل قصير جداً" }
            require(messageText.isNotBlank()) { "نص الشكوى مطلوب" }
            val customerId = normalizeCustomerId(cleanPhone)
            val docRef = col.document()
            val safeSource = if (source == "MANUAL") "MANUAL" else "WHATSAPP"
            val payload = mapOf(
                "customerId" to customerId,
                "phoneNumber" to cleanPhone.take(32),
                "customerName" to customerName.trim().ifBlank { cleanPhone }.take(120),
                "subject" to subject.trim().ifBlank { messageText.trim().take(80) }.take(200),
                "messageText" to messageText.trim().take(4096),
                "category" to category.name,
                "priority" to priority.name,
                "status" to ComplaintStatus.OPEN.name,
                "source" to safeSource,
                "resolutionNote" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logActivity(
                userId = userId,
                eventType = LogEventType.COMPLAINT,
                title = "تم تسجيل شكوى عميل (${if (safeSource == "WHATSAPP") "واتساب" else "يدوي"})",
                details = "${customerName.trim().ifBlank { cleanPhone }}: ${subject.trim().take(80)}",
                status = LogStatus.WARNING
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateComplaint(
        userId: String,
        complaintId: String,
        status: ComplaintStatus? = null,
        priority: ComplaintPriority? = null,
        category: ComplaintCategory? = null,
        resolutionNote: String? = null,
        subject: String? = null
    ): Result<Unit> {
        val path = "users/$userId/complaints/$complaintId"
        return try {
            verifyOwner(userId)
            require(complaintId.isNotBlank())
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (status != null) updates["status"] = status.name
            if (priority != null) updates["priority"] = priority.name
            if (category != null) updates["category"] = category.name
            if (resolutionNote != null) updates["resolutionNote"] = resolutionNote.trim().take(2000)
            if (subject != null && subject.isNotBlank()) updates["subject"] = subject.trim().take(200)
            userDoc(userId).collection("complaints").document(complaintId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComplaint(userId: String, complaintId: String): Result<Unit> {
        val path = "users/$userId/complaints/$complaintId"
        return try {
            verifyOwner(userId)
            require(complaintId.isNotBlank())
            userDoc(userId).collection("complaints").document(complaintId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

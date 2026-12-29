package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class KnowledgeCategory(val arabicLabel: String) {
    GENERAL("معلومات عامة"),
    SERVICES("الخدمات"),
    PRICES("الأسعار"),
    OFFERS("العروض"),
    HOURS("أوقات الدوام"),
    LOCATION("الموقع"),
    CONTACT("وسائل التواصل"),
    PAYMENT("طرق الدفع"),
    POLICY("الاستبدال والاسترجاع"),
    FAQ("الأسئلة الشائعة"),
    INSTRUCTIONS("تعليمات خاصة للمساعد");

    companion object {
        fun fromRaw(raw: String?): KnowledgeCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class ConnectionStatus(val arabicLabel: String) {
    DISCONNECTED("غير متصل"),
    CONNECTED("متصل فعلياً"),
    ERROR("خطأ في الاتصال");

    companion object {
        fun fromRaw(raw: String?): ConnectionStatus =
            entries.firstOrNull { it.name == raw } ?: DISCONNECTED
    }
}

enum class WhatsAppConnectionMode(val arabicLabel: String) {
    LINKED_DEVICE("الأجهزة المرتبطة (كود 8 أحرف)"),
    DIRECT_NOTIFICATION("إشعارات الجوال المباشرة"),
    META_CLOUD_API("Meta Cloud API الرسمي");

    companion object {
        fun fromRaw(raw: String?): WhatsAppConnectionMode =
            entries.firstOrNull { it.name == raw } ?: DIRECT_NOTIFICATION
    }
}

enum class LinkedDeviceStatus(val arabicLabel: String) {
    DISCONNECTED("غير مرتبط"),
    PAIRING_PENDING("بانتظار إدخال الكود"),
    CONNECTING("جاري الاتصال..."),
    CONNECTED("متصل (يكتب الآن مفعّل)"),
    ERROR("تعذر الربط");

    companion object {
        fun fromRaw(raw: String?): LinkedDeviceStatus =
            entries.firstOrNull { it.name == raw } ?: DISCONNECTED
    }
}

enum class ReplyStyle(val arabicLabel: String) {
    PROFESSIONAL("احترافي متزن"),
    FRIENDLY("ودود وبسيط"),
    FORMAL("رسمي فصيح"),
    GULF_WARM("ترحيبي خليجي/يمني"),
    CONCISE("مختصر ومباشر");

    companion object {
        fun fromRaw(raw: String?): ReplyStyle =
            entries.firstOrNull { it.name == raw } ?: PROFESSIONAL
    }
}

enum class ReplyLength(val arabicLabel: String) {
    SHORT("قصير"),
    MEDIUM("متوسط"),
    DETAILED("مفصل");

    companion object {
        fun fromRaw(raw: String?): ReplyLength =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class CustomerStatus(val arabicLabel: String) {
    ACTIVE("نشط"),
    HANDOFF("تحويل بشري"),
    PAUSED("AI متوقف"),
    RESOLVED("مغلق");

    companion object {
        fun fromRaw(raw: String?): CustomerStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class SenderType(val arabicLabel: String) {
    CUSTOMER("العميل"),
    AI("الذكاء الاصطناعي"),
    ADMIN("الإدارة");

    companion object {
        fun fromRaw(raw: String?): SenderType =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class MessageDirection {
    INCOMING,
    OUTGOING;

    companion object {
        fun fromRaw(raw: String?): MessageDirection =
            entries.firstOrNull { it.name == raw } ?: INCOMING
    }
}

enum class DeliveryStatus(val arabicLabel: String) {
    RECEIVED("مستلمة"),
    SENT("مرسلة"),
    DELIVERED("تم التسليم"),
    READ("مقروءة"),
    FAILED("فشل الإرسال");

    companion object {
        fun fromRaw(raw: String?): DeliveryStatus =
            entries.firstOrNull { it.name == raw } ?: RECEIVED
    }
}

enum class LogEventType(val arabicLabel: String) {
    WHATSAPP_CONNECT("ربط واتساب"),
    WHATSAPP_SEND("إرسال واتساب"),
    AI_REPLY("رد Gemini"),
    HANDOFF("تحويل بشري"),
    COMPLAINT("شكوى عميل"),
    SYSTEM("النظام"),
    ERROR("خطأ");

    companion object {
        fun fromRaw(raw: String?): LogEventType =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class LogStatus {
    SUCCESS,
    WARNING,
    ERROR;

    companion object {
        fun fromRaw(raw: String?): LogStatus =
            entries.firstOrNull { it.name == raw } ?: SUCCESS
    }
}

enum class ComplaintCategory(val arabicLabel: String) {
    SERVICE("جودة الخدمة"),
    DELIVERY("التوصيل والتأخير"),
    PRICING("الأسعار والفواتير"),
    REFUND("استبدال واسترجاع"),
    TECHNICAL("مشكلة تقنية"),
    OTHER("شكوى عامة");

    companion object {
        fun fromRaw(raw: String?): ComplaintCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ComplaintPriority(val arabicLabel: String) {
    LOW("عادية"),
    MEDIUM("متوسطة"),
    HIGH("عاجلة");

    companion object {
        fun fromRaw(raw: String?): ComplaintPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class ComplaintStatus(val arabicLabel: String) {
    OPEN("جديدة"),
    IN_PROGRESS("قيد المعالجة"),
    RESOLVED("تم الحل");

    companion object {
        fun fromRaw(raw: String?): ComplaintStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ownerName: String = "",
    val email: String = "",
    val assistantActive: Boolean = false,
    val whatsappConnected: Boolean = false,
    val whatsappDisplayPhone: String = "",
    val whatsappVerifiedName: String = "",
    val totalCustomers: Long = 0L,
    val totalMessagesReceived: Long = 0L,
    val totalAutoReplies: Long = 0L,
    val activeConversations: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessProfile(
    @DocumentId val id: String = "",
    val ownerName: String = "",
    val businessName: String = "",
    val businessDescription: String = "",
    val servicesSummary: String = "",
    val pricingSummary: String = "",
    val offersSummary: String = "",
    val workingHours: String = "",
    val location: String = "",
    val contactMethods: String = "",
    val paymentMethods: String = "",
    val returnPolicy: String = "",
    val specialInstructions: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class KnowledgeItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    val answer: String = "",
    val category: String = KnowledgeCategory.GENERAL.name,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): KnowledgeCategory = KnowledgeCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class WhatsAppConfig(
    @DocumentId val id: String = "",
    val phoneNumberId: String = "",
    val wabaId: String = "",
    val accessToken: String = "",
    val appSecret: String = "",
    val webhookVerifyToken: String = "",
    val webhookUrl: String = "",
    val backendUrl: String = "",
    val connectionStatus: String = ConnectionStatus.DISCONNECTED.name,
    val verifiedPhoneName: String = "",
    val verifiedDisplayNumber: String = "",
    val lastError: String = "",
    val connectionMode: String = WhatsAppConnectionMode.DIRECT_NOTIFICATION.name,
    val linkedPhoneNumber: String = "",
    val linkedStatus: String = LinkedDeviceStatus.DISCONNECTED.name,
    val linkedPairingCode: String = "",
    val linkedDeviceName: String = "",
    val linkedError: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): ConnectionStatus = ConnectionStatus.fromRaw(connectionStatus)
    fun modeEnum(): WhatsAppConnectionMode = WhatsAppConnectionMode.fromRaw(connectionMode)
    fun linkedStatusEnum(): LinkedDeviceStatus = LinkedDeviceStatus.fromRaw(linkedStatus)
    fun isAnyCloudConnected(): Boolean =
        statusEnum() == ConnectionStatus.CONNECTED || linkedStatusEnum() == LinkedDeviceStatus.CONNECTED
}

@Keep
@IgnoreExtraProperties
data class AssistantSettings(
    @DocumentId val id: String = "",
    val autoReplyEnabled: Boolean = true,
    val replyStyle: String = ReplyStyle.PROFESSIONAL.name,
    val personaName: String = "مساعد FAIZ AI",
    val replyLength: String = ReplyLength.MEDIUM.name,
    val welcomeMessage: String = "أهلاً وسهلاً بك! كيف يمكننا خدمتك اليوم؟",
    val outOfHoursMessage: String = "شكراً لتواصلك معنا. نحن حالياً خارج أوقات الدوام، وسنرد عليك فور عودتنا.",
    val excludedNumbers: String = "",
    val workingHoursEnabled: Boolean = false,
    val workStartHour: String = "09:00",
    val workEndHour: String = "22:00",
    val humanHandoffEnabled: Boolean = true,
    val handoffKeywords: String = "موظف,بشري,مدير,شكوى,مشكلة,استرجاع",
    val supportArabicDialects: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun styleEnum(): ReplyStyle = ReplyStyle.fromRaw(replyStyle)
    fun lengthEnum(): ReplyLength = ReplyLength.fromRaw(replyLength)
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val phoneNumber: String = "",
    val displayName: String = "",
    val status: String = CustomerStatus.ACTIVE.name,
    val aiPaused: Boolean = false,
    val needsHuman: Boolean = false,
    val adminNotes: String = "",
    val lastMessage: String = "",
    val lastSenderType: String = SenderType.CUSTOMER.name,
    val messageCount: Long = 0L,
    val autoReplyCount: Long = 0L,
    @ServerTimestamp val firstContactAt: Timestamp? = null,
    @ServerTimestamp val lastContactAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): CustomerStatus = CustomerStatus.fromRaw(status)
    fun lastSenderEnum(): SenderType = SenderType.fromRaw(lastSenderType)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val direction: String = MessageDirection.INCOMING.name,
    val senderType: String = SenderType.CUSTOMER.name,
    val text: String = "",
    val whatsappMessageId: String = "",
    val deliveryStatus: String = DeliveryStatus.RECEIVED.name,
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun directionEnum(): MessageDirection = MessageDirection.fromRaw(direction)
    fun senderEnum(): SenderType = SenderType.fromRaw(senderType)
    fun deliveryEnum(): DeliveryStatus = DeliveryStatus.fromRaw(deliveryStatus)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val eventType: String = LogEventType.SYSTEM.name,
    val title: String = "",
    val details: String = "",
    val status: String = LogStatus.SUCCESS.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): LogEventType = LogEventType.fromRaw(eventType)
    fun statusEnum(): LogStatus = LogStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class CustomerComplaint(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val phoneNumber: String = "",
    val customerName: String = "",
    val subject: String = "",
    val messageText: String = "",
    val category: String = ComplaintCategory.OTHER.name,
    val priority: String = ComplaintPriority.HIGH.name,
    val status: String = ComplaintStatus.OPEN.name,
    val source: String = "WHATSAPP",
    val resolutionNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): ComplaintCategory = ComplaintCategory.fromRaw(category)
    fun priorityEnum(): ComplaintPriority = ComplaintPriority.fromRaw(priority)
    fun statusEnum(): ComplaintStatus = ComplaintStatus.fromRaw(status)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

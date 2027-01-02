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

enum class CustomerTier(val arabicLabel: String) {
    NEW("عميل جديد"),
    PROSPECT("عميل محتمل"),
    REGULAR("عميل دائم"),
    VIP("عميل VIP"),
    FLAGGED("متابعة خاصة");

    companion object {
        fun fromRaw(raw: String?): CustomerTier =
            entries.firstOrNull { it.name == raw } ?: NEW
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
    ORDER("الطلبات"),
    RECEIPT("الإيصالات"),
    PAYMENT("المدفوعات"),
    ALERT("التنبيهات"),
    BACKUP("النسخ الاحتياطي"),
    TRAINING("التدريب"),
    VOICE("رسالة صوتية"),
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

enum class PaymentMethodType(val arabicLabel: String) {
    ONECASH("ون كاش"),
    JEEB("جيب"),
    BANK_TRANSFER("تحويل بنكي"),
    WALLET("محفظة إلكترونية"),
    OTHER("طريقة أخرى");

    companion object {
        fun fromRaw(raw: String?): PaymentMethodType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class OrderItemType(val arabicLabel: String) {
    SERVICE("خدمة / منتج"),
    SUBSCRIPTION("اشتراك رقمي"),
    CUSTOM("طلب مخصص");

    companion object {
        fun fromRaw(raw: String?): OrderItemType =
            entries.firstOrNull { it.name == raw } ?: SERVICE
    }
}

enum class OrderStatus(val arabicLabel: String) {
    NEW("طلب جديد"),
    AWAITING_PAYMENT("بانتظار الدفع"),
    RECEIPT_RECEIVED("وصل الإيصال"),
    AWAITING_VERIFICATION("بانتظار التحقق"),
    PAYMENT_CONFIRMED("مدفوع ومؤكد"),
    IN_PROGRESS("قيد التنفيذ"),
    AWAITING_DELIVERY("بانتظار التسليم"),
    DELIVERED("مكتمل ومسلّم"),
    CANCELLED("ملغي");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class ReceiptVerificationStatus(val arabicLabel: String) {
    PENDING("بانتظار المراجعة"),
    VERIFIED("تم تأكيد الدفع"),
    REJECTED("مرفوض"),
    DUPLICATE("مكرر / مشتبه به");

    companion object {
        fun fromRaw(raw: String?): ReceiptVerificationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AlertToneType(val arabicLabel: String) {
    ALARM("منبه قوي"),
    RINGTONE("نغمة رنين عالية"),
    NOTIFICATION("إشعار متوسط"),
    CUSTOM_LOUD("رنين طوارئ متواصل");

    companion object {
        fun fromRaw(raw: String?): AlertToneType =
            entries.firstOrNull { it.name == raw } ?: ALARM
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
    val themeAccent: String = "GOLD",
    val businessDisplayName: String = "",
    val businessLogoData: String = "",
    val totalCustomers: Long = 0L,
    val totalMessagesReceived: Long = 0L,
    val totalAutoReplies: Long = 0L,
    val activeConversations: Long = 0L,
    val totalOrders: Long = 0L,
    val totalSales: Double = 0.0,
    val totalProfit: Double = 0.0,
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
    val purchaseTerms: String = "",
    val warrantyPolicy: String = "",
    val fulfillmentDuration: String = "",
    val specialInstructions: String = "",
    val logoData: String = "",
    val themeAccent: String = "GOLD",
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
    val replyStyle: String = ReplyStyle.GULF_WARM.name,
    val personaName: String = "مساعد FAIZ AI",
    val replyLength: String = ReplyLength.DETAILED.name,
    val welcomeMessage: String = "👋 أهلاً وسهلاً بك في [اسم النشاط]\n✨ يسعدنا خدمتك.\nكيف نقدر نساعدك اليوم؟",
    val outOfHoursMessage: String = "شكراً لتواصلك معنا في [اسم النشاط]. نحن حالياً خارج أوقات الدوام، وسنرد عليك فور عودتنا.",
    val excludedNumbers: String = "",
    val workingHoursEnabled: Boolean = false,
    val workStartHour: String = "09:00",
    val workEndHour: String = "22:00",
    val humanHandoffEnabled: Boolean = true,
    val handoffKeywords: String = "موظف,بشري,مدير,شكوى,مشكلة,استرجاع,كشيني,طلبني,كلمني,المالك",
    val supportArabicDialects: Boolean = true,
    val negotiationEnabled: Boolean = true,
    val maxDiscountPercent: Int = 10,
    val specialOffersRules: String = "",
    val voiceReplyEnabled: Boolean = true,
    val voiceTranscriptionEnabled: Boolean = true,
    val allowedDialects: String = "اليمنية، الخليجية، السعودية، الفصحى",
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
    val tier: String = CustomerTier.NEW.name,
    val aiPaused: Boolean = false,
    val needsHuman: Boolean = false,
    val adminNotes: String = "",
    val lastMessage: String = "",
    val lastSenderType: String = SenderType.CUSTOMER.name,
    val messageCount: Long = 0L,
    val autoReplyCount: Long = 0L,
    val totalOrdersCount: Int = 0,
    val totalSpent: Double = 0.0,
    val activeOrderId: String = "",
    @ServerTimestamp val firstContactAt: Timestamp? = null,
    @ServerTimestamp val lastContactAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): CustomerStatus = CustomerStatus.fromRaw(status)
    fun tierEnum(): CustomerTier = CustomerTier.fromRaw(tier)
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

@Keep
@IgnoreExtraProperties
data class ServiceItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "خدمات عامة",
    val description: String = "",
    val imageData: String = "",
    val buyPrice: Double = 0.0,
    val sellPrice: Double = 0.0,
    val minAllowedPrice: Double = 0.0,
    val profit: Double = 0.0,
    val executionTime: String = "",
    val warrantyDuration: String = "",
    val warrantyTerms: String = "",
    val stockQty: Int = 99,
    val available: Boolean = true,
    val supplierId: String = "",
    val supplierName: String = "",
    val requiredInfo: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val name: String = "",
    val company: String = "",
    val planType: String = "",
    val duration: String = "شهر واحد",
    val buyPrice: Double = 0.0,
    val sellPrice: Double = 0.0,
    val minAllowedPrice: Double = 0.0,
    val features: String = "",
    val deliveryMethod: String = "",
    val activationTime: String = "",
    val warrantyDuration: String = "",
    val warrantyTerms: String = "",
    val available: Boolean = true,
    val supplierInfo: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun computedProfit(): Double = ((sellPrice - buyPrice) * 100.0).toLong() / 100.0
}

@Keep
@IgnoreExtraProperties
data class PaymentMethodConfig(
    @DocumentId val id: String = "",
    val name: String = "",
    val methodType: String = PaymentMethodType.ONECASH.name,
    val accountNumber: String = "",
    val beneficiaryName: String = "",
    val instructions: String = "",
    val qrImageData: String = "",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): PaymentMethodType = PaymentMethodType.fromRaw(methodType)
}

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val name: String = "",
    val contactInfo: String = "",
    val servicesSummary: String = "",
    val defaultBuyPriceInfo: String = "",
    val executionTime: String = "",
    val warrantySummary: String = "",
    val totalOrders: Int = 0,
    val notes: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderRecord(
    @DocumentId val id: String = "",
    val orderNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val itemType: String = OrderItemType.SERVICE.name,
    val itemId: String = "",
    val serviceName: String = "",
    val buyPrice: Double = 0.0,
    val finalSellPrice: Double = 0.0,
    val profit: Double = 0.0,
    val negotiatedDiscountApplied: Double = 0.0,
    val paymentMethodName: String = "",
    val receiptId: String = "",
    val receiptUrl: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val status: String = OrderStatus.NEW.name,
    val staffNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun itemTypeEnum(): OrderItemType = OrderItemType.fromRaw(itemType)
    fun statusEnum(): OrderStatus = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class PaymentReceipt(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val orderNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val amount: Double = 0.0,
    val expectedAmount: Double = 0.0,
    val transactionRef: String = "",
    val txDate: String = "",
    val beneficiaryName: String = "",
    val paymentMethodName: String = "",
    val imageData: String = "",
    val imageHash: String = "",
    val duplicateFlag: Boolean = false,
    val aiAnalysisNotes: String = "",
    val verificationStatus: String = ReceiptVerificationStatus.PENDING.name,
    val verifiedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): ReceiptVerificationStatus = ReceiptVerificationStatus.fromRaw(verificationStatus)
}

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val roleTitle: String = "موظف خدمة عملاء",
    val active: Boolean = true,
    val canViewOrders: Boolean = true,
    val canReplyCustomers: Boolean = true,
    val canConfirmPayment: Boolean = false,
    val canDeliverOrders: Boolean = true,
    val canManageServices: Boolean = false,
    val canEditPrices: Boolean = false,
    val canViewProfits: Boolean = false,
    val canManageSettings: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertConfig(
    @DocumentId val id: String = "",
    val enabled: Boolean = true,
    val ringtoneName: String = AlertToneType.ALARM.name,
    val volumePercent: Int = 95,
    val ringDurationSec: Int = 120,
    val pauseDurationSec: Int = 60,
    val repeatCount: Int = 3,
    val vibrationEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toneEnum(): AlertToneType = AlertToneType.fromRaw(ringtoneName)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

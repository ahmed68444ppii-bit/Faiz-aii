package com.example.data.ai

import android.util.Log
import com.example.data.model.AssistantSettings
import com.example.data.model.BusinessProfile
import com.example.data.model.ChatMessage
import com.example.data.model.ComplaintCategory
import com.example.data.model.KnowledgeItem
import com.example.data.model.ReplyLength
import com.example.data.model.ReplyStyle
import com.example.data.model.SenderType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "FaizAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val COMPLAINT_KEYWORDS = listOf(
    "شكوى", "اشتكي", "أشتكي", "شاك", "مشكلة", "عطل", "خراب", "خربان",
    "تأخير", "تأخر", "متأخر", "ما وصل", "لم يصل", "ناقص", "مكسور",
    "سيئ", "رديء", "غلط", "خطأ", "استرجاع", "ترجيع", "تعويض",
    "نصب", "غش", "زعلان", "مستاء", "متضرر", "complaint", "broken", "refund"
)

data class AiReplyOutput(
    val replyText: String,
    val shouldHandoffToHuman: Boolean,
    val modelUsed: String,
    val complaintDetected: Boolean = false,
    val suggestedComplaintCategory: ComplaintCategory = ComplaintCategory.SERVICE
)

class FaizAiEngine {

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            temperature = 0.45f
            maxOutputTokens = 1024
        },
        systemInstruction = content {
            text(systemInstructionText)
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        primaryName: String,
        primaryTimeoutMs: Long,
        fallback: GenerativeModel,
        fallbackName: String,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "$primaryName timed out after ${primaryTimeoutMs}ms; falling back to $fallbackName", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "$primaryName hit transient error; falling back to $fallbackName", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback, fallbackName) }
    }

    fun buildSystemInstruction(
        businessProfile: BusinessProfile?,
        knowledgeItems: List<KnowledgeItem>,
        settings: AssistantSettings?,
        customerName: String
    ): String {
        val activeSettings = settings ?: AssistantSettings()
        val styleDesc = when (activeSettings.styleEnum()) {
            ReplyStyle.PROFESSIONAL -> "احترافي، لبق، واضح، ومباشر"
            ReplyStyle.FRIENDLY -> "ودود، دافئ، وقريب من العميل"
            ReplyStyle.FORMAL -> "رسمي باللغة العربية الفصحى الراقية"
            ReplyStyle.GULF_WARM -> "بأسلوب ترحيبي خليجي/يمني مهذب وطبيعي ومألوف"
            ReplyStyle.CONCISE -> "مختصر جداً ومباشر دون إطالة"
        }
        val lengthDesc = when (activeSettings.lengthEnum()) {
            ReplyLength.SHORT -> "سطر إلى سطرين كحد أقصى"
            ReplyLength.MEDIUM -> "متوسط الطول (2 إلى 4 جمل واضحة)"
            ReplyLength.DETAILED -> "مفصل ووافٍ عند الحاجة"
        }

        val kbBuilder = StringBuilder()
        if (businessProfile != null) {
            if (businessProfile.businessName.isNotBlank()) kbBuilder.appendLine("- اسم النشاط التجاري: ${businessProfile.businessName}")
            if (businessProfile.ownerName.isNotBlank()) kbBuilder.appendLine("- صاحب العمل: ${businessProfile.ownerName}")
            if (businessProfile.businessDescription.isNotBlank()) kbBuilder.appendLine("- وصف النشاط: ${businessProfile.businessDescription}")
            if (businessProfile.servicesSummary.isNotBlank()) kbBuilder.appendLine("- الخدمات: ${businessProfile.servicesSummary}")
            if (businessProfile.pricingSummary.isNotBlank()) kbBuilder.appendLine("- الأسعار: ${businessProfile.pricingSummary}")
            if (businessProfile.offersSummary.isNotBlank()) kbBuilder.appendLine("- العروض الحالية: ${businessProfile.offersSummary}")
            if (businessProfile.workingHours.isNotBlank()) kbBuilder.appendLine("- أوقات الدوام: ${businessProfile.workingHours}")
            if (businessProfile.location.isNotBlank()) kbBuilder.appendLine("- الموقع: ${businessProfile.location}")
            if (businessProfile.contactMethods.isNotBlank()) kbBuilder.appendLine("- وسائل التواصل: ${businessProfile.contactMethods}")
            if (businessProfile.paymentMethods.isNotBlank()) kbBuilder.appendLine("- طرق الدفع: ${businessProfile.paymentMethods}")
            if (businessProfile.returnPolicy.isNotBlank()) kbBuilder.appendLine("- سياسة الاستبدال والاسترجاع: ${businessProfile.returnPolicy}")
            if (businessProfile.specialInstructions.isNotBlank()) kbBuilder.appendLine("- تعليمات خاصة من الإدارة: ${businessProfile.specialInstructions}")
        }

        val activeItems = knowledgeItems.filter { it.active }
        if (activeItems.isNotEmpty()) {
            kbBuilder.appendLine("\nقاعدة المعرفة والأسئلة الشائعة:")
            activeItems.forEach { item ->
                kbBuilder.appendLine("* [${item.categoryEnum().arabicLabel}] ${item.title}: ${item.content}")
                if (item.answer.isNotBlank()) {
                    kbBuilder.appendLine("  الإجابة المعتمدة: ${item.answer}")
                }
            }
        }

        val businessContext = if (kbBuilder.isBlank()) {
            "تنبيه: لم يقم صاحب العمل بإضافة معلومات كافية بعد."
        } else {
            kbBuilder.toString()
        }

        return """
أنت "${activeSettings.personaName.ifBlank { "مساعد FAIZ AI" }}"، مساعد خدمة العملاء الذكي الرسمي عبر واتساب.
اسم العميل الحالي: ${customerName.ifBlank { "عميلنا الكريم" }}.

قواعد العمل الصارمة:
1. اعتمد حصرياً على "معلومات العمل" أدناه وسياق المحادثة الحالية فقط.
2. ممنوع منعاً باتاً اختراع أي أسعار أو عروض أو خدمات أو مواعيد أو سياسات غير موجودة في معلومات العمل.
3. إذا لم تتوفر المعلومة المطلوبة في بيانات العمل، وضح للعميل بلطف أنك تحتاج للتأكد من الإدارة أو تحويله لموظف مختص، ولا تخمن أبداً.
4. افهم اللغة العربية الفصحى، واللهجات الخليجية واليمنية، وتجاوز الأخطاء الإملائية بذكاء.
5. أسلوب الرد المطلوب: $styleDesc.
6. طول الرد المطلوب: $lengthDesc — ورد بإيجاز وذكاء على قدر السؤال فقط دون إطالة أو رسائل متكررة مزعجة.
7. لا تكرر نفس العبارات الترحيبية في كل رسالة داخل المحادثة نفسها، ورد بشكل بشري طبيعي. إذا أرسل العميل عدة أسطر قصيرة مجمّعة في رسالة واحدة، أجب عليها جميعاً في رد واحد متكامل ومختصر.
8. إذا طلب العميل التحدث مع شخص معيّن (مثل صاحب العمل أو موظف أو مدير) فلا تتوقف عن خدمته ولا تقل له إنك أوقفت الرد؛ رحّب بطلبه بلطف واسأله كيف يمكنك مساعدته أو ما تفاصيل استفساره لتبليغ الإدارة، واستمر بالرد على أسئلته بشكل طبيعي. أنهِ ردك فقط بالوسم المخفي [HANDOFF_REQUIRED] كتنبيه داخلي لصاحب التطبيق.
9. إذا عبّر العميل عن شكوى أو استياء أو مشكلة أو تأخير أو تلف في الطلب/الخدمة، أنهِ ردك أيضاً بالوسم المخفي [COMPLAINT_DETECTED] حتى يتم تسجيلها في قسم شكاوى العملاء فوراً.

معلومات العمل المعتمدة:
$businessContext
        """.trimIndent()
    }

    suspend fun generateCustomerReply(
        incomingMessage: String,
        history: List<ChatMessage>,
        businessProfile: BusinessProfile?,
        knowledgeItems: List<KnowledgeItem>,
        settings: AssistantSettings?,
        customerName: String,
        useFastModelFirst: Boolean = false,
        onStreamingChunk: (String) -> Unit = {}
    ): AiReplyOutput {
        val activeSettings = settings ?: AssistantSettings()

        // Check explicit handoff keywords first
        val keywords = activeSettings.handoffKeywords
            .split(",", "،")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val keywordTriggered = activeSettings.humanHandoffEnabled &&
            keywords.any { kw -> incomingMessage.contains(kw, ignoreCase = true) }
        val complaintKeywordTriggered = COMPLAINT_KEYWORDS.any { kw ->
            incomingMessage.contains(kw, ignoreCase = true)
        }

        val systemInstruction = buildSystemInstruction(
            businessProfile = businessProfile,
            knowledgeItems = knowledgeItems,
            settings = activeSettings,
            customerName = customerName
        )

        val hydrogenModel by lazy {
            createModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemInstruction)
        }
        val flashLiteModel by lazy {
            createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemInstruction)
        }

        val chatHistory: List<Content> = history.takeLast(if (useFastModelFirst) 10 else 14).map { msg ->
            val role = if (msg.senderEnum() == SenderType.CUSTOMER) "user" else "model"
            content(role) { text(msg.text) }
        }

        val (rawReply, usedModel) = if (useFastModelFirst) {
            runWithFallback(
                primary = flashLiteModel,
                primaryName = "gemini-3.5-flash-lite",
                primaryTimeoutMs = 12_000L,
                fallback = hydrogenModel,
                fallbackName = "gemini-4-hydrogen",
                fallbackTimeoutMs = 20_000L
            ) { model, modelName ->
                val chat = model.startChat(history = chatHistory)
                val response = chat.sendMessage(incomingMessage)
                response.text.orEmpty() to modelName
            }
        } else {
            runWithFallback(
                primary = hydrogenModel,
                primaryName = "gemini-4-hydrogen",
                primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
                fallback = flashLiteModel,
                fallbackName = "gemini-3.5-flash-lite",
                fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
            ) { model, modelName ->
                val chat = model.startChat(history = chatHistory)
                val buffer = StringBuilder()
                chat.sendMessageStream(incomingMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamingChunk(
                            buffer.toString()
                                .replace("[HANDOFF_REQUIRED]", "")
                                .replace("[COMPLAINT_DETECTED]", "")
                                .trim()
                        )
                    }
                }
                buffer.toString() to modelName
            }
        }

        val aiRequestedHandoff = rawReply.contains("[HANDOFF_REQUIRED]")
        val aiDetectedComplaint = rawReply.contains("[COMPLAINT_DETECTED]")
        val cleanReply = rawReply
            .replace("[HANDOFF_REQUIRED]", "")
            .replace("[COMPLAINT_DETECTED]", "")
            .trim()
        if (cleanReply.isBlank()) {
            throw IllegalStateException("لم يُرجع Gemini نص رد صالحاً. يرجى المحاولة مرة أخرى.")
        }

        val category = inferComplaintCategory(incomingMessage)

        return AiReplyOutput(
            replyText = cleanReply,
            shouldHandoffToHuman = activeSettings.humanHandoffEnabled && (keywordTriggered || aiRequestedHandoff),
            modelUsed = usedModel,
            complaintDetected = complaintKeywordTriggered || aiDetectedComplaint,
            suggestedComplaintCategory = category
        )
    }

    fun isComplaintKeyword(message: String): Boolean {
        return COMPLAINT_KEYWORDS.any { kw -> message.contains(kw, ignoreCase = true) }
    }

    fun inferComplaintCategory(message: String): ComplaintCategory {
        val m = message.lowercase()
        return when {
            listOf("تأخير", "تأخر", "متأخر", "ما وصل", "لم يصل", "توصيل", "شحن", "مندوب").any { it in m } ->
                ComplaintCategory.DELIVERY
            listOf("استرجاع", "ترجيع", "استبدال", "تعويض", "refund").any { it in m } ->
                ComplaintCategory.REFUND
            listOf("سعر", "غالي", "فاتورة", "خصم", "فلوس", "دفع", "مبلغ").any { it in m } ->
                ComplaintCategory.PRICING
            listOf("عطل", "خراب", "خربان", "مكسور", "لا يعمل", "تطبيق", "موقع", "تقني").any { it in m } ->
                ComplaintCategory.TECHNICAL
            else -> ComplaintCategory.SERVICE
        }
    }
}

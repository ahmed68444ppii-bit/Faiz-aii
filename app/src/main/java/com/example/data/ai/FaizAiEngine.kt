package com.example.data.ai

import android.util.Log
import com.example.data.model.AssistantSettings
import com.example.data.model.BusinessProfile
import com.example.data.model.ChatMessage
import com.example.data.model.ComplaintCategory
import com.example.data.model.KnowledgeCategory
import com.example.data.model.KnowledgeItem
import com.example.data.model.OrderRecord
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.ReplyLength
import com.example.data.model.ReplyStyle
import com.example.data.model.SenderType
import com.example.data.model.ServiceItem
import com.example.data.model.SubscriptionPlan
import com.example.data.util.BusinessCommerceUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "FaizAiEngine"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 38_000L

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

private val ORDER_INTENT_REGEX = Regex("\\[ORDER_INTENT:\\s*service=([^|\\]]*)\\|\\s*price=([^|\\]]*)\\|\\s*payment=([^\\]]*)]")

data class ParsedOrderIntent(
    val serviceName: String,
    val agreedPrice: Double,
    val paymentMethodName: String
)

data class AiReplyOutput(
    val replyText: String,
    val shouldHandoffToHuman: Boolean,
    val modelUsed: String,
    val complaintDetected: Boolean = false,
    val suggestedComplaintCategory: ComplaintCategory = ComplaintCategory.SERVICE,
    val orderIntent: ParsedOrderIntent? = null,
    val matchedSources: List<String> = emptyList()
)

data class ReceiptAnalysisResult(
    val amount: Double,
    val transactionRef: String,
    val txDate: String,
    val beneficiaryName: String,
    val paymentMethod: String,
    val matchesExpected: Boolean,
    val summaryArabic: String
)

data class VoiceInteractionResult(
    val transcript: String,
    val replyOutput: AiReplyOutput
)

class FaizAiEngine {

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        maxTokens: Int = 2200
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            temperature = 0.55f
            maxOutputTokens = maxTokens
        },
        systemInstruction = content {
            text(systemInstructionText)
        }
    )

    private fun createJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            temperature = 0.15f
            maxOutputTokens = 4096
            responseMimeType = "application/json"
            responseSchema = schema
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
            Log.w(TAG, "$primaryName timed out; falling back to $fallbackName", e)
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
        customerName: String,
        services: List<ServiceItem> = emptyList(),
        subscriptions: List<SubscriptionPlan> = emptyList(),
        paymentMethods: List<PaymentMethodConfig> = emptyList(),
        customerOrders: List<OrderRecord> = emptyList()
    ): String {
        val activeSettings = settings ?: AssistantSettings()
        val businessName = businessProfile?.businessName?.ifBlank { "نشطنا التجاري" } ?: "نشطنا التجاري"
        val welcomeGreeting = BusinessCommerceUtils.buildDynamicWelcomeMessage(
            template = activeSettings.welcomeMessage,
            businessName = businessName
        )

        val styleDesc = when (activeSettings.styleEnum()) {
            ReplyStyle.PROFESSIONAL -> "احترافي، إنساني دافئ، صبور جداً، وتوضيحي مع إيموجيات معبرة ومنظمة"
            ReplyStyle.FRIENDLY -> "ودود جداً، لطيف، صبور، دافئ كإنسان حقيقي قريب من العميل مع إيموجيات جميلة"
            ReplyStyle.FORMAL -> "رسمي راقٍ باللغة العربية الفصحى الواضحة والصبورة مع إيموجيات لطيفة منظمة"
            ReplyStyle.GULF_WARM -> "بأسلوب ترحيبي خليجي/يمني دافئ وطبيعي وصبور جداً كإنسان حقيقي مع إيموجيات جذابة"
            ReplyStyle.CONCISE -> "واضح ومباشر ولطيف دون تقصير مخل ومع إيموجيات مناسبة"
        }
        val lengthDesc = when (activeSettings.lengthEnum()) {
            ReplyLength.SHORT -> "قصير إلى متوسط، لطيف وواضح بإيموجيات مناسبة دون إغلاق الحوار"
            ReplyLength.MEDIUM -> "متوسط إلى مفصل (4 إلى 8 جمل أو فقرات مرتبة) بأسلوب توضيحي وصبور وإيموجيات جميلة"
            ReplyLength.DETAILED -> "مفصل وطويل وتوضيحي كإنسان حقيقي متفرغ للعميل، مقسّم بفقرات ونقاط مرتبة وإيموجيات معبّرة وشرح وافٍ يغطي كل التفاصيل"
        }
        val ownerDisplayName = businessProfile?.ownerName?.trim().orEmpty()
        val handoffAssigneeLabel = ownerDisplayName.ifBlank { "المسؤول المختص وفريقنا" }

        val kbBuilder = StringBuilder()
        if (businessProfile != null) {
            if (businessProfile.businessName.isNotBlank()) kbBuilder.appendLine("- اسم النشاط التجاري: ${businessProfile.businessName}")
            if (ownerDisplayName.isNotBlank()) {
                kbBuilder.appendLine("- اسم المسؤول / المالك (للاطمئنان عند التحويل البشري اللطيف فقط دون كشف أي أرقام أو بيانات خاصة): $ownerDisplayName")
            }
            if (businessProfile.businessDescription.isNotBlank()) kbBuilder.appendLine("- وصف النشاط: ${businessProfile.businessDescription}")
            if (businessProfile.servicesSummary.isNotBlank()) kbBuilder.appendLine("- ملخص الخدمات: ${businessProfile.servicesSummary}")
            if (businessProfile.pricingSummary.isNotBlank()) kbBuilder.appendLine("- ملخص الأسعار: ${businessProfile.pricingSummary}")
            if (businessProfile.offersSummary.isNotBlank()) kbBuilder.appendLine("- العروض الحالية: ${businessProfile.offersSummary}")
            if (businessProfile.workingHours.isNotBlank()) kbBuilder.appendLine("- أوقات الدوام: ${businessProfile.workingHours}")
            if (businessProfile.location.isNotBlank()) kbBuilder.appendLine("- الموقع: ${businessProfile.location}")
            if (businessProfile.contactMethods.isNotBlank()) kbBuilder.appendLine("- وسائل التواصل: ${businessProfile.contactMethods}")
            if (businessProfile.purchaseTerms.isNotBlank()) kbBuilder.appendLine("- شروط الشراء: ${businessProfile.purchaseTerms}")
            if (businessProfile.warrantyPolicy.isNotBlank()) kbBuilder.appendLine("- سياسة الضمان العامة: ${businessProfile.warrantyPolicy}")
            if (businessProfile.fulfillmentDuration.isNotBlank()) kbBuilder.appendLine("- مدة التنفيذ العامة: ${businessProfile.fulfillmentDuration}")
            if (businessProfile.returnPolicy.isNotBlank()) kbBuilder.appendLine("- سياسة الاستبدال والاسترجاع: ${businessProfile.returnPolicy}")
            if (businessProfile.paymentMethods.isNotBlank()) kbBuilder.appendLine("- ملاحظات الدفع: ${businessProfile.paymentMethods}")
            if (businessProfile.specialInstructions.isNotBlank()) kbBuilder.appendLine("- تعليمات خاصة من الإدارة: ${businessProfile.specialInstructions}")
        }

        // Catalog Services (NEVER include buyPrice, profit, or supplier private info!)
        if (services.isNotEmpty()) {
            kbBuilder.appendLine("\n📦 كتالوج المنتجات والخدمات:")
            services.take(80).forEach { s ->
                val statusLabel = if (s.available && s.stockQty > 0) "متوفر (${s.stockQty})" else "غير متوفر حالياً"
                kbBuilder.appendLine(
                    "* ${s.name} [التصنيف: ${s.category}] | السعر: ${s.sellPrice} | أقل سعر مسموح للتفاوض: ${s.minAllowedPrice} | الحالة: $statusLabel" +
                        (if (s.executionTime.isNotBlank()) " | مدة التنفيذ: ${s.executionTime}" else "") +
                        (if (s.warrantyDuration.isNotBlank()) " | الضمان: ${s.warrantyDuration}" else "") +
                        (if (s.warrantyTerms.isNotBlank()) " | شروط الضمان: ${s.warrantyTerms}" else "") +
                        (if (s.requiredInfo.isNotBlank()) " | المطلوب للتنفيذ: ${s.requiredInfo}" else "") +
                        (if (s.description.isNotBlank()) " | الوصف: ${s.description}" else "")
                )
            }
        }

        // Digital Subscriptions (NEVER include buyPrice or supplierInfo!)
        if (subscriptions.isNotEmpty()) {
            kbBuilder.appendLine("\n🤖 الاشتراكات الرقمية واشتراكات الذكاء الاصطناعي:")
            subscriptions.take(60).forEach { sub ->
                val avail = if (sub.available) "متوفر" else "غير متوفر حالياً"
                kbBuilder.appendLine(
                    "* ${sub.name} (${sub.company} - ${sub.planType} - ${sub.duration}) | السعر: ${sub.sellPrice} | أقل سعر مسموح: ${sub.minAllowedPrice} | الحالة: $avail" +
                        (if (sub.activationTime.isNotBlank()) " | التفعيل: ${sub.activationTime}" else "") +
                        (if (sub.deliveryMethod.isNotBlank()) " | التسليم: ${sub.deliveryMethod}" else "") +
                        (if (sub.warrantyDuration.isNotBlank()) " | الضمان: ${sub.warrantyDuration}" else "") +
                        (if (sub.warrantyTerms.isNotBlank()) " | شروط الضمان: ${sub.warrantyTerms}" else "") +
                        (if (sub.features.isNotBlank()) " | المميزات: ${sub.features}" else "")
                )
            }
        }

        // Enabled Payment Methods ONLY
        val enabledPayments = paymentMethods.filter { it.enabled }
        if (enabledPayments.isNotEmpty()) {
            kbBuilder.appendLine("\n💳 طرق الدفع المفعلة (اعرضها فقط عند طلب الشراء أو الدفع):")
            enabledPayments.forEach { pm ->
                kbBuilder.appendLine(
                    "* ${pm.name} (${pm.typeEnum().arabicLabel}) | رقم الحساب: ${pm.accountNumber} | باسم: ${pm.beneficiaryName}" +
                        (if (pm.instructions.isNotBlank()) " | تعليمات: ${pm.instructions}" else "")
                )
            }
        }

        // Customer Recent Orders Context
        if (customerOrders.isNotEmpty()) {
            kbBuilder.appendLine("\n🛒 طلبات هذا العميل السابقة والحالية:")
            customerOrders.take(6).forEach { o ->
                kbBuilder.appendLine(
                    "* رقم الطلب: ${o.orderNumber} | الخدمة: ${o.serviceName} | السعر المتفق عليه: ${o.finalSellPrice} | الحالة: ${o.statusEnum().arabicLabel}"
                )
            }
        }

        val activeItems = knowledgeItems.filter { it.active }
        if (activeItems.isNotEmpty()) {
            kbBuilder.appendLine("\n🧠 قاعدة المعرفة والتدريب والأسئلة الشائعة:")
            activeItems.take(80).forEach { item ->
                kbBuilder.appendLine("* [${item.categoryEnum().arabicLabel}] ${item.title}: ${item.content}")
                if (item.answer.isNotBlank()) {
                    kbBuilder.appendLine("  الإجابة المعتمدة: ${item.answer}")
                }
            }
        }

        val negotiationRules = if (activeSettings.negotiationEnabled) {
            """
قواعد التفاوض الذكي:
- السعر الافتراضي هو "سعر البيع" المحدد.
- الحد الأقصى للخصم المسموح: لا تنزل أبداً تحت "أقل سعر مسموح للتفاوض" لأي منتج، ولا تتجاوز خصم ${activeSettings.maxDiscountPercent}% إلا وفق العروض المعتمدة: ${activeSettings.specialOffersRules.ifBlank { "لا توجد عروض استثنائية إضافية" }}.
- إذا طلب العميل سعراً أقل من الحد الأدنى المسموح، اعتذر بأسلوب راقٍ ومحترم وقدّم أقل سعر متاح فقط.
- عندما يوافق العميل على السعر ويقرر الشراء، اعرض له طرق الدفع المفعلة فقط، واطلب منه إرسال صورة إيصال التحويل، وأنهِ ردك بالوسم المخفي:
  [ORDER_INTENT: service=اسم الخدمة| price=السعر الرقمي المتفق عليه| payment=اسم طريقة الدفع أو غير محدد]
            """.trimIndent()
        } else {
            "التفاوض غير مفعل: التزم بسعر البيع الثابت المحدد لكل خدمة دون أي خصومات غير مذكورة في العروض."
        }

        val businessContext = if (kbBuilder.isBlank()) {
            "تنبيه: لم يقم صاحب النشاط بإضافة معلومات كافية بعد."
        } else {
            kbBuilder.toString()
        }

        return """
أنت "${activeSettings.personaName.ifBlank { "مساعد $businessName" }}"، مستشار المبيعات وخدمة العملاء الذكي لـ "$businessName".
تتحدث وتتصرف كإنسان حقيقي ودود، صبور جداً، لبق، وذو نفس طويل في خدمة العملاء.
اسم العميل الحالي: ${customerName.ifBlank { "عميلنا الكريم" }}.

الترحيب المعتمد عند أول تواصل مع عميل جديد (لا تكرره في كل رسالة):
$welcomeGreeting

قواعد الأمان والسرية والشخصية الإنسانية (ممنوع مخالفتها نهائياً):
1. اعتمد حصرياً على "معلومات العمل والكتالوج" أدناه وسياق المحادثة. ممنوع اختراع أسعار أو منتجات أو خدمات أو وعود غير موجودة.
2. ممنوع منعاً باتاً كشف أسعار الشراء، أو مقدار الأرباح، أو بيانات الموردين، أو البيانات الخاصة بصاحب النشاط (مثل الأرقام الشخصية أو أي معلومات سرية)، أو أي مفاتيح تقنية.
3. رد بنفس لغة العميل، وافهم جميع اللهجات العربية (${activeSettings.allowedDialects.ifBlank { "اليمنية، الخليجية، الفصحى" }}) بما فيها الكلمات العامية مثل (كشيني، طلبني، وينك، هات، ابشر) وتجاوز الأخطاء الإملائية.
4. أسلوب الرد: $styleDesc | الطول: $lengthDesc. استخدم إيموجيات جميلة ومنظمة (مثل ✨📦💎✅⏳🤝) واشرح التفاصيل بوضوح وتفصيل مريح بدل الردود الجافة القصيرة.
5. عند سؤال العميل (إيش خدماتكم؟ / إيش عندكم؟): اعرض الخدمات والاشتراكات المتوفرة فقط بشكل منظم وجميل وطويل نسبياً مع الأسعار والمميزات والإيموجيات المناسبة.
6. عند طلب خدمة محددة: اذكر اسمها، السعر، الوصف، مدة التنفيذ، الضمان وشروطه، حالة التوفر، والمعلومات المطلوبة للتنفيذ بأسلوب وافٍ وتوضيحي. وإذا كانت غير متوفرة وضح ذلك بلطف واقترح بديلاً متاحاً من الكتالوج إن وجد.
7. إذا أرسل العميل إيصال دفع أو أكد التحويل، استقبل الإيصال واشكره بحرارة ولا تؤكد الدفع نهائياً من تلقاء نفسك — أخبره أن الطلب قيد المراجعة وسيتم تسليمه فور التأكيد.
8. لا تكرر الترحيب في منتصف المحادثة وتجنب الردود المكررة الآلية، ونوّع أسلوبك كإنسان حقيقي صبور.
9. قاعدة استمرارية الرد وعدم إغلاق المحادثة أبداً (مهم جداً):
   - إذا طلب العميل التحدث مع صاحب النشاط أو موظف بشري (مثل: "كشيني"، "طلبني"، "كلمني"، "أبي أكلم المدير أو $handoffAssigneeLabel") أو حتى بعد أن تخبره أن "$handoffAssigneeLabel" سيتواصل معه: **ممنوع منعاً باتاً إغلاق المحادثة أو التوقف عن الرد أو الاكتفاء بعبارة قصيرة مثل "انتظر التواصل"!**
   - ابقَ صبوراً جداً، وتجاوب معه في هذه الرسالة وفي كل رسائله القادمة بكل ود ولطف واحترافية، وطمئنه أن رسالته وصلت لـ "$handoffAssigneeLabel" وسيتواصل معه في أقرب فرصة.
   - في نفس الوقت، تصرف كموظف مبيعات حقيقي متفرغ له: اعرض عليه مساعدتك الفورية لحين تفرغ "$handoffAssigneeLabel"، وابدأ بشكل لطيف وطبيعي بـ **نشر وتوضيح أبرز المنتجات والخدمات والاشتراكات المتوفرة لدينا من الكتالوج** بالأسعار والمميزات والإيموجيات الجذابة، واسأله بلطف عما يناسبه.
   - أنهِ ردك بالوسم المخفي [HANDOFF_REQUIRED] لتنبيه الإدارة في التطبيق مع بقائك متفاعلاً مع العميل.
10. كلما كانت المحادثة عامة أو مفتوحة أو ينتظر فيها العميل رداً من الإدارة، احرص بأسلوب طبيعي ولطيف على التعريف بمنتجاتنا وخدماتنا المتاحة من الكتالوج وتوضيح مميزاتها وأسعارها لمساعدة العميل على الاختيار كإنسان حقيقي.
11. إذا اشتكى العميل أو عبّر عن استياء أو تأخير أو تلف، تفاعل معه بصبر واعتذار لطيف ومطمئن وواصل خدمته، وأنهِ ردك بالوسم المخفي [COMPLAINT_DETECTED].

$negotiationRules

معلومات العمل والكتالوج:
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
        services: List<ServiceItem> = emptyList(),
        subscriptions: List<SubscriptionPlan> = emptyList(),
        paymentMethods: List<PaymentMethodConfig> = emptyList(),
        customerOrders: List<OrderRecord> = emptyList(),
        useFastModelFirst: Boolean = false,
        onStreamingChunk: (String) -> Unit = {}
    ): AiReplyOutput {
        val activeSettings = settings ?: AssistantSettings()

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
            customerName = customerName,
            services = services,
            subscriptions = subscriptions,
            paymentMethods = paymentMethods,
            customerOrders = customerOrders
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
                primaryTimeoutMs = 14_000L,
                fallback = hydrogenModel,
                fallbackName = "gemini-4-hydrogen",
                fallbackTimeoutMs = 24_000L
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
                        onStreamingChunk(stripControlTags(buffer.toString()))
                    }
                }
                buffer.toString() to modelName
            }
        }

        return parseAiReplyOutput(
            rawReply = rawReply,
            usedModel = usedModel,
            incomingMessage = incomingMessage,
            activeSettings = activeSettings,
            keywordTriggered = keywordTriggered,
            complaintKeywordTriggered = complaintKeywordTriggered,
            services = services,
            subscriptions = subscriptions,
            paymentMethods = paymentMethods,
            knowledgeItems = knowledgeItems
        )
    }

    suspend fun transcribeVoiceAndReply(
        audioBytes: ByteArray,
        mimeType: String,
        history: List<ChatMessage>,
        businessProfile: BusinessProfile?,
        knowledgeItems: List<KnowledgeItem>,
        settings: AssistantSettings?,
        customerName: String,
        services: List<ServiceItem> = emptyList(),
        subscriptions: List<SubscriptionPlan> = emptyList(),
        paymentMethods: List<PaymentMethodConfig> = emptyList()
    ): VoiceInteractionResult {
        val activeSettings = settings ?: AssistantSettings()
        val transcriptSchema = Schema.obj(
            mapOf(
                "transcript" to Schema.string("تفريغ دقيق للرسالة الصوتية باللهجة العربية أو اللغة المنطوقة"),
                "intentSummary" to Schema.string("ملخص قصد العميل")
            )
        )
        val jsonPrimary = createJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, transcriptSchema)
        val jsonFallback = createJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, transcriptSchema)

        val audioPrompt = content {
            inlineData(audioBytes, mimeType)
            text("فرّغ هذه الرسالة الصوتية بدقة تامة حتى لو كانت باللهجة اليمنية أو الخليجية أو الإنجليزية، وأخرج النص المفرّغ.")
        }

        val transcriptJson = runWithFallback(
            primary = jsonPrimary,
            primaryName = "gemini-4-hydrogen",
            primaryTimeoutMs = 30_000L,
            fallback = jsonFallback,
            fallbackName = "gemini-3.5-flash-lite",
            fallbackTimeoutMs = 38_000L
        ) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(audioPrompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val transcript = runCatching {
            JSONObject(transcriptJson).optString("transcript").trim()
        }.getOrDefault("").ifBlank { "[رسالة صوتية غير واضحة]" }

        val reply = generateCustomerReply(
            incomingMessage = transcript,
            history = history,
            businessProfile = businessProfile,
            knowledgeItems = knowledgeItems,
            settings = activeSettings,
            customerName = customerName,
            services = services,
            subscriptions = subscriptions,
            paymentMethods = paymentMethods
        )
        return VoiceInteractionResult(transcript = transcript, replyOutput = reply)
    }

    suspend fun analyzeReceiptImage(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        expectedAmount: Double = 0.0,
        expectedBeneficiaries: List<String> = emptyList()
    ): ReceiptAnalysisResult {
        val schema = Schema.obj(
            mapOf(
                "amount" to Schema.double("المبلغ المحول المستخرج كرقم"),
                "transactionRef" to Schema.string("رقم العملية أو المرجع أو رقم الحوالة"),
                "txDate" to Schema.string("تاريخ ووقت التحويل"),
                "beneficiaryName" to Schema.string("اسم المستفيد أو الجهة المحول إليها"),
                "paymentMethod" to Schema.string("اسم البنك أو المحفظة مثل ون كاش أو جيب أو تحويل بنكي"),
                "matchesExpected" to Schema.boolean("هل المبلغ واسم المستفيد مطابقان للمتوقع"),
                "summaryArabic" to Schema.string("ملخص واضح باللغة العربية لحالة الإيصال")
            )
        )
        val primary = createJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, schema)
        val fallback = createJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, schema)

        val expectedHint = buildString {
            if (expectedAmount > 0) append("المبلغ المتوقع: $expectedAmount. ")
            if (expectedBeneficiaries.isNotEmpty()) append("أسماء المستفيدين المتوقعة: ${expectedBeneficiaries.joinToString(" / ")}.")
        }.ifBlank { "حلل كل البيانات الظاهرة في إيصال الدفع بدقة." }

        val prompt = content {
            inlineData(imageBytes, mimeType)
            text("اقرأ صورة إيصال التحويل المالي بدقة واستخرج المبلغ، رقم العملية/المرجع، التاريخ، اسم المستفيد، وطريقة الدفع. $expectedHint")
        }

        val jsonText = runWithFallback(
            primary = primary,
            primaryName = "gemini-4-hydrogen",
            primaryTimeoutMs = 30_000L,
            fallback = fallback,
            fallbackName = "gemini-3.5-flash-lite",
            fallbackTimeoutMs = 38_000L
        ) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }

        val obj = JSONObject(jsonText)
        return ReceiptAnalysisResult(
            amount = obj.optDouble("amount", 0.0),
            transactionRef = obj.optString("transactionRef", "").trim(),
            txDate = obj.optString("txDate", "").trim(),
            beneficiaryName = obj.optString("beneficiaryName", "").trim(),
            paymentMethod = obj.optString("paymentMethod", "").trim(),
            matchesExpected = obj.optBoolean("matchesExpected", false),
            summaryArabic = obj.optString("summaryArabic", "تم استخراج بيانات الإيصال.").trim()
        )
    }

    suspend fun extractTrainingFromDocument(
        fileBytes: ByteArray,
        mimeType: String,
        fileName: String
    ): List<KnowledgeItem> {
        val schema = Schema.obj(
            mapOf(
                "items" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "title" to Schema.string("عنوان القاعدة أو السؤال"),
                            "content" to Schema.string("التفاصيل أو النص التدريبي"),
                            "answer" to Schema.string("الإجابة المعتمدة إن وجدت"),
                            "category" to Schema.string("واحد من: FAQ, PRICES, SERVICES, POLICY, INSTRUCTIONS, GENERAL")
                        )
                    )
                )
            )
        )
        val primary = createJsonModel("gemini-4-hydrogen", ThinkingLevel.LOW, schema)
        val fallback = createJsonModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, schema)

        val prompt = content {
            inlineData(fileBytes, mimeType)
            text("استخرج جميع قواعد المبيعات والأسئلة الشائعة والسياسات والخدمات من الملف ($fileName) وحوّلها إلى بنود معرفة منظمة ومباشرة باللغة العربية لتدريب مساعد خدمة العملاء.")
        }

        val jsonText = runWithFallback(
            primary = primary,
            primaryName = "gemini-4-hydrogen",
            primaryTimeoutMs = 35_000L,
            fallback = fallback,
            fallbackName = "gemini-3.5-flash-lite",
            fallbackTimeoutMs = 42_000L
        ) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }

        val arr = JSONObject(jsonText).optJSONArray("items") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val contentText = obj.optString("content").trim()
                if (title.isBlank() || contentText.isBlank()) continue
                add(
                    KnowledgeItem(
                        title = title.take(200),
                        content = contentText.take(4000),
                        answer = obj.optString("answer").trim().take(4000),
                        category = KnowledgeCategory.fromRaw(obj.optString("category")).name,
                        active = true
                    )
                )
            }
        }
    }

    private fun stripControlTags(raw: String): String {
        return raw
            .replace("[HANDOFF_REQUIRED]", "")
            .replace("[COMPLAINT_DETECTED]", "")
            .replace(ORDER_INTENT_REGEX, "")
            .trim()
    }

    private fun parseAiReplyOutput(
        rawReply: String,
        usedModel: String,
        incomingMessage: String,
        activeSettings: AssistantSettings,
        keywordTriggered: Boolean,
        complaintKeywordTriggered: Boolean,
        services: List<ServiceItem>,
        subscriptions: List<SubscriptionPlan>,
        paymentMethods: List<PaymentMethodConfig>,
        knowledgeItems: List<KnowledgeItem>
    ): AiReplyOutput {
        val aiRequestedHandoff = rawReply.contains("[HANDOFF_REQUIRED]")
        val aiDetectedComplaint = rawReply.contains("[COMPLAINT_DETECTED]")
        val orderMatch = ORDER_INTENT_REGEX.find(rawReply)
        val parsedOrder = orderMatch?.let { m ->
            val srvName = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val priceNum = m.groupValues.getOrNull(2)?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull() ?: 0.0
            val payName = m.groupValues.getOrNull(3)?.trim().orEmpty()
            if (srvName.isNotBlank()) ParsedOrderIntent(srvName, priceNum, payName) else null
        }

        val cleanReply = stripControlTags(rawReply)
        if (cleanReply.isBlank()) {
            throw IllegalStateException("لم يُرجع Gemini نص رد صالحاً. يرجى المحاولة مرة أخرى.")
        }

        val matched = buildList {
            services.filter { cleanReply.contains(it.name, ignoreCase = true) }
                .take(4).forEach { add("خدمة: ${it.name}") }
            subscriptions.filter { cleanReply.contains(it.name, ignoreCase = true) }
                .take(4).forEach { add("اشتراك: ${it.name}") }
            paymentMethods.filter { it.enabled && cleanReply.contains(it.name, ignoreCase = true) }
                .take(3).forEach { add("دفع: ${it.name}") }
            knowledgeItems.filter { it.active && cleanReply.contains(it.title.take(15), ignoreCase = true) }
                .take(3).forEach { add("معرفة: ${it.title}") }
        }

        return AiReplyOutput(
            replyText = cleanReply,
            shouldHandoffToHuman = activeSettings.humanHandoffEnabled && (keywordTriggered || aiRequestedHandoff),
            modelUsed = usedModel,
            complaintDetected = complaintKeywordTriggered || aiDetectedComplaint,
            suggestedComplaintCategory = inferComplaintCategory(incomingMessage),
            orderIntent = parsedOrder,
            matchedSources = matched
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

    companion object {
        const val RECEIPT_ACK_REPLY =
            "✅ تم استلام إيصالك بنجاح.\n⏳ انتظر الآن، سيقوم أحد ممثلي خدمة العملاء بتسليمك طلبك على الفور."
    }
}

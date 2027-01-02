package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ai.FaizAiEngine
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
import com.example.data.model.UiState
import com.example.data.model.WhatsAppConfig
import com.example.data.model.WhatsAppConnectionMode
import com.example.data.model.WorkspaceProfile
import com.example.data.network.WhatsAppCloudClient
import com.example.data.network.WhatsAppSendResult
import com.example.data.repository.CommerceRepository
import com.example.data.repository.FaizRepository
import com.example.data.util.BusinessCommerceUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "FaizViewModel"
private const val STOP_TIMEOUT_MS = 5000L

data class ActionBanner(
    val message: String,
    val isError: Boolean = false
)

class FaizViewModel(
    private val repository: FaizRepository,
    private val whatsAppClient: WhatsAppCloudClient,
    private val aiEngine: FaizAiEngine,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    private val commerceRepository: CommerceRepository? = null
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing Firestore stream", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "تعذر قراءة البيانات من Firestore"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initial
            )

    val workspaceState: StateFlow<UiState<WorkspaceProfile?>> =
        repository.observeWorkspaceProfile(currentUserId).toUiStateFlow()

    val businessProfileState: StateFlow<UiState<BusinessProfile?>> =
        repository.observeBusinessProfile(currentUserId).toUiStateFlow()

    val knowledgeItemsState: StateFlow<UiState<List<KnowledgeItem>>> =
        repository.observeKnowledgeItems(currentUserId).toUiStateFlow()

    val whatsAppConfigState: StateFlow<UiState<WhatsAppConfig?>> =
        repository.observeWhatsAppConfig(currentUserId).toUiStateFlow()

    val assistantSettingsState: StateFlow<UiState<AssistantSettings?>> =
        repository.observeAssistantSettings(currentUserId).toUiStateFlow()

    val customersState: StateFlow<UiState<List<Customer>>> =
        repository.observeCustomers(currentUserId).toUiStateFlow()

    val logsState: StateFlow<UiState<List<ActivityLog>>> =
        repository.observeActivityLogs(currentUserId).toUiStateFlow()

    val complaintsState: StateFlow<UiState<List<CustomerComplaint>>> =
        repository.observeComplaints(currentUserId).toUiStateFlow()

    private val _banner = MutableStateFlow<ActionBanner?>(null)
    val banner: StateFlow<ActionBanner?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _aiTestState = MutableStateFlow<UiState<String>>(UiState.Success(""))
    val aiTestState: StateFlow<UiState<String>> = _aiTestState.asStateFlow()

    private val _aiTestSources = MutableStateFlow<List<String>>(emptyList())
    val aiTestSources: StateFlow<List<String>> = _aiTestSources.asStateFlow()

    private val _streamingDraft = MutableStateFlow("")
    val streamingDraft: StateFlow<String> = _streamingDraft.asStateFlow()

    private val _backendHealthStatus = MutableStateFlow<String?>(null)
    val backendHealthStatus: StateFlow<String?> = _backendHealthStatus.asStateFlow()

    fun saveBusinessBranding(
        businessName: String,
        logoData: String,
        themeAccent: String
    ) {
        val currentProfile = (businessProfileState.value as? UiState.Success)?.data ?: BusinessProfile()
        val updated = currentProfile.copy(
            businessName = businessName.ifBlank { currentProfile.businessName.ifBlank { "FAIZ AI" } },
            logoData = logoData,
            themeAccent = themeAccent
        )
        saveBusinessProfile(updated)
    }

    init {
        viewModelScope.launch {
            repository.ensureWorkspaceInitialized(
                userId = currentUserId,
                ownerName = initialDisplayName,
                email = initialEmail
            ).onFailure { err ->
                _banner.value = ActionBanner(
                    err.localizedMessage ?: "تعذر تهيئة مساحة العمل في Firestore",
                    isError = true
                )
            }
        }
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun observeCustomerMessages(customerId: String): Flow<UiState<List<ChatMessage>>> =
        repository.observeMessages(currentUserId, customerId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "تعذر تحميل رسائل المحادثة"))
            }

    fun toggleAssistant(active: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.setAssistantActive(currentUserId, active)
                .onSuccess {
                    _banner.value = ActionBanner(
                        if (active) "تم تشغيل المساعد الذكي FAIZ AI" else "تم إيقاف المساعد الذكي"
                    )
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "تعذر تحديث حالة المساعد", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun saveBusinessProfile(profile: BusinessProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveBusinessProfile(currentUserId, profile)
                .onSuccess {
                    _banner.value = ActionBanner("تم حفظ معلومات العمل في Firestore بنجاح")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "فشل حفظ معلومات العمل", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun saveKnowledgeItem(item: KnowledgeItem) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveKnowledgeItem(currentUserId, item)
                .onSuccess {
                    _banner.value = ActionBanner("تم حفظ المعلومة بنجاح")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "فشل حفظ المعلومة", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun deleteKnowledgeItem(itemId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteKnowledgeItem(currentUserId, itemId)
                .onSuccess {
                    _banner.value = ActionBanner("تم حذف المعلومة")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "تعذر حذف المعلومة", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun testGeminiWithBusinessInfo(
        question: String,
        services: List<ServiceItem> = emptyList(),
        subscriptions: List<SubscriptionPlan> = emptyList(),
        paymentMethods: List<PaymentMethodConfig> = emptyList()
    ) {
        if (question.isBlank()) {
            _banner.value = ActionBanner("يرجى كتابة سؤال العميل أولاً لاختبار Gemini", isError = true)
            return
        }
        viewModelScope.launch {
            _aiTestState.value = UiState.Loading
            _aiTestSources.value = emptyList()
            try {
                val businessProfile = (businessProfileState.value as? UiState.Success)?.data
                val knowledge = (knowledgeItemsState.value as? UiState.Success)?.data.orEmpty()
                val settings = (assistantSettingsState.value as? UiState.Success)?.data
                val result = aiEngine.generateCustomerReply(
                    incomingMessage = question,
                    history = emptyList(),
                    businessProfile = businessProfile,
                    knowledgeItems = knowledge,
                    settings = settings,
                    customerName = "عميل تجريبي",
                    services = services,
                    subscriptions = subscriptions,
                    paymentMethods = paymentMethods,
                    onStreamingChunk = { partial ->
                        _aiTestState.value = UiState.Success(partial)
                    }
                )
                val suffix = buildString {
                    if (result.shouldHandoffToHuman) {
                        append("\n\n[ملاحظة النظام: تم اكتشاف حاجة لتحويل المحادثة إلى موظف بشري]")
                    }
                    result.orderIntent?.let { intent ->
                        append("\n[تم اكتشاف نية شراء: ${intent.serviceName} بسعر ${intent.agreedPrice}]")
                    }
                }
                _aiTestSources.value = result.matchedSources
                _aiTestState.value = UiState.Success(result.replyText + suffix)
                repository.logActivity(
                    userId = currentUserId,
                    eventType = LogEventType.AI_REPLY,
                    title = "اختبار Gemini على معلومات العمل",
                    details = "النموذج: ${result.modelUsed}",
                    status = LogStatus.SUCCESS
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI test timed out", e)
                _aiTestState.value = UiState.Error("انتهت مهلة الاتصال بنموذج Gemini. يرجى المحاولة مرة أخرى.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI test failed", e)
                _aiTestState.value = UiState.Error(e.localizedMessage ?: "تعذر الاتصال بـ Gemini AI")
            }
        }
    }

    fun saveWhatsAppConfig(config: WhatsAppConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveWhatsAppConfig(currentUserId, config)
                .onSuccess {
                    _banner.value = ActionBanner("تم حفظ بيانات ربط واتساب بنجاح")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "تعذر حفظ إعدادات واتساب", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun testAndSaveWhatsAppConnection(config: WhatsAppConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = whatsAppClient.verifyConnection(config.phoneNumberId, config.accessToken)
            val updated = if (result.success) {
                config.copy(
                    connectionStatus = ConnectionStatus.CONNECTED.name,
                    verifiedPhoneName = result.verifiedName,
                    verifiedDisplayNumber = result.displayPhoneNumber,
                    lastError = ""
                )
            } else {
                config.copy(
                    connectionStatus = ConnectionStatus.ERROR.name,
                    lastError = result.errorMessage
                )
            }
            repository.saveWhatsAppConfig(currentUserId, updated)
            repository.logActivity(
                userId = currentUserId,
                eventType = LogEventType.WHATSAPP_CONNECT,
                title = if (result.success) "نجح اتصال WhatsApp Cloud API الحقيقي" else "فشل التحقق من اتصال واتساب",
                details = if (result.success) "${result.verifiedName} (${result.displayPhoneNumber})" else result.errorMessage,
                status = if (result.success) LogStatus.SUCCESS else LogStatus.ERROR
            )
            _banner.value = if (result.success) {
                ActionBanner("تم التحقق الفعلي بنجاح: ${result.displayPhoneNumber} (${result.verifiedName})")
            } else {
                ActionBanner(result.errorMessage, isError = true)
            }
            _isBusy.value = false
        }
    }

    fun checkCloudRunBackend(backendUrl: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val resolved = resolveBackendUrl(backendUrl)
            val res = whatsAppClient.checkCloudRunHealth(resolved)
            _backendHealthStatus.value = if (res.healthy) {
                "متصل: ${res.statusText}"
            } else {
                "غير متاح: ${res.errorMessage}"
            }
            _banner.value = if (res.healthy) {
                ActionBanner("خادم Cloud Run يستجيب بنجاح")
            } else {
                ActionBanner(res.errorMessage, isError = true)
            }
            _isBusy.value = false
        }
    }

    fun resolveBackendUrl(customUrl: String = ""): String {
        val currentConfigUrl = (whatsAppConfigState.value as? UiState.Success)?.data?.backendUrl.orEmpty()
        return customUrl.trim()
            .ifBlank { currentConfigUrl.trim() }
            .ifBlank { BuildConfig.FAIZ_BACKEND_URL.trim() }
    }

    private suspend fun getFirebaseIdToken(): String? = runCatching {
        Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
    }.getOrNull()

    fun requestLinkedDevicePairingCode(phoneNumber: String, customBackendUrl: String) {
        val cleanDigits = phoneNumber.replace(Regex("[^0-9]"), "")
        if (cleanDigits.length !in 8..15) {
            _banner.value = ActionBanner(
                "يرجى إدخال رقم الجوال بالصيغة الدولية مع رمز الدولة (مثال: 967771234567 أو 966501234567).",
                isError = true
            )
            return
        }
        val backendUrl = resolveBackendUrl(customBackendUrl)
        if (backendUrl.isBlank()) {
            _banner.value = ActionBanner(
                "يرجى إدخال رابط خادم FAIZ AI السحابي أولاً لتوليد كود الربط المكون من 8 أحرف.",
                isError = true
            )
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val idToken = getFirebaseIdToken()
            if (idToken.isNullOrBlank()) {
                _banner.value = ActionBanner("يرجى تسجيل الدخول بحساب Google أولاً.", isError = true)
                _isBusy.value = false
                return@launch
            }

            val existing = (whatsAppConfigState.value as? UiState.Success)?.data ?: WhatsAppConfig()
            val result = whatsAppClient.requestLinkedDevicePairing(
                backendUrl = backendUrl,
                idToken = idToken,
                phoneNumber = cleanDigits
            )

            val updated = if (result.success) {
                existing.copy(
                    backendUrl = backendUrl,
                    connectionMode = WhatsAppConnectionMode.LINKED_DEVICE.name,
                    linkedPhoneNumber = result.phoneNumber.ifBlank { cleanDigits },
                    linkedStatus = result.status.ifBlank { LinkedDeviceStatus.PAIRING_PENDING.name },
                    linkedPairingCode = result.pairingCode,
                    linkedDeviceName = result.deviceName,
                    linkedError = ""
                )
            } else {
                existing.copy(
                    backendUrl = backendUrl,
                    connectionMode = WhatsAppConnectionMode.LINKED_DEVICE.name,
                    linkedPhoneNumber = cleanDigits,
                    linkedStatus = LinkedDeviceStatus.ERROR.name,
                    linkedError = result.errorMessage
                )
            }

            repository.saveWhatsAppConfig(currentUserId, updated)
            repository.logActivity(
                userId = currentUserId,
                eventType = LogEventType.WHATSAPP_CONNECT,
                title = if (result.success) "إنشاء كود ربط واتساب (8 أحرف)" else "تعذر إنشاء كود ربط واتساب",
                details = if (result.success) "للرقم: +$cleanDigits" else result.errorMessage,
                status = if (result.success) LogStatus.SUCCESS else LogStatus.ERROR
            )
            _banner.value = if (result.success) {
                if (result.pairingCode.isNotBlank()) {
                    ActionBanner("تم إنشاء الكود ${result.pairingCode} — أدخله الآن في واتساب ← الأجهزة المرتبطة")
                } else {
                    ActionBanner("حسابك مرتبط بالفعل بالرقم +${result.phoneNumber}")
                }
            } else {
                ActionBanner(result.errorMessage, isError = true)
            }
            _isBusy.value = false
        }
    }

    fun refreshLinkedDeviceStatus(customBackendUrl: String) {
        val backendUrl = resolveBackendUrl(customBackendUrl)
        if (backendUrl.isBlank()) {
            _banner.value = ActionBanner("أدخل رابط خادم FAIZ AI أولاً للتحقق من حالة الربط.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val idToken = getFirebaseIdToken()
            if (idToken.isNullOrBlank()) {
                _banner.value = ActionBanner("يرجى تسجيل الدخول بحساب Google أولاً.", isError = true)
                _isBusy.value = false
                return@launch
            }
            val result = whatsAppClient.getLinkedDeviceStatus(backendUrl, idToken)
            val existing = (whatsAppConfigState.value as? UiState.Success)?.data ?: WhatsAppConfig()
            if (result.success) {
                val updated = existing.copy(
                    backendUrl = backendUrl,
                    linkedStatus = result.status.ifBlank { LinkedDeviceStatus.DISCONNECTED.name },
                    linkedPairingCode = result.pairingCode,
                    linkedPhoneNumber = result.phoneNumber.ifBlank { existing.linkedPhoneNumber },
                    linkedDeviceName = result.deviceName.ifBlank { existing.linkedDeviceName },
                    linkedError = result.lastError
                )
                repository.saveWhatsAppConfig(currentUserId, updated)
                val statusEnum = LinkedDeviceStatus.fromRaw(updated.linkedStatus)
                _banner.value = ActionBanner(
                    when (statusEnum) {
                        LinkedDeviceStatus.CONNECTED -> "تم ربط جهازك بنجاح! يظهر الآن «يكتب الآن» عند رد المساعد."
                        LinkedDeviceStatus.PAIRING_PENDING -> "بانتظار إدخال الكود في واتساب ← الأجهزة المرتبطة."
                        LinkedDeviceStatus.CONNECTING -> "جاري إتمام الاتصال بواتساب..."
                        else -> "الحالة الحالية: ${statusEnum.arabicLabel}"
                    }
                )
            } else {
                _banner.value = ActionBanner(result.errorMessage, isError = true)
            }
            _isBusy.value = false
        }
    }

    fun disconnectLinkedDevice(customBackendUrl: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val backendUrl = resolveBackendUrl(customBackendUrl)
            val idToken = getFirebaseIdToken()
            if (backendUrl.isNotBlank() && !idToken.isNullOrBlank()) {
                whatsAppClient.disconnectLinkedDevice(backendUrl, idToken)
            }
            val existing = (whatsAppConfigState.value as? UiState.Success)?.data ?: WhatsAppConfig()
            repository.saveWhatsAppConfig(
                currentUserId,
                existing.copy(
                    linkedStatus = LinkedDeviceStatus.DISCONNECTED.name,
                    linkedPairingCode = "",
                    linkedDeviceName = "",
                    linkedError = ""
                )
            )
            repository.logActivity(
                userId = currentUserId,
                eventType = LogEventType.WHATSAPP_CONNECT,
                title = "تم إلغاء ربط الجهاز المرتبط",
                details = existing.linkedPhoneNumber,
                status = LogStatus.WARNING
            )
            _banner.value = ActionBanner("تم إلغاء ربط واتساب من هذا الحساب بنجاح")
            _isBusy.value = false
        }
    }

    private suspend fun dispatchCloudWhatsAppMessage(
        config: WhatsAppConfig?,
        recipientPhone: String,
        text: String
    ): WhatsAppSendResult {
        if (config?.statusEnum() == ConnectionStatus.CONNECTED) {
            return whatsAppClient.sendTextMessage(
                phoneNumberId = config.phoneNumberId,
                accessToken = config.accessToken,
                recipientPhone = recipientPhone,
                text = text
            )
        }
        if (config?.linkedStatusEnum() == LinkedDeviceStatus.CONNECTED) {
            val idToken = getFirebaseIdToken().orEmpty()
            val backendUrl = resolveBackendUrl(config.backendUrl)
            return whatsAppClient.sendLinkedDeviceText(
                backendUrl = backendUrl,
                idToken = idToken,
                recipientPhone = recipientPhone,
                text = text
            )
        }
        return WhatsAppSendResult(
            success = false,
            errorMessage = "واتساب السحابي غير متصل بعد. اربط جهازك في تبويب «ربط واتساب» أولاً."
        )
    }

    fun saveAssistantSettings(settings: AssistantSettings) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveAssistantSettings(currentUserId, settings)
                .onSuccess {
                    _banner.value = ActionBanner("تم حفظ إعدادات المساعد الذكي")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "فشل حفظ الإعدادات", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun sendManualWhatsAppMessage(
        phoneNumber: String,
        displayName: String,
        messageText: String,
        dispatchViaWhatsAppApi: Boolean
    ) {
        if (messageText.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            val config = (whatsAppConfigState.value as? UiState.Success)?.data
            var deliveryStatus = DeliveryStatus.SENT
            var wamid = ""
            var errorMsg = ""

            if (dispatchViaWhatsAppApi) {
                if (config == null || !config.isAnyCloudConnected()) {
                    _banner.value = ActionBanner(
                        "واتساب السحابي غير متصل فعلياً بعد. اربط رقمك بكود 8 أحرف أو فعّل Cloud API في تبويب ربط واتساب.",
                        isError = true
                    )
                    _isBusy.value = false
                    return@launch
                }
                val sendRes = dispatchCloudWhatsAppMessage(
                    config = config,
                    recipientPhone = phoneNumber,
                    text = messageText
                )
                if (sendRes.success) {
                    wamid = sendRes.messageId
                    deliveryStatus = DeliveryStatus.SENT
                } else {
                    deliveryStatus = DeliveryStatus.FAILED
                    errorMsg = sendRes.errorMessage
                }
            }

            repository.recordMessageAndCustomer(
                userId = currentUserId,
                phoneNumber = phoneNumber,
                displayName = displayName,
                text = messageText,
                direction = MessageDirection.OUTGOING,
                senderType = SenderType.ADMIN,
                deliveryStatus = deliveryStatus,
                whatsappMessageId = wamid,
                errorMessage = errorMsg
            )

            repository.logActivity(
                userId = currentUserId,
                eventType = LogEventType.WHATSAPP_SEND,
                title = if (deliveryStatus == DeliveryStatus.FAILED) "فشل إرسال رسالة يدوية" else "إرسال رسالة يدوية للعميل $displayName",
                details = if (deliveryStatus == DeliveryStatus.FAILED) errorMsg else "Message ID: ${wamid.ifBlank { "داخلي" }}",
                status = if (deliveryStatus == DeliveryStatus.FAILED) LogStatus.ERROR else LogStatus.SUCCESS
            )

            _banner.value = if (deliveryStatus == DeliveryStatus.FAILED) {
                ActionBanner(errorMsg, isError = true)
            } else {
                ActionBanner(if (dispatchViaWhatsAppApi) "تم إرسال الرسالة عبر WhatsApp Cloud API" else "تم تسجيل الرد اليدوي في المحادثة")
            }
            _isBusy.value = false
        }
    }

    fun simulateIncomingAndReplyWithGemini(
        phoneNumber: String,
        displayName: String,
        incomingText: String,
        history: List<ChatMessage>,
        sendReplyViaWhatsApp: Boolean,
        services: List<ServiceItem> = emptyList(),
        subscriptions: List<SubscriptionPlan> = emptyList(),
        paymentMethods: List<PaymentMethodConfig> = emptyList(),
        customerOrders: List<OrderRecord> = emptyList()
    ) {
        if (phoneNumber.isBlank() || incomingText.isBlank()) {
            _banner.value = ActionBanner("يرجى إدخال رقم العميل ونص الرسالة", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _streamingDraft.value = ""
            try {
                val customerRes = repository.recordMessageAndCustomer(
                    userId = currentUserId,
                    phoneNumber = phoneNumber,
                    displayName = displayName,
                    text = incomingText,
                    direction = MessageDirection.INCOMING,
                    senderType = SenderType.CUSTOMER,
                    deliveryStatus = DeliveryStatus.RECEIVED
                )
                val customerId = customerRes.getOrThrow()

                var complaintLogged = false
                if (aiEngine.isComplaintKeyword(incomingText)) {
                    repository.createComplaint(
                        userId = currentUserId,
                        phoneNumber = phoneNumber,
                        customerName = displayName,
                        subject = incomingText.trim().take(80),
                        messageText = incomingText,
                        category = aiEngine.inferComplaintCategory(incomingText),
                        priority = ComplaintPriority.HIGH,
                        source = "WHATSAPP"
                    ).onSuccess { complaintLogged = true }
                }

                val workspace = (workspaceState.value as? UiState.Success)?.data
                val settings = (assistantSettingsState.value as? UiState.Success)?.data ?: AssistantSettings()
                val existingCustomer = (customersState.value as? UiState.Success)?.data?.firstOrNull { it.id == customerId }

                val excluded = settings.excludedNumbers
                    .split(",", "،", "\n")
                    .map { it.replace(Regex("[^0-9]"), "") }
                    .filter { it.isNotEmpty() }
                val cleanIncomingPhone = phoneNumber.replace(Regex("[^0-9]"), "")

                if (workspace?.assistantActive != true || !settings.autoReplyEnabled) {
                    _banner.value = ActionBanner(
                        if (complaintLogged) {
                            "تم تسجيل رسالة العميل وإضافتها إلى تبويب شكاوى العملاء."
                        } else {
                            "تم تسجيل رسالة العميل. المساعد التلقائي متوقف حالياً."
                        }
                    )
                    _isBusy.value = false
                    return@launch
                }
                if (existingCustomer?.aiPaused == true && existingCustomer.statusEnum() == CustomerStatus.PAUSED) {
                    _banner.value = ActionBanner(
                        if (complaintLogged) {
                            "تم تسجيل شكوى العميل في تبويب الشكاوى (الذكاء الاصطناعي متوقف لهذا العميل)."
                        } else {
                            "تم تسجيل رسالة العميل. الذكاء الاصطناعي متوقف لهذا العميل."
                        }
                    )
                    _isBusy.value = false
                    return@launch
                }
                if (cleanIncomingPhone in excluded) {
                    _banner.value = ActionBanner("تم تسجيل الرسالة؛ هذا الرقم ضمن قائمة الاستثناء من الرد التلقائي.")
                    _isBusy.value = false
                    return@launch
                }

                val businessProfile = (businessProfileState.value as? UiState.Success)?.data
                val knowledge = (knowledgeItemsState.value as? UiState.Success)?.data.orEmpty()

                val aiOutput = aiEngine.generateCustomerReply(
                    incomingMessage = incomingText,
                    history = history,
                    businessProfile = businessProfile,
                    knowledgeItems = knowledge,
                    settings = settings,
                    customerName = displayName.ifBlank { phoneNumber },
                    services = services,
                    subscriptions = subscriptions,
                    paymentMethods = paymentMethods,
                    customerOrders = customerOrders,
                    onStreamingChunk = { chunk -> _streamingDraft.value = chunk }
                )

                aiOutput.orderIntent?.let { intent ->
                    persistOrderIntentIfRepoAvailable(
                        customerId = customerId,
                        customerName = displayName.ifBlank { phoneNumber },
                        phoneNumber = phoneNumber,
                        serviceName = intent.serviceName,
                        agreedPrice = intent.agreedPrice,
                        paymentMethodName = intent.paymentMethodName,
                        services = services,
                        subscriptions = subscriptions
                    )
                }

                if (aiOutput.complaintDetected && !complaintLogged) {
                    repository.createComplaint(
                        userId = currentUserId,
                        phoneNumber = phoneNumber,
                        customerName = displayName,
                        subject = incomingText.trim().take(80),
                        messageText = incomingText,
                        category = aiOutput.suggestedComplaintCategory,
                        priority = ComplaintPriority.HIGH,
                        source = "WHATSAPP"
                    ).onSuccess { complaintLogged = true }
                }

                var deliveryStatus = DeliveryStatus.SENT
                var wamid = ""
                var sendErr = ""
                val config = (whatsAppConfigState.value as? UiState.Success)?.data

                if (sendReplyViaWhatsApp && config?.isAnyCloudConnected() == true) {
                    val waRes = dispatchCloudWhatsAppMessage(
                        config = config,
                        recipientPhone = phoneNumber,
                        text = aiOutput.replyText
                    )
                    if (waRes.success) {
                        wamid = waRes.messageId
                    } else {
                        deliveryStatus = DeliveryStatus.FAILED
                        sendErr = waRes.errorMessage
                    }
                }

                repository.recordMessageAndCustomer(
                    userId = currentUserId,
                    phoneNumber = phoneNumber,
                    displayName = displayName,
                    text = aiOutput.replyText,
                    direction = MessageDirection.OUTGOING,
                    senderType = SenderType.AI,
                    deliveryStatus = deliveryStatus,
                    whatsappMessageId = wamid,
                    errorMessage = sendErr,
                    needsHuman = if (aiOutput.shouldHandoffToHuman || complaintLogged) true else null
                )

                repository.logActivity(
                    userId = currentUserId,
                    eventType = if (aiOutput.shouldHandoffToHuman) LogEventType.HANDOFF else LogEventType.AI_REPLY,
                    title = if (aiOutput.shouldHandoffToHuman) "تحويل محادثة للتدخل البشري" else "رد تلقائي عبر Gemini (${aiOutput.modelUsed})",
                    details = "العميل: $phoneNumber",
                    status = if (deliveryStatus == DeliveryStatus.FAILED) LogStatus.WARNING else LogStatus.SUCCESS
                )

                _banner.value = when {
                    deliveryStatus == DeliveryStatus.FAILED ->
                        ActionBanner("تم توليد الرد وحفظه، لكن فشل الإرسال لواتساب: $sendErr", isError = true)
                    aiOutput.orderIntent != null ->
                        ActionBanner("تم توليد رد Gemini وتسجيل طلب جديد بانتظار الدفع")
                    complaintLogged ->
                        ActionBanner("تم تسجيل شكوى العميل تلقائياً في تبويب الشكاوى وتوليد رد Gemini")
                    else ->
                        ActionBanner("تم توليد رد Gemini وحفظ السياق بنجاح")
                }
            } catch (e: TimeoutCancellationException) {
                _banner.value = ActionBanner("انتهت مهلة Gemini أثناء توليد الرد", isError = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed AI auto-reply flow", e)
                _banner.value = ActionBanner(e.localizedMessage ?: "حدث خطأ أثناء معالجة الرد الذكي", isError = true)
            } finally {
                _streamingDraft.value = ""
                _isBusy.value = false
            }
        }
    }

    fun transcribeVoiceAndSimulateReply(
        audioBytes: ByteArray,
        mimeType: String,
        phoneNumber: String,
        displayName: String,
        history: List<ChatMessage>,
        sendReplyViaWhatsApp: Boolean,
        services: List<ServiceItem> = emptyList(),
        subscriptions: List<SubscriptionPlan> = emptyList(),
        paymentMethods: List<PaymentMethodConfig> = emptyList()
    ) {
        if (phoneNumber.isBlank()) {
            _banner.value = ActionBanner("اختر محادثة أو أدخل رقم العميل أولاً", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val businessProfile = (businessProfileState.value as? UiState.Success)?.data
                val knowledge = (knowledgeItemsState.value as? UiState.Success)?.data.orEmpty()
                val settings = (assistantSettingsState.value as? UiState.Success)?.data ?: AssistantSettings()

                val voiceRes = aiEngine.transcribeVoiceAndReply(
                    audioBytes = audioBytes,
                    mimeType = mimeType,
                    history = history,
                    businessProfile = businessProfile,
                    knowledgeItems = knowledge,
                    settings = settings,
                    customerName = displayName.ifBlank { phoneNumber },
                    services = services,
                    subscriptions = subscriptions,
                    paymentMethods = paymentMethods
                )

                val customerRes = repository.recordMessageAndCustomer(
                    userId = currentUserId,
                    phoneNumber = phoneNumber,
                    displayName = displayName,
                    text = "🎤 رسالة صوتية: ${voiceRes.transcript}",
                    direction = MessageDirection.INCOMING,
                    senderType = SenderType.CUSTOMER,
                    deliveryStatus = DeliveryStatus.RECEIVED
                )
                val customerId = customerRes.getOrNull().orEmpty()

                var deliveryStatus = DeliveryStatus.SENT
                var wamid = ""
                var sendErr = ""
                val config = (whatsAppConfigState.value as? UiState.Success)?.data
                if (sendReplyViaWhatsApp && config?.isAnyCloudConnected() == true) {
                    val waRes = dispatchCloudWhatsAppMessage(config, phoneNumber, voiceRes.replyOutput.replyText)
                    if (waRes.success) wamid = waRes.messageId else {
                        deliveryStatus = DeliveryStatus.FAILED
                        sendErr = waRes.errorMessage
                    }
                }

                repository.recordMessageAndCustomer(
                    userId = currentUserId,
                    phoneNumber = phoneNumber,
                    displayName = displayName,
                    text = voiceRes.replyOutput.replyText,
                    direction = MessageDirection.OUTGOING,
                    senderType = SenderType.AI,
                    deliveryStatus = deliveryStatus,
                    whatsappMessageId = wamid,
                    errorMessage = sendErr,
                    needsHuman = voiceRes.replyOutput.shouldHandoffToHuman
                )

                voiceRes.replyOutput.orderIntent?.let { intent ->
                    if (customerId.isNotBlank()) {
                        persistOrderIntentIfRepoAvailable(
                            customerId = customerId,
                            customerName = displayName.ifBlank { phoneNumber },
                            phoneNumber = phoneNumber,
                            serviceName = intent.serviceName,
                            agreedPrice = intent.agreedPrice,
                            paymentMethodName = intent.paymentMethodName,
                            services = services,
                            subscriptions = subscriptions
                        )
                    }
                }

                repository.logActivity(
                    userId = currentUserId,
                    eventType = LogEventType.VOICE,
                    title = "تحويل رسالة صوتية والرد الذكي",
                    details = voiceRes.transcript.take(120),
                    status = LogStatus.SUCCESS
                )
                _banner.value = ActionBanner("تم تفريغ الصوت وتوليد الرد الذكي بنجاح")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _banner.value = ActionBanner(e.localizedMessage ?: "تعذر معالجة الرسالة الصوتية", true)
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun persistOrderIntentIfRepoAvailable(
        customerId: String,
        customerName: String,
        phoneNumber: String,
        serviceName: String,
        agreedPrice: Double,
        paymentMethodName: String,
        services: List<ServiceItem>,
        subscriptions: List<SubscriptionPlan>
    ) {
        val cRepo = commerceRepository ?: return
        val srv = services.firstOrNull {
            it.name.contains(serviceName, ignoreCase = true) || serviceName.contains(it.name, ignoreCase = true)
        }
        val sub = if (srv == null) subscriptions.firstOrNull {
            it.name.contains(serviceName, ignoreCase = true) || serviceName.contains(it.name, ignoreCase = true)
        } else null
        val buyPrice = srv?.buyPrice ?: sub?.buyPrice ?: 0.0
        val sellPrice = srv?.sellPrice ?: sub?.sellPrice ?: agreedPrice
        val minAllowed = srv?.minAllowedPrice ?: sub?.minAllowedPrice ?: sellPrice
        val clampedPrice = if (agreedPrice > 0) {
            BusinessCommerceUtils.clampNegotiatedPrice(agreedPrice, maxOf(sellPrice, agreedPrice), minAllowed)
        } else sellPrice
        cRepo.saveOrder(
            currentUserId,
            OrderRecord(
                orderNumber = BusinessCommerceUtils.generateOrderNumber(),
                customerId = customerId,
                customerName = customerName,
                customerPhone = phoneNumber,
                itemType = if (sub != null) OrderItemType.SUBSCRIPTION.name else OrderItemType.SERVICE.name,
                itemId = srv?.id ?: sub?.id.orEmpty(),
                serviceName = srv?.name ?: sub?.name ?: serviceName,
                buyPrice = buyPrice,
                finalSellPrice = clampedPrice,
                profit = BusinessCommerceUtils.calculateProfit(buyPrice, clampedPrice),
                negotiatedDiscountApplied = (sellPrice - clampedPrice).coerceAtLeast(0.0),
                paymentMethodName = paymentMethodName,
                supplierId = srv?.supplierId.orEmpty(),
                supplierName = srv?.supplierName ?: sub?.supplierInfo.orEmpty(),
                status = OrderStatus.AWAITING_PAYMENT.name,
                staffNotes = "تم إنشاء الطلب تلقائياً بواسطة المساعد الذكي"
            )
        )
    }

    fun toggleCustomerAiPaused(customer: Customer) {
        viewModelScope.launch {
            val nextPaused = !customer.aiPaused
            val nextStatus = if (nextPaused) CustomerStatus.PAUSED else CustomerStatus.ACTIVE
            repository.updateCustomerControl(
                userId = currentUserId,
                customerId = customer.id,
                aiPaused = nextPaused,
                status = nextStatus
            ).onSuccess {
                _banner.value = ActionBanner(
                    if (nextPaused) "تم إيقاف AI للعميل ${customer.displayName}" else "تم تفعيل AI للعميل ${customer.displayName}"
                )
            }
        }
    }

    fun escalateCustomerToHuman(customer: Customer) {
        viewModelScope.launch {
            repository.updateCustomerControl(
                userId = currentUserId,
                customerId = customer.id,
                aiPaused = true,
                needsHuman = true,
                status = CustomerStatus.PAUSED
            ).onSuccess {
                repository.logActivity(
                    userId = currentUserId,
                    eventType = LogEventType.HANDOFF,
                    title = "تحويل المحادثة إلى الإدارة",
                    details = "${customer.displayName} (${customer.phoneNumber})",
                    status = LogStatus.WARNING
                )
                _banner.value = ActionBanner("تم تحويل المحادثة إلى التدخل البشري")
            }
        }
    }

    fun updateCustomerNotes(customerId: String, notes: String) {
        viewModelScope.launch {
            repository.updateCustomerControl(
                userId = currentUserId,
                customerId = customerId,
                adminNotes = notes
            ).onSuccess {
                _banner.value = ActionBanner("تم حفظ ملاحظات العميل")
            }
        }
    }

    fun deleteCustomer(customerId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteCustomerAndMessages(currentUserId, customerId)
                .onSuccess {
                    _banner.value = ActionBanner("تم حذف العميل وسجل محادثاته نهائياً")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "تعذر حذف العميل", isError = true)
                }
            _isBusy.value = false
        }
    }

    fun createManualComplaint(
        phoneNumber: String,
        customerName: String,
        subject: String,
        messageText: String,
        category: ComplaintCategory,
        priority: ComplaintPriority
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createComplaint(
                userId = currentUserId,
                phoneNumber = phoneNumber,
                customerName = customerName,
                subject = subject,
                messageText = messageText,
                category = category,
                priority = priority,
                source = "MANUAL"
            ).onSuccess {
                _banner.value = ActionBanner("تم تسجيل الشكوى في قسم شكاوى العملاء")
            }.onFailure { e ->
                _banner.value = ActionBanner(e.localizedMessage ?: "تعذر تسجيل الشكوى", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun updateComplaintDetails(
        complaintId: String,
        status: ComplaintStatus,
        priority: ComplaintPriority,
        resolutionNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateComplaint(
                userId = currentUserId,
                complaintId = complaintId,
                status = status,
                priority = priority,
                resolutionNote = resolutionNote
            ).onSuccess {
                _banner.value = ActionBanner("تم تحديث حالة الشكوى: ${status.arabicLabel}")
            }.onFailure { e ->
                _banner.value = ActionBanner(e.localizedMessage ?: "تعذر تحديث الشكوى", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun replyToComplaintViaWhatsApp(
        complaint: CustomerComplaint,
        replyText: String,
        markResolved: Boolean,
        dispatchViaWhatsAppApi: Boolean
    ) {
        if (replyText.isBlank()) {
            _banner.value = ActionBanner("يرجى كتابة نص الرد على الشكوى", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val config = (whatsAppConfigState.value as? UiState.Success)?.data
            var deliveryStatus = DeliveryStatus.SENT
            var wamid = ""
            var errorMsg = ""

            if (dispatchViaWhatsAppApi) {
                if (config == null || !config.isAnyCloudConnected()) {
                    _banner.value = ActionBanner(
                        "واتساب السحابي غير متصل فعلياً بعد. فعّل الربط في تبويب واتساب أو أوقف خيار الإرسال المباشر لحفظ الرد داخلياً.",
                        isError = true
                    )
                    _isBusy.value = false
                    return@launch
                }
                val sendRes = dispatchCloudWhatsAppMessage(
                    config = config,
                    recipientPhone = complaint.phoneNumber,
                    text = replyText
                )
                if (sendRes.success) {
                    wamid = sendRes.messageId
                } else {
                    deliveryStatus = DeliveryStatus.FAILED
                    errorMsg = sendRes.errorMessage
                }
            }

            if (deliveryStatus != DeliveryStatus.FAILED) {
                repository.recordMessageAndCustomer(
                    userId = currentUserId,
                    phoneNumber = complaint.phoneNumber,
                    displayName = complaint.customerName,
                    text = replyText,
                    direction = MessageDirection.OUTGOING,
                    senderType = SenderType.ADMIN,
                    deliveryStatus = deliveryStatus,
                    whatsappMessageId = wamid,
                    needsHuman = !markResolved
                )

                val nextStatus = if (markResolved) ComplaintStatus.RESOLVED else ComplaintStatus.IN_PROGRESS
                repository.updateComplaint(
                    userId = currentUserId,
                    complaintId = complaint.id,
                    status = nextStatus,
                    resolutionNote = replyText
                )

                repository.logActivity(
                    userId = currentUserId,
                    eventType = LogEventType.WHATSAPP_SEND,
                    title = "الرد على شكوى العميل ${complaint.customerName}",
                    details = if (wamid.isNotBlank()) "WhatsApp Message ID: $wamid" else "تم تسجيل الرد وتحديث حالة الشكوى",
                    status = LogStatus.SUCCESS
                )

                _banner.value = ActionBanner(
                    if (dispatchViaWhatsAppApi) "تم إرسال الرد عبر واتساب وتحديث الشكوى"
                    else "تم حفظ الرد وتحديث حالة الشكوى"
                )
            } else {
                _banner.value = ActionBanner("تعذر إرسال الرد عبر واتساب: $errorMsg", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun deleteComplaint(complaintId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteComplaint(currentUserId, complaintId)
                .onSuccess {
                    _banner.value = ActionBanner("تم حذف الشكوى")
                }
                .onFailure { e ->
                    _banner.value = ActionBanner(e.localizedMessage ?: "تعذر حذف الشكوى", isError = true)
                }
            _isBusy.value = false
        }
    }
}

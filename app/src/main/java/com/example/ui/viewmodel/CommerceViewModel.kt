package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FaizAiEngine
import com.example.data.ai.ReceiptAnalysisResult
import com.example.data.model.AlertConfig
import com.example.data.model.DeliveryStatus
import com.example.data.model.KnowledgeItem
import com.example.data.model.LogEventType
import com.example.data.model.LogStatus
import com.example.data.model.MessageDirection
import com.example.data.model.OrderItemType
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.PaymentReceipt
import com.example.data.model.ReceiptVerificationStatus
import com.example.data.model.SenderType
import com.example.data.model.ServiceItem
import com.example.data.model.StaffMember
import com.example.data.model.SubscriptionPlan
import com.example.data.model.Supplier
import com.example.data.model.UiState
import com.example.data.repository.CommerceRepository
import com.example.data.repository.FaizRepository
import com.example.data.util.BusinessCommerceUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val COMMERCE_TAG = "CommerceViewModel"
private const val COMMERCE_STOP_MS = 5000L

class CommerceViewModel(
    private val commerceRepo: CommerceRepository,
    private val faizRepo: FaizRepository,
    private val aiEngine: FaizAiEngine,
    val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(COMMERCE_TAG, "Commerce stream error", root)
                emit(UiState.Error(root.localizedMessage ?: "تعذر تحميل البيانات من السحابة"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(COMMERCE_STOP_MS), initial)

    val servicesState: StateFlow<UiState<List<ServiceItem>>> =
        commerceRepo.observeServices(currentUserId).toUiStateFlow()

    val subscriptionsState: StateFlow<UiState<List<SubscriptionPlan>>> =
        commerceRepo.observeSubscriptions(currentUserId).toUiStateFlow()

    val paymentMethodsState: StateFlow<UiState<List<PaymentMethodConfig>>> =
        commerceRepo.observePaymentMethods(currentUserId).toUiStateFlow()

    val suppliersState: StateFlow<UiState<List<Supplier>>> =
        commerceRepo.observeSuppliers(currentUserId).toUiStateFlow()

    val ordersState: StateFlow<UiState<List<OrderRecord>>> =
        commerceRepo.observeOrders(currentUserId).toUiStateFlow()

    val receiptsState: StateFlow<UiState<List<PaymentReceipt>>> =
        commerceRepo.observeReceipts(currentUserId).toUiStateFlow()

    val staffState: StateFlow<UiState<List<StaffMember>>> =
        commerceRepo.observeStaff(currentUserId).toUiStateFlow()

    val alertConfigState: StateFlow<UiState<AlertConfig?>> =
        commerceRepo.observeAlertConfig(currentUserId).toUiStateFlow()

    private val _banner = MutableStateFlow<ActionBanner?>(null)
    val banner: StateFlow<ActionBanner?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastReceiptScan = MutableStateFlow<ReceiptAnalysisResult?>(null)
    val lastReceiptScan: StateFlow<ReceiptAnalysisResult?> = _lastReceiptScan.asStateFlow()

    // Optional owner preview of a specific staff role to mask restricted views (e.g. profits)
    private val _activeStaffViewer = MutableStateFlow<StaffMember?>(null)
    val activeStaffViewer: StateFlow<StaffMember?> = _activeStaffViewer.asStateFlow()

    fun clearBanner() {
        _banner.value = null
    }

    fun setActiveStaffViewer(staff: StaffMember?) {
        _activeStaffViewer.value = staff
        _banner.value = ActionBanner(
            if (staff == null) "تم التبديل إلى صلاحيات المالك الكاملة"
            else "معاينة صلاحيات الموظف: ${staff.name} (${staff.roleTitle})"
        )
    }

    // --- Services CRUD + CSV Import ---
    fun saveService(item: ServiceItem) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.saveService(currentUserId, item)
                .onSuccess { _banner.value = ActionBanner("تم حفظ الخدمة بنجاح") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حفظ الخدمة", true) }
            _isBusy.value = false
        }
    }

    fun deleteService(serviceId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.deleteService(currentUserId, serviceId)
                .onSuccess { _banner.value = ActionBanner("تم حذف الخدمة") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حذف الخدمة", true) }
            _isBusy.value = false
        }
    }

    fun importServicesCsv(rawCsv: String) {
        val parsed = BusinessCommerceUtils.parseServicesCsv(rawCsv)
        if (parsed.isEmpty()) {
            _banner.value = ActionBanner("لم يتم العثور على خدمات صالحة داخل الملف.", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            var okCount = 0
            parsed.take(100).forEach { srv ->
                if (commerceRepo.saveService(currentUserId, srv).isSuccess) okCount++
            }
            _banner.value = ActionBanner("تم استيراد $okCount خدمة/منتج إلى الكتالوج بنجاح")
            _isBusy.value = false
        }
    }

    // --- Subscriptions CRUD ---
    fun saveSubscription(plan: SubscriptionPlan) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.saveSubscription(currentUserId, plan)
                .onSuccess { _banner.value = ActionBanner("تم حفظ باقة الاشتراك بنجاح") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حفظ الاشتراك", true) }
            _isBusy.value = false
        }
    }

    fun deleteSubscription(subId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.deleteSubscription(currentUserId, subId)
                .onSuccess { _banner.value = ActionBanner("تم حذف الاشتراك") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حذف الاشتراك", true) }
            _isBusy.value = false
        }
    }

    // --- Payment Methods ---
    fun savePaymentMethod(method: PaymentMethodConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.savePaymentMethod(currentUserId, method)
                .onSuccess { _banner.value = ActionBanner("تم حفظ طريقة الدفع بنجاح") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حفظ طريقة الدفع", true) }
            _isBusy.value = false
        }
    }

    fun togglePaymentMethodEnabled(method: PaymentMethodConfig) {
        savePaymentMethod(method.copy(enabled = !method.enabled))
    }

    fun deletePaymentMethod(methodId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.deletePaymentMethod(currentUserId, methodId)
                .onSuccess { _banner.value = ActionBanner("تم حذف طريقة الدفع") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل الحذف", true) }
            _isBusy.value = false
        }
    }

    // --- Suppliers ---
    fun saveSupplier(supplier: Supplier) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.saveSupplier(currentUserId, supplier)
                .onSuccess { _banner.value = ActionBanner("تم حفظ بيانات المورد بنجاح") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حفظ المورد", true) }
            _isBusy.value = false
        }
    }

    fun deleteSupplier(supplierId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.deleteSupplier(currentUserId, supplierId)
                .onSuccess { _banner.value = ActionBanner("تم حذف المورد") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل الحذف", true) }
            _isBusy.value = false
        }
    }

    // --- Orders ---
    fun saveOrder(order: OrderRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.saveOrder(currentUserId, order)
                .onSuccess {
                    faizRepo.logActivity(
                        currentUserId,
                        LogEventType.ORDER,
                        if (order.id.isBlank()) "تم إنشاء طلب جديد" else "تم تحديث الطلب ${order.orderNumber}",
                        "${order.customerName} - ${order.serviceName}",
                        LogStatus.SUCCESS
                    )
                    _banner.value = ActionBanner("تم حفظ الطلب بنجاح")
                }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حفظ الطلب", true) }
            _isBusy.value = false
        }
    }

    fun createOrderFromIntent(
        customerId: String,
        customerName: String,
        customerPhone: String,
        serviceName: String,
        agreedPrice: Double,
        paymentMethodName: String
    ) {
        val services = (servicesState.value as? UiState.Success)?.data.orEmpty()
        val subs = (subscriptionsState.value as? UiState.Success)?.data.orEmpty()
        val srv = services.firstOrNull {
            it.name.contains(serviceName, ignoreCase = true) || serviceName.contains(it.name, ignoreCase = true)
        }
        val sub = if (srv == null) subs.firstOrNull {
            it.name.contains(serviceName, ignoreCase = true) || serviceName.contains(it.name, ignoreCase = true)
        } else null

        val buyPrice = srv?.buyPrice ?: sub?.buyPrice ?: 0.0
        val sellPrice = srv?.sellPrice ?: sub?.sellPrice ?: agreedPrice
        val minAllowed = srv?.minAllowedPrice ?: sub?.minAllowedPrice ?: sellPrice
        val clampedPrice = if (agreedPrice > 0) {
            BusinessCommerceUtils.clampNegotiatedPrice(agreedPrice, maxOf(sellPrice, agreedPrice), minAllowed)
        } else sellPrice
        val discount = (sellPrice - clampedPrice).coerceAtLeast(0.0)

        saveOrder(
            OrderRecord(
                orderNumber = BusinessCommerceUtils.generateOrderNumber(),
                customerId = customerId,
                customerName = customerName.ifBlank { customerPhone },
                customerPhone = customerPhone,
                itemType = if (sub != null) OrderItemType.SUBSCRIPTION.name else OrderItemType.SERVICE.name,
                itemId = srv?.id ?: sub?.id.orEmpty(),
                serviceName = srv?.name ?: sub?.name ?: serviceName,
                buyPrice = buyPrice,
                finalSellPrice = clampedPrice,
                profit = BusinessCommerceUtils.calculateProfit(buyPrice, clampedPrice),
                negotiatedDiscountApplied = discount,
                paymentMethodName = paymentMethodName,
                supplierId = srv?.supplierId.orEmpty(),
                supplierName = srv?.supplierName ?: sub?.supplierInfo.orEmpty(),
                status = OrderStatus.AWAITING_PAYMENT.name,
                staffNotes = "تم تسجيل الطلب تلقائياً من المحادثة بعد الاتفاق على السعر"
            )
        )
    }

    fun updateOrderStatus(order: OrderRecord, nextStatus: OrderStatus, notes: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.updateOrderStatus(currentUserId, order.id, nextStatus, notes)
                .onSuccess {
                    faizRepo.logActivity(
                        currentUserId,
                        LogEventType.ORDER,
                        "تحديث حالة الطلب ${order.orderNumber}",
                        nextStatus.arabicLabel,
                        LogStatus.SUCCESS
                    )
                    _banner.value = ActionBanner("تم تحديث حالة الطلب إلى: ${nextStatus.arabicLabel}")
                }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "تعذر تحديث الحالة", true) }
            _isBusy.value = false
        }
    }

    fun deleteOrder(orderId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.deleteOrder(currentUserId, orderId)
                .onSuccess { _banner.value = ActionBanner("تم حذف الطلب") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "تعذر الحذف", true) }
            _isBusy.value = false
        }
    }

    // --- Receipts AI Scan & Confirmation ---
    fun analyzeAndSubmitReceipt(
        imageBytes: ByteArray,
        base64Image: String,
        imageHash: String,
        customerName: String,
        customerPhone: String,
        linkedOrder: OrderRecord?
    ) {
        if (customerPhone.trim().length < 3) {
            _banner.value = ActionBanner("يرجى إدخال رقم هاتف العميل أو اختيار طلب أولاً", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val paymentMethods = (paymentMethodsState.value as? UiState.Success)?.data.orEmpty()
                val beneficiaries = paymentMethods.filter { it.enabled }.map { it.beneficiaryName }.filter { it.isNotBlank() }
                val analysis = aiEngine.analyzeReceiptImage(
                    imageBytes = imageBytes,
                    mimeType = "image/jpeg",
                    expectedAmount = linkedOrder?.finalSellPrice ?: 0.0,
                    expectedBeneficiaries = beneficiaries
                )
                _lastReceiptScan.value = analysis

                val existing = (receiptsState.value as? UiState.Success)?.data.orEmpty()
                val custId = faizRepo.normalizeCustomerId(customerPhone)
                val receipt = PaymentReceipt(
                    orderId = linkedOrder?.id.orEmpty(),
                    orderNumber = linkedOrder?.orderNumber.orEmpty(),
                    customerId = custId,
                    customerName = customerName.ifBlank { linkedOrder?.customerName.orEmpty() }.ifBlank { customerPhone },
                    customerPhone = customerPhone,
                    amount = analysis.amount,
                    expectedAmount = linkedOrder?.finalSellPrice ?: 0.0,
                    transactionRef = analysis.transactionRef,
                    txDate = analysis.txDate,
                    beneficiaryName = analysis.beneficiaryName,
                    paymentMethodName = analysis.paymentMethod.ifBlank { linkedOrder?.paymentMethodName.orEmpty() },
                    imageData = base64Image,
                    imageHash = imageHash,
                    aiAnalysisNotes = analysis.summaryArabic,
                    verificationStatus = ReceiptVerificationStatus.PENDING.name
                )
                val res = commerceRepo.submitReceiptWithDuplicateCheck(currentUserId, receipt, existing)
                res.onSuccess { (_, isDup) ->
                    if (!isDup) {
                        faizRepo.recordMessageAndCustomer(
                            userId = currentUserId,
                            phoneNumber = customerPhone,
                            displayName = receipt.customerName,
                            text = FaizAiEngine.RECEIPT_ACK_REPLY,
                            direction = MessageDirection.OUTGOING,
                            senderType = SenderType.AI,
                            deliveryStatus = DeliveryStatus.SENT
                        )
                    }
                    faizRepo.logActivity(
                        currentUserId,
                        LogEventType.RECEIPT,
                        if (isDup) "تحذير: إيصال مكرر من ${receipt.customerName}" else "استلام وتحليل إيصال دفع جديد",
                        "المبلغ: ${analysis.amount} | المرجع: ${analysis.transactionRef.ifBlank { "غير ظاهر" }}",
                        if (isDup) LogStatus.WARNING else LogStatus.SUCCESS
                    )
                    _banner.value = if (isDup) {
                        ActionBanner("تنبيه: هذا الإيصال مطابق لإيصال سابق (مرجع أو صورة مكررة)!", true)
                    } else {
                        ActionBanner("تم تحليل الإيصال بالذكاء الاصطناعي وإرساله للمراجعة وتنبيه الإدارة")
                    }
                }.onFailure { err ->
                    _banner.value = ActionBanner(err.localizedMessage ?: "تعذر حفظ الإيصال", true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _banner.value = ActionBanner(e.localizedMessage ?: "فشل تحليل الإيصال بالذكاء الاصطناعي", true)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun confirmReceiptPayment(receipt: PaymentReceipt) {
        val viewer = _activeStaffViewer.value
        if (viewer != null && !viewer.canConfirmPayment) {
            _banner.value = ActionBanner("عذراً، صلاحيات هذا الموظف لا تسمح بتأكيد المدفوعات.", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val orders = (ordersState.value as? UiState.Success)?.data.orEmpty()
            val linkedOrder = orders.firstOrNull { it.id == receipt.orderId }
            val confirmedBy = viewer?.name ?: "المالك"
            commerceRepo.confirmReceiptPayment(currentUserId, receipt, linkedOrder, confirmedBy)
                .onSuccess {
                    faizRepo.logActivity(
                        currentUserId,
                        LogEventType.PAYMENT,
                        "تأكيد استلام الدفع (${receipt.customerName})",
                        "المبلغ: ${receipt.amount} | بواسطة: $confirmedBy",
                        LogStatus.SUCCESS
                    )
                    _banner.value = ActionBanner("تم تأكيد الدفع وترحيل الطلب إلى حالة مدفوع ومؤكد")
                }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "تعذر تأكيد الدفع", true) }
            _isBusy.value = false
        }
    }

    fun rejectReceipt(receipt: PaymentReceipt, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.rejectReceipt(currentUserId, receipt.id, reason.ifBlank { "مرفوض من الإدارة" })
                .onSuccess { _banner.value = ActionBanner("تم رفض الإيصال وتسجيل الملاحظة") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "تعذر رفض الإيصال", true) }
            _isBusy.value = false
        }
    }

    // --- Staff & Alert Settings ---
    fun saveStaffMember(member: StaffMember) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.saveStaffMember(currentUserId, member)
                .onSuccess { _banner.value = ActionBanner("تم حفظ بيانات الموظف وصلاحياته") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "فشل حفظ الموظف", true) }
            _isBusy.value = false
        }
    }

    fun deleteStaffMember(staffId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            if (_activeStaffViewer.value?.id == staffId) _activeStaffViewer.value = null
            commerceRepo.deleteStaffMember(currentUserId, staffId)
                .onSuccess { _banner.value = ActionBanner("تم حذف الموظف") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "تعذر الحذف", true) }
            _isBusy.value = false
        }
    }

    fun saveAlertConfig(config: AlertConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            commerceRepo.saveAlertConfig(currentUserId, config)
                .onSuccess { _banner.value = ActionBanner("تم حفظ إعدادات نغمة التنبيه والتكرار") }
                .onFailure { _banner.value = ActionBanner(it.localizedMessage ?: "تعذر حفظ إعدادات التنبيه", true) }
            _isBusy.value = false
        }
    }

    // --- Training Document Import (TXT / CSV / PDF / Excel via Gemini Multimodal) ---
    fun importTrainingFile(bytes: ByteArray, mimeType: String, fileName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val isPlainText = mimeType.startsWith("text/") ||
                    fileName.endsWith(".txt", true) ||
                    fileName.endsWith(".csv", true) ||
                    fileName.endsWith(".tsv", true)
                val items: List<KnowledgeItem> = if (isPlainText) {
                    BusinessCommerceUtils.parseKnowledgeFromTextOrCsv(fileName, bytes.decodeToString())
                } else {
                    aiEngine.extractTrainingFromDocument(bytes, mimeType, fileName)
                }
                if (items.isEmpty()) {
                    _banner.value = ActionBanner("لم يتم استخراج بنود تدريبية من الملف.", true)
                } else {
                    var count = 0
                    items.take(60).forEach { kb ->
                        if (faizRepo.saveKnowledgeItem(currentUserId, kb).isSuccess) count++
                    }
                    faizRepo.logActivity(
                        currentUserId,
                        LogEventType.TRAINING,
                        "استيراد ملف تدريب ($fileName)",
                        "تم حفظ $count بند معرفي للمساعد",
                        LogStatus.SUCCESS
                    )
                    _banner.value = ActionBanner("تم تدريب المساعد على $count بند معرفي جديد من الملف")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _banner.value = ActionBanner(e.localizedMessage ?: "تعذر تحليل ملف التدريب", true)
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- JSON Workspace Backup Restore ---
    fun restoreWorkspaceBackupJson(rawJson: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val parsed = BusinessCommerceUtils.parseWorkspaceBackupJson(rawJson)
                var count = 0
                parsed.services.forEach { if (commerceRepo.saveService(currentUserId, it).isSuccess) count++ }
                parsed.subscriptions.forEach { if (commerceRepo.saveSubscription(currentUserId, it).isSuccess) count++ }
                parsed.paymentMethods.forEach { if (commerceRepo.savePaymentMethod(currentUserId, it).isSuccess) count++ }
                parsed.suppliers.forEach { if (commerceRepo.saveSupplier(currentUserId, it).isSuccess) count++ }
                parsed.knowledgeItems.forEach { if (faizRepo.saveKnowledgeItem(currentUserId, it).isSuccess) count++ }
                faizRepo.logActivity(
                    currentUserId,
                    LogEventType.BACKUP,
                    "استعادة نسخة احتياطية JSON",
                    "تم استيراد $count سجل بنجاح",
                    LogStatus.SUCCESS
                )
                _banner.value = ActionBanner("تمت استعادة النسخة الاحتياطية بنجاح ($count سجل)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _banner.value = ActionBanner("ملف النسخة الاحتياطية غير صالح: ${e.localizedMessage}", true)
            } finally {
                _isBusy.value = false
            }
        }
    }
}

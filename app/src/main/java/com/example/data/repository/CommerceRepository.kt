package com.example.data.repository

import com.example.data.model.AlertConfig
import com.example.data.model.CustomerTier
import com.example.data.model.LogEventType
import com.example.data.model.LogStatus
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.PaymentReceipt
import com.example.data.model.ReceiptVerificationStatus
import com.example.data.model.ServiceItem
import com.example.data.model.StaffMember
import com.example.data.model.SubscriptionPlan
import com.example.data.model.Supplier
import com.example.data.util.BusinessCommerceUtils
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

class CommerceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")

    private fun verifyOwner(userId: String) {
        check(requireUserId() == userId) { "تم رفض العملية عبر حساب آخر." }
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    private fun <T> Flow<T>.withLogging(
        userId: String,
        op: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val ex = fsErr ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(ex, op, path)
        }
        throw error
    }

    // --- Services ---
    fun observeServices(userId: String): Flow<List<ServiceItem>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/services"
        emitAll(
            userDoc(userId).collection("services")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ServiceItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveService(userId: String, item: ServiceItem): Result<String> {
        val col = userDoc(userId).collection("services")
        val path = if (item.id.isBlank()) "users/$userId/services" else "users/$userId/services/${item.id}"
        return try {
            verifyOwner(userId)
            require(item.name.isNotBlank()) { "اسم الخدمة مطلوب" }
            val profit = BusinessCommerceUtils.calculateProfit(item.buyPrice, item.sellPrice).coerceAtLeast(0.0)
            val fields = mutableMapOf<String, Any>(
                "name" to item.name.trim().take(200),
                "category" to item.category.trim().ifBlank { "خدمات عامة" }.take(100),
                "description" to item.description.trim().take(2000),
                "imageData" to item.imageData.take(450000),
                "buyPrice" to item.buyPrice.coerceAtLeast(0.0),
                "sellPrice" to item.sellPrice.coerceAtLeast(0.0),
                "minAllowedPrice" to item.minAllowedPrice.coerceAtLeast(0.0),
                "profit" to profit,
                "executionTime" to item.executionTime.trim().take(200),
                "warrantyDuration" to item.warrantyDuration.trim().take(200),
                "warrantyTerms" to item.warrantyTerms.trim().take(1000),
                "stockQty" to item.stockQty.coerceAtLeast(0),
                "available" to item.available,
                "supplierId" to item.supplierId.trim().take(128),
                "supplierName" to item.supplierName.trim().take(160),
                "requiredInfo" to item.requiredInfo.trim().take(1000),
                "notes" to item.notes.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val docId = if (item.id.isBlank()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                val ref = col.document()
                ref.set(fields).await()
                ref.id
            } else {
                col.document(item.id).update(fields).await()
                item.id
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteService(userId: String, serviceId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("services").document(serviceId).delete().await()
        Unit
    }

    // --- Subscriptions ---
    fun observeSubscriptions(userId: String): Flow<List<SubscriptionPlan>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/subscriptions"
        emitAll(
            userDoc(userId).collection("subscriptions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(SubscriptionPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveSubscription(userId: String, plan: SubscriptionPlan): Result<String> {
        val col = userDoc(userId).collection("subscriptions")
        val path = if (plan.id.isBlank()) "users/$userId/subscriptions" else "users/$userId/subscriptions/${plan.id}"
        return try {
            verifyOwner(userId)
            require(plan.name.isNotBlank()) { "اسم الاشتراك مطلوب" }
            val fields = mutableMapOf<String, Any>(
                "name" to plan.name.trim().take(200),
                "company" to plan.company.trim().ifBlank { "Digital" }.take(120),
                "planType" to plan.planType.trim().ifBlank { "باقة قياسية" }.take(120),
                "duration" to plan.duration.trim().ifBlank { "شهر واحد" }.take(120),
                "buyPrice" to plan.buyPrice.coerceAtLeast(0.0),
                "sellPrice" to plan.sellPrice.coerceAtLeast(0.0),
                "minAllowedPrice" to plan.minAllowedPrice.coerceAtLeast(0.0),
                "features" to plan.features.trim().take(2000),
                "deliveryMethod" to plan.deliveryMethod.trim().take(500),
                "activationTime" to plan.activationTime.trim().take(200),
                "warrantyDuration" to plan.warrantyDuration.trim().take(200),
                "warrantyTerms" to plan.warrantyTerms.trim().take(1000),
                "available" to plan.available,
                "supplierInfo" to plan.supplierInfo.trim().take(500),
                "notes" to plan.notes.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val id = if (plan.id.isBlank()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                val ref = col.document()
                ref.set(fields).await()
                ref.id
            } else {
                col.document(plan.id).update(fields).await()
                plan.id
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSubscription(userId: String, subId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("subscriptions").document(subId).delete().await()
        Unit
    }

    // --- Payment Methods ---
    fun observePaymentMethods(userId: String): Flow<List<PaymentMethodConfig>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/paymentMethods"
        emitAll(
            userDoc(userId).collection("paymentMethods")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(PaymentMethodConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun savePaymentMethod(userId: String, method: PaymentMethodConfig): Result<String> {
        val col = userDoc(userId).collection("paymentMethods")
        val path = if (method.id.isBlank()) "users/$userId/paymentMethods" else "users/$userId/paymentMethods/${method.id}"
        return try {
            verifyOwner(userId)
            require(method.name.isNotBlank()) { "اسم طريقة الدفع مطلوب" }
            require(method.accountNumber.isNotBlank()) { "رقم الحساب مطلوب" }
            require(method.beneficiaryName.isNotBlank()) { "اسم المستفيد مطلوب" }
            val fields = mutableMapOf<String, Any>(
                "name" to method.name.trim().take(120),
                "methodType" to method.typeEnum().name,
                "accountNumber" to method.accountNumber.trim().take(120),
                "beneficiaryName" to method.beneficiaryName.trim().take(160),
                "instructions" to method.instructions.trim().take(1500),
                "qrImageData" to method.qrImageData.take(450000),
                "enabled" to method.enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val id = if (method.id.isBlank()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                val ref = col.document()
                ref.set(fields).await()
                ref.id
            } else {
                col.document(method.id).update(fields).await()
                method.id
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePaymentMethod(userId: String, methodId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("paymentMethods").document(methodId).delete().await()
        Unit
    }

    // --- Suppliers ---
    fun observeSuppliers(userId: String): Flow<List<Supplier>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/suppliers"
        emitAll(
            userDoc(userId).collection("suppliers")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(Supplier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveSupplier(userId: String, supplier: Supplier): Result<String> {
        val col = userDoc(userId).collection("suppliers")
        val path = if (supplier.id.isBlank()) "users/$userId/suppliers" else "users/$userId/suppliers/${supplier.id}"
        return try {
            verifyOwner(userId)
            require(supplier.name.isNotBlank()) { "اسم المورد مطلوب" }
            val fields = mutableMapOf<String, Any>(
                "name" to supplier.name.trim().take(160),
                "contactInfo" to supplier.contactInfo.trim().take(500),
                "servicesSummary" to supplier.servicesSummary.trim().take(1000),
                "defaultBuyPriceInfo" to supplier.defaultBuyPriceInfo.trim().take(500),
                "executionTime" to supplier.executionTime.trim().take(200),
                "warrantySummary" to supplier.warrantySummary.trim().take(500),
                "totalOrders" to supplier.totalOrders.coerceAtLeast(0),
                "notes" to supplier.notes.trim().take(1000),
                "active" to supplier.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val id = if (supplier.id.isBlank()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                val ref = col.document()
                ref.set(fields).await()
                ref.id
            } else {
                col.document(supplier.id).update(fields).await()
                supplier.id
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(userId: String, supplierId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("suppliers").document(supplierId).delete().await()
        Unit
    }

    // --- Orders ---
    fun observeOrders(userId: String): Flow<List<OrderRecord>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/orders"
        emitAll(
            userDoc(userId).collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(OrderRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveOrder(userId: String, order: OrderRecord): Result<String> {
        val col = userDoc(userId).collection("orders")
        val path = if (order.id.isBlank()) "users/$userId/orders" else "users/$userId/orders/${order.id}"
        return try {
            verifyOwner(userId)
            require(order.serviceName.isNotBlank()) { "اسم الخدمة أو الطلب مطلوب" }
            require(order.customerPhone.trim().length >= 3) { "رقم هاتف العميل مطلوب" }
            val profit = BusinessCommerceUtils.calculateProfit(order.buyPrice, order.finalSellPrice)
            val number = order.orderNumber.ifBlank { BusinessCommerceUtils.generateOrderNumber() }
            val custId = order.customerId.ifBlank {
                order.customerPhone.replace(Regex("[^a-zA-Z0-9_\\-]"), "").ifBlank { "cust_${System.currentTimeMillis()}" }
            }
            val id = if (order.id.isBlank()) {
                val fields = mapOf(
                    "orderNumber" to number.take(64),
                    "customerId" to custId.take(128),
                    "customerName" to order.customerName.trim().ifBlank { order.customerPhone }.take(120),
                    "customerPhone" to order.customerPhone.trim().take(32),
                    "itemType" to order.itemTypeEnum().name,
                    "itemId" to order.itemId.take(128),
                    "serviceName" to order.serviceName.trim().take(200),
                    "buyPrice" to order.buyPrice.coerceAtLeast(0.0),
                    "finalSellPrice" to order.finalSellPrice.coerceAtLeast(0.0),
                    "profit" to profit,
                    "negotiatedDiscountApplied" to order.negotiatedDiscountApplied.coerceAtLeast(0.0),
                    "paymentMethodName" to order.paymentMethodName.trim().take(120),
                    "receiptId" to order.receiptId.take(128),
                    "receiptUrl" to order.receiptUrl.take(450000),
                    "supplierId" to order.supplierId.take(128),
                    "supplierName" to order.supplierName.trim().take(160),
                    "status" to order.statusEnum().name,
                    "staffNotes" to order.staffNotes.trim().take(2000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val ref = col.document()
                ref.set(fields).await()
                if (order.supplierId.isNotBlank()) {
                    runCatching {
                        userDoc(userId).collection("suppliers").document(order.supplierId)
                            .update("totalOrders", FieldValue.increment(1), "updatedAt", FieldValue.serverTimestamp())
                            .await()
                    }
                }
                runCatching {
                    userDoc(userId).update(
                        "totalOrders", FieldValue.increment(1),
                        "updatedAt", FieldValue.serverTimestamp()
                    ).await()
                }
                ref.id
            } else {
                val updates = mapOf(
                    "serviceName" to order.serviceName.trim().take(200),
                    "buyPrice" to order.buyPrice.coerceAtLeast(0.0),
                    "finalSellPrice" to order.finalSellPrice.coerceAtLeast(0.0),
                    "profit" to profit,
                    "negotiatedDiscountApplied" to order.negotiatedDiscountApplied.coerceAtLeast(0.0),
                    "paymentMethodName" to order.paymentMethodName.trim().take(120),
                    "receiptId" to order.receiptId.take(128),
                    "receiptUrl" to order.receiptUrl.take(450000),
                    "supplierId" to order.supplierId.take(128),
                    "supplierName" to order.supplierName.trim().take(160),
                    "status" to order.statusEnum().name,
                    "staffNotes" to order.staffNotes.trim().take(2000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                col.document(order.id).update(updates).await()
                order.id
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(
        userId: String,
        orderId: String,
        status: OrderStatus,
        staffNotes: String? = null
    ): Result<Unit> = runCatching {
        verifyOwner(userId)
        val updates = mutableMapOf<String, Any>(
            "status" to status.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (staffNotes != null) updates["staffNotes"] = staffNotes.trim().take(2000)
        userDoc(userId).collection("orders").document(orderId).update(updates).await()
        Unit
    }

    suspend fun deleteOrder(userId: String, orderId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("orders").document(orderId).delete().await()
        Unit
    }

    // --- Receipts ---
    fun observeReceipts(userId: String): Flow<List<PaymentReceipt>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/receipts"
        emitAll(
            userDoc(userId).collection("receipts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(PaymentReceipt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun submitReceiptWithDuplicateCheck(
        userId: String,
        receipt: PaymentReceipt,
        existingReceipts: List<PaymentReceipt>
    ): Result<Pair<String, Boolean>> {
        val col = userDoc(userId).collection("receipts")
        val path = "users/$userId/receipts"
        return try {
            verifyOwner(userId)
            val txClean = receipt.transactionRef.trim()
            val hashClean = receipt.imageHash.trim()
            val isDuplicate = existingReceipts.any { old ->
                (txClean.length >= 4 && old.transactionRef.equals(txClean, ignoreCase = true)) ||
                    (hashClean.length >= 16 && old.imageHash == hashClean)
            }
            val finalStatus = if (isDuplicate) {
                ReceiptVerificationStatus.DUPLICATE.name
            } else {
                receipt.statusEnum().name
            }
            val ref = col.document()
            val payload = mapOf(
                "orderId" to receipt.orderId.take(128),
                "orderNumber" to receipt.orderNumber.take(64),
                "customerId" to receipt.customerId.ifBlank { "unknown" }.take(128),
                "customerName" to receipt.customerName.trim().ifBlank { "عميل" }.take(120),
                "customerPhone" to receipt.customerPhone.trim().ifBlank { "000" }.take(32),
                "amount" to receipt.amount.coerceAtLeast(0.0),
                "expectedAmount" to receipt.expectedAmount.coerceAtLeast(0.0),
                "transactionRef" to txClean.take(120),
                "txDate" to receipt.txDate.trim().take(80),
                "beneficiaryName" to receipt.beneficiaryName.trim().take(160),
                "paymentMethodName" to receipt.paymentMethodName.trim().take(120),
                "imageData" to receipt.imageData.take(550000),
                "imageHash" to hashClean.take(128),
                "duplicateFlag" to isDuplicate,
                "aiAnalysisNotes" to receipt.aiAnalysisNotes.trim().take(2000),
                "verificationStatus" to finalStatus,
                "verifiedBy" to receipt.verifiedBy.trim().take(120),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()

            if (receipt.orderId.isNotBlank() && !isDuplicate) {
                runCatching {
                    userDoc(userId).collection("orders").document(receipt.orderId).update(
                        mapOf(
                            "receiptId" to ref.id,
                            "status" to OrderStatus.RECEIPT_RECEIVED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(ref.id to isDuplicate)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmReceiptPayment(
        userId: String,
        receipt: PaymentReceipt,
        order: OrderRecord?,
        confirmedBy: String
    ): Result<Unit> {
        val path = "users/$userId/receipts/${receipt.id}"
        return try {
            verifyOwner(userId)
            userDoc(userId).collection("receipts").document(receipt.id).update(
                mapOf(
                    "verificationStatus" to ReceiptVerificationStatus.VERIFIED.name,
                    "verifiedBy" to confirmedBy.ifBlank { "المالك" }.take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (order != null) {
                userDoc(userId).collection("orders").document(order.id).update(
                    mapOf(
                        "status" to OrderStatus.PAYMENT_CONFIRMED.name,
                        "receiptId" to receipt.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                runCatching {
                    val custRef = userDoc(userId).collection("customers").document(order.customerId)
                    val custSnap = custRef.get().await()
                    if (custSnap.exists()) {
                        val nextOrders = (custSnap.getLong("totalOrdersCount") ?: 0L).toInt() + 1
                        val nextSpent = (custSnap.getDouble("totalSpent") ?: 0.0) + order.finalSellPrice
                        val tier = if (nextOrders >= 3 || nextSpent >= 200.0) CustomerTier.VIP.name else CustomerTier.REGULAR.name
                        custRef.update(
                            mapOf(
                                "totalOrdersCount" to nextOrders,
                                "totalSpent" to nextSpent,
                                "tier" to tier,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }

                runCatching {
                    userDoc(userId).update(
                        mapOf(
                            "totalSales" to FieldValue.increment(order.finalSellPrice),
                            "totalProfit" to FieldValue.increment(order.profit),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectReceipt(userId: String, receiptId: String, note: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("receipts").document(receiptId).update(
            mapOf(
                "verificationStatus" to ReceiptVerificationStatus.REJECTED.name,
                "aiAnalysisNotes" to note.trim().take(2000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    suspend fun deleteReceipt(userId: String, receiptId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("receipts").document(receiptId).delete().await()
        Unit
    }

    // --- Staff ---
    fun observeStaff(userId: String): Flow<List<StaffMember>> = flow {
        verifyOwner(userId)
        val path = "users/$userId/staff"
        emitAll(
            userDoc(userId).collection("staff")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StaffMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .withLogging(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveStaffMember(userId: String, member: StaffMember): Result<String> {
        val col = userDoc(userId).collection("staff")
        val path = if (member.id.isBlank()) "users/$userId/staff" else "users/$userId/staff/${member.id}"
        return try {
            verifyOwner(userId)
            require(member.name.isNotBlank()) { "اسم الموظف مطلوب" }
            val fields = mutableMapOf<String, Any>(
                "name" to member.name.trim().take(120),
                "email" to member.email.trim().take(160),
                "phone" to member.phone.trim().take(32),
                "roleTitle" to member.roleTitle.trim().ifBlank { "موظف" }.take(100),
                "active" to member.active,
                "canViewOrders" to member.canViewOrders,
                "canReplyCustomers" to member.canReplyCustomers,
                "canConfirmPayment" to member.canConfirmPayment,
                "canDeliverOrders" to member.canDeliverOrders,
                "canManageServices" to member.canManageServices,
                "canEditPrices" to member.canEditPrices,
                "canViewProfits" to member.canViewProfits,
                "canManageSettings" to member.canManageSettings,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val id = if (member.id.isBlank()) {
                fields["createdAt"] = FieldValue.serverTimestamp()
                val ref = col.document()
                ref.set(fields).await()
                ref.id
            } else {
                col.document(member.id).update(fields).await()
                member.id
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStaffMember(userId: String, staffId: String): Result<Unit> = runCatching {
        verifyOwner(userId)
        userDoc(userId).collection("staff").document(staffId).delete().await()
        Unit
    }

    // --- Alert Settings ---
    fun observeAlertConfig(userId: String): Flow<AlertConfig?> = flow {
        verifyOwner(userId)
        val path = "users/$userId/alertSettings/main"
        emitAll(
            userDoc(userId).collection("alertSettings").document("main").snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AlertConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .withLogging(userId, OperationType.GET, path)
        )
    }

    suspend fun saveAlertConfig(userId: String, config: AlertConfig): Result<Unit> {
        val path = "users/$userId/alertSettings/main"
        return try {
            verifyOwner(userId)
            val ref = userDoc(userId).collection("alertSettings").document("main")
            val exists = ref.get().await().exists()
            val fields = mutableMapOf<String, Any>(
                "enabled" to config.enabled,
                "ringtoneName" to config.toneEnum().name,
                "volumePercent" to config.volumePercent.coerceIn(0, 100),
                "ringDurationSec" to config.ringDurationSec.coerceIn(5, 600),
                "pauseDurationSec" to config.pauseDurationSec.coerceIn(0, 600),
                "repeatCount" to config.repeatCount.coerceIn(1, 20),
                "vibrationEnabled" to config.vibrationEnabled,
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
}

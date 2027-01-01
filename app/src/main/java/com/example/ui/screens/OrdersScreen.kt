package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.OrderItemType
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.ServiceItem
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UiState
import com.example.data.util.BusinessCommerceUtils
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatArabicTimestamp
import com.example.ui.components.formatCurrency
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun OrdersScreen(
    ordersState: UiState<List<OrderRecord>>,
    servicesState: UiState<List<ServiceItem>>,
    subscriptionsState: UiState<List<SubscriptionPlan>>,
    paymentMethodsState: UiState<List<PaymentMethodConfig>>,
    canViewProfits: Boolean,
    canConfirmPayment: Boolean,
    canDeliverOrders: Boolean,
    isBusy: Boolean,
    onSaveOrder: (OrderRecord) -> Unit,
    onUpdateOrderStatus: (OrderRecord, OrderStatus) -> Unit,
    onDeleteOrder: (String) -> Unit
) {
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val services = (servicesState as? UiState.Success)?.data.orEmpty()
    val subscriptions = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentMethodsState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filtered = orders.filter { o ->
        val statusOk = statusFilter == null || o.statusEnum() == statusFilter
        val q = searchQuery.trim()
        val queryOk = q.isBlank() ||
            o.orderNumber.contains(q, true) ||
            o.customerName.contains(q, true) ||
            o.customerPhone.contains(q, true) ||
            o.serviceName.contains(q, true)
        statusOk && queryOk
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "إدارة الطلبات (${orders.size})",
                        icon = Icons.Default.ShoppingCart,
                        subtitle = "متابعة دورة حياة كل طلب من الطلب الجديد حتى التسليم والربح"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FaizTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "بحث برقم الطلب أو اسم العميل أو الخدمة",
                            trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("create_order_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "إنشاء طلب")
                            Spacer(Modifier.width(4.dp))
                            Text("طلب جديد", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("الكل (${orders.size})") }
                        )
                        OrderStatus.entries.forEach { st ->
                            val count = orders.count { it.statusEnum() == st }
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = st },
                                label = { Text("${st.arabicLabel} ($count)") }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لا توجد طلبات مطابقة حالياً. عند اتفاق المساعد مع العميل أو عند إنشاء طلب يدوي سيظهر هنا فوراً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { order ->
                    val statusColor = when (order.statusEnum()) {
                        OrderStatus.DELIVERED, OrderStatus.PAYMENT_CONFIRMED -> EmeraldWhatsApp
                        OrderStatus.RECEIPT_RECEIVED, OrderStatus.AWAITING_VERIFICATION, OrderStatus.AWAITING_PAYMENT -> AmberWarning
                        OrderStatus.CANCELLED -> CrimsonError
                        else -> accent
                    }

                    FaizCard(borderColor = statusColor.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${order.orderNumber} • ${order.serviceName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${order.customerName} (${order.customerPhone})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = accent
                                )
                            }
                            StatusPill(
                                label = order.statusEnum().arabicLabel,
                                active = order.statusEnum() in listOf(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.DELIVERED),
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = statusColor
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("السعر النهائي: ${formatCurrency(order.finalSellPrice)}", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            if (canViewProfits) {
                                Text("الربح: ${formatCurrency(order.profit)}", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                            }
                            Text(formatArabicTimestamp(order.createdAt), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }

                        if (order.paymentMethodName.isNotBlank() || order.staffNotes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ObsidianCardElevated,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        order.paymentMethodName.takeIf { it.isNotBlank() }?.let { "الدفع: $it" },
                                        order.staffNotes.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Next lifecycle step actions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canConfirmPayment && order.statusEnum() in listOf(OrderStatus.NEW, OrderStatus.AWAITING_PAYMENT, OrderStatus.RECEIPT_RECEIVED, OrderStatus.AWAITING_VERIFICATION)) {
                                Button(
                                    onClick = { onUpdateOrderStatus(order, OrderStatus.PAYMENT_CONFIRMED) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldWhatsApp, contentColor = ObsidianVoid),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("تأكيد الدفع", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (canDeliverOrders && order.statusEnum() in listOf(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.IN_PROGRESS, OrderStatus.AWAITING_DELIVERY)) {
                                Button(
                                    onClick = { onUpdateOrderStatus(order, OrderStatus.DELIVERED) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("تم التسليم", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (order.statusEnum() != OrderStatus.CANCELLED && order.statusEnum() != OrderStatus.DELIVERED) {
                                OutlinedButton(
                                    onClick = { onUpdateOrderStatus(order, OrderStatus.CANCELLED) },
                                    border = BorderStroke(1.dp, CrimsonError),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("إلغاء", color = CrimsonError)
                                }
                            }
                            IconButton(onClick = { onDeleteOrder(order.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف الطلب", tint = CrimsonError)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showCreateDialog) {
        CreateOrderDialog(
            services = services,
            subscriptions = subscriptions,
            paymentMethods = payments,
            onDismiss = { showCreateDialog = false },
            onCreate = { order ->
                onSaveOrder(order)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun CreateOrderDialog(
    services: List<ServiceItem>,
    subscriptions: List<SubscriptionPlan>,
    paymentMethods: List<PaymentMethodConfig>,
    onDismiss: () -> Unit,
    onCreate: (OrderRecord) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var serviceName by remember { mutableStateOf("") }
    var buyText by remember { mutableStateOf("") }
    var sellText by remember { mutableStateOf("") }
    var paymentName by remember { mutableStateOf(paymentMethods.firstOrNull { it.enabled }?.name.orEmpty()) }
    var itemType by remember { mutableStateOf(OrderItemType.SERVICE) }
    var itemId by remember { mutableStateOf("") }
    var supplierId by remember { mutableStateOf("") }
    var supplierName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text("إنشاء طلب جديد", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FaizTextField(customerName, { customerName = it }, "اسم العميل")
                FaizTextField(customerPhone, { customerPhone = it }, "رقم هاتف العميل *", placeholder = "967770000000")
                if (services.isNotEmpty() || subscriptions.isNotEmpty()) {
                    Text("اختيار سريع من الكتالوج:", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        services.take(12).forEach { s ->
                            FilterChip(
                                selected = itemId == s.id,
                                onClick = {
                                    itemType = OrderItemType.SERVICE
                                    itemId = s.id
                                    serviceName = s.name
                                    buyText = s.buyPrice.toString()
                                    sellText = s.sellPrice.toString()
                                    supplierId = s.supplierId
                                    supplierName = s.supplierName
                                },
                                label = { Text(s.name) }
                            )
                        }
                        subscriptions.take(12).forEach { sub ->
                            FilterChip(
                                selected = itemId == sub.id,
                                onClick = {
                                    itemType = OrderItemType.SUBSCRIPTION
                                    itemId = sub.id
                                    serviceName = sub.name
                                    buyText = sub.buyPrice.toString()
                                    sellText = sub.sellPrice.toString()
                                    supplierName = sub.supplierInfo
                                },
                                label = { Text(sub.name) }
                            )
                        }
                    }
                }
                FaizTextField(serviceName, { serviceName = it }, "اسم الخدمة / الاشتراك *")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FaizTextField(
                        buyText, { buyText = it }, "سعر التكلفة",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    FaizTextField(
                        sellText, { sellText = it }, "السعر النهائي *",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                FaizTextField(paymentName, { paymentName = it }, "طريقة الدفع")
                FaizTextField(notes, { notes = it }, "ملاحظات الموظف", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val buy = buyText.toDoubleOrNull() ?: 0.0
                    val sell = sellText.toDoubleOrNull() ?: 0.0
                    onCreate(
                        OrderRecord(
                            orderNumber = BusinessCommerceUtils.generateOrderNumber(),
                            customerName = customerName.ifBlank { customerPhone },
                            customerPhone = customerPhone,
                            itemType = itemType.name,
                            itemId = itemId,
                            serviceName = serviceName,
                            buyPrice = buy,
                            finalSellPrice = sell,
                            profit = BusinessCommerceUtils.calculateProfit(buy, sell),
                            paymentMethodName = paymentName,
                            supplierId = supplierId,
                            supplierName = supplierName,
                            status = OrderStatus.AWAITING_PAYMENT.name,
                            staffNotes = notes
                        )
                    )
                },
                enabled = customerPhone.trim().length >= 3 && serviceName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid)
            ) {
                Text("حفظ الطلب", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = TextMuted) } }
    )
}

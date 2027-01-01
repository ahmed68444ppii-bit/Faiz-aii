package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.Supplier
import com.example.data.model.UiState
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SuppliersScreen(
    suppliersState: UiState<List<Supplier>>,
    canViewProfits: Boolean,
    canManageServices: Boolean,
    isBusy: Boolean,
    onSaveSupplier: (Supplier) -> Unit,
    onDeleteSupplier: (String) -> Unit
) {
    val suppliers = (suppliersState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary
    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "إدارة الموردين (${suppliers.size})",
                        icon = Icons.Default.Store,
                        subtitle = "سجل خاص بالإدارة لا يُعرض أبداً للعملاء عبر المساعد الذكي"
                    )
                    Button(
                        onClick = { editingSupplier = Supplier() },
                        enabled = canManageServices && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_supplier_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("إضافة مورد جديد", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!canViewProfits) {
                item {
                    FaizCard(borderColor = CrimsonError.copy(alpha = 0.4f)) {
                        Text("بيانات أسعار الموردين مخفية وفق صلاحية الموظف الحالي.", color = CrimsonError)
                    }
                }
            }

            if (suppliers.isEmpty()) {
                item {
                    FaizCard {
                        Text("لا يوجد موردون مسجلون بعد. أضف مورديك لمتابعة التكاليف وعدد الطلبات.", color = TextMuted)
                    }
                }
            } else {
                items(suppliers, key = { it.id }) { sup ->
                    FaizCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sup.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                if (sup.contactInfo.isNotBlank()) {
                                    Text(sup.contactInfo, color = accent)
                                }
                            }
                            StatusPill(
                                label = if (sup.active) "نشط (${sup.totalOrders} طلب)" else "متوقف",
                                active = sup.active,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = TextMuted
                            )
                        }
                        if (sup.servicesSummary.isNotBlank()) {
                            Text("الخدمات: ${sup.servicesSummary}", color = TextSecondary)
                        }
                        if (canViewProfits && sup.defaultBuyPriceInfo.isNotBlank()) {
                            Text("أسعار الشراء: ${sup.defaultBuyPriceInfo}", color = EmeraldWhatsApp)
                        }
                        val extra = listOfNotNull(
                            sup.executionTime.takeIf { it.isNotBlank() }?.let { "التنفيذ: $it" },
                            sup.warrantySummary.takeIf { it.isNotBlank() }?.let { "الضمان: $it" }
                        )
                        if (extra.isNotEmpty()) {
                            Text(extra.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        }
                        if (canManageServices) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { editingSupplier = sup }) {
                                    Icon(Icons.Default.Edit, contentDescription = "تعديل المورد", tint = accent)
                                }
                                IconButton(onClick = { onDeleteSupplier(sup.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف المورد", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingSupplier?.let { draft ->
        var name by remember { mutableStateOf(draft.name) }
        var contact by remember { mutableStateOf(draft.contactInfo) }
        var servicesSummary by remember { mutableStateOf(draft.servicesSummary) }
        var buyInfo by remember { mutableStateOf(draft.defaultBuyPriceInfo) }
        var execTime by remember { mutableStateOf(draft.executionTime) }
        var warranty by remember { mutableStateOf(draft.warrantySummary) }
        var notes by remember { mutableStateOf(draft.notes) }
        var active by remember { mutableStateOf(draft.active) }

        AlertDialog(
            onDismissRequest = { editingSupplier = null },
            containerColor = ObsidianCard,
            title = { Text(if (draft.id.isBlank()) "إضافة مورد" else "تعديل المورد", color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FaizTextField(name, { name = it }, "اسم المورد *")
                    FaizTextField(contact, { contact = it }, "معلومات التواصل")
                    FaizTextField(servicesSummary, { servicesSummary = it }, "الخدمات المقدمة", singleLine = false)
                    FaizTextField(buyInfo, { buyInfo = it }, "تفاصيل أسعار الشراء")
                    FaizTextField(execTime, { execTime = it }, "سرعة التنفيذ")
                    FaizTextField(warranty, { warranty = it }, "الضمان")
                    FaizTextField(notes, { notes = it }, "ملاحظات", singleLine = false)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("مورد نشط", color = TextPrimary)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveSupplier(
                            draft.copy(
                                name = name,
                                contactInfo = contact,
                                servicesSummary = servicesSummary,
                                defaultBuyPriceInfo = buyInfo,
                                executionTime = execTime,
                                warrantySummary = warranty,
                                notes = notes,
                                active = active
                            )
                        )
                        editingSupplier = null
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid)
                ) { Text("حفظ", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editingSupplier = null }) { Text("إلغاء", color = TextMuted) } }
        )
    }
}

@Composable
fun ProfitsScreen(
    ordersState: UiState<List<OrderRecord>>,
    suppliersState: UiState<List<Supplier>>,
    canViewProfits: Boolean
) {
    val accent = MaterialTheme.colorScheme.primary
    if (!canViewProfits) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            FaizCard(modifier = Modifier.widthIn(max = 520.dp)) {
                SectionHeader(
                    title = "قسم الأرباح والتكاليف محجوب",
                    icon = Icons.Default.Lock,
                    accent = CrimsonError,
                    subtitle = "صلاحيات الموظف المفعلة حالياً لا تسمح بمشاهدة الأرباح وأسعار الشراء."
                )
            }
        }
        return
    }

    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val suppliers = (suppliersState as? UiState.Success)?.data.orEmpty()
    val activeOrders = orders.filter { it.statusEnum() != OrderStatus.CANCELLED }
    val paidOrDelivered = activeOrders.filter {
        it.statusEnum() in listOf(OrderStatus.PAYMENT_CONFIRMED, OrderStatus.IN_PROGRESS, OrderStatus.AWAITING_DELIVERY, OrderStatus.DELIVERED)
    }

    val now = System.currentTimeMillis()
    val dayAgo = now - 24L * 3600L * 1000L
    val weekAgo = now - 7L * 24L * 3600L * 1000L
    val monthAgo = now - 30L * 24L * 3600L * 1000L

    val totalSales = paidOrDelivered.sumOf { it.finalSellPrice }
    val totalCost = paidOrDelivered.sumOf { it.buyPrice }
    val netProfit = paidOrDelivered.sumOf { it.profit }
    val marginPct = if (totalSales > 0.0) ((netProfit / totalSales) * 100.0).toInt() else 0

    val todayProfit = paidOrDelivered.filter { (it.createdAt?.toDate()?.time ?: 0L) >= dayAgo }.sumOf { it.profit }
    val weekProfit = paidOrDelivered.filter { (it.createdAt?.toDate()?.time ?: 0L) >= weekAgo }.sumOf { it.profit }
    val monthProfit = paidOrDelivered.filter { (it.createdAt?.toDate()?.time ?: 0L) >= monthAgo }.sumOf { it.profit }

    val byService = paidOrDelivered.groupBy { it.serviceName.ifBlank { "خدمة" } }
        .mapValues { (_, list) -> Triple(list.size, list.sumOf { it.finalSellPrice }, list.sumOf { it.profit }) }
        .entries.sortedByDescending { it.value.third }

    val bySupplier = paidOrDelivered.filter { it.supplierName.isNotBlank() }
        .groupBy { it.supplierName }
        .mapValues { (_, list) -> Pair(list.size, list.sumOf { it.profit }) }
        .entries.sortedByDescending { it.value.second }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "لوحة الأرباح والتقارير المالية",
                        icon = Icons.Default.AttachMoney,
                        accent = EmeraldWhatsApp,
                        subtitle = "حساب تلقائي لصافي الأرباح والتكاليف حسب الطلب والخدمة والمورد"
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("إجمالي المبيعات المؤكدة", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                            Text(formatCurrency(totalSales), style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("تكلفة الشراء", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                            Text(formatCurrency(totalCost), style = MaterialTheme.typography.headlineSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("صافي الربح ($marginPct%)", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                            Text(formatCurrency(netProfit), style = MaterialTheme.typography.headlineSmall, color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ربح اليوم: ${formatCurrency(todayProfit)}", color = EmeraldWhatsApp)
                        Text("الأسبوع: ${formatCurrency(weekProfit)}", color = accent)
                        Text("الشهر: ${formatCurrency(monthProfit)}", color = TextPrimary)
                    }
                }
            }

            item {
                FaizCard {
                    Text("الربح حسب الخدمة:", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    if (byService.isEmpty()) {
                        Text("لا توجد طلبات مدفوعة مؤكدة بعد لحساب ربح الخدمات.", color = TextMuted)
                    } else {
                        byService.forEach { (srvName, stats) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$srvName (${stats.first} طلب)", color = TextPrimary, modifier = Modifier.weight(1f))
                                Text("مبيعات: ${formatCurrency(stats.second)}", color = TextSecondary)
                                Spacer(Modifier.width(10.dp))
                                Text("ربح: ${formatCurrency(stats.third)}", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                FaizCard {
                    Text("أداء الموردين (${suppliers.size}):", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    if (bySupplier.isEmpty()) {
                        Text("لم يتم ربط طلبات مدفوعة بموردين بعد.", color = TextMuted)
                    } else {
                        bySupplier.forEach { (supName, stats) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(supName, color = TextPrimary)
                                Text("${stats.first} طلب • ربح ${formatCurrency(stats.second)}", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

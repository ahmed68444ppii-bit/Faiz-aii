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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UiState
import com.example.data.util.BusinessCommerceUtils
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
fun SubscriptionsScreen(
    subscriptionsState: UiState<List<SubscriptionPlan>>,
    canViewProfits: Boolean,
    canManageServices: Boolean,
    isBusy: Boolean,
    onSaveSubscription: (SubscriptionPlan) -> Unit,
    onDeleteSubscription: (String) -> Unit
) {
    val subs = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary
    var searchQuery by remember { mutableStateOf("") }
    var editingSub by remember { mutableStateOf<SubscriptionPlan?>(null) }

    val filtered = subs.filter { s ->
        val q = searchQuery.trim()
        q.isBlank() || s.name.contains(q, true) || s.company.contains(q, true) || s.planType.contains(q, true)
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
                        title = "الاشتراكات الرقمية والذكاء الاصطناعي (${subs.size})",
                        icon = Icons.Default.Subscriptions,
                        subtitle = "باقات شهرية وسنوية، مدة التفعيل، الضمان، وبيانات الموردين السرية"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FaizTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "بحث في الاشتراكات",
                            trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { editingSub = SubscriptionPlan() },
                            enabled = canManageServices && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("add_subscription_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "إضافة اشتراك")
                            Spacer(Modifier.width(4.dp))
                            Text("إضافة", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لا توجد باقات اشتراك مضافة بعد. أضف اشتراكاتك الرقمية ليعرضها المساعد ويفاوض عليها ضمن الحد المسموح.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { plan ->
                    FaizCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plan.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = "${plan.company} • ${plan.planType} • ${plan.duration}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent
                                )
                            }
                            StatusPill(
                                label = if (plan.available) "متوفر" else "غير متوفر",
                                active = plan.available,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = CrimsonError
                            )
                        }

                        if (plan.features.isNotBlank()) {
                            Text(plan.features, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("البيع: ${formatCurrency(plan.sellPrice)}", color = accent, fontWeight = FontWeight.Bold)
                            Text("الحد الأدنى: ${formatCurrency(plan.minAllowedPrice)}", color = TextSecondary)
                            if (canViewProfits) {
                                Text("الربح: ${formatCurrency(plan.computedProfit())}", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                            }
                        }

                        val meta = listOfNotNull(
                            plan.deliveryMethod.takeIf { it.isNotBlank() }?.let { "التسليم: $it" },
                            plan.activationTime.takeIf { it.isNotBlank() }?.let { "التفعيل: $it" },
                            plan.warrantyDuration.takeIf { it.isNotBlank() }?.let { "الضمان: $it" }
                        )
                        if (meta.isNotEmpty()) {
                            Text(meta.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        }
                        if (canViewProfits && plan.supplierInfo.isNotBlank()) {
                            Text("بيانات المورد: ${plan.supplierInfo}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }

                        if (canManageServices) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { editingSub = plan }) {
                                    Icon(Icons.Default.Edit, contentDescription = "تعديل الاشتراك", tint = accent)
                                }
                                IconButton(onClick = { onDeleteSubscription(plan.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف الاشتراك", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingSub?.let { draft ->
        SubscriptionEditDialog(
            initial = draft,
            onDismiss = { editingSub = null },
            onSave = { updated ->
                onSaveSubscription(updated)
                editingSub = null
            }
        )
    }
}

@Composable
private fun SubscriptionEditDialog(
    initial: SubscriptionPlan,
    onDismiss: () -> Unit,
    onSave: (SubscriptionPlan) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var name by remember { mutableStateOf(initial.name) }
    var company by remember { mutableStateOf(initial.company) }
    var planType by remember { mutableStateOf(initial.planType) }
    var duration by remember { mutableStateOf(initial.duration) }
    var buyText by remember { mutableStateOf(if (initial.buyPrice > 0) initial.buyPrice.toString() else "") }
    var sellText by remember { mutableStateOf(if (initial.sellPrice > 0) initial.sellPrice.toString() else "") }
    var minText by remember { mutableStateOf(if (initial.minAllowedPrice > 0) initial.minAllowedPrice.toString() else "") }
    var features by remember { mutableStateOf(initial.features) }
    var deliveryMethod by remember { mutableStateOf(initial.deliveryMethod) }
    var activationTime by remember { mutableStateOf(initial.activationTime) }
    var warrantyDuration by remember { mutableStateOf(initial.warrantyDuration) }
    var warrantyTerms by remember { mutableStateOf(initial.warrantyTerms) }
    var supplierInfo by remember { mutableStateOf(initial.supplierInfo) }
    var available by remember { mutableStateOf(initial.available) }

    val buyNum = buyText.toDoubleOrNull() ?: 0.0
    val sellNum = sellText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(if (initial.id.isBlank()) "إضافة اشتراك رقمي" else "تعديل الاشتراك", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FaizTextField(name, { name = it }, "اسم الاشتراك *")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FaizTextField(company, { company = it }, "الشركة", modifier = Modifier.weight(1f))
                    FaizTextField(planType, { planType = it }, "نوع الباقة", modifier = Modifier.weight(1f))
                }
                FaizTextField(duration, { duration = it }, "مدة الاشتراك (شهر / سنة...)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FaizTextField(
                        buyText, { buyText = it }, "سعر الشراء",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    FaizTextField(
                        sellText, { sellText = it }, "سعر البيع *",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                FaizTextField(
                    minText, { minText = it }, "الحد الأدنى للبيع",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Text(
                    "الربح المتوقع: ${formatCurrency(BusinessCommerceUtils.calculateProfit(buyNum, sellNum))}",
                    color = EmeraldWhatsApp,
                    fontWeight = FontWeight.Bold
                )
                FaizTextField(features, { features = it }, "المميزات", singleLine = false, minLines = 2)
                FaizTextField(deliveryMethod, { deliveryMethod = it }, "طريقة التسليم")
                FaizTextField(activationTime, { activationTime = it }, "مدة التفعيل")
                FaizTextField(warrantyDuration, { warrantyDuration = it }, "مدة الضمان")
                FaizTextField(warrantyTerms, { warrantyTerms = it }, "شروط الضمان", singleLine = false)
                FaizTextField(supplierInfo, { supplierInfo = it }, "بيانات المورد (سرية)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("متوفر حالياً", color = TextPrimary)
                    Switch(checked = available, onCheckedChange = { available = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minAllowed = (minText.toDoubleOrNull() ?: sellNum).coerceAtMost(sellNum)
                    onSave(
                        initial.copy(
                            name = name,
                            company = company,
                            planType = planType,
                            duration = duration,
                            buyPrice = buyNum,
                            sellPrice = sellNum,
                            minAllowedPrice = minAllowed,
                            features = features,
                            deliveryMethod = deliveryMethod,
                            activationTime = activationTime,
                            warrantyDuration = warrantyDuration,
                            warrantyTerms = warrantyTerms,
                            supplierInfo = supplierInfo,
                            available = available
                        )
                    )
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid)
            ) {
                Text("حفظ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = TextMuted) } }
    )
}

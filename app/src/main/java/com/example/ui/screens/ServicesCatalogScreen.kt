package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ServiceItem
import com.example.data.model.Supplier
import com.example.data.model.UiState
import com.example.data.util.BusinessCommerceUtils
import com.example.ui.components.Base64ImagePreview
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
import com.example.ui.util.encodeUriImageToBase64
import com.example.ui.util.readUriBytes

@Composable
fun ServicesCatalogScreen(
    servicesState: UiState<List<ServiceItem>>,
    suppliersState: UiState<List<Supplier>>,
    canViewProfits: Boolean,
    canManageServices: Boolean,
    isBusy: Boolean,
    onSaveService: (ServiceItem) -> Unit,
    onDeleteService: (String) -> Unit,
    onImportCsv: (String) -> Unit
) {
    val context = LocalContext.current
    val services = (servicesState as? UiState.Success)?.data.orEmpty()
    val suppliers = (suppliersState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var editingService by remember { mutableStateOf<ServiceItem?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = readUriBytes(context, uri)?.first ?: return@rememberLauncherForActivityResult
            onImportCsv(bytes.decodeToString())
        }
    }

    val categories = remember(services) {
        services.map { it.category.ifBlank { "خدمات عامة" } }.distinct()
    }
    val filtered = services.filter { srv ->
        val catOk = selectedCategory == null || srv.category == selectedCategory
        val q = searchQuery.trim()
        val queryOk = q.isBlank() ||
            srv.name.contains(q, true) ||
            srv.category.contains(q, true) ||
            srv.description.contains(q, true)
        catOk && queryOk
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
                        title = "الخدمات والمنتجات (${services.size})",
                        icon = Icons.Default.Inventory2,
                        subtitle = "إدارة شاملة مع حساب الربح التلقائي واستيراد CSV / Excel"
                    )
                    FaizTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "بحث في الخدمات والمنتجات",
                        trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { editingService = ServiceItem() },
                            enabled = canManageServices && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("add_service_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة خدمة", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { csvLauncher.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "*/*")) },
                            enabled = canManageServices && !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, EmeraldWhatsApp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_services_csv_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = EmeraldWhatsApp)
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد CSV/Excel", color = EmeraldWhatsApp, maxLines = 1)
                        }
                    }

                    if (categories.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("الكل (${services.size})") }
                            )
                            categories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat) }
                                )
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لا توجد خدمات مضافة بعد. أضف خدمتك الأولى أو استورد جدول CSV ليقرأه المساعد الذكي فوراً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { srv ->
                    val autoProfit = BusinessCommerceUtils.calculateProfit(srv.buyPrice, srv.sellPrice)
                    FaizCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Base64ImagePreview(
                                base64Data = srv.imageData,
                                contentDescription = srv.name,
                                size = 56.dp,
                                fallbackIcon = Icons.Default.Inventory2
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(srv.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = "${srv.category} • الكمية: ${srv.stockQty}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextMuted
                                )
                            }
                            StatusPill(
                                label = if (srv.available && srv.stockQty > 0) "متوفر" else "غير متوفر",
                                active = srv.available && srv.stockQty > 0,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = CrimsonError
                            )
                        }

                        if (srv.description.isNotBlank()) {
                            Text(srv.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("سعر البيع: ${formatCurrency(srv.sellPrice)}", color = accent, fontWeight = FontWeight.Bold)
                            Text("الحد الأدنى: ${formatCurrency(srv.minAllowedPrice)}", color = TextSecondary)
                            if (canViewProfits) {
                                Text("الربح: ${formatCurrency(autoProfit)}", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                            }
                        }

                        val metaParts = listOfNotNull(
                            srv.executionTime.takeIf { it.isNotBlank() }?.let { "التنفيذ: $it" },
                            srv.warrantyDuration.takeIf { it.isNotBlank() }?.let { "الضمان: $it" },
                            srv.supplierName.takeIf { it.isNotBlank() && canViewProfits }?.let { "المورد: $it" }
                        )
                        if (metaParts.isNotEmpty()) {
                            Text(metaParts.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        }

                        if (canManageServices) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { editingService = srv }) {
                                    Icon(Icons.Default.Edit, contentDescription = "تعديل الخدمة", tint = accent)
                                }
                                IconButton(onClick = { onDeleteService(srv.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف الخدمة", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingService?.let { draft ->
        ServiceEditDialog(
            initial = draft,
            suppliers = suppliers,
            onDismiss = { editingService = null },
            onSave = { updated ->
                onSaveService(updated)
                editingService = null
            }
        )
    }
}

@Composable
private fun ServiceEditDialog(
    initial: ServiceItem,
    suppliers: List<Supplier>,
    onDismiss: () -> Unit,
    onSave: (ServiceItem) -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var name by remember { mutableStateOf(initial.name) }
    var category by remember { mutableStateOf(initial.category) }
    var description by remember { mutableStateOf(initial.description) }
    var imageData by remember { mutableStateOf(initial.imageData) }
    var buyText by remember { mutableStateOf(if (initial.buyPrice > 0) initial.buyPrice.toString() else "") }
    var sellText by remember { mutableStateOf(if (initial.sellPrice > 0) initial.sellPrice.toString() else "") }
    var minText by remember { mutableStateOf(if (initial.minAllowedPrice > 0) initial.minAllowedPrice.toString() else "") }
    var executionTime by remember { mutableStateOf(initial.executionTime) }
    var warrantyDuration by remember { mutableStateOf(initial.warrantyDuration) }
    var warrantyTerms by remember { mutableStateOf(initial.warrantyTerms) }
    var stockText by remember { mutableStateOf(initial.stockQty.toString()) }
    var available by remember { mutableStateOf(initial.available) }
    var supplierId by remember { mutableStateOf(initial.supplierId) }
    var supplierName by remember { mutableStateOf(initial.supplierName) }
    var requiredInfo by remember { mutableStateOf(initial.requiredInfo) }
    var notes by remember { mutableStateOf(initial.notes) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            encodeUriImageToBase64(context, uri, 540, 70)?.let { encoded ->
                imageData = encoded.base64
            }
        }
    }

    val buyNum = buyText.toDoubleOrNull() ?: 0.0
    val sellNum = sellText.toDoubleOrNull() ?: 0.0
    val autoProfit = BusinessCommerceUtils.calculateProfit(buyNum, sellNum)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(if (initial.id.isBlank()) "إضافة خدمة / منتج جديد" else "تعديل الخدمة", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Base64ImagePreview(
                        base64Data = imageData,
                        contentDescription = "صورة الخدمة",
                        size = 56.dp,
                        fallbackIcon = Icons.Default.Image
                    )
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("اختيار صورة")
                    }
                }
                FaizTextField(name, { name = it }, "اسم الخدمة *")
                FaizTextField(category, { category = it }, "التصنيف")
                FaizTextField(description, { description = it }, "الوصف", singleLine = false, minLines = 2)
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FaizTextField(
                        minText, { minText = it }, "أقل سعر للتفاوض",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    FaizTextField(
                        stockText, { stockText = it }, "الكمية المتاحة",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("الربح التلقائي المتوقع: ${formatCurrency(autoProfit)}", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                FaizTextField(executionTime, { executionTime = it }, "مدة التنفيذ")
                FaizTextField(warrantyDuration, { warrantyDuration = it }, "مدة الضمان")
                FaizTextField(warrantyTerms, { warrantyTerms = it }, "شروط الضمان", singleLine = false)
                FaizTextField(requiredInfo, { requiredInfo = it }, "المعلومات المطلوبة من العميل")
                if (suppliers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suppliers.forEach { sup ->
                            FilterChip(
                                selected = supplierId == sup.id,
                                onClick = {
                                    supplierId = sup.id
                                    supplierName = sup.name
                                },
                                label = { Text(sup.name) }
                            )
                        }
                    }
                }
                FaizTextField(supplierName, { supplierName = it }, "اسم المورد (سري للإدارة)")
                FaizTextField(notes, { notes = it }, "ملاحظات خاصة", singleLine = false)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الخدمة متوفرة للعملاء", color = TextPrimary)
                    Switch(checked = available, onCheckedChange = { available = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalMin = (minText.toDoubleOrNull() ?: sellNum).coerceAtMost(sellNum)
                    onSave(
                        initial.copy(
                            name = name,
                            category = category.ifBlank { "خدمات عامة" },
                            description = description,
                            imageData = imageData,
                            buyPrice = buyNum,
                            sellPrice = sellNum,
                            minAllowedPrice = finalMin,
                            profit = autoProfit,
                            executionTime = executionTime,
                            warrantyDuration = warrantyDuration,
                            warrantyTerms = warrantyTerms,
                            stockQty = stockText.toIntOrNull() ?: 99,
                            available = available,
                            supplierId = supplierId,
                            supplierName = supplierName,
                            requiredInfo = requiredInfo,
                            notes = notes
                        )
                    )
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid)
            ) {
                Text("حفظ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = TextMuted) }
        }
    )
}

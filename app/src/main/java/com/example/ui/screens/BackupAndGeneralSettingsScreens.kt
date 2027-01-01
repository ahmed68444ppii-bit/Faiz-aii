package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.Customer
import com.example.data.model.KnowledgeItem
import com.example.data.model.OrderRecord
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.ServiceItem
import com.example.data.model.SubscriptionPlan
import com.example.data.model.Supplier
import com.example.data.model.UiState
import com.example.data.util.BusinessCommerceUtils
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BrandAccentTheme
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.encodeUriImageToBase64
import com.example.ui.util.readUriBytes

@Composable
fun BackupExportScreen(
    servicesState: UiState<List<ServiceItem>>,
    subscriptionsState: UiState<List<SubscriptionPlan>>,
    paymentMethodsState: UiState<List<PaymentMethodConfig>>,
    suppliersState: UiState<List<Supplier>>,
    ordersState: UiState<List<OrderRecord>>,
    customersState: UiState<List<Customer>>,
    knowledgeItemsState: UiState<List<KnowledgeItem>>,
    canViewProfits: Boolean,
    isBusy: Boolean,
    onRestoreBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val services = (servicesState as? UiState.Success)?.data.orEmpty()
    val subscriptions = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentMethodsState as? UiState.Success)?.data.orEmpty()
    val suppliers = (suppliersState as? UiState.Success)?.data.orEmpty()
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val kb = (knowledgeItemsState as? UiState.Success)?.data.orEmpty()

    var pendingExportText by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null && pendingExportText.isNotEmpty()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingExportText.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                statusMessage = "تم حفظ الملف بنجاح على جهازك."
            }.onFailure {
                statusMessage = "تعذر حفظ الملف: ${it.localizedMessage}"
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = readUriBytes(context, uri)?.first ?: return@rememberLauncherForActivityResult
            onRestoreBackupJson(bytes.decodeToString())
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "النسخ الاحتياطي وتصدير البيانات",
                        icon = Icons.Default.Backup,
                        subtitle = "تصدير واستيراد نسخة كاملة JSON + تصدير CSV لخدماتك وطلباتك وعملائك"
                    )
                    statusMessage?.let { msg ->
                        Text(msg, color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                pendingExportText = BusinessCommerceUtils.buildWorkspaceBackupJson(
                                    services = services,
                                    subscriptions = subscriptions,
                                    paymentMethods = payments,
                                    suppliers = suppliers,
                                    knowledgeItems = kb
                                )
                                saveFileLauncher.launch("faiz_workspace_backup.json")
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_json_backup_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("نسخة JSON كاملة", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, EmeraldWhatsApp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("restore_json_backup_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = EmeraldWhatsApp)
                            Spacer(Modifier.width(6.dp))
                            Text("استعادة JSON", color = EmeraldWhatsApp)
                        }
                    }
                }
            }

            item {
                FaizCard {
                    Text("تصدير جداول CSV (متوافقة مع Excel):", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = {
                            pendingExportText = BusinessCommerceUtils.exportServicesCsv(services)
                            saveFileLauncher.launch("faiz_services.csv")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("تصدير الخدمات والمنتجات (${services.size})") }

                    OutlinedButton(
                        onClick = {
                            pendingExportText = BusinessCommerceUtils.exportOrdersCsv(orders)
                            saveFileLauncher.launch("faiz_orders.csv")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("تصدير الطلبات (${orders.size})") }

                    OutlinedButton(
                        onClick = {
                            pendingExportText = BusinessCommerceUtils.exportCustomersCsv(customers)
                            saveFileLauncher.launch("faiz_customers.csv")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("تصدير العملاء (${customers.size})") }

                    if (canViewProfits) {
                        OutlinedButton(
                            onClick = {
                                pendingExportText = BusinessCommerceUtils.exportProfitReportCsv(orders, suppliers)
                                saveFileLauncher.launch("faiz_profit_report.csv")
                            },
                            border = BorderStroke(1.dp, EmeraldWhatsApp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("تصدير تقرير الأرباح والموردين", color = EmeraldWhatsApp) }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun GeneralSettingsScreen(
    businessProfileState: UiState<BusinessProfile?>,
    userEmail: String,
    isBusy: Boolean,
    onSaveBranding: (businessName: String, logoData: String, themeAccent: String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val loaded = (businessProfileState as? UiState.Success)?.data ?: BusinessProfile()
    val accent = MaterialTheme.colorScheme.primary

    var businessName by remember { mutableStateOf(loaded.businessName) }
    var logoData by remember { mutableStateOf(loaded.logoData) }
    var selectedTheme by remember { mutableStateOf(BrandAccentTheme.fromRaw(loaded.themeAccent)) }

    LaunchedEffect(loaded) {
        businessName = loaded.businessName
        logoData = loaded.logoData
        selectedTheme = BrandAccentTheme.fromRaw(loaded.themeAccent)
    }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            encodeUriImageToBase64(context, uri, 420, 75)?.let { logoData = it.base64 }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "تخصيص هوية النشاط والشعار والألوان",
                        icon = Icons.Default.Palette,
                        subtitle = "عدّل اسم النشاط التجاري والشعار ولون المنصة من داخل التطبيق مباشرة"
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Base64ImagePreview(
                            base64Data = logoData,
                            contentDescription = "شعار النشاط",
                            size = 64.dp,
                            fallbackIcon = Icons.Default.Storefront
                        )
                        OutlinedButton(
                            onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.height(48.dp).testTag("pick_business_logo_button")
                        ) {
                            Text("تغيير شعار النشاط")
                        }
                    }

                    FaizTextField(
                        value = businessName,
                        onValueChange = { businessName = it },
                        label = "اسم النشاط التجاري المعروض"
                    )

                    Text("لون الهوية الملكية:", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val swatches = listOf(
                            BrandAccentTheme.GOLD to Pair("ذهبي ملكي", RoyalGold),
                            BrandAccentTheme.EMERALD to Pair("زمردي فاخر", EmeraldAccent),
                            BrandAccentTheme.CYAN to Pair("سماوي تقني", CyanAccent),
                            BrandAccentTheme.ROYAL_PURPLE to Pair("بنفسجي ملكي", PurpleAccent)
                        )
                        swatches.forEach { (themeKey, info) ->
                            val isSel = selectedTheme == themeKey
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.5.dp,
                                        if (isSel) info.second else TextMuted.copy(alpha = 0.3f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedTheme = themeKey }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(info.second)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(info.first, color = if (isSel) info.second else TextSecondary)
                            }
                        }
                    }

                    Button(
                        onClick = { onSaveBranding(businessName, logoData, selectedTheme.name) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_branding_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("حفظ الهوية وتطبيق الألوان", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                FaizCard {
                    SectionHeader(
                        title = "إدارة الحساب والأمان",
                        icon = Icons.Default.Settings,
                        subtitle = userEmail.ifBlank { "حساب Google معزول ومؤمن بالكامل" }
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, CrimsonError),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CrimsonError)
                        Spacer(Modifier.width(8.dp))
                        Text("تسجيل الخروج من الحساب", color = CrimsonError, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

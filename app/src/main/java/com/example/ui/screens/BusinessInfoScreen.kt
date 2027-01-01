package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.enableCustomDebugToken
import com.example.auth.getActiveAppCheckProviderLabel
import com.example.auth.getOrCreateDeviceDebugToken
import com.example.auth.isCustomDebugTokenEnabled
import com.example.auth.openFirebaseAppCheckConsole
import com.example.data.model.BusinessProfile
import com.example.data.model.KnowledgeCategory
import com.example.data.model.KnowledgeItem
import com.example.data.model.UiState
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.readUriBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessInfoScreen(
    businessProfileState: UiState<BusinessProfile?>,
    knowledgeItemsState: UiState<List<KnowledgeItem>>,
    aiTestState: UiState<String>,
    isBusy: Boolean,
    aiTestSources: List<String> = emptyList(),
    onSaveBusinessProfile: (BusinessProfile) -> Unit,
    onSaveKnowledgeItem: (KnowledgeItem) -> Unit,
    onDeleteKnowledgeItem: (String) -> Unit,
    onImportTrainingFile: (ByteArray, String, String) -> Unit = { _, _, _ -> },
    onTestGemini: (String) -> Unit
) {
    val context = LocalContext.current
    val profileData = (businessProfileState as? UiState.Success)?.data
    val knowledgeItems = (knowledgeItemsState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }

    var ownerName by remember { mutableStateOf("") }
    var businessName by remember { mutableStateOf("") }
    var businessDescription by remember { mutableStateOf("") }
    var servicesSummary by remember { mutableStateOf("") }
    var pricingSummary by remember { mutableStateOf("") }
    var offersSummary by remember { mutableStateOf("") }
    var workingHours by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var contactMethods by remember { mutableStateOf("") }
    var paymentMethods by remember { mutableStateOf("") }
    var returnPolicy by remember { mutableStateOf("") }
    var purchaseTerms by remember { mutableStateOf("") }
    var warrantyPolicy by remember { mutableStateOf("") }
    var fulfillmentDuration by remember { mutableStateOf("") }
    var specialInstructions by remember { mutableStateOf("") }

    val trainingFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val pair = readUriBytes(context, uri) ?: return@rememberLauncherForActivityResult
            var resolvedName = uri.lastPathSegment ?: "training_doc"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) resolvedName = cursor.getString(idx) ?: resolvedName
                }
            }
            onImportTrainingFile(pair.first, pair.second, resolvedName)
        }
    }

    LaunchedEffect(profileData) {
        if (profileData != null) {
            ownerName = profileData.ownerName
            businessName = profileData.businessName
            businessDescription = profileData.businessDescription
            servicesSummary = profileData.servicesSummary
            pricingSummary = profileData.pricingSummary
            offersSummary = profileData.offersSummary
            workingHours = profileData.workingHours
            location = profileData.location
            contactMethods = profileData.contactMethods
            paymentMethods = profileData.paymentMethods
            returnPolicy = profileData.returnPolicy
            purchaseTerms = profileData.purchaseTerms
            warrantyPolicy = profileData.warrantyPolicy
            fulfillmentDuration = profileData.fulfillmentDuration
            specialInstructions = profileData.specialInstructions
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<KnowledgeCategory?>(null) }
    var editingItem by remember { mutableStateOf<KnowledgeItem?>(null) }
    var showItemDialog by remember { mutableStateOf(false) }

    var testQuestion by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = NavyDeep,
            contentColor = CyanGlow,
            modifier = Modifier.widthIn(max = 900.dp)
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("بيانات العمل") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("قاعدة المعرفة (${knowledgeItems.size})") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("اختبار Gemini") }
            )
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        FaizCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Base64ImagePreview(
                                    base64Data = profileData?.logoData.orEmpty(),
                                    contentDescription = "شعار النشاط التجاري",
                                    size = 52.dp,
                                    fallbackIcon = Icons.Default.Storefront
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    SectionHeader(
                                        title = "الهوية الأساسية للنشاط التجاري",
                                        icon = Icons.Default.Business,
                                        subtitle = "يعتمد Gemini على هذه البيانات للرد بدقة دون اختراع (الشعار واللون من الإعدادات العامة)"
                                    )
                                }
                            }
                            FaizTextField(
                                value = ownerName,
                                onValueChange = { ownerName = it },
                                label = "اسم صاحب العمل"
                            )
                            FaizTextField(
                                value = businessName,
                                onValueChange = { businessName = it },
                                label = "اسم النشاط التجاري *"
                            )
                            FaizTextField(
                                value = businessDescription,
                                onValueChange = { businessDescription = it },
                                label = "وصف النشاط",
                                singleLine = false,
                                minLines = 2
                            )
                            FaizTextField(
                                value = servicesSummary,
                                onValueChange = { servicesSummary = it },
                                label = "الخدمات والمنتجات",
                                singleLine = false,
                                minLines = 3
                            )
                            FaizTextField(
                                value = pricingSummary,
                                onValueChange = { pricingSummary = it },
                                label = "الأسعار المعتمدة",
                                singleLine = false,
                                minLines = 2
                            )
                            FaizTextField(
                                value = offersSummary,
                                onValueChange = { offersSummary = it },
                                label = "العروض الحالية",
                                singleLine = false,
                                minLines = 2
                            )
                        }
                    }

                    item {
                        FaizCard {
                            SectionHeader(
                                title = "التشغيل والسياسات والتعليمات",
                                icon = Icons.Default.MenuBook,
                                accent = EmeraldWhatsApp
                            )
                            FaizTextField(
                                value = workingHours,
                                onValueChange = { workingHours = it },
                                label = "أوقات الدوام"
                            )
                            FaizTextField(
                                value = location,
                                onValueChange = { location = it },
                                label = "الموقع والعنوان"
                            )
                            FaizTextField(
                                value = contactMethods,
                                onValueChange = { contactMethods = it },
                                label = "وسائل التواصل",
                                singleLine = false,
                                minLines = 2
                            )
                            FaizTextField(
                                value = paymentMethods,
                                onValueChange = { paymentMethods = it },
                                label = "طرق الدفع المتاحة"
                            )
                            FaizTextField(
                                value = returnPolicy,
                                onValueChange = { returnPolicy = it },
                                label = "سياسة الاستبدال والاسترجاع",
                                singleLine = false,
                                minLines = 2
                            )
                            FaizTextField(
                                value = purchaseTerms,
                                onValueChange = { purchaseTerms = it },
                                label = "شروط الشراء والتعاقد",
                                singleLine = false,
                                minLines = 2
                            )
                            FaizTextField(
                                value = warrantyPolicy,
                                onValueChange = { warrantyPolicy = it },
                                label = "سياسة الضمان العامة",
                                singleLine = false,
                                minLines = 2
                            )
                            FaizTextField(
                                value = fulfillmentDuration,
                                onValueChange = { fulfillmentDuration = it },
                                label = "مدة تنفيذ الطلبات الافتراضية"
                            )
                            FaizTextField(
                                value = specialInstructions,
                                onValueChange = { specialInstructions = it },
                                label = "تعليمات خاصة للمساعد الذكي",
                                singleLine = false,
                                minLines = 3
                            )

                            Button(
                                onClick = {
                                    onSaveBusinessProfile(
                                        BusinessProfile(
                                            id = profileData?.id.orEmpty(),
                                            ownerName = ownerName,
                                            businessName = businessName,
                                            businessDescription = businessDescription,
                                            servicesSummary = servicesSummary,
                                            pricingSummary = pricingSummary,
                                            offersSummary = offersSummary,
                                            workingHours = workingHours,
                                            location = location,
                                            contactMethods = contactMethods,
                                            paymentMethods = paymentMethods,
                                            returnPolicy = returnPolicy,
                                            purchaseTerms = purchaseTerms,
                                            warrantyPolicy = warrantyPolicy,
                                            fulfillmentDuration = fulfillmentDuration,
                                            specialInstructions = specialInstructions,
                                            logoData = profileData?.logoData.orEmpty(),
                                            themeAccent = profileData?.themeAccent ?: "GOLD"
                                        )
                                    )
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanGlow,
                                    contentColor = NavyVoid
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("save_business_profile_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(Modifier.size(20.dp), color = NavyVoid, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("حفظ معلومات العمل", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            1 -> {
                val filteredItems = knowledgeItems.filter { item ->
                    val matchesCategory = selectedCategory == null || item.categoryEnum() == selectedCategory
                    val q = searchQuery.trim()
                    val matchesQuery = q.isBlank() ||
                        item.title.contains(q, ignoreCase = true) ||
                        item.content.contains(q, ignoreCase = true) ||
                        item.answer.contains(q, ignoreCase = true)
                    matchesCategory && matchesQuery
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedButton(
                            onClick = {
                                trainingFileLauncher.launch(
                                    arrayOf(
                                        "text/*",
                                        "application/pdf",
                                        "application/vnd.ms-excel",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("import_training_file_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = CyanGlow)
                            Spacer(Modifier.width(8.dp))
                            Text("استيراد ملف تدريب (TXT / CSV / PDF / Excel)", color = CyanGlow, fontWeight = FontWeight.Bold)
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FaizTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = "بحث داخل المعلومات",
                                trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanGlow) },
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    editingItem = KnowledgeItem()
                                    showItemDialog = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldWhatsApp,
                                    contentColor = NavyVoid
                                ),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("add_knowledge_item_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "إضافة معلومة")
                                Spacer(Modifier.width(4.dp))
                                Text("إضافة", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("الكل") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanGlow.copy(alpha = 0.2f),
                                    selectedLabelColor = CyanGlow
                                )
                            )
                            KnowledgeCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.arabicLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanGlow.copy(alpha = 0.2f),
                                        selectedLabelColor = CyanGlow
                                    )
                                )
                            }
                        }
                    }

                    if (filteredItems.isEmpty()) {
                        item {
                            FaizCard {
                                Text(
                                    text = "لا توجد معلومات مطابقة حالياً. أضف الأسئلة الشائعة، الأسعار، العروض، أو التعليمات ليقرأها Gemini بدقة.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                        }
                    } else {
                        items(filteredItems, key = { it.id }) { item ->
                            FaizCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = item.categoryEnum().arabicLabel,
                                        active = item.active,
                                        activeColor = CyanGlow
                                    )
                                    Row {
                                        IconButton(onClick = {
                                            editingItem = item
                                            showItemDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = CyanGlow)
                                        }
                                        IconButton(onClick = { onDeleteKnowledgeItem(item.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                if (item.answer.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = NavyCardElevated,
                                        border = BorderStroke(1.dp, NavyBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "الإجابة: ${item.answer}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = EmeraldWhatsApp,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        FaizCard {
                            SectionHeader(
                                title = "اختبار قراءة Gemini لمعلومات عملك",
                                icon = Icons.Default.AutoAwesome,
                                subtitle = "جرب سؤالاً بالفصحى أو باللهجة الخليجية أو اليمنية للتحقق من دقة الرد"
                            )
                            FaizTextField(
                                value = testQuestion,
                                onValueChange = { testQuestion = it },
                                label = "اكتب سؤال عميل افتراضي",
                                placeholder = "مثال: كم سعر التوصيل وهل عندكم عرض اليوم؟",
                                singleLine = false,
                                minLines = 3
                            )
                            Button(
                                onClick = { onTestGemini(testQuestion) },
                                enabled = aiTestState !is UiState.Loading,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanGlow,
                                    contentColor = NavyVoid
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("test_gemini_button")
                            ) {
                                if (aiTestState is UiState.Loading) {
                                    CircularProgressIndicator(Modifier.size(18.dp), color = NavyVoid, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Send, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("توليد رد Gemini الآن", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    item {
                        when (aiTestState) {
                            is UiState.Loading -> {
                                FaizCard {
                                    Text("جاري قراءة معلومات العمل وتوليد الرد...", color = CyanGlow)
                                }
                            }
                            is UiState.Error -> {
                                val context = LocalContext.current
                                val clipboard = LocalClipboardManager.current
                                val isAppCheckError = aiTestState.message.contains("app check", ignoreCase = true) ||
                                    aiTestState.message.contains("token is invalid", ignoreCase = true) ||
                                    aiTestState.message.contains("403", ignoreCase = true)
                                var debugEnabled by remember { mutableStateOf(isCustomDebugTokenEnabled(context)) }
                                var copiedFeedback by remember { mutableStateOf(false) }
                                val deviceToken = remember(context) { getOrCreateDeviceDebugToken(context) }

                                FaizCard(borderColor = MaterialTheme.colorScheme.error) {
                                    Text(aiTestState.message, color = MaterialTheme.colorScheme.error)
                                    if (isAppCheckError) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = NavyCardElevated,
                                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Security,
                                                        contentDescription = null,
                                                        tint = CyanGlow,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "الحل النهائي لتشغيل Gemini على جوالك:",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = CyanGlow,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    text = if (debugEnabled) {
                                                        "المزوّد الحالي: ${getActiveAppCheckProviderLabel()} (تم تفعيل رمز الجهاز)"
                                                    } else {
                                                        "المزوّد الحالي: ${getActiveAppCheckProviderLabel()}"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextMuted
                                                )
                                                Text(
                                                    text = "رمز الجهاز (Debug Token):\n$deviceToken",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextPrimary
                                                )
                                                Button(
                                                    onClick = {
                                                        val token = enableCustomDebugToken(context)
                                                        clipboard.setText(AnnotatedString(token))
                                                        debugEnabled = true
                                                        copiedFeedback = true
                                                    },
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = EmeraldWhatsApp,
                                                        contentColor = NavyVoid
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 2.dp)
                                                        .testTag("activate_copy_debug_token_button")
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        if (copiedFeedback) "تم النسخ ✓ — أعد فتح التطبيق"
                                                        else "تفعيل ونسخ رمز الجهاز",
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { openFirebaseAppCheckConsole(context) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, CyanGlow),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("open_firebase_appcheck_button")
                                                ) {
                                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = CyanGlow)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("فتح Firebase App Check", color = CyanGlow)
                                                }
                                                Text(
                                                    text = "1) افتح Firebase App Check ← اختر com.aistudio.faizai.wxbkmp ← القائمة ⋮ ← Manage debug tokens ← Add debug token ← الصق الرمز واضغط Save.\n2) أغلق التطبيق تماماً وافتحه من جديد.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            is UiState.Success -> {
                                if (aiTestState.data.isNotBlank()) {
                                    FaizCard(borderColor = EmeraldWhatsApp.copy(alpha = 0.6f)) {
                                        Text(
                                            text = "رد المساعد الذكي:",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = EmeraldWhatsApp
                                        )
                                        Text(
                                            text = aiTestState.data,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = TextPrimary
                                        )
                                        if (aiTestSources.isNotEmpty()) {
                                            Text(
                                                text = "المصادر التي اعتمد عليها المساعد:",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CyanGlow,
                                                fontWeight = FontWeight.Bold
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                aiTestSources.forEach { src ->
                                                    StatusPill(
                                                        label = src,
                                                        active = true,
                                                        activeColor = CyanGlow
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showItemDialog && editingItem != null) {
        KnowledgeItemDialog(
            initial = editingItem!!,
            onDismiss = { showItemDialog = false },
            onSave = { updated ->
                onSaveKnowledgeItem(updated)
                showItemDialog = false
            }
        )
    }
}

@Composable
private fun KnowledgeItemDialog(
    initial: KnowledgeItem,
    onDismiss: () -> Unit,
    onSave: (KnowledgeItem) -> Unit
) {
    var title by remember { mutableStateOf(initial.title) }
    var content by remember { mutableStateOf(initial.content) }
    var answer by remember { mutableStateOf(initial.answer) }
    var category by remember { mutableStateOf(initial.categoryEnum()) }
    var active by remember { mutableStateOf(initial.active) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = {
            Text(
                text = if (initial.id.isBlank()) "إضافة معلومة جديدة" else "تعديل المعلومة",
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("التصنيف:", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KnowledgeCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.arabicLabel) }
                        )
                    }
                }
                FaizTextField(value = title, onValueChange = { title = it }, label = "العنوان أو السؤال *")
                FaizTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = "التفاصيل أو النص *",
                    singleLine = false,
                    minLines = 2
                )
                FaizTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = "إجابة معتمدة (اختياري للأسئلة الشائعة)",
                    singleLine = false,
                    minLines = 2
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مفعل للذكاء الاصطناعي", color = TextPrimary)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            title = title,
                            content = content,
                            answer = answer,
                            category = category.name,
                            active = active
                        )
                    )
                },
                enabled = title.isNotBlank() && content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyVoid)
            ) {
                Text("حفظ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextMuted)
            }
        }
    )
}

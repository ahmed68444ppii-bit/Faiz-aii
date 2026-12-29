package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GroupOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LinkedDeviceStatus
import com.example.data.model.UiState
import com.example.data.model.WhatsAppConfig
import com.example.data.whatsapp.DirectWhatsAppPrefs
import com.example.ui.components.FaizCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.DateFormat
import java.util.Date

@Composable
fun WhatsAppConnectScreen(
    whatsAppConfigState: UiState<WhatsAppConfig?>,
    defaultBackendUrl: String,
    backendHealthStatus: String?,
    isBusy: Boolean,
    onToggleAssistant: (Boolean) -> Unit,
    onRequestPairingCode: (phoneNumber: String, backendUrl: String) -> Unit,
    onRefreshLinkedStatus: (backendUrl: String) -> Unit,
    onDisconnectLinkedDevice: (backendUrl: String) -> Unit,
    onSaveConfig: (WhatsAppConfig) -> Unit,
    onTestAndVerifyConnection: (WhatsAppConfig) -> Unit,
    onCheckBackendHealth: (String) -> Unit,
    onSendTestMessage: (phone: String, message: String) -> Unit
) {
    val context = LocalContext.current
    val directState by DirectWhatsAppPrefs.state.collectAsStateWithLifecycle()
    val configData = (whatsAppConfigState as? UiState.Success)?.data
    var showAdvancedMeta by remember { mutableStateOf(false) }

    val linkedConnected = configData?.linkedStatusEnum() == LinkedDeviceStatus.CONNECTED
    val isDirectActive = directState.permissionGranted && directState.autoReplyEnabled
    val isAnyReady = linkedConnected || isDirectActive
    val statusBorderColor = when {
        isAnyReady -> EmeraldWhatsApp.copy(alpha = 0.7f)
        directState.permissionGranted -> CyanGlow.copy(alpha = 0.45f)
        else -> AmberWarning.copy(alpha = 0.6f)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Simple Hero Connection Banner
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = NavyCard,
                    border = BorderStroke(1.5.dp, statusBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        NavyVoid.copy(alpha = 0.92f),
                                        if (isAnyReady) EmeraldWhatsApp.copy(alpha = 0.14f)
                                        else NavyCardElevated.copy(alpha = 0.9f)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isAnyReady -> EmeraldWhatsApp.copy(alpha = 0.18f)
                                                    directState.permissionGranted -> CyanGlow.copy(alpha = 0.16f)
                                                    else -> AmberWarning.copy(alpha = 0.16f)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isAnyReady) Icons.Default.CheckCircle
                                            else Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = when {
                                                isAnyReady -> EmeraldWhatsApp
                                                directState.permissionGranted -> CyanGlow
                                                else -> AmberWarning
                                            },
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "ربط الواتساب",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = when {
                                                linkedConnected -> "مرتبط بالأجهزة المرتبطة (+${configData.linkedPhoneNumber}) • يظهر «يكتب الآن»"
                                                isDirectActive -> "شغّال على رقمك ويرد تلقائياً عبر إشعارات الجوال"
                                                directState.permissionGranted -> "تم السماح — شغّل زر الرد التلقائي أو اربط بكود 8 أحرف"
                                                else -> "اربط برقم جوالك بكود 8 أحرف أو فعّل الربط المباشر بالأسفل"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                StatusPill(
                                    label = when {
                                        linkedConnected -> "مرتبط 24/7"
                                        isDirectActive -> "شغّال"
                                        directState.permissionGranted -> "متوقف"
                                        else -> "بانتظار الربط"
                                    },
                                    active = isAnyReady,
                                    activeColor = EmeraldWhatsApp,
                                    inactiveColor = if (directState.permissionGranted) CyanGlow else AmberWarning
                                )
                            }
                        }
                    }
                }
            }

            // Primary Recommended Method: Linked Devices via 8-Character Pairing Code (Live "Typing..." indicator)
            item {
                LinkedDevicePairingCard(
                    configData = configData,
                    defaultBackendUrl = defaultBackendUrl,
                    backendHealthStatus = backendHealthStatus,
                    isBusy = isBusy,
                    onRequestPairingCode = onRequestPairingCode,
                    onRefreshStatus = onRefreshLinkedStatus,
                    onDisconnectLinkedDevice = onDisconnectLinkedDevice,
                    onCheckBackendHealth = onCheckBackendHealth
                )
            }

            // Alternative: Direct On-Device Notification Permission
            item {
                FaizCard(
                    borderColor = if (directState.permissionGranted) EmeraldWhatsApp.copy(alpha = 0.55f)
                    else AmberWarning.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StepNumberBadge(
                                number = "1",
                                done = directState.permissionGranted
                            )
                            Column {
                                Text(
                                    text = "السماح بالوصول إلى واتساب",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (directState.permissionGranted) {
                                        "تم منح إذن قراءة إشعارات واتساب والرد عليها بنجاح"
                                    } else {
                                        "اضغط الزر بالأسفل وفعّل خيار FAIZ AI من القائمة"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    if (directState.permissionGranted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldWhatsApp.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, EmeraldWhatsApp.copy(alpha = 0.45f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldWhatsApp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "تم السماح لتطبيق FAIZ AI",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EmeraldWhatsApp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { DirectWhatsAppPrefs.openNotificationListenerSettings(context) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NavyBorder),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("manage_whatsapp_permission_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "إدارة الإذن",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = { DirectWhatsAppPrefs.openNotificationListenerSettings(context) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldWhatsApp,
                                contentColor = NavyVoid
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("grant_whatsapp_permission_button")
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "سماح بالوصول لواتساب الآن",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NavyCardElevated,
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "إذا كان الزر رمادياً أو ظهر «إعداد مقيّد»:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AmberWarning,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "1) اضغط أولاً «سماح بالوصول لواتساب الآن» وحاول تفعيل FAIZ AI حتى تظهر رسالة الحظر.\n2) ثم اضغط الزر بالأسفل لفتح «معلومات التطبيق» ← اضغط ⋮ بالأعلى ← «السماح بالإعدادات المقيدة».\n3) ارجع هنا واضغط «سماح بالوصول لواتساب الآن» وفعّل FAIZ AI.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                OutlinedButton(
                                    onClick = { DirectWhatsAppPrefs.openAppDetailsSettings(context) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_app_info_restricted_button")
                                ) {
                                    Text("فتح معلومات التطبيق (لإلغاء القيد)", color = AmberWarning)
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Big Power Toggle
            item {
                FaizCard(
                    borderColor = if (isDirectActive) EmeraldWhatsApp.copy(alpha = 0.55f) else NavyBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StepNumberBadge(
                                number = "2",
                                done = isDirectActive
                            )
                            Column {
                                Text(
                                    text = "تشغيل الرد التلقائي",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (directState.autoReplyEnabled) {
                                        "المساعد سيرد فوراً على رسائل العملاء حسب معلومات عملك"
                                    } else {
                                        "متوقف مؤقتاً — فعّل الزر للرد على الناس تلقائياً"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = directState.autoReplyEnabled,
                            onCheckedChange = { enabled ->
                                DirectWhatsAppPrefs.setAutoReplyEnabled(context, enabled)
                                onToggleAssistant(enabled)
                                if (enabled && !directState.permissionGranted) {
                                    DirectWhatsAppPrefs.openNotificationListenerSettings(context)
                                } else if (enabled) {
                                    DirectWhatsAppPrefs.requestRebindIfGranted(context)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = NavyVoid,
                                checkedTrackColor = EmeraldWhatsApp,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = NavyCardElevated
                            ),
                            modifier = Modifier.testTag("direct_whatsapp_master_switch")
                        )
                    }

                    // Simple App Selector Toggles
                    SimpleToggleRow(
                        icon = Icons.Default.Forum,
                        title = "واتساب العادي (WhatsApp)",
                        subtitle = "الرد على الرسائل الواردة إلى رقمك العادي",
                        checked = directState.replyWhatsAppPersonal,
                        onCheckedChange = { DirectWhatsAppPrefs.setReplyWhatsAppPersonal(context, it) },
                        testTag = "toggle_wa_personal"
                    )
                    SimpleToggleRow(
                        icon = Icons.Default.Storefront,
                        title = "واتساب للأعمال (WhatsApp Business)",
                        subtitle = "الرد على الرسائل الواردة إلى تطبيق الأعمال",
                        checked = directState.replyWhatsAppBusiness,
                        onCheckedChange = { DirectWhatsAppPrefs.setReplyWhatsAppBusiness(context, it) },
                        testTag = "toggle_wa_business"
                    )
                    SimpleToggleRow(
                        icon = Icons.Default.GroupOff,
                        title = "تجاهل المجموعات (القروبات)",
                        subtitle = "الرد فقط على المحادثات الفردية مع العملاء",
                        checked = directState.ignoreGroups,
                        onCheckedChange = { DirectWhatsAppPrefs.setIgnoreGroups(context, it) },
                        testTag = "toggle_ignore_groups"
                    )
                }
            }

            // Error Alert (if any real failure occurred in listener)
            if (directState.lastError.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "تنبيه من آخر محاولة رد تلقائي",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = directState.lastError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            IconButton(onClick = { DirectWhatsAppPrefs.clearError(context) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إخفاء التنبيه",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            // Live Activity Summary Card
            item {
                FaizCard {
                    SectionHeader(
                        title = "حالة الردود المباشرة",
                        icon = Icons.Default.PowerSettingsNew,
                        accent = EmeraldWhatsApp,
                        subtitle = "كل رسالة عميل تُحفظ تلقائياً في «المحادثات» وأي شكوى تظهر في «الشكاوى»"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = NavyCardElevated,
                            border = BorderStroke(1.dp, NavyBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = directState.repliedCount.toString(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = EmeraldWhatsApp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "ردود أُرسلت تلقائياً",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = NavyCardElevated,
                            border = BorderStroke(1.dp, NavyBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val lastTimeText = if (directState.lastReplyTimeMillis > 0L) {
                                    DateFormat.getTimeInstance(DateFormat.SHORT)
                                        .format(Date(directState.lastReplyTimeMillis))
                                } else {
                                    "—"
                                }
                                Text(
                                    text = lastTimeText,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CyanGlow,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "آخر رد مباشر",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }

                    if (directState.lastSenderName.isNotBlank() && directState.lastReplyPreview.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NavyCardElevated.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, NavyBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "آخر عميل تم الرد عليه: ${directState.lastSenderName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CyanGlow
                                )
                                Text(
                                    text = directState.lastReplyPreview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Battery Optimization Tip
            item {
                FaizCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryChargingFull,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "لضمان عمله حتى والشاشة مغلقة",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "اجعل البطارية لتطبيق FAIZ AI «بدون قيود» وأبقِ إشعارات واتساب مفعّلة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { DirectWhatsAppPrefs.openAppDetailsSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_battery_settings_button")
                    ) {
                        Text("فتح إعدادات التطبيق والبطارية", color = CyanGlow)
                    }
                }
            }

            // Optional Collapsed Advanced Meta Cloud API Section
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = NavyCard,
                    border = BorderStroke(1.dp, NavyBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvancedMeta = !showAdvancedMeta }
                        .testTag("toggle_advanced_meta_section")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "إعدادات متقدمة (Meta Cloud API)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                                Text(
                                    text = "اختياري — لا تحتاج هذا القسم عند استخدام الربط المباشر",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showAdvancedMeta) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showAdvancedMeta) "إخفاء الإعدادات المتقدمة" else "عرض الإعدادات المتقدمة",
                            tint = TextMuted
                        )
                    }
                }
                AnimatedVisibility(visible = showAdvancedMeta) {
                    Box(modifier = Modifier.padding(top = 12.dp)) {
                        MetaCloudApiSection(
                            configData = configData,
                            backendHealthStatus = backendHealthStatus,
                            isBusy = isBusy,
                            onSaveConfig = onSaveConfig,
                            onTestAndVerifyConnection = onTestAndVerifyConnection,
                            onCheckBackendHealth = onCheckBackendHealth,
                            onSendTestMessage = onSendTestMessage
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StepNumberBadge(
    number: String,
    done: Boolean
) {
    val bg: Color = if (done) EmeraldWhatsApp else CyanGlow.copy(alpha = 0.16f)
    val fg: Color = if (done) NavyVoid else CyanGlow
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (done) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "مكتمل",
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                text = number,
                style = MaterialTheme.typography.titleSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SimpleToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NavyCardElevated.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, NavyBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) EmeraldWhatsApp else TextMuted,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NavyVoid,
                    checkedTrackColor = EmeraldWhatsApp,
                    uncheckedThumbColor = TextMuted,
                    uncheckedTrackColor = NavyVoid
                ),
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

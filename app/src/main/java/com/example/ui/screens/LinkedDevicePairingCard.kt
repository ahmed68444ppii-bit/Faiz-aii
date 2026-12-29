package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LinkedDeviceStatus
import com.example.data.model.WhatsAppConfig
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
internal fun LinkedDevicePairingCard(
    configData: WhatsAppConfig?,
    defaultBackendUrl: String,
    backendHealthStatus: String?,
    isBusy: Boolean,
    onRequestPairingCode: (phoneNumber: String, backendUrl: String) -> Unit,
    onRefreshStatus: (backendUrl: String) -> Unit,
    onDisconnectLinkedDevice: (backendUrl: String) -> Unit,
    onCheckBackendHealth: (backendUrl: String) -> Unit
) {
    val clipboard = LocalClipboardManager.current

    var phoneInput by remember { mutableStateOf("") }
    var serverUrlInput by remember { mutableStateOf("") }
    var showServerField by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }

    LaunchedEffect(configData, defaultBackendUrl) {
        if (phoneInput.isBlank()) {
            val savedPhone = configData?.linkedPhoneNumber
            if (!savedPhone.isNullOrBlank()) {
                phoneInput = savedPhone
            }
        }
        if (serverUrlInput.isBlank()) {
            serverUrlInput = configData?.backendUrl?.ifBlank { defaultBackendUrl } ?: defaultBackendUrl
        }
    }

    val linkedStatus = configData?.linkedStatusEnum() ?: LinkedDeviceStatus.DISCONNECTED
    val pairingCode = configData?.linkedPairingCode.orEmpty()
    val effectiveServerUrl = serverUrlInput.trim().ifBlank { defaultBackendUrl.trim() }
    val needsServerConfig = effectiveServerUrl.isBlank()

    FaizCard(
        borderColor = when (linkedStatus) {
            LinkedDeviceStatus.CONNECTED -> EmeraldWhatsApp.copy(alpha = 0.7f)
            LinkedDeviceStatus.PAIRING_PENDING, LinkedDeviceStatus.CONNECTING -> CyanGlow.copy(alpha = 0.6f)
            LinkedDeviceStatus.ERROR -> CrimsonError.copy(alpha = 0.6f)
            LinkedDeviceStatus.DISCONNECTED -> CyanGlow.copy(alpha = 0.35f)
        }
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
                Icon(
                    imageVector = Icons.Default.PhonelinkLock,
                    contentDescription = null,
                    tint = EmeraldWhatsApp,
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = "ربط برقم الجوال (كود 8 أحرف)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "يُظهر «يكتب الآن...» عند العميل + مستقل لكل مستخدم",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanGlow
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(
                label = when (linkedStatus) {
                    LinkedDeviceStatus.CONNECTED -> "متصل"
                    LinkedDeviceStatus.PAIRING_PENDING -> "بانتظار الكود"
                    LinkedDeviceStatus.CONNECTING -> "يتصل..."
                    LinkedDeviceStatus.ERROR -> "خطأ"
                    LinkedDeviceStatus.DISCONNECTED -> "غير مرتبط"
                },
                active = linkedStatus == LinkedDeviceStatus.CONNECTED,
                activeColor = EmeraldWhatsApp,
                inactiveColor = when (linkedStatus) {
                    LinkedDeviceStatus.PAIRING_PENDING, LinkedDeviceStatus.CONNECTING -> CyanGlow
                    LinkedDeviceStatus.ERROR -> CrimsonError
                    else -> AmberWarning
                }
            )
        }

        if (linkedStatus == LinkedDeviceStatus.CONNECTED) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = EmeraldWhatsApp.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, EmeraldWhatsApp.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "متصل",
                            tint = EmeraldWhatsApp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "واتساب مرتبط بنجاح (+${configData?.linkedPhoneNumber.orEmpty()})",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldWhatsApp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "عند وصول أي رسالة، يظهر للعميل «يكتب الآن...» أثناء تفكير Gemini ثم يُرسل الرد تلقائياً حتى لو كان الجوال مغلقاً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        val linkedErr = configData?.linkedError.orEmpty()
        if (linkedErr.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = linkedErr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        FaizTextField(
            value = phoneInput,
            onValueChange = { phoneInput = it },
            label = "رقم جوالك مع رمز الدولة (بدون + أو أصفار بادئة)",
            placeholder = "مثال: 967771234567 أو 966501234567",
            modifier = Modifier.testTag("linked_phone_input")
        )

        if (needsServerConfig || showServerConfigToggle(showServerField)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NavyCardElevated,
                border = BorderStroke(1.dp, if (needsServerConfig) AmberWarning.copy(alpha = 0.5f) else NavyBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(
                        title = "رابط الخادم السحابي (Cloud Run)",
                        icon = Icons.Default.CloudQueue,
                        accent = CyanGlow,
                        subtitle = if (needsServerConfig) {
                            "أدخل رابط خادم FAIZ AI لتفعيل توليد كود الـ 8 أحرف لجميع المستخدمين"
                        } else {
                            "رابط الخادم المتصل حالياً"
                        }
                    )
                    FaizTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = "Backend URL",
                        placeholder = "https://faiz-ai-backend-xxxx.a.run.app",
                        modifier = Modifier.testTag("linked_backend_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onCheckBackendHealth(serverUrlInput) },
                            enabled = !isBusy && serverUrlInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("check_linked_backend_button")
                        ) {
                            Icon(Icons.Default.CloudQueue, contentDescription = null, tint = CyanGlow)
                            Spacer(Modifier.width(6.dp))
                            Text("فحص الخادم", color = CyanGlow)
                        }
                        if (!backendHealthStatus.isNullOrBlank()) {
                            Text(
                                text = backendHealthStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (backendHealthStatus.startsWith("متصل")) EmeraldWhatsApp else AmberWarning,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else {
            OutlinedButton(
                onClick = { showServerField = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, NavyBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("toggle_server_url_button")
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = TextMuted)
                Spacer(Modifier.width(6.dp))
                Text("تعديل رابط الخادم السحابي", color = TextSecondary)
            }
        }

        if (linkedStatus != LinkedDeviceStatus.CONNECTED) {
            Button(
                onClick = {
                    copiedNotice = false
                    onRequestPairingCode(phoneInput, effectiveServerUrl)
                },
                enabled = !isBusy && phoneInput.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldWhatsApp,
                    contentColor = NavyVoid
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("request_pairing_code_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = NavyVoid,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("جاري استخراج الكود...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.QrCode2, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (pairingCode.isBlank()) "جلب كود من 8 أحرف" else "تجديد كود من 8 أحرف",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        AnimatedVisibility(visible = pairingCode.isNotBlank() && linkedStatus != LinkedDeviceStatus.CONNECTED) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NavyVoid,
                border = BorderStroke(1.5.dp, CyanGlow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "كود ربط الواتساب الخاص بك (8 أحرف):",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NavyCardElevated, RoundedCornerShape(14.dp))
                            .padding(vertical = 14.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pairingCode,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = CyanGlow,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("pairing_code_value")
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(pairingCode.replace("-", "")))
                            copiedNotice = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanGlow),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("copy_pairing_code_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = CyanGlow)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (copiedNotice) "تم نسخ الكود!" else "نسخ الكود",
                            color = CyanGlow,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "خطوات الربط في تطبيق واتساب:\n1) افتح واتساب ← القائمة (⋮) ← الأجهزة المرتبطة.\n2) اضغط «ربط جهاز» ← اختر «الربط برقم الهاتف بدلاً من ذلك».\n3) أدخل الكود الظاهر أعلاه، ثم اضغط «تحديث حالة الربط» بالأسفل.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (linkedStatus != LinkedDeviceStatus.DISCONNECTED || pairingCode.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onRefreshStatus(effectiveServerUrl) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("refresh_linked_status_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = CyanGlow)
                    Spacer(Modifier.width(6.dp))
                    Text("تحديث الحالة", color = CyanGlow)
                }

                OutlinedButton(
                    onClick = { onDisconnectLinkedDevice(effectiveServerUrl) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("disconnect_linked_device_button")
                ) {
                    Icon(Icons.Default.LinkOff, contentDescription = null, tint = CrimsonError)
                    Spacer(Modifier.width(6.dp))
                    Text("إلغاء الربط", color = CrimsonError)
                }
            }
        }
    }
}

private fun showServerConfigToggle(expanded: Boolean): Boolean = expanded

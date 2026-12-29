package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Webhook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ConnectionStatus
import com.example.data.model.WhatsAppConfig
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyVoid

@Composable
internal fun MetaCloudApiSection(
    configData: WhatsAppConfig?,
    backendHealthStatus: String?,
    isBusy: Boolean,
    onSaveConfig: (WhatsAppConfig) -> Unit,
    onTestAndVerifyConnection: (WhatsAppConfig) -> Unit,
    onCheckBackendHealth: (String) -> Unit,
    onSendTestMessage: (phone: String, message: String) -> Unit
) {
    val clipboard = LocalClipboardManager.current

    var phoneNumberId by remember { mutableStateOf("") }
    var wabaId by remember { mutableStateOf("") }
    var accessToken by remember { mutableStateOf("") }
    var appSecret by remember { mutableStateOf("") }
    var webhookVerifyToken by remember { mutableStateOf("") }
    var backendUrl by remember { mutableStateOf("") }
    var webhookUrl by remember { mutableStateOf("") }

    var showToken by remember { mutableStateOf(false) }
    var showSecret by remember { mutableStateOf(false) }

    var testPhone by remember { mutableStateOf("") }
    var testText by remember { mutableStateOf("مرحباً! هذه رسالة اختبار من نظام FAIZ AI عبر WhatsApp Cloud API.") }

    LaunchedEffect(configData) {
        if (configData != null) {
            phoneNumberId = configData.phoneNumberId
            wabaId = configData.wabaId
            accessToken = configData.accessToken
            appSecret = configData.appSecret
            webhookVerifyToken = configData.webhookVerifyToken
            backendUrl = configData.backendUrl
            webhookUrl = configData.webhookUrl
        }
    }

    val currentStatus = configData?.statusEnum() ?: ConnectionStatus.DISCONNECTED
    val computedWebhookUrl = when {
        webhookUrl.isNotBlank() -> webhookUrl
        backendUrl.isNotBlank() -> "${backendUrl.trimEnd('/')}/webhook"
        else -> ""
    }

    fun buildDraftConfig(): WhatsAppConfig = (configData ?: WhatsAppConfig()).copy(
        phoneNumberId = phoneNumberId,
        wabaId = wabaId,
        accessToken = accessToken,
        appSecret = appSecret,
        webhookVerifyToken = webhookVerifyToken,
        webhookUrl = computedWebhookUrl,
        backendUrl = backendUrl,
        connectionStatus = currentStatus.name,
        verifiedPhoneName = configData?.verifiedPhoneName.orEmpty(),
        verifiedDisplayNumber = configData?.verifiedDisplayNumber.orEmpty(),
        lastError = configData?.lastError.orEmpty()
    )

    FaizCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = "Meta WhatsApp Cloud API",
                icon = Icons.Default.VerifiedUser,
                subtitle = "خيار متقدم لحسابات الشركات عبر Meta فقط"
            )
            StatusPill(
                label = currentStatus.arabicLabel,
                active = currentStatus == ConnectionStatus.CONNECTED,
                activeColor = EmeraldWhatsApp,
                inactiveColor = if (currentStatus == ConnectionStatus.ERROR) CrimsonError else AmberWarning
            )
        }

        if (!configData?.lastError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = configData!!.lastError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        FaizTextField(
            value = phoneNumberId,
            onValueChange = { phoneNumberId = it },
            label = "Phone Number ID",
            placeholder = "مثال: 428192040371112"
        )
        FaizTextField(
            value = wabaId,
            onValueChange = { wabaId = it },
            label = "WhatsApp Business Account ID (WABA ID)",
            placeholder = "مثال: 391827401928371"
        )
        FaizTextField(
            value = accessToken,
            onValueChange = { accessToken = it },
            label = "Meta Access Token",
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showToken = !showToken }) {
                    Icon(
                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "إظهار أو إخفاء التوكن",
                        tint = CyanGlow
                    )
                }
            }
        )
        FaizTextField(
            value = appSecret,
            onValueChange = { appSecret = it },
            label = "Meta App Secret",
            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showSecret = !showSecret }) {
                    Icon(
                        imageVector = if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "إظهار أو إخفاء App Secret",
                        tint = CyanGlow
                    )
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onSaveConfig(buildDraftConfig()) },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CyanGlow),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_whatsapp_config_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = CyanGlow)
                Spacer(Modifier.width(6.dp))
                Text("حفظ", color = CyanGlow)
            }

            Button(
                onClick = { onTestAndVerifyConnection(buildDraftConfig()) },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldWhatsApp,
                    contentColor = NavyVoid
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("verify_whatsapp_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = NavyVoid, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("اختبار الاتصال", fontWeight = FontWeight.Bold)
                }
            }
        }

        SectionHeader(
            title = "خادم Cloud Run و Webhook",
            icon = Icons.Default.Webhook,
            accent = EmeraldWhatsApp
        )
        FaizTextField(
            value = backendUrl,
            onValueChange = {
                backendUrl = it
                if (it.isNotBlank()) {
                    webhookUrl = "${it.trim().trimEnd('/')}/webhook"
                }
            },
            label = "رابط خادم Cloud Run",
            placeholder = "https://faiz-ai-backend-xxxx.a.run.app"
        )
        FaizTextField(
            value = webhookUrl,
            onValueChange = { webhookUrl = it },
            label = "Webhook Callback URL",
            trailingIcon = {
                IconButton(onClick = {
                    if (computedWebhookUrl.isNotBlank()) {
                        clipboard.setText(AnnotatedString(computedWebhookUrl))
                    }
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "نسخ Webhook URL", tint = CyanGlow)
                }
            }
        )
        FaizTextField(
            value = webhookVerifyToken,
            onValueChange = { webhookVerifyToken = it },
            label = "Webhook Verify Token",
            placeholder = "مثال: faiz_ai_verify_2026"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onCheckBackendHealth(backendUrl) },
                enabled = !isBusy && backendUrl.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavyCardElevated,
                    contentColor = CyanGlow
                ),
                border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.CloudQueue, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("فحص الخادم")
            }
            if (!backendHealthStatus.isNullOrBlank()) {
                Text(
                    text = backendHealthStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (backendHealthStatus.startsWith("متصل")) EmeraldWhatsApp else AmberWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        SectionHeader(
            title = "إرسال رسالة اختبارية عبر Meta API",
            icon = Icons.Default.Send,
            accent = CyanGlow
        )
        FaizTextField(
            value = testPhone,
            onValueChange = { testPhone = it },
            label = "رقم المستلم بالصيغة الدولية (بدون +)",
            placeholder = "مثال: 966501234567"
        )
        FaizTextField(
            value = testText,
            onValueChange = { testText = it },
            label = "نص الرسالة",
            singleLine = false,
            minLines = 2
        )
        Button(
            onClick = { onSendTestMessage(testPhone, testText) },
            enabled = !isBusy && testPhone.isNotBlank() && testText.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CyanGlow,
                contentColor = NavyVoid
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("send_test_whatsapp_button")
        ) {
            Icon(Icons.Default.Send, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("إرسال عبر Meta API", fontWeight = FontWeight.Bold)
        }
    }
}

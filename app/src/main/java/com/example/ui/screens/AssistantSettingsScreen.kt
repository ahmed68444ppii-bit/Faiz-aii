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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.disableCustomDebugToken
import com.example.auth.enableCustomDebugToken
import com.example.auth.getActiveAppCheckProviderLabel
import com.example.auth.getOrCreateDeviceDebugToken
import com.example.auth.isCustomDebugTokenEnabled
import com.example.auth.openFirebaseAppCheckConsole
import com.example.data.model.AssistantSettings
import com.example.data.model.ReplyLength
import com.example.data.model.ReplyStyle
import com.example.data.model.UiState
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

import com.example.data.util.BusinessCommerceUtils

@Composable
fun AssistantSettingsScreen(
    settingsState: UiState<AssistantSettings?>,
    userEmail: String,
    isBusy: Boolean,
    businessName: String = "متجرنا",
    onSaveSettings: (AssistantSettings) -> Unit,
    onSignOut: () -> Unit
) {
    val loaded = (settingsState as? UiState.Success)?.data ?: AssistantSettings()

    var autoReplyEnabled by remember { mutableStateOf(loaded.autoReplyEnabled) }
    var replyStyle by remember { mutableStateOf(loaded.styleEnum()) }
    var personaName by remember { mutableStateOf(loaded.personaName) }
    var replyLength by remember { mutableStateOf(loaded.lengthEnum()) }
    var welcomeMessage by remember { mutableStateOf(loaded.welcomeMessage) }
    var outOfHoursMessage by remember { mutableStateOf(loaded.outOfHoursMessage) }
    var excludedNumbers by remember { mutableStateOf(loaded.excludedNumbers) }
    var workingHoursEnabled by remember { mutableStateOf(loaded.workingHoursEnabled) }
    var workStartHour by remember { mutableStateOf(loaded.workStartHour) }
    var workEndHour by remember { mutableStateOf(loaded.workEndHour) }
    var humanHandoffEnabled by remember { mutableStateOf(loaded.humanHandoffEnabled) }
    var handoffKeywords by remember { mutableStateOf(loaded.handoffKeywords) }
    var supportArabicDialects by remember { mutableStateOf(loaded.supportArabicDialects) }
    var negotiationEnabled by remember { mutableStateOf(loaded.negotiationEnabled) }
    var maxDiscountText by remember { mutableStateOf(loaded.maxDiscountPercent.toString()) }
    var specialOffersRules by remember { mutableStateOf(loaded.specialOffersRules) }
    var voiceReplyEnabled by remember { mutableStateOf(loaded.voiceReplyEnabled) }
    var voiceTranscriptionEnabled by remember { mutableStateOf(loaded.voiceTranscriptionEnabled) }
    var allowedDialects by remember { mutableStateOf(loaded.allowedDialects) }

    LaunchedEffect(loaded) {
        autoReplyEnabled = loaded.autoReplyEnabled
        replyStyle = loaded.styleEnum()
        personaName = loaded.personaName
        replyLength = loaded.lengthEnum()
        welcomeMessage = loaded.welcomeMessage
        outOfHoursMessage = loaded.outOfHoursMessage
        excludedNumbers = loaded.excludedNumbers
        workingHoursEnabled = loaded.workingHoursEnabled
        workStartHour = loaded.workStartHour
        workEndHour = loaded.workEndHour
        humanHandoffEnabled = loaded.humanHandoffEnabled
        handoffKeywords = loaded.handoffKeywords
        supportArabicDialects = loaded.supportArabicDialects
        negotiationEnabled = loaded.negotiationEnabled
        maxDiscountText = loaded.maxDiscountPercent.toString()
        specialOffersRules = loaded.specialOffersRules
        voiceReplyEnabled = loaded.voiceReplyEnabled
        voiceTranscriptionEnabled = loaded.voiceTranscriptionEnabled
        allowedDialects = loaded.allowedDialects
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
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
                        title = "إعدادات المساعد الذكي",
                        icon = Icons.Default.Tune,
                        subtitle = "تخصيص شخصية Gemini وأسلوب الرد والرد التلقائي"
                    )
                    SettingSwitchRow(
                        title = "تفعيل الرد التلقائي عبر Gemini",
                        subtitle = "عند الإيقاف لن يرد المساعد تلقائياً على الرسائل الجديدة",
                        checked = autoReplyEnabled,
                        onCheckedChange = { autoReplyEnabled = it }
                    )
                    SettingSwitchRow(
                        title = "دعم الفصحى واللهجات الخليجية واليمنية",
                        subtitle = "فهم الأخطاء الإملائية والرسائل العامية بذكاء",
                        checked = supportArabicDialects,
                        onCheckedChange = { supportArabicDialects = it }
                    )
                    FaizTextField(
                        value = personaName,
                        onValueChange = { personaName = it },
                        label = "اسم شخصية المساعد"
                    )
                    Text("أسلوب الرد:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReplyStyle.entries.forEach { st ->
                            FilterChip(
                                selected = replyStyle == st,
                                onClick = { replyStyle = st },
                                label = { Text(st.arabicLabel) }
                            )
                        }
                    }

                    Text("طول الرد:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReplyLength.entries.forEach { len ->
                            FilterChip(
                                selected = replyLength == len,
                                onClick = { replyLength = len },
                                label = { Text(len.arabicLabel) }
                            )
                        }
                    }
                }
            }

            item {
                FaizCard {
                    SectionHeader(
                        title = "الرسائل والأوقات والاستثناءات",
                        icon = Icons.Default.Schedule,
                        accent = EmeraldWhatsApp
                    )
                    FaizTextField(
                        value = welcomeMessage,
                        onValueChange = { welcomeMessage = it },
                        label = "رسالة الترحيب (استخدم [اسم النشاط])",
                        singleLine = false,
                        minLines = 2
                    )
                    Text(
                        text = "معاينة الترحيب: ${BusinessCommerceUtils.buildDynamicWelcomeMessage(welcomeMessage, businessName)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldWhatsApp
                    )
                    SettingSwitchRow(
                        title = "تفعيل التفاوض الذكي",
                        subtitle = "يتفاوض المساعد حتى أقل سعر مسموح دون كشف التكلفة أو الربح",
                        checked = negotiationEnabled,
                        onCheckedChange = { negotiationEnabled = it }
                    )
                    if (negotiationEnabled) {
                        FaizTextField(
                            value = maxDiscountText,
                            onValueChange = { maxDiscountText = it.filter { ch -> ch.isDigit() } },
                            label = "الحد الأقصى لنسبة الخصم (%)"
                        )
                        FaizTextField(
                            value = specialOffersRules,
                            onValueChange = { specialOffersRules = it },
                            label = "قواعد العروض الخاصة للمساعد",
                            singleLine = false,
                            minLines = 2
                        )
                    }
                    SettingSwitchRow(
                        title = "تفريغ الرسائل الصوتية باللهجات",
                        subtitle = "تحويل صوت العميل إلى نص والرد عليه تلقائياً",
                        checked = voiceTranscriptionEnabled,
                        onCheckedChange = { voiceTranscriptionEnabled = it }
                    )
                    SettingSwitchRow(
                        title = "تشغيل نطق الردود بالصوت",
                        subtitle = "السماح بسماع ردود المساعد صوتياً داخل المحادثات",
                        checked = voiceReplyEnabled,
                        onCheckedChange = { voiceReplyEnabled = it }
                    )
                    FaizTextField(
                        value = allowedDialects,
                        onValueChange = { allowedDialects = it },
                        label = "اللهجات واللغات المدعومة"
                    )
                    SettingSwitchRow(
                        title = "تحديد أوقات تشغيل المساعد",
                        subtitle = "إرسال رسالة خارج أوقات العمل تلقائياً عند انتهاء الدوام",
                        checked = workingHoursEnabled,
                        onCheckedChange = { workingHoursEnabled = it }
                    )
                    if (workingHoursEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FaizTextField(
                                value = workStartHour,
                                onValueChange = { workStartHour = it },
                                label = "بداية الدوام",
                                modifier = Modifier.weight(1f)
                            )
                            FaizTextField(
                                value = workEndHour,
                                onValueChange = { workEndHour = it },
                                label = "نهاية الدوام",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    FaizTextField(
                        value = outOfHoursMessage,
                        onValueChange = { outOfHoursMessage = it },
                        label = "رسالة خارج أوقات العمل",
                        singleLine = false,
                        minLines = 2
                    )
                    FaizTextField(
                        value = excludedNumbers,
                        onValueChange = { excludedNumbers = it },
                        label = "أرقام مستثناة من الرد التلقائي (مفصولة بفاصلة)",
                        placeholder = "966500000001, 967770000002",
                        singleLine = false,
                        minLines = 2
                    )
                }
            }

            item {
                FaizCard {
                    SectionHeader(
                        title = "التحويل إلى موظف بشري",
                        icon = Icons.Default.SupportAgent,
                        accent = AmberWarning
                    )
                    SettingSwitchRow(
                        title = "تنبيه الإدارة عند طلب موظف بشري",
                        subtitle = "إرسال تنبيه داخل المحادثات عند طلب موظف أو شكوى دون إيقاف رد المساعد عن العميل",
                        checked = humanHandoffEnabled,
                        onCheckedChange = { humanHandoffEnabled = it }
                    )
                    FaizTextField(
                        value = handoffKeywords,
                        onValueChange = { handoffKeywords = it },
                        label = "كلمات التحويل المباشر (مفصولة بفاصلة)",
                        singleLine = false,
                        minLines = 2
                    )

                    Button(
                        onClick = {
                            onSaveSettings(
                                AssistantSettings(
                                    autoReplyEnabled = autoReplyEnabled,
                                    replyStyle = replyStyle.name,
                                    personaName = personaName,
                                    replyLength = replyLength.name,
                                    welcomeMessage = welcomeMessage,
                                    outOfHoursMessage = outOfHoursMessage,
                                    excludedNumbers = excludedNumbers,
                                    workingHoursEnabled = workingHoursEnabled,
                                    workStartHour = workStartHour,
                                    workEndHour = workEndHour,
                                    humanHandoffEnabled = humanHandoffEnabled,
                                    handoffKeywords = handoffKeywords,
                                    supportArabicDialects = supportArabicDialects,
                                    negotiationEnabled = negotiationEnabled,
                                    maxDiscountPercent = (maxDiscountText.toIntOrNull() ?: 10).coerceIn(0, 100),
                                    specialOffersRules = specialOffersRules,
                                    voiceReplyEnabled = voiceReplyEnabled,
                                    voiceTranscriptionEnabled = voiceTranscriptionEnabled,
                                    allowedDialects = allowedDialects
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
                            .testTag("save_assistant_settings_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = NavyVoid, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("حفظ إعدادات المساعد", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                val context = LocalContext.current
                val clipboard = LocalClipboardManager.current
                val deviceToken = remember(context) { getOrCreateDeviceDebugToken(context) }
                var customDebugEnabled by remember { mutableStateOf(isCustomDebugTokenEnabled(context)) }
                var copiedOnce by remember { mutableStateOf(false) }

                FaizCard {
                    SectionHeader(
                        title = "ربط Firebase و Gemini App Check",
                        icon = Icons.Default.Security,
                        accent = EmeraldWhatsApp,
                        subtitle = "المزوّد الحالي: ${getActiveAppCheckProviderLabel()}"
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
                            customDebugEnabled = true
                            copiedOnce = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldWhatsApp,
                            contentColor = NavyVoid
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_copy_debug_token_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (copiedOnce) "تم التفعيل والنسخ ✓ — أعد فتح التطبيق"
                            else "تفعيل ونسخ رمز الجهاز",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openFirebaseAppCheckConsole(context) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CyanGlow),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_open_appcheck_button")
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = CyanGlow)
                            Spacer(Modifier.width(6.dp))
                            Text("فتح Firebase", color = CyanGlow)
                        }
                        if (customDebugEnabled) {
                            OutlinedButton(
                                onClick = {
                                    disableCustomDebugToken(context)
                                    customDebugEnabled = false
                                    copiedOnce = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AmberWarning),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_reset_appcheck_button")
                            ) {
                                Text("الوضع التلقائي", color = AmberWarning)
                            }
                        }
                    }
                    Text(
                        text = "خطوة لمرة واحدة فقط: افتح Firebase ← اختر com.aistudio.faizai.wxbkmp ← Manage debug tokens ← Add debug token ← الصق الرمز ثم أعد فتح التطبيق.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }

            item {
                FaizCard {
                    SectionHeader(
                        title = "حساب الإدارة والأمان",
                        icon = Icons.Default.AutoAwesome,
                        subtitle = userEmail.ifBlank { "مسجل الدخول عبر Google" }
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CrimsonError),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CrimsonError)
                        Spacer(Modifier.width(8.dp))
                        Text("تسجيل الخروج الآمن", color = CrimsonError, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

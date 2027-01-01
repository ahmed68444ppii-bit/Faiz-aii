package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.core.content.ContextCompat
import com.example.data.model.AlertConfig
import com.example.data.model.AlertToneType
import com.example.data.model.StaffMember
import com.example.data.model.UiState
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun StaffScreen(
    staffState: UiState<List<StaffMember>>,
    activeStaffViewer: StaffMember?,
    canManageSettings: Boolean,
    isBusy: Boolean,
    onSaveStaff: (StaffMember) -> Unit,
    onDeleteStaff: (String) -> Unit,
    onSelectViewer: (StaffMember?) -> Unit
) {
    val staffList = (staffState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "إدارة الموظفين والصلاحيات (${staffList.size})",
                        icon = Icons.Default.Badge,
                        subtitle = "تحكم في 8 صلاحيات دقيقة لكل موظف وعاين التطبيق بصلاحياته"
                    )
                    if (activeStaffViewer != null) {
                        Button(
                            onClick = { onSelectViewer(null) },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianVoid),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("العودة لصلاحيات المالك الكاملة (${activeStaffViewer.name} مفعل الآن)", fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = { editingStaff = StaffMember() },
                        enabled = canManageSettings && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_staff_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("إضافة موظف جديد", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (staffList.isEmpty()) {
                item {
                    FaizCard {
                        Text("لا يوجد موظفون مضافون بعد. يمكنك إضافة فريق عمل وتحديد صلاحيات كل موظف بدقة.", color = TextMuted)
                    }
                }
            } else {
                items(staffList, key = { it.id }) { member ->
                    val isPreviewing = activeStaffViewer?.id == member.id
                    FaizCard(borderColor = if (isPreviewing) AmberWarning else accent.copy(alpha = 0.25f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("${member.roleTitle} • ${member.phone.ifBlank { member.email }}", color = accent)
                            }
                            StatusPill(
                                label = if (member.active) "نشط" else "موقوف",
                                active = member.active,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = CrimsonError
                            )
                        }

                        val activePerms = buildList {
                            if (member.canViewOrders) add("عرض الطلبات")
                            if (member.canReplyCustomers) add("الرد على العملاء")
                            if (member.canConfirmPayment) add("تأكيد الدفع")
                            if (member.canDeliverOrders) add("تسليم الطلبات")
                            if (member.canManageServices) add("إدارة الخدمات")
                            if (member.canEditPrices) add("تعديل الأسعار")
                            if (member.canViewProfits) add("رؤية الأرباح")
                            if (member.canManageSettings) add("الإعدادات")
                        }
                        Text(
                            text = "الصلاحيات: ${activePerms.joinToString(" • ").ifBlank { "بدون صلاحيات" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onSelectViewer(if (isPreviewing) null else member) },
                                border = BorderStroke(1.dp, if (isPreviewing) AmberWarning else accent),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    if (isPreviewing) "إلغاء المعاينة" else "معاينة صلاحياته",
                                    color = if (isPreviewing) AmberWarning else accent
                                )
                            }
                            if (canManageSettings) {
                                Row {
                                    IconButton(onClick = { editingStaff = member }) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل الموظف", tint = accent)
                                    }
                                    IconButton(onClick = { onDeleteStaff(member.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف الموظف", tint = CrimsonError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    editingStaff?.let { draft ->
        StaffEditDialog(
            initial = draft,
            onDismiss = { editingStaff = null },
            onSave = { updated ->
                onSaveStaff(updated)
                editingStaff = null
            }
        )
    }
}

@Composable
private fun StaffEditDialog(
    initial: StaffMember,
    onDismiss: () -> Unit,
    onSave: (StaffMember) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var name by remember { mutableStateOf(initial.name) }
    var email by remember { mutableStateOf(initial.email) }
    var phone by remember { mutableStateOf(initial.phone) }
    var roleTitle by remember { mutableStateOf(initial.roleTitle) }
    var active by remember { mutableStateOf(initial.active) }
    var canViewOrders by remember { mutableStateOf(initial.canViewOrders) }
    var canReplyCustomers by remember { mutableStateOf(initial.canReplyCustomers) }
    var canConfirmPayment by remember { mutableStateOf(initial.canConfirmPayment) }
    var canDeliverOrders by remember { mutableStateOf(initial.canDeliverOrders) }
    var canManageServices by remember { mutableStateOf(initial.canManageServices) }
    var canEditPrices by remember { mutableStateOf(initial.canEditPrices) }
    var canViewProfits by remember { mutableStateOf(initial.canViewProfits) }
    var canManageSettings by remember { mutableStateOf(initial.canManageSettings) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(if (initial.id.isBlank()) "إضافة موظف" else "تعديل الموظف والصلاحيات", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FaizTextField(name, { name = it }, "اسم الموظف *")
                FaizTextField(roleTitle, { roleTitle = it }, "المسمى الوظيفي")
                FaizTextField(phone, { phone = it }, "رقم الجوال")
                FaizTextField(email, { email = it }, "البريد الإلكتروني")
                PermSwitch("حساب نشط", active) { active = it }
                PermSwitch("عرض الطلبات", canViewOrders) { canViewOrders = it }
                PermSwitch("الرد على العملاء", canReplyCustomers) { canReplyCustomers = it }
                PermSwitch("تأكيد الدفع", canConfirmPayment) { canConfirmPayment = it }
                PermSwitch("تسليم الطلبات", canDeliverOrders) { canDeliverOrders = it }
                PermSwitch("إدارة الخدمات والمنتجات", canManageServices) { canManageServices = it }
                PermSwitch("تعديل الأسعار", canEditPrices) { canEditPrices = it }
                PermSwitch("رؤية الأرباح وأسعار الشراء", canViewProfits) { canViewProfits = it }
                PermSwitch("إدارة الإعدادات والنسخ الاحتياطي", canManageSettings) { canManageSettings = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            email = email,
                            phone = phone,
                            roleTitle = roleTitle,
                            active = active,
                            canViewOrders = canViewOrders,
                            canReplyCustomers = canReplyCustomers,
                            canConfirmPayment = canConfirmPayment,
                            canDeliverOrders = canDeliverOrders,
                            canManageServices = canManageServices,
                            canEditPrices = canEditPrices,
                            canViewProfits = canViewProfits,
                            canManageSettings = canManageSettings
                        )
                    )
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid)
            ) { Text("حفظ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = TextMuted) } }
    )
}

@Composable
private fun PermSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun AlertsSettingsScreen(
    alertConfigState: UiState<AlertConfig?>,
    isRinging: Boolean,
    isBusy: Boolean,
    onSaveAlertConfig: (AlertConfig) -> Unit,
    onTestRing: (AlertConfig) -> Unit,
    onStopRing: () -> Unit
) {
    val context = LocalContext.current
    val loaded = (alertConfigState as? UiState.Success)?.data ?: AlertConfig()
    val accent = MaterialTheme.colorScheme.primary

    var enabled by remember { mutableStateOf(loaded.enabled) }
    var tone by remember { mutableStateOf(loaded.toneEnum()) }
    var volumePercent by remember { mutableFloatStateOf(loaded.volumePercent.toFloat()) }
    var ringDurationSec by remember { mutableStateOf(loaded.ringDurationSec.toString()) }
    var pauseDurationSec by remember { mutableStateOf(loaded.pauseDurationSec.toString()) }
    var repeatCount by remember { mutableStateOf(loaded.repeatCount.toString()) }
    var vibrationEnabled by remember { mutableStateOf(loaded.vibrationEnabled) }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPermission = granted
    }

    LaunchedEffect(loaded) {
        enabled = loaded.enabled
        tone = loaded.toneEnum()
        volumePercent = loaded.volumePercent.toFloat()
        ringDurationSec = loaded.ringDurationSec.toString()
        pauseDurationSec = loaded.pauseDurationSec.toString()
        repeatCount = loaded.repeatCount.toString()
        vibrationEnabled = loaded.vibrationEnabled
    }

    val currentConfig = AlertConfig(
        enabled = enabled,
        ringtoneName = tone.name,
        volumePercent = volumePercent.toInt(),
        ringDurationSec = ringDurationSec.toIntOrNull() ?: 120,
        pauseDurationSec = pauseDurationSec.toIntOrNull() ?: 60,
        repeatCount = repeatCount.toIntOrNull() ?: 3,
        vibrationEnabled = vibrationEnabled
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    FaizCard(borderColor = AmberWarning) {
                        Text("لإظهار تنبيهات الإيصالات في شريط الإشعارات، يرجى منح صلاحية الإشعارات:", color = AmberWarning)
                        Button(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianVoid),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("تفعيل إشعارات التنبيه", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            item {
                FaizCard {
                    SectionHeader(
                        title = "تنبيه ورنين وصول الإيصالات",
                        icon = Icons.Default.NotificationsActive,
                        accent = accent,
                        subtitle = "تشغيل رنين قوي ومتكرر فور وصول إيصال دفع حتى يتم إيقافه أو تأكيد الطلب"
                    )
                    PermSwitch("تفعيل الرنين التلقائي للإيصالات", enabled) { enabled = it }
                    PermSwitch("تفعيل الاهتزاز مع الرنين", vibrationEnabled) { vibrationEnabled = it }

                    Text("نوع النغمة:", color = TextPrimary, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AlertToneType.entries.forEach { t ->
                            FilterChip(selected = tone == t, onClick = { tone = t }, label = { Text(t.arabicLabel) })
                        }
                    }

                    Text("مستوى الصوت: ${volumePercent.toInt()}%", color = accent)
                    Slider(
                        value = volumePercent,
                        onValueChange = { volumePercent = it },
                        valueRange = 10f..100f
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FaizTextField(
                            ringDurationSec, { ringDurationSec = it }, "مدة الرنين (ثانية)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        FaizTextField(
                            pauseDurationSec, { pauseDurationSec = it }, "مدة التوقف (ثانية)",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        FaizTextField(
                            repeatCount, { repeatCount = it }, "عدد التكرارات",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveAlertConfig(currentConfig) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_alert_config_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ الإعدادات", fontWeight = FontWeight.Bold)
                        }
                        if (isRinging) {
                            Button(
                                onClick = onStopRing,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Default.VolumeOff, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("إيقاف الرنين", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onTestRing(currentConfig) },
                                border = BorderStroke(1.dp, EmeraldWhatsApp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("test_ring_button")
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = EmeraldWhatsApp)
                                Spacer(Modifier.width(6.dp))
                                Text("تجربة الرنين", color = EmeraldWhatsApp)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ComplaintCategory
import com.example.data.model.ComplaintPriority
import com.example.data.model.ComplaintStatus
import com.example.data.model.ConnectionStatus
import com.example.data.model.CustomerComplaint
import com.example.data.model.UiState
import com.example.data.model.WhatsAppConfig
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatArabicTimestamp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ComplaintsScreen(
    complaintsState: UiState<List<CustomerComplaint>>,
    whatsAppConfigState: UiState<WhatsAppConfig?>,
    isBusy: Boolean,
    onCreateComplaint: (
        phoneNumber: String,
        customerName: String,
        subject: String,
        messageText: String,
        category: ComplaintCategory,
        priority: ComplaintPriority
    ) -> Unit,
    onUpdateComplaint: (
        complaintId: String,
        status: ComplaintStatus,
        priority: ComplaintPriority,
        resolutionNote: String
    ) -> Unit,
    onReplyViaWhatsApp: (
        complaint: CustomerComplaint,
        replyText: String,
        markResolved: Boolean,
        dispatchViaWhatsAppApi: Boolean
    ) -> Unit,
    onOpenCustomerChat: (customerId: String) -> Unit,
    onDeleteComplaint: (complaintId: String) -> Unit
) {
    val complaints = (complaintsState as? UiState.Success)?.data.orEmpty()
    val waConfig = (whatsAppConfigState as? UiState.Success)?.data
    val waConnected = waConfig?.statusEnum() == ConnectionStatus.CONNECTED

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<ComplaintStatus?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<CustomerComplaint?>(null) }
    var editTarget by remember { mutableStateOf<CustomerComplaint?>(null) }
    var deleteTarget by remember { mutableStateOf<CustomerComplaint?>(null) }

    val openCount = complaints.count { it.statusEnum() == ComplaintStatus.OPEN }
    val inProgressCount = complaints.count { it.statusEnum() == ComplaintStatus.IN_PROGRESS }
    val resolvedCount = complaints.count { it.statusEnum() == ComplaintStatus.RESOLVED }

    val filteredComplaints = complaints.filter { item ->
        val matchesStatus = statusFilter == null || item.statusEnum() == statusFilter
        val q = searchQuery.trim()
        val matchesQuery = q.isBlank() ||
            item.customerName.contains(q, ignoreCase = true) ||
            item.phoneNumber.contains(q, ignoreCase = true) ||
            item.subject.contains(q, ignoreCase = true) ||
            item.messageText.contains(q, ignoreCase = true)
        matchesStatus && matchesQuery
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyDeep),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FaizCard(borderColor = if (openCount > 0) AmberWarning.copy(alpha = 0.55f) else NavyBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionHeader(
                                title = "شكاوى العملاء من واتساب",
                                icon = Icons.Default.ReportProblem,
                                accent = if (openCount > 0) CrimsonError else AmberWarning,
                                subtitle = "تُسجَّل تلقائياً عند رصد شكوى أو استياء في رسائل الواتساب"
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanGlow,
                                contentColor = NavyVoid
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_complaint_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تسجيل شكوى", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComplaintKpiPill(
                            label = "جديدة",
                            count = openCount,
                            color = CrimsonError,
                            modifier = Modifier.weight(1f)
                        )
                        ComplaintKpiPill(
                            label = "قيد المعالجة",
                            count = inProgressCount,
                            color = CyanGlow,
                            modifier = Modifier.weight(1f)
                        )
                        ComplaintKpiPill(
                            label = "تم الحل",
                            count = resolvedCount,
                            color = EmeraldWhatsApp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FaizTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "بحث بالاسم أو الرقم أو نص الشكوى",
                        trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanGlow) }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("الكل (${complaints.size})") },
                            modifier = Modifier.testTag("filter_complaints_all")
                        )
                        ComplaintStatus.entries.forEach { st ->
                            val countForStatus = complaints.count { it.statusEnum() == st }
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = st },
                                label = { Text("${st.arabicLabel} ($countForStatus)") },
                                modifier = Modifier.testTag("filter_complaints_${st.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            when (complaintsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = CyanGlow)
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        FaizCard(borderColor = CrimsonError) {
                            Text(
                                text = complaintsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CrimsonError
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (filteredComplaints.isEmpty()) {
                        item {
                            FaizCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldWhatsApp.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldWhatsApp,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Text(
                                        text = if (complaints.isEmpty()) {
                                            "لا توجد شكاوى عملاء مسجلة حالياً"
                                        } else {
                                            "لا توجد شكاوى مطابقة لخيارات البحث الحالية"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "أي رسالة واردة من واتساب تحتوي على شكوى أو تأخير أو طلب استرجاع سيتم رصدها تلقائياً بالذكاء الاصطناعي وإظهارها هنا للرد الفوري على العميل.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredComplaints, key = { it.id }) { complaint ->
                            ComplaintItemCard(
                                complaint = complaint,
                                isBusy = isBusy,
                                onReplyClick = { replyTarget = complaint },
                                onEditStatusClick = { editTarget = complaint },
                                onOpenChatClick = { onOpenCustomerChat(complaint.customerId) },
                                onDeleteClick = { deleteTarget = complaint }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    replyTarget?.let { target ->
        ReplyComplaintDialog(
            complaint = target,
            waConnected = waConnected,
            onDismiss = { replyTarget = null },
            onSend = { text, markResolved, sendWa ->
                replyTarget = null
                onReplyViaWhatsApp(target, text, markResolved, sendWa)
            }
        )
    }

    editTarget?.let { target ->
        EditComplaintDialog(
            complaint = target,
            onDismiss = { editTarget = null },
            onSave = { status, priority, note ->
                editTarget = null
                onUpdateComplaint(target.id, status, priority, note)
            }
        )
    }

    if (showCreateDialog) {
        CreateComplaintDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { phone, name, subject, message, category, priority ->
                showCreateDialog = false
                onCreateComplaint(phone, name, subject, message, category, priority)
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = NavyCard,
            title = { Text("حذف الشكوى", color = CrimsonError) },
            text = {
                Text(
                    text = "هل تريد حذف شكوى العميل (${target.customerName}) نهائياً؟",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = target.id
                        deleteTarget = null
                        onDeleteComplaint(id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary)
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("إلغاء", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun ComplaintKpiPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = color,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ComplaintItemCard(
    complaint: CustomerComplaint,
    isBusy: Boolean,
    onReplyClick: () -> Unit,
    onEditStatusClick: () -> Unit,
    onOpenChatClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val status = complaint.statusEnum()
    val priority = complaint.priorityEnum()
    val category = complaint.categoryEnum()

    val statusColor = when (status) {
        ComplaintStatus.OPEN -> CrimsonError
        ComplaintStatus.IN_PROGRESS -> CyanGlow
        ComplaintStatus.RESOLVED -> EmeraldWhatsApp
    }
    val priorityColor = when (priority) {
        ComplaintPriority.HIGH -> CrimsonError
        ComplaintPriority.MEDIUM -> AmberWarning
        ComplaintPriority.LOW -> TextSecondary
    }
    val isFromWhatsApp = complaint.source != "MANUAL"

    FaizCard(
        borderColor = when (status) {
            ComplaintStatus.OPEN -> CrimsonError.copy(alpha = 0.55f)
            ComplaintStatus.IN_PROGRESS -> CyanGlow.copy(alpha = 0.45f)
            ComplaintStatus.RESOLVED -> NavyBorder
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = complaint.customerName.take(1).ifBlank { "ش" },
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = complaint.customerName.ifBlank { complaint.phoneNumber },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${complaint.phoneNumber} • ${formatArabicTimestamp(complaint.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            StatusPill(
                label = status.arabicLabel,
                active = status == ComplaintStatus.RESOLVED,
                activeColor = EmeraldWhatsApp,
                inactiveColor = statusColor
            )
        }

        // Source, Category, Priority tags
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isFromWhatsApp) EmeraldContainer else CyanContainer,
                border = BorderStroke(
                    1.dp,
                    if (isFromWhatsApp) EmeraldWhatsApp.copy(alpha = 0.45f) else CyanGlow.copy(alpha = 0.45f)
                )
            ) {
                Text(
                    text = if (isFromWhatsApp) "وارد من واتساب" else "مسجلة يدوياً",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFromWhatsApp) EmeraldWhatsApp else CyanGlow,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = priorityColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, priorityColor.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "الأولوية: ${priority.arabicLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = priorityColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = NavyCardElevated,
                border = BorderStroke(1.dp, NavyBorder)
            ) {
                Text(
                    text = category.arabicLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (complaint.subject.isNotBlank()) {
            Text(
                text = complaint.subject,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = NavyCardElevated.copy(alpha = 0.8f),
            border = BorderStroke(1.dp, NavyBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = complaint.messageText,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(12.dp)
            )
        }

        if (complaint.resolutionNote.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmeraldContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, EmeraldWhatsApp.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "رد الإدارة / ملاحظة الحل:",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldWhatsApp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = complaint.resolutionNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }

        // Action Buttons Row (all >= 48.dp touch target)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onReplyClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldWhatsApp,
                    contentColor = NavyVoid
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("reply_complaint_button_${complaint.id}")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("رد للعميل", fontWeight = FontWeight.Bold, maxLines = 1)
            }

            OutlinedButton(
                onClick = onOpenChatClick,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("المحادثة", maxLines = 1)
            }

            IconButton(
                onClick = onEditStatusClick,
                modifier = Modifier.testTag("edit_complaint_button_${complaint.id}")
            ) {
                Icon(
                    imageVector = if (status == ComplaintStatus.IN_PROGRESS) Icons.Default.HourglassTop else Icons.Default.EditNote,
                    contentDescription = "تحديث حالة الشكوى",
                    tint = AmberWarning
                )
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("delete_complaint_button_${complaint.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "حذف الشكوى",
                    tint = CrimsonError
                )
            }
        }
    }
}

@Composable
private fun ReplyComplaintDialog(
    complaint: CustomerComplaint,
    waConnected: Boolean,
    onDismiss: () -> Unit,
    onSend: (replyText: String, markResolved: Boolean, dispatchViaWhatsAppApi: Boolean) -> Unit
) {
    var replyText by remember { mutableStateOf("") }
    var markResolved by remember { mutableStateOf(true) }
    var dispatchViaWa by remember(waConnected) { mutableStateOf(waConnected) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("الرد على شكوى ${complaint.customerName}", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "العميل: ${complaint.phoneNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanGlow
                )
                FaizTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    label = "نص الرد للعميل *",
                    placeholder = "نعتذر لك أخي الكريم، تمت معالجة طلبك وسيتم...",
                    singleLine = false,
                    minLines = 3
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("إغلاق الشكوى كـ (تم الحل)", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = markResolved, onCheckedChange = { markResolved = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (waConnected) "إرسال مباشر عبر WhatsApp API" else "واتساب غير متصل (حفظ داخلي)",
                        color = if (waConnected) EmeraldWhatsApp else TextMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(checked = dispatchViaWa, onCheckedChange = { dispatchViaWa = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(replyText, markResolved, dispatchViaWa) },
                enabled = replyText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldWhatsApp, contentColor = NavyVoid)
            ) {
                Text("إرسال وحفظ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextMuted)
            }
        }
    )
}

@Composable
private fun EditComplaintDialog(
    complaint: CustomerComplaint,
    onDismiss: () -> Unit,
    onSave: (ComplaintStatus, ComplaintPriority, String) -> Unit
) {
    var selectedStatus by remember(complaint.id) { mutableStateOf(complaint.statusEnum()) }
    var selectedPriority by remember(complaint.id) { mutableStateOf(complaint.priorityEnum()) }
    var noteDraft by remember(complaint.id) { mutableStateOf(complaint.resolutionNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("تحديث حالة الشكوى", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الحالة", style = MaterialTheme.typography.labelLarge, color = CyanGlow)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComplaintStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.arabicLabel) }
                        )
                    }
                }
                Text("الأولوية", style = MaterialTheme.typography.labelLarge, color = AmberWarning)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComplaintPriority.entries.forEach { pr ->
                        FilterChip(
                            selected = selectedPriority == pr,
                            onClick = { selectedPriority = pr },
                            label = { Text(pr.arabicLabel) }
                        )
                    }
                }
                FaizTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = "ملاحظة المعالجة / الحل",
                    singleLine = false,
                    minLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedStatus, selectedPriority, noteDraft) },
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyVoid)
            ) {
                Text("حفظ التحديث", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", color = TextMuted)
            }
        }
    )
}

@Composable
private fun CreateComplaintDialog(
    onDismiss: () -> Unit,
    onCreate: (
        phone: String,
        name: String,
        subject: String,
        message: String,
        category: ComplaintCategory,
        priority: ComplaintPriority
    ) -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ComplaintCategory.SERVICE) }
    var priority by remember { mutableStateOf(ComplaintPriority.HIGH) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("تسجيل شكوى عميل جديدة", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FaizTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = "رقم واتساب العميل *",
                    placeholder = "967770000000"
                )
                FaizTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "اسم العميل"
                )
                FaizTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = "ملخص الشكوى"
                )
                FaizTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = "تفاصيل الشكوى *",
                    singleLine = false,
                    minLines = 2
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComplaintCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.arabicLabel) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComplaintPriority.entries.forEach { pr ->
                        FilterChip(
                            selected = priority == pr,
                            onClick = { priority = pr },
                            label = { Text(pr.arabicLabel) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(phone, name, subject, message, category, priority) },
                enabled = phone.trim().length >= 3 && message.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyVoid)
            ) {
                Text("حفظ الشكوى", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextMuted)
            }
        }
    )
}

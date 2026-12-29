package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActivityLog
import com.example.data.model.ConnectionStatus
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.LinkedDeviceStatus
import com.example.data.model.LogStatus
import com.example.data.model.UiState
import com.example.data.model.WhatsAppConfig
import com.example.data.model.WorkspaceProfile
import com.example.ui.components.FaizCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatArabicTimestamp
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

enum class StatsPeriod(val label: String, val days: Long) {
    DAILY("يومي", 1L),
    WEEKLY("أسبوعي", 7L),
    MONTHLY("شهري", 30L)
}

@Composable
fun DashboardScreen(
    workspaceState: UiState<WorkspaceProfile?>,
    whatsAppConfigState: UiState<WhatsAppConfig?>,
    customersState: UiState<List<Customer>>,
    logsState: UiState<List<ActivityLog>>,
    isBusy: Boolean,
    openComplaintsCount: Int = 0,
    directWhatsAppConnected: Boolean = false,
    onToggleAssistant: (Boolean) -> Unit,
    onOpenCustomerChat: (Customer) -> Unit,
    onNavigateToWhatsApp: () -> Unit,
    onNavigateToBusinessInfo: () -> Unit,
    onNavigateToComplaints: () -> Unit = {}
) {
    val workspace = (workspaceState as? UiState.Success)?.data
    val waConfig = (whatsAppConfigState as? UiState.Success)?.data
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()

    val linkedDeviceConnected = waConfig?.linkedStatusEnum() == LinkedDeviceStatus.CONNECTED
    val assistantActive = workspace?.assistantActive == true || directWhatsAppConnected
    val waConnected = directWhatsAppConnected ||
        waConfig?.isAnyCloudConnected() == true ||
        workspace?.whatsappConnected == true

    var selectedPeriod by remember { mutableStateOf(StatsPeriod.DAILY) }

    val nowMillis = System.currentTimeMillis()
    val cutoffMillis = nowMillis - selectedPeriod.days * 24L * 60L * 60L * 1000L
    val periodCustomers = customers.filter { (it.lastContactAt?.toDate()?.time ?: 0L) >= cutoffMillis }
    val periodLogs = logs.filter { (it.createdAt?.toDate()?.time ?: 0L) >= cutoffMillis }
    val periodAiReplies = periodLogs.count { it.eventType == "AI_REPLY" }
    val activeConversationsCount = customers.count {
        it.statusEnum() == CustomerStatus.ACTIVE || it.statusEnum() == CustomerStatus.HANDOFF
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Assistant Control Banner
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(
                        1.dp,
                        if (assistantActive) EmeraldWhatsApp.copy(alpha = 0.55f) else NavyBorder
                    ),
                    color = NavyCard
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_banner_1797594990479),
                            contentDescription = null,
                            modifier = Modifier
                                .matchParentSize(),
                            contentScale = ContentScale.Crop,
                            alpha = 0.28f
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            NavyVoid.copy(alpha = 0.88f),
                                            NavyCard.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "FAIZ AI • لوحة التحكم",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (assistantActive) {
                                            "المساعد الذكي يعمل ويستجيب لرسائل العملاء"
                                        } else {
                                            "المساعد الذكي متوقف حالياً"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                                StatusPill(
                                    label = if (assistantActive) "يعمل الآن" else "متوقف",
                                    active = assistantActive,
                                    activeColor = EmeraldWhatsApp,
                                    inactiveColor = AmberWarning
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    label = when {
                                        linkedDeviceConnected -> "واتساب مرتبط (+${waConfig.linkedPhoneNumber}) • يكتب الآن"
                                        directWhatsAppConnected -> "واتسابك متصل (رد تلقائي مباشر)"
                                        waConnected -> "واتساب متصل (${waConfig?.verifiedDisplayNumber?.ifBlank { "Cloud API" } ?: "متصل"})"
                                        else -> "اضغط هنا لربط الواتساب"
                                    },
                                    active = waConnected,
                                    activeColor = CyanGlow,
                                    inactiveColor = CrimsonError,
                                    modifier = Modifier.clickable { onNavigateToWhatsApp() }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Button(
                                    onClick = { onToggleAssistant(!assistantActive) },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (assistantActive) CrimsonError else EmeraldWhatsApp,
                                        contentColor = TextPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("toggle_assistant_button")
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = TextPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (assistantActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (assistantActive) "إيقاف المساعد" else "تشغيل المساعد",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }

                                Button(
                                    onClick = onNavigateToBusinessInfo,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NavyCardElevated,
                                        contentColor = CyanGlow
                                    ),
                                    border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("quick_business_info_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("معلوماتي")
                                }
                            }
                        }
                    }
                }
            }

            if (openComplaintsCount > 0) {
                item {
                    Surface(
                        onClick = onNavigateToComplaints,
                        shape = RoundedCornerShape(18.dp),
                        color = NavyCard,
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_complaints_alert")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CrimsonError.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "شكاوى العملاء",
                                    tint = CrimsonError,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "لديك $openComplaintsCount شكاوى عملاء تحتاج للمتابعة",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "اضغط لفتح قسم شكاوى العملاء والرد عبر واتساب",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            StatusPill(
                                label = "الشكاوى",
                                active = false,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = CrimsonError
                            )
                        }
                    }
                }
            }

            // Real-time KPI Metrics Grid
            item {
                val totalCustomers = maxOf(workspace?.totalCustomers ?: 0L, customers.size.toLong())
                val totalReceived = maxOf(
                    workspace?.totalMessagesReceived ?: 0L,
                    customers.sumOf { it.messageCount - it.autoReplyCount }.coerceAtLeast(0L)
                )
                val totalAutoReplies = maxOf(
                    workspace?.totalAutoReplies ?: 0L,
                    customers.sumOf { it.autoReplyCount }
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            title = "عدد العملاء",
                            value = totalCustomers.toString(),
                            icon = Icons.Default.Group,
                            accent = CyanGlow,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            title = "الرسائل المستلمة",
                            value = totalReceived.toString(),
                            icon = Icons.Default.Chat,
                            accent = EmeraldWhatsApp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            title = "الردود التلقائية",
                            value = totalAutoReplies.toString(),
                            icon = Icons.Default.MarkChatRead,
                            accent = EmeraldWhatsApp,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            title = "المحادثات النشطة",
                            value = activeConversationsCount.toString(),
                            icon = Icons.Default.Forum,
                            accent = CyanGlow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Daily / Weekly / Monthly Real Stats
            item {
                FaizCard {
                    SectionHeader(
                        title = "الإحصائيات الفعلية",
                        icon = Icons.Default.BarChart,
                        subtitle = "محسوبة مباشرة من قاعدة بيانات Firestore"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatsPeriod.entries.forEach { period ->
                            val selected = selectedPeriod == period
                            Surface(
                                onClick = { selectedPeriod = period },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) CyanGlow.copy(alpha = 0.18f) else NavyCardElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) CyanGlow else NavyBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = period.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) CyanGlow else TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PeriodStatBox(
                            label = "عملاء متفاعلون (${selectedPeriod.label})",
                            value = periodCustomers.size.toString(),
                            color = CyanGlow,
                            modifier = Modifier.weight(1f)
                        )
                        PeriodStatBox(
                            label = "ردود AI مسجلة (${selectedPeriod.label})",
                            value = periodAiReplies.toString(),
                            color = EmeraldWhatsApp,
                            modifier = Modifier.weight(1f)
                        )
                        PeriodStatBox(
                            label = "أحداث النظام",
                            value = periodLogs.size.toString(),
                            color = AmberWarning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Latest Messages Section
            item {
                FaizCard {
                    SectionHeader(
                        title = "آخر رسائل العملاء",
                        icon = Icons.Default.Forum,
                        accent = EmeraldWhatsApp,
                        subtitle = if (customers.isEmpty()) "لا توجد محادثات مسجلة بعد" else "اضغط على أي عميل لفتح المحادثة"
                    )
                    if (customers.isEmpty()) {
                        Text(
                            text = "عند وصول رسائل لواتسابك أو عند تجربة المساعد من تبويب المحادثات، ستظهر أحدث المحادثات هنا لحظياً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    } else {
                        customers.take(5).forEach { customer ->
                            Surface(
                                onClick = { onOpenCustomerChat(customer) },
                                shape = RoundedCornerShape(14.dp),
                                color = NavyCardElevated.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, NavyBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldWhatsApp.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = customer.displayName.take(1).ifBlank { "ع" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = EmeraldWhatsApp
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = customer.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formatArabicTimestamp(customer.lastContactAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                        Text(
                                            text = customer.lastMessage.ifBlank { customer.phoneNumber },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent Operational Logs
            if (logs.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "سجل العمليات الحقيقي",
                        icon = Icons.Default.PowerSettingsNew,
                        accent = CyanGlow
                    )
                }
                items(logs.take(5), key = { it.id }) { log ->
                    val statusColor = when (log.statusEnum()) {
                        LogStatus.SUCCESS -> EmeraldWhatsApp
                        LogStatus.WARNING -> AmberWarning
                        LogStatus.ERROR -> CrimsonError
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = NavyCard,
                        border = BorderStroke(1.dp, NavyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (log.statusEnum() == LogStatus.ERROR) Icons.Default.Warning else Icons.Default.Verified,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                if (log.details.isNotBlank()) {
                                    Text(
                                        text = log.details,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = formatArabicTimestamp(log.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, NavyBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PeriodStatBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = NavyCardElevated,
        border = BorderStroke(1.dp, NavyBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = color,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

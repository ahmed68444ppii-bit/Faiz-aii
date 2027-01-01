package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentReceipt
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class FaizRoute(
    val routeKey: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "لوحة التحكم", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    ANALYTICS("analytics", "الإحصائيات والتحليلات", Icons.Filled.Analytics, Icons.Outlined.Analytics),
    INBOX("inbox", "المحادثات المباشرة", Icons.Filled.Forum, Icons.Outlined.Forum),
    SERVICES("services", "المنتجات والخدمات", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    SUBSCRIPTIONS("subscriptions", "الاشتراكات الرقمية", Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions),
    ORDERS("orders", "إدارة الطلبات", Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart),
    RECEIPTS("receipts", "إيصالات الدفع", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    PAYMENTS("payments", "طرق الدفع", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    CUSTOMERS("customers", "العملاء", Icons.Filled.Group, Icons.Outlined.Group),
    BUSINESS_INFO("business_info", "النشاط والتدريب", Icons.Filled.Business, Icons.Outlined.Business),
    WHATSAPP("whatsapp", "ربط واتساب", Icons.Filled.Link, Icons.Outlined.Link),
    SETTINGS("settings", "إعدادات المساعد", Icons.Filled.Settings, Icons.Outlined.Settings),
    STAFF("staff", "الموظفون والصلاحيات", Icons.Filled.Badge, Icons.Outlined.Badge),
    ALERTS("alerts", "تنبيهات الإيصالات", Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive),
    PROFITS("profits", "الأرباح والتكاليف", Icons.Filled.AttachMoney, Icons.Outlined.AttachMoney),
    SUPPLIERS("suppliers", "الموردون", Icons.Filled.Store, Icons.Outlined.Store),
    BACKUP("backup", "النسخ الاحتياطي", Icons.Filled.Backup, Icons.Outlined.Backup),
    GENERAL_SETTINGS("general_settings", "الهوية والألوان", Icons.Filled.Palette, Icons.Outlined.Palette),
    COMPLAINTS("complaints", "الشكاوى", Icons.Filled.ReportProblem, Icons.Outlined.ReportProblem)
}

@Composable
fun FaizDrawerContent(
    businessName: String,
    logoData: String,
    activeStaffLabel: String?,
    currentRoute: FaizRoute,
    pendingReceiptsCount: Int,
    openComplaintsCount: Int,
    canViewProfits: Boolean,
    onSelectRoute: (FaizRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    ModalDrawerSheet(
        drawerContainerColor = ObsidianVoid,
        drawerContentColor = TextPrimary,
        modifier = modifier.width(300.dp)
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianCard)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Base64ImagePreview(
                    base64Data = logoData,
                    contentDescription = "شعار النشاط",
                    size = 48.dp,
                    fallbackIcon = Icons.Default.Storefront
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = businessName.ifBlank { "FAIZ AI" },
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeStaffLabel ?: "صلاحيات المالك الكاملة",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activeStaffLabel != null) AmberWarning else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(color = ObsidianBorder)

            val visibleRoutes = FaizRoute.entries.filter {
                if (!canViewProfits && it == FaizRoute.PROFITS) false else true
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(visibleRoutes, key = { it.routeKey }) { route ->
                    val selected = currentRoute == route
                    val badgeCount = when (route) {
                        FaizRoute.RECEIPTS -> pendingReceiptsCount
                        FaizRoute.COMPLAINTS -> openComplaintsCount
                        else -> 0
                    }
                    NavigationDrawerItem(
                        selected = selected,
                        onClick = { onSelectRoute(route) },
                        icon = {
                            Icon(
                                imageVector = if (selected) route.selectedIcon else route.unselectedIcon,
                                contentDescription = route.label
                            )
                        },
                        label = {
                            Text(
                                text = route.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        badge = if (badgeCount > 0) ({
                            Badge(containerColor = CrimsonError, contentColor = TextPrimary) {
                                Text(badgeCount.coerceAtMost(99).toString())
                            }
                        }) else null,
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = accent.copy(alpha = 0.16f),
                            selectedIconColor = accent,
                            selectedTextColor = accent,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("drawer_nav_${route.routeKey}")
                    )
                }
            }
        }
    }
}

@Composable
fun ReceiptRingingAlertCard(
    receipt: PaymentReceipt,
    canConfirmPayment: Boolean,
    onStopRing: () -> Unit,
    onOpenReceipt: () -> Unit,
    onConfirmPayment: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF2B120C),
        border = BorderStroke(1.5.dp, AmberWarning),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("receipt_ringing_alert_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = AmberWarning)
                Text(
                    text = "تنبيه عاجل: وصل إيصال دفع جديد!",
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberWarning,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "العميل: ${receipt.customerName} • المبلغ: ${formatCurrency(receipt.amount)} • ${receipt.paymentMethodName.ifBlank { "تحويل" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenReceipt,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("فتح الإيصال", color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
                if (canConfirmPayment) {
                    Button(
                        onClick = onConfirmPayment,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldWhatsApp, contentColor = ObsidianVoid),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("تأكيد الدفع", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Button(
                    onClick = onStopRing,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary),
                    modifier = Modifier.height(48.dp).testTag("stop_receipt_ring_button")
                ) {
                    Icon(Icons.Default.VolumeOff, contentDescription = "إيقاف الرنين")
                }
            }
        }
    }
}

@Composable
fun BannerNotificationCard(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer else ObsidianCard,
        border = BorderStroke(
            1.dp,
            if (isError) CrimsonError else EmeraldWhatsApp
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else EmeraldWhatsApp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "إغلاق التنبيه",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

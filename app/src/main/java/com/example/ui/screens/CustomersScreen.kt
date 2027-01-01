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
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.UiState
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CustomersScreen(
    customersState: UiState<List<Customer>>,
    onOpenConversation: (Customer) -> Unit,
    onDeleteCustomer: (String) -> Unit
) {
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    var query by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf<CustomerStatus?>(null) }
    var customerToDelete by remember { mutableStateOf<Customer?>(null) }

    val filtered = customers.filter { c ->
        val matchesStatus = filterStatus == null || c.statusEnum() == filterStatus
        val q = query.trim()
        val matchesQuery = q.isBlank() ||
            c.displayName.contains(q, ignoreCase = true) ||
            c.phoneNumber.contains(q, ignoreCase = true) ||
            c.adminNotes.contains(q, ignoreCase = true)
        matchesStatus && matchesQuery
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "إدارة العملاء (${customers.size})",
                        icon = Icons.Default.Group,
                        subtitle = "سجل كامل للعملاء، تواريخ التواصل، الملاحظات، وحذف البيانات عند الطلب"
                    )
                    FaizTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = "بحث عن عميل بالاسم أو الرقم أو الملاحظات",
                        trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanGlow) }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = filterStatus == null,
                            onClick = { filterStatus = null },
                            label = { Text("الكل") }
                        )
                        CustomerStatus.entries.forEach { status ->
                            FilterChip(
                                selected = filterStatus == status,
                                onClick = { filterStatus = status },
                                label = { Text(status.arabicLabel) }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لا يوجد عملاء مطابقون لبحثك حالياً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { customer ->
                    val badgeColor = when (customer.statusEnum()) {
                        CustomerStatus.ACTIVE -> EmeraldWhatsApp
                        CustomerStatus.HANDOFF -> AmberWarning
                        CustomerStatus.PAUSED -> CrimsonError
                        CustomerStatus.RESOLVED -> TextMuted
                    }
                    FaizCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(CyanGlow.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = customer.displayName.take(1).ifBlank { "ع" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = CyanGlow
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(customer.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(customer.phoneNumber, style = MaterialTheme.typography.bodyMedium, color = CyanGlow)
                                }
                            }
                            StatusPill(
                                label = customer.statusEnum().arabicLabel,
                                active = customer.statusEnum() == CustomerStatus.ACTIVE,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = badgeColor
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "أول تواصل: ${formatArabicTimestamp(customer.firstContactAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = "آخر تواصل: ${formatArabicTimestamp(customer.lastContactAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "الرسائل: ${customer.messageCount} • الطلبات: ${customer.totalOrdersCount} • الإنفاق: ${com.example.ui.components.formatCurrency(customer.totalSpent)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = customer.tierEnum().arabicLabel,
                                active = customer.totalOrdersCount > 0,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = TextMuted
                            )
                        }

                        if (customer.adminNotes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = NavyCardElevated,
                                border = BorderStroke(1.dp, NavyBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ملاحظات: ${customer.adminNotes}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AmberWarning,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { customerToDelete = customer }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "حذف العميل", tint = CrimsonError)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onOpenConversation(customer) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NavyCardElevated,
                                    contentColor = CyanGlow
                                ),
                                border = BorderStroke(1.dp, CyanGlow.copy(alpha = 0.45f)),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("سجل المحادثة")
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (customerToDelete != null) {
        AlertDialog(
            onDismissRequest = { customerToDelete = null },
            containerColor = NavyCard,
            title = { Text("حذف بيانات العميل", color = CrimsonError) },
            text = {
                Text(
                    "هل تريد حذف بيانات (${customerToDelete?.displayName}) وجميع محادثاته نهائياً؟",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = customerToDelete?.id.orEmpty()
                        customerToDelete = null
                        if (id.isNotBlank()) onDeleteCustomer(id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary)
                ) {
                    Text("تأكيد الحذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { customerToDelete = null }) {
                    Text("إلغاء", color = TextMuted)
                }
            }
        )
    }
}

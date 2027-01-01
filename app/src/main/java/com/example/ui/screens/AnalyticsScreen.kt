package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentReceipt
import com.example.data.model.UiState
import com.example.ui.components.FaizCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatCurrency
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AnalyticsScreen(
    customersState: UiState<List<Customer>>,
    ordersState: UiState<List<OrderRecord>>,
    receiptsState: UiState<List<PaymentReceipt>>,
    canViewProfits: Boolean
) {
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val receipts = (receiptsState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary

    var period by remember { mutableStateOf(StatsPeriod.WEEKLY) }
    val cutoff = System.currentTimeMillis() - period.days * 24L * 3600L * 1000L

    val periodOrders = orders.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoff }
    val periodSales = periodOrders.filter { it.statusEnum() != OrderStatus.CANCELLED }.sumOf { it.finalSellPrice }
    val periodProfit = periodOrders.filter { it.statusEnum() != OrderStatus.CANCELLED }.sumOf { it.profit }
    val conversionPct = if (customers.isNotEmpty()) ((orders.size.toFloat() / customers.size.toFloat()) * 100f).toInt().coerceAtMost(100) else 0

    val pipelineCounts = OrderStatus.entries.map { status ->
        status to orders.count { it.statusEnum() == status }
    }.filter { it.second > 0 }
    val maxCount = (pipelineCounts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "الإحصائيات والتحليلات المباشرة",
                        icon = Icons.Default.BarChart,
                        subtitle = "قياس الأداء اليومي والأسبوعي والشهري ومعدل التحويل الفعلي"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatsPeriod.entries.forEach { p ->
                            FilterChip(
                                selected = period == p,
                                onClick = { period = p },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("طلبات (${period.label})", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                            Text(periodOrders.size.toString(), style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("المبيعات", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                            Text(formatCurrency(periodSales), style = MaterialTheme.typography.headlineSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        if (canViewProfits) {
                            Column {
                                Text("الأرباح", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                                Text(formatCurrency(periodProfit), style = MaterialTheme.typography.headlineSmall, color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(
                        text = "معدل التحويل من المحادثات إلى طلبات: $conversionPct% • إجمالي الإيصالات المستلمة: ${receipts.size}",
                        color = TextSecondary
                    )
                }
            }

            item {
                FaizCard {
                    Text("توزيع مراحل الطلبات:", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    if (pipelineCounts.isEmpty()) {
                        Text("لا توجد طلبات مسجلة لعرض توزيع الحالات بعد.", color = TextMuted)
                    } else {
                        pipelineCounts.forEach { (status, count) ->
                            val fraction = count.toFloat() / maxCount.toFloat()
                            val barColor = when (status) {
                                OrderStatus.DELIVERED, OrderStatus.PAYMENT_CONFIRMED -> EmeraldWhatsApp
                                OrderStatus.RECEIPT_RECEIVED, OrderStatus.AWAITING_PAYMENT -> AmberWarning
                                else -> accent
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(status.arabicLabel, color = TextPrimary)
                                    Text(count.toString(), color = barColor, fontWeight = FontWeight.Bold)
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    color = barColor,
                                    trackColor = ObsidianCardElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

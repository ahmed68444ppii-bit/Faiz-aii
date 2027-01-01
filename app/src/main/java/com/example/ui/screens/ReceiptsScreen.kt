package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.ReceiptAnalysisResult
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentReceipt
import com.example.data.model.ReceiptVerificationStatus
import com.example.data.model.UiState
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatArabicTimestamp
import com.example.ui.components.formatCurrency
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.decodeBase64ToBytes
import com.example.ui.util.encodeUriImageToBase64

@Composable
fun ReceiptsScreen(
    receiptsState: UiState<List<PaymentReceipt>>,
    ordersState: UiState<List<OrderRecord>>,
    lastScanResult: ReceiptAnalysisResult?,
    canConfirmPayment: Boolean,
    isBusy: Boolean,
    onAnalyzeAndSubmitReceipt: (
        imageBytes: ByteArray,
        base64Image: String,
        imageHash: String,
        customerName: String,
        customerPhone: String,
        linkedOrder: OrderRecord?
    ) -> Unit,
    onConfirmPayment: (PaymentReceipt) -> Unit,
    onRejectReceipt: (PaymentReceipt, String) -> Unit,
    onOpenOrders: () -> Unit
) {
    val context = LocalContext.current
    val receipts = (receiptsState as? UiState.Success)?.data.orEmpty()
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary

    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var selectedOrderId by remember { mutableStateOf<String?>(null) }

    val openOrders = orders.filter {
        it.statusEnum() in listOf(OrderStatus.NEW, OrderStatus.AWAITING_PAYMENT, OrderStatus.RECEIPT_RECEIVED)
    }
    val selectedOrder = orders.firstOrNull { it.id == selectedOrderId }

    val pickReceiptLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val encoded = encodeUriImageToBase64(context, uri, maxDimensionPx = 900, jpegQuality = 78) ?: return@rememberLauncherForActivityResult
            val rawBytes = decodeBase64ToBytes(encoded.base64) ?: return@rememberLauncherForActivityResult
            onAnalyzeAndSubmitReceipt(
                rawBytes,
                encoded.base64,
                encoded.sha256Hash,
                customerName,
                customerPhone.ifBlank { selectedOrder?.customerPhone.orEmpty() },
                selectedOrder
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                FaizCard {
                    SectionHeader(
                        title = "التحقق من الإيصالات بالذكاء الاصطناعي (${receipts.size})",
                        icon = Icons.Default.ReceiptLong,
                        subtitle = "استخراج المبلغ ورقم العملية والتاريخ واكتشاف التكرار تلقائياً"
                    )
                    if (openOrders.isNotEmpty()) {
                        Text("ربط بطلب بانتظار الدفع (اختياري):", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            openOrders.take(10).forEach { ord ->
                                FilterChip(
                                    selected = selectedOrderId == ord.id,
                                    onClick = {
                                        selectedOrderId = if (selectedOrderId == ord.id) null else ord.id
                                        if (selectedOrderId != null) {
                                            customerName = ord.customerName
                                            customerPhone = ord.customerPhone
                                        }
                                    },
                                    label = { Text("${ord.orderNumber} (${formatCurrency(ord.finalSellPrice)})") }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FaizTextField(customerName, { customerName = it }, "اسم العميل", modifier = Modifier.weight(1f))
                        FaizTextField(customerPhone, { customerPhone = it }, "رقم جوال العميل *", modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            pickReceiptLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !isBusy && (customerPhone.trim().length >= 3 || selectedOrder != null),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("scan_receipt_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = ObsidianVoid, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AddAPhoto, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("اختيار صورة إيصال وتحليلها بـ Gemini", fontWeight = FontWeight.Bold)
                        }
                    }

                    lastScanResult?.let { scan ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianCardElevated,
                            border = BorderStroke(1.dp, EmeraldWhatsApp.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("نتيجة آخر قراءة ذكية:", color = EmeraldWhatsApp, fontWeight = FontWeight.Bold)
                                Text("المبلغ: ${formatCurrency(scan.amount)} • المرجع: ${scan.transactionRef.ifBlank { "-" }}", color = TextPrimary)
                                Text("المستفيد: ${scan.beneficiaryName.ifBlank { "-" }} • التاريخ: ${scan.txDate.ifBlank { "-" }}", color = TextSecondary)
                                Text(scan.summaryArabic, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                        }
                    }
                }
            }

            if (receipts.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لا توجد إيصالات مستلمة حتى الآن. عند رفع صورة إيصال سيفحصها Gemini ويتحقق من عدم تكرارها.",
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(receipts, key = { it.id }) { receipt ->
                    val statusColor = when (receipt.statusEnum()) {
                        ReceiptVerificationStatus.VERIFIED -> EmeraldWhatsApp
                        ReceiptVerificationStatus.DUPLICATE, ReceiptVerificationStatus.REJECTED -> CrimsonError
                        ReceiptVerificationStatus.PENDING -> AmberWarning
                    }

                    FaizCard(borderColor = statusColor.copy(alpha = 0.55f)) {
                        if (receipt.duplicateFlag || receipt.statusEnum() == ReceiptVerificationStatus.DUPLICATE) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CrimsonError.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, CrimsonError),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = "إيصال مكرر", tint = CrimsonError)
                                    Text(
                                        "تحذير أمني: رقم المرجع أو بصمة صورة هذا الإيصال مكررة مسبقاً!",
                                        color = CrimsonError,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Base64ImagePreview(
                                base64Data = receipt.imageData,
                                contentDescription = "صورة الإيصال",
                                size = 68.dp,
                                fallbackIcon = Icons.Default.ReceiptLong
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(receipt.customerName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = "المبلغ: ${formatCurrency(receipt.amount)}" +
                                        if (receipt.expectedAmount > 0) " (المطلوب: ${formatCurrency(receipt.expectedAmount)})" else "",
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "المرجع: ${receipt.transactionRef.ifBlank { "غير متوفر" }} • ${receipt.paymentMethodName.ifBlank { "تحويل" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                label = receipt.statusEnum().arabicLabel,
                                active = receipt.statusEnum() == ReceiptVerificationStatus.VERIFIED,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = statusColor
                            )
                        }

                        if (receipt.aiAnalysisNotes.isNotBlank()) {
                            Text(receipt.aiAnalysisNotes, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        Text(formatArabicTimestamp(receipt.createdAt), style = MaterialTheme.typography.labelSmall, color = TextMuted)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (canConfirmPayment && receipt.statusEnum() != ReceiptVerificationStatus.VERIFIED) {
                                Button(
                                    onClick = { onConfirmPayment(receipt) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldWhatsApp, contentColor = ObsidianVoid),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تأكيد الدفع", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (receipt.statusEnum() == ReceiptVerificationStatus.PENDING || receipt.statusEnum() == ReceiptVerificationStatus.DUPLICATE) {
                                OutlinedButton(
                                    onClick = { onRejectReceipt(receipt, "مرفوض بعد المراجعة") },
                                    border = BorderStroke(1.dp, CrimsonError),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("رفض", color = CrimsonError)
                                }
                            }
                            if (receipt.orderId.isNotBlank()) {
                                OutlinedButton(onClick = onOpenOrders, modifier = Modifier.height(48.dp)) {
                                    Text("فتح الطلب")
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

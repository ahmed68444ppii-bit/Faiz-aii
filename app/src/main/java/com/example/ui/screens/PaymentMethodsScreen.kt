package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.PaymentMethodType
import com.example.data.model.UiState
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.util.encodeUriImageToBase64

@Composable
fun PaymentMethodsScreen(
    paymentMethodsState: UiState<List<PaymentMethodConfig>>,
    canManageSettings: Boolean,
    isBusy: Boolean,
    onSavePaymentMethod: (PaymentMethodConfig) -> Unit,
    onToggleEnabled: (PaymentMethodConfig) -> Unit,
    onDeletePaymentMethod: (String) -> Unit
) {
    val methods = (paymentMethodsState as? UiState.Success)?.data.orEmpty()
    val accent = MaterialTheme.colorScheme.primary
    var editingMethod by remember { mutableStateOf<PaymentMethodConfig?>(null) }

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
                        title = "إدارة طرق الدفع (${methods.size})",
                        icon = Icons.Default.AccountBalanceWallet,
                        subtitle = "ون كاش، جيب، التحويل البنكي، المحافظ الإلكترونية — يعرض المساعد المفعلة فقط"
                    )
                    Button(
                        onClick = { editingMethod = PaymentMethodConfig() },
                        enabled = canManageSettings && !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_payment_method_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("إضافة طريقة دفع جديدة", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (methods.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لم تضف طرق دفع بعد. أضف حسابات ون كاش أو جيب أو البنك ليرسلها المساعد للعميل عند تأكيد الطلب.",
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(methods, key = { it.id }) { pm ->
                    FaizCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Base64ImagePreview(
                                base64Data = pm.qrImageData,
                                contentDescription = "QR ${pm.name}",
                                size = 56.dp,
                                fallbackIcon = Icons.Default.QrCode2
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pm.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = "${pm.typeEnum().arabicLabel} • ${pm.accountNumber}",
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("المستفيد: ${pm.beneficiaryName}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            StatusPill(
                                label = if (pm.enabled) "مفعلة" else "معطلة",
                                active = pm.enabled,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = TextMuted
                            )
                        }

                        if (pm.instructions.isNotBlank()) {
                            Text(pm.instructions, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }

                        if (canManageSettings) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = pm.enabled, onCheckedChange = { onToggleEnabled(pm) })
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (pm.enabled) "ظاهرة للعملاء" else "مخفية عن المساعد", color = TextSecondary)
                                }
                                Row {
                                    IconButton(onClick = { editingMethod = pm }) {
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = accent)
                                    }
                                    IconButton(onClick = { onDeletePaymentMethod(pm.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "حذف", tint = CrimsonError)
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

    editingMethod?.let { draft ->
        PaymentMethodEditDialog(
            initial = draft,
            onDismiss = { editingMethod = null },
            onSave = { updated ->
                onSavePaymentMethod(updated)
                editingMethod = null
            }
        )
    }
}

@Composable
private fun PaymentMethodEditDialog(
    initial: PaymentMethodConfig,
    onDismiss: () -> Unit,
    onSave: (PaymentMethodConfig) -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    var type by remember { mutableStateOf(initial.typeEnum()) }
    var name by remember { mutableStateOf(initial.name.ifBlank { type.arabicLabel }) }
    var accountNumber by remember { mutableStateOf(initial.accountNumber) }
    var beneficiaryName by remember { mutableStateOf(initial.beneficiaryName) }
    var instructions by remember { mutableStateOf(initial.instructions) }
    var qrData by remember { mutableStateOf(initial.qrImageData) }
    var enabled by remember { mutableStateOf(initial.enabled) }

    val qrPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            encodeUriImageToBase64(context, uri, 540, 75)?.let { qrData = it.base64 }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(if (initial.id.isBlank()) "إضافة طريقة دفع" else "تعديل طريقة الدفع", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethodType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                if (name.isBlank() || PaymentMethodType.entries.any { it.arabicLabel == name }) {
                                    name = t.arabicLabel
                                }
                            },
                            label = { Text(t.arabicLabel) }
                        )
                    }
                }
                FaizTextField(name, { name = it }, "اسم طريقة الدفع *")
                FaizTextField(accountNumber, { accountNumber = it }, "رقم الحساب / المحفظة *")
                FaizTextField(beneficiaryName, { beneficiaryName = it }, "اسم المستفيد *")
                FaizTextField(instructions, { instructions = it }, "تعليمات الدفع للعميل", singleLine = false, minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Base64ImagePreview(qrData, "صورة QR", size = 54.dp, fallbackIcon = Icons.Default.QrCode2)
                    OutlinedButton(
                        onClick = { qrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("إضافة صورة QR اختيارية")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مفعلة للعملاء", color = TextPrimary)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            methodType = type.name,
                            accountNumber = accountNumber,
                            beneficiaryName = beneficiaryName,
                            instructions = instructions,
                            qrImageData = qrData,
                            enabled = enabled
                        )
                    )
                },
                enabled = name.isNotBlank() && accountNumber.isNotBlank() && beneficiaryName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid)
            ) { Text("حفظ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = TextMuted) } }
    )
}

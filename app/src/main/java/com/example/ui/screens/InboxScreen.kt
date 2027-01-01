package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ChatMessage
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.DeliveryStatus
import com.example.data.model.SenderType
import com.example.data.model.UiState
import com.example.data.model.WhatsAppConfig
import com.example.ui.components.FaizCard
import com.example.ui.components.FaizTextField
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
import com.example.ui.util.readUriBytes
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.Locale

@Composable
fun InboxScreen(
    customersState: UiState<List<Customer>>,
    whatsAppConfigState: UiState<WhatsAppConfig?>,
    selectedCustomerId: String?,
    streamingDraft: String,
    isBusy: Boolean,
    voiceReplyEnabled: Boolean = true,
    canReplyCustomers: Boolean = true,
    onSelectCustomer: (String?) -> Unit,
    observeMessages: (String) -> Flow<UiState<List<ChatMessage>>>,
    onSendManualReply: (Customer, String, Boolean) -> Unit,
    onSimulateIncomingAndReply: (phone: String, name: String, text: String, history: List<ChatMessage>, sendWa: Boolean) -> Unit,
    onSendVoiceMessage: (audioBytes: ByteArray, mimeType: String, customer: Customer, history: List<ChatMessage>, sendWa: Boolean) -> Unit = { _, _, _, _, _ -> },
    onToggleCustomerAi: (Customer) -> Unit,
    onEscalateCustomer: (Customer) -> Unit,
    onUpdateNotes: (String, String) -> Unit,
    onDeleteCustomer: (String) -> Unit
) {
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val waConfig = (whatsAppConfigState as? UiState.Success)?.data
    val waConnected = waConfig?.isAnyCloudConnected() == true

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<CustomerStatus?>(null) }
    var showNewCustomerDialog by remember { mutableStateOf(false) }

    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId }

    val filteredCustomers = customers.filter { c ->
        val matchesStatus = statusFilter == null || c.statusEnum() == statusFilter
        val q = searchQuery.trim()
        val matchesQuery = q.isBlank() ||
            c.displayName.contains(q, ignoreCase = true) ||
            c.phoneNumber.contains(q, ignoreCase = true) ||
            c.lastMessage.contains(q, ignoreCase = true)
        matchesStatus && matchesQuery
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 760.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                ConversationListPane(
                    customers = filteredCustomers,
                    selectedCustomerId = selectedCustomer?.id,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    statusFilter = statusFilter,
                    onStatusFilterChange = { statusFilter = it },
                    onSelectCustomer = { onSelectCustomer(it.id) },
                    onNewConversation = { showNewCustomerDialog = true },
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(NavyBorder)
                )
                Box(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight()
                ) {
                    if (selectedCustomer != null) {
                        ConversationDetailPane(
                            customer = selectedCustomer,
                            waConnected = waConnected,
                            streamingDraft = streamingDraft,
                            isBusy = isBusy,
                            voiceReplyEnabled = voiceReplyEnabled,
                            canReplyCustomers = canReplyCustomers,
                            observeMessages = observeMessages,
                            showBackButton = false,
                            onBack = { onSelectCustomer(null) },
                            onSendManualReply = onSendManualReply,
                            onSimulateIncomingAndReply = onSimulateIncomingAndReply,
                            onSendVoiceMessage = onSendVoiceMessage,
                            onToggleCustomerAi = onToggleCustomerAi,
                            onEscalateCustomer = onEscalateCustomer,
                            onUpdateNotes = onUpdateNotes,
                            onDeleteCustomer = {
                                onDeleteCustomer(selectedCustomer.id)
                                onSelectCustomer(null)
                            }
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("اختر محادثة من القائمة لعرض التفاصيل", color = TextMuted)
                        }
                    }
                }
            }
        } else {
            if (selectedCustomer != null) {
                BackHandler { onSelectCustomer(null) }
                ConversationDetailPane(
                    customer = selectedCustomer,
                    waConnected = waConnected,
                    streamingDraft = streamingDraft,
                    isBusy = isBusy,
                    voiceReplyEnabled = voiceReplyEnabled,
                    canReplyCustomers = canReplyCustomers,
                    observeMessages = observeMessages,
                    showBackButton = true,
                    onBack = { onSelectCustomer(null) },
                    onSendManualReply = onSendManualReply,
                    onSimulateIncomingAndReply = onSimulateIncomingAndReply,
                    onSendVoiceMessage = onSendVoiceMessage,
                    onToggleCustomerAi = onToggleCustomerAi,
                    onEscalateCustomer = onEscalateCustomer,
                    onUpdateNotes = onUpdateNotes,
                    onDeleteCustomer = {
                        onDeleteCustomer(selectedCustomer.id)
                        onSelectCustomer(null)
                    }
                )
            } else {
                ConversationListPane(
                    customers = filteredCustomers,
                    selectedCustomerId = null,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    statusFilter = statusFilter,
                    onStatusFilterChange = { statusFilter = it },
                    onSelectCustomer = { onSelectCustomer(it.id) },
                    onNewConversation = { showNewCustomerDialog = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showNewCustomerDialog) {
        NewCustomerMessageDialog(
            waConnected = waConnected,
            onDismiss = { showNewCustomerDialog = false },
            onSubmit = { phone, name, message, sendWa ->
                showNewCustomerDialog = false
                onSimulateIncomingAndReply(phone, name, message, emptyList(), sendWa)
            }
        )
    }
}

@Composable
private fun ConversationListPane(
    customers: List<Customer>,
    selectedCustomerId: String?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    statusFilter: CustomerStatus?,
    onStatusFilterChange: (CustomerStatus?) -> Unit,
    onSelectCustomer: (Customer) -> Unit,
    onNewConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(NavyDeep)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "صندوق الوارد (${customers.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Button(
                    onClick = onNewConversation,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldWhatsApp,
                        contentColor = NavyVoid
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("new_conversation_button")
                ) {
                    Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("محادثة / اختبار", fontWeight = FontWeight.Bold)
                }
            }

            FaizTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                label = "بحث بالاسم أو الرقم أو الرسالة",
                trailingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyanGlow) }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { onStatusFilterChange(null) },
                    label = { Text("الكل") }
                )
                CustomerStatus.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { onStatusFilterChange(st) },
                        label = { Text(st.arabicLabel) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (customers.isEmpty()) {
                item {
                    FaizCard {
                        Text(
                            text = "لا توجد محادثات بعد. عند استقبال رسائل من العملاء أو استخدام زر (محادثة / اختبار) ستظهر المحادثات هنا مع تمييز ردود الذكاء الاصطناعي والإدارة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(customers, key = { it.id }) { customer ->
                    val isSelected = customer.id == selectedCustomerId
                    val statusColor = when (customer.statusEnum()) {
                        CustomerStatus.ACTIVE -> EmeraldWhatsApp
                        CustomerStatus.HANDOFF -> AmberWarning
                        CustomerStatus.PAUSED -> CrimsonError
                        CustomerStatus.RESOLVED -> TextMuted
                    }
                    Surface(
                        onClick = { onSelectCustomer(customer) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) NavyCardElevated else NavyCard,
                        border = BorderStroke(1.dp, if (isSelected) CyanGlow else NavyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(statusColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = customer.displayName.take(1).ifBlank { "ع" },
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = customer.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = customer.phoneNumber,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextMuted
                                        )
                                    }
                                }
                                StatusPill(
                                    label = customer.statusEnum().arabicLabel,
                                    active = customer.statusEnum() == CustomerStatus.ACTIVE,
                                    activeColor = EmeraldWhatsApp,
                                    inactiveColor = statusColor
                                )
                            }

                            Text(
                                text = customer.lastMessage.ifBlank { "لا توجد رسائل" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "آخر مرسل: ${customer.lastSenderEnum().arabicLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (customer.lastSenderEnum() == SenderType.AI) CyanGlow else TextMuted
                                )
                                Text(
                                    text = formatArabicTimestamp(customer.lastContactAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun ConversationDetailPane(
    customer: Customer,
    waConnected: Boolean,
    streamingDraft: String,
    isBusy: Boolean,
    voiceReplyEnabled: Boolean,
    canReplyCustomers: Boolean,
    observeMessages: (String) -> Flow<UiState<List<ChatMessage>>>,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSendManualReply: (Customer, String, Boolean) -> Unit,
    onSimulateIncomingAndReply: (phone: String, name: String, text: String, history: List<ChatMessage>, sendWa: Boolean) -> Unit,
    onSendVoiceMessage: (audioBytes: ByteArray, mimeType: String, customer: Customer, history: List<ChatMessage>, sendWa: Boolean) -> Unit,
    onToggleCustomerAi: (Customer) -> Unit,
    onEscalateCustomer: (Customer) -> Unit,
    onUpdateNotes: (String, String) -> Unit,
    onDeleteCustomer: () -> Unit
) {
    val context = LocalContext.current
    val messagesFlow = remember(customer.id) { observeMessages(customer.id) }
    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    var composerText by remember { mutableStateOf("") }
    var messageSearch by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var dispatchViaWhatsApp by remember(waConnected) { mutableStateOf(waConnected) }
    var simulateIncomingMode by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var audioRecordError by remember { mutableStateOf<String?>(null) }

    val recorderHolder = remember { arrayOfNulls<MediaRecorder>(1) }
    val recordFileHolder = remember { arrayOfNulls<File>(1) }

    var ttsReady by remember { mutableStateOf(false) }
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale("ar")
                ttsReady = true
            }
        }
        ttsHolder[0] = engine
        onDispose {
            runCatching {
                recorderHolder[0]?.stop()
                recorderHolder[0]?.release()
            }
            recorderHolder[0] = null
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
            ttsHolder[0] = null
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val pair = readUriBytes(context, uri) ?: return@rememberLauncherForActivityResult
            onSendVoiceMessage(pair.first, pair.second, customer, messages, dispatchViaWhatsApp)
        }
    }

    fun startRecordingAudio() {
        runCatching {
            val file = File(context.cacheDir, "faiz_voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            recorderHolder[0] = recorder
            recordFileHolder[0] = file
            isRecording = true
            audioRecordError = null
        }.onFailure { err ->
            isRecording = false
            audioRecordError = "تعذر تشغيل الميكروفون: ${err.localizedMessage ?: "غير متاح"}"
        }
    }

    fun stopRecordingAndSend() {
        val recorder = recorderHolder[0]
        val file = recordFileHolder[0]
        recorderHolder[0] = null
        recordFileHolder[0] = null
        isRecording = false
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        if (file != null && file.exists()) {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            file.delete()
            if (bytes != null && bytes.isNotEmpty()) {
                onSendVoiceMessage(bytes, "audio/mp4", customer, messages, dispatchViaWhatsApp)
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecordingAudio() else audioRecordError = "يرجى السماح بصلاحية الميكروفون لتسجيل الرسائل الصوتية."
    }

    val displayedMessages = if (messageSearch.isBlank()) {
        messages
    } else {
        messages.filter { it.text.contains(messageSearch, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize().background(NavyVoid)) {
        // Conversation Header
        Surface(color = NavyCard, tonalElevation = 2.dp) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = TextPrimary)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = customer.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${customer.phoneNumber} • ${customer.messageCount} رسالة",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                    }
                    IconButton(onClick = { showSearchBar = !showSearchBar }) {
                        Icon(Icons.Default.Search, contentDescription = "بحث في المحادثة", tint = CyanGlow)
                    }
                    IconButton(onClick = { showNotesDialog = true }) {
                        Icon(Icons.Default.NoteAlt, contentDescription = "ملاحظات العميل", tint = AmberWarning)
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Default.DeleteForever, contentDescription = "حذف بيانات العميل", tint = CrimsonError)
                    }
                }

                // Controls Bar: Pause/Resume AI & Human Handoff
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !customer.aiPaused,
                        onClick = { onToggleCustomerAi(customer) },
                        label = { Text(if (customer.aiPaused) "تشغيل AI للعميل" else "إيقاف AI للعميل") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (customer.aiPaused) Icons.Default.PlayCircle else Icons.Default.PauseCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                    FilterChip(
                        selected = customer.needsHuman,
                        onClick = { onEscalateCustomer(customer) },
                        label = { Text("تحويل لتدخل بشري") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.SupportAgent,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }

                if (showSearchBar) {
                    FaizTextField(
                        value = messageSearch,
                        onValueChange = { messageSearch = it },
                        label = "بحث داخل رسائل المحادثة"
                    )
                }
            }
        }
        HorizontalDivider(color = NavyBorder)

        // Messages Thread
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(displayedMessages, key = { it.id }) { msg ->
                MessageBubble(
                    msg = msg,
                    showSpeakButton = voiceReplyEnabled && ttsReady && msg.senderEnum() == SenderType.AI,
                    onSpeak = { textToSpeak ->
                        ttsHolder[0]?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                    }
                )
            }
            if (streamingDraft.isNotBlank()) {
                item {
                    MessageBubble(
                        msg = ChatMessage(
                            id = "streaming",
                            senderType = SenderType.AI.name,
                            direction = "OUTGOING",
                            text = streamingDraft,
                            deliveryStatus = DeliveryStatus.SENT.name
                        )
                    )
                }
            }
        }

        // Composer
        Surface(color = NavyCard, border = BorderStroke(1.dp, NavyBorder)) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = simulateIncomingMode,
                            onCheckedChange = { simulateIncomingMode = it }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (simulateIncomingMode) "محاكاة سؤال عميل + رد Gemini" else "رد يدوي من الإدارة",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (simulateIncomingMode) CyanGlow else TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = dispatchViaWhatsApp,
                            onCheckedChange = { dispatchViaWhatsApp = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "إرسال واتساب",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (waConnected) EmeraldWhatsApp else TextMuted
                        )
                    }
                }

                if (!canReplyCustomers) {
                    Text(
                        text = "صلاحيات الموظف الحالي لا تسمح بإرسال ردود للعملاء.",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberWarning
                    )
                }
                if (audioRecordError != null) {
                    Text(
                        text = audioRecordError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonError
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { audioFileLauncher.launch(arrayOf("audio/*")) },
                        enabled = !isBusy && canReplyCustomers,
                        modifier = Modifier.testTag("upload_voice_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = "رفع ملف صوتي للرد الذكي",
                            tint = CyanGlow
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isRecording) {
                                stopRecordingAndSend()
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) startRecordingAudio() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = !isBusy && canReplyCustomers,
                        modifier = Modifier.testTag("record_voice_button")
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isRecording) "إيقاف التسجيل وإرسال الصوت" else "تسجيل رسالة صوتية",
                            tint = if (isRecording) CrimsonError else EmeraldWhatsApp
                        )
                    }
                    FaizTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        label = if (isRecording) "جاري تسجيل الصوت..." else if (simulateIncomingMode) "اكتب رسالة كعميل ليقرأها Gemini..." else "اكتب رد الإدارة للعميل...",
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val txt = composerText.trim()
                            if (txt.isNotEmpty()) {
                                composerText = ""
                                if (simulateIncomingMode) {
                                    onSimulateIncomingAndReply(
                                        customer.phoneNumber,
                                        customer.displayName,
                                        txt,
                                        messages,
                                        dispatchViaWhatsApp
                                    )
                                } else {
                                    onSendManualReply(customer, txt, dispatchViaWhatsApp)
                                }
                            }
                        },
                        enabled = !isBusy && canReplyCustomers && composerText.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (simulateIncomingMode) CyanGlow else EmeraldWhatsApp,
                            contentColor = NavyVoid
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("send_chat_message_button")
                    ) {
                        Icon(
                            imageVector = if (simulateIncomingMode) Icons.Default.AutoAwesome else Icons.Default.Send,
                            contentDescription = "إرسال"
                        )
                    }
                }
            }
        }
    }

    if (showNotesDialog) {
        var notesDraft by remember(customer.adminNotes) { mutableStateOf(customer.adminNotes) }
        AlertDialog(
            onDismissRequest = { showNotesDialog = false },
            containerColor = NavyCard,
            title = { Text("ملاحظات الإدارة للعميل", color = TextPrimary) },
            text = {
                FaizTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    label = "ملاحظات خاصة",
                    singleLine = false,
                    minLines = 3
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateNotes(customer.id, notesDraft)
                        showNotesDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyVoid)
                ) {
                    Text("حفظ", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotesDialog = false }) {
                    Text("إغلاق", color = TextMuted)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = NavyCard,
            title = { Text("تأكيد حذف بيانات العميل", color = CrimsonError) },
            text = {
                Text(
                    "سيتم حذف ملف العميل (${customer.displayName}) وجميع رسائله نهائياً من قاعدة البيانات التزاماً بسياسة الخصوصية.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteCustomer()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = TextPrimary)
                ) {
                    Text("حذف نهائي")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(
    msg: ChatMessage,
    showSpeakButton: Boolean = false,
    onSpeak: (String) -> Unit = {}
) {
    val sender = msg.senderEnum()
    val isCustomer = sender == SenderType.CUSTOMER
    val bubbleBg = when (sender) {
        SenderType.CUSTOMER -> NavyCardElevated
        SenderType.AI -> CyanContainer
        SenderType.ADMIN -> EmeraldContainer
    }
    val senderAccent = when (sender) {
        SenderType.CUSTOMER -> TextSecondary
        SenderType.AI -> CyanGlow
        SenderType.ADMIN -> EmeraldWhatsApp
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isCustomer) Arrangement.Start else Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bubbleBg,
            border = BorderStroke(1.dp, senderAccent.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth(0.84f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = sender.arabicLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = senderAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showSpeakButton) {
                            IconButton(
                                onClick = { onSpeak(msg.text) },
                                modifier = Modifier.testTag("tts_speak_button_${msg.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = "تشغيل الرد صوتياً",
                                    tint = CyanGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = formatArabicTimestamp(msg.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                if (!isCustomer) {
                    Text(
                        text = if (msg.deliveryEnum() == DeliveryStatus.FAILED) {
                            "فشل: ${msg.errorMessage}"
                        } else {
                            msg.deliveryEnum().arabicLabel
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (msg.deliveryEnum() == DeliveryStatus.FAILED) CrimsonError else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun NewCustomerMessageDialog(
    waConnected: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (phone: String, name: String, message: String, sendWa: Boolean) -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var sendWa by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        title = { Text("محادثة عميل جديدة + رد Gemini", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FaizTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = "رقم هاتف العميل *",
                    placeholder = "966501234567"
                )
                FaizTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "اسم العميل"
                )
                FaizTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = "رسالة العميل *",
                    singleLine = false,
                    minLines = 2
                )
                if (waConnected) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("إرسال رد Gemini فعلياً لواتساب", color = EmeraldWhatsApp)
                        Switch(checked = sendWa, onCheckedChange = { sendWa = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(phone, name, message, sendWa) },
                enabled = phone.trim().length >= 3 && message.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyanGlow, contentColor = NavyVoid)
            ) {
                Text("إرسال وتوليد الرد", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = TextMuted)
            }
        }
    )
}

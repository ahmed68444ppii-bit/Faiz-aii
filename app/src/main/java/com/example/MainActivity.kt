package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.signOut
import com.example.data.ai.FaizAiEngine
import com.example.data.model.AlertConfig
import com.example.data.model.ComplaintStatus
import com.example.data.model.OrderRecord
import com.example.data.model.PaymentReceipt
import com.example.data.model.ReceiptVerificationStatus
import com.example.data.model.UiState
import com.example.data.network.WhatsAppCloudClient
import com.example.data.repository.CommerceRepository
import com.example.data.repository.FaizRepository
import com.example.data.whatsapp.DirectWhatsAppPrefs
import com.example.ui.components.BannerNotificationCard
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FaizDrawerContent
import com.example.ui.components.FaizRoute
import com.example.ui.components.ReceiptRingingAlertCard
import com.example.ui.components.StatusPill
import com.example.ui.screens.AlertsSettingsScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AssistantSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BackupExportScreen
import com.example.ui.screens.BusinessInfoScreen
import com.example.ui.screens.ComplaintsScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GeneralSettingsScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.PaymentMethodsScreen
import com.example.ui.screens.ProfitsScreen
import com.example.ui.screens.ReceiptsScreen
import com.example.ui.screens.ServicesCatalogScreen
import com.example.ui.screens.StaffScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.screens.WhatsAppConnectScreen
import com.example.ui.theme.BrandAccentTheme
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.FaizAiTheme
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.util.AlertRingtoneManager
import com.example.ui.viewmodel.CommerceViewModel
import com.example.ui.viewmodel.FaizViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AppContent()
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val authResult = remember(context) {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            Firebase.auth
        }
    }
    val auth = authResult.getOrNull()
    if (auth == null) {
        FaizAiTheme {
            val initErr = authResult.exceptionOrNull()?.localizedMessage ?: "تعذر تهيئة خدمات Firebase"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianDeep)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, CrimsonError)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "تعذر تشغيل خدمات الحساب السحابية",
                            style = MaterialTheme.typography.titleMedium,
                            color = CrimsonError,
                            fontWeight = FontWeight.Bold
                        )
                        Text(text = initErr, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            }
        }
        return
    }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        FaizAiTheme {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            FaizMainShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaizMainShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FaizViewModel = viewModel(
        key = "faiz_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                FaizViewModel(
                    repository = FaizRepository(db),
                    whatsAppClient = WhatsAppCloudClient(),
                    aiEngine = FaizAiEngine(),
                    currentUserId = currentUserId,
                    initialDisplayName = userDisplayName,
                    initialEmail = userEmail,
                    commerceRepository = CommerceRepository(db)
                )
            }
        }
    )

    val commerceViewModel: CommerceViewModel = viewModel(
        key = "commerce_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CommerceViewModel(
                    commerceRepo = CommerceRepository(db),
                    faizRepo = FaizRepository(db),
                    aiEngine = FaizAiEngine(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val businessProfileState by viewModel.businessProfileState.collectAsStateWithLifecycle()
    val knowledgeItemsState by viewModel.knowledgeItemsState.collectAsStateWithLifecycle()
    val whatsAppConfigState by viewModel.whatsAppConfigState.collectAsStateWithLifecycle()
    val assistantSettingsState by viewModel.assistantSettingsState.collectAsStateWithLifecycle()
    val customersState by viewModel.customersState.collectAsStateWithLifecycle()
    val logsState by viewModel.logsState.collectAsStateWithLifecycle()
    val complaintsState by viewModel.complaintsState.collectAsStateWithLifecycle()
    val faizBanner by viewModel.banner.collectAsStateWithLifecycle()
    val faizBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val aiTestSources by viewModel.aiTestSources.collectAsStateWithLifecycle()
    val streamingDraft by viewModel.streamingDraft.collectAsStateWithLifecycle()
    val backendHealthStatus by viewModel.backendHealthStatus.collectAsStateWithLifecycle()

    val servicesState by commerceViewModel.servicesState.collectAsStateWithLifecycle()
    val subscriptionsState by commerceViewModel.subscriptionsState.collectAsStateWithLifecycle()
    val paymentMethodsState by commerceViewModel.paymentMethodsState.collectAsStateWithLifecycle()
    val suppliersState by commerceViewModel.suppliersState.collectAsStateWithLifecycle()
    val ordersState by commerceViewModel.ordersState.collectAsStateWithLifecycle()
    val receiptsState by commerceViewModel.receiptsState.collectAsStateWithLifecycle()
    val staffState by commerceViewModel.staffState.collectAsStateWithLifecycle()
    val alertConfigState by commerceViewModel.alertConfigState.collectAsStateWithLifecycle()
    val lastReceiptScan by commerceViewModel.lastReceiptScan.collectAsStateWithLifecycle()
    val activeStaffViewer by commerceViewModel.activeStaffViewer.collectAsStateWithLifecycle()
    val commerceBanner by commerceViewModel.banner.collectAsStateWithLifecycle()
    val commerceBusy by commerceViewModel.isBusy.collectAsStateWithLifecycle()

    val isBusy = faizBusy || commerceBusy
    val activeBanner = commerceBanner ?: faizBanner

    val workspace = (workspaceState as? UiState.Success)?.data
    val businessProfile = (businessProfileState as? UiState.Success)?.data
    val waConfig = (whatsAppConfigState as? UiState.Success)?.data
    val assistantSettings = (assistantSettingsState as? UiState.Success)?.data
    val servicesList = (servicesState as? UiState.Success)?.data.orEmpty()
    val subscriptionsList = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val paymentMethodsList = (paymentMethodsState as? UiState.Success)?.data.orEmpty()
    val ordersList = (ordersState as? UiState.Success)?.data.orEmpty()
    val receiptsList = (receiptsState as? UiState.Success)?.data.orEmpty()
    val alertConfig = (alertConfigState as? UiState.Success)?.data ?: AlertConfig()

    val brandTheme = BrandAccentTheme.fromRaw(
        businessProfile?.themeAccent?.ifBlank { null } ?: workspace?.themeAccent
    )
    val displayBusinessName = businessProfile?.businessName?.ifBlank { null }
        ?: workspace?.businessDisplayName?.ifBlank { null }
        ?: "FAIZ AI"
    val displayLogoData = businessProfile?.logoData?.ifBlank { null }
        ?: workspace?.businessLogoData.orEmpty()

    val canReplyCustomers = activeStaffViewer?.canReplyCustomers ?: true
    val canConfirmPayment = activeStaffViewer?.canConfirmPayment ?: true
    val canDeliverOrders = activeStaffViewer?.canDeliverOrders ?: true
    val canManageServices = activeStaffViewer?.canManageServices ?: true
    val canViewProfits = activeStaffViewer?.canViewProfits ?: true
    val canManageSettings = activeStaffViewer?.canManageSettings ?: true

    val alertManager = remember(currentUserId) { AlertRingtoneManager(context.applicationContext) }
    val isRinging by alertManager.isRinging.collectAsStateWithLifecycle()
    val seenReceiptIds = remember(currentUserId) { mutableStateListOf<String>() }
    var seededInitialReceipts by remember(currentUserId) { mutableStateOf(false) }
    var alertBannerReceipt by remember(currentUserId) { mutableStateOf<PaymentReceipt?>(null) }

    LaunchedEffect(receiptsState, alertConfig) {
        if (receiptsState is UiState.Success) {
            val nowMs = System.currentTimeMillis()
            val pending = receiptsList.filter {
                it.statusEnum() == ReceiptVerificationStatus.PENDING ||
                    it.statusEnum() == ReceiptVerificationStatus.DUPLICATE
            }
            if (!seededInitialReceipts) {
                seededInitialReceipts = true
                pending.forEach { r ->
                    val createdMs = r.createdAt?.toDate()?.time ?: 0L
                    if (nowMs - createdMs > 15_000L) {
                        seenReceiptIds.add(r.id)
                    }
                }
            }
            val freshReceipt = pending.firstOrNull { it.id.isNotBlank() && it.id !in seenReceiptIds }
            if (freshReceipt != null) {
                seenReceiptIds.add(freshReceipt.id)
                alertBannerReceipt = freshReceipt
                val linkedOrder = ordersList.firstOrNull { it.id == freshReceipt.orderId }
                alertManager.triggerReceiptAlert(
                    receiptId = freshReceipt.id,
                    customerName = freshReceipt.customerName.ifBlank { freshReceipt.customerPhone },
                    serviceName = linkedOrder?.serviceName ?: "طلب دفع جديد",
                    amountText = freshReceipt.amount.toString(),
                    config = alertConfig
                )
            }
            if (alertBannerReceipt != null && pending.none { it.id == alertBannerReceipt?.id }) {
                alertBannerReceipt = null
                alertManager.stopRinging()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { alertManager.stopRinging() }
    }

    val directWhatsAppState by DirectWhatsAppPrefs.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        DirectWhatsAppPrefs.refresh(context)
        DirectWhatsAppPrefs.requestRebindIfGranted(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                DirectWhatsAppPrefs.refresh(context)
                DirectWhatsAppPrefs.requestRebindIfGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val directWaReady = directWhatsAppState.permissionGranted && directWhatsAppState.autoReplyEnabled
    val waConnected = directWaReady ||
        waConfig?.isAnyCloudConnected() == true ||
        workspace?.whatsappConnected == true
    val openComplaintsCount = (complaintsState as? UiState.Success)?.data
        ?.count { it.statusEnum() != ComplaintStatus.RESOLVED } ?: 0
    val pendingReceiptsCount = receiptsList.count {
        it.statusEnum() == ReceiptVerificationStatus.PENDING ||
            it.statusEnum() == ReceiptVerificationStatus.DUPLICATE
    }

    var currentRoute by rememberSaveable { mutableStateOf(FaizRoute.DASHBOARD) }
    var selectedCustomerId by rememberSaveable { mutableStateOf<String?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    if (currentRoute != FaizRoute.DASHBOARD && selectedCustomerId == null) {
        BackHandler { currentRoute = FaizRoute.DASHBOARD }
    }

    FaizAiTheme(brandAccent = brandTheme) {
        val accent = MaterialTheme.colorScheme.primary
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianDeep)) {
            val isWide = maxWidth >= 820.dp

            val mainScaffold: @Composable () -> Unit = {
                Scaffold(
                    containerColor = ObsidianDeep,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = ObsidianVoid,
                                titleContentColor = TextPrimary
                            ),
                            navigationIcon = {
                                if (!isWide) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("open_drawer_button")
                                    ) {
                                        Icon(Icons.Default.Menu, contentDescription = "فتح القائمة الجانبية", tint = accent)
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Base64ImagePreview(
                                        base64Data = displayLogoData,
                                        contentDescription = displayBusinessName,
                                        size = 32.dp,
                                        cornerRadius = 8.dp,
                                        fallbackIcon = Icons.Default.Storefront
                                    )
                                    Text(
                                        text = displayBusinessName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusPill(
                                        label = if (waConnected) "متصل" else "غير متصل",
                                        active = waConnected,
                                        activeColor = EmeraldWhatsApp,
                                        inactiveColor = TextMuted
                                    )
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!isWide) {
                            val quickRoutes = listOf(
                                FaizRoute.DASHBOARD,
                                FaizRoute.INBOX,
                                FaizRoute.ORDERS,
                                FaizRoute.RECEIPTS,
                                FaizRoute.WHATSAPP
                            )
                            NavigationBar(
                                containerColor = ObsidianVoid,
                                contentColor = TextPrimary,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                quickRoutes.forEach { route ->
                                    val selected = currentRoute == route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentRoute = route },
                                        icon = {
                                            if (route == FaizRoute.RECEIPTS && pendingReceiptsCount > 0) {
                                                BadgedBox(
                                                    badge = {
                                                        Badge(containerColor = CrimsonError, contentColor = TextPrimary) {
                                                            Text(pendingReceiptsCount.coerceAtMost(99).toString())
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = if (selected) route.selectedIcon else route.unselectedIcon,
                                                        contentDescription = route.label
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = if (selected) route.selectedIcon else route.unselectedIcon,
                                                    contentDescription = route.label
                                                )
                                            }
                                        },
                                        label = {
                                            Text(route.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = accent,
                                            selectedTextColor = accent,
                                            indicatorColor = accent.copy(alpha = 0.14f),
                                            unselectedIconColor = TextMuted,
                                            unselectedTextColor = TextMuted
                                        ),
                                        modifier = Modifier.testTag("nav_${route.routeKey}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        AnimatedVisibility(visible = alertBannerReceipt != null && isRinging) {
                            alertBannerReceipt?.let { rec ->
                                ReceiptRingingAlertCard(
                                    receipt = rec,
                                    canConfirmPayment = canConfirmPayment,
                                    onStopRing = {
                                        alertManager.stopRinging()
                                        alertBannerReceipt = null
                                    },
                                    onOpenReceipt = {
                                        alertManager.stopRinging()
                                        alertBannerReceipt = null
                                        currentRoute = FaizRoute.RECEIPTS
                                    },
                                    onConfirmPayment = {
                                        alertManager.stopRinging()
                                        alertBannerReceipt = null
                                        commerceViewModel.confirmReceiptPayment(rec)
                                    }
                                )
                            }
                        }

                        AnimatedVisibility(visible = activeBanner != null) {
                            activeBanner?.let { b ->
                                BannerNotificationCard(
                                    message = b.message,
                                    isError = b.isError,
                                    onDismiss = {
                                        viewModel.clearBanner()
                                        commerceViewModel.clearBanner()
                                    }
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (currentRoute) {
                                FaizRoute.DASHBOARD -> DashboardScreen(
                                    workspaceState = workspaceState,
                                    whatsAppConfigState = whatsAppConfigState,
                                    customersState = customersState,
                                    logsState = logsState,
                                    isBusy = isBusy,
                                    openComplaintsCount = openComplaintsCount,
                                    directWhatsAppConnected = directWaReady,
                                    businessProfileState = businessProfileState,
                                    ordersState = ordersState,
                                    receiptsState = receiptsState,
                                    canViewProfits = canViewProfits,
                                    onToggleAssistant = { active ->
                                        DirectWhatsAppPrefs.setAutoReplyEnabled(context, active)
                                        viewModel.toggleAssistant(active)
                                        if (active && directWhatsAppState.permissionGranted) {
                                            DirectWhatsAppPrefs.requestRebindIfGranted(context)
                                        }
                                    },
                                    onOpenCustomerChat = { customer ->
                                        selectedCustomerId = customer.id
                                        currentRoute = FaizRoute.INBOX
                                    },
                                    onNavigateToWhatsApp = { currentRoute = FaizRoute.WHATSAPP },
                                    onNavigateToBusinessInfo = { currentRoute = FaizRoute.BUSINESS_INFO },
                                    onNavigateToComplaints = { currentRoute = FaizRoute.COMPLAINTS },
                                    onNavigateToOrders = { currentRoute = FaizRoute.ORDERS },
                                    onNavigateToReceipts = { currentRoute = FaizRoute.RECEIPTS }
                                )

                                FaizRoute.ANALYTICS -> AnalyticsScreen(
                                    customersState = customersState,
                                    ordersState = ordersState,
                                    receiptsState = receiptsState,
                                    canViewProfits = canViewProfits
                                )

                                FaizRoute.INBOX -> InboxScreen(
                                    customersState = customersState,
                                    whatsAppConfigState = whatsAppConfigState,
                                    selectedCustomerId = selectedCustomerId,
                                    streamingDraft = streamingDraft,
                                    isBusy = isBusy,
                                    voiceReplyEnabled = assistantSettings?.voiceReplyEnabled ?: true,
                                    canReplyCustomers = canReplyCustomers,
                                    onSelectCustomer = { selectedCustomerId = it },
                                    observeMessages = viewModel::observeCustomerMessages,
                                    onSendManualReply = { customer, text, sendWa ->
                                        viewModel.sendManualWhatsAppMessage(
                                            phoneNumber = customer.phoneNumber,
                                            displayName = customer.displayName,
                                            messageText = text,
                                            dispatchViaWhatsAppApi = sendWa
                                        )
                                    },
                                    onSimulateIncomingAndReply = { phone, name, text, history, sendWa ->
                                        val custOrders = ordersList.filter { it.customerPhone == phone }
                                        viewModel.simulateIncomingAndReplyWithGemini(
                                            phoneNumber = phone,
                                            displayName = name,
                                            incomingText = text,
                                            history = history,
                                            sendReplyViaWhatsApp = sendWa,
                                            services = servicesList,
                                            subscriptions = subscriptionsList,
                                            paymentMethods = paymentMethodsList,
                                            customerOrders = custOrders
                                        )
                                    },
                                    onSendVoiceMessage = { audioBytes, mimeType, customer, history, sendWa ->
                                        viewModel.transcribeVoiceAndSimulateReply(
                                            audioBytes = audioBytes,
                                            mimeType = mimeType,
                                            phoneNumber = customer.phoneNumber,
                                            displayName = customer.displayName,
                                            history = history,
                                            sendReplyViaWhatsApp = sendWa,
                                            services = servicesList,
                                            subscriptions = subscriptionsList,
                                            paymentMethods = paymentMethodsList
                                        )
                                    },
                                    onToggleCustomerAi = viewModel::toggleCustomerAiPaused,
                                    onEscalateCustomer = viewModel::escalateCustomerToHuman,
                                    onUpdateNotes = viewModel::updateCustomerNotes,
                                    onDeleteCustomer = viewModel::deleteCustomer
                                )

                                FaizRoute.SERVICES -> ServicesCatalogScreen(
                                    servicesState = servicesState,
                                    suppliersState = suppliersState,
                                    canViewProfits = canViewProfits,
                                    canManageServices = canManageServices,
                                    isBusy = isBusy,
                                    onSaveService = commerceViewModel::saveService,
                                    onDeleteService = commerceViewModel::deleteService,
                                    onImportCsv = commerceViewModel::importServicesCsv
                                )

                                FaizRoute.SUBSCRIPTIONS -> SubscriptionsScreen(
                                    subscriptionsState = subscriptionsState,
                                    canViewProfits = canViewProfits,
                                    canManageServices = canManageServices,
                                    isBusy = isBusy,
                                    onSaveSubscription = commerceViewModel::saveSubscription,
                                    onDeleteSubscription = commerceViewModel::deleteSubscription
                                )

                                FaizRoute.ORDERS -> OrdersScreen(
                                    ordersState = ordersState,
                                    servicesState = servicesState,
                                    subscriptionsState = subscriptionsState,
                                    paymentMethodsState = paymentMethodsState,
                                    canViewProfits = canViewProfits,
                                    canConfirmPayment = canConfirmPayment,
                                    canDeliverOrders = canDeliverOrders,
                                    isBusy = isBusy,
                                    onSaveOrder = commerceViewModel::saveOrder,
                                    onUpdateOrderStatus = { order: OrderRecord, status ->
                                        commerceViewModel.updateOrderStatus(order, status)
                                    },
                                    onDeleteOrder = commerceViewModel::deleteOrder
                                )

                                FaizRoute.RECEIPTS -> ReceiptsScreen(
                                    receiptsState = receiptsState,
                                    ordersState = ordersState,
                                    lastScanResult = lastReceiptScan,
                                    canConfirmPayment = canConfirmPayment,
                                    isBusy = isBusy,
                                    onAnalyzeAndSubmitReceipt = commerceViewModel::analyzeAndSubmitReceipt,
                                    onConfirmPayment = commerceViewModel::confirmReceiptPayment,
                                    onRejectReceipt = commerceViewModel::rejectReceipt,
                                    onOpenOrders = { currentRoute = FaizRoute.ORDERS }
                                )

                                FaizRoute.PAYMENTS -> PaymentMethodsScreen(
                                    paymentMethodsState = paymentMethodsState,
                                    canManageSettings = canManageSettings,
                                    isBusy = isBusy,
                                    onSavePaymentMethod = commerceViewModel::savePaymentMethod,
                                    onToggleEnabled = commerceViewModel::togglePaymentMethodEnabled,
                                    onDeletePaymentMethod = commerceViewModel::deletePaymentMethod
                                )

                                FaizRoute.CUSTOMERS -> CustomersScreen(
                                    customersState = customersState,
                                    onOpenConversation = { customer ->
                                        selectedCustomerId = customer.id
                                        currentRoute = FaizRoute.INBOX
                                    },
                                    onDeleteCustomer = viewModel::deleteCustomer
                                )

                                FaizRoute.BUSINESS_INFO -> BusinessInfoScreen(
                                    businessProfileState = businessProfileState,
                                    knowledgeItemsState = knowledgeItemsState,
                                    aiTestState = aiTestState,
                                    isBusy = isBusy,
                                    aiTestSources = aiTestSources,
                                    onSaveBusinessProfile = viewModel::saveBusinessProfile,
                                    onSaveKnowledgeItem = viewModel::saveKnowledgeItem,
                                    onDeleteKnowledgeItem = viewModel::deleteKnowledgeItem,
                                    onImportTrainingFile = commerceViewModel::importTrainingFile,
                                    onTestGemini = { question ->
                                        viewModel.testGeminiWithBusinessInfo(
                                            question = question,
                                            services = servicesList,
                                            subscriptions = subscriptionsList,
                                            paymentMethods = paymentMethodsList
                                        )
                                    }
                                )

                                FaizRoute.WHATSAPP -> WhatsAppConnectScreen(
                                    whatsAppConfigState = whatsAppConfigState,
                                    defaultBackendUrl = BuildConfig.FAIZ_BACKEND_URL,
                                    backendHealthStatus = backendHealthStatus,
                                    isBusy = isBusy,
                                    onToggleAssistant = viewModel::toggleAssistant,
                                    onRequestPairingCode = viewModel::requestLinkedDevicePairingCode,
                                    onRefreshLinkedStatus = viewModel::refreshLinkedDeviceStatus,
                                    onDisconnectLinkedDevice = viewModel::disconnectLinkedDevice,
                                    onSaveConfig = viewModel::saveWhatsAppConfig,
                                    onTestAndVerifyConnection = viewModel::testAndSaveWhatsAppConnection,
                                    onCheckBackendHealth = viewModel::checkCloudRunBackend,
                                    onSendTestMessage = { phone, msg ->
                                        viewModel.sendManualWhatsAppMessage(
                                            phoneNumber = phone,
                                            displayName = phone,
                                            messageText = msg,
                                            dispatchViaWhatsAppApi = true
                                        )
                                    }
                                )

                                FaizRoute.SETTINGS -> AssistantSettingsScreen(
                                    settingsState = assistantSettingsState,
                                    userEmail = userEmail,
                                    isBusy = isBusy,
                                    businessName = displayBusinessName,
                                    onSaveSettings = viewModel::saveAssistantSettings,
                                    onSignOut = { signOut(credentialManager, scope) }
                                )

                                FaizRoute.STAFF -> StaffScreen(
                                    staffState = staffState,
                                    activeStaffViewer = activeStaffViewer,
                                    canManageSettings = canManageSettings,
                                    isBusy = isBusy,
                                    onSaveStaff = commerceViewModel::saveStaffMember,
                                    onDeleteStaff = commerceViewModel::deleteStaffMember,
                                    onSelectViewer = commerceViewModel::setActiveStaffViewer
                                )

                                FaizRoute.ALERTS -> AlertsSettingsScreen(
                                    alertConfigState = alertConfigState,
                                    isRinging = isRinging,
                                    isBusy = isBusy,
                                    onSaveAlertConfig = commerceViewModel::saveAlertConfig,
                                    onTestRing = { cfg -> alertManager.testRing(cfg) },
                                    onStopRing = { alertManager.stopRinging() }
                                )

                                FaizRoute.PROFITS -> ProfitsScreen(
                                    ordersState = ordersState,
                                    suppliersState = suppliersState,
                                    canViewProfits = canViewProfits
                                )

                                FaizRoute.SUPPLIERS -> SuppliersScreen(
                                    suppliersState = suppliersState,
                                    canViewProfits = canViewProfits,
                                    canManageServices = canManageServices,
                                    isBusy = isBusy,
                                    onSaveSupplier = commerceViewModel::saveSupplier,
                                    onDeleteSupplier = commerceViewModel::deleteSupplier
                                )

                                FaizRoute.BACKUP -> BackupExportScreen(
                                    servicesState = servicesState,
                                    subscriptionsState = subscriptionsState,
                                    paymentMethodsState = paymentMethodsState,
                                    suppliersState = suppliersState,
                                    ordersState = ordersState,
                                    customersState = customersState,
                                    knowledgeItemsState = knowledgeItemsState,
                                    canViewProfits = canViewProfits,
                                    isBusy = isBusy,
                                    onRestoreBackupJson = commerceViewModel::restoreWorkspaceBackupJson
                                )

                                FaizRoute.GENERAL_SETTINGS -> GeneralSettingsScreen(
                                    businessProfileState = businessProfileState,
                                    userEmail = userEmail,
                                    isBusy = isBusy,
                                    onSaveBranding = viewModel::saveBusinessBranding,
                                    onSignOut = { signOut(credentialManager, scope) }
                                )

                                FaizRoute.COMPLAINTS -> ComplaintsScreen(
                                    complaintsState = complaintsState,
                                    whatsAppConfigState = whatsAppConfigState,
                                    isBusy = isBusy,
                                    onCreateComplaint = viewModel::createManualComplaint,
                                    onUpdateComplaint = viewModel::updateComplaintDetails,
                                    onReplyViaWhatsApp = viewModel::replyToComplaintViaWhatsApp,
                                    onOpenCustomerChat = { customerId ->
                                        selectedCustomerId = customerId
                                        currentRoute = FaizRoute.INBOX
                                    },
                                    onDeleteComplaint = viewModel::deleteComplaint
                                )
                            }
                        }
                    }
                }
            }

            if (isWide) {
                PermanentNavigationDrawer(
                    drawerContent = {
                        FaizDrawerContent(
                            businessName = displayBusinessName,
                            logoData = displayLogoData,
                            activeStaffLabel = activeStaffViewer?.let { "معاينة: ${it.name} (${it.roleTitle})" },
                            currentRoute = currentRoute,
                            pendingReceiptsCount = pendingReceiptsCount,
                            openComplaintsCount = openComplaintsCount,
                            canViewProfits = canViewProfits,
                            onSelectRoute = { currentRoute = it }
                        )
                    },
                    content = mainScaffold
                )
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        FaizDrawerContent(
                            businessName = displayBusinessName,
                            logoData = displayLogoData,
                            activeStaffLabel = activeStaffViewer?.let { "معاينة: ${it.name} (${it.roleTitle})" },
                            currentRoute = currentRoute,
                            pendingReceiptsCount = pendingReceiptsCount,
                            openComplaintsCount = openComplaintsCount,
                            canViewProfits = canViewProfits,
                            onSelectRoute = {
                                currentRoute = it
                                scope.launch { drawerState.close() }
                            }
                        )
                    },
                    content = mainScaffold
                )
            }
        }
    }
}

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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.model.ComplaintStatus
import com.example.data.model.UiState
import com.example.data.network.WhatsAppCloudClient
import com.example.data.repository.FaizRepository
import com.example.data.whatsapp.DirectWhatsAppPrefs
import com.example.ui.components.StatusPill
import com.example.ui.screens.AssistantSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BusinessInfoScreen
import com.example.ui.screens.ComplaintsScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.WhatsAppConnectScreen
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.EmeraldWhatsApp
import com.example.ui.theme.FaizAiTheme
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.FaizViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

enum class FaizRoute(
    val routeKey: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "الرئيسية", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    BUSINESS_INFO("business_info", "معلوماتي", Icons.Filled.Business, Icons.Outlined.Business),
    WHATSAPP("whatsapp", "ربط واتساب", Icons.Filled.Link, Icons.Outlined.Link),
    INBOX("inbox", "المحادثات", Icons.Filled.Forum, Icons.Outlined.Forum),
    COMPLAINTS("complaints", "الشكاوى", Icons.Filled.ReportProblem, Icons.Outlined.ReportProblem),
    CUSTOMERS("customers", "العملاء", Icons.Filled.Group, Icons.Outlined.Group),
    SETTINGS("settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check before Compose UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            FaizAiTheme {
                AppContent()
            }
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
        val initErr = authResult.exceptionOrNull()?.localizedMessage ?: "تعذر تهيئة خدمات Firebase"
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NavyDeep)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = NavyCard,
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
                    Text(
                        text = initErr,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
            }
        }
        return
    }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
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
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FaizViewModel(
                    repository = FaizRepository(db),
                    whatsAppClient = WhatsAppCloudClient(),
                    aiEngine = FaizAiEngine(),
                    currentUserId = currentUserId,
                    initialDisplayName = userDisplayName,
                    initialEmail = userEmail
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
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val aiTestState by viewModel.aiTestState.collectAsStateWithLifecycle()
    val streamingDraft by viewModel.streamingDraft.collectAsStateWithLifecycle()
    val backendHealthStatus by viewModel.backendHealthStatus.collectAsStateWithLifecycle()

    var currentRoute by rememberSaveable { mutableStateOf(FaizRoute.DASHBOARD) }
    var selectedCustomerId by rememberSaveable { mutableStateOf<String?>(null) }

    if (currentRoute != FaizRoute.DASHBOARD && selectedCustomerId == null) {
        BackHandler { currentRoute = FaizRoute.DASHBOARD }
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

    val workspace = (workspaceState as? UiState.Success)?.data
    val waConfig = (whatsAppConfigState as? UiState.Success)?.data
    val directWaReady = directWhatsAppState.permissionGranted && directWhatsAppState.autoReplyEnabled
    val waConnected = directWaReady ||
        waConfig?.isAnyCloudConnected() == true ||
        workspace?.whatsappConnected == true
    val openComplaintsCount = (complaintsState as? UiState.Success)?.data
        ?.count { it.statusEnum() != ComplaintStatus.RESOLVED } ?: 0

    val bottomNavRoutes = listOf(
        FaizRoute.DASHBOARD,
        FaizRoute.BUSINESS_INFO,
        FaizRoute.WHATSAPP,
        FaizRoute.INBOX,
        FaizRoute.COMPLAINTS
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(NavyDeep)) {
        val isWide = maxWidth >= 760.dp

        Scaffold(
            containerColor = NavyDeep,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = NavyVoid,
                        titleContentColor = TextPrimary
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "FAIZ AI",
                                tint = CyanGlow,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "FAIZ AI",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                label = if (waConnected) "متصل" else "غير متصل",
                                active = waConnected,
                                activeColor = EmeraldWhatsApp,
                                inactiveColor = TextMuted
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { currentRoute = FaizRoute.CUSTOMERS },
                            modifier = Modifier.testTag("top_customers_button")
                        ) {
                            Icon(
                                imageVector = if (currentRoute == FaizRoute.CUSTOMERS) Icons.Filled.Group else Icons.Outlined.Group,
                                contentDescription = "قائمة العملاء",
                                tint = if (currentRoute == FaizRoute.CUSTOMERS) CyanGlow else TextPrimary
                            )
                        }
                        IconButton(
                            onClick = { currentRoute = FaizRoute.SETTINGS },
                            modifier = Modifier.testTag("top_settings_button")
                        ) {
                            Icon(
                                imageVector = if (currentRoute == FaizRoute.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = "إعدادات المساعد",
                                tint = if (currentRoute == FaizRoute.SETTINGS) CyanGlow else TextPrimary
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(
                        containerColor = NavyVoid,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        bottomNavRoutes.forEach { route ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentRoute = route },
                                icon = {
                                    if (route == FaizRoute.COMPLAINTS && openComplaintsCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = CrimsonError, contentColor = TextPrimary) {
                                                    Text(openComplaintsCount.coerceAtMost(99).toString())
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
                                    Text(
                                        text = route.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanGlow,
                                    selectedTextColor = CyanGlow,
                                    indicatorColor = CyanGlow.copy(alpha = 0.14f),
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
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(
                        containerColor = NavyVoid,
                        contentColor = TextPrimary,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.size(12.dp))
                        FaizRoute.entries.forEach { route ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentRoute = route },
                                icon = {
                                    if (route == FaizRoute.COMPLAINTS && openComplaintsCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = CrimsonError, contentColor = TextPrimary) {
                                                    Text(openComplaintsCount.coerceAtMost(99).toString())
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
                                label = { Text(route.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanGlow,
                                    selectedTextColor = CyanGlow,
                                    indicatorColor = CyanGlow.copy(alpha = 0.14f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(NavyBorder)
                    )
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedVisibility(visible = banner != null) {
                        banner?.let { b ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (b.isError) MaterialTheme.colorScheme.errorContainer else NavyCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (b.isError) CrimsonError else EmeraldWhatsApp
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
                                        text = b.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (b.isError) MaterialTheme.colorScheme.onErrorContainer else EmeraldWhatsApp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { viewModel.clearBanner() }) {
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
                                onNavigateToComplaints = { currentRoute = FaizRoute.COMPLAINTS }
                            )

                            FaizRoute.BUSINESS_INFO -> BusinessInfoScreen(
                                businessProfileState = businessProfileState,
                                knowledgeItemsState = knowledgeItemsState,
                                aiTestState = aiTestState,
                                isBusy = isBusy,
                                onSaveBusinessProfile = viewModel::saveBusinessProfile,
                                onSaveKnowledgeItem = viewModel::saveKnowledgeItem,
                                onDeleteKnowledgeItem = viewModel::deleteKnowledgeItem,
                                onTestGemini = viewModel::testGeminiWithBusinessInfo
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

                            FaizRoute.INBOX -> InboxScreen(
                                customersState = customersState,
                                whatsAppConfigState = whatsAppConfigState,
                                selectedCustomerId = selectedCustomerId,
                                streamingDraft = streamingDraft,
                                isBusy = isBusy,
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
                                    viewModel.simulateIncomingAndReplyWithGemini(
                                        phoneNumber = phone,
                                        displayName = name,
                                        incomingText = text,
                                        history = history,
                                        sendReplyViaWhatsApp = sendWa
                                    )
                                },
                                onToggleCustomerAi = viewModel::toggleCustomerAiPaused,
                                onEscalateCustomer = viewModel::escalateCustomerToHuman,
                                onUpdateNotes = viewModel::updateCustomerNotes,
                                onDeleteCustomer = viewModel::deleteCustomer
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

                            FaizRoute.CUSTOMERS -> CustomersScreen(
                                customersState = customersState,
                                onOpenConversation = { customer ->
                                    selectedCustomerId = customer.id
                                    currentRoute = FaizRoute.INBOX
                                },
                                onDeleteCustomer = viewModel::deleteCustomer
                            )

                            FaizRoute.SETTINGS -> AssistantSettingsScreen(
                                settingsState = assistantSettingsState,
                                userEmail = userEmail,
                                isBusy = isBusy,
                                onSaveSettings = viewModel::saveAssistantSettings,
                                onSignOut = {
                                    signOut(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

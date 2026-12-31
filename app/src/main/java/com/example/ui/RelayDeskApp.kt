package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.LeadStatus
import com.example.data.RelayDeskRepository
import com.example.engine.ApifyService
import com.example.engine.ContactDiscoveryEngine
import com.example.engine.RelayDeskAiService
import com.example.engine.ZohoMailService
import com.example.security.DEFAULT_VERIFIED_OWNER_EMAIL
import com.example.security.LocalSecretStore
import com.example.security.isAuthorizedOwner
import com.example.security.signOutAccount
import com.example.ui.theme.AccentOption
import com.example.ui.theme.AppFontStyle
import com.example.ui.theme.GradientAppBackdrop
import com.example.ui.theme.LiquidGlassBackdrop
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalGlassSpec
import com.example.ui.theme.LocalGradientSpec
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RelayDeskTheme
import com.example.ui.theme.SurfaceStyle
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
import com.example.ui.theme.resolveGlassSpec
import com.example.ui.theme.resolveGradientSpec
import com.example.viewmodel.BannerMessage
import com.example.viewmodel.RelayDeskViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class NavDestination(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
    NavDestination(R.string.nav_leads, Icons.Filled.Work, Icons.Outlined.WorkOutline, "nav_tab_leads"),
    NavDestination(R.string.nav_mail, Icons.Filled.Mail, Icons.Outlined.MailOutline, "nav_tab_mail"),
    NavDestination(R.string.nav_train, Icons.Filled.Psychology, Icons.Outlined.Psychology, "nav_tab_train"),
    NavDestination(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
)

@Composable
fun RelayDeskApp(
    pendingZohoAuthCode: String?,
    onZohoCodeConsumed: () -> Unit,
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        user == null -> {
            RelayDeskTheme(
                darkTheme = androidx.compose.foundation.isSystemInDarkTheme(),
                accent = AccentOption.INDIGO,
                uiStyle = UiStyle.MATERIAL_EXPRESSIVE,
            ) {
                AuthGateScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
            }
        }
        !user.isAuthorizedOwner(DEFAULT_VERIFIED_OWNER_EMAIL) -> {
            RelayDeskTheme(
                darkTheme = androidx.compose.foundation.isSystemInDarkTheme(),
                accent = AccentOption.INDIGO,
                uiStyle = UiStyle.MATERIAL_EXPRESSIVE,
            ) {
                AccessRestrictedScreen(
                    signedInEmail = user.email,
                    expectedOwnerEmail = DEFAULT_VERIFIED_OWNER_EMAIL,
                    onSwitchAccountDone = { currentUser = Firebase.auth.currentUser },
                )
            }
        }
        else -> {
            val uid = user.uid
            key(uid) {
                AuthenticatedWorkspace(
                    currentUserId = uid,
                    ownerEmail = user.email ?: DEFAULT_VERIFIED_OWNER_EMAIL,
                    pendingZohoAuthCode = pendingZohoAuthCode,
                    onZohoCodeConsumed = onZohoCodeConsumed,
                    onSignedOut = { currentUser = null },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    ownerEmail: String,
    pendingZohoAuthCode: String?,
    onZohoCodeConsumed: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: RelayDeskViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val apify = ApifyService()
                RelayDeskViewModel(
                    appContext = app,
                    repository = RelayDeskRepository(db),
                    secretStore = LocalSecretStore(app),
                    apifyService = apify,
                    contactDiscovery = ContactDiscoveryEngine(apify),
                    zohoMailService = ZohoMailService(),
                    aiService = RelayDeskAiService(),
                    currentUserId = currentUserId,
                )
            }
        }
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val leads by viewModel.leads.collectAsStateWithLifecycle()
    val inboxMessages by viewModel.inboxMessages.collectAsStateWithLifecycle()
    val aiTrainingProfile by viewModel.aiTrainingProfile.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val saveableStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(pendingZohoAuthCode) {
        if (!pendingZohoAuthCode.isNullOrBlank()) {
            viewModel.exchangeZohoAuthCode(pendingZohoAuthCode)
            onZohoCodeConsumed()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(banner) {
        val current = banner ?: return@LaunchedEffect
        val text = when (current) {
            is BannerMessage.Info -> current.text
            is BannerMessage.Success -> current.text
            is BannerMessage.Error -> current.text
        }
        snackbarHostState.showSnackbar(message = text, duration = SnackbarDuration.Short)
        viewModel.dismissBanner()
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var requestedLeadsSection by remember { mutableStateOf<Int?>(null) }
    var leadsSectionRequestVersion by remember { mutableIntStateOf(0) }
    var targetSettingsCategory by remember { mutableStateOf(SettingsCategory.ALL) }
    var settingsRequestVersion by remember { mutableIntStateOf(0) }
    var pendingComposeRequest by remember { mutableStateOf<ComposeEmailRequest?>(null) }
    var pendingOpenMessageId by remember { mutableStateOf<String?>(null) }

    fun openSettingsCategory(category: SettingsCategory) {
        targetSettingsCategory = category
        settingsRequestVersion++
        selectedTab = 4
    }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val readyLeadsCount = remember(leads) { leads.count { it.statusEnum == LeadStatus.READY } }
    val unreadMailCount = remember(inboxMessages) { inboxMessages.count { it.unread } }

    val resolvedThemeMode = ThemeMode.resolve(preferences.themeMode, preferences.darkTheme)
    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (resolvedThemeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val gradientSpec = remember(preferences) { resolveGradientSpec(preferences) }
    val glassSpec = remember(preferences) { resolveGlassSpec(preferences) }

    RelayDeskTheme(
        darkTheme = isDarkTheme,
        accent = AccentOption.fromKey(preferences.accentColor),
        uiStyle = UiStyle.fromKey(preferences.uiStyle),
        dynamicColor = preferences.dynamicColor,
        surfaceStyle = SurfaceStyle.fromKey(preferences.surfaceStyle),
        fontStyle = AppFontStyle.fromKey(preferences.fontStyle),
        fontScale = preferences.fontScale.toFloat(),
        gradientSpec = gradientSpec,
        glassSpec = glassSpec,
    ) {
        val tokens = LocalDesignTokens.current
        val activeGlass = LocalGlassSpec.current
        val hasAtmosphericBackdrop = tokens.isLiquidGlass || activeGlass.enabled || gradientSpec.showsBackdrop
        Box(modifier = Modifier.fillMaxSize()) {
            if ((tokens.isLiquidGlass || activeGlass.enabled) && !gradientSpec.showsBackdrop) {
                LiquidGlassBackdrop(
                    isDark = isDarkTheme,
                    accentColor = MaterialTheme.colorScheme.primary,
                    subtleMode = !tokens.isLiquidGlass,
                )
            }
            if (gradientSpec.showsBackdrop) {
                GradientAppBackdrop(
                    isDark = isDarkTheme,
                    gradientSpec = gradientSpec,
                    baseBackground = MaterialTheme.colorScheme.background,
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    containerColor = if (hasAtmosphericBackdrop) Color.Transparent else MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        // Mail (Tab 2), AI Train (Tab 3), and Settings (Tab 4) render their own integrated headers
                        if (selectedTab == 0 || selectedTab == 1) {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = if (hasAtmosphericBackdrop) Color.Transparent else MaterialTheme.colorScheme.background,
                                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                                ),
                                title = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "RelayDesk",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = "· ${stringResource(NAV_DESTINATIONS[selectedTab].labelRes)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                actions = {
                                    IconButton(
                                        onClick = {
                                            val nextDark = !isDarkTheme
                                            viewModel.updatePreferences {
                                                it.copy(
                                                    darkTheme = nextDark,
                                                    themeMode = if (nextDark) ThemeMode.DARK.key else ThemeMode.LIGHT.key,
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("top_theme_mode_toggle"),
                                    ) {
                                        Icon(
                                            imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                            contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                                        )
                                    }
                                    IconButton(
                                        onClick = { openSettingsCategory(SettingsCategory.AI_STUDIO) },
                                        modifier = Modifier.testTag("top_ai_studio_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Open Multi-AI Studio",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { openSettingsCategory(SettingsCategory.APPEARANCE) },
                                        modifier = Modifier.testTag("top_appearance_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Palette,
                                            contentDescription = "Open Theme & Font Studio",
                                        )
                                    }
                                }
                            )
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            FloatingCapsuleNavigationDock(
                                selectedTab = selectedTab,
                                readyLeadsCount = readyLeadsCount,
                                unreadMailCount = unreadMailCount,
                                trainedRulesCount = aiTrainingProfile.trainedRules.size,
                                onSelectTab = { selectedTab = it },
                            )
                        }
                    },
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(snackbarData = data)
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = if (hasAtmosphericBackdrop) Color.Transparent else MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                            Spacer(Modifier.size(8.dp))
                            NAV_DESTINATIONS.forEachIndexed { index, dest ->
                                val selected = selectedTab == index
                                val badgeCount = when (index) {
                                    1 -> readyLeadsCount
                                    2 -> unreadMailCount
                                    3 -> aiTrainingProfile.trainedRules.size
                                    else -> 0
                                }
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = index },
                                    icon = {
                                        NavIconWithBadge(
                                            icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                            badgeCount = badgeCount,
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.tag),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        saveableStateHolder.SaveableStateProvider(key = selectedTab) {
                            when (selectedTab) {
                                0 -> HomeTabHost(
                                    viewModel = viewModel,
                                    preferences = preferences,
                                    leads = leads,
                                    unreadMailCount = unreadMailCount,
                                    onComposeQuickEmail = {
                                        pendingComposeRequest = ComposeEmailRequest()
                                        selectedTab = 2
                                    },
                                    onOpenRecruiterMessage = { messageId ->
                                        viewModel.selectMailFolder(com.example.data.MailFolder.RECRUITERS)
                                        pendingOpenMessageId = messageId
                                        selectedTab = 2
                                    },
                                    onOpenSettingsCategory = ::openSettingsCategory,
                                    onSelectTab = { selectedTab = it },
                                    onOpenSalaryChart = {
                                        requestedLeadsSection = 5
                                        leadsSectionRequestVersion++
                                        selectedTab = 1
                                    },
                                )
                                1 -> LeadsTabHost(
                                    viewModel = viewModel,
                                    preferences = preferences,
                                    leads = leads,
                                    requestedSection = requestedLeadsSection,
                                    sectionRequestVersion = leadsSectionRequestVersion,
                                    onJumpToScraper = { selectedTab = 0 },
                                )
                                2 -> MailTabHost(
                                    viewModel = viewModel,
                                    preferences = preferences,
                                    leads = leads,
                                    inboxMessages = inboxMessages,
                                    externalComposeRequest = pendingComposeRequest,
                                    onExternalComposeConsumed = { pendingComposeRequest = null },
                                    externalOpenMessageId = pendingOpenMessageId,
                                    onExternalOpenMessageConsumed = { pendingOpenMessageId = null },
                                    onOpenSettingsApiKeys = { openSettingsCategory(SettingsCategory.API_KEYS) },
                                )
                                3 -> TrainerTabHost(
                                    viewModel = viewModel,
                                    preferences = preferences,
                                    aiTrainingProfile = aiTrainingProfile,
                                    onOpenSettingsCategory = ::openSettingsCategory,
                                )
                                else -> SettingsTabHost(
                                    viewModel = viewModel,
                                    ownerEmail = ownerEmail,
                                    preferences = preferences,
                                    targetSettingsCategory = targetSettingsCategory,
                                    settingsRequestVersion = settingsRequestVersion,
                                    onSignOut = {
                                        signOutAccount(credentialManager, scope) {
                                            onSignedOut()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            CoverLetterSheetHost(
                viewModel = viewModel,
                preferences = preferences,
                leads = leads,
                onOpenInMailComposer = { to, subject, body, attach ->
                    viewModel.closeCoverLetterGenerator()
                    pendingComposeRequest = ComposeEmailRequest(
                        to = to,
                        subject = subject,
                        body = body,
                        attachResume = attach,
                    )
                    selectedTab = 2
                },
                onJumpToScraper = { selectedTab = 0 },
            )
        }
    }
}
}

@Composable
private fun HomeTabHost(
    viewModel: RelayDeskViewModel,
    preferences: com.example.data.WorkspacePreferences,
    leads: List<com.example.data.JobLead>,
    unreadMailCount: Int,
    onComposeQuickEmail: () -> Unit,
    onOpenRecruiterMessage: (String) -> Unit,
    onOpenSettingsCategory: (SettingsCategory) -> Unit,
    onSelectTab: (Int) -> Unit,
    onOpenSalaryChart: () -> Unit,
) {
    val secretBundle by viewModel.secretBundle.collectAsStateWithLifecycle()
    val campaigns by viewModel.campaigns.collectAsStateWithLifecycle()
    val campaignForm by viewModel.campaignForm.collectAsStateWithLifecycle()
    val isCampaignRunning by viewModel.isCampaignRunning.collectAsStateWithLifecycle()
    val campaignProgressLabel by viewModel.campaignProgressLabel.collectAsStateWithLifecycle()
    val activeCampaignCursor by viewModel.activeCampaignCursor.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val lastCreditSummary by viewModel.lastCreditSummary.collectAsStateWithLifecycle()
    val queueState by viewModel.queueState.collectAsStateWithLifecycle()
    val firebaseHealth by viewModel.firebaseHealth.collectAsStateWithLifecycle()
    val zohoInboxLiveStatus by viewModel.zohoInboxLiveStatus.collectAsStateWithLifecycle()

    val sentToday = remember(leads) { viewModel.countSentToday(leads) }
    val activeApify = remember(secretBundle.apifyAccounts) {
        secretBundle.apifyAccounts.firstOrNull { it.active && !it.outOfCredits }
            ?: secretBundle.apifyAccounts.firstOrNull { !it.outOfCredits }
    }
    val aiEnginesCount = remember(secretBundle.aiProviders) {
        1 + secretBundle.aiProviders.count { it.enabled && it.apiKey.isNotBlank() }
    }

    OverviewScreen(
        preferences = preferences,
        leads = leads,
        sentToday = sentToday,
        unreadMailCount = unreadMailCount,
        aiEnginesCount = aiEnginesCount,
        firebaseHealth = firebaseHealth,
        form = campaignForm,
        queueState = queueState,
        lastCreditSummary = lastCreditSummary,
        latestCampaign = campaigns.firstOrNull(),
        isCampaignRunning = isCampaignRunning,
        campaignProgressLabel = campaignProgressLabel,
        isAiBusy = isAiBusy,
        activeApifyLabel = activeApify?.label,
        zohoConnected = secretBundle.zohoCredentials.isReadyToSend,
        zohoLiveStatus = zohoInboxLiveStatus,
        activeCampaignCursor = activeCampaignCursor,
        onUpdateForm = viewModel::updateCampaignForm,
        onAutoFillPrompt = viewModel::autoFillCampaignFromPrompt,
        onLaunchCampaign = viewModel::launchCampaign,
        onResetCampaignCursor = viewModel::resetActiveCampaignCursor,
        onToggleQueuePause = viewModel::toggleQueuePauseResume,
        onComposeQuickEmail = onComposeQuickEmail,
        onOpenCoverLetterStudio = { viewModel.openCoverLetterGenerator(null) },
        onSyncReplies = viewModel::syncRepliesAndBounces,
        onToggleZohoAutoPolling = viewModel::toggleZohoAutoPolling,
        onOpenRecruiterMessage = onOpenRecruiterMessage,
        onOpenAiStudio = { onOpenSettingsCategory(SettingsCategory.AI_STUDIO) },
        onOpenAiTrainer = { onSelectTab(3) },
        onOpenApiKeys = { onOpenSettingsCategory(SettingsCategory.API_KEYS) },
        onOpenAppearance = { onOpenSettingsCategory(SettingsCategory.APPEARANCE) },
        onJumpToLeads = { onSelectTab(1) },
        onOpenSalaryChart = onOpenSalaryChart,
        onJumpToMail = { onSelectTab(2) },
    )
}

@Composable
private fun LeadsTabHost(
    viewModel: RelayDeskViewModel,
    preferences: com.example.data.WorkspacePreferences,
    leads: List<com.example.data.JobLead>,
    requestedSection: Int?,
    sectionRequestVersion: Int,
    onJumpToScraper: () -> Unit,
) {
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val queueState by viewModel.queueState.collectAsStateWithLifecycle()
    val campaignForm by viewModel.campaignForm.collectAsStateWithLifecycle()
    val isCampaignRunning by viewModel.isCampaignRunning.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val discoveryProgress by viewModel.discoveryProgress.collectAsStateWithLifecycle()
    val isDiscoveryRunning by viewModel.isDiscoveryRunning.collectAsStateWithLifecycle()
    val pendingResumeLeadIds by viewModel.pendingResumeLeadIds.collectAsStateWithLifecycle()
    val defaultResume = remember(resumes, preferences.defaultResumeId) { viewModel.getDefaultResume() }

    LeadsScreen(
        leads = leads,
        defaultResume = defaultResume,
        queueState = queueState,
        cooldownMinutes = preferences.cooldownMinutes,
        campaignForm = campaignForm,
        isBusy = isCampaignRunning,
        isAiBusy = isAiBusy,
        discoveryProgress = discoveryProgress,
        isDiscoveryRunning = isDiscoveryRunning,
        pendingResumeCount = pendingResumeLeadIds.size,
        onToggleQueuePause = viewModel::toggleQueuePauseResume,
        onLaunchBoardScrape = viewModel::launchQuickBoardScrape,
        onDirectCompanyLookup = viewModel::runDirectCompanyLookup,
        onFindMissingEmails = { retryFailed, refreshExpired, forceRefresh, targetIds ->
            viewModel.findMissingEmailsForExistingLeads(retryFailed, refreshExpired, targetIds, forceRefresh)
        },
        onCancelDiscovery = viewModel::cancelEmailDiscovery,
        onResumeDiscovery = viewModel::resumeEmailDiscovery,
        onRetrySingleLead = viewModel::forceRefreshLeadContact,
        onApproveContact = viewModel::approveLeadContact,
        onRejectContact = viewModel::rejectLeadContact,
        onApproveApplication = viewModel::approveLeadApplication,
        onRejectApplication = viewModel::rejectLeadApplication,
        onReprocessDataset = { viewModel.reprocessLatestDatasetWithoutScraping() },
        onUpdateDiscoveryMode = { mode -> viewModel.updateCampaignForm { it.copy(discoveryMode = mode) } },
        onUpdateManualContact = viewModel::updateLeadManualContact,
        onLoadLatestRun = { viewModel.loadLatestApifyRun() },
        onClearLeads = viewModel::clearAllLeads,
        onUpdateCompanyName = viewModel::updateLeadCompanyName,
        onSkipLead = viewModel::skipLead,
        onToggleManualApplied = viewModel::toggleManualApplied,
        onMoveLeadStage = viewModel::moveLeadToKanbanStage,
        onUpdateLeadStageNotes = viewModel::updateLeadStageNotes,
        onDraftTailoredEmail = viewModel::draftTailoredEmail,
        onOpenCoverLetterStudio = { lead -> viewModel.openCoverLetterGenerator(lead) },
        onSendLeadEmail = viewModel::sendLeadEmailNow,
        onNotifyMessage = viewModel::notifyCsvExportResult,
        requestedSection = requestedSection,
        sectionRequestVersion = sectionRequestVersion,
        onJumpToScraper = onJumpToScraper,
    )
}

@Composable
private fun MailTabHost(
    viewModel: RelayDeskViewModel,
    preferences: com.example.data.WorkspacePreferences,
    leads: List<com.example.data.JobLead>,
    inboxMessages: List<com.example.data.MailMessage>,
    externalComposeRequest: ComposeEmailRequest?,
    onExternalComposeConsumed: () -> Unit,
    externalOpenMessageId: String?,
    onExternalOpenMessageConsumed: () -> Unit,
    onOpenSettingsApiKeys: () -> Unit,
) {
    val secretBundle by viewModel.secretBundle.collectAsStateWithLifecycle()
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val sentMessages by viewModel.sentMessages.collectAsStateWithLifecycle()
    val localDrafts by viewModel.localDrafts.collectAsStateWithLifecycle()
    val activeMailFolder by viewModel.activeMailFolder.collectAsStateWithLifecycle()
    val isMailLoading by viewModel.isMailLoading.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val mailError by viewModel.mailError.collectAsStateWithLifecycle()
    val defaultResume = remember(resumes, preferences.defaultResumeId) { viewModel.getDefaultResume() }

    MailClientScreen(
        zohoCredentials = secretBundle.zohoCredentials,
        activeFolder = activeMailFolder,
        inboxMessages = inboxMessages,
        sentMessages = sentMessages,
        localDrafts = localDrafts,
        leads = leads,
        defaultResume = defaultResume,
        isLoading = isMailLoading,
        isAiBusy = isAiBusy,
        errorMessage = mailError,
        externalComposeRequest = externalComposeRequest,
        onExternalComposeConsumed = onExternalComposeConsumed,
        externalOpenMessageId = externalOpenMessageId,
        onExternalOpenMessageConsumed = onExternalOpenMessageConsumed,
        onSelectFolder = viewModel::selectMailFolder,
        onRefreshAll = viewModel::refreshAllMail,
        onSyncReplies = viewModel::syncRepliesAndBounces,
        onToggleStar = viewModel::toggleStarMessage,
        onToggleReadStatus = viewModel::toggleReadStatus,
        onMarkMessageRead = viewModel::markMessageRead,
        onDeleteMessage = viewModel::deleteMailMessage,
        onLoadBody = viewModel::loadEmailBody,
        onSaveLocalDraft = viewModel::saveLocalDraft,
        onDeleteLocalDraft = viewModel::deleteLocalDraft,
        onAiAssist = viewModel::generateAiMailAssist,
        onSendFullEmail = viewModel::sendFullEmail,
        onOpenSettingsApiKeys = onOpenSettingsApiKeys,
    )
}

@Composable
private fun TrainerTabHost(
    viewModel: RelayDeskViewModel,
    preferences: com.example.data.WorkspacePreferences,
    aiTrainingProfile: com.example.data.AiTrainingProfile,
    onOpenSettingsCategory: (SettingsCategory) -> Unit,
) {
    val secretBundle by viewModel.secretBundle.collectAsStateWithLifecycle()
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val trainerMessages by viewModel.trainerMessages.collectAsStateWithLifecycle()
    val pendingTrainerAttachments by viewModel.pendingTrainerAttachments.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val mcpEndpointUrl by viewModel.mcpEndpointUrl.collectAsStateWithLifecycle()
    val mcpToolsFilter by viewModel.mcpToolsFilter.collectAsStateWithLifecycle()
    val mcpSessionId by viewModel.mcpSessionId.collectAsStateWithLifecycle()
    val mcpAccountLabel by viewModel.mcpAccountLabel.collectAsStateWithLifecycle()
    val mcpTools by viewModel.mcpTools.collectAsStateWithLifecycle()
    val isMcpBusy by viewModel.isMcpBusy.collectAsStateWithLifecycle()
    val mcpOutput by viewModel.mcpOutput.collectAsStateWithLifecycle()
    val mcpLastToolName by viewModel.mcpLastToolName.collectAsStateWithLifecycle()

    val defaultEngineId = remember(secretBundle.aiTaskRouting, secretBundle.aiProviders) {
        secretBundle.aiTaskRouting[com.example.data.AiTaskType.PLAYGROUND_RESEARCH.name]
            ?.takeIf { id ->
                id == com.example.data.BUILT_IN_FIREBASE_AI_ID ||
                    secretBundle.aiProviders.any { it.id == id && it.enabled && it.apiKey.isNotBlank() }
            }
            ?: secretBundle.aiProviders.firstOrNull { it.enabled && it.apiKey.isNotBlank() }?.id
            ?: com.example.data.BUILT_IN_FIREBASE_AI_ID
    }

    AiTrainerScreen(
        trainingProfile = aiTrainingProfile,
        trainerMessages = trainerMessages,
        pendingAttachments = pendingTrainerAttachments,
        preferences = preferences,
        resumes = resumes,
        aiProviders = secretBundle.aiProviders,
        isAiBusy = isAiBusy,
        onSendChatMessage = viewModel::sendTrainerChatMessage,
        onAttachImage = { uri -> viewModel.attachTrainerMedia(uri, isImage = true) },
        onAttachFile = { uri -> viewModel.attachTrainerMedia(uri, isImage = false) },
        onRemoveAttachment = viewModel::removePendingTrainerAttachment,
        onClearChat = viewModel::clearTrainerChat,
        onUpdateTrainingProfile = { transform ->
            viewModel.updateAiTrainingProfile(showSuccessToast = true, transform = transform)
        },
        onAddManualRule = viewModel::addManualTrainedRule,
        onRemoveRule = viewModel::removeTrainedRule,
        onImportResumePdf = viewModel::importResumePdf,
        onSelectPrimaryResume = viewModel::selectPrimaryResume,
        onDeleteResume = viewModel::deleteResume,
        onUpdatePreferences = viewModel::updatePreferences,
        onOpenAiStudioSettings = { onOpenSettingsCategory(SettingsCategory.AI_STUDIO) },
        mcpEndpointUrl = mcpEndpointUrl,
        mcpToolsFilter = mcpToolsFilter,
        mcpSessionId = mcpSessionId,
        mcpAccountLabel = mcpAccountLabel,
        activeApifyCount = remember(secretBundle.apifyAccounts) { secretBundle.apifyAccounts.count { !it.outOfCredits } },
        mcpTools = mcpTools,
        isMcpBusy = isMcpBusy,
        mcpOutput = mcpOutput,
        mcpLastToolName = mcpLastToolName,
        onConnectMcp = viewModel::connectApifyMcp,
        onRunMcpTool = viewModel::runApifyMcpTool,
        onAskAiRunMcp = viewModel::askAiToRunApifyMcp,
        onImportMcpLeads = viewModel::importMcpOutputAsLeads,
        onClearMcpOutput = viewModel::clearMcpOutput,
        onOpenApiKeysSettings = { onOpenSettingsCategory(SettingsCategory.API_KEYS) },
        defaultEngineId = defaultEngineId,
    )
}

@Composable
private fun SettingsTabHost(
    viewModel: RelayDeskViewModel,
    ownerEmail: String,
    preferences: com.example.data.WorkspacePreferences,
    targetSettingsCategory: SettingsCategory,
    settingsRequestVersion: Int,
    onSignOut: () -> Unit,
) {
    val secretBundle by viewModel.secretBundle.collectAsStateWithLifecycle()
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val cloudVaultMeta by viewModel.cloudVaultMeta.collectAsStateWithLifecycle()
    val firebaseHealth by viewModel.firebaseHealth.collectAsStateWithLifecycle()
    val isFirebaseTesting by viewModel.isFirebaseTesting.collectAsStateWithLifecycle()
    val testingAiProviderId by viewModel.testingAiProviderId.collectAsStateWithLifecycle()
    val playgroundOutput by viewModel.playgroundOutput.collectAsStateWithLifecycle()
    val playgroundProviderUsed by viewModel.playgroundProviderUsed.collectAsStateWithLifecycle()
    val fetchedProviderModels by viewModel.fetchedProviderModels.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()
    val testingApifyId by viewModel.testingApifyId.collectAsStateWithLifecycle()
    val isZohoTesting by viewModel.isZohoTesting.collectAsStateWithLifecycle()
    val isVaultBusy by viewModel.isVaultBusy.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val isExtraKeyTesting by viewModel.isExtraKeyTesting.collectAsStateWithLifecycle()

    SettingsScreen(
        ownerEmail = ownerEmail,
        preferences = preferences,
        apifyAccounts = secretBundle.apifyAccounts,
        zohoCredentials = secretBundle.zohoCredentials,
        extraApiKeys = secretBundle.extraApiKeys,
        aiProviders = secretBundle.aiProviders,
        aiTaskRouting = secretBundle.aiTaskRouting,
        firebaseHealth = firebaseHealth,
        isFirebaseTesting = isFirebaseTesting,
        testingAiProviderId = testingAiProviderId,
        playgroundOutput = playgroundOutput,
        playgroundProviderUsed = playgroundProviderUsed,
        fetchedModels = fetchedProviderModels,
        isFetchingModels = isFetchingModels,
        resumes = resumes,
        cloudVaultMeta = cloudVaultMeta,
        testingApifyId = testingApifyId,
        isZohoTesting = isZohoTesting,
        isVaultBusy = isVaultBusy,
        isAiBusy = isAiBusy,
        isExtraKeyTesting = isExtraKeyTesting,
        initialCategory = targetSettingsCategory,
        categoryRequestVersion = settingsRequestVersion,
        showBackButton = false,
        onTestFirebaseConnection = { viewModel.testFirebaseConnection(silent = false) },
        onAddAiProvider = viewModel::addAiProvider,
        onUpdateAiProvider = viewModel::updateAiProvider,
        onFetchModels = viewModel::fetchModelsForProvider,
        onClearFetchedModels = viewModel::clearFetchedProviderModels,
        onToggleAiProvider = viewModel::toggleAiProviderEnabled,
        onTestAiProvider = viewModel::testAiProvider,
        onRemoveAiProvider = viewModel::removeAiProvider,
        onAssignTaskRoute = viewModel::assignAiTaskRoute,
        onUseProviderEverywhere = viewModel::assignAllTasksToProvider,
        onRunPlayground = viewModel::runAiPlaygroundTask,
        onUpdatePreferences = viewModel::updatePreferences,
        onSaveActorIds = viewModel::updateActorIds,
        onAddApifyAccount = viewModel::addApifyAccount,
        onTestApifyAccount = viewModel::testApifyAccount,
        onSetActiveApifyAccount = viewModel::setActiveApifyAccount,
        onRemoveApifyAccount = viewModel::removeApifyAccount,
        onBuildZohoAuthUrl = viewModel::buildZohoAuthorizeUrl,
        onSaveZohoOAuth = viewModel::saveZohoOAuthConfig,
        onExchangeZohoCode = { region, clientId, clientSecret, redirectUri, codeOrUrl ->
            viewModel.exchangeZohoAuthCode(
                rawCodeOrUrl = codeOrUrl,
                overrideRegion = region,
                overrideClientId = clientId,
                overrideClientSecret = clientSecret,
                overrideRedirectUri = redirectUri,
            )
        },
        onSaveZohoSmtpImap = viewModel::saveZohoSmtpImapConfig,
        onTestZohoConnection = viewModel::testZohoConnection,
        onDisconnectZoho = viewModel::disconnectZoho,
        onPurgeZoho = viewModel::purgeZohoCredentials,
        onSaveExtraApiKeys = viewModel::saveExtraApiKeys,
        onClearExtraApiKeys = viewModel::clearExtraApiKeys,
        onTestSerperKey = viewModel::testSerperApiKey,
        onTestWebhook = viewModel::testWebhookEndpoint,
        onImportResumePdf = viewModel::importResumePdf,
        onSelectPrimaryResume = viewModel::selectPrimaryResume,
        onDeleteResume = viewModel::deleteResume,
        onBackupVault = viewModel::backupVaultToCloud,
        onRestoreVault = viewModel::restoreVaultFromCloud,
        onSignOut = onSignOut,
    )
}

@Composable
private fun CoverLetterSheetHost(
    viewModel: RelayDeskViewModel,
    preferences: com.example.data.WorkspacePreferences,
    leads: List<com.example.data.JobLead>,
    onOpenInMailComposer: (String, String, String, Boolean) -> Unit,
    onJumpToScraper: () -> Unit,
) {
    val coverLetterStudioState by viewModel.coverLetterStudioState.collectAsStateWithLifecycle()
    if (!coverLetterStudioState.isOpen) return
    val secretBundle by viewModel.secretBundle.collectAsStateWithLifecycle()
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val defaultResume = remember(resumes, preferences.defaultResumeId) { viewModel.getDefaultResume() }

    CoverLetterStudioSheet(
        state = coverLetterStudioState,
        leads = leads,
        defaultResume = defaultResume,
        zohoConnected = secretBundle.zohoCredentials.isReadyToSend,
        onDismiss = viewModel::closeCoverLetterGenerator,
        onSelectSourceMode = viewModel::setCoverLetterSourceMode,
        onSelectLead = viewModel::selectCoverLetterLead,
        onUpdateCustomJob = viewModel::updateCoverLetterCustomJob,
        onCopyLeadToCustomJd = viewModel::copyLeadToCustomCoverLetterJd,
        onUpdateConfig = viewModel::updateCoverLetterConfig,
        onUpdateDraftText = viewModel::updateCoverLetterDraftText,
        onGenerateWithFirebaseAi = viewModel::generateCoverLetterWithFirebaseAi,
        onSaveDraftToLead = viewModel::saveCoverLetterDraftToLead,
        onOpenInMailComposer = onOpenInMailComposer,
        onSendViaZoho = { viewModel.sendCoverLetterViaZoho() },
        onJumpToScraper = onJumpToScraper,
        onNotifyCopied = { msg -> viewModel.notifyCsvExportResult(true, msg) },
        aiProviders = secretBundle.aiProviders,
        onSelectEngine = viewModel::selectCoverLetterEngine,
    )
}

@Composable
private fun FloatingCapsuleNavigationDock(
    selectedTab: Int,
    readyLeadsCount: Int,
    unreadMailCount: Int,
    trainedRulesCount: Int,
    onSelectTab: (Int) -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary

    val capsuleBaseBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF1E242E).copy(alpha = 0.90f),
                    Color(0xFF11151B).copy(alpha = 0.95f),
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF282B28).copy(alpha = 0.94f),
                    Color(0xFF181A18).copy(alpha = 0.97f),
                )
            )
        }
    }
    val capsuleRimBrush = remember(isDark, primary) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.36f else 0.42f),
                primary.copy(alpha = 0.32f),
                Color.White.copy(alpha = 0.14f),
            )
        )
    }
    val activeAccentDot = Color(0xFFB7E048)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.38f),
                    spotColor = Color.Black.copy(alpha = 0.38f),
                )
                .clip(CircleShape)
                .background(capsuleBaseBrush)
                .border(width = 1.dp, brush = capsuleRimBrush, shape = CircleShape)
                .padding(horizontal = 7.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NAV_DESTINATIONS.forEachIndexed { index, dest ->
                val isSelected = selectedTab == index
                val label = stringResource(dest.labelRes)
                val badgeCount = when (index) {
                    1 -> readyLeadsCount
                    2 -> unreadMailCount
                    3 -> trainedRulesCount
                    else -> 0
                }
                val podBg by animateColorAsState(
                    targetValue = if (isSelected) {
                        Color.White
                    } else {
                        Color.White.copy(alpha = 0.10f)
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "dock_pod_bg",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) {
                        Color(0xFF141614)
                    } else {
                        Color.White.copy(alpha = 0.86f)
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "dock_pod_icon",
                )
                val podScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.0f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                    label = "dock_pod_scale",
                )

                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .minimumInteractiveComponentSize()
                            .graphicsLayer {
                                scaleX = podScale
                                scaleY = podScale
                            }
                            .semantics {
                                contentDescription = label
                                selected = isSelected
                            }
                            .testTag(dest.tag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(podBg)
                                .border(
                                    width = if (isSelected) 1.dp else 0.65.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.08f),
                                    shape = CircleShape,
                                )
                                .clickable(role = Role.Tab) { onSelectTab(index) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = dest.unselectedIcon,
                                contentDescription = label,
                                tint = iconTint,
                                modifier = Modifier.size(23.dp),
                            )
                        }

                        // Signature bright status dot on the selected white circle (or unread count pill/dot)
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-1).dp, y = 1.dp)
                                    .size(if (badgeCount > 0) 16.dp else 10.dp)
                                    .clip(CircleShape)
                                    .background(activeAccentDot)
                                    .border(1.5.dp, Color(0xFF1D1F1D), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (badgeCount > 0) {
                                    Text(
                                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                        ),
                                        color = Color(0xFF111411),
                                        maxLines = 1,
                                    )
                                }
                            }
                        } else if (badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-2).dp, y = 2.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(activeAccentDot)
                                    .border(1.dp, Color(0xFF1D1F1D), CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }

@Composable
private fun NavIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int,
    tint: Color? = null,
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            if (tint != null) {
                Icon(imageVector = icon, contentDescription = contentDescription, tint = tint)
            } else {
                Icon(imageVector = icon, contentDescription = contentDescription)
            }
        }
    } else {
        if (tint != null) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint)
        } else {
            Icon(imageVector = icon, contentDescription = contentDescription)
        }
    }
}

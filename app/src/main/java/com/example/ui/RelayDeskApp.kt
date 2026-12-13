package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.LiquidGlassBackdrop
import com.example.ui.theme.LiquidGlassContainer
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RelayDeskTheme
import com.example.ui.theme.SurfaceStyle
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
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
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val campaigns by viewModel.campaigns.collectAsStateWithLifecycle()
    val cloudVaultMeta by viewModel.cloudVaultMeta.collectAsStateWithLifecycle()
    val secretBundle by viewModel.secretBundle.collectAsStateWithLifecycle()
    val campaignForm by viewModel.campaignForm.collectAsStateWithLifecycle()
    val isCampaignRunning by viewModel.isCampaignRunning.collectAsStateWithLifecycle()
    val campaignProgressLabel by viewModel.campaignProgressLabel.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val lastCreditSummary by viewModel.lastCreditSummary.collectAsStateWithLifecycle()
    val queueState by viewModel.queueState.collectAsStateWithLifecycle()
    val inboxMessages by viewModel.inboxMessages.collectAsStateWithLifecycle()
    val sentMessages by viewModel.sentMessages.collectAsStateWithLifecycle()
    val localDrafts by viewModel.localDrafts.collectAsStateWithLifecycle()
    val activeMailFolder by viewModel.activeMailFolder.collectAsStateWithLifecycle()
    val isMailLoading by viewModel.isMailLoading.collectAsStateWithLifecycle()
    val mailError by viewModel.mailError.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val testingApifyId by viewModel.testingApifyId.collectAsStateWithLifecycle()
    val isZohoTesting by viewModel.isZohoTesting.collectAsStateWithLifecycle()
    val isVaultBusy by viewModel.isVaultBusy.collectAsStateWithLifecycle()
    val isExtraKeyTesting by viewModel.isExtraKeyTesting.collectAsStateWithLifecycle()
    val firebaseHealth by viewModel.firebaseHealth.collectAsStateWithLifecycle()
    val isFirebaseTesting by viewModel.isFirebaseTesting.collectAsStateWithLifecycle()
    val testingAiProviderId by viewModel.testingAiProviderId.collectAsStateWithLifecycle()
    val playgroundOutput by viewModel.playgroundOutput.collectAsStateWithLifecycle()
    val playgroundProviderUsed by viewModel.playgroundProviderUsed.collectAsStateWithLifecycle()
    val aiTrainingProfile by viewModel.aiTrainingProfile.collectAsStateWithLifecycle()
    val trainerMessages by viewModel.trainerMessages.collectAsStateWithLifecycle()
    val pendingTrainerAttachments by viewModel.pendingTrainerAttachments.collectAsStateWithLifecycle()
    val mcpEndpointUrl by viewModel.mcpEndpointUrl.collectAsStateWithLifecycle()
    val mcpToolsFilter by viewModel.mcpToolsFilter.collectAsStateWithLifecycle()
    val mcpSessionId by viewModel.mcpSessionId.collectAsStateWithLifecycle()
    val mcpAccountLabel by viewModel.mcpAccountLabel.collectAsStateWithLifecycle()
    val mcpTools by viewModel.mcpTools.collectAsStateWithLifecycle()
    val isMcpBusy by viewModel.isMcpBusy.collectAsStateWithLifecycle()
    val mcpOutput by viewModel.mcpOutput.collectAsStateWithLifecycle()
    val mcpLastToolName by viewModel.mcpLastToolName.collectAsStateWithLifecycle()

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
    var targetSettingsCategory by remember { mutableStateOf(SettingsCategory.ALL) }
    var settingsRequestVersion by remember { mutableIntStateOf(0) }
    var pendingComposeRequest by remember { mutableStateOf<ComposeEmailRequest?>(null) }

    fun openSettingsCategory(category: SettingsCategory) {
        targetSettingsCategory = category
        settingsRequestVersion++
        selectedTab = 4
    }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val activeApify = secretBundle.apifyAccounts.firstOrNull { it.active && !it.outOfCredits }
        ?: secretBundle.apifyAccounts.firstOrNull { !it.outOfCredits }
    val zohoReady = secretBundle.zohoCredentials.isReadyToSend
    val defaultResume = remember(resumes, preferences.defaultResumeId) { viewModel.getDefaultResume() }
    val readyLeadsCount = remember(leads) { leads.count { it.statusEnum == LeadStatus.READY } }
    val unreadMailCount = remember(inboxMessages) { inboxMessages.count { it.unread } }
    val aiEnginesCount = remember(secretBundle.aiProviders) {
        1 + secretBundle.aiProviders.count { it.enabled && it.apiKey.isNotBlank() }
    }

    val resolvedThemeMode = ThemeMode.resolve(preferences.themeMode, preferences.darkTheme)
    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (resolvedThemeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    RelayDeskTheme(
        darkTheme = isDarkTheme,
        accent = AccentOption.fromKey(preferences.accentColor),
        uiStyle = UiStyle.fromKey(preferences.uiStyle),
        dynamicColor = preferences.dynamicColor,
        surfaceStyle = SurfaceStyle.fromKey(preferences.surfaceStyle),
        fontStyle = AppFontStyle.fromKey(preferences.fontStyle),
        fontScale = preferences.fontScale.toFloat(),
    ) {
        val tokens = LocalDesignTokens.current
        Box(modifier = Modifier.fillMaxSize()) {
            if (tokens.isLiquidGlass) {
                LiquidGlassBackdrop(
                    isDark = isDarkTheme,
                    accentColor = MaterialTheme.colorScheme.primary,
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 700.dp

                Scaffold(
                    containerColor = if (tokens.isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        // Mail (Tab 2), AI Train (Tab 3), and Settings (Tab 4) render their own integrated headers
                        if (selectedTab == 0 || selectedTab == 1) {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = if (tokens.isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.background,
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
                            if (tokens.isLiquidGlass) {
                                LiquidGlassNavigationDock(
                                    selectedTab = selectedTab,
                                    readyLeadsCount = readyLeadsCount,
                                    unreadMailCount = unreadMailCount,
                                    trainedRulesCount = aiTrainingProfile.trainedRules.size,
                                    onSelectTab = { selectedTab = it },
                                )
                            } else {
                                Column {
                                    if (tokens.navBarTopBorder) {
                                        HorizontalDivider(
                                            thickness = tokens.cardBorderWidth.coerceAtLeast(0.5.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                        )
                                    }
                                    NavigationBar(
                                        containerColor = if (tokens.useTonalCards) {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        tonalElevation = 0.dp,
                                    ) {
                                        NAV_DESTINATIONS.forEachIndexed { index, dest ->
                                            val selected = selectedTab == index
                                            val badgeCount = when (index) {
                                                1 -> readyLeadsCount
                                                2 -> unreadMailCount
                                                3 -> aiTrainingProfile.trainedRules.size
                                                else -> 0
                                            }
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { selectedTab = index },
                                                colors = NavigationBarItemDefaults.colors(
                                                    indicatorColor = if (tokens.style == UiStyle.CUPERTINO_MINIMAL || tokens.style == UiStyle.NOTHING_MONO) {
                                                        Color.Transparent
                                                    } else {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    },
                                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                                ),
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
                            }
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
                                containerColor = if (tokens.isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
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
                        when (selectedTab) {
                            0 -> OverviewScreen(
                                preferences = preferences,
                                leads = leads,
                                sentToday = viewModel.countSentToday(leads),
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
                                zohoConnected = zohoReady,
                                onUpdateForm = viewModel::updateCampaignForm,
                                onAutoFillPrompt = viewModel::autoFillCampaignFromPrompt,
                                onLaunchCampaign = viewModel::launchCampaign,
                                onToggleQueuePause = viewModel::toggleQueuePauseResume,
                                onComposeQuickEmail = {
                                    pendingComposeRequest = ComposeEmailRequest()
                                    selectedTab = 2
                                },
                                onSyncReplies = viewModel::syncRepliesAndBounces,
                                onOpenAiStudio = { openSettingsCategory(SettingsCategory.AI_STUDIO) },
                                onOpenAiTrainer = { selectedTab = 3 },
                                onOpenApiKeys = { openSettingsCategory(SettingsCategory.API_KEYS) },
                                onOpenAppearance = { openSettingsCategory(SettingsCategory.APPEARANCE) },
                                onJumpToLeads = { selectedTab = 1 },
                                onJumpToMail = { selectedTab = 2 },
                            )
                            1 -> LeadsScreen(
                                leads = leads,
                                defaultResume = defaultResume,
                                queueState = queueState,
                                cooldownMinutes = preferences.cooldownMinutes,
                                campaignForm = campaignForm,
                                isBusy = isCampaignRunning,
                                isAiBusy = isAiBusy,
                                onToggleQueuePause = viewModel::toggleQueuePauseResume,
                                onLaunchBoardScrape = viewModel::launchQuickBoardScrape,
                                onDirectCompanyLookup = viewModel::runDirectCompanyLookup,
                                onFindMissingEmails = viewModel::findMissingEmailsForExistingLeads,
                                onLoadLatestRun = { viewModel.loadLatestApifyRun() },
                                onClearLeads = viewModel::clearAllLeads,
                                onUpdateCompanyName = viewModel::updateLeadCompanyName,
                                onSkipLead = viewModel::skipLead,
                                onToggleManualApplied = viewModel::toggleManualApplied,
                                onDraftTailoredEmail = viewModel::draftTailoredEmail,
                                onSendLeadEmail = viewModel::sendLeadEmailNow,
                            )
                            2 -> MailClientScreen(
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
                                externalComposeRequest = pendingComposeRequest,
                                onExternalComposeConsumed = { pendingComposeRequest = null },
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
                                onOpenSettingsApiKeys = { openSettingsCategory(SettingsCategory.API_KEYS) },
                            )
                            3 -> AiTrainerScreen(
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
                                onOpenAiStudioSettings = { openSettingsCategory(SettingsCategory.AI_STUDIO) },
                                mcpEndpointUrl = mcpEndpointUrl,
                                mcpToolsFilter = mcpToolsFilter,
                                mcpSessionId = mcpSessionId,
                                mcpAccountLabel = mcpAccountLabel,
                                activeApifyCount = secretBundle.apifyAccounts.count { !it.outOfCredits },
                                mcpTools = mcpTools,
                                isMcpBusy = isMcpBusy,
                                mcpOutput = mcpOutput,
                                mcpLastToolName = mcpLastToolName,
                                onConnectMcp = viewModel::connectApifyMcp,
                                onRunMcpTool = viewModel::runApifyMcpTool,
                                onAskAiRunMcp = viewModel::askAiToRunApifyMcp,
                                onImportMcpLeads = viewModel::importMcpOutputAsLeads,
                                onClearMcpOutput = viewModel::clearMcpOutput,
                                onOpenApiKeysSettings = { openSettingsCategory(SettingsCategory.API_KEYS) },
                            )
                            else -> SettingsScreen(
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
                                onToggleAiProvider = viewModel::toggleAiProviderEnabled,
                                onTestAiProvider = viewModel::testAiProvider,
                                onRemoveAiProvider = viewModel::removeAiProvider,
                                onAssignTaskRoute = viewModel::assignAiTaskRoute,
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
    }
}
}

@Composable
private fun LiquidGlassNavigationDock(
    selectedTab: Int,
    readyLeadsCount: Int,
    unreadMailCount: Int,
    trainedRulesCount: Int,
    onSelectTab: (Int) -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassContainer(
            shape = RoundedCornerShape(32.dp),
            isDark = isDark,
            elevationShadow = if (isDark) 14.dp else 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NAV_DESTINATIONS.forEachIndexed { index, dest ->
                    val selected = selectedTab == index
                    val badgeCount = when (index) {
                        1 -> readyLeadsCount
                        2 -> unreadMailCount
                        3 -> trainedRulesCount
                        else -> 0
                    }
                    val activePillBrush = if (isDark) {
                        Brush.verticalGradient(
                            listOf(
                                primary.copy(alpha = 0.34f),
                                primary.copy(alpha = 0.16f),
                            ),
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.88f),
                                primary.copy(alpha = 0.14f),
                            ),
                        )
                    }
                    val activeBorder = if (isDark) {
                        Color.White.copy(alpha = 0.30f)
                    } else {
                        Color.White.copy(alpha = 0.96f)
                    }
                    val contentColor = if (selected) {
                        primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 54.dp)
                            .clip(CircleShape)
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(activePillBrush)
                                        .border(1.dp, activeBorder, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelectTab(index) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag(dest.tag),
                    ) {
                        NavIconWithBadge(
                            icon = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = stringResource(dest.labelRes),
                            badgeCount = badgeCount,
                            tint = contentColor,
                        )
                        Text(
                            text = stringResource(dest.labelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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

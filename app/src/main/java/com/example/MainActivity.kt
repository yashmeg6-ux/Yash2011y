package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.app.configureAppCheck
import com.example.core.auth.attemptAutoSignIn
import com.example.core.auth.authStateFlow
import com.example.core.auth.signOutUser
import com.example.core.data.FirestoreRepository
import com.example.core.data.UiState
import com.example.core.deriv.DerivWebSocketClient
import com.example.core.i18n.AppStrings
import com.example.core.i18n.LocalPreferences
import com.example.core.i18n.PreferencesStore
import com.example.core.notifications.SignalNotificationHelper
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.TerminalCard
import com.example.ui.navigation.AppRoutes
import com.example.ui.screens.ActiveTradesMonitorScreen
import com.example.ui.screens.AdminLoginScreen
import com.example.ui.screens.AiSignalsScreen
import com.example.ui.screens.AllMarketScannerScreen
import com.example.ui.screens.BacktestingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DemoTradingScreen
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.screens.LiveChartsScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PerformanceTrackerScreen
import com.example.ui.screens.RegistrationScreen
import com.example.ui.screens.RiskManagementScreen
import com.example.ui.screens.ScreenshotScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignalHistoryScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SuperAdminDashboardScreen
import com.example.ui.screens.UserManagementScreen
import com.example.ui.theme.CardSurface
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SellRed
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TradingScannerTheme
import com.example.viewmodel.TradingViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check wiring with launch intent BEFORE UI/ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display & notification channel
        enableEdgeToEdge()
        SignalNotificationHelper.ensureChannel(this)

        // STEP 3: Render institutional terminal UI
        setContent {
            TradingScannerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianBlack) {
                    TradingScannerRoot()
                }
            }
        }
    }
}

@Composable
private fun TradingScannerRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsStore = remember(context) { PreferencesStore(context.applicationContext) }
    val localPrefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = LocalPreferences())
    val strings = remember(localPrefs.language) { AppStrings(localPrefs.language) }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var showSplash by remember { mutableStateOf(true) }
    var showRegister by remember { mutableStateOf(false) }

    if (showSplash) {
        SplashScreen(
            strings = strings,
            onFinished = {
                showSplash = false
                if (auth.currentUser == null) {
                    attemptAutoSignIn(
                        context = context,
                        credentialManager = CredentialManager.create(context),
                        scope = scope,
                        onAuthSuccess = {},
                        onUnauthenticated = {}
                    )
                }
            }
        )
        return
    }

    val user = currentUser
    if (user == null) {
        if (showRegister) {
            RegistrationScreen(
                strings = strings,
                currentLanguage = localPrefs.language,
                onLanguageChange = { lang -> scope.launch { prefsStore.setLanguage(lang) } },
                onInitialRiskSelected = { bal ->
                    scope.launch {
                        prefsStore.setRiskDefaults(
                            balance = bal,
                            riskPercent = localPrefs.riskPercent,
                            maxDailyLossPercent = localPrefs.maxDailyLossPercent
                        )
                    }
                },
                onAuthSuccess = { showRegister = false },
                onBackToLogin = { showRegister = false }
            )
        } else {
            LoginScreen(
                strings = strings,
                currentLanguage = localPrefs.language,
                onLanguageChange = { lang -> scope.launch { prefsStore.setLanguage(lang) } },
                onAuthSuccess = {},
                onNavigateToRegister = { showRegister = true }
            )
        }
    } else {
        key(user.uid) {
            val viewModel: TradingViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) as Application
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        TradingViewModel(
                            appContext = app,
                            repository = FirestoreRepository(db, Firebase.auth),
                            prefsStore = PreferencesStore(app),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            AuthenticatedTerminalShell(
                viewModel = viewModel,
                userEmail = user.email.orEmpty(),
                strings = strings,
                onSignOut = {
                    val cm = CredentialManager.create(context)
                    signOutUser(cm, scope)
                }
            )
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun AuthenticatedTerminalShell(
    viewModel: TradingViewModel,
    userEmail: String,
    strings: AppStrings,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: AppRoutes.DASHBOARD
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val apiLatencyMs by viewModel.apiLatencyMs.collectAsStateWithLifecycle()
    val lastHeartbeatMs by viewModel.lastHeartbeatMs.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val markets by viewModel.markets.collectAsStateWithLifecycle()
    val candlesMap by viewModel.candlesMap.collectAsStateWithLifecycle()
    val selectedSymbol by viewModel.selectedSymbol.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val liveScans by viewModel.liveScans.collectAsStateWithLifecycle()
    val liveMarketPrices by viewModel.liveMarketPrices.collectAsStateWithLifecycle()
    val rankedOpportunities by viewModel.rankedOpportunities.collectAsStateWithLifecycle()
    val bestTrade by viewModel.bestTrade.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val lastScanMs by viewModel.lastScanMs.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val signalsState by viewModel.signalsState.collectAsStateWithLifecycle()
    val demoTradesState by viewModel.demoTradesState.collectAsStateWithLifecycle()
    val performanceStats by viewModel.performanceStats.collectAsStateWithLifecycle()
    val backtestState by viewModel.backtestState.collectAsStateWithLifecycle()
    val screenshotHistoryState by viewModel.screenshotHistoryState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val globalConfigState by viewModel.globalConfigState.collectAsStateWithLifecycle()

    val selectedBitmap by viewModel.selectedBitmap.collectAsStateWithLifecycle()
    val screenshotAiState by viewModel.screenshotAiState.collectAsStateWithLifecycle()

    val adminUsersState by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminSignalsState by viewModel.adminSignals.collectAsStateWithLifecycle()
    val adminAuditLogsState by viewModel.adminAuditLogs.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val signals = (signalsState as? UiState.Success)?.data.orEmpty()
    val demoTrades = (demoTradesState as? UiState.Success)?.data.orEmpty()
    val activeSignalsCount = signals.count { it.statusEnum.isActionableActive }
    val screenshotHistory = (screenshotHistoryState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = notifications.count { !it.read }
    val globalConfig = (globalConfigState as? UiState.Success)?.data

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    // Enforce admin-deactivated account lockout
    if (profile != null && !profile.active) {
        Box(
            modifier = Modifier.fillMaxSize().background(ObsidianBlack).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            TerminalCard(goldBorder = true) {
                Text(strings.accountDisabledTitle, style = MaterialTheme.typography.headlineMedium, color = SellRed)
                Spacer(Modifier.height(8.dp))
                Text(strings.accountDisabledBody, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(16.dp))
                GoldPrimaryButton(text = strings.signOut, onClick = onSignOut)
            }
        }
        return
    }

    val tabs = remember(strings) {
        listOf(
            NavTab(AppRoutes.DASHBOARD, strings.navDashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
            NavTab(AppRoutes.LIVE_CHARTS, strings.navCharts, Icons.Filled.ShowChart, Icons.Outlined.ShowChart),
            NavTab(AppRoutes.ALL_MARKET_SCANNER, strings.navScanner, Icons.Filled.Radar, Icons.Outlined.Radar),
            NavTab(AppRoutes.AI_SIGNALS, strings.navSignals, Icons.Filled.TrackChanges, Icons.Outlined.TrackChanges),
            NavTab(AppRoutes.SETTINGS, strings.navMore, Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    val showChrome = currentRoute in tabs.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        val useRail = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && showChrome) {
                NavigationRail(
                    containerColor = MidnightNavy,
                    contentColor = GoldBright,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(AppRoutes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = GoldBright,
                                selectedTextColor = GoldBright,
                                indicatorColor = GoldContainer,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }

            Scaffold(
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = CardSurface,
                            contentColor = GoldBright
                        )
                    }
                },
                bottomBar = {
                    if (!useRail && showChrome) {
                        NavigationBar(
                            containerColor = MidnightNavy,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(AppRoutes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                    label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = GoldBright,
                                        selectedTextColor = GoldBright,
                                        indicatorColor = GoldContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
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
                    NavHost(
                        navController = navController,
                        startDestination = AppRoutes.DASHBOARD,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(AppRoutes.DASHBOARD) {
                            DashboardScreen(
                                strings = strings,
                                connectionStatus = connectionStatus,
                                markets = markets,
                                liveScans = liveScans,
                                signals = signals,
                                bestTrade = bestTrade,
                                unreadAlertsCount = unreadCount,
                                isScanning = isScanning,
                                autoScanEnabled = preferences.autoScanEnabled,
                                lastScanMs = lastScanMs,
                                balance = profile?.accountBalance ?: preferences.accountBalance,
                                maxDailyLossPercent = profile?.maxDailyLossPercent ?: preferences.maxDailyLossPercent,
                                isVerifiedAdmin = viewModel.isVerifiedAdmin,
                                onScanNow = { viewModel.runAllMarketScan(manual = true) },
                                onSelectMarket = { viewModel.selectChartMarket(it) },
                                onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } },
                                rankedOpportunities = rankedOpportunities,
                                performanceStats = performanceStats,
                                liveMarketPrices = liveMarketPrices
                            )
                        }

                        composable(AppRoutes.LIVE_CHARTS) {
                            val key = DerivWebSocketClient.candleKey(selectedSymbol, selectedTimeframe)
                            LiveChartsScreen(
                                strings = strings,
                                connectionStatus = connectionStatus,
                                markets = markets,
                                selectedSymbol = selectedSymbol,
                                selectedTimeframe = selectedTimeframe,
                                candles = candlesMap[key].orEmpty(),
                                activeScan = liveScans[selectedSymbol],
                                onSelectMarket = { viewModel.selectChartMarket(it) },
                                onSelectTimeframe = { viewModel.selectChartTimeframe(it) }
                            )
                        }

                        composable(AppRoutes.AI_SIGNALS) {
                            AiSignalsScreen(
                                strings = strings,
                                connectionStatus = connectionStatus,
                                signals = signals,
                                liveScans = liveScans,
                                onSelectChart = { sym ->
                                    viewModel.selectChartMarket(sym)
                                    navController.navigate(AppRoutes.LIVE_CHARTS) { launchSingleTop = true }
                                },
                                onInvalidate = { viewModel.invalidateSignal(it) }
                            )
                        }

                        composable(AppRoutes.ALL_MARKET_SCANNER) {
                            AllMarketScannerScreen(
                                strings = strings,
                                connectionStatus = connectionStatus,
                                diagnostics = diagnostics,
                                markets = markets,
                                liveScans = liveScans,
                                isScanning = isScanning,
                                autoScanEnabled = preferences.autoScanEnabled,
                                scanIntervalSeconds = preferences.scanIntervalSeconds,
                                lastScanMs = lastScanMs,
                                onScanNow = { viewModel.runAllMarketScan(manual = true) },
                                onReconnect = { viewModel.reconnectDeriv() },
                                onToggleAutoScan = { viewModel.setAutoScanEnabled(it) },
                                onChangeInterval = { viewModel.setScanInterval(it) },
                                onToggleMarketEnabled = { sym, en -> viewModel.toggleMarketEnabled(sym, en) },
                                onSelectChart = { sym ->
                                    viewModel.selectChartMarket(sym)
                                    navController.navigate(AppRoutes.LIVE_CHARTS) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(AppRoutes.SCREENSHOT_SCANNER) {
                            ScreenshotScannerScreen(
                                strings = strings,
                                selectedBitmap = selectedBitmap,
                                aiState = screenshotAiState,
                                history = screenshotHistory,
                                onImagePicked = { viewModel.onScreenshotPicked(it) },
                                onAnalyzeClicked = { viewModel.analyzeSelectedScreenshot() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.ACTIVE_TRADES) {
                            ActiveTradesMonitorScreen(
                                strings = strings,
                                connectionStatus = connectionStatus,
                                signals = signals,
                                markets = markets,
                                onSelectChart = { sym ->
                                    viewModel.selectChartMarket(sym)
                                    navController.navigate(AppRoutes.LIVE_CHARTS) { launchSingleTop = true }
                                },
                                onInvalidate = { viewModel.invalidateSignal(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.SIGNAL_HISTORY) {
                            SignalHistoryScreen(
                                strings = strings,
                                signals = signals,
                                onSelectChart = { sym ->
                                    viewModel.selectChartMarket(sym)
                                    navController.navigate(AppRoutes.LIVE_CHARTS) { launchSingleTop = true }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.PERFORMANCE) {
                            PerformanceTrackerScreen(
                                strings = strings,
                                stats = performanceStats,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.BACKTESTING) {
                            BacktestingScreen(
                                strings = strings,
                                markets = markets,
                                backtestState = backtestState,
                                onRunBacktest = { sym, tf, spread, slip ->
                                    viewModel.runBacktest(sym, tf, spread, slip)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.DEMO_TRADING) {
                            DemoTradingScreen(
                                strings = strings,
                                connectionStatus = connectionStatus,
                                markets = markets,
                                demoTrades = demoTrades,
                                onOpenDemoTrade = { m, dir, lot, sl, tp ->
                                    viewModel.openDemoTrade(m, dir, lot, sl, tp)
                                },
                                onCloseDemoTrade = { trade -> viewModel.closeDemoTrade(trade) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.RISK_MANAGEMENT) {
                            RiskManagementScreen(
                                strings = strings,
                                markets = markets,
                                activeSignalsCount = activeSignalsCount,
                                initialBalance = profile?.accountBalance ?: preferences.accountBalance,
                                initialRiskPercent = profile?.riskPercent ?: preferences.riskPercent,
                                initialMaxDailyLossPercent = profile?.maxDailyLossPercent ?: preferences.maxDailyLossPercent,
                                onSaveRiskProfile = { bal, risk, daily ->
                                    viewModel.saveRiskProfile(bal, risk, daily)
                                },
                                onBack = { navController.popBackStack() },
                                liveScans = liveScans
                            )
                        }

                        composable(AppRoutes.NOTIFICATIONS) {
                            NotificationsScreen(
                                strings = strings,
                                notifications = notifications,
                                preferences = preferences,
                                onTogglePreferences = { bs, w, tp ->
                                    viewModel.setNotificationToggles(bs, w, tp)
                                },
                                onUpdateSmartAlerts = { s, v, q, qs, qe, th ->
                                    viewModel.setSmartAlertSettings(s, v, q, qs, qe, th)
                                },
                                onMarkRead = { viewModel.markNotificationRead(it) },
                                onMarkAllRead = { viewModel.markAllNotificationsRead(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.SETTINGS) {
                            SettingsScreen(
                                strings = strings,
                                userEmail = userEmail,
                                currentLanguage = preferences.language,
                                connectionStatus = connectionStatus,
                                onReconnectDeriv = { viewModel.reconnectDeriv() },
                                onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } },
                                onSignOut = onSignOut
                            )
                        }

                        composable(AppRoutes.LANGUAGE_SELECTION) {
                            LanguageSelectionScreen(
                                strings = strings,
                                currentLanguage = preferences.language,
                                onSelectLanguage = { viewModel.setLanguage(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.ADMIN_LOGIN) {
                            AdminLoginScreen(
                                strings = strings,
                                userEmail = userEmail,
                                isVerifiedAdmin = viewModel.isVerifiedAdmin,
                                onOpenAdminDashboard = {
                                    navController.navigate(AppRoutes.SUPER_ADMIN_DASHBOARD) { launchSingleTop = true }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.SUPER_ADMIN_DASHBOARD) {
                            SuperAdminDashboardScreen(
                                strings = strings,
                                isVerifiedAdmin = viewModel.isVerifiedAdmin,
                                connectionStatus = connectionStatus,
                                apiLatencyMs = apiLatencyMs,
                                lastHeartbeatMs = lastHeartbeatMs,
                                markets = markets,
                                globalConfig = globalConfig,
                                usersState = adminUsersState,
                                signalsState = adminSignalsState,
                                auditLogsState = adminAuditLogsState,
                                onStartAdminMonitoring = { viewModel.startAdminMonitoring() },
                                onToggleMarket = { m, en -> viewModel.adminToggleMarket(m, en) },
                                onSaveGlobalConfig = { i, c, a, m -> viewModel.adminSaveGlobalConfig(i, c, a, m) },
                                onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AppRoutes.USER_MANAGEMENT) {
                            UserManagementScreen(
                                strings = strings,
                                isVerifiedAdmin = viewModel.isVerifiedAdmin,
                                usersState = adminUsersState,
                                onToggleUserActive = { uid, active -> viewModel.adminToggleUserActive(uid, active) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

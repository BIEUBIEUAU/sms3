package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SmsAiAssistantTheme
import com.example.ui.viewmodel.MainViewModel

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Tổng quan", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_tab_dashboard"),
    HISTORY("Lịch sử", Icons.Filled.History, Icons.Outlined.History, "nav_tab_history"),
    SETTINGS("Cài đặt", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
    GUIDE("Hướng dẫn", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_tab_guide")
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext, (application as SmsAiApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)
        viewModel.refreshDeviceState()

        setContent {
            SmsAiAssistantTheme {
                SmsAiAssistantApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDeviceState()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.onSharedSmsReceived(sharedText)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsAiAssistantApp(viewModel: MainViewModel) {
    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    val summary by viewModel.summaryState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val composer by viewModel.composer.collectAsStateWithLifecycle()
    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val testingKeyId by viewModel.testingKeyId.collectAsStateWithLifecycle()
    val feedbackEvent by viewModel.feedbackEvent.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackEvent) {
        feedbackEvent?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "SMS AI Assistant",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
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
                    .imePadding()
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        Spacer(modifier = Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Crossfade(
                        targetState = currentTab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 760.dp),
                        label = "tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                uiState = summary,
                                composerState = composer,
                                recentHistory = allHistory,
                                isSenderAllowed = viewModel::isSenderAllowed,
                                onToggleEnabled = viewModel::setAssistantEnabled,
                                onPermissionsUpdated = viewModel::refreshDeviceState,
                                onSenderChange = viewModel::updateComposerSender,
                                onMessageChange = viewModel::updateComposerMessage,
                                onPickAllowedSender = viewModel::pickAllowedSenderForComposer,
                                onProcessClick = { viewModel.processComposerMessage() },
                                onSendAutoSmsClick = viewModel::sendComposerReplyAutomatically,
                                onClearComposer = viewModel::clearComposer,
                                onMarkOpenedSms = viewModel::markHistoryOpenedSms,
                                onNavigateToSettings = { currentTab = AppTab.SETTINGS },
                                onNavigateToHistory = { currentTab = AppTab.HISTORY }
                            )

                            AppTab.HISTORY -> HistoryScreen(
                                items = filteredHistory,
                                searchQuery = searchQuery,
                                selectedFilter = selectedFilter,
                                maxReplyChars = settings.maxReplyChars,
                                onSearchChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::updateFilter,
                                onRetryEntry = viewModel::retryHistoryEntry,
                                onMarkOpenedSms = viewModel::markHistoryOpenedSms,
                                onDeleteEntry = viewModel::deleteHistoryEntry,
                                onClearAll = viewModel::clearAllHistory
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                activeSims = summary.activeSims,
                                isTestingConnection = isTesting,
                                testingKeyId = testingKeyId,
                                onToggleEnabled = viewModel::setAssistantEnabled,
                                onToggleAutoReplySms = viewModel::setAutoReplySmsEnabled,
                                onAddApiKey = viewModel::addApiKey,
                                onUpdateApiKey = viewModel::updateApiKey,
                                onRemoveApiKey = viewModel::removeApiKey,
                                onToggleApiKeyEnabled = viewModel::setApiKeyEnabled,
                                onMoveApiKey = viewModel::moveApiKey,
                                onResetApiCooldowns = viewModel::resetAllApiKeyCooldowns,
                                onTestSingleKey = viewModel::testSingleApiKey,
                                onTestAllKeys = viewModel::testAllApiKeys,
                                onSelectModel = viewModel::setGroqModel,
                                onToggleFallbackModel = viewModel::setFallbackModelEnabled,
                                onSelectReceiveSim = viewModel::setReceiveSimSlot,
                                onSelectSendSim = viewModel::setSendSimSlot,
                                onMaxCharsChange = viewModel::setMaxReplyChars,
                                onToggleStripAccents = viewModel::setStripVietnameseAccents,
                                onCooldownChange = viewModel::setLoopCooldownSeconds,
                                onToggleMemory = viewModel::setConversationMemoryEnabled,
                                onClearMemory = viewModel::clearConversationMemory,
                                onToggleRemoteCommands = viewModel::setRemoteCommandsEnabled,
                                onToggleBatteryAlert = viewModel::setBatteryAlertEnabled,
                                onToggleBootAutoStart = viewModel::setBootAutoStartEnabled,
                                onAddAllowedNumber = viewModel::addAllowedNumber,
                                onRemoveAllowedNumber = viewModel::removeAllowedNumber,
                                onToggleNotifications = viewModel::setNotificationsEnabled
                            )

                            AppTab.GUIDE -> GuideScreen()
                        }
                    }
                }
            }
        }
    }
}

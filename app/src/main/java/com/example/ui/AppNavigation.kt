package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.WindowSecurityController
import com.example.call.CallActionType
import com.example.call.CallEventBus
import com.example.data.auth.AuthSessionStore
import com.example.data.model.ActiveCallUiState
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.ReportCategory
import com.example.data.model.formatCallDuration
import com.example.data.model.AdminAppSettings
import com.example.data.repository.AdminRepository
import com.example.data.repository.ChatRepository
import com.example.ui.admin.AdminPanelRoot
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.security.AppLockController
import com.example.data.local.ChatExtrasState
import com.example.data.local.ChatExtrasStore
import com.example.ui.components.AdaptiveEmptyChatPane
import com.example.ui.components.AppLockScreen
import com.example.ui.components.ChatRecoveryCodeDialog
import com.example.ui.components.shouldUseSplitChatLayout
import com.example.ui.components.RecoveryDialogTab
import com.example.ui.components.TwoStepChallengeOverlay
import com.example.ui.components.UnlockSecurityDialog
import com.example.ui.components.findFragmentActivity
import com.example.ui.screens.CallScreen
import com.example.ui.screens.CallsHistoryScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.GlobalStarredScreen
import com.example.ui.screens.NewChatDialog
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.UpdatesScreen
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Build
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.theme.ChatCallBarBg
import com.example.ui.theme.ChatCallBarGreen
import com.example.ui.theme.ChatCallBarMuteBg
import com.example.ui.theme.ChatCallBarRed
import com.example.ui.theme.ChatThemePreference
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.example.ui.theme.PulseAuthTheme
import com.example.ui.theme.PulseChatTheme
import com.example.ui.viewmodel.ChatEvent
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.PulseChatViewModel
import com.example.ui.viewmodel.StatusViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

enum class TopDestination(val label: String) {
    CHATS("Chats"),
    UPDATES("Updates"),
    CALLS("Calls"),
    PROFILE("Profile")
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(
    initialChatId: String? = null,
    initialChatLaunchNonce: Long = 0L,
    initialCallId: String? = null,
    initialCallAction: CallActionType? = null
) {
    val context = LocalContext.current
    val auth = Firebase.auth
    val sessionStore = remember(context) { AuthSessionStore(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    val systemDarkTheme = isSystemInDarkTheme()

    var isHoldingAuthUi by remember { mutableStateOf(false) }
    var checkedRememberMeForUid by remember { mutableStateOf<String?>(null) }
    var checkedPhoneUid by remember { mutableStateOf<String?>(null) }
    var needsPhoneProfileSetup by remember { mutableStateOf(false) }
    var pendingOpenAdminPanel by remember { mutableStateOf(false) }

    LaunchedEffect(user?.uid, isHoldingAuthUi) {
        if (user == null) {
            isHoldingAuthUi = false
            checkedRememberMeForUid = null
            checkedPhoneUid = null
            needsPhoneProfileSetup = false
            pendingOpenAdminPanel = false
            ChatViewModel.clearAllCaches()
        } else if (!isHoldingAuthUi) {
            if (!AuthSessionStore.isSessionActiveInProcess() && checkedRememberMeForUid != user.uid) {
                checkedRememberMeForUid = user.uid
                if (!sessionStore.isRememberMeEnabled()) {
                    AuthSessionStore.clearInProcessSession()
                    auth.signOut()
                    return@LaunchedEffect
                }
                AuthSessionStore.markSessionActiveInProcess()
            }
            if (checkedPhoneUid != user.uid) {
                val isPhoneOnly = user.providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID } &&
                    user.providerData.none { it.providerId == "google.com" }
                if (isPhoneOnly) {
                    val exists = ChatRepository(context.applicationContext).doesUserProfileExist(user.uid)
                    needsPhoneProfileSetup = !exists
                } else {
                    needsPhoneProfileSetup = false
                }
                checkedPhoneUid = user.uid
            }
        }
    }

    when {
        user == null || isHoldingAuthUi -> {
            PulseAuthTheme(darkTheme = systemDarkTheme) {
                AuthScreen(
                    onHoldAuthNavigation = { hold -> isHoldingAuthUi = hold },
                    onAuthSuccess = {
                        isHoldingAuthUi = false
                        checkedPhoneUid = auth.currentUser?.uid
                        needsPhoneProfileSetup = false
                    },
                    onAdminPortalAuthenticated = {
                        pendingOpenAdminPanel = true
                    }
                )
            }
        }
        checkedPhoneUid != user.uid -> {
            PulseAuthTheme(darkTheme = systemDarkTheme) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
        needsPhoneProfileSetup -> {
            PulseAuthTheme(darkTheme = systemDarkTheme) {
                AuthScreen(
                    initialProfileSetupUid = user.uid,
                    initialProfileSetupPhone = user.phoneNumber,
                    onHoldAuthNavigation = { hold -> isHoldingAuthUi = hold },
                    onAuthSuccess = {
                        isHoldingAuthUi = false
                        needsPhoneProfileSetup = false
                        checkedPhoneUid = user.uid
                    },
                    onAdminPortalAuthenticated = {
                        pendingOpenAdminPanel = true
                    }
                )
            }
        }
        else -> {
            key(user.uid) {
                AuthenticatedPulseChatApp(
                    currentUserId = user.uid,
                    initialChatId = initialChatId,
                    initialChatLaunchNonce = initialChatLaunchNonce,
                    initialCallId = initialCallId,
                    initialCallAction = initialCallAction,
                    initialOpenAdminPanel = pendingOpenAdminPanel,
                    onConsumedOpenAdminPanel = { pendingOpenAdminPanel = false }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedPulseChatApp(
    currentUserId: String,
    initialChatId: String?,
    initialChatLaunchNonce: Long,
    initialCallId: String?,
    initialCallAction: CallActionType?,
    initialOpenAdminPanel: Boolean = false,
    onConsumedOpenAdminPanel: () -> Unit = {}
) {
    val context = LocalContext.current
    val viewModel: PulseChatViewModel = viewModel(
        key = currentUserId,
        factory = PulseChatViewModel.provideFactory(context, currentUserId)
    )
    val statusViewModel: StatusViewModel = viewModel(
        key = "${currentUserId}_statuses",
        factory = StatusViewModel.provideFactory(context, currentUserId)
    )
    val statusesState by statusViewModel.statusesState.collectAsStateWithLifecycle()
    val isPostingStatus by statusViewModel.isPosting.collectAsStateWithLifecycle()

    val privateUser by viewModel.privateUser.collectAsStateWithLifecycle()
    val chatsState by viewModel.chats.collectAsStateWithLifecycle()
    val usersState by viewModel.discoverableUsers.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val activeChat by viewModel.activeChat.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val showArchived by viewModel.showArchived.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val forwardingMessage by viewModel.forwardingMessage.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val callHistoryState by viewModel.callHistory.collectAsStateWithLifecycle()

    val privacySettings by viewModel.privacySettings.collectAsStateWithLifecycle()
    val twoStepConfig by viewModel.twoStepConfig.collectAsStateWithLifecycle()
    val chatLockConfig by viewModel.chatLockConfig.collectAsStateWithLifecycle()
    val spamGuardState by viewModel.spamGuardState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()
    val blockedUserIds by viewModel.blockedUserIds.collectAsStateWithLifecycle()
    val blockedEitherWayUserIds by viewModel.blockedEitherWayUserIds.collectAsStateWithLifecycle()
    val peerProfilesMap by viewModel.peerProfilesMap.collectAsStateWithLifecycle()
    val blockHistory by viewModel.blockHistory.collectAsStateWithLifecycle()
    val keyBundles by viewModel.keyBundles.collectAsStateWithLifecycle()
    val localE2eeMaterial by viewModel.localE2eeMaterial.collectAsStateWithLifecycle()
    val recoveryBackupState by viewModel.recoveryBackupState.collectAsStateWithLifecycle()
    val myReports by viewModel.myReports.collectAsStateWithLifecycle()
    val isAdminResolved by viewModel.isAdminResolved.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminReports by viewModel.adminReports.collectAsStateWithLifecycle()
    val requiresTwoStepChallenge by viewModel.requiresTwoStepChallenge.collectAsStateWithLifecycle()
    val shouldBlockScreenshots by viewModel.shouldBlockScreenshots.collectAsStateWithLifecycle()
    val appLockConfig by viewModel.appLockConfig.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val lockedVaultUnlocked by viewModel.lockedVaultUnlocked.collectAsStateWithLifecycle()
    val unlockedChatIds by viewModel.unlockedChatIds.collectAsStateWithLifecycle()
    val currentDeviceId by viewModel.deviceId.collectAsStateWithLifecycle()
    val cachedMessagesByChat by viewModel.cachedMessagesByChat.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val chatExtrasStore = remember(context) { ChatExtrasStore(context.applicationContext) }
    val chatExtras by chatExtrasStore.observe(currentUserId).collectAsStateWithLifecycle(ChatExtrasState())
    var showChatsRecoveryDialog by remember { mutableStateOf(false) }
    var chatsRecoveryInitialTab by remember { mutableStateOf(RecoveryDialogTab.MANAGE) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val hostActivity = remember(context) { context.findFragmentActivity() }
    val adminRepo = remember(context) { AdminRepository(context.applicationContext) }
    val selfModeration by remember(adminRepo, currentUserId) {
        adminRepo.observeUserModerationForSelf(currentUserId)
    }.collectAsStateWithLifecycle(initialValue = null)
    val globalAppSettings by remember(adminRepo) {
        adminRepo.observeAdminSettings()
    }.collectAsStateWithLifecycle(initialValue = AdminAppSettings())

    LaunchedEffect(hostActivity, shouldBlockScreenshots) {
        WindowSecurityController.setFlagSecure(hostActivity, shouldBlockScreenshots)
    }

    var currentTab by remember { mutableStateOf(TopDestination.CHATS) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showPrivacySecurityScreen by remember { mutableStateOf(false) }
    var showGlobalStarredScreen by remember { mutableStateOf(false) }
    var showAdminPanel by rememberSaveable(currentUserId) { mutableStateOf(false) }
    var adminAutoOpenedForSession by rememberSaveable(currentUserId) { mutableStateOf(false) }
    var privacyInitialSection by remember { mutableStateOf<String?>(null) }
    var pendingChatToUnlock by remember { mutableStateOf<ChatRoom?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialOpenAdminPanel, isAdminResolved) {
        if (isAdminResolved == true) {
            if (initialOpenAdminPanel || !adminAutoOpenedForSession) {
                showAdminPanel = true
                adminAutoOpenedForSession = true
            }
            if (initialOpenAdminPanel) {
                onConsumedOpenAdminPanel()
            }
        } else if (isAdminResolved == false) {
            showAdminPanel = false
            if (initialOpenAdminPanel) {
                onConsumedOpenAdminPanel()
            }
        }
    }

    var pendingCallOperation by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingRequiresCamera by remember { mutableStateOf(false) }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val camGranted = !pendingRequiresCamera || (
            results[Manifest.permission.CAMERA]
                ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            )
        val op = pendingCallOperation
        pendingCallOperation = null
        if (micGranted && camGranted) {
            op?.invoke()
        } else {
            val needed = if (pendingRequiresCamera) "Microphone and Camera permissions" else "Microphone permission"
            viewModel.notifyMessage("$needed are required to place or answer calls")
        }
    }

    fun runWithCallPermissions(isVideo: Boolean, action: () -> Unit) {
        val required = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val mediaMissing = required.any {
            it == Manifest.permission.RECORD_AUDIO || it == Manifest.permission.CAMERA
        }
        if (!mediaMissing) {
            action()
        } else {
            pendingRequiresCamera = isVideo
            pendingCallOperation = action
            callPermissionsLauncher.launch(required.toTypedArray())
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUserId, hostActivity) {
        val initiallyStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        viewModel.onForegroundChanged(initiallyStarted)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> {
                    if (hostActivity?.isChangingConfigurations != true) {
                        viewModel.onForegroundChanged(false)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var requestedNotificationPermission by remember(currentUserId) { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleNotifications(true)
        }
    }

    LaunchedEffect(currentUserId) {
        if (!requestedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestedNotificationPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var consumedLaunchKey by remember { mutableStateOf<String?>(null) }

    val appLockGateActive = appLockConfig.enabled && isAppLocked

    LaunchedEffect(initialChatId, initialChatLaunchNonce, chatLockConfig.lockedChatIds, appLockGateActive) {
        if (appLockGateActive) return@LaunchedEffect
        val launchKey = if (!initialChatId.isNullOrBlank()) "$initialChatId#$initialChatLaunchNonce" else null
        if (!initialChatId.isNullOrBlank() && launchKey != consumedLaunchKey) {
            consumedLaunchKey = launchKey
            currentTab = TopDestination.CHATS
            val lockedSet = chatLockConfig.lockedChatIds.toSet()
            if (lockedSet.contains(initialChatId) && !unlockedChatIds.contains(initialChatId)) {
                val room = ((chatsState as? UiState.Success)?.data.orEmpty())
                    .firstOrNull { it.id == initialChatId }
                    ?: ChatRoom(id = initialChatId, title = "Locked Chat")
                pendingChatToUnlock = room
            } else {
                viewModel.openChat(initialChatId)
            }
        }
    }

    LaunchedEffect(initialCallId, initialCallAction) {
        if (!initialCallId.isNullOrBlank() && initialCallAction != null) {
            if (initialCallAction == CallActionType.ACCEPT) {
                runWithCallPermissions(isVideo = true) {
                    viewModel.handleCallNotificationAction(initialCallId, CallActionType.ACCEPT)
                }
            } else {
                viewModel.handleCallNotificationAction(initialCallId, initialCallAction)
            }
        }
    }

    LaunchedEffect(Unit) {
        CallEventBus.actions.collect { event ->
            if (event.action == CallActionType.ACCEPT) {
                val isVideo = activeCall?.session?.isVideo ?: true
                runWithCallPermissions(isVideo = isVideo) {
                    viewModel.handleCallNotificationAction(event.callId, CallActionType.ACCEPT)
                }
            } else {
                viewModel.handleCallNotificationAction(event.callId, event.action)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(statusViewModel) {
        statusViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.archiveUndoEvents.collect { prompt ->
            val result = snackbarHostState.showSnackbar(
                message = prompt.message,
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreArchiveState(prompt.chatIds, prompt.restoreArchivedState)
            }
        }
    }

    val darkTheme = privateUser?.darkModeEnabled ?: true
    val chatThemesMap = privateUser?.chatThemes.orEmpty()
    val allChats = (chatsState as? UiState.Success)?.data.orEmpty()
    val usersMap = remember(usersState, peerProfilesMap) {
        val discoverableMap = (usersState as? UiState.Success)?.data?.associateBy { it.userId }.orEmpty()
        peerProfilesMap + discoverableMap
    }

    val lockedChatIdsSet = remember(chatLockConfig.lockedChatIds) {
        chatLockConfig.lockedChatIds.toSet()
    }

    fun openChatRespectingLock(room: ChatRoom) {
        if (lockedChatIdsSet.contains(room.id) && !unlockedChatIds.contains(room.id)) {
            pendingChatToUnlock = room
        } else {
            showPrivacySecurityScreen = false
            viewModel.openChat(room.id)
        }
    }

    PulseChatTheme(darkTheme = darkTheme) {
        if (appLockGateActive) {
            AppLockScreen(
                hasFallbackPin = viewModel.hasAnySecurityPinConfigured(),
                onVerifyFallbackPin = viewModel::verifyChatLockPin,
                onUnlocked = { AppLockController.unlock() },
                onMoveToBackground = { hostActivity?.moveTaskToBack(true) }
            )
            return@PulseChatTheme
        }

        if (!isAdmin && selfModeration?.isSuspended == true) {
            AccountRestrictionScreen(
                title = "Account Suspended",
                message = selfModeration?.reason?.takeIf { it.isNotBlank() }
                    ?: "Your PulseChat account has been suspended by a moderator for safety compliance.",
                isMaintenance = false,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBeforeSignOut = viewModel::goOfflineNow,
                        onSignOutComplete = {}
                    )
                }
            )
            return@PulseChatTheme
        }

        if (!isAdmin && globalAppSettings.maintenanceMode) {
            AccountRestrictionScreen(
                title = "${globalAppSettings.appName.ifBlank { "PulseChat" }} Maintenance",
                message = globalAppSettings.maintenanceMessage.ifBlank {
                    "PulseChat is undergoing scheduled maintenance. Please check back shortly."
                },
                isMaintenance = true,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBeforeSignOut = viewModel::goOfflineNow,
                        onSignOutComplete = {}
                    )
                }
            )
            return@PulseChatTheme
        }

        if (initialOpenAdminPanel && isAdminResolved == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@PulseChatTheme
        }

        if (showAdminPanel && isAdmin) {
            BackHandler { showAdminPanel = false }
            AdminPanelRoot(
                currentUserId = currentUserId,
                onExitToChatApp = { showAdminPanel = false },
                onSignOutComplete = {}
            )
            return@PulseChatTheme
        }

        if (requiresTwoStepChallenge) {
            TwoStepChallengeOverlay(
                recoveryEmail = twoStepConfig?.recoveryEmail.orEmpty(),
                onVerifyPin = viewModel::verifyTwoStepPin,
                onRecoverWithCode = viewModel::recoverTwoStepWithCode,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBeforeSignOut = viewModel::goOfflineNow,
                        onSignOutComplete = {}
                    )
                }
            )
            return@PulseChatTheme
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                val currentCall = activeCall
                if (currentCall != null && currentCall.isMinimized) {
                    MinimizedCallBanner(
                        callState = currentCall,
                        currentUserId = currentUserId,
                        onExpand = { viewModel.setCallMinimized(false) },
                        onToggleMute = { viewModel.toggleCallMute() },
                        onEndCall = { viewModel.endActiveCall() }
                    )
                }

                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val openChatId = selectedChatId
                    val hasOverlay = showGlobalStarredScreen || showPrivacySecurityScreen
                    val useSplitChatLayout = shouldUseSplitChatLayout(
                        availableWidthDp = maxWidth.value,
                        isChatsTabSelected = currentTab == TopDestination.CHATS,
                        hasOverlayOpen = hasOverlay
                    )
                    val renderChatDetailPane: @Composable (String, Boolean) -> Unit = { targetChatId, showInnerScaffold ->
                        val chatViewModel: ChatViewModel = viewModel(
                            key = "${currentUserId}_chat_$targetChatId",
                            factory = ChatViewModel.provideFactory(
                                currentUserId = currentUserId,
                                initialChatId = targetChatId,
                                privacySettingsFlow = viewModel.privacySettings,
                                spamGuardStateFlow = viewModel.spamGuardState,
                                blockedUserIdsFlow = viewModel.blockedUserIds,
                                blockedEitherWayUserIdsFlow = viewModel.blockedEitherWayUserIds,
                                localE2eeMaterialFlow = viewModel.localE2eeMaterial,
                                e2eeMaterialsByFpFlow = viewModel.e2eeMaterialsByFp,
                                keyBundlesFlow = viewModel.keyBundles,
                                senderDisplayNameProvider = { viewModel.currentDisplayNameValue() },
                                ensureE2eeKeysReady = { viewModel.ensureE2eeKeysReady() },
                                resolvePeerKeyBundle = { uid -> viewModel.getPeerKeyBundle(uid) },
                                onSaveSpamGuardState = { state -> viewModel.saveSpamGuardState(state) }
                            )
                        )
                        val chatRoom by chatViewModel.activeChat.collectAsStateWithLifecycle()
                        val chatMessages by chatViewModel.messagesState.collectAsStateWithLifecycle()
                        val chatIsSyncing by chatViewModel.isSyncing.collectAsStateWithLifecycle()
                        val chatHasMoreMessages by chatViewModel.hasMoreMessages.collectAsStateWithLifecycle()
                        val chatIsLoadingOlder by chatViewModel.isLoadingOlder.collectAsStateWithLifecycle()
                        val chatReplyingTo by chatViewModel.replyingTo.collectAsStateWithLifecycle()
                        val chatEditingMessage by chatViewModel.editingMessage.collectAsStateWithLifecycle()
                        val chatForwarding by chatViewModel.forwardingMessage.collectAsStateWithLifecycle()
                        val chatUploadProgress by chatViewModel.uploadProgress.collectAsStateWithLifecycle()

                        LaunchedEffect(chatViewModel, targetChatId) {
                            if (chatViewModel.chatId.value != targetChatId) {
                                chatViewModel.selectChat(targetChatId)
                            }
                        }

                        LaunchedEffect(chatViewModel) {
                            chatViewModel.events.collect { event ->
                                when (event) {
                                    is ChatEvent.Snackbar -> snackbarHostState.showSnackbar(event.message)
                                    is ChatEvent.MessageSent -> Unit
                                    is ChatEvent.Error -> Unit
                                }
                            }
                        }

                        val resolvedChat = chatRoom ?: activeChat
                        val activeChatTheme = remember(targetChatId, chatThemesMap) {
                            ChatThemePreference.resolveForChat(chatThemesMap, targetChatId)
                        }
                        val peerUid = resolvedChat?.otherMemberUid(currentUserId)
                        val peerHasKeyBundle = peerUid != null && keyBundles.containsKey(peerUid)
                        val safetyNumber = remember(peerUid, keyBundles, localE2eeMaterial) {
                            if (peerUid != null) viewModel.computeSafetyNumberForPeer(peerUid) else ""
                        }
                        val chatContent: @Composable () -> Unit = {
                            ChatDetailScreen(
                                chatId = targetChatId,
                                currentUserId = currentUserId,
                                chat = resolvedChat,
                                allChats = allChats,
                                messagesState = chatMessages,
                                usersMap = usersMap,
                                replyingTo = chatReplyingTo,
                                editingMessage = chatEditingMessage,
                                forwardingMessage = chatForwarding,
                                isDarkTheme = darkTheme,
                                chatTheme = activeChatTheme,
                                blockedUserIds = blockedUserIds,
                                blockedEitherWayUserIds = blockedEitherWayUserIds,
                                isChatLocked = lockedChatIdsSet.contains(targetChatId),
                                e2eeEnabled = privacySettings.e2eeEnabled,
                                peerHasKeyBundle = peerHasKeyBundle,
                                safetyNumber = safetyNumber,
                                myKeyFingerprint = localE2eeMaterial?.keyFingerprint.orEmpty(),
                                myKeyVersion = localE2eeMaterial?.keyVersion ?: 1,
                                uploadProgress = chatUploadProgress,
                                isSyncing = chatIsSyncing,
                                hasMoreMessages = chatHasMoreMessages,
                                isLoadingOlder = chatIsLoadingOlder,
                                onLoadOlderMessages = chatViewModel::loadOlderMessages,
                                onBack = {
                                    chatViewModel.onLeaveChat()
                                    viewModel.closeChat()
                                },
                                onSendText = chatViewModel::sendTextMessage,
                                onSendMedia = chatViewModel::sendMediaMessage,
                                onSendBitmap = chatViewModel::sendBitmap,
                                onSendViewOnceBitmap = { room, bmp ->
                                    chatViewModel.sendBitmap(room, bmp, "", false, viewOnce = true)
                                },
                                onSendViewOnceVoice = { room, b64, fileName, mimeType, sizeBytes, durationMs, waveform ->
                                    chatViewModel.sendMediaMessage(
                                        chat = room,
                                        type = MessageType.VOICE,
                                        caption = "",
                                        mediaData = b64,
                                        mediaFileName = fileName,
                                        mediaMimeType = mimeType,
                                        mediaSizeBytes = sizeBytes,
                                        durationMs = durationMs,
                                        waveform = waveform,
                                        viewOnce = true
                                    )
                                },
                                onConsumeViewOnce = chatViewModel::consumeViewOnceMessage,
                                onEvictDecryptedMessage = chatViewModel::evictDecryptedMessage,
                                onSendSticker = chatViewModel::sendSticker,
                                onComposerTextChanged = chatViewModel::onComposerTextChanged,
                                onStopTyping = { chatId -> chatViewModel.stopTyping(chatId) },
                                onMarkMessagesDelivered = { id, msgs, room ->
                                    chatViewModel.markVisibleMessagesDelivered(id, msgs, room)
                                },
                                onMarkMessagesRead = { id, msgs, room ->
                                    chatViewModel.markVisibleMessagesRead(
                                        chatId = id,
                                        messages = msgs,
                                        activeChatRoom = room,
                                        sendReadReceipts = chatExtras.readReceiptsEnabled
                                    )
                                },
                                onSetReply = chatViewModel::setReplyingTo,
                                onSetEditingMessage = chatViewModel::setEditingMessage,
                                onSubmitEditMessage = { room, msg, text ->
                                    chatViewModel.submitEditMessage(room, msg, text)
                                },
                                onSetForward = chatViewModel::setForwardingMessage,
                                onSetForwardBatch = chatViewModel::setForwardingMessages,
                                onConfirmForward = chatViewModel::forwardMessageTo,
                                onToggleReaction = chatViewModel::toggleReaction,
                                onDeleteMessage = chatViewModel::deleteMessage,
                                onTogglePin = viewModel::togglePinChat,
                                onToggleArchive = viewModel::toggleArchiveChat,
                                onToggleLockChat = { room -> viewModel.toggleChatLocked(room.id) },
                                onSetDisappearingTimer = chatViewModel::setDisappearingTimer,
                                onBlockUser = { target -> viewModel.blockUser(target) },
                                onUnblockUser = viewModel::unblockUser,
                                onSubmitReport = viewModel::submitReport,
                                onRotateE2eeKeys = viewModel::rotateE2eeKeys,
                                recoveryBackupState = recoveryBackupState,
                                onGenerateRecoveryCode = viewModel::generateAndSaveRecoveryCode,
                                onLoadLocalRecoveryCode = viewModel::loadLocalRecoveryCode,
                                onRestoreWithRecoveryCode = viewModel::restoreChatsWithRecoveryCode,
                                onDeleteChat = { room ->
                                    chatViewModel.evictChatCache(room.id)
                                    chatViewModel.clearChat()
                                    viewModel.deleteChat(room.id)
                                },
                                onUpdateChatTheme = { theme -> viewModel.updateChatTheme(targetChatId, theme) },
                                allDiscoverableUsers = (usersState as? UiState.Success)?.data.orEmpty(),
                                onStartVoiceCall = { room, peer ->
                                    runWithCallPermissions(isVideo = false) {
                                        viewModel.startDirectCall(peer, CallType.VOICE, existingChatRoom = room)
                                    }
                                },
                                onStartVideoCall = { room, peer ->
                                    runWithCallPermissions(isVideo = true) {
                                        viewModel.startDirectCall(peer, CallType.VIDEO, existingChatRoom = room)
                                    }
                                },
                                onStartDirectChatWithMember = { profile ->
                                    viewModel.startDirectChat(profile) { }
                                },
                                onRenameGroup = viewModel::renameGroupChat,
                                onUpdateGroupDescription = viewModel::updateGroupDescription,
                                onUpdateGroupAvatar = viewModel::updateGroupAvatar,
                                onSetGroupMemberAdmin = viewModel::setGroupMemberAdmin,
                                onAddGroupMembers = viewModel::addGroupMembers,
                                onRemoveGroupMember = viewModel::removeGroupMember,
                                onEnsureGroupInviteCode = viewModel::ensureOrResetGroupInviteCode,
                                onTransferGroupOwnership = viewModel::transferGroupOwnership,
                                onLeaveGroup = { room ->
                                    viewModel.leaveGroup(room) {
                                        viewModel.closeChat()
                                    }
                                },
                                onSendPoll = chatViewModel::sendPoll,
                                onVotePoll = chatViewModel::votePoll,
                                onNotify = viewModel::notifyMessage
                            )
                        }
                        if (showInnerScaffold) {
                            Scaffold(
                                snackbarHost = { SnackbarHost(snackbarHostState) }
                            ) { _ ->
                                chatContent()
                            }
                        } else {
                            chatContent()
                        }
                    }

                    if (openChatId != null && !useSplitChatLayout && !hasOverlay) {
                        renderChatDetailPane(openChatId, true)
                    } else if (showGlobalStarredScreen) {
                        val navScope = rememberCoroutineScope()
                        GlobalStarredScreen(
                            chatExtras = chatExtras,
                            onBack = { showGlobalStarredScreen = false },
                            onOpenChatById = { targetChatId ->
                                showGlobalStarredScreen = false
                                val room = allChats.firstOrNull { it.id == targetChatId }
                                if (room != null) {
                                    openChatRespectingLock(room)
                                } else {
                                    viewModel.notifyMessage("Conversation is no longer available")
                                }
                            },
                            onRemoveStar = { msgId ->
                                navScope.launch {
                                    chatExtrasStore.removeStar(currentUserId, msgId)
                                    viewModel.notifyMessage("Removed from starred")
                                }
                            },
                            onUpdateReminder = { updated ->
                                navScope.launch {
                                    chatExtrasStore.setMessageReminder(currentUserId, updated)
                                    com.example.notifications.ReminderNotificationScheduler.scheduleReminder(
                                        context,
                                        currentUserId,
                                        updated
                                    )
                                    viewModel.notifyMessage("Reminder updated")
                                }
                            },
                            onClearReminder = { msgId ->
                                navScope.launch {
                                    chatExtrasStore.clearMessageReminder(currentUserId, msgId)
                                    com.example.notifications.ReminderNotificationScheduler.cancelReminder(
                                        context,
                                        msgId
                                    )
                                    viewModel.notifyMessage("Reminder cleared")
                                }
                            },
                            onNotify = viewModel::notifyMessage
                        )
                    } else if (showPrivacySecurityScreen) {
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) }
                        ) { _ ->
                            PrivacySecurityScreen(
                                currentUserId = currentUserId,
                                privacySettings = privacySettings,
                                twoStepConfig = twoStepConfig,
                                chatLockConfig = chatLockConfig,
                                spamGuardState = spamGuardState,
                                blockedUsers = blockedUsers,
                                blockHistory = blockHistory,
                                localE2eeMaterial = localE2eeMaterial,
                                allChats = allChats,
                                myReports = myReports,
                                isAdmin = isAdmin,
                                adminReports = adminReports,
                                lockedVaultUnlocked = lockedVaultUnlocked,
                                hasAnySecurityPin = viewModel.hasAnySecurityPinConfigured(),
                                appLockConfig = appLockConfig,
                                initialSection = privacyInitialSection,
                                onSensitiveScreenChanged = viewModel::setSensitiveScreenActive,
                                onUpdatePrivacySettings = { transform ->
                                    val before = privacySettings
                                    val after = transform(before)
                                    if (after.migrationConsentStatus != before.migrationConsentStatus &&
                                        (after.migrationConsentStatus == "accepted" || after.migrationConsentStatus == "declined")
                                    ) {
                                        viewModel.recordPrivacyConsent(
                                            disclosureAccepted = true,
                                            migrationConsentStatus = after.migrationConsentStatus
                                        )
                                    } else {
                                        viewModel.updatePrivacySettings(transform)
                                    }
                                },
                                onUpdateAppLockConfig = viewModel::updateAppLockConfig,
                                onLockAppNow = viewModel::lockAppNow,
                                onEnableTwoStep = viewModel::enableTwoStepVerification,
                                onDisableTwoStep = viewModel::disableTwoStepVerification,
                                onSetChatLockPin = viewModel::setChatLockPin,
                                onSetChatLockBiometric = viewModel::setChatLockBiometricEnabled,
                                onVerifyChatLockPin = viewModel::verifyChatLockPin,
                                onSetLockedVaultUnlocked = viewModel::setLockedVaultUnlocked,
                                onToggleChatLocked = viewModel::toggleChatLocked,
                                onOpenLockedChat = { room ->
                                    viewModel.markChatUnlockedForSession(room.id)
                                    showPrivacySecurityScreen = false
                                    privacyInitialSection = null
                                    viewModel.openChat(room.id)
                                },
                                onUnblockUser = viewModel::unblockUser,
                                onRotateE2eeKeys = viewModel::rotateE2eeKeys,
                                recoveryBackupState = recoveryBackupState,
                                onGenerateRecoveryCode = viewModel::generateAndSaveRecoveryCode,
                                onLoadLocalRecoveryCode = viewModel::loadLocalRecoveryCode,
                                onRestoreWithRecoveryCode = viewModel::restoreChatsWithRecoveryCode,
                                activeSessions = usersMap[currentUserId]?.activeSessions.orEmpty(),
                                currentDeviceId = currentDeviceId,
                                onRemoveSession = viewModel::removeActiveSession,
                                onSignOutOtherSessions = viewModel::signOutOtherSessions,
                                readReceiptsEnabled = chatExtras.readReceiptsEnabled,
                                onToggleReadReceipts = { enabled ->
                                    scope.launch {
                                        chatExtrasStore.setReadReceiptsEnabled(currentUserId, enabled)
                                        viewModel.notifyMessage(
                                            if (enabled) "Read receipts turned on"
                                            else "Read receipts turned off on this device"
                                        )
                                    }
                                },
                                onNotify = viewModel::notifyMessage,
                                onSubmitProblemReport = { category, description, onDone ->
                                    viewModel.submitReport(
                                        reportedUserId = "",
                                        reportedUserName = "PulseChat Support",
                                        category = category,
                                        description = description,
                                        onSubmitted = onDone
                                    )
                                },
                                onAdminReviewReport = viewModel::reviewReport,
                                onBack = {
                                    showPrivacySecurityScreen = false
                                    privacyInitialSection = null
                                }
                            )
                        }
                    } else {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useNavRail = maxWidth >= 600.dp
                            Scaffold(
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                bottomBar = {
                                    if (!useNavRail) {
                                        NavigationBar(
                                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                        ) {
                                            TopDestination.entries.forEach { dest ->
                                                val selected = currentTab == dest
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { currentTab = dest },
                                                    icon = {
                                                        Icon(
                                                            imageVector = iconForDestination(dest, selected),
                                                            contentDescription = dest.label
                                                        )
                                                    },
                                                    label = { Text(dest.label) },
                                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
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
                                    if (useNavRail) {
                                        NavigationRail {
                                            TopDestination.entries.forEach { dest ->
                                                val selected = currentTab == dest
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = { currentTab = dest },
                                                    icon = {
                                                        Icon(
                                                            imageVector = iconForDestination(dest, selected),
                                                            contentDescription = dest.label
                                                        )
                                                    },
                                                    label = { Text(dest.label) },
                                                    modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                                )
                                            }
                                        }
                                    }

                                    when (currentTab) {
                                        TopDestination.CHATS -> {
                                            Row(modifier = Modifier.fillMaxSize()) {
                                            androidx.compose.foundation.layout.Column(
                                                modifier = if (useSplitChatLayout) {
                                                    Modifier
                                                        .weight(0.42f)
                                                        .widthIn(min = 320.dp, max = 440.dp)
                                                        .fillMaxHeight()
                                                } else {
                                                    Modifier.fillMaxSize()
                                                }
                                            ) {
                                                if (privacySettings.migrationConsentStatus == "pending") {
                                                    androidx.compose.material3.Surface(
                                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                            .testTag("encryption_consent_banner")
                                                    ) {
                                                        androidx.compose.foundation.layout.Column(
                                                            modifier = Modifier.padding(12.dp),
                                                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = "Encryption Policy Update",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                                            )
                                                            Text(
                                                                text = "PulseChat protects messages in transit and on our servers. Authorized moderators can review reported content for safety. Choose whether to update your older chats:",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                                            )
                                                            androidx.compose.foundation.layout.Row(
                                                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                androidx.compose.material3.OutlinedButton(
                                                                    onClick = {
                                                                        viewModel.recordPrivacyConsent(
                                                                            disclosureAccepted = true,
                                                                            migrationConsentStatus = "declined"
                                                                        )
                                                                    },
                                                                    modifier = Modifier.testTag("banner_decline_migration")
                                                                ) {
                                                                    Text("Keep Untouched")
                                                                }
                                                                androidx.compose.material3.Button(
                                                                    onClick = {
                                                                        viewModel.recordPrivacyConsent(
                                                                            disclosureAccepted = true,
                                                                            migrationConsentStatus = "accepted"
                                                                        )
                                                                    },
                                                                    modifier = Modifier.testTag("banner_accept_migration")
                                                                ) {
                                                                    Text("Accept & Migrate")
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                val showOneTimeRecoveryPrompt =
                                                    allChats.isNotEmpty() &&
                                                        !recoveryBackupState.isBackupProtected &&
                                                        !chatExtras.recoveryPromptDismissed
                                                if (showOneTimeRecoveryPrompt || recoveryBackupState.isLockedOnThisDevice) {
                                                    Surface(
                                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                            .testTag("chats_recovery_reminder_banner")
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(14.dp),
                                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Lock,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(
                                                                        text = if (recoveryBackupState.isLockedOnThisDevice) {
                                                                            "Restore your chats on this device"
                                                                        } else {
                                                                            "Save your Chat Recovery Code"
                                                                        },
                                                                        style = MaterialTheme.typography.titleSmall,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                                                    )
                                                                    Text(
                                                                        text = if (recoveryBackupState.isLockedOnThisDevice) {
                                                                            "Enter your recovery code to unlock encrypted messages from your previous session."
                                                                        } else {
                                                                            "Create a one-time code so you can unlock your encrypted chats anytime you switch phones."
                                                                        },
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.84f)
                                                                    )
                                                                }
                                                            }
                                                            Row(
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                androidx.compose.material3.Button(
                                                                    onClick = {
                                                                        chatsRecoveryInitialTab = if (recoveryBackupState.isLockedOnThisDevice) {
                                                                            RecoveryDialogTab.RESTORE
                                                                        } else {
                                                                            RecoveryDialogTab.MANAGE
                                                                        }
                                                                        showChatsRecoveryDialog = true
                                                                    },
                                                                    modifier = Modifier.testTag("chats_recovery_banner_cta")
                                                                ) {
                                                                    Text(
                                                                        if (recoveryBackupState.isLockedOnThisDevice) "Restore chats" else "Create Code"
                                                                    )
                                                                }
                                                                if (!recoveryBackupState.isLockedOnThisDevice) {
                                                                    androidx.compose.material3.TextButton(
                                                                        onClick = {
                                                                            scope.launch {
                                                                                chatExtrasStore.dismissRecoveryPrompt(currentUserId)
                                                                            }
                                                                        },
                                                                        modifier = Modifier.testTag("chats_recovery_banner_dismiss")
                                                                    ) {
                                                                        Text("Not now")
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                Box(modifier = Modifier.weight(1f)) {
                                                    ChatsListScreen(
                                                currentUserId = currentUserId,
                                                chatsState = chatsState,
                                                usersState = usersState,
                                                searchQuery = searchQuery,
                                                showArchived = showArchived,
                                                isDarkTheme = darkTheme,
                                                chatThemes = chatThemesMap,
                                                lockedChatIds = lockedChatIdsSet,
                                                mutedChatIds = chatExtras.mutedChatIds,
                                                draftByChat = chatExtras.draftByChat,
                                                blockedUserIds = blockedUserIds,
                                                extraUsersMap = peerProfilesMap,
                                                blockedEitherWayUserIds = blockedEitherWayUserIds,
                                                onSearchChange = viewModel::updateSearchQuery,
                                                onToggleArchived = viewModel::setShowArchived,
                                                onOpenChat = ::openChatRespectingLock,
                                                onStartDirectChat = { contact ->
                                                    viewModel.startDirectChat(contact) { }
                                                },
                                                onTogglePin = viewModel::togglePinChat,
                                                onToggleArchive = viewModel::toggleArchiveChat,
                                                onBatchArchiveChats = viewModel::archiveChats,
                                                onBatchUnarchiveChats = viewModel::unarchiveChats,
                                                onToggleLockChat = { room -> viewModel.toggleChatLocked(room.id) },
                                                onToggleMuteChat = { room ->
                                                    scope.launch {
                                                        chatExtrasStore.toggleChatMuted(currentUserId, room.id)
                                                    }
                                                },
                                                onOpenLockedChatsVault = {
                                                    privacyInitialSection = "locked_chats"
                                                    showPrivacySecurityScreen = true
                                                },
                                                onOpenGlobalStarred = {
                                                    showGlobalStarredScreen = true
                                                },
                                                onDeleteChat = { room -> viewModel.deleteChat(room.id) },
                                                onJoinGroupByCode = { code ->
                                                    viewModel.joinGroupByInviteCode(code) { chatId ->
                                                        viewModel.openChat(chatId)
                                                    }
                                                },
                                                onUpdateChatTheme = { room, theme ->
                                                    viewModel.updateChatTheme(room.id, theme)
                                                },
                                                onApplyGlobalChatTheme = { theme ->
                                                    viewModel.updateChatTheme(
                                                        ChatThemePreference.GLOBAL_DEFAULT_CHAT_ID,
                                                        theme
                                                    )
                                                },
                                                messagesByChat = cachedMessagesByChat,
                                                onOpenChatById = { chatId ->
                                                    allChats.firstOrNull { it.id == chatId }?.let { room ->
                                                        openChatRespectingLock(room)
                                                    } ?: viewModel.openChat(chatId)
                                                },
                                                onScanQrTarget = { target ->
                                                    when (target) {
                                                        is com.example.ui.components.PulseQrTarget.GroupInvite -> {
                                                            viewModel.joinGroupByInviteCode(target.code) { chatId ->
                                                                viewModel.openChat(chatId)
                                                            }
                                                        }
                                                        is com.example.ui.components.PulseQrTarget.UserProfile -> {
                                                            viewModel.openDirectChatByHandle(target.handle) { chatId ->
                                                                viewModel.openChat(chatId)
                                                            }
                                                        }
                                                        is com.example.ui.components.PulseQrTarget.Invalid -> {
                                                            viewModel.notifyMessage(target.reason)
                                                        }
                                                    }
                                                },
                                                onNewChatClick = { showNewChatDialog = true }
                                            )
                                                }
                                            }
                                            if (useSplitChatLayout) {
                                                VerticalDivider()
                                                Box(
                                                    modifier = Modifier
                                                        .weight(0.58f)
                                                        .fillMaxHeight()
                                                ) {
                                                    if (openChatId != null) {
                                                        renderChatDetailPane(openChatId, false)
                                                    } else {
                                                        AdaptiveEmptyChatPane()
                                                    }
                                                }
                                            }
                                            }
                                        }
                                        TopDestination.UPDATES -> {
                                            UpdatesScreen(
                                                currentUserId = currentUserId,
                                                privateUser = privateUser,
                                                statusesState = statusesState,
                                                usersMap = usersMap,
                                                blockedUserIds = blockedEitherWayUserIds,
                                                isDarkTheme = darkTheme,
                                                isPosting = isPostingStatus,
                                                onPostTextStatus = { text, bgHex, onDone ->
                                                    statusViewModel.postTextStatus(
                                                        userName = viewModel.currentDisplayNameValue(),
                                                        userAvatarData = privateUser?.avatarData.orEmpty(),
                                                        userPhotoUrl = privateUser?.photoUrl.orEmpty(),
                                                        text = text,
                                                        backgroundColorHex = bgHex,
                                                        onPosted = onDone
                                                    )
                                                },
                                                onPostPhotoStatus = { bmp, caption, onDone ->
                                                    statusViewModel.postPhotoStatusBitmap(
                                                        userName = viewModel.currentDisplayNameValue(),
                                                        userAvatarData = privateUser?.avatarData.orEmpty(),
                                                        userPhotoUrl = privateUser?.photoUrl.orEmpty(),
                                                        bitmap = bmp,
                                                        caption = caption,
                                                        onPosted = onDone
                                                    )
                                                },
                                                onMarkStatusViewed = statusViewModel::markStatusViewed,
                                                onDeleteStatus = { status, onDone ->
                                                    statusViewModel.deleteStatus(status.id, onDone)
                                                },
                                                onReplyToStatus = { ownerUid, ownerName, preview, replyText ->
                                                    val composed = "Replying to status \"$preview\":\n$replyText"
                                                    val existingDirect = allChats.firstOrNull { room ->
                                                        !room.isGroup && room.memberUids.contains(ownerUid)
                                                    }
                                                    if (existingDirect != null) {
                                                        viewModel.sendTextMessage(existingDirect, composed)
                                                        viewModel.notifyMessage("Reply sent to $ownerName")
                                                    } else {
                                                        val profile = usersMap[ownerUid]
                                                        if (profile != null) {
                                                            viewModel.startDirectChat(profile) {
                                                                viewModel.notifyMessage("Started chat with $ownerName")
                                                            }
                                                        } else {
                                                            viewModel.notifyMessage("Could not open chat with $ownerName")
                                                        }
                                                    }
                                                },
                                                onReactToStatus = { ownerUid, ownerName, preview, emoji ->
                                                    val composed = "Reacted $emoji to your status: \"$preview\""
                                                    val existingDirect = allChats.firstOrNull { room ->
                                                        !room.isGroup && room.memberUids.contains(ownerUid)
                                                    }
                                                    if (existingDirect != null) {
                                                        viewModel.sendTextMessage(existingDirect, composed)
                                                        viewModel.notifyMessage("Sent $emoji reaction to $ownerName")
                                                    } else {
                                                        val profile = usersMap[ownerUid]
                                                        if (profile != null) {
                                                            viewModel.startDirectChat(profile) {
                                                                viewModel.notifyMessage("Started chat with $ownerName")
                                                            }
                                                        } else {
                                                            viewModel.notifyMessage("Could not send reaction to $ownerName")
                                                        }
                                                    }
                                                },
                                                mutedStatusUserIds = chatExtras.mutedStatusUserIds,
                                                onToggleMuteStatusUser = { uid, name ->
                                                    scope.launch {
                                                        val muted = chatExtrasStore.toggleStatusMuted(currentUserId, uid)
                                                        viewModel.notifyMessage(
                                                            if (muted) "Muted status updates from $name"
                                                            else "Unmuted status updates from $name"
                                                        )
                                                    }
                                                },
                                                statusAudienceMode = chatExtras.statusAudienceMode,
                                                statusHiddenUserIds = chatExtras.statusHiddenUserIds,
                                                onSaveStatusPrivacy = { modeKey, hiddenIds ->
                                                    scope.launch {
                                                        chatExtrasStore.setStatusPrivacy(currentUserId, modeKey, hiddenIds)
                                                    }
                                                },
                                                onNotify = viewModel::notifyMessage
                                            )
                                        }
                                        TopDestination.CALLS -> {
                                            CallsHistoryScreen(
                                                currentUserId = currentUserId,
                                                callHistoryState = callHistoryState,
                                                usersState = usersState,
                                                allChats = allChats,
                                                blockedUserIds = blockedUserIds,
                                                extraUsersMap = peerProfilesMap,
                                                blockedEitherWayUserIds = blockedEitherWayUserIds,
                                                onStartCall = { peer, callType ->
                                                    runWithCallPermissions(isVideo = callType == CallType.VIDEO) {
                                                        viewModel.startDirectCall(peer, callType)
                                                    }
                                                },
                                                onMessagePeer = { peer ->
                                                    viewModel.startDirectChat(peer) { }
                                                },
                                                onSendQuickReplyToPeer = { peer, replyText ->
                                                    val existingDirect = allChats.firstOrNull { room ->
                                                        !room.isGroup && room.memberUids.contains(peer.userId)
                                                    }
                                                    if (existingDirect != null) {
                                                        viewModel.sendTextMessage(existingDirect, replyText)
                                                        viewModel.notifyMessage("Quick reply sent to ${peer.displayName}")
                                                    } else {
                                                        viewModel.startDirectChat(peer) {
                                                            viewModel.notifyMessage("Chat opened — tap send to reply")
                                                        }
                                                    }
                                                },
                                                onDeleteEntry = viewModel::deleteCallHistoryEntry
                                            )
                                        }
                                        TopDestination.PROFILE -> {
                                            ProfileScreen(
                                                privateUser = privateUser,
                                                twoStepEnabled = twoStepConfig?.enabled == true,
                                                lockedChatsCount = lockedChatIdsSet.size,
                                                blockedUsersCount = blockedUsers.size,
                                                isAdmin = isAdmin,
                                                onOpenAdminPanel = { showAdminPanel = true },
                                                onOpenPrivacySecurity = {
                                                    privacyInitialSection = null
                                                    showPrivacySecurityScreen = true
                                                },
                                                onSaveProfile = viewModel::updateProfile,
                                                onToggleDarkMode = viewModel::toggleDarkMode,
                                                onToggleNotifications = viewModel::toggleNotifications,
                                                defaultChatTheme = remember(chatThemesMap) {
                                                    ChatThemePreference.fromWireString(
                                                        chatThemesMap[ChatThemePreference.GLOBAL_DEFAULT_CHAT_ID]
                                                    )
                                                },
                                                onUpdateDefaultChatTheme = { pref ->
                                                    viewModel.updateChatTheme(
                                                        ChatThemePreference.GLOBAL_DEFAULT_CHAT_ID,
                                                        pref
                                                    )
                                                },
                                                onChangePassword = viewModel::changeAccountPassword,
                                                onLinkUsername = viewModel::linkUsernameCredentials,
                                                onBeforeSignOut = viewModel::goOfflineNow,
                                                onSignedOut = {},
                                                onNotify = viewModel::notifyMessage
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full-screen Active / Incoming Call Overlay
            val currentCall = activeCall
            if (currentCall != null && !currentCall.isMinimized) {
                CallScreen(
                    callState = currentCall,
                    currentUserId = currentUserId,
                    eglBaseContext = viewModel.callEglBaseContext,
                    onAccept = {
                        runWithCallPermissions(isVideo = currentCall.session.isVideo) {
                            viewModel.acceptActiveCall()
                        }
                    },
                    onReject = { viewModel.rejectActiveCall() },
                    onEndCall = { viewModel.endActiveCall() },
                    onReconnect = { viewModel.reconnectActiveCall() },
                    onToggleMute = { viewModel.toggleCallMute() },
                    onToggleSpeaker = { viewModel.toggleCallSpeaker() },
                    onToggleCamera = { viewModel.toggleCallCamera() },
                    onSwitchCamera = { viewModel.switchCallCamera() },
                    onToggleFullScreen = { viewModel.toggleCallFullScreen() },
                    onMinimize = { viewModel.setCallMinimized(true) },
                    onAttachLocalRenderer = { viewModel.attachLocalVideoRenderer(it) },
                    onDetachLocalRenderer = { viewModel.detachLocalVideoRenderer(it) },
                    onAttachRemoteRenderer = { viewModel.attachRemoteVideoRenderer(it) },
                    onDetachRemoteRenderer = { viewModel.detachRemoteVideoRenderer(it) }
                )
            }
        }
    }

    val targetUnlockChat = pendingChatToUnlock
    if (targetUnlockChat != null) {
        UnlockSecurityDialog(
            title = "Unlock ${targetUnlockChat.displayTitleFor(currentUserId)}",
            subtitle = "Authenticate with biometrics or your security PIN to open this locked conversation.",
            biometricEnabled = chatLockConfig.biometricEnabled,
            hasPinConfigured = viewModel.hasAnySecurityPinConfigured(),
            onVerifyPin = viewModel::verifyChatLockPin,
            onCreatePin = viewModel::setChatLockPin,
            onUnlocked = {
                viewModel.markChatUnlockedForSession(targetUnlockChat.id)
                pendingChatToUnlock = null
                showPrivacySecurityScreen = false
                viewModel.openChat(targetUnlockChat.id)
            },
            onDismiss = { pendingChatToUnlock = null }
        )
    }

    if (showNewChatDialog) {
        NewChatDialog(
            currentUserId = currentUserId,
            usersState = usersState,
            allChats = allChats,
            blockedUserIds = blockedUserIds,
            blockedEitherWayUserIds = blockedEitherWayUserIds,
            onStartDirectChat = { other ->
                showNewChatDialog = false
                viewModel.startDirectChat(other) { }
            },
            onCreateGroupChat = { title, members ->
                showNewChatDialog = false
                viewModel.startGroupChat(title, members) { }
            },
            onDismiss = { showNewChatDialog = false }
        )
    }

    if (showChatsRecoveryDialog) {
        ChatRecoveryCodeDialog(
            initialTab = chatsRecoveryInitialTab,
            isBackupProtected = recoveryBackupState.isBackupProtected,
            isLockedOnThisDevice = recoveryBackupState.isLockedOnThisDevice,
            hasLocalRecoveryCode = recoveryBackupState.hasLocalRecoveryCode,
            onGenerateRecoveryCode = viewModel::generateAndSaveRecoveryCode,
            onLoadLocalRecoveryCode = viewModel::loadLocalRecoveryCode,
            onRestoreWithCode = viewModel::restoreChatsWithRecoveryCode,
            onDismiss = { showChatsRecoveryDialog = false }
        )
    }
}

@Composable
private fun MinimizedCallBanner(
    callState: ActiveCallUiState,
    currentUserId: String,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit
) {
    val session = callState.session
    val peerName = session.peerNameFor(currentUserId)
    val label = if (session.callStatus == CallStatus.CONNECTED) {
        formatCallDuration(callState.elapsedSeconds)
    } else {
        session.callStatus.displayLabel
    }

    Surface(
        color = ChatCallBarBg,
        contentColor = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .testTag("minimized_call_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onToggleMute,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = ChatCallBarMuteBg,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("minimized_call_mute_button")
            ) {
                Icon(
                    imageVector = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (callState.isMuted) "Unmute call" else "Mute call",
                    modifier = Modifier.size(22.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                val qualityLevel = com.example.ui.components.resolveCallQualityLevel(
                    status = session.callStatus,
                    hasMedia = session.callStatus == CallStatus.CONNECTED
                )
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color(qualityLevel.colorHex),
                    modifier = Modifier.size(8.dp)
                ) {}
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (session.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                    contentDescription = null,
                    tint = ChatCallBarGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${peerName.uppercase()} - $label",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    ),
                    color = ChatCallBarGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onEndCall,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = ChatCallBarRed,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("minimized_call_end_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "End call",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private fun iconForDestination(dest: TopDestination, selected: Boolean) = when (dest) {
    TopDestination.CHATS -> if (selected) Icons.Rounded.Forum else Icons.Outlined.Forum
    TopDestination.UPDATES -> if (selected) Icons.Rounded.DonutLarge else Icons.Outlined.DonutLarge
    TopDestination.CALLS -> if (selected) Icons.Rounded.Call else Icons.Outlined.Call
    TopDestination.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}

@Composable
private fun AccountRestrictionScreen(
    title: String,
    message: String,
    isMaintenance: Boolean,
    onSignOut: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = if (isMaintenance) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isMaintenance) Icons.Rounded.Build else Icons.Rounded.Block,
                        contentDescription = null,
                        tint = if (isMaintenance) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Sign Out")
            }
        }
    }
}

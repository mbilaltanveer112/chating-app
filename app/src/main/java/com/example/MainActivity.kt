package com.example

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.call.CallActionType
import com.example.call.CallEventBus
import com.example.core.configureAppCheck
import com.example.security.AppLockController
import com.example.security.ScreenshotEventBus
import com.example.ui.AppNavigation
import com.example.util.NotificationHelper

object WindowSecurityController {
    fun setFlagSecure(activity: Activity?, enabled: Boolean) {
        val window = activity?.window ?: return
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

class MainActivity : FragmentActivity() {

    private var initialChatIdState by mutableStateOf<String?>(null)
    private var initialChatLaunchNonce by mutableStateOf(0L)
    private var screenCaptureCallback: Any? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                AppLockController.onScreenTurnedOff()
                if (AppLockController.isEnabled()) {
                    WindowSecurityController.setFlagSecure(this@MainActivity, true)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Synchronously load App Lock state BEFORE rendering any UI so zero chat frames flash.
        AppLockController.initFromPrefs(this)
        if (AppLockController.isEnabled()) {
            WindowSecurityController.setFlagSecure(this, true)
        }

        // Listen for power button / screen-off immediately while app process is alive.
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }

        // Mandatory: configure App Check with launch intent before UI or Firebase operations
        configureAppCheck(this, intent)

        // Ensure Firestore offline persistence cache is enabled (100 MB LRU) on the named database
        runCatching {
            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance(
                getString(R.string.firestore_database_id)
            )
            db.firestoreSettings = com.google.firebase.firestore.firestoreSettings {
                setLocalCacheSettings(
                    com.google.firebase.firestore.PersistentCacheSettings.newBuilder()
                        .setSizeBytes(100L * 1024L * 1024L)
                        .build()
                )
            }
        }

        // Ensure Android 8+ message & call notification channels are ready immediately on launch
        NotificationHelper.ensureChannel(this)
        NotificationHelper.ensureCallChannels(this)

        enableEdgeToEdge()

        val initialCallId = intent?.getStringExtra(NotificationHelper.EXTRA_CALL_ID)
        val initialCallAction = parseCallAction(intent)
        val launchChatId = extractChatIdFromIntent(intent)
        if (!launchChatId.isNullOrBlank()) {
            initialChatIdState = launchChatId
            initialChatLaunchNonce += 1L
        }

        setContent {
            Surface(modifier = Modifier.fillMaxSize()) {
                AppNavigation(
                    initialChatId = initialChatIdState,
                    initialChatLaunchNonce = initialChatLaunchNonce,
                    initialCallId = initialCallId,
                    initialCallAction = initialCallAction
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val callback = Activity.ScreenCaptureCallback {
                ScreenshotEventBus.onScreenCaptured()
            }
            screenCaptureCallback = callback
            runCatching {
                registerScreenCaptureCallback(mainExecutor, callback)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppLockController.onAppResumed(this)
        if (AppLockController.isEnabled() || AppLockController.isLocked.value) {
            WindowSecurityController.setFlagSecure(this, true)
        }
    }

    override fun onPause() {
        if (!AppLockController.isScreenInteractive(this)) {
            AppLockController.onScreenTurnedOff()
        }
        if (AppLockController.isEnabled()) {
            WindowSecurityController.setFlagSecure(this, true)
        }
        super.onPause()
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            AppLockController.onAppBackgrounded(this)
            if (AppLockController.isEnabled()) {
                WindowSecurityController.setFlagSecure(this, true)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val callback = screenCaptureCallback as? Activity.ScreenCaptureCallback
            if (callback != null) {
                runCatching {
                    unregisterScreenCaptureCallback(callback)
                }
            }
            screenCaptureCallback = null
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            com.example.security.BiometricAuthHelper.clearPromptActiveFlag()
        }
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val chatId = extractChatIdFromIntent(intent)
        if (!chatId.isNullOrBlank()) {
            initialChatIdState = chatId
            initialChatLaunchNonce += 1L
        }
        val callId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_ID)
        val callAction = parseCallAction(intent)
        if (!callId.isNullOrBlank() && callAction != null) {
            CallEventBus.emit(callId, callAction)
        }
    }

    private fun extractChatIdFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        val direct = intent.getStringExtra(NotificationHelper.EXTRA_CHAT_ID)?.trim()
        if (!direct.isNullOrBlank()) return direct
        return intent.extras?.getString("chat_id")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseCallAction(intent: Intent?): CallActionType? {
        val raw = intent?.getStringExtra(NotificationHelper.EXTRA_CALL_ACTION) ?: return null
        return runCatching { CallActionType.valueOf(raw) }.getOrNull()
    }
}

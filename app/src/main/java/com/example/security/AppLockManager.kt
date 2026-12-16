package com.example.security

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.example.notifications.PushNotificationStateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Deterministic App Lock state machine managing screen-off locking, background auto-lock
 * timeouts, cold-start locking, and unlock transitions without storing biometrics or PINs.
 */
class AppLockManager(
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val _config = MutableStateFlow(AppLockConfig())
    val config: StateFlow<AppLockConfig> = _config.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    @Volatile
    private var lastBackgroundedAtElapsedMs: Long? = null

    @Volatile
    private var lockedFromScreenOff: Boolean = false

    @Volatile
    private var hasInitialized: Boolean = false

    @Volatile
    private var hasExplicitlyUnlocked: Boolean = false

    /**
     * Loads persisted App Lock preferences on cold start or resume.
     * When enabled on cold start (or if DataStore reports enabled before any explicit unlock),
     * marks the app locked immediately before any chat frames render.
     */
    @Synchronized
    fun initConfig(initialConfig: AppLockConfig) {
        val wasEnabled = _config.value.enabled
        _config.value = initialConfig
        if (!hasInitialized) {
            hasInitialized = true
            if (initialConfig.enabled) {
                _isLocked.value = true
            }
        } else if (!initialConfig.enabled) {
            unlockInternal()
        } else if (!wasEnabled && !hasExplicitlyUnlocked) {
            _isLocked.value = true
        }
    }

    @Synchronized
    fun updateConfig(nextConfig: AppLockConfig) {
        val wasEnabled = _config.value.enabled
        _config.value = nextConfig
        hasInitialized = true
        if (!nextConfig.enabled) {
            unlockInternal()
        } else if (!wasEnabled && nextConfig.enabled) {
            // Keep current unlocked session active when the user just enabled App Lock,
            // so they can configure timeouts cleanly without getting kicked out mid-dialog.
            lastBackgroundedAtElapsedMs = null
            lockedFromScreenOff = false
        }
    }

    /**
     * Called immediately when the power button turns the screen off (ACTION_SCREEN_OFF)
     * or when lifecycle callbacks observe PowerManager.isInteractive == false.
     */
    @Synchronized
    fun onScreenTurnedOff() {
        if (!_config.value.enabled) return
        lockedFromScreenOff = true
        lastBackgroundedAtElapsedMs = elapsedRealtimeProvider()
        _isLocked.value = true
    }

    /**
     * Called when the app leaves the foreground (onStop / non-config-change).
     * When [isAuthPromptActive] is true and the screen stays interactive, defer locking so
     * system credential/biometric prompts inside settings are not abruptly dismissed.
     * Turning the screen off ALWAYS locks immediately regardless of [isAuthPromptActive].
     */
    @Synchronized
    fun onAppBackgrounded(
        isScreenInteractive: Boolean = true,
        isAuthPromptActive: Boolean = false
    ) {
        if (!_config.value.enabled) return
        if (!isScreenInteractive) {
            lockedFromScreenOff = true
            lastBackgroundedAtElapsedMs = elapsedRealtimeProvider()
            _isLocked.value = true
            return
        }
        if (isAuthPromptActive) {
            return
        }
        lastBackgroundedAtElapsedMs = elapsedRealtimeProvider()
        if (_config.value.timeout == AppLockTimeout.IMMEDIATELY) {
            _isLocked.value = true
        }
    }

    /**
     * Called whenever the activity resumes or returns to foreground.
     */
    @Synchronized
    fun onAppResumed(isScreenInteractive: Boolean = true) {
        val cfg = _config.value
        if (!cfg.enabled) {
            unlockInternal()
            return
        }
        if (!isScreenInteractive) {
            lockedFromScreenOff = true
            _isLocked.value = true
            return
        }
        if (_isLocked.value || lockedFromScreenOff) {
            _isLocked.value = true
            return
        }
        val bgAt = lastBackgroundedAtElapsedMs ?: return
        val elapsed = (elapsedRealtimeProvider() - bgAt).coerceAtLeast(0L)
        if (elapsed >= cfg.timeout.durationMs) {
            _isLocked.value = true
        } else {
            lastBackgroundedAtElapsedMs = null
        }
    }

    @Synchronized
    fun lockNow() {
        if (!_config.value.enabled) return
        lockedFromScreenOff = true
        lastBackgroundedAtElapsedMs = elapsedRealtimeProvider()
        _isLocked.value = true
    }

    @Synchronized
    fun unlock() {
        hasExplicitlyUnlocked = true
        unlockInternal()
    }

    @Synchronized
    fun resetForTests() {
        hasInitialized = false
        hasExplicitlyUnlocked = false
        _config.value = AppLockConfig()
        unlockInternal()
    }

    private fun unlockInternal() {
        _isLocked.value = false
        lockedFromScreenOff = false
        lastBackgroundedAtElapsedMs = null
    }
}

/**
 * Process-wide coordinator bridging Activity lifecycle, ACTION_SCREEN_OFF, and Compose UI.
 */
object AppLockController {
    private val manager = AppLockManager()

    val config: StateFlow<AppLockConfig> = manager.config
    val isLocked: StateFlow<Boolean> = manager.isLocked

    fun isEnabled(): Boolean = manager.config.value.enabled

    fun initFromPrefs(context: Context) {
        val cfg = PushNotificationStateStore.loadAppLockConfig(context)
        manager.initConfig(cfg)
    }

    fun applyConfig(context: Context, nextConfig: AppLockConfig) {
        PushNotificationStateStore.saveAppLockConfig(context, nextConfig)
        manager.updateConfig(nextConfig)
    }

    fun onScreenTurnedOff() {
        manager.onScreenTurnedOff()
    }

    fun onAppBackgrounded(context: Context) {
        manager.onAppBackgrounded(
            isScreenInteractive = isScreenInteractive(context),
            isAuthPromptActive = BiometricAuthHelper.isPromptActive
        )
    }

    fun onAppResumed(context: Context) {
        manager.onAppResumed(isScreenInteractive = isScreenInteractive(context))
    }

    fun lockNow() {
        manager.lockNow()
    }

    fun unlock() {
        manager.unlock()
    }

    fun isScreenInteractive(context: Context): Boolean {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive ?: true
    }
}

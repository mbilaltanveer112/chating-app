package com.example.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockManagerTest {

    @Test
    fun coldStart_whenEnabled_startsLocked() {
        val manager = AppLockManager(elapsedRealtimeProvider = { 1_000L })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.MINUTES_5))
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun coldStart_whenDisabled_startsUnlocked() {
        val manager = AppLockManager(elapsedRealtimeProvider = { 1_000L })
        manager.initConfig(AppLockConfig(enabled = false, timeout = AppLockTimeout.IMMEDIATELY))
        assertFalse(manager.isLocked.value)
    }

    @Test
    fun screenTurnedOff_locksImmediately_evenWithFiveMinuteTimeout() {
        var clock = 10_000L
        val manager = AppLockManager(elapsedRealtimeProvider = { clock })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.MINUTES_5))
        manager.unlock()
        assertFalse(manager.isLocked.value)

        // User presses power button
        manager.onScreenTurnedOff()
        assertTrue(manager.isLocked.value)

        // User immediately turns screen back on 1 second later
        clock += 1_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun backgroundTimeout_immediately_locksOnBackground() {
        var clock = 10_000L
        val manager = AppLockManager(elapsedRealtimeProvider = { clock })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.IMMEDIATELY))
        manager.unlock()

        manager.onAppBackgrounded(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)

        clock += 100L
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun backgroundTimeout_30Seconds_respectsGracePeriodAndLocksAfterExpiry() {
        var clock = 50_000L
        val manager = AppLockManager(elapsedRealtimeProvider = { clock })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.SECONDS_30))
        manager.unlock()

        manager.onAppBackgrounded(isScreenInteractive = true)
        assertFalse(manager.isLocked.value)

        // Return after 20 seconds -> still unlocked
        clock += 20_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertFalse(manager.isLocked.value)

        // Background again and return after 31 seconds -> locked
        manager.onAppBackgrounded(isScreenInteractive = true)
        clock += 31_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun backgroundTimeout_1Minute_and_5Minutes_lockAfterThreshold() {
        var clock = 100_000L
        val manager = AppLockManager(elapsedRealtimeProvider = { clock })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.MINUTES_1))
        manager.unlock()

        manager.onAppBackgrounded(isScreenInteractive = true)
        clock += 59_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertFalse(manager.isLocked.value)

        manager.onAppBackgrounded(isScreenInteractive = true)
        clock += 60_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)

        // Switch to 5 minutes
        manager.unlock()
        manager.updateConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.MINUTES_5))
        manager.onAppBackgrounded(isScreenInteractive = true)
        clock += 299_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertFalse(manager.isLocked.value)

        manager.onAppBackgrounded(isScreenInteractive = true)
        clock += 300_000L
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun unlock_clearsLockAndScreenOffFlag_andDisableUnlocks() {
        val manager = AppLockManager(elapsedRealtimeProvider = { 5_000L })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.IMMEDIATELY))
        assertTrue(manager.isLocked.value)

        manager.onScreenTurnedOff()
        manager.unlock()
        assertFalse(manager.isLocked.value)

        manager.onAppResumed(isScreenInteractive = true)
        assertFalse(manager.isLocked.value)

        manager.lockNow()
        assertTrue(manager.isLocked.value)

        manager.updateConfig(AppLockConfig(enabled = false))
        assertFalse(manager.isLocked.value)
    }

    @Test
    fun backgroundingDuringActiveBiometricPrompt_defersLockOnlyWhileScreenIsOn() {
        var clock = 20_000L
        val manager = AppLockManager(elapsedRealtimeProvider = { clock })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.IMMEDIATELY))
        manager.unlock()
        assertFalse(manager.isLocked.value)

        // System credential prompt pauses/stops Activity while screen stays on -> do NOT lock out prompt
        manager.onAppBackgrounded(isScreenInteractive = true, isAuthPromptActive = true)
        assertFalse(manager.isLocked.value)
        manager.onAppResumed(isScreenInteractive = true)
        assertFalse(manager.isLocked.value)

        // Turning screen OFF while BiometricPrompt is open MUST still lock immediately
        manager.onAppBackgrounded(isScreenInteractive = false, isAuthPromptActive = true)
        assertTrue(manager.isLocked.value)
        clock += 500L
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun asyncDataStoreReconciliation_locksIfEnabledBeforeExplicitUnlock() {
        val manager = AppLockManager(elapsedRealtimeProvider = { 1_000L })
        // Simulate cold start where SharedPreferences returned default disabled
        manager.initConfig(AppLockConfig(enabled = false))
        assertFalse(manager.isLocked.value)

        // DataStore finishes loading enabled=true before user explicitly unlocked
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.MINUTES_5))
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun screenOnWithoutKeyguardUnlock_remainsLockedUntilExplicitUnlock() {
        val manager = AppLockManager(elapsedRealtimeProvider = { 1_000L })
        manager.initConfig(AppLockConfig(enabled = true, timeout = AppLockTimeout.MINUTES_1))
        manager.unlock()

        manager.onScreenTurnedOff()
        assertTrue(manager.isLocked.value)

        // Screen still non-interactive
        manager.onAppResumed(isScreenInteractive = false)
        assertTrue(manager.isLocked.value)

        // Screen turns back on
        manager.onAppResumed(isScreenInteractive = true)
        assertTrue(manager.isLocked.value)

        // Only explicit unlock clears gate
        manager.unlock()
        assertFalse(manager.isLocked.value)
    }
}

package com.example.security

enum class AppLockTimeout(
    val wireValue: String,
    val durationMs: Long,
    val label: String,
    val description: String
) {
    IMMEDIATELY("immediately", 0L, "Immediately", "Lock as soon as you leave PulseChat"),
    SECONDS_30("30_seconds", 30_000L, "30 seconds", "Lock after 30 seconds in the background"),
    MINUTES_1("1_minute", 60_000L, "1 minute", "Lock after 1 minute in the background"),
    MINUTES_5("5_minutes", 300_000L, "5 minutes", "Lock after 5 minutes in the background");

    companion object {
        fun fromWire(value: String?): AppLockTimeout =
            entries.firstOrNull { it.wireValue == value } ?: IMMEDIATELY
    }
}

data class AppLockConfig(
    val enabled: Boolean = false,
    val timeout: AppLockTimeout = AppLockTimeout.IMMEDIATELY,
    val showNotificationPreviews: Boolean = false
)

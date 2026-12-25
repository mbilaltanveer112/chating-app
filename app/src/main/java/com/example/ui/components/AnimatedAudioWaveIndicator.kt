package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Display state for the chat top bar subtitle so voice recording, typing,
 * and presence smoothly animate between each other.
 */
enum class ChatHeaderStatusMode {
    RECORDING,
    RECORDING_PAUSED,
    TYPING,
    PRESENCE
}

/**
 * Resolves the priority order for the chat header subtitle:
 * active voice recording > paused recording > peer typing > online/last-seen presence.
 */
fun resolveChatHeaderStatusMode(
    isRecording: Boolean,
    isRecordingPaused: Boolean,
    isPreviewReady: Boolean,
    othersTyping: Boolean
): ChatHeaderStatusMode = when {
    isRecording && !isPreviewReady && !isRecordingPaused -> ChatHeaderStatusMode.RECORDING
    isRecording && !isPreviewReady && isRecordingPaused -> ChatHeaderStatusMode.RECORDING_PAUSED
    othersTyping -> ChatHeaderStatusMode.TYPING
    else -> ChatHeaderStatusMode.PRESENCE
}

/**
 * Computes normalized bar heights (0.2f..1.0f) for an animated equalizer wave
 * at a given animation phase in radians.
 */
fun computeAudioWaveHeights(
    barCount: Int,
    phaseRadians: Float,
    isActive: Boolean
): List<Float> {
    val safeCount = barCount.coerceIn(3, 9)
    if (!isActive) {
        return List(safeCount) { idx ->
            val centerDist = kotlin.math.abs(idx - (safeCount - 1) / 2f)
            (0.36f - centerDist * 0.05f).coerceIn(0.22f, 0.36f)
        }
    }
    return List(safeCount) { idx ->
        val waveA = sin(phaseRadians + idx * 0.95f)
        val waveB = sin(phaseRadians * 1.4f - idx * 0.65f)
        val combined = (waveA * 0.62f + waveB * 0.38f + 1f) * 0.5f
        (0.22f + combined * 0.78f).coerceIn(0.22f, 1.0f)
    }
}

/**
 * Smooth capsule-bar animated audio-wave indicator used for active voice note
 * recording states and live typing indicators.
 */
@Composable
fun AnimatedAudioWaveIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    barCount: Int = 5,
    barWidth: Dp = 2.5.dp,
    barSpacing: Dp = 2.dp,
    maxHeight: Dp = 14.dp,
    isActive: Boolean = true,
    durationMillis: Int = 920,
    accessibilityLabel: String = "Active audio wave indicator"
) {
    val safeCount = barCount.coerceIn(3, 9)
    val totalWidth = (barWidth * safeCount) + (barSpacing * (safeCount - 1))

    val phase = if (isActive) {
        val transition = rememberInfiniteTransition(label = "audio_wave_indicator")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMillis, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "audio_wave_phase"
        )
        animatedPhase
    } else {
        0f
    }

    val heights = computeAudioWaveHeights(
        barCount = safeCount,
        phaseRadians = phase,
        isActive = isActive
    )

    Canvas(
        modifier = modifier
            .width(totalWidth)
            .height(maxHeight)
            .semantics { contentDescription = accessibilityLabel }
    ) {
        val barWidthPx = barWidth.toPx()
        val gapPx = barSpacing.toPx()
        val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

        heights.forEachIndexed { idx, fraction ->
            val barH = (size.height * fraction).coerceAtLeast(barWidthPx)
            val left = idx * (barWidthPx + gapPx)
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(barWidthPx, barH),
                cornerRadius = corner
            )
        }
    }
}

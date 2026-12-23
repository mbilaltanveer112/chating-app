package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val DEFAULT_WAVEFORM_BARS = listOf(
    24, 42, 68, 36, 82, 58, 94, 46, 72, 34, 86, 52, 64, 40,
    78, 30, 62, 88, 44, 70, 38, 56, 76, 48, 60, 32, 50, 26
)

/**
 * Resamples raw amplitude lists to a consistent number of bars for smooth rendering
 * in both chat message bubbles and the composer preview bar.
 */
fun normalizeWaveformBars(raw: List<Int>, targetCount: Int = 28): List<Int> {
    val safeTarget = targetCount.coerceIn(8, 48)
    if (raw.isEmpty()) {
        return DEFAULT_WAVEFORM_BARS.take(safeTarget).let { list ->
            if (list.size == safeTarget) list
            else List(safeTarget) { idx ->
                DEFAULT_WAVEFORM_BARS[idx % DEFAULT_WAVEFORM_BARS.size]
            }
        }
    }
    if (raw.size == safeTarget) {
        return raw.map { it.coerceIn(12, 100) }
    }
    if (raw.size == 1) {
        val v = raw.first().coerceIn(12, 100)
        return List(safeTarget) { v }
    }
    return List(safeTarget) { idx ->
        val pos = idx.toFloat() * (raw.size - 1) / (safeTarget - 1).coerceAtLeast(1)
        val lo = pos.toInt().coerceIn(0, raw.lastIndex)
        val hi = (lo + 1).coerceIn(0, raw.lastIndex)
        val frac = pos - lo
        val interp = raw[lo] + (raw[hi] - raw[lo]) * frac
        interp.roundToInt().coerceIn(12, 100)
    }
}

/**
 * Interactive audio waveform with smooth playback/recording wave animation
 * and tap-or-drag seekbar scrubbing with a responsive playhead thumb.
 */
@Composable
fun InteractiveAudioWaveform(
    bars: List<Int>,
    progress: Float,
    isPlaying: Boolean,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    isRecordingLive: Boolean = false,
    thumbColor: Color = activeColor,
    barCount: Int = 28,
    waveformHeight: Dp = 28.dp,
    onSeekPreview: ((Float) -> Unit)? = null,
    onSeekCommit: ((Float) -> Unit)? = null,
    scrubbingTestTag: String? = null
) {
    val normalized = remember(bars, barCount) {
        if (isRecordingLive) {
            bars.map { it.coerceIn(12, 100) }
        } else {
            normalizeWaveformBars(bars, barCount)
        }
    }

    val isScrubbable = !isRecordingLive && (onSeekPreview != null || onSeekCommit != null)
    val haptics = LocalHapticFeedback.current

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    val displayProgress = (if (isDragging) dragFraction else progress).coerceIn(0f, 1f)
    val shouldAnimate = isPlaying || isRecordingLive

    val phase = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "voice_waveform_phase")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isRecordingLive) 850 else 1150,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveform_wave_rad"
        )
        anim
    } else {
        0f
    }

    val thumbRadius by animateDpAsState(
        targetValue = when {
            isDragging -> 7.5.dp
            isPlaying || displayProgress > 0f -> 5.5.dp
            else -> 0.dp
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "waveform_thumb_radius"
    )

    val containerModifier = modifier
        .fillMaxWidth()
        .then(if (isScrubbable) Modifier.heightIn(min = 48.dp) else Modifier.height(waveformHeight))
        .then(if (scrubbingTestTag != null) Modifier.testTag(scrubbingTestTag) else Modifier)
        .then(
            if (isScrubbable) {
                Modifier
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(displayProgress, 0f..1f)
                        setProgress(label = "Seek voice note") { target ->
                            val clamped = target.coerceIn(0f, 1f)
                            onSeekPreview?.invoke(clamped)
                            onSeekCommit?.invoke(clamped)
                            true
                        }
                    }
                    .pointerInput(onSeekPreview, onSeekCommit) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f))
                                .coerceIn(0f, 1f)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSeekPreview?.invoke(frac)
                            onSeekCommit?.invoke(frac)
                        }
                    }
                    .pointerInput(onSeekPreview, onSeekCommit) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f))
                                    .coerceIn(0f, 1f)
                                isDragging = true
                                dragFraction = frac
                                lastHapticBucket = (frac * 12f).toInt()
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSeekPreview?.invoke(frac)
                            },
                            onDragEnd = {
                                val finalFrac = dragFraction
                                isDragging = false
                                lastHapticBucket = -1
                                onSeekCommit?.invoke(finalFrac)
                            },
                            onDragCancel = {
                                val finalFrac = dragFraction
                                isDragging = false
                                lastHapticBucket = -1
                                onSeekCommit?.invoke(finalFrac)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f))
                                    .coerceIn(0f, 1f)
                                dragFraction = frac
                                val bucket = (frac * 12f).toInt()
                                if (bucket != lastHapticBucket) {
                                    lastHapticBucket = bucket
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSeekPreview?.invoke(frac)
                            }
                        )
                    }
            } else {
                Modifier
            }
        )

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(waveformHeight)
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val gap = 2.5.dp.toPx()
            val slotCount = if (isRecordingLive) barCount else normalized.size.coerceAtLeast(1)
            val totalGap = gap * (slotCount - 1)
            val barWidth = ((w - totalGap) / slotCount).coerceAtLeast(2.dp.toPx())
            val minBarH = 4.dp.toPx()

            if (isRecordingLive) {
                val visible = normalized.takeLast(slotCount)
                val emptyLeading = (slotCount - visible.size).coerceAtLeast(0)
                for (i in 0 until slotCount) {
                    val x = i * (barWidth + gap)
                    if (i < emptyLeading) {
                        val idleH = minBarH
                        drawRoundRect(
                            color = trackColor.copy(alpha = 0.45f),
                            topLeft = Offset(x, (h - idleH) / 2f),
                            size = Size(barWidth, idleH),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    } else {
                        val ampIdx = i - emptyLeading
                        val baseAmp = visible[ampIdx].coerceIn(12, 100) / 100f
                        val isNewest = ampIdx >= visible.lastIndex - 2
                        val pulse = 1f + 0.14f * sin(phase - i * 0.42f)
                        val barH = (h * baseAmp * pulse).coerceIn(minBarH, h)
                        val alpha = if (isNewest) 1f else 0.72f + 0.28f * (ampIdx.toFloat() / visible.size.coerceAtLeast(1))
                        drawRoundRect(
                            color = activeColor.copy(alpha = alpha.coerceIn(0.4f, 1f)),
                            topLeft = Offset(x, (h - barH) / 2f),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            } else {
                val playheadX = displayProgress * w
                normalized.forEachIndexed { idx, amp ->
                    val x = idx * (barWidth + gap)
                    val centerNorm = (x + barWidth / 2f) / w
                    val isPlayed = centerNorm <= displayProgress && (isPlaying || isDragging || displayProgress > 0f)
                    val distToHead = abs(centerNorm - displayProgress)

                    val dynamicScale = when {
                        isPlaying && distToHead < 0.18f -> {
                            val proximity = 1f - (distToHead / 0.18f)
                            1f + (0.28f * proximity) * (0.5f + 0.5f * sin(phase * 1.4f - idx * 0.7f))
                        }
                        isPlaying && isPlayed -> {
                            1f + 0.12f * sin(phase - idx * 0.52f)
                        }
                        isDragging && distToHead < 0.08f -> 1.18f
                        else -> 1f
                    }

                    val baseFrac = (amp.coerceIn(12, 100) / 100f)
                    val barH = (h * baseFrac * dynamicScale).coerceIn(minBarH, h)
                    val y = (h - barH) / 2f

                    drawRoundRect(
                        color = if (isPlayed) activeColor else trackColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }

                // Responsive playhead thumb for seekbar feedback
                val thumbPx = thumbRadius.toPx()
                if (thumbPx > 0.5f) {
                    val clampedX = playheadX.coerceIn(thumbPx, (w - thumbPx).coerceAtLeast(thumbPx))
                    val centerY = h / 2f
                    if (isDragging || isPlaying) {
                        drawCircle(
                            color = thumbColor.copy(alpha = if (isDragging) 0.28f else 0.18f),
                            radius = thumbPx * if (isDragging) 1.75f else 1.45f,
                            center = Offset(clampedX, centerY)
                        )
                    }
                    drawCircle(
                        color = thumbColor,
                        radius = thumbPx,
                        center = Offset(clampedX, centerY)
                    )
                }
            }
        }
    }
}

/**
 * Softly pulsing recording indicator dot used inside the live voice composer pill.
 */
@Composable
fun RecordingLiveDot(
    color: Color,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val scaleAlpha = if (isActive) {
        val transition = rememberInfiniteTransition(label = "rec_dot_pulse")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650),
                repeatMode = RepeatMode.Reverse
            ),
            label = "rec_dot_alpha"
        )
        a
    } else {
        0.5f
    }
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = scaleAlpha))
    )
}

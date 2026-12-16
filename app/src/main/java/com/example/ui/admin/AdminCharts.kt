package com.example.ui.admin

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminChartPoint
import kotlin.math.roundToInt

/**
 * Interactive Recharts-inspired Area/Line chart built in Jetpack Compose Canvas with
 * dashed CartesianGrid, Y-axis ticks, smooth cubic Bezier curve, gradient fill,
 * and interactive tap/drag crosshair tooltip scrubbing.
 */
@Composable
fun AdminLineTrendChart(
    title: String,
    subtitle: String,
    points: List<AdminChartPoint>,
    lineColor: Color = AdminTokens.AccentCyan,
    metricUnit: String = "count",
    emptyMessage: String = "No recorded data for this window yet.",
    modifier: Modifier = Modifier,
    headerActions: (@Composable () -> Unit)? = null
) {
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
    var animateTrigger by remember(points) { mutableStateOf(false) }
    LaunchedEffect(points) { animateTrigger = true }
    val animProgress by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "area_chart_reveal"
    )

    val maxVal = (points.maxOfOrNull { it.value } ?: 1f).coerceAtLeast(1f)
    val activeIdx = selectedIdx?.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = activeIdx?.let { points.getOrNull(it) }

    AdminPanelCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.TextMuted
                )
            }
            if (headerActions != null) {
                headerActions()
            } else {
                val latest = points.lastOrNull()?.value?.roundToInt() ?: 0
                AdminStatusPill(label = "Latest: $latest", color = lineColor)
            }
        }

        if (points.isEmpty()) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodySmall,
                color = AdminTokens.TextMuted,
                modifier = Modifier.padding(vertical = 18.dp)
            )
            return@AdminPanelCard
        }

        // Interactive Tooltip Banner (Recharts-style hover/scrub tooltip)
        ChartScrubTooltipRow(
            selectedPoint = activePoint,
            defaultHint = "Tap or drag across chart to inspect daily values",
            accent = lineColor,
            metricUnit = metricUnit
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YAxisTickColumn(maxValue = maxVal)

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(156.dp)
                    .padding(top = 6.dp, start = 8.dp, end = 4.dp)
                    .semantics {
                        contentDescription = "$title chart with ${points.size} data points"
                    }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            selectedIdx = nearestIndex(offset.x, size.width.toFloat(), points.size)
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragEnd = {},
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                selectedIdx = nearestIndex(
                                    change.position.x,
                                    size.width.toFloat(),
                                    points.size
                                )
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val padTop = 10f
                val padBottom = 14f
                val usableH = (h - padTop - padBottom).coerceAtLeast(1f)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                // Dashed CartesianGrid horizontal lines
                for (i in 0..3) {
                    val y = padTop + (usableH / 3f) * i
                    drawLine(
                        color = AdminTokens.BorderSubtle.copy(alpha = 0.7f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2f,
                        pathEffect = dashEffect
                    )
                }

                val count = points.size
                val stepX = if (count > 1) w / (count - 1).toFloat() else w
                val coords = points.mapIndexed { idx, pt ->
                    val x = if (count == 1) w / 2f else idx * stepX
                    val ratio = ((pt.value / maxVal) * animProgress).coerceIn(0f, 1f)
                    val y = padTop + usableH * (1f - ratio)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val fillPath = Path().apply {
                        moveTo(coords.first().x, padTop + usableH)
                        lineTo(coords.first().x, coords.first().y)
                        for (i in 0 until coords.lastIndex) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                        lineTo(coords.last().x, padTop + usableH)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.34f), lineColor.copy(alpha = 0.02f))
                        )
                    )

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 0 until coords.lastIndex) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )
                }

                // Active vertical crosshair line
                if (activeIdx != null && activeIdx in coords.indices) {
                    val activeCoord = coords[activeIdx]
                    drawLine(
                        color = lineColor.copy(alpha = 0.7f),
                        start = Offset(activeCoord.x, padTop),
                        end = Offset(activeCoord.x, padTop + usableH),
                        strokeWidth = 2f,
                        pathEffect = dashEffect
                    )
                }

                coords.forEachIndexed { idx, pt ->
                    val isSelected = idx == activeIdx
                    if (isSelected) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.25f),
                            radius = 14f,
                            center = pt
                        )
                    }
                    drawCircle(
                        color = AdminTokens.BgSurface,
                        radius = if (isSelected) 8.5f else 6.5f,
                        center = pt
                    )
                    drawCircle(
                        color = lineColor,
                        radius = if (isSelected) 5.5f else 4f,
                        center = pt
                    )
                }
            }
        }

        XAxisLabelsRow(points = points, activeIdx = activeIdx, accent = lineColor)
    }
}

/**
 * Interactive Recharts-inspired Bar chart with dashed CartesianGrid, Y-axis ticks,
 * optional overlay trend curve, and tap/drag tooltip inspection.
 */
@Composable
fun AdminBarTrendChart(
    title: String,
    subtitle: String,
    points: List<AdminChartPoint>,
    barColor: Color = AdminTokens.AccentIndigo,
    trendOverlayColor: Color? = null,
    metricUnit: String = "count",
    emptyMessage: String = "No metrics available yet.",
    modifier: Modifier = Modifier,
    headerActions: (@Composable () -> Unit)? = null
) {
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
    var animateTrigger by remember(points) { mutableStateOf(false) }
    LaunchedEffect(points) { animateTrigger = true }
    val animProgress by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "bar_chart_reveal"
    )

    val maxVal = (points.maxOfOrNull { it.value } ?: 1f).coerceAtLeast(1f)
    val activeIdx = selectedIdx?.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = activeIdx?.let { points.getOrNull(it) }

    AdminPanelCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.TextMuted
                )
            }
            headerActions?.invoke()
        }

        if (points.isEmpty()) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodySmall,
                color = AdminTokens.TextMuted,
                modifier = Modifier.padding(vertical = 16.dp)
            )
            return@AdminPanelCard
        }

        ChartScrubTooltipRow(
            selectedPoint = activePoint,
            defaultHint = "Tap or drag a bar to inspect period breakdown",
            accent = barColor,
            metricUnit = metricUnit
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            YAxisTickColumn(maxValue = maxVal)

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(144.dp)
                    .padding(top = 6.dp, start = 8.dp, end = 4.dp)
                    .semantics {
                        contentDescription = "$title bar chart with ${points.size} bars"
                    }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            selectedIdx = nearestBarIndex(offset.x, size.width.toFloat(), points.size)
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                selectedIdx = nearestBarIndex(
                                    change.position.x,
                                    size.width.toFloat(),
                                    points.size
                                )
                            }
                        )
                    }
            ) {
                val slotW = size.width / points.size.coerceAtLeast(1)
                val barW = (slotW * 0.52f).coerceIn(10f, 38f)
                val padTop = 8f
                val usableH = (size.height - padTop - 8f).coerceAtLeast(1f)
                val baseLineY = padTop + usableH
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                for (i in 0..3) {
                    val y = padTop + (usableH / 3f) * i
                    drawLine(
                        color = AdminTokens.BorderSubtle.copy(alpha = if (i == 3) 1f else 0.65f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (i == 3) 1.5f else 1.1f,
                        pathEffect = if (i == 3) null else dashEffect
                    )
                }

                val barTopCenters = mutableListOf<Offset>()
                points.forEachIndexed { idx, pt ->
                    val x = idx * slotW + (slotW - barW) / 2f
                    val ratio = ((pt.value / maxVal) * animProgress).coerceIn(0f, 1f)
                    val barH = (usableH * ratio).coerceAtLeast(if (pt.value > 0f) 6f else 2f)
                    val topY = baseLineY - barH
                    barTopCenters += Offset(x + barW / 2f, topY)

                    val isSelected = idx == activeIdx
                    val effectiveColor = when {
                        pt.value <= 0f -> AdminTokens.BorderSubtle
                        isSelected -> barColor
                        activeIdx != null -> barColor.copy(alpha = 0.52f)
                        else -> barColor
                    }
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(effectiveColor, effectiveColor.copy(alpha = 0.72f))
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                }

                if (trendOverlayColor != null && barTopCenters.size >= 2) {
                    val trendPath = Path().apply {
                        moveTo(barTopCenters.first().x, barTopCenters.first().y)
                        for (i in 0 until barTopCenters.lastIndex) {
                            val p0 = barTopCenters[i]
                            val p1 = barTopCenters[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }
                    drawPath(
                        path = trendPath,
                        color = trendOverlayColor,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                    )
                    barTopCenters.forEach { center ->
                        drawCircle(color = AdminTokens.BgSurface, radius = 5f, center = center)
                        drawCircle(color = trendOverlayColor, radius = 3.2f, center = center)
                    }
                }
            }
        }

        XAxisLabelsRow(points = points, activeIdx = activeIdx, accent = barColor)
    }
}

@Composable
private fun YAxisTickColumn(maxValue: Float) {
    val maxInt = maxValue.roundToInt().coerceAtLeast(1)
    val midInt = (maxInt / 2f).roundToInt()
    Column(
        modifier = Modifier.height(144.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = "$maxInt",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = AdminTokens.TextMuted
        )
        Text(
            text = "$midInt",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = AdminTokens.TextMuted
        )
        Text(
            text = "0",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = AdminTokens.TextMuted
        )
    }
}

@Composable
private fun XAxisLabelsRow(
    points: List<AdminChartPoint>,
    activeIdx: Int?,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        points.forEachIndexed { idx, pt ->
            val isSelected = idx == activeIdx
            Text(
                text = "${pt.label}\n${pt.value.roundToInt()}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                ),
                color = if (isSelected) accent else AdminTokens.TextMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun ChartScrubTooltipRow(
    selectedPoint: AdminChartPoint?,
    defaultHint: String,
    accent: Color,
    metricUnit: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AdminTokens.BgElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selectedPoint != null) accent.copy(alpha = 0.55f) else AdminTokens.BorderSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedPoint != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(accent, CircleShape)
                    )
                    Text(
                        text = selectedPoint.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = AdminTokens.TextPrimary
                    )
                }
                Text(
                    text = "${selectedPoint.value.roundToInt()} $metricUnit",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    fontFamily = FontFamily.Monospace,
                    color = accent
                )
            } else {
                Text(
                    text = defaultHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminTokens.TextMuted
                )
            }
        }
    }
}

private fun nearestIndex(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0f) return 0
    val stepX = width / (count - 1).toFloat()
    return (x / stepX).roundToInt().coerceIn(0, count - 1)
}

private fun nearestBarIndex(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0f) return 0
    val slotW = width / count.toFloat()
    return (x / slotW).toInt().coerceIn(0, count - 1)
}

data class DonutSegment(
    val label: String,
    val count: Int,
    val color: Color
)

@Composable
fun AdminDonutBreakdownCard(
    title: String,
    subtitle: String,
    segments: List<DonutSegment>
) {
    val total = segments.sumOf { it.count }
    AdminPanelCard {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = AdminTokens.TextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = AdminTokens.TextMuted
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(110.dp)
            ) {
                Canvas(modifier = Modifier.size(104.dp)) {
                    val strokeW = 16.dp.toPx()
                    if (total <= 0) {
                        drawArc(
                            color = AdminTokens.BorderSubtle,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeW)
                        )
                    } else {
                        var startAngle = -90f
                        segments.forEach { seg ->
                            if (seg.count > 0) {
                                val sweep = (seg.count.toFloat() / total.toFloat()) * 360f
                                drawArc(
                                    color = seg.color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$total",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = AdminTokens.TextPrimary
                    )
                    Text(
                        text = "Total",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminTokens.TextMuted
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                segments.forEach { seg ->
                    val pct = if (total > 0) ((seg.count * 100f) / total).toInt() else 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(seg.color, CircleShape)
                            )
                            Text(
                                text = seg.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextSecondary
                            )
                        }
                        Text(
                            text = "${seg.count} ($pct%)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = AdminTokens.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

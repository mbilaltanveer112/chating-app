package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.ChatWallpaperStore
import com.example.ui.theme.ChatAccentOption
import com.example.ui.theme.ChatBackgroundOption
import com.example.ui.theme.ChatIncomingWhite
import com.example.ui.theme.ChatInkDark
import com.example.ui.theme.ChatMutedSecondary
import com.example.ui.theme.ChatOutgoingMint
import com.example.ui.theme.ChatThemePreference
import com.example.ui.theme.WallpaperCategory
import com.example.ui.theme.WallpaperIntensity
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders any gradient, solid, geometric pattern, or local gallery photo wallpaper.
 * Scales geometry automatically when [compact] is true (e.g. swatch thumbnails).
 */
@Composable
fun ChatWallpaperCanvas(
    background: ChatBackgroundOption,
    accent: Color,
    isDarkTheme: Boolean,
    intensity: WallpaperIntensity = WallpaperIntensity.BALANCED,
    customImageKey: String? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val baseBg = MaterialTheme.colorScheme.background
    val strength = intensity.scaleFactor
    val patternScale = if (compact) 0.48f else 1f

    fun a(base: Float): Float = (base * strength).coerceIn(0f, 0.85f)

    Box(modifier = modifier.background(baseBg)) {
        when (background) {
            ChatBackgroundOption.DEFAULT -> {
                Box(modifier = Modifier.fillMaxSize().background(baseBg))
            }
            ChatBackgroundOption.CLASSIC_DOODLE -> {
                WhatsAppDoodleWallpaper(modifier = Modifier.fillMaxSize())
            }
            ChatBackgroundOption.CUSTOM_IMAGE -> {
                val imageFile = remember(customImageKey) {
                    ChatWallpaperStore.resolveFile(context, customImageKey)
                }
                if (imageFile != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imageFile)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Chat gallery wallpaper",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    val scrimAlpha = when (intensity) {
                        WallpaperIntensity.SUBTLE -> if (isDarkTheme) 0.56f else 0.46f
                        WallpaperIntensity.BALANCED -> if (isDarkTheme) 0.30f else 0.22f
                        WallpaperIntensity.VIVID -> if (isDarkTheme) 0.10f else 0.06f
                    }
                    val scrimColor = if (isDarkTheme) Color.Black else Color.White
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(scrimColor.copy(alpha = scrimAlpha))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        accent.copy(alpha = if (isDarkTheme) 0.20f else 0.14f),
                                        baseBg
                                    )
                                )
                            )
                    )
                }
            }
            ChatBackgroundOption.SOFT_TINT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accent.copy(alpha = a(if (isDarkTheme) 0.24f else 0.20f)),
                                    baseBg,
                                    accent.copy(alpha = a(if (isDarkTheme) 0.18f else 0.15f))
                                )
                            )
                        )
                )
            }
            ChatBackgroundOption.AURORA_GLOW -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = a(if (isDarkTheme) 0.34f else 0.26f)),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.16f),
                            radius = size.maxDimension * 0.62f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = a(if (isDarkTheme) 0.24f else 0.20f)),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.15f, size.height * 0.82f),
                            radius = size.maxDimension * 0.58f
                        )
                    )
                }
            }
            ChatBackgroundOption.OCEAN_MIST -> {
                val c1 = if (isDarkTheme) Color(0xFF0D9488) else Color(0xFF14B8A6)
                val c2 = if (isDarkTheme) Color(0xFF1D4ED8) else Color(0xFF3B82F6)
                val c3 = if (isDarkTheme) Color(0xFF312E81) else Color(0xFF818CF8)
                MultiStopGradientLayer(c1, c2, c3, baseBg, isDarkTheme, a(if (isDarkTheme) 0.34f else 0.30f))
            }
            ChatBackgroundOption.SUNSET_WARMTH -> {
                val c1 = if (isDarkTheme) Color(0xFFF97316) else Color(0xFFFB923C)
                val c2 = if (isDarkTheme) Color(0xFFEC4899) else Color(0xFFF472B6)
                val c3 = if (isDarkTheme) Color(0xFF6D28D9) else Color(0xFFA78BFA)
                MultiStopGradientLayer(c1, c2, c3, baseBg, isDarkTheme, a(if (isDarkTheme) 0.32f else 0.30f))
            }
            ChatBackgroundOption.FOREST_DUSK -> {
                val c1 = if (isDarkTheme) Color(0xFF059669) else Color(0xFF34D399)
                val c2 = if (isDarkTheme) Color(0xFF0F766E) else Color(0xFF2DD4BF)
                val c3 = if (isDarkTheme) Color(0xFF1E3A2F) else Color(0xFFA3E635)
                MultiStopGradientLayer(c1, c2, c3, baseBg, isDarkTheme, a(if (isDarkTheme) 0.34f else 0.28f))
            }
            ChatBackgroundOption.MIDNIGHT_VELVET -> {
                val c1 = if (isDarkTheme) Color(0xFF4338CA) else Color(0xFF818CF8)
                val c2 = if (isDarkTheme) Color(0xFF5B21B6) else Color(0xFFA78BFA)
                val c3 = if (isDarkTheme) Color(0xFF0F172A) else Color(0xFFCBD5E1)
                MultiStopGradientLayer(c1, c2, c3, baseBg, isDarkTheme, a(if (isDarkTheme) 0.38f else 0.30f))
            }
            ChatBackgroundOption.ROSE_QUARTZ -> {
                val c1 = if (isDarkTheme) Color(0xFFBE185D) else Color(0xFFF472B6)
                val c2 = if (isDarkTheme) Color(0xFF9D174D) else Color(0xFFFB7185)
                val c3 = if (isDarkTheme) Color(0xFF4C1D95) else Color(0xFFC084FC)
                MultiStopGradientLayer(c1, c2, c3, baseBg, isDarkTheme, a(if (isDarkTheme) 0.32f else 0.30f))
            }
            ChatBackgroundOption.SAND_DUNE -> {
                val c1 = if (isDarkTheme) Color(0xFFB45309) else Color(0xFFFBBF24)
                val c2 = if (isDarkTheme) Color(0xFF9A3412) else Color(0xFFFB923C)
                val c3 = if (isDarkTheme) Color(0xFF44403C) else Color(0xFFD6D3D1)
                MultiStopGradientLayer(c1, c2, c3, baseBg, isDarkTheme, a(if (isDarkTheme) 0.30f else 0.30f))
            }
            ChatBackgroundOption.WORK_GRID -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = a(if (isDarkTheme) 0.12f else 0.08f)),
                                Color.Transparent
                            )
                        )
                    )
                    val step = (32.dp.toPx() * patternScale).coerceAtLeast(10f)
                    val lineColor = accent.copy(alpha = a(if (isDarkTheme) 0.16f else 0.14f))
                    val strokeW = (1.dp.toPx() * if (compact) 0.7f else 1f)
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeW)
                        x += step
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = strokeW)
                        y += step
                    }
                }
            }
            ChatBackgroundOption.PERSONAL_WAVES -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = a(if (isDarkTheme) 0.16f else 0.10f)),
                                Color.Transparent,
                                accent.copy(alpha = a(if (isDarkTheme) 0.14f else 0.08f))
                            )
                        )
                    )
                    val strokeColor = accent.copy(alpha = a(if (isDarkTheme) 0.18f else 0.17f))
                    val waveSpacing = (68.dp.toPx() * patternScale).coerceAtLeast(18f)
                    val amplitude = (15.dp.toPx() * patternScale).coerceAtLeast(4f)
                    var baseY = waveSpacing * 0.5f
                    var waveIndex = 0
                    val stepX = if (compact) 8f else 18f
                    while (baseY < size.height + waveSpacing) {
                        val path = Path()
                        var x = 0f
                        val phase = waveIndex * 0.9f
                        path.moveTo(0f, baseY + sin(phase) * amplitude)
                        while (x <= size.width) {
                            val y = baseY + sin((x / size.width.coerceAtLeast(1f)) * 6.283f + phase) * amplitude
                            path.lineTo(x, y)
                            x += stepX
                        }
                        drawPath(path, strokeColor, style = Stroke(width = if (compact) 1.dp.toPx() else 1.5.dp.toPx()))
                        baseY += waveSpacing
                        waveIndex += 1
                    }
                }
            }
            ChatBackgroundOption.DOT_MATRIX -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = a(if (isDarkTheme) 0.14f else 0.10f)), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.2f),
                            radius = size.maxDimension * 0.7f
                        )
                    )
                    val spacing = (28.dp.toPx() * patternScale).coerceAtLeast(11f)
                    val dotRadius = (2.1.dp.toPx() * if (compact) 0.75f else 1f)
                    val dotColor = accent.copy(alpha = a(if (isDarkTheme) 0.22f else 0.20f))
                    var row = 0
                    var y = spacing * 0.5f
                    while (y < size.height + spacing) {
                        val offsetX = if (row % 2 == 0) 0f else spacing * 0.5f
                        var x = offsetX
                        while (x < size.width + spacing) {
                            drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                            x += spacing
                        }
                        y += spacing * 0.86f
                        row++
                    }
                }
            }
            ChatBackgroundOption.HEX_MESH -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = (24.dp.toPx() * patternScale).coerceAtLeast(9f)
                    val strokeColor = accent.copy(alpha = a(if (isDarkTheme) 0.17f else 0.16f))
                    val strokeW = if (compact) 0.8.dp.toPx() else 1.1.dp.toPx()
                    val dx = r * 1.5f
                    val dy = r * 1.732f
                    var col = 0
                    var cx = 0f
                    while (cx < size.width + r * 2) {
                        var cy = if (col % 2 == 0) 0f else dy * 0.5f
                        while (cy < size.height + r * 2) {
                            drawHexagon(Offset(cx, cy), r * 0.92f, strokeColor, strokeW)
                            cy += dy
                        }
                        cx += dx
                        col++
                    }
                }
            }
            ChatBackgroundOption.DIAGONAL_STRIPES -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = a(if (isDarkTheme) 0.12f else 0.08f)),
                                Color.Transparent
                            )
                        )
                    )
                    val spacing = (22.dp.toPx() * patternScale).coerceAtLeast(8f)
                    val strokeColor = accent.copy(alpha = a(if (isDarkTheme) 0.16f else 0.14f))
                    val strokeW = if (compact) 0.9.dp.toPx() else 1.2.dp.toPx()
                    var startX = -size.height
                    while (startX < size.width + size.height) {
                        drawLine(
                            color = strokeColor,
                            start = Offset(startX, 0f),
                            end = Offset(startX + size.height * 0.8f, size.height),
                            strokeWidth = strokeW
                        )
                        startX += spacing
                    }
                }
            }
            ChatBackgroundOption.CONTOUR_RINGS -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeColor = accent.copy(alpha = a(if (isDarkTheme) 0.18f else 0.16f))
                    val strokeW = if (compact) 0.85.dp.toPx() else 1.2.dp.toPx()
                    val step = (30.dp.toPx() * patternScale).coerceAtLeast(9f)
                    val centers = listOf(
                        Offset(size.width * 0.18f, size.height * 0.22f),
                        Offset(size.width * 0.86f, size.height * 0.74f)
                    )
                    centers.forEachIndexed { idx, center ->
                        var radius = step
                        val maxR = size.maxDimension * (if (idx == 0) 0.58f else 0.52f)
                        while (radius < maxR) {
                            drawCircle(
                                color = strokeColor,
                                radius = radius,
                                center = center,
                                style = Stroke(width = strokeW)
                            )
                            radius += step
                        }
                    }
                }
            }
            ChatBackgroundOption.DIAMOND_LATTICE -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = (34.dp.toPx() * patternScale).coerceAtLeast(11f)
                    val lineColor = accent.copy(alpha = a(if (isDarkTheme) 0.16f else 0.14f))
                    val strokeW = if (compact) 0.75.dp.toPx() else 1.dp.toPx()
                    var x = -size.height
                    while (x <= size.width + size.height) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = strokeW)
                        drawLine(lineColor, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = strokeW)
                        x += step
                    }
                }
            }
            ChatBackgroundOption.CONSTELLATION -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                (if (isDarkTheme) Color(0xFF1E1B4B) else accent).copy(alpha = a(if (isDarkTheme) 0.26f else 0.11f)),
                                Color.Transparent
                            )
                        )
                    )
                    val starColor = accent.copy(alpha = a(if (isDarkTheme) 0.36f else 0.28f))
                    val linkColor = accent.copy(alpha = a(if (isDarkTheme) 0.14f else 0.12f))
                    val coords = listOf(
                        0.12f to 0.14f, 0.28f to 0.22f, 0.48f to 0.10f, 0.74f to 0.18f, 0.88f to 0.30f,
                        0.18f to 0.44f, 0.38f to 0.50f, 0.62f to 0.40f, 0.82f to 0.56f,
                        0.10f to 0.72f, 0.30f to 0.80f, 0.55f to 0.70f, 0.76f to 0.86f, 0.90f to 0.74f,
                        0.45f to 0.90f, 0.22f to 0.92f
                    ).map { (fx, fy) -> Offset(fx * size.width, fy * size.height) }
                    val edges = listOf(
                        0 to 1, 1 to 2, 2 to 3, 3 to 4, 1 to 6, 5 to 6, 6 to 7, 7 to 8,
                        5 to 9, 9 to 10, 10 to 11, 11 to 12, 12 to 13, 10 to 14, 14 to 15, 7 to 3
                    )
                    val strokeW = if (compact) 0.7.dp.toPx() else 0.9.dp.toPx()
                    edges.forEach { (i, j) ->
                        drawLine(linkColor, coords[i], coords[j], strokeWidth = strokeW, cap = StrokeCap.Round)
                    }
                    coords.forEachIndexed { idx, pt ->
                        val rad = ((if (idx % 3 == 0) 2.6.dp else 1.7.dp).toPx() * if (compact) 0.7f else 1f)
                        drawCircle(starColor, radius = rad, center = pt)
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiStopGradientLayer(
    c1: Color,
    c2: Color,
    c3: Color,
    baseBg: Color,
    isDarkTheme: Boolean,
    alpha: Float
) {
    val overlayAlpha = alpha.coerceIn(0f, 0.68f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    c1.copy(alpha = overlayAlpha),
                    c2.copy(alpha = overlayAlpha * 0.76f),
                    c3.copy(alpha = overlayAlpha * 0.88f)
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    c1.copy(alpha = overlayAlpha * (if (isDarkTheme) 0.45f else 0.35f)),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.82f, size.height * 0.14f),
                radius = size.maxDimension * 0.65f
            )
        )
        drawRect(color = baseBg.copy(alpha = if (isDarkTheme) 0.12f else 0.06f))
    }
}

private fun DrawScope.drawHexagon(center: Offset, radius: Float, color: Color, strokeWidth: Float) {
    val path = Path()
    for (i in 0 until 6) {
        val angle = (PI / 3.0) * i
        val x = center.x + radius * cos(angle).toFloat()
        val y = center.y + radius * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color, style = Stroke(width = strokeWidth))
}

@Composable
private fun AddGalleryPhotoCard(
    accent: Color,
    isImporting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !isImporting, onClick = onClick)
            .padding(2.dp)
            .testTag("pick_gallery_wallpaper_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = accent.copy(alpha = 0.55f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()),
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
                    )
                )
            }
            if (isImporting) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.4.dp,
                    modifier = Modifier.size(26.dp)
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = "Choose photo from gallery",
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "Gallery",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
        }
        Text(
            text = "Add Photo",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun WallpaperThumbnailCard(
    option: ChatBackgroundOption,
    accent: Color,
    onAccent: Color,
    intensity: WallpaperIntensity,
    isDarkTheme: Boolean,
    selected: Boolean,
    customImageKey: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "wallpaper_card_scale"
    )
    val useClassicLight = option == ChatBackgroundOption.CLASSIC_DOODLE
    val incomingBubble = if (useClassicLight) ChatIncomingWhite else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
    val outgoingBubble = if (useClassicLight) ChatOutgoingMint else accent.copy(alpha = 0.95f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("wallpaper_option_${option.wireKey}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            ChatWallpaperCanvas(
                background = option,
                accent = accent,
                isDarkTheme = isDarkTheme,
                intensity = intensity,
                customImageKey = customImageKey,
                compact = true,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(incomingBubble)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.50f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(outgoingBubble)
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "${option.label} selected",
                        tint = onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Text(
            text = option.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Full-featured custom chat wallpaper picker bottom sheet with gallery photo import
 * (via zero-permission Android Photo Picker), gradient & pattern galleries, intensity control,
 * and live conversation preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatWallpaperPickerSheet(
    title: String,
    subtitle: String,
    initialTheme: ChatThemePreference,
    isDarkTheme: Boolean,
    onApplyTheme: (ChatThemePreference?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialTheme) { mutableStateOf(initialTheme) }
    var selectedCategory by remember { mutableStateOf(WallpaperCategory.ALL) }
    var isImportingPhoto by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var tempImportedKeys by remember { mutableStateOf<List<String>>(emptyList()) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importError = null
        isImportingPhoto = true
        scope.launch {
            val savedKey = ChatWallpaperStore.importFromUri(context, uri)
            isImportingPhoto = false
            if (savedKey != null) {
                tempImportedKeys = tempImportedKeys + savedKey
                draft = draft.copy(
                    background = ChatBackgroundOption.CUSTOM_IMAGE,
                    customImageKey = savedKey
                )
            } else {
                importError = "Couldn't load that image. Please try another photo."
            }
        }
    }

    fun cleanupUnappliedTempFiles(keepKey: String?) {
        val toDelete = tempImportedKeys.filter { it != keepKey }
        if (toDelete.isNotEmpty()) {
            scope.launch {
                toDelete.forEach { ChatWallpaperStore.deleteByKey(context, it) }
            }
        }
    }

    fun dismissAndCleanup() {
        cleanupUnappliedTempFiles(keepKey = null)
        onDismiss()
    }

    val previewAccent = draft.accent.accentColor(isDarkTheme)
    val previewOnAccent = draft.accent.onAccentColor(isDarkTheme)
    val hasGalleryPhoto = !draft.customImageKey.isNullOrBlank()
    val showAddGalleryCard = selectedCategory == WallpaperCategory.ALL || selectedCategory == WallpaperCategory.GALLERY

    val filteredOptions = remember(selectedCategory, hasGalleryPhoto) {
        val base = when (selectedCategory) {
            WallpaperCategory.ALL -> ChatBackgroundOption.entries
            else -> ChatBackgroundOption.entries.filter { it.category == selectedCategory }
        }
        base.filter { opt ->
            opt != ChatBackgroundOption.CUSTOM_IMAGE || hasGalleryPhoto
        }
    }

    val isPhotoActive = draft.background == ChatBackgroundOption.CUSTOM_IMAGE && hasGalleryPhoto

    ModalBottomSheet(
        onDismissRequest = ::dismissAndCleanup,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("chat_wallpaper_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = previewAccent.copy(alpha = 0.16f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = previewAccent
                            )
                        }
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = ::dismissAndCleanup) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close wallpaper picker")
                }
            }

            // Live conversation preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = 1.dp,
                        color = previewAccent.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(20.dp)
                    )
            ) {
                ChatWallpaperCanvas(
                    background = draft.background,
                    accent = previewAccent,
                    isDarkTheme = isDarkTheme,
                    intensity = draft.intensity,
                    customImageKey = draft.customImageKey,
                    modifier = Modifier.fillMaxSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    val useClassicLight = draft.accent == ChatAccentOption.CLASSIC
                    val incomingBg = if (useClassicLight) ChatIncomingWhite else MaterialTheme.colorScheme.surfaceVariant
                    val incomingText = if (useClassicLight) ChatInkDark else MaterialTheme.colorScheme.onSurface
                    val outgoingBg = if (useClassicLight) ChatOutgoingMint else previewAccent
                    val outgoingText = if (useClassicLight) ChatInkDark else previewOnAccent
                    val labelColor = if (draft.background == ChatBackgroundOption.CLASSIC_DOODLE) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                    val intensityDisplay = if (isPhotoActive) {
                        when (draft.intensity) {
                            WallpaperIntensity.SUBTLE -> "Dimmed"
                            WallpaperIntensity.BALANCED -> "Balanced"
                            WallpaperIntensity.VIVID -> "Clear"
                        }
                    } else draft.intensity.label

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isPhotoActive) MaterialTheme.colorScheme.surface.copy(alpha = 0.78f) else Color.Transparent
                        ) {
                            Text(
                                text = "${draft.background.label} • ${draft.background.subtitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPhotoActive) MaterialTheme.colorScheme.onSurface else labelColor,
                                modifier = Modifier.padding(horizontal = if (isPhotoActive) 8.dp else 0.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isPhotoActive) MaterialTheme.colorScheme.surface.copy(alpha = 0.78f) else Color.Transparent
                        ) {
                            Text(
                                text = intensityDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = previewAccent,
                                modifier = Modifier.padding(horizontal = if (isPhotoActive) 8.dp else 0.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = incomingBg,
                            shadowElevation = 0.8.dp
                        ) {
                            Text(
                                text = "How does this wallpaper look?",
                                style = MaterialTheme.typography.bodySmall,
                                color = incomingText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = outgoingBg,
                                shadowElevation = 0.8.dp
                            ) {
                                Text(
                                    text = "Super crisp and calm!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = outgoingText,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (importError != null) {
                Text(
                    text = importError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Intensity / Dimming selector
            AnimatedVisibility(
                visible = draft.background != ChatBackgroundOption.DEFAULT &&
                    draft.background != ChatBackgroundOption.CLASSIC_DOODLE
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isPhotoActive) "Photo Brightness" else "Intensity",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        WallpaperIntensity.entries.forEachIndexed { index, option ->
                            val label = if (isPhotoActive) {
                                when (option) {
                                    WallpaperIntensity.SUBTLE -> "Dimmed"
                                    WallpaperIntensity.BALANCED -> "Balanced"
                                    WallpaperIntensity.VIVID -> "Clear"
                                }
                            } else option.label
                            SegmentedButton(
                                selected = draft.intensity == option,
                                onClick = { draft = draft.copy(intensity = option) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = WallpaperIntensity.entries.size
                                ),
                                modifier = Modifier.testTag("wallpaper_intensity_${option.wireKey}")
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
            }

            // Category chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WallpaperCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("wallpaper_cat_${cat.name.lowercase()}")
                    )
                }
            }

            // Visual wallpaper grid with Gallery Photo tile first
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
            ) {
                if (showAddGalleryCard) {
                    item(key = "__pick_gallery_photo__") {
                        AddGalleryPhotoCard(
                            accent = previewAccent,
                            isImporting = isImportingPhoto,
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    }
                }
                items(filteredOptions, key = { it.wireKey }) { option ->
                    WallpaperThumbnailCard(
                        option = option,
                        accent = previewAccent,
                        onAccent = previewOnAccent,
                        intensity = draft.intensity,
                        isDarkTheme = isDarkTheme,
                        selected = draft.background == option,
                        customImageKey = if (option == ChatBackgroundOption.CUSTOM_IMAGE) draft.customImageKey else null,
                        onClick = {
                            if (option == ChatBackgroundOption.CUSTOM_IMAGE && draft.customImageKey.isNullOrBlank()) {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                draft = draft.copy(background = option)
                            }
                        }
                    )
                }
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        cleanupUnappliedTempFiles(keepKey = null)
                        onApplyTheme(null)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_wallpaper_button")
                ) {
                    Text("Reset")
                }
                Button(
                    onClick = {
                        val appliedKey = if (draft.background == ChatBackgroundOption.CUSTOM_IMAGE) draft.customImageKey else null
                        cleanupUnappliedTempFiles(keepKey = appliedKey)
                        val normalized = if (draft.background != ChatBackgroundOption.CUSTOM_IMAGE) {
                            draft.copy(customImageKey = null)
                        } else {
                            draft
                        }
                        onApplyTheme(if (normalized.isDefault) null else normalized)
                        onDismiss()
                    },
                    enabled = !isImportingPhoto,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = previewAccent,
                        contentColor = previewOnAccent
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("apply_wallpaper_button")
                ) {
                    Text("Apply Wallpaper", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

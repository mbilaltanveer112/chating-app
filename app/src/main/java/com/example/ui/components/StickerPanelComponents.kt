package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EmojiStickerCatalog
import com.example.data.model.StickerItem
import com.example.data.model.StickerPack

const val STICKER_TAB_FAVORITES = "__favorites__"
const val STICKER_TAB_RECENT = "__recent__"
const val STICKER_TAB_ALL = "__all__"

/**
 * Premium searchable sticker panel with Favorites, Recently Used, All Packs,
 * category/pack navigation chips, animated badges, and a long-press large preview dialog.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PremiumStickersPanelContent(
    installedPacks: List<StickerPack>,
    recentStickers: List<StickerItem>,
    favoriteStickers: List<StickerItem>,
    favoriteStickerIds: Set<String>,
    selectedPackId: String,
    onSelectPack: (String) -> Unit,
    accentColor: Color,
    activePillBg: Color,
    activePillContent: Color,
    surfaceElevated: Color,
    textPrimary: Color,
    textMuted: Color,
    onStickerSelected: (StickerItem) -> Unit,
    onToggleFavoriteSticker: (String) -> Unit,
    onAddCustomImage: () -> Unit,
    onOpenPackManager: () -> Unit,
    onDeleteCustomSticker: (String) -> Unit,
    onRemoveRecentSticker: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var searchScopePackId by remember { mutableStateOf<String?>(null) }
    var previewSticker by remember { mutableStateOf<StickerItem?>(null) }
    var pendingDeleteSticker by remember { mutableStateOf<StickerItem?>(null) }
    val haptics = LocalHapticFeedback.current

    val packsById = remember(installedPacks) { installedPacks.associateBy { it.id } }
    val allInstalledStickers = remember(installedPacks) { installedPacks.flatMap { it.stickers } }
    val isRecentTab = selectedPackId == STICKER_TAB_RECENT
    val isFavoritesTab = selectedPackId == STICKER_TAB_FAVORITES
    val isAllTab = selectedPackId == STICKER_TAB_ALL
    val activePack = packsById[selectedPackId]
    val isSearchActive = searchQuery.isNotBlank()

    val recentStickerIdsSet = remember(recentStickers) { recentStickers.mapTo(HashSet()) { it.id } }

    val allSearchMatches = remember(searchQuery, allInstalledStickers, packsById) {
        if (searchQuery.isNotBlank()) {
            EmojiStickerCatalog.searchStickers(
                query = searchQuery,
                stickers = allInstalledStickers,
                packsById = packsById
            )
        } else {
            emptyList()
        }
    }

    val displayedStickers = remember(
        isSearchActive,
        allSearchMatches,
        searchScopePackId,
        favoriteStickerIds,
        recentStickerIdsSet,
        selectedPackId,
        allInstalledStickers,
        recentStickers,
        favoriteStickers,
        activePack
    ) {
        if (isSearchActive) {
            EmojiStickerCatalog.applySearchScope(
                allMatching = allSearchMatches,
                scopePackId = searchScopePackId,
                favoriteIds = favoriteStickerIds,
                recentIds = recentStickerIdsSet
            )
        } else {
            when (selectedPackId) {
                STICKER_TAB_FAVORITES -> favoriteStickers
                STICKER_TAB_RECENT -> recentStickers
                STICKER_TAB_ALL -> allInstalledStickers
                else -> activePack?.stickers.orEmpty()
            }
        }
    }

    val matchingIds = remember(isSearchActive, allSearchMatches) {
        if (isSearchActive) allSearchMatches.mapTo(HashSet()) { it.id } else emptySet()
    }
    val matchingCountsByPackId = remember(isSearchActive, allSearchMatches) {
        if (isSearchActive) EmojiStickerCatalog.matchCountsByPack(allSearchMatches) else emptyMap()
    }
    val matchingFavoritesCount = remember(isSearchActive, matchingIds, favoriteStickerIds) {
        if (isSearchActive) favoriteStickerIds.count { matchingIds.contains(it) } else 0
    }
    val matchingRecentCount = remember(isSearchActive, matchingIds, recentStickers) {
        if (isSearchActive) recentStickers.count { matchingIds.contains(it.id) } else 0
    }
    val searchScopeLabel = when (searchScopePackId) {
        STICKER_TAB_FAVORITES -> "Favorites"
        STICKER_TAB_RECENT -> "Recent"
        null, STICKER_TAB_ALL -> null
        else -> packsById[searchScopePackId]?.title
    }

    val searchBorderColor by animateColorAsState(
        targetValue = if (isSearchActive) accentColor.copy(alpha = 0.72f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "sticker_search_border"
    )
    val searchIconTint by animateColorAsState(
        targetValue = if (isSearchActive) accentColor else textMuted,
        animationSpec = tween(durationMillis = 180),
        label = "sticker_search_icon_tint"
    )

    val headerTitle = when {
        isSearchActive && searchScopeLabel != null -> "Matches in $searchScopeLabel"
        isSearchActive -> "Matching Stickers"
        isFavoritesTab -> "Favorites"
        isRecentTab -> "Recently Used"
        isAllTab -> "All Stickers"
        else -> activePack?.title.orEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Sticker Search Bar with active highlight border
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = surfaceElevated,
            border = if (isSearchActive) BorderStroke(1.25.dp, searchBorderColor) else null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isSearchActive) activePillBg.copy(alpha = 0.24f) else Color.Transparent)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search stickers",
                    tint = searchIconTint,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search stickers (love, ok, rose, birthday...)",
                            style = MaterialTheme.typography.bodySmall,
                            color = textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = textPrimary),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sticker_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear sticker search",
                        tint = searchIconTint,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable {
                                searchQuery = ""
                                searchScopePackId = null
                            }
                            .testTag("sticker_search_clear")
                    )
                }
            }
        }

        // Smooth Slide-Down Search Filter Highlight Banner
        AnimatedVisibility(
            visible = isSearchActive,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + slideInVertically(
                initialOffsetY = { -it / 2 },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing)
            ) + slideOutVertically(
                targetOffsetY = { -it / 2 },
                animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 130))
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = activePillBg.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.38f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .testTag("sticker_search_filter_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (searchScopeLabel != null) {
                                "\"${searchQuery.trim()}\" in $searchScopeLabel"
                            } else {
                                "Filter: \"${searchQuery.trim()}\""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = activePillContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accentColor.copy(alpha = 0.90f)
                        ) {
                            Text(
                                text = "${displayedStickers.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchScopePackId != null) {
                            TextButton(
                                onClick = { searchScopePackId = null },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(30.dp)
                                    .testTag("sticker_filter_scope_all")
                            ) {
                                Text(
                                    text = "All",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activePillContent
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                searchScopePackId = null
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(30.dp)
                                .testTag("sticker_filter_banner_clear")
                        ) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = activePillContent
                            )
                        }
                    }
                }
            }
        }

        // Category / Pack Navigation Strip: Favorites | Recent | All | Packs
        // Highlights matching categories with animated accent border + count when searching.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val favMatches = isSearchActive && matchingFavoritesCount > 0
            val favScoped = isSearchActive && searchScopePackId == STICKER_TAB_FAVORITES
            StickerCategoryIconChip(
                selected = (!isSearchActive && isFavoritesTab) || favScoped,
                highlighted = favMatches || favScoped,
                dimmed = isSearchActive && !favMatches && !favScoped,
                accentColor = accentColor,
                activeBg = activePillBg,
                inactiveBg = surfaceElevated,
                matchCount = if (favMatches) matchingFavoritesCount else 0,
                onClick = {
                    if (isSearchActive) {
                        searchScopePackId = if (favScoped) null else STICKER_TAB_FAVORITES
                    } else {
                        onSelectPack(STICKER_TAB_FAVORITES)
                    }
                },
                modifier = Modifier.testTag("sticker_pack_favorites")
            ) {
                Icon(
                    imageVector = if (isFavoritesTab || favoriteStickerIds.isNotEmpty()) {
                        Icons.Rounded.Star
                    } else {
                        Icons.Rounded.StarBorder
                    },
                    contentDescription = "Favorite stickers",
                    tint = if ((!isSearchActive && isFavoritesTab) || favMatches || favScoped) activePillContent else textMuted,
                    modifier = Modifier.size(19.dp)
                )
            }

            val recentMatches = isSearchActive && matchingRecentCount > 0
            val recentScoped = isSearchActive && searchScopePackId == STICKER_TAB_RECENT
            StickerCategoryIconChip(
                selected = (!isSearchActive && isRecentTab) || recentScoped,
                highlighted = recentMatches || recentScoped,
                dimmed = isSearchActive && !recentMatches && !recentScoped,
                accentColor = accentColor,
                activeBg = activePillBg,
                inactiveBg = surfaceElevated,
                matchCount = if (recentMatches) matchingRecentCount else 0,
                onClick = {
                    if (isSearchActive) {
                        searchScopePackId = if (recentScoped) null else STICKER_TAB_RECENT
                    } else {
                        onSelectPack(STICKER_TAB_RECENT)
                    }
                },
                modifier = Modifier.testTag("sticker_pack_recent")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = "Recent stickers",
                    tint = if ((!isSearchActive && isRecentTab) || recentMatches || recentScoped) activePillContent else textMuted,
                    modifier = Modifier.size(19.dp)
                )
            }

            val allMatches = isSearchActive && allSearchMatches.isNotEmpty()
            val allScoped = isSearchActive && (searchScopePackId == null || searchScopePackId == STICKER_TAB_ALL)
            StickerCategoryIconChip(
                selected = (!isSearchActive && isAllTab) || allScoped,
                highlighted = allMatches && allScoped,
                dimmed = isSearchActive && !allMatches,
                accentColor = accentColor,
                activeBg = activePillBg,
                inactiveBg = surfaceElevated,
                matchCount = if (allMatches) allSearchMatches.size else 0,
                onClick = {
                    if (isSearchActive) {
                        searchScopePackId = null
                    } else {
                        onSelectPack(STICKER_TAB_ALL)
                    }
                },
                modifier = Modifier.testTag("sticker_pack_all")
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "All stickers",
                    tint = if ((!isSearchActive && isAllTab) || (allMatches && allScoped)) activePillContent else textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            installedPacks.forEach { pack ->
                val isSelected = !isSearchActive && selectedPackId == pack.id
                val packMatchCount = matchingCountsByPackId[pack.id] ?: 0
                val isScopedPack = isSearchActive && searchScopePackId == pack.id
                val isHighlighted = isSearchActive && (packMatchCount > 0 || isScopedPack)
                val chipAlpha by animateFloatAsState(
                    targetValue = if (isSearchActive && !isHighlighted) 0.44f else 1f,
                    animationSpec = tween(durationMillis = 180),
                    label = "pack_chip_alpha_${pack.id}"
                )
                val chipBg by animateColorAsState(
                    targetValue = if (isSelected || isScopedPack || isHighlighted) activePillBg else surfaceElevated,
                    animationSpec = tween(durationMillis = 180),
                    label = "pack_chip_bg_${pack.id}"
                )
                val chipBorder by animateColorAsState(
                    targetValue = when {
                        isScopedPack -> accentColor
                        isHighlighted -> accentColor.copy(alpha = 0.65f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "pack_chip_border_${pack.id}"
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = chipBg,
                    border = if (isHighlighted || isScopedPack) {
                        BorderStroke(if (isScopedPack) 1.5.dp else 1.1.dp, chipBorder)
                    } else {
                        null
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(38.dp)
                        .graphicsLayer { alpha = chipAlpha }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (isSearchActive) {
                                searchScopePackId = if (isScopedPack) null else pack.id
                            } else {
                                onSelectPack(pack.id)
                            }
                        }
                        .testTag("sticker_pack_${pack.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = pack.iconEmoji, fontSize = 17.sp)
                        if (isSelected || isHighlighted) {
                            Text(
                                text = pack.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = activePillContent,
                                maxLines = 1
                            )
                        }
                        if (isHighlighted) {
                            Surface(
                                shape = CircleShape,
                                color = accentColor
                            ) {
                                Text(
                                    text = "$packMatchCount",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section Header + Create + Manage Packs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = activePillBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddCustomImage)
                        .testTag("add_custom_sticker_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Add image as sticker",
                            tint = activePillContent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Create",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = activePillContent
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = surfaceElevated,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenPackManager)
                ) {
                    Text(
                        text = "Packs",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = textMuted,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Sticker Grid with smooth slide-down transition between categories/search
        AnimatedContent(
            targetState = Triple(isSearchActive, selectedPackId, displayedStickers.isEmpty()),
            transitionSpec = {
                (slideInVertically(
                    initialOffsetY = { fullHeight -> -(fullHeight / 8).coerceAtLeast(18) },
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 190))) togetherWith
                    (slideOutVertically(
                        targetOffsetY = { fullHeight -> (fullHeight / 12).coerceAtLeast(10) },
                        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(durationMillis = 120)))
            },
            label = "sticker_grid_transition",
            modifier = Modifier.fillMaxSize()
        ) { (_, _, isEmpty) ->
            if (isEmpty) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            isSearchActive -> "No stickers match \"$searchQuery\""
                            isFavoritesTab -> "Long-press any sticker to preview it and add it to Favorites."
                            isRecentTab -> "Tap any sticker to send it and it will appear here."
                            else -> "No stickers in this pack yet. Tap Create to add your own PNG or WebP image."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = textMuted,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 86.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("sticker_grid")
                ) {
                    items(items = displayedStickers, key = { "${selectedPackId}_${searchQuery}_${it.id}" }) { sticker ->
                        val isFav = favoriteStickerIds.contains(sticker.id)
                        val showHighlightBorder = isFav || isSearchActive
                        Box(
                            modifier = Modifier
                                .height(92.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    when {
                                        isFav -> activePillBg.copy(alpha = 0.60f)
                                        isSearchActive -> activePillBg.copy(alpha = 0.28f)
                                        else -> surfaceElevated.copy(alpha = 0.72f)
                                    }
                                )
                                .then(
                                    if (showHighlightBorder) {
                                        Modifier.border(
                                            width = if (isSearchActive && isFav) 1.35.dp else 1.dp,
                                            color = accentColor.copy(
                                                alpha = if (isFav) 0.58f else 0.42f
                                            ),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .combinedClickable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStickerSelected(sticker)
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        previewSticker = sticker
                                    }
                                )
                                .padding(6.dp)
                                .testTag("sticker_item_${sticker.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            StickerArtwork(
                                sticker = sticker,
                                contentDescription = sticker.label,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isFav) {
                                Surface(
                                    shape = CircleShape,
                                    color = accentColor.copy(alpha = 0.92f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(18.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = "Favorite sticker",
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                            if (sticker.isAnimated) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                ) {
                                    Text(
                                        text = "WEBP",
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewSticker?.let { sticker ->
        val isFav = favoriteStickerIds.contains(sticker.id)
        val packTitle = packsById[sticker.packId]?.title ?: if (sticker.isCustom) "Custom Pack" else "Sticker Pack"
        StickerPreviewDialog(
            sticker = sticker,
            packTitle = packTitle,
            isFavorite = isFav,
            showRemoveRecent = isRecentTab,
            accentColor = accentColor,
            onSend = {
                previewSticker = null
                onStickerSelected(sticker)
            },
            onToggleFavorite = { onToggleFavoriteSticker(sticker.id) },
            onRemoveRecent = {
                previewSticker = null
                onRemoveRecentSticker(sticker.id)
            },
            onDeleteCustom = {
                previewSticker = null
                pendingDeleteSticker = sticker
            },
            onDismiss = { previewSticker = null }
        )
    }

    pendingDeleteSticker?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSticker = null },
            title = { Text("Delete custom sticker?") },
            text = { Text("Remove \"${target.label}\" from your sticker pack?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCustomSticker(target.id)
                        pendingDeleteSticker = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSticker = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StickerCategoryIconChip(
    selected: Boolean,
    highlighted: Boolean = false,
    dimmed: Boolean = false,
    accentColor: Color = Color.Unspecified,
    activeBg: Color,
    inactiveBg: Color,
    matchCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val alpha by animateFloatAsState(
        targetValue = if (dimmed) 0.44f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "category_chip_alpha"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected || highlighted) activeBg else inactiveBg,
        animationSpec = tween(durationMillis = 180),
        label = "category_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted && accentColor != Color.Unspecified) {
            accentColor.copy(alpha = 0.72f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "category_chip_border"
    )

    Box(modifier = modifier.graphicsLayer { this.alpha = alpha }) {
        Surface(
            shape = CircleShape,
            color = bgColor,
            border = if (highlighted && accentColor != Color.Unspecified) {
                BorderStroke(1.2.dp, borderColor)
            } else {
                null
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
        if (highlighted && matchCount > 0 && accentColor != Color.Unspecified) {
            Surface(
                shape = CircleShape,
                color = accentColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
            ) {
                Text(
                    text = if (matchCount > 9) "9+" else "$matchCount",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                )
            }
        }
    }
}

/**
 * Large sticker preview dialog shown on long-press with Favorite toggle,
 * direct Send action, and optional Recent/Custom management actions.
 */
@Composable
fun StickerPreviewDialog(
    sticker: StickerItem,
    packTitle: String,
    isFavorite: Boolean,
    showRemoveRecent: Boolean,
    accentColor: Color,
    onSend: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveRecent: () -> Unit,
    onDeleteCustom: () -> Unit,
    onDismiss: () -> Unit
) {
    val entryScale = remember(sticker.id) { Animatable(0.76f) }
    val entryAlpha = remember(sticker.id) { Animatable(0f) }
    LaunchedEffect(sticker.id) {
        entryScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    LaunchedEffect(sticker.id) {
        entryAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 180)
        )
    }
    val previewTransition = rememberInfiniteTransition(label = "sticker_preview_motion")
    val idleScale by previewTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sticker_preview_breathe"
    )
    val idleTilt by previewTransition.animateFloat(
        initialValue = -2.4f,
        targetValue = 2.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sticker_preview_tilt"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sticker.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (sticker.isAnimated) "$packTitle • Animated" else packTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = accentColor.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
                    modifier = Modifier.size(192.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                            .graphicsLayer {
                                val combinedScale = entryScale.value * idleScale
                                scaleX = combinedScale
                                scaleY = combinedScale
                                rotationZ = idleTilt
                                alpha = entryAlpha.value
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        StickerArtwork(
                            sticker = sticker,
                            contentDescription = sticker.label,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleFavorite,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sticker_preview_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = null,
                            tint = if (isFavorite) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFavorite) "Favorited" else "Favorite",
                            maxLines = 1
                        )
                    }
                }

                if (showRemoveRecent || sticker.isCustom) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        if (showRemoveRecent) {
                            TextButton(
                                onClick = onRemoveRecent,
                                modifier = Modifier.testTag("remove_recent_sticker_${sticker.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove Recent")
                            }
                        }
                        if (sticker.isCustom) {
                            TextButton(
                                onClick = onDeleteCustom,
                                modifier = Modifier.testTag("delete_custom_from_preview_${sticker.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSend,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.testTag("sticker_preview_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Send Sticker")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

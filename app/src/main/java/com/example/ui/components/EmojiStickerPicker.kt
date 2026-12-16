package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EmojiStickerPrefsState
import com.example.data.model.EmojiCategory
import com.example.data.model.EmojiStickerCatalog
import com.example.data.model.StickerItem
import com.example.data.model.StickerPack
import com.example.ui.theme.ChatAccentGreen

/**
 * Strictly two picker tabs: Emoji and Stickers.
 */
enum class PickerTab {
    EMOJI,
    STICKERS
}

private const val STICKER_TAB_RECENT = "__recent__"

/**
 * Modern WhatsApp-style Emoji and Sticker picker rendered directly above the message composer.
 * Supports light and dark themes, responsive grid layouts, emoji search across 10 categories,
 * recent emojis & stickers, built-in & custom sticker packs, and custom image stickers.
 */
@Composable
fun EmojiStickerPicker(
    activeTab: PickerTab,
    onTabSelected: (PickerTab) -> Unit,
    prefsState: EmojiStickerPrefsState,
    isDarkTheme: Boolean,
    accentColor: Color = ChatAccentGreen,
    onEmojiSelected: (String) -> Unit,
    onBackspace: () -> Unit,
    onStickerSelected: (StickerItem) -> Unit,
    onOpenKeyboard: () -> Unit,
    onPickCustomStickerImage: (targetPackId: String?) -> Unit,
    onToggleBuiltInPack: (String) -> Unit,
    onCreateCustomPack: (title: String, iconEmoji: String) -> Unit,
    onDeleteCustomPack: (String) -> Unit,
    onDeleteCustomSticker: (String) -> Unit,
    onRemoveRecentSticker: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedEmojiCategory by remember { mutableStateOf(EmojiCategory.RECENT) }
    var emojiSearchQuery by remember { mutableStateOf("") }
    var selectedStickerPackId by remember { mutableStateOf("romantic_gifts") }
    var showPackManager by remember { mutableStateOf(false) }

    val panelBg = if (isDarkTheme) Color(0xFF1B2328) else Color(0xFFF6F7F8)
    val surfaceElevated = if (isDarkTheme) Color(0xFF263138) else Color.White
    val textPrimary = if (isDarkTheme) Color(0xFFE9EDEF) else Color(0xFF111B21)
    val textMuted = if (isDarkTheme) Color(0xFF8696A0) else Color(0xFF667781)
    val dividerColor = if (isDarkTheme) Color(0xFF2A363D) else Color(0xFFE4E7EA)
    val activePillBg = accentColor.copy(alpha = if (isDarkTheme) 0.24f else 0.16f)
    val activePillContent = if (isDarkTheme) Color(0xFF6FF0A0) else Color(0xFF006B47)

    val installedPacks = remember(prefsState) { prefsState.installedPacks() }
    val resolvedStickerPackId = remember(selectedStickerPackId, installedPacks, prefsState.recentStickerIds) {
        when {
            selectedStickerPackId == STICKER_TAB_RECENT -> STICKER_TAB_RECENT
            installedPacks.any { it.id == selectedStickerPackId } -> selectedStickerPackId
            installedPacks.isNotEmpty() -> installedPacks.first().id
            else -> STICKER_TAB_RECENT
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .testTag("emoji_sticker_picker")
    ) {
        val safeHeight = if (maxHeight != androidx.compose.ui.unit.Dp.Infinity) maxHeight else 640.dp
        val panelHeight = (safeHeight * 0.44f).coerceIn(256.dp, 326.dp)

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = panelBg,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar: Keyboard Switch | Segmented [Emoji | Stickers] | Backspace or Manage Packs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onOpenKeyboard,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("picker_keyboard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Keyboard,
                            contentDescription = "Switch to keyboard",
                            tint = textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Strictly 2 tabs: Emoji and Stickers
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = surfaceElevated,
                        shadowElevation = 0.5.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            PickerSegmentedTab(
                                label = "Emoji",
                                icon = Icons.Rounded.SentimentSatisfied,
                                selected = activeTab == PickerTab.EMOJI,
                                activeBg = activePillBg,
                                activeContent = activePillContent,
                                inactiveContent = textMuted,
                                onClick = { onTabSelected(PickerTab.EMOJI) },
                                modifier = Modifier.testTag("tab_emoji")
                            )
                            PickerSegmentedTab(
                                label = "Stickers",
                                icon = Icons.AutoMirrored.Rounded.StickyNote2,
                                selected = activeTab == PickerTab.STICKERS,
                                activeBg = activePillBg,
                                activeContent = activePillContent,
                                inactiveContent = textMuted,
                                onClick = { onTabSelected(PickerTab.STICKERS) },
                                modifier = Modifier.testTag("tab_stickers")
                            )
                        }
                    }

                    if (activeTab == PickerTab.EMOJI) {
                        IconButton(
                            onClick = onBackspace,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("emoji_backspace_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "Delete last character",
                                tint = textMuted,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { showPackManager = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sticker_pack_manage_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Manage sticker packs",
                                tint = activePillContent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = dividerColor, thickness = 0.6.dp)

                // Smooth tab switch between Emoji and Stickers panels
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "emoji_sticker_tab_transition",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { tab ->
                    when (tab) {
                        PickerTab.EMOJI -> {
                            EmojiPanelContent(
                                selectedCategory = selectedEmojiCategory,
                                onCategorySelected = {
                                    selectedEmojiCategory = it
                                    if (emojiSearchQuery.isNotBlank()) emojiSearchQuery = ""
                                },
                                searchQuery = emojiSearchQuery,
                                onSearchQueryChanged = { emojiSearchQuery = it },
                                recentEmojis = prefsState.recentEmojis,
                                surfaceElevated = surfaceElevated,
                                activePillBg = activePillBg,
                                textPrimary = textPrimary,
                                textMuted = textMuted,
                                onEmojiSelected = onEmojiSelected
                            )
                        }

                        PickerTab.STICKERS -> {
                            StickersPanelContent(
                                installedPacks = installedPacks,
                                recentStickers = prefsState.recentStickers(),
                                selectedPackId = resolvedStickerPackId,
                                onSelectPack = { selectedStickerPackId = it },
                                activePillBg = activePillBg,
                                activePillContent = activePillContent,
                                surfaceElevated = surfaceElevated,
                                textPrimary = textPrimary,
                                textMuted = textMuted,
                                onStickerSelected = onStickerSelected,
                                onAddCustomImage = {
                                    val target = resolvedStickerPackId.takeIf { id ->
                                        installedPacks.any { it.id == id && !it.isBuiltIn }
                                    }
                                    onPickCustomStickerImage(target)
                                },
                                onOpenPackManager = { showPackManager = true },
                                onDeleteCustomSticker = onDeleteCustomSticker,
                                onRemoveRecentSticker = onRemoveRecentSticker
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPackManager) {
        StickerPackManagerDialog(
            prefsState = prefsState,
            onDismiss = { showPackManager = false },
            onToggleBuiltInPack = onToggleBuiltInPack,
            onCreateCustomPack = onCreateCustomPack,
            onDeleteCustomPack = onDeleteCustomPack,
            onImportStickerIntoPack = { packId ->
                showPackManager = false
                onPickCustomStickerImage(packId)
            }
        )
    }
}

@Composable
private fun PickerSegmentedTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeBg: Color,
    activeContent: Color,
    inactiveContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) activeBg else Color.Transparent,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeContent else inactiveContent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) activeContent else inactiveContent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmojiPanelContent(
    selectedCategory: EmojiCategory,
    onCategorySelected: (EmojiCategory) -> Unit,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    recentEmojis: List<String>,
    surfaceElevated: Color,
    activePillBg: Color,
    textPrimary: Color,
    textMuted: Color,
    onEmojiSelected: (String) -> Unit
) {
    val displayedEmojis = remember(selectedCategory, searchQuery, recentEmojis) {
        when {
            searchQuery.isNotBlank() -> EmojiStickerCatalog.searchEmojis(searchQuery).map { it.emoji }
            selectedCategory == EmojiCategory.RECENT -> recentEmojis
            else -> EmojiStickerCatalog.emojisForCategory(selectedCategory).map { it.emoji }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Emoji Search Input
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = surfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search emojis",
                    tint = textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search emojis (kiss, hug, love, rose...)",
                            style = MaterialTheme.typography.bodySmall,
                            color = textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChanged,
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = textPrimary),
                        cursorBrush = SolidColor(ChatAccentGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("emoji_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear emoji search",
                        tint = textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onSearchQueryChanged("") }
                    )
                }
            }
        }

        // All 10 Emoji Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EmojiCategory.entries.forEach { category ->
                val isSelected = searchQuery.isBlank() && selectedCategory == category
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) activePillBg else Color.Transparent,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { onCategorySelected(category) }
                        .testTag("emoji_category_${category.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (category == EmojiCategory.RECENT) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = category.label,
                                tint = if (isSelected) ChatAccentGreen else textMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
                            Text(
                                text = category.iconEmoji,
                                fontSize = 18.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Active Category Header
        if (searchQuery.isBlank()) {
            Text(
                text = selectedCategory.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = textMuted,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
        }

        if (displayedEmojis.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (searchQuery.isNotBlank()) "No matching emojis" else "No recent emojis yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = textMuted
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 44.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("emoji_grid")
            ) {
                items(
                    items = displayedEmojis,
                    key = { emoji -> "${selectedCategory.name}_${searchQuery}_$emoji" }
                ) { emoji ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onEmojiSelected(emoji) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 25.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickersPanelContent(
    installedPacks: List<StickerPack>,
    recentStickers: List<StickerItem>,
    selectedPackId: String,
    onSelectPack: (String) -> Unit,
    activePillBg: Color,
    activePillContent: Color,
    surfaceElevated: Color,
    textPrimary: Color,
    textMuted: Color,
    onStickerSelected: (StickerItem) -> Unit,
    onAddCustomImage: () -> Unit,
    onOpenPackManager: () -> Unit,
    onDeleteCustomSticker: (String) -> Unit,
    onRemoveRecentSticker: (String) -> Unit
) {
    val activePack = installedPacks.firstOrNull { it.id == selectedPackId }
    val isRecentTab = selectedPackId == STICKER_TAB_RECENT
    val stickers = if (isRecentTab) {
        recentStickers
    } else {
        activePack?.stickers.orEmpty()
    }
    var pendingDeleteSticker by remember { mutableStateOf<StickerItem?>(null) }
    var recentContextMenuStickerId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pack selector strip (Recent + installed packs + quick Manage icon)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (selectedPackId == STICKER_TAB_RECENT) activePillBg else surfaceElevated,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { onSelectPack(STICKER_TAB_RECENT) }
                    .testTag("sticker_pack_recent")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = "Recent stickers",
                        tint = if (selectedPackId == STICKER_TAB_RECENT) activePillContent else textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            installedPacks.forEach { pack ->
                val isSelected = selectedPackId == pack.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) activePillBg else surfaceElevated,
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectPack(pack.id) }
                        .testTag("sticker_pack_${pack.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = pack.iconEmoji, fontSize = 18.sp)
                        if (isSelected) {
                            Text(
                                text = pack.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = activePillContent,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Pack header + Add Own Image as Sticker + Manage Packs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (selectedPackId == STICKER_TAB_RECENT) "Recently Used" else activePack?.title.orEmpty(),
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
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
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
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (stickers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selectedPackId == STICKER_TAB_RECENT) {
                        "Tap any sticker to send it and it will appear here."
                    } else {
                        "No stickers in this pack yet. Tap Create to add your own PNG or WebP image."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = textMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sticker_grid")
            ) {
                items(items = stickers, key = { it.id }) { sticker ->
                    Box {
                        Box(
                            modifier = Modifier
                                .height(86.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(surfaceElevated.copy(alpha = 0.65f))
                                .combinedClickable(
                                    onClick = { onStickerSelected(sticker) },
                                    onLongClick = {
                                        if (isRecentTab) {
                                            recentContextMenuStickerId = sticker.id
                                        } else if (sticker.isCustom) {
                                            pendingDeleteSticker = sticker
                                        }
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

                        if (isRecentTab) {
                            DropdownMenu(
                                expanded = recentContextMenuStickerId == sticker.id,
                                onDismissRequest = { recentContextMenuStickerId = null },
                                modifier = Modifier.testTag("recent_sticker_menu_${sticker.id}")
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Remove from Recent") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.RemoveCircleOutline,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        recentContextMenuStickerId = null
                                        onRemoveRecentSticker(sticker.id)
                                    },
                                    modifier = Modifier.testTag("remove_recent_sticker_${sticker.id}")
                                )
                                if (sticker.isCustom) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Delete custom sticker",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            recentContextMenuStickerId = null
                                            pendingDeleteSticker = sticker
                                        },
                                        modifier = Modifier.testTag("delete_custom_from_recent_${sticker.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
private fun StickerPackManagerDialog(
    prefsState: EmojiStickerPrefsState,
    onDismiss: () -> Unit,
    onToggleBuiltInPack: (String) -> Unit,
    onCreateCustomPack: (title: String, iconEmoji: String) -> Unit,
    onDeleteCustomPack: (String) -> Unit,
    onImportStickerIntoPack: (String) -> Unit
) {
    var newPackName by remember { mutableStateOf("") }
    var newPackIcon by remember { mutableStateOf("💖") }
    val iconChoices = listOf("💖", "⭐", "🎁", "😘", "😂", "🔥")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sticker Packs") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Add or remove sticker packs, or create your own pack with PNG/WebP images.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newPackName,
                        onValueChange = { newPackName = it.take(28) },
                        label = { Text("New pack name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("new_pack_name_input")
                    )
                    Button(
                        enabled = newPackName.isNotBlank(),
                        onClick = {
                            onCreateCustomPack(newPackName, newPackIcon)
                            newPackName = ""
                        },
                        modifier = Modifier.testTag("create_custom_pack_button")
                    ) {
                        Text("Add")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    iconChoices.forEach { icon ->
                        val selected = icon == newPackIcon
                        Surface(
                            shape = CircleShape,
                            color = if (selected) ChatAccentGreen.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { newPackIcon = icon }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = icon, fontSize = 16.sp)
                            }
                        }
                    }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(EmojiStickerCatalog.builtInStickerPacks, key = { it.id }) { pack ->
                        val installed = prefsState.installedBuiltInPackIds.contains(pack.id)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = pack.iconEmoji, fontSize = 22.sp)
                                Column {
                                    Text(
                                        text = pack.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${pack.stickers.size} stickers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = installed,
                                onCheckedChange = { onToggleBuiltInPack(pack.id) },
                                modifier = Modifier.testTag("toggle_pack_${pack.id}")
                            )
                        }
                    }

                    if (prefsState.customPacks.isNotEmpty()) {
                        item {
                            Text(
                                text = "Your Custom Packs",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(prefsState.customPacks, key = { it.id }) { meta ->
                            val count = prefsState.customStickers.count { it.packId == meta.id }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = meta.iconEmoji, fontSize = 22.sp)
                                    Column {
                                        Text(
                                            text = meta.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "$count custom stickers",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { onImportStickerIntoPack(meta.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = "Add image to ${meta.title}"
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCustomPack(meta.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete ${meta.title}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

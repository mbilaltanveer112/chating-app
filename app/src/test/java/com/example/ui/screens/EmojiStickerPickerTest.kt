package com.example.ui.screens

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EmojiStickerPrefsState
import com.example.data.local.EmojiStickerStore
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.EmojiCategory
import com.example.data.model.EmojiStickerCatalog
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.data.model.StickerItem
import com.example.ui.components.EmojiStickerPicker
import com.example.ui.components.PickerTab
import com.example.ui.viewmodel.UiState
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class EmojiStickerPickerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun pickerHasOnlyEmojiAndStickersTabs_andNoGifAnywhere() {
        var activeTab by mutableStateOf(PickerTab.EMOJI)
        composeTestRule.setContent {
            MaterialTheme {
                EmojiStickerPicker(
                    activeTab = activeTab,
                    onTabSelected = { activeTab = it },
                    prefsState = EmojiStickerPrefsState(),
                    isDarkTheme = false,
                    onEmojiSelected = {},
                    onBackspace = {},
                    onStickerSelected = {},
                    onOpenKeyboard = {},
                    onPickCustomStickerImage = {},
                    onToggleBuiltInPack = {},
                    onCreateCustomPack = { _, _ -> },
                    onDeleteCustomPack = {},
                    onDeleteCustomSticker = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Strictly two tabs: Emoji and Stickers
        composeTestRule.onNodeWithTag("tab_emoji").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_stickers").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("GIF", ignoreCase = true, substring = false).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("GIFs", ignoreCase = true, substring = false).assertCountEquals(0)

        // All 10 emoji categories exist
        EmojiCategory.entries.forEach { cat ->
            composeTestRule.onNodeWithTag("emoji_category_${cat.name.lowercase()}").assertExists()
        }

        // Switch to Stickers tab and verify no GIF tab/button appears there either
        // (note: "Romantic & Gifts" legitimately contains the letters "gif")
        composeTestRule.onNodeWithTag("tab_stickers").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sticker_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sticker_pack_romantic_gifts").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("GIF", ignoreCase = true, substring = false).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("GIFs", ignoreCase = true, substring = false).assertCountEquals(0)
    }

    @Test
    fun emojiSearch_andMultiEmojiInsertion_preserveDraftText() {
        val room = ChatRoom(
            id = "dm_me_bilal",
            type = "direct",
            title = "Bilal",
            memberUids = listOf("me", "bilal"),
            memberNames = mapOf("me" to "Me", "bilal" to "Bilal")
        )
        var lastSentText = ""

        composeTestRule.setContent {
            MaterialTheme {
                ChatDetailScreen(
                    chatId = room.id,
                    currentUserId = "me",
                    chat = room,
                    allChats = listOf(room),
                    messagesState = UiState.Success(emptyList()),
                    usersMap = mapOf("bilal" to PublicProfile(userId = "bilal", displayName = "Bilal")),
                    replyingTo = null,
                    forwardingMessage = null,
                    e2eeEnabled = false,
                    onBack = {},
                    onSendText = { _, text -> lastSentText = text },
                    onSendMedia = { _, _, _, _, _, _, _, _, _ -> },
                    onSendBitmap = { _, _, _, _ -> },
                    onComposerTextChanged = { _, _ -> },
                    onStopTyping = {},
                    onMarkMessagesRead = { _, _, _ -> },
                    onSetReply = {},
                    onSetForward = {},
                    onConfirmForward = {},
                    onToggleReaction = { _, _, _ -> },
                    onDeleteMessage = { _, _ -> },
                    onTogglePin = {},
                    onToggleArchive = {},
                    onDeleteChat = {},
                    onOpenAiStudioWithBitmap = { _, _ -> },
                    onNotify = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Type draft message first
        composeTestRule.onNodeWithTag("message_input").performTextInput("Love ")
        composeTestRule.waitForIdle()

        // Open Emoji & Sticker picker (draft must be preserved!)
        composeTestRule.onNodeWithTag("emoji_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("emoji_sticker_picker").assertIsDisplayed()
        composeTestRule.onNodeWithTag("message_input").assertTextContains("Love ")

        // Search for kiss emoji & insert it
        composeTestRule.onNodeWithTag("emoji_search_input").performTextInput("kiss")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("😘").performClick()
        composeTestRule.onNodeWithText("💋").performClick()
        composeTestRule.waitForIdle()

        // Switch to Stickers tab and back to keyboard: draft MUST stay intact
        composeTestRule.onNodeWithTag("tab_stickers").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("picker_keyboard_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("message_input").assertTextContains("Love 😘💋")

        // Send message with inserted emojis
        composeTestRule.onNodeWithTag("send_message_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Love 😘💋", lastSentText)
    }

    @Test
    fun stickerSelection_sendsDirectly_andRendersStickerBubbleInChat() {
        val room = ChatRoom(
            id = "dm_me_bilal",
            type = "direct",
            title = "Bilal",
            memberUids = listOf("me", "bilal"),
            memberNames = mapOf("me" to "Me", "bilal" to "Bilal")
        )
        var sentSticker: StickerItem? = null
        val incomingSticker = ChatMessage(
            id = "msg_stk_1",
            chatId = room.id,
            senderId = "bilal",
            senderName = "Bilal",
            memberUids = listOf("me", "bilal"),
            type = MessageType.IMAGE.wireValue,
            text = "Romantic Hug",
            mediaFileName = "sticker_romantic_hug.png",
            mediaMimeType = "image/png",
            createdAt = Timestamp.now()
        )
        assertTrue(incomingSticker.isStickerMessage)
        assertEquals("romantic_hug", incomingSticker.stickerKey)

        composeTestRule.setContent {
            MaterialTheme {
                ChatDetailScreen(
                    chatId = room.id,
                    currentUserId = "me",
                    chat = room,
                    allChats = listOf(room),
                    messagesState = UiState.Success(listOf(incomingSticker)),
                    usersMap = mapOf("bilal" to PublicProfile(userId = "bilal", displayName = "Bilal")),
                    replyingTo = null,
                    forwardingMessage = null,
                    e2eeEnabled = false,
                    onBack = {},
                    onSendText = { _, _ -> },
                    onSendMedia = { _, _, _, _, _, _, _, _, _ -> },
                    onSendBitmap = { _, _, _, _ -> },
                    onSendSticker = { _, st -> sentSticker = st },
                    onComposerTextChanged = { _, _ -> },
                    onStopTyping = {},
                    onMarkMessagesRead = { _, _, _ -> },
                    onSetReply = {},
                    onSetForward = {},
                    onConfirmForward = {},
                    onToggleReaction = { _, _, _ -> },
                    onDeleteMessage = { _, _ -> },
                    onTogglePin = {},
                    onToggleArchive = {},
                    onDeleteChat = {},
                    onOpenAiStudioWithBitmap = { _, _ -> },
                    onNotify = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Incoming sticker renders cleanly with floating sticker bubble
        composeTestRule.onNodeWithTag("sticker_message_content_msg_stk_1", useUnmergedTree = true)
            .assertIsDisplayed()

        // Open picker -> Stickers tab -> tap Romantic Kiss sticker
        composeTestRule.onNodeWithTag("emoji_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_stickers").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sticker_item_romantic_kiss").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(sentSticker)
        assertEquals("romantic_kiss", sentSticker?.id)
        assertEquals("sticker_romantic_kiss.png", sentSticker?.wireFileName)
    }

    @Test
    fun emojiStickerStore_tracksRecents_packs_andDetectsAnimatedWebpHeader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EmojiStickerStore(context)

        // Record recent emoji & sticker
        store.recordEmoji("🎁")
        store.recordSticker("romantic_rose")
        assertEquals("🎁", store.state.value.recentEmojis.first())
        assertEquals("romantic_rose", store.state.value.recentStickers().first().id)

        // Toggle built-in pack removal and re-add
        store.toggleBuiltInPack("wishes_party")
        assertFalse(store.state.value.installedBuiltInPackIds.contains("wishes_party"))
        store.toggleBuiltInPack("wishes_party")
        assertTrue(store.state.value.installedBuiltInPackIds.contains("wishes_party"))

        // Create and delete custom sticker pack
        val created = store.createCustomPack("Couple Memes", "💖")
        assertNotNull(created)
        assertTrue(store.state.value.customPacks.any { it.id == created?.id })
        store.deleteCustomPack(created!!.id)
        assertFalse(store.state.value.customPacks.any { it.id == created.id })

        // Verify Romantic & Gifts catalog lookups
        assertNotNull(EmojiStickerCatalog.findBuiltInStickerByKey("sticker_romantic_kiss.png"))
        assertNotNull(EmojiStickerCatalog.findBuiltInStickerByKey("romantic_gift"))
        assertTrue(EmojiStickerCatalog.searchEmojis("hug").isNotEmpty())
        assertTrue(EmojiStickerCatalog.searchEmojis("gift").isNotEmpty())

        // Verify animated WebP VP8X header detection
        val animHeader = ByteArray(24)
        "RIFF".toByteArray().copyInto(animHeader, 0)
        "WEBP".toByteArray().copyInto(animHeader, 8)
        "VP8X".toByteArray().copyInto(animHeader, 12)
        animHeader[20] = 0x02 // animation flag bit
        assertTrue(EmojiStickerStore.isAnimatedWebpBytes(animHeader))

        val staticHeader = animHeader.copyOf()
        staticHeader[20] = 0x00
        assertFalse(EmojiStickerStore.isAnimatedWebpBytes(staticHeader))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp")
    fun picker_remainsUsableOnCompactPhoneScreen() {
        composeTestRule.setContent {
            MaterialTheme {
                EmojiStickerPicker(
                    activeTab = PickerTab.STICKERS,
                    onTabSelected = {},
                    prefsState = EmojiStickerPrefsState(),
                    isDarkTheme = true,
                    onEmojiSelected = {},
                    onBackspace = {},
                    onStickerSelected = {},
                    onOpenKeyboard = {},
                    onPickCustomStickerImage = {},
                    onToggleBuiltInPack = {},
                    onCreateCustomPack = { _, _ -> },
                    onDeleteCustomPack = {},
                    onDeleteCustomSticker = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("emoji_sticker_picker").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_emoji").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_stickers").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sticker_grid").assertIsDisplayed()
    }

    @Test
    fun recentStickerLongPress_opensContextMenuAndRemovesOnlyTargetSticker() {
        var prefs by mutableStateOf(
            EmojiStickerPrefsState(recentStickerIds = listOf("romantic_kiss", "romantic_hug"))
        )
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EmojiStickerStore(context)
        store.recordSticker("romantic_hug")
        store.recordSticker("romantic_kiss")
        store.removeRecentSticker("romantic_kiss")
        assertEquals(listOf("romantic_hug"), store.state.value.recentStickerIds)

        composeTestRule.setContent {
            MaterialTheme {
                EmojiStickerPicker(
                    activeTab = PickerTab.STICKERS,
                    onTabSelected = {},
                    prefsState = prefs,
                    isDarkTheme = false,
                    onEmojiSelected = {},
                    onBackspace = {},
                    onStickerSelected = {},
                    onOpenKeyboard = {},
                    onPickCustomStickerImage = {},
                    onToggleBuiltInPack = {},
                    onCreateCustomPack = { _, _ -> },
                    onDeleteCustomPack = {},
                    onDeleteCustomSticker = {},
                    onRemoveRecentSticker = { id ->
                        prefs = prefs.copy(
                            recentStickerIds = prefs.recentStickerIds.filterNot { it == id }
                        )
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Switch to Recent stickers tab
        composeTestRule.onNodeWithTag("sticker_pack_recent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sticker_item_romantic_kiss").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sticker_item_romantic_hug").assertIsDisplayed()

        // Long-press romantic_kiss -> context menu appears -> remove from Recent
        composeTestRule.onNodeWithTag("sticker_item_romantic_kiss").performTouchInput {
            longClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("remove_recent_sticker_romantic_kiss").assertIsDisplayed()
        composeTestRule.onNodeWithTag("remove_recent_sticker_romantic_kiss").performClick()
        composeTestRule.waitForIdle()

        // Only romantic_kiss is removed; romantic_hug stays in Recent
        composeTestRule.onNodeWithTag("sticker_item_romantic_kiss").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sticker_item_romantic_hug").assertIsDisplayed()
    }
}

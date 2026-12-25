package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EmojiStickerStore
import com.example.data.model.ChatMessage
import com.example.data.model.EmojiStickerCatalog
import com.example.data.model.MessageType
import com.example.ui.components.LinkExtractor
import com.example.ui.components.nextVoicePlaybackSpeed
import com.example.ui.components.voiceSpeedLabel
import com.example.ui.screens.deleteLastGraphemeCluster
import com.example.ui.screens.formatPinnedPreviewText
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatExperienceEnhancementTest {

    @Test
    fun stickerCatalog_includesEverydayQuickPackAndSupportsSearch() {
        val allPacks = EmojiStickerCatalog.builtInStickerPacks
        assertTrue(allPacks.any { it.id == "everyday_greetings" })

        val allStickers = allPacks.flatMap { it.stickers }
        val packsById = allPacks.associateBy { it.id }

        val brbResults = EmojiStickerCatalog.searchStickers("brb", allStickers, packsById)
        assertTrue(brbResults.any { it.id == "daily_brb" })

        val packTitleResults = EmojiStickerCatalog.searchStickers("romantic", allStickers, packsById)
        assertTrue(packTitleResults.any { it.packId == "romantic_gifts" })

        val subtextResults = EmojiStickerCatalog.searchStickers("omw", allStickers, packsById)
        assertTrue(subtextResults.any { it.id == "daily_omw" })

        val noResults = EmojiStickerCatalog.searchStickers("zzzz_no_such_sticker", allStickers, packsById)
        assertTrue(noResults.isEmpty())

        assertEquals(allStickers.size, EmojiStickerCatalog.searchStickers("   ", allStickers, packsById).size)
    }

    @Test
    fun stickerSearchScope_filtersWithinPackFavoritesAndRecents() {
        val allPacks = EmojiStickerCatalog.builtInStickerPacks
        val allStickers = allPacks.flatMap { it.stickers }
        val packsById = allPacks.associateBy { it.id }

        val matches = EmojiStickerCatalog.searchStickers("o", allStickers, packsById)
        val counts = EmojiStickerCatalog.matchCountsByPack(matches)
        assertTrue(counts.isNotEmpty())
        assertEquals(matches.size, counts.values.sum())

        val everydayOnly = EmojiStickerCatalog.applySearchScope(matches, "everyday_greetings")
        assertTrue(everydayOnly.all { it.packId == "everyday_greetings" })

        val favOnly = EmojiStickerCatalog.applySearchScope(
            allMatching = matches,
            scopePackId = "__favorites__",
            favoriteIds = setOf("daily_ok")
        )
        assertTrue(favOnly.all { it.id == "daily_ok" })

        val recentOnly = EmojiStickerCatalog.applySearchScope(
            allMatching = matches,
            scopePackId = "__recent__",
            recentIds = setOf("daily_omw")
        )
        assertTrue(recentOnly.all { it.id == "daily_omw" })

        assertEquals(matches.size, EmojiStickerCatalog.applySearchScope(matches, null).size)
        assertEquals(matches.size, EmojiStickerCatalog.applySearchScope(matches, "__all__").size)
    }

    @Test
    fun stickerStore_togglesFavoritesAndOrdersRecents() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EmojiStickerStore(context)

        val added = store.toggleFavoriteSticker("daily_ok")
        assertTrue(added)
        assertTrue(store.state.value.isFavoriteSticker("daily_ok"))
        assertTrue(store.state.value.favoriteStickers().any { it.id == "daily_ok" })

        val removed = store.toggleFavoriteSticker("daily_ok")
        assertFalse(removed)
        assertFalse(store.state.value.isFavoriteSticker("daily_ok"))

        store.recordSticker("romantic_rose")
        store.recordSticker("daily_brb")
        assertEquals(listOf("daily_brb", "romantic_rose"), store.state.value.recentStickerIds.take(2))

        store.removeRecentSticker("daily_brb")
        assertFalse(store.state.value.recentStickerIds.contains("daily_brb"))
        assertTrue(store.state.value.recentStickerIds.contains("romantic_rose"))
    }

    @Test
    fun stickerStore_editsAndReordersCustomPacks() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EmojiStickerStore(context)

        val packA = store.createCustomPack("First Pack", "⭐")
        val packB = store.createCustomPack("Second Pack", "🔥")
        assertNotNull(packA)
        assertNotNull(packB)

        // Blank rename rejected
        assertFalse(store.updateCustomPack(packA!!.id, "   ", "🎉"))

        // Rename + icon update succeeds
        assertTrue(store.updateCustomPack(packA.id, "Daily Vibes", "🎉"))
        val renamed = store.state.value.customPacks.first { it.id == packA.id }
        assertEquals("Daily Vibes", renamed.title)
        assertEquals("🎉", renamed.iconEmoji)

        // Reorder packB above packA
        val beforeOrder = store.state.value.customPacks.map { it.id }
        assertEquals(listOf(packA.id, packB!!.id), beforeOrder.takeLast(2))
        assertFalse(store.moveCustomPack(packB.id, 1)) // already last
        assertTrue(store.moveCustomPack(packB.id, -1))
        val afterOrder = store.state.value.customPacks.map { it.id }
        assertEquals(listOf(packB.id, packA.id), afterOrder.takeLast(2))
    }

    @Test
    fun voicePlaybackSpeed_cyclesAndFormatsLabels() {
        assertEquals("1x", voiceSpeedLabel(1f))
        assertEquals("1.5x", voiceSpeedLabel(1.5f))
        assertEquals("2x", voiceSpeedLabel(2f))

        assertEquals(1.5f, nextVoicePlaybackSpeed(1f))
        assertEquals(2f, nextVoicePlaybackSpeed(1.5f))
        assertEquals(1f, nextVoicePlaybackSpeed(2f))
    }

    @Test
    fun chatDetailHelpers_handleGraphemesAndPinnedPreviewLabels() {
        assertEquals("Hi ", deleteLastGraphemeCluster("Hi 👋"))
        assertEquals("", deleteLastGraphemeCluster("👍"))
        assertEquals("", deleteLastGraphemeCluster(""))

        val sticker = ChatMessage(
            id = "m_pin_sticker",
            type = MessageType.IMAGE.wireValue,
            mediaFileName = "sticker_daily_ok.png",
            mediaMimeType = "image/png"
        )
        assertEquals("Sticker", formatPinnedPreviewText(sticker))

        val doc = ChatMessage(
            id = "m_pin_doc",
            type = MessageType.DOCUMENT.wireValue,
            mediaFileName = "agenda.pdf"
        )
        assertEquals("agenda.pdf", formatPinnedPreviewText(doc))

        val textMsg = ChatMessage(
            id = "m_pin_text",
            type = MessageType.TEXT.wireValue,
            text = "Meet at 5pm"
        )
        assertEquals("Meet at 5pm", formatPinnedPreviewText(textMsg))
    }

    @Test
    fun stickerMessageKey_distinguishesStickersFromRegularImages() {
        val stickerMsg = ChatMessage(
            id = "m_sticker",
            type = MessageType.IMAGE.wireValue,
            mediaFileName = "sticker_daily_ok.png",
            mediaMimeType = "image/png"
        )
        assertTrue(stickerMsg.isStickerMessage)
        assertEquals("daily_ok", stickerMsg.stickerKey)
        assertNotNull(EmojiStickerCatalog.findBuiltInStickerByKey(stickerMsg.stickerKey))

        val regularPhoto = ChatMessage(
            id = "m_photo",
            type = MessageType.IMAGE.wireValue,
            mediaFileName = "vacation_sunset.jpg",
            mediaMimeType = "image/jpeg"
        )
        assertFalse(regularPhoto.isStickerMessage)
    }

    @Test
    fun manualLocationLinks_validateSafeWebUrlsOnly() {
        assertTrue(LinkExtractor.isSafeWebUrl("https://maps.google.com/?q=Central+Park+NYC"))
        assertTrue(LinkExtractor.isSafeWebUrl("https://www.openstreetmap.org/?mlat=51.5&mlon=-0.1"))
        assertTrue(LinkExtractor.isSafeWebUrl("https://maps.apple.com/?q=Tokyo+Station"))

        assertFalse(LinkExtractor.isSafeWebUrl("javascript:alert(1)"))
        assertFalse(LinkExtractor.isSafeWebUrl("http://localhost:8080/maps?q=secret"))
        assertFalse(LinkExtractor.isSafeWebUrl("file:///etc/passwd"))
        assertFalse(LinkExtractor.isSafeWebUrl("not a url"))
    }
}

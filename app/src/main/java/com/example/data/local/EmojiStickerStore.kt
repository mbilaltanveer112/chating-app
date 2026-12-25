package com.example.data.local

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.EmojiStickerCatalog
import com.example.data.model.StickerItem
import com.example.data.model.StickerPack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val Context.emojiStickerDataStore by preferencesDataStore(name = "pulsechat_emoji_sticker_prefs")

data class CustomStickerPackMeta(
    val id: String,
    val title: String,
    val iconEmoji: String = "⭐"
)

data class EmojiStickerPrefsState(
    val recentEmojis: List<String> = EmojiStickerCatalog.DEFAULT_RECENT_EMOJIS,
    val recentStickerIds: List<String> = emptyList(),
    val favoriteStickerIds: List<String> = emptyList(),
    val installedBuiltInPackIds: Set<String> = EmojiStickerCatalog.defaultInstalledPackIds,
    val customPacks: List<CustomStickerPackMeta> = emptyList(),
    val customStickers: List<StickerItem> = emptyList()
) {
    /** Returns all active packs (installed built-in packs + user-created custom packs). */
    fun installedPacks(): List<StickerPack> {
        val builtIn = EmojiStickerCatalog.builtInStickerPacks.filter {
            installedBuiltInPackIds.contains(it.id)
        }
        val custom = customPacks.map { meta ->
            StickerPack(
                id = meta.id,
                title = meta.title,
                description = "Custom sticker pack",
                iconEmoji = meta.iconEmoji,
                isBuiltIn = false,
                stickers = customStickers.filter { it.packId == meta.id }
            )
        }
        return builtIn + custom
    }

    fun findStickerById(id: String): StickerItem? =
        EmojiStickerCatalog.findBuiltInStickerByKey(id)
            ?: customStickers.firstOrNull { it.id == id }

    fun recentStickers(): List<StickerItem> =
        recentStickerIds.mapNotNull { findStickerById(it) }

    fun favoriteStickers(): List<StickerItem> =
        favoriteStickerIds.mapNotNull { findStickerById(it) }

    fun isFavoriteSticker(stickerId: String): Boolean =
        favoriteStickerIds.contains(stickerId)
}

/**
 * Local DataStore + filesDir persistence for recent emojis, recent stickers,
 * installed/removed sticker packs, and user-imported PNG/WebP/animated WebP stickers.
 */
class EmojiStickerStore(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(EmojiStickerPrefsState())
    val state: StateFlow<EmojiStickerPrefsState> = _state.asStateFlow()
    private val hasMutatedBeforeLoad = java.util.concurrent.atomic.AtomicBoolean(false)

    init {
        scope.launch { loadFromDisk() }
    }

    private suspend fun loadFromDisk() {
        val prefs = runCatching { context.emojiStickerDataStore.data.first() }.getOrNull() ?: return
        if (hasMutatedBeforeLoad.get()) return
        val recentEmojis = decodeStringList(prefs[KEY_RECENT_EMOJIS])
            .ifEmpty { EmojiStickerCatalog.DEFAULT_RECENT_EMOJIS }
        val recentStickers = decodeStringList(prefs[KEY_RECENT_STICKERS])
        val favoriteStickers = decodeStringList(prefs[KEY_FAVORITE_STICKERS])
        val installedRaw = prefs[KEY_INSTALLED_PACKS]
        val installed = if (installedRaw != null) {
            decodeStringList(installedRaw).toSet()
        } else {
            EmojiStickerCatalog.defaultInstalledPackIds
        }
        val customPacks = decodeCustomPacks(prefs[KEY_CUSTOM_PACKS])
        val customStickers = decodeCustomStickers(prefs[KEY_CUSTOM_STICKERS])
            .filter { item ->
                item.localFilePath.isNullOrBlank() || File(item.localFilePath).exists()
            }
        if (hasMutatedBeforeLoad.get()) return
        _state.value = EmojiStickerPrefsState(
            recentEmojis = recentEmojis,
            recentStickerIds = recentStickers,
            favoriteStickerIds = favoriteStickers,
            installedBuiltInPackIds = installed,
            customPacks = customPacks,
            customStickers = customStickers
        )
    }

    fun recordEmoji(emoji: String) {
        if (emoji.isBlank()) return
        hasMutatedBeforeLoad.set(true)
        val updated = (listOf(emoji) + _state.value.recentEmojis.filterNot { it == emoji })
            .take(MAX_RECENT_EMOJIS)
        _state.value = _state.value.copy(recentEmojis = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_RECENT_EMOJIS] = encodeStringList(updated)
            }
        }
    }

    fun recordSticker(stickerId: String) {
        if (stickerId.isBlank()) return
        hasMutatedBeforeLoad.set(true)
        val updated = (listOf(stickerId) + _state.value.recentStickerIds.filterNot { it == stickerId })
            .take(MAX_RECENT_STICKERS)
        _state.value = _state.value.copy(recentStickerIds = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_RECENT_STICKERS] = encodeStringList(updated)
            }
        }
    }

    fun removeRecentSticker(stickerId: String) {
        if (stickerId.isBlank()) return
        hasMutatedBeforeLoad.set(true)
        val updated = _state.value.recentStickerIds.filterNot { it == stickerId }
        _state.value = _state.value.copy(recentStickerIds = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_RECENT_STICKERS] = encodeStringList(updated)
            }
        }
    }

    /** Toggles a sticker in/out of the user's persisted Favorites collection. Returns true if now favorited. */
    fun toggleFavoriteSticker(stickerId: String): Boolean {
        if (stickerId.isBlank()) return false
        hasMutatedBeforeLoad.set(true)
        val current = _state.value.favoriteStickerIds
        val nowFavorite = !current.contains(stickerId)
        val updated = if (nowFavorite) {
            (listOf(stickerId) + current.filterNot { it == stickerId }).take(MAX_FAVORITE_STICKERS)
        } else {
            current.filterNot { it == stickerId }
        }
        _state.value = _state.value.copy(favoriteStickerIds = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_FAVORITE_STICKERS] = encodeStringList(updated)
            }
        }
        return nowFavorite
    }

    fun toggleBuiltInPack(packId: String) {
        hasMutatedBeforeLoad.set(true)
        val current = _state.value.installedBuiltInPackIds
        val updated = if (current.contains(packId)) {
            current - packId
        } else {
            current + packId
        }
        _state.value = _state.value.copy(installedBuiltInPackIds = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_INSTALLED_PACKS] = encodeStringList(updated.toList())
            }
        }
    }

    fun createCustomPack(title: String, iconEmoji: String = "⭐"): CustomStickerPackMeta? {
        val cleanTitle = title.trim().take(28)
        if (cleanTitle.isEmpty()) return null
        hasMutatedBeforeLoad.set(true)
        val pack = CustomStickerPackMeta(
            id = "custom_pack_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            title = cleanTitle,
            iconEmoji = iconEmoji.ifBlank { "⭐" }
        )
        val updated = _state.value.customPacks + pack
        _state.value = _state.value.copy(customPacks = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_CUSTOM_PACKS] = encodeCustomPacks(updated)
            }
        }
        return pack
    }

    /** Updates the title and icon emoji of an existing custom sticker pack. */
    fun updateCustomPack(packId: String, title: String, iconEmoji: String): Boolean {
        val cleanTitle = title.trim().take(28)
        if (cleanTitle.isEmpty()) return false
        val current = _state.value.customPacks
        val idx = current.indexOfFirst { it.id == packId }
        if (idx < 0) return false
        val existing = current[idx]
        val nextIcon = iconEmoji.trim().ifBlank { existing.iconEmoji }
        if (existing.title == cleanTitle && existing.iconEmoji == nextIcon) return false

        hasMutatedBeforeLoad.set(true)
        val updated = current.toMutableList().apply {
            this[idx] = existing.copy(title = cleanTitle, iconEmoji = nextIcon)
        }
        _state.value = _state.value.copy(customPacks = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_CUSTOM_PACKS] = encodeCustomPacks(updated)
            }
        }
        return true
    }

    /**
     * Moves a custom sticker pack earlier ([direction] < 0) or later ([direction] > 0) in order.
     * Returns true if the order changed.
     */
    fun moveCustomPack(packId: String, direction: Int): Boolean {
        if (direction == 0) return false
        val current = _state.value.customPacks
        val fromIdx = current.indexOfFirst { it.id == packId }
        if (fromIdx < 0) return false
        val step = if (direction < 0) -1 else 1
        val toIdx = (fromIdx + step).coerceIn(0, current.lastIndex)
        if (toIdx == fromIdx) return false

        hasMutatedBeforeLoad.set(true)
        val updated = current.toMutableList().apply {
            val item = removeAt(fromIdx)
            add(toIdx, item)
        }
        _state.value = _state.value.copy(customPacks = updated)
        scope.launch {
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_CUSTOM_PACKS] = encodeCustomPacks(updated)
            }
        }
        return true
    }

    fun deleteCustomPack(packId: String) {
        hasMutatedBeforeLoad.set(true)
        val removedStickers = _state.value.customStickers.filter { it.packId == packId }
        val updatedPacks = _state.value.customPacks.filterNot { it.id == packId }
        val updatedStickers = _state.value.customStickers.filterNot { it.packId == packId }
        val removedIds = removedStickers.map { it.id }.toSet()
        val updatedRecent = _state.value.recentStickerIds.filterNot { removedIds.contains(it) }
        val updatedFavorites = _state.value.favoriteStickerIds.filterNot { removedIds.contains(it) }
        _state.value = _state.value.copy(
            customPacks = updatedPacks,
            customStickers = updatedStickers,
            recentStickerIds = updatedRecent,
            favoriteStickerIds = updatedFavorites
        )
        scope.launch {
            removedStickers.forEach { st ->
                st.localFilePath?.let { path -> runCatching { File(path).delete() } }
            }
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_CUSTOM_PACKS] = encodeCustomPacks(updatedPacks)
                prefs[KEY_CUSTOM_STICKERS] = encodeCustomStickers(updatedStickers)
                prefs[KEY_RECENT_STICKERS] = encodeStringList(updatedRecent)
                prefs[KEY_FAVORITE_STICKERS] = encodeStringList(updatedFavorites)
            }
        }
    }

    fun deleteCustomSticker(stickerId: String) {
        val target = _state.value.customStickers.firstOrNull { it.id == stickerId } ?: return
        hasMutatedBeforeLoad.set(true)
        val updatedStickers = _state.value.customStickers.filterNot { it.id == stickerId }
        val updatedRecent = _state.value.recentStickerIds.filterNot { it == stickerId }
        val updatedFavorites = _state.value.favoriteStickerIds.filterNot { it == stickerId }
        _state.value = _state.value.copy(
            customStickers = updatedStickers,
            recentStickerIds = updatedRecent,
            favoriteStickerIds = updatedFavorites
        )
        scope.launch {
            target.localFilePath?.let { path -> runCatching { File(path).delete() } }
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_CUSTOM_STICKERS] = encodeCustomStickers(updatedStickers)
                prefs[KEY_RECENT_STICKERS] = encodeStringList(updatedRecent)
                prefs[KEY_FAVORITE_STICKERS] = encodeStringList(updatedFavorites)
            }
        }
    }

    /**
     * Copies a user-selected image (PNG, WebP, animated WebP, or JPEG) into private app storage
     * and registers it as a custom sticker inside the given pack (creating a default "My Stickers"
     * pack automatically when needed).
     */
    suspend fun importCustomSticker(
        uri: Uri,
        targetPackId: String? = null,
        label: String = "My Sticker"
    ): Result<StickerItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.lowercase()
                ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString())
                    ?.takeIf { it.isNotBlank() }
                    ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }
                ?: "image/png"
            val normalizedMime = when {
                detectedMime.contains("webp") -> "image/webp"
                detectedMime.contains("png") -> "image/png"
                detectedMime.contains("jpeg") || detectedMime.contains("jpg") -> "image/jpeg"
                else -> "image/png"
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not read selected image.")
            if (bytes.isEmpty()) error("Selected image is empty.")
            if (bytes.size > MAX_CUSTOM_STICKER_BYTES) {
                error("Sticker file must be under 4 MB.")
            }

            val isAnimatedWebp = normalizedMime == "image/webp" && isAnimatedWebpBytes(bytes)
            val ext = when (normalizedMime) {
                "image/webp" -> "webp"
                "image/jpeg" -> "jpg"
                else -> "png"
            }

            val packId = resolveOrEnsureCustomPackId(targetPackId)
            val stickerId = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val dir = File(context.filesDir, "custom_stickers").apply { mkdirs() }
            val destFile = File(dir, "$stickerId.$ext")
            destFile.writeBytes(bytes)

            val sticker = StickerItem(
                id = stickerId,
                packId = packId,
                label = label.trim().ifBlank { "My Sticker" }.take(24),
                localFilePath = destFile.absolutePath,
                mimeType = normalizedMime,
                isAnimated = isAnimatedWebp,
                isCustom = true
            )

            val updatedStickers = listOf(sticker) + _state.value.customStickers
            _state.value = _state.value.copy(customStickers = updatedStickers)
            context.emojiStickerDataStore.edit { prefs ->
                prefs[KEY_CUSTOM_STICKERS] = encodeCustomStickers(updatedStickers)
            }
            sticker
        }
    }

    private suspend fun resolveOrEnsureCustomPackId(targetPackId: String?): String {
        val currentPacks = _state.value.customPacks
        if (!targetPackId.isNullOrBlank() && currentPacks.any { it.id == targetPackId }) {
            return targetPackId
        }
        val existingDefault = currentPacks.firstOrNull { it.id == DEFAULT_CUSTOM_PACK_ID }
        if (existingDefault != null) return existingDefault.id

        val newPack = CustomStickerPackMeta(
            id = DEFAULT_CUSTOM_PACK_ID,
            title = "My Stickers",
            iconEmoji = "⭐"
        )
        val updatedPacks = listOf(newPack) + currentPacks
        _state.value = _state.value.copy(customPacks = updatedPacks)
        context.emojiStickerDataStore.edit { prefs ->
            prefs[KEY_CUSTOM_PACKS] = encodeCustomPacks(updatedPacks)
        }
        return newPack.id
    }

    companion object {
        const val DEFAULT_CUSTOM_PACK_ID = "custom_my_stickers"
        private const val MAX_RECENT_EMOJIS = 36
        private const val MAX_RECENT_STICKERS = 24
        private const val MAX_FAVORITE_STICKERS = 60
        private const val MAX_CUSTOM_STICKER_BYTES = 4 * 1024 * 1024

        private val KEY_RECENT_EMOJIS = stringPreferencesKey("recent_emojis")
        private val KEY_RECENT_STICKERS = stringPreferencesKey("recent_stickers")
        private val KEY_FAVORITE_STICKERS = stringPreferencesKey("favorite_stickers")
        private val KEY_INSTALLED_PACKS = stringPreferencesKey("installed_built_in_packs")
        private val KEY_CUSTOM_PACKS = stringPreferencesKey("custom_packs_json")
        private val KEY_CUSTOM_STICKERS = stringPreferencesKey("custom_stickers_json")

        /**
         * Parses RIFF/WEBP VP8X header bytes to detect animated WebP stickers (bit 0x02 at offset 20).
         */
        internal fun isAnimatedWebpBytes(bytes: ByteArray): Boolean {
            if (bytes.size < 21) return false
            val isRiff = bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte()
            val isWebp = bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            val isVp8x = bytes[12] == 'V'.code.toByte() &&
                bytes[13] == 'P'.code.toByte() &&
                bytes[14] == '8'.code.toByte() &&
                bytes[15] == 'X'.code.toByte()
            if (!isRiff || !isWebp || !isVp8x) return false
            val flags = bytes[20].toInt() and 0xFF
            return (flags and 0x02) != 0
        }

        private fun encodeStringList(items: List<String>): String =
            JSONArray(items).toString()

        private fun decodeStringList(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val value = arr.optString(i)
                        if (value.isNotBlank()) add(value)
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun encodeCustomPacks(packs: List<CustomStickerPackMeta>): String {
            val arr = JSONArray()
            packs.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("title", p.title)
                        .put("iconEmoji", p.iconEmoji)
                )
            }
            return arr.toString()
        }

        private fun decodeCustomPacks(raw: String?): List<CustomStickerPackMeta> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        val title = obj.optString("title")
                        if (id.isNotBlank() && title.isNotBlank()) {
                            add(
                                CustomStickerPackMeta(
                                    id = id,
                                    title = title,
                                    iconEmoji = obj.optString("iconEmoji").ifBlank { "⭐" }
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun encodeCustomStickers(stickers: List<StickerItem>): String {
            val arr = JSONArray()
            stickers.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("packId", s.packId)
                        .put("label", s.label)
                        .put("localFilePath", s.localFilePath.orEmpty())
                        .put("mimeType", s.mimeType)
                        .put("isAnimated", s.isAnimated)
                )
            }
            return arr.toString()
        }

        private fun decodeCustomStickers(raw: String?): List<StickerItem> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id")
                        val packId = obj.optString("packId")
                        val localPath = obj.optString("localFilePath").takeIf { it.isNotBlank() }
                        if (id.isNotBlank() && packId.isNotBlank()) {
                            add(
                                StickerItem(
                                    id = id,
                                    packId = packId,
                                    label = obj.optString("label").ifBlank { "My Sticker" },
                                    localFilePath = localPath,
                                    mimeType = obj.optString("mimeType").ifBlank { "image/png" },
                                    isAnimated = obj.optBoolean("isAnimated", false),
                                    isCustom = true
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

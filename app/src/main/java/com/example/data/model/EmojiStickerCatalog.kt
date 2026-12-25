package com.example.data.model

import com.example.R

const val STICKER_FILE_PREFIX = "sticker_"

enum class EmojiCategory(val label: String, val iconEmoji: String) {
    RECENT("Recent", "🕒"),
    SMILEYS("Smileys & Emotions", "😀"),
    PEOPLE("People", "👋"),
    ANIMALS("Animals & Nature", "🐾"),
    FOOD("Food & Drink", "🍔"),
    ACTIVITIES("Activities", "⚽"),
    TRAVEL("Travel & Places", "✈️"),
    OBJECTS("Objects", "💡"),
    SYMBOLS("Symbols", "❤️"),
    FLAGS("Flags", "🏁")
}

data class EmojiEntry(
    val emoji: String,
    val name: String,
    val keywords: String,
    val category: EmojiCategory
)

data class StickerItem(
    val id: String,
    val packId: String,
    val label: String,
    val drawableRes: Int? = null,
    val localFilePath: String? = null,
    val remoteUrl: String? = null,
    val mimeType: String = "image/png",
    val badgeEmoji: String = "",
    val badgeSubtext: String = "",
    val accentStartHex: Long = 0xFFFF6B9D,
    val accentEndHex: Long = 0xFFC44569,
    val isAnimated: Boolean = false,
    val isCustom: Boolean = false
) {
    val fileExtension: String
        get() = when (mimeType.lowercase()) {
            "image/webp" -> "webp"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> "png"
        }

    val wireFileName: String
        get() = "$STICKER_FILE_PREFIX${id}.$fileExtension"
}

data class StickerPack(
    val id: String,
    val title: String,
    val description: String,
    val iconEmoji: String,
    val isBuiltIn: Boolean = true,
    val stickers: List<StickerItem> = emptyList()
)

object EmojiStickerCatalog {

    val DEFAULT_RECENT_EMOJIS: List<String> = listOf(
        "❤️", "😘", "🤗", "😂", "😍", "🥰", "🔥", "👍",
        "🌹", "🎁", "✨", "🎉", "😭", "🙏", "💕", "😊"
    )

    val allEmojis: List<EmojiEntry> = buildList {
        // Smileys & Emotions
        addAll(
            listOf(
                EmojiEntry("😀", "grinning face", "happy smile joy", EmojiCategory.SMILEYS),
                EmojiEntry("😃", "grinning big eyes", "happy smile joy", EmojiCategory.SMILEYS),
                EmojiEntry("😄", "grinning smiling eyes", "happy laugh smile", EmojiCategory.SMILEYS),
                EmojiEntry("😁", "beaming face", "grin happy smile", EmojiCategory.SMILEYS),
                EmojiEntry("😆", "laughing squinting", "haha lol funny", EmojiCategory.SMILEYS),
                EmojiEntry("😅", "grinning sweat", "phew relief nervous laugh", EmojiCategory.SMILEYS),
                EmojiEntry("🤣", "rolling laughing", "rofl lmao funny lol", EmojiCategory.SMILEYS),
                EmojiEntry("😂", "tears of joy", "lol funny laugh cry", EmojiCategory.SMILEYS),
                EmojiEntry("🙂", "slightly smiling", "smile ok nice", EmojiCategory.SMILEYS),
                EmojiEntry("😉", "winking face", "wink flirt playful", EmojiCategory.SMILEYS),
                EmojiEntry("😊", "smiling blushing", "happy blush warm sweet", EmojiCategory.SMILEYS),
                EmojiEntry("😇", "smiling halo", "angel innocent good", EmojiCategory.SMILEYS),
                EmojiEntry("🥰", "smiling hearts", "love adorable romantic crush", EmojiCategory.SMILEYS),
                EmojiEntry("😍", "heart eyes", "love crush romantic gorgeous", EmojiCategory.SMILEYS),
                EmojiEntry("🤩", "star struck", "wow amazing excited", EmojiCategory.SMILEYS),
                EmojiEntry("😘", "blowing kiss", "kiss love romantic muah", EmojiCategory.SMILEYS),
                EmojiEntry("😗", "kissing face", "kiss love muah", EmojiCategory.SMILEYS),
                EmojiEntry("😚", "kissing closed eyes", "kiss blush romantic love", EmojiCategory.SMILEYS),
                EmojiEntry("😙", "kissing smiling eyes", "kiss cute love", EmojiCategory.SMILEYS),
                EmojiEntry("🥲", "smiling tear", "proud touched emotional", EmojiCategory.SMILEYS),
                EmojiEntry("😋", "savoring food", "yum delicious tasty", EmojiCategory.SMILEYS),
                EmojiEntry("😛", "tongue out", "playful silly", EmojiCategory.SMILEYS),
                EmojiEntry("😜", "winking tongue", "crazy playful joke", EmojiCategory.SMILEYS),
                EmojiEntry("🤪", "zany face", "goofy silly wild", EmojiCategory.SMILEYS),
                EmojiEntry("🤗", "hugging face", "hug warm cuddle romantic embrace", EmojiCategory.SMILEYS),
                EmojiEntry("🤭", "hand over mouth", "oops giggle shy", EmojiCategory.SMILEYS),
                EmojiEntry("🤫", "shushing face", "quiet secret shh", EmojiCategory.SMILEYS),
                EmojiEntry("🤔", "thinking face", "hmm think wonder", EmojiCategory.SMILEYS),
                EmojiEntry("😌", "relieved face", "calm peace chill", EmojiCategory.SMILEYS),
                EmojiEntry("😴", "sleeping face", "sleep goodnight tired zzz", EmojiCategory.SMILEYS),
                EmojiEntry("🥳", "partying face", "party birthday celebrate", EmojiCategory.SMILEYS),
                EmojiEntry("😎", "sunglasses face", "cool swag awesome", EmojiCategory.SMILEYS),
                EmojiEntry("🥺", "pleading face", "cute puppy eyes please", EmojiCategory.SMILEYS),
                EmojiEntry("😳", "flushed face", "shy blush surprised", EmojiCategory.SMILEYS),
                EmojiEntry("😮", "open mouth", "omg surprise wow", EmojiCategory.SMILEYS),
                EmojiEntry("😢", "crying face", "sad tear sorry", EmojiCategory.SMILEYS),
                EmojiEntry("😭", "loudly crying", "sad sob emotional miss", EmojiCategory.SMILEYS),
                EmojiEntry("😤", "steam nose", "angry mad hmph", EmojiCategory.SMILEYS),
                EmojiEntry("😡", "pouting face", "angry furious mad", EmojiCategory.SMILEYS),
                EmojiEntry("🤯", "exploding head", "mind blown shocked", EmojiCategory.SMILEYS),
                EmojiEntry("😱", "screaming fear", "omg shock scared", EmojiCategory.SMILEYS),
                EmojiEntry("😏", "smirking face", "smirk flirt sly", EmojiCategory.SMILEYS)
            )
        )

        // People
        addAll(
            listOf(
                EmojiEntry("👋", "waving hand", "hello hi bye wave", EmojiCategory.PEOPLE),
                EmojiEntry("🤚", "raised back hand", "stop wave", EmojiCategory.PEOPLE),
                EmojiEntry("✋", "raised hand", "high five stop", EmojiCategory.PEOPLE),
                EmojiEntry("👌", "ok hand", "perfect nice good", EmojiCategory.PEOPLE),
                EmojiEntry("✌️", "victory hand", "peace two", EmojiCategory.PEOPLE),
                EmojiEntry("🤞", "crossed fingers", "luck hope wish", EmojiCategory.PEOPLE),
                EmojiEntry("🤟", "love you gesture", "love rock sign", EmojiCategory.PEOPLE),
                EmojiEntry("🤘", "sign of horns", "rock metal", EmojiCategory.PEOPLE),
                EmojiEntry("👍", "thumbs up", "yes ok good approve", EmojiCategory.PEOPLE),
                EmojiEntry("👎", "thumbs down", "no bad dislike", EmojiCategory.PEOPLE),
                EmojiEntry("👏", "clapping hands", "bravo congrats applause", EmojiCategory.PEOPLE),
                EmojiEntry("🙌", "raising hands", "yay praise hooray", EmojiCategory.PEOPLE),
                EmojiEntry("🫶", "heart hands", "love care romantic thank you", EmojiCategory.PEOPLE),
                EmojiEntry("👐", "open hands", "hug welcome", EmojiCategory.PEOPLE),
                EmojiEntry("🤝", "handshake", "deal agree friend", EmojiCategory.PEOPLE),
                EmojiEntry("🙏", "folded hands", "please thanks pray gratitude", EmojiCategory.PEOPLE),
                EmojiEntry("💪", "flexed biceps", "strong gym muscle", EmojiCategory.PEOPLE),
                EmojiEntry("🫂", "people hugging", "hug embrace comfort romantic", EmojiCategory.PEOPLE),
                EmojiEntry("💏", "couple kiss", "kiss love romance couple", EmojiCategory.PEOPLE),
                EmojiEntry("💑", "couple heart", "love couple romantic date", EmojiCategory.PEOPLE),
                EmojiEntry("🧑‍🤝‍🧑", "holding hands", "couple together love", EmojiCategory.PEOPLE),
                EmojiEntry("💃", "woman dancing", "dance party fun", EmojiCategory.PEOPLE),
                EmojiEntry("🕺", "man dancing", "dance party fun", EmojiCategory.PEOPLE),
                EmojiEntry("👑", "crown", "king queen royal best", EmojiCategory.PEOPLE),
                EmojiEntry("👶", "baby", "cute child infant", EmojiCategory.PEOPLE),
                EmojiEntry("🙋", "raising hand", "me question hi", EmojiCategory.PEOPLE),
                EmojiEntry("🤷", "shrugging", "idk maybe whatever", EmojiCategory.PEOPLE),
                EmojiEntry("🤦", "facepalm", "oops doh sigh", EmojiCategory.PEOPLE)
            )
        )

        // Animals & Nature
        addAll(
            listOf(
                EmojiEntry("🐶", "dog face", "puppy cute pet", EmojiCategory.ANIMALS),
                EmojiEntry("🐱", "cat face", "kitty cute pet", EmojiCategory.ANIMALS),
                EmojiEntry("🐰", "rabbit face", "bunny cute", EmojiCategory.ANIMALS),
                EmojiEntry("🐻", "bear face", "teddy cuddle cute", EmojiCategory.ANIMALS),
                EmojiEntry("🐼", "panda", "cute bear", EmojiCategory.ANIMALS),
                EmojiEntry("🦁", "lion", "king wild strong", EmojiCategory.ANIMALS),
                EmojiEntry("🐯", "tiger", "wild cat fierce", EmojiCategory.ANIMALS),
                EmojiEntry("🦊", "fox", "cute clever", EmojiCategory.ANIMALS),
                EmojiEntry("🦋", "butterfly", "pretty love spring", EmojiCategory.ANIMALS),
                EmojiEntry("🐝", "honeybee", "sweet bee honey", EmojiCategory.ANIMALS),
                EmojiEntry("🕊️", "dove", "peace love bird", EmojiCategory.ANIMALS),
                EmojiEntry("🦢", "swan", "love grace white", EmojiCategory.ANIMALS),
                EmojiEntry("🌹", "rose", "flower romantic love gift red", EmojiCategory.ANIMALS),
                EmojiEntry("🌷", "tulip", "flower spring gift", EmojiCategory.ANIMALS),
                EmojiEntry("🌸", "cherry blossom", "flower pink spring", EmojiCategory.ANIMALS),
                EmojiEntry("💐", "bouquet", "flowers gift romantic", EmojiCategory.ANIMALS),
                EmojiEntry("🌻", "sunflower", "flower sunny happy", EmojiCategory.ANIMALS),
                EmojiEntry("🌺", "hibiscus", "flower tropical", EmojiCategory.ANIMALS),
                EmojiEntry("🍀", "four leaf clover", "luck green", EmojiCategory.ANIMALS),
                EmojiEntry("🌙", "crescent moon", "night goodnight romantic", EmojiCategory.ANIMALS),
                EmojiEntry("⭐", "star", "sparkle night shine", EmojiCategory.ANIMALS),
                EmojiEntry("🌟", "glowing star", "shine bright amazing", EmojiCategory.ANIMALS),
                EmojiEntry("🌈", "rainbow", "colorful happy hope", EmojiCategory.ANIMALS),
                EmojiEntry("☀️", "sun", "morning sunny warm", EmojiCategory.ANIMALS),
                EmojiEntry("🔥", "fire", "hot lit flame", EmojiCategory.ANIMALS),
                EmojiEntry("🌊", "water wave", "ocean beach", EmojiCategory.ANIMALS)
            )
        )

        // Food & Drink
        addAll(
            listOf(
                EmojiEntry("🍎", "red apple", "fruit healthy", EmojiCategory.FOOD),
                EmojiEntry("🍓", "strawberry", "sweet fruit romantic", EmojiCategory.FOOD),
                EmojiEntry("🍒", "cherries", "sweet fruit red", EmojiCategory.FOOD),
                EmojiEntry("🍇", "grapes", "fruit", EmojiCategory.FOOD),
                EmojiEntry("🍉", "watermelon", "fruit summer", EmojiCategory.FOOD),
                EmojiEntry("🥭", "mango", "fruit tropical sweet", EmojiCategory.FOOD),
                EmojiEntry("🍕", "pizza", "food dinner slice", EmojiCategory.FOOD),
                EmojiEntry("🍔", "hamburger", "burger food lunch", EmojiCategory.FOOD),
                EmojiEntry("🍟", "french fries", "food snack", EmojiCategory.FOOD),
                EmojiEntry("🌮", "taco", "food mexican", EmojiCategory.FOOD),
                EmojiEntry("🍜", "ramen bowl", "noodles soup food", EmojiCategory.FOOD),
                EmojiEntry("🍣", "sushi", "food japanese", EmojiCategory.FOOD),
                EmojiEntry("🍰", "shortcake", "cake dessert birthday sweet", EmojiCategory.FOOD),
                EmojiEntry("🎂", "birthday cake", "party celebrate wish", EmojiCategory.FOOD),
                EmojiEntry("🧁", "cupcake", "sweet dessert gift", EmojiCategory.FOOD),
                EmojiEntry("🍫", "chocolate bar", "sweet gift romantic", EmojiCategory.FOOD),
                EmojiEntry("🍩", "doughnut", "sweet donut dessert", EmojiCategory.FOOD),
                EmojiEntry("🍪", "cookie", "sweet snack", EmojiCategory.FOOD),
                EmojiEntry("🍦", "ice cream", "sweet cold dessert", EmojiCategory.FOOD),
                EmojiEntry("☕", "coffee", "tea morning cafe date", EmojiCategory.FOOD),
                EmojiEntry("🍵", "green tea", "chai warm cozy", EmojiCategory.FOOD),
                EmojiEntry("🧋", "bubble tea", "boba drink", EmojiCategory.FOOD),
                EmojiEntry("🥂", "clinking glasses", "cheers toast celebrate", EmojiCategory.FOOD),
                EmojiEntry("🥤", "cup straw", "juice soda drink", EmojiCategory.FOOD)
            )
        )

        // Activities
        addAll(
            listOf(
                EmojiEntry("⚽", "soccer ball", "football sport goal", EmojiCategory.ACTIVITIES),
                EmojiEntry("🏏", "cricket game", "sport bat ball", EmojiCategory.ACTIVITIES),
                EmojiEntry("🏀", "basketball", "sport game", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎾", "tennis", "sport ball", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎮", "video game", "gaming controller play", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎯", "bullseye", "target goal hit", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎲", "game die", "dice ludo luck", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎸", "guitar", "music song rock", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎧", "headphone", "music listen audio", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎤", "microphone", "sing karaoke song", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎬", "clapper board", "movie film date", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎨", "artist palette", "art paint draw", EmojiCategory.ACTIVITIES),
                EmojiEntry("🏆", "trophy", "win champion award", EmojiCategory.ACTIVITIES),
                EmojiEntry("🥇", "gold medal", "winner first best", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎉", "party popper", "celebrate congrats hooray", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎊", "confetti ball", "party celebrate", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎈", "balloon", "party birthday gift", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎁", "wrapped gift", "present surprise romantic birthday", EmojiCategory.ACTIVITIES),
                EmojiEntry("🎀", "ribbon", "gift bow cute", EmojiCategory.ACTIVITIES),
                EmojiEntry("🧸", "teddy bear", "gift plush cuddle romantic", EmojiCategory.ACTIVITIES)
            )
        )

        // Travel & Places
        addAll(
            listOf(
                EmojiEntry("✈️", "airplane", "flight travel trip", EmojiCategory.TRAVEL),
                EmojiEntry("🚀", "rocket", "launch fast space", EmojiCategory.TRAVEL),
                EmojiEntry("🚗", "car", "drive road trip", EmojiCategory.TRAVEL),
                EmojiEntry("🏍️", "motorcycle", "bike ride", EmojiCategory.TRAVEL),
                EmojiEntry("🚆", "train", "travel rail", EmojiCategory.TRAVEL),
                EmojiEntry("🚢", "ship", "cruise sea", EmojiCategory.TRAVEL),
                EmojiEntry("🏠", "house", "home sweet", EmojiCategory.TRAVEL),
                EmojiEntry("🏡", "garden house", "home cozy", EmojiCategory.TRAVEL),
                EmojiEntry("🏰", "castle", "palace fairytale", EmojiCategory.TRAVEL),
                EmojiEntry("🕌", "mosque", "masjid eid prayer", EmojiCategory.TRAVEL),
                EmojiEntry("🗼", "tower", "paris travel landmark", EmojiCategory.TRAVEL),
                EmojiEntry("🏖️", "beach umbrella", "vacation summer sea", EmojiCategory.TRAVEL),
                EmojiEntry("🏔️", "snow mountain", "nature hike trip", EmojiCategory.TRAVEL),
                EmojiEntry("🌅", "sunrise", "morning view", EmojiCategory.TRAVEL),
                EmojiEntry("🌃", "night city", "evening lights", EmojiCategory.TRAVEL),
                EmojiEntry("🎡", "ferris wheel", "fair date fun", EmojiCategory.TRAVEL),
                EmojiEntry("🗺️", "world map", "travel explore", EmojiCategory.TRAVEL),
                EmojiEntry("🧭", "compass", "direction travel", EmojiCategory.TRAVEL)
            )
        )

        // Objects
        addAll(
            listOf(
                EmojiEntry("💌", "love letter", "envelope heart romantic note", EmojiCategory.OBJECTS),
                EmojiEntry("💍", "ring", "diamond wedding engagement romantic gift", EmojiCategory.OBJECTS),
                EmojiEntry("💎", "gem stone", "diamond luxury gift", EmojiCategory.OBJECTS),
                EmojiEntry("📱", "mobile phone", "call text smartphone", EmojiCategory.OBJECTS),
                EmojiEntry("💻", "laptop", "computer work code", EmojiCategory.OBJECTS),
                EmojiEntry("📷", "camera", "photo picture snap", EmojiCategory.OBJECTS),
                EmojiEntry("💡", "light bulb", "idea bright smart", EmojiCategory.OBJECTS),
                EmojiEntry("🔑", "key", "lock access secret", EmojiCategory.OBJECTS),
                EmojiEntry("🔒", "locked", "secure private e2ee", EmojiCategory.OBJECTS),
                EmojiEntry("📚", "books", "study read learn", EmojiCategory.OBJECTS),
                EmojiEntry("📝", "memo", "note write message", EmojiCategory.OBJECTS),
                EmojiEntry("⏰", "alarm clock", "time morning wake", EmojiCategory.OBJECTS),
                EmojiEntry("📅", "calendar", "date plan schedule", EmojiCategory.OBJECTS),
                EmojiEntry("🛍️", "shopping bags", "gift buy mall", EmojiCategory.OBJECTS),
                EmojiEntry("🕶️", "sunglasses", "cool style", EmojiCategory.OBJECTS),
                EmojiEntry("🕯️", "candle", "romantic dinner light", EmojiCategory.OBJECTS),
                EmojiEntry("💸", "money wings", "cash pay spend", EmojiCategory.OBJECTS),
                EmojiEntry("📦", "package", "gift box delivery", EmojiCategory.OBJECTS)
            )
        )

        // Symbols
        addAll(
            listOf(
                EmojiEntry("❤️", "red heart", "love romantic heart", EmojiCategory.SYMBOLS),
                EmojiEntry("🩷", "pink heart", "cute love heart", EmojiCategory.SYMBOLS),
                EmojiEntry("🧡", "orange heart", "warm love heart", EmojiCategory.SYMBOLS),
                EmojiEntry("💛", "yellow heart", "friendship happy heart", EmojiCategory.SYMBOLS),
                EmojiEntry("💚", "green heart", "pulsechat love heart", EmojiCategory.SYMBOLS),
                EmojiEntry("💙", "blue heart", "trust calm heart", EmojiCategory.SYMBOLS),
                EmojiEntry("💜", "purple heart", "love royal heart", EmojiCategory.SYMBOLS),
                EmojiEntry("🤍", "white heart", "pure love heart", EmojiCategory.SYMBOLS),
                EmojiEntry("🖤", "black heart", "dark love heart", EmojiCategory.SYMBOLS),
                EmojiEntry("💕", "two hearts", "love romantic cute", EmojiCategory.SYMBOLS),
                EmojiEntry("💞", "revolving hearts", "love romance", EmojiCategory.SYMBOLS),
                EmojiEntry("💓", "beating heart", "heartbeat love", EmojiCategory.SYMBOLS),
                EmojiEntry("💗", "growing heart", "love affection", EmojiCategory.SYMBOLS),
                EmojiEntry("💖", "sparkling heart", "love shine romantic", EmojiCategory.SYMBOLS),
                EmojiEntry("💘", "heart arrow", "cupid love crush", EmojiCategory.SYMBOLS),
                EmojiEntry("💝", "heart ribbon", "gift love valentine", EmojiCategory.SYMBOLS),
                EmojiEntry("💔", "broken heart", "sad miss hurt", EmojiCategory.SYMBOLS),
                EmojiEntry("❤️‍🔥", "heart on fire", "passion love romantic", EmojiCategory.SYMBOLS),
                EmojiEntry("💋", "kiss mark", "lips kiss love romantic", EmojiCategory.SYMBOLS),
                EmojiEntry("💯", "hundred points", "perfect agree 100", EmojiCategory.SYMBOLS),
                EmojiEntry("✨", "sparkles", "shine magic pretty", EmojiCategory.SYMBOLS),
                EmojiEntry("⚡", "high voltage", "fast energy", EmojiCategory.SYMBOLS),
                EmojiEntry("✅", "check mark", "done ok yes verified", EmojiCategory.SYMBOLS),
                EmojiEntry("❗", "exclamation", "important alert", EmojiCategory.SYMBOLS),
                EmojiEntry("❓", "question mark", "what ask", EmojiCategory.SYMBOLS),
                EmojiEntry("♾️", "infinity", "forever always love", EmojiCategory.SYMBOLS),
                EmojiEntry("🎵", "musical note", "music song", EmojiCategory.SYMBOLS),
                EmojiEntry("🔔", "bell", "notification alert", EmojiCategory.SYMBOLS)
            )
        )

        // Flags
        addAll(
            listOf(
                EmojiEntry("🇵🇰", "Pakistan flag", "pk pakistan green", EmojiCategory.FLAGS),
                EmojiEntry("🇮🇳", "India flag", "in india", EmojiCategory.FLAGS),
                EmojiEntry("🇸🇦", "Saudi Arabia flag", "sa ksa", EmojiCategory.FLAGS),
                EmojiEntry("🇦🇪", "UAE flag", "ae dubai emirates", EmojiCategory.FLAGS),
                EmojiEntry("🇹🇷", "Turkey flag", "tr turkiye", EmojiCategory.FLAGS),
                EmojiEntry("🇺🇸", "United States flag", "us usa america", EmojiCategory.FLAGS),
                EmojiEntry("🇬🇧", "United Kingdom flag", "uk britain england", EmojiCategory.FLAGS),
                EmojiEntry("🇨🇦", "Canada flag", "ca canada", EmojiCategory.FLAGS),
                EmojiEntry("🇦🇺", "Australia flag", "au australia", EmojiCategory.FLAGS),
                EmojiEntry("🇩🇪", "Germany flag", "de germany", EmojiCategory.FLAGS),
                EmojiEntry("🇫🇷", "France flag", "fr france paris", EmojiCategory.FLAGS),
                EmojiEntry("🇯🇵", "Japan flag", "jp japan", EmojiCategory.FLAGS),
                EmojiEntry("🇰🇷", "South Korea flag", "kr korea", EmojiCategory.FLAGS),
                EmojiEntry("🇨🇳", "China flag", "cn china", EmojiCategory.FLAGS),
                EmojiEntry("🇧🇷", "Brazil flag", "br brazil", EmojiCategory.FLAGS),
                EmojiEntry("🇲🇾", "Malaysia flag", "my malaysia", EmojiCategory.FLAGS),
                EmojiEntry("🇮🇩", "Indonesia flag", "id indonesia", EmojiCategory.FLAGS),
                EmojiEntry("🇪🇬", "Egypt flag", "eg egypt", EmojiCategory.FLAGS),
                EmojiEntry("🇶🇦", "Qatar flag", "qa qatar", EmojiCategory.FLAGS),
                EmojiEntry("🏁", "chequered flag", "finish race done", EmojiCategory.FLAGS)
            )
        )
    }

    val builtInStickerPacks: List<StickerPack> = listOf(
        StickerPack(
            id = "romantic_gifts",
            title = "Romantic & Gifts",
            description = "Kisses, warm hugs, roses, teddy bears, gift boxes & love letters",
            iconEmoji = "💝",
            isBuiltIn = true,
            stickers = listOf(
                StickerItem(
                    id = "romantic_kiss",
                    packId = "romantic_gifts",
                    label = "Sweet Kiss",
                    drawableRes = R.drawable.sticker_romantic_kiss
                ),
                StickerItem(
                    id = "romantic_hug",
                    packId = "romantic_gifts",
                    label = "Romantic Hug",
                    drawableRes = R.drawable.sticker_romantic_hug
                ),
                StickerItem(
                    id = "romantic_gift",
                    packId = "romantic_gifts",
                    label = "Surprise Gift",
                    drawableRes = R.drawable.sticker_romantic_gift
                ),
                StickerItem(
                    id = "romantic_rose",
                    packId = "romantic_gifts",
                    label = "Red Rose",
                    drawableRes = R.drawable.sticker_romantic_rose
                ),
                StickerItem(
                    id = "romantic_teddy",
                    packId = "romantic_gifts",
                    label = "Cute Teddy",
                    drawableRes = R.drawable.sticker_romantic_teddy
                ),
                StickerItem(
                    id = "romantic_letter",
                    packId = "romantic_gifts",
                    label = "Love Letter",
                    drawableRes = R.drawable.sticker_romantic_letter
                ),
                StickerItem(
                    id = "romantic_ring",
                    packId = "romantic_gifts",
                    label = "Forever Ring",
                    badgeEmoji = "💍",
                    badgeSubtext = "ALWAYS",
                    accentStartHex = 0xFFFF7EB3,
                    accentEndHex = 0xFFFF4F81
                ),
                StickerItem(
                    id = "romantic_choco",
                    packId = "romantic_gifts",
                    label = "Sweet Chocolate",
                    badgeEmoji = "🍫",
                    badgeSubtext = "FOR YOU",
                    accentStartHex = 0xFFB56576,
                    accentEndHex = 0xFF6D3B47
                ),
                StickerItem(
                    id = "romantic_couple",
                    packId = "romantic_gifts",
                    label = "Sweet Couple",
                    badgeEmoji = "💑",
                    badgeSubtext = "LOVE YOU",
                    accentStartHex = 0xFFFF8FA3,
                    accentEndHex = 0xFFE5386B
                ),
                StickerItem(
                    id = "romantic_goodnight_kiss",
                    packId = "romantic_gifts",
                    label = "Goodnight Kiss",
                    badgeEmoji = "😘",
                    badgeSubtext = "GN KISS",
                    accentStartHex = 0xFF7B61FF,
                    accentEndHex = 0xFF4A3B8F
                ),
                StickerItem(
                    id = "romantic_heart_ribbon",
                    packId = "romantic_gifts",
                    label = "Gift of Love",
                    badgeEmoji = "💝",
                    badgeSubtext = "MY HEART",
                    accentStartHex = 0xFFFF5E7E,
                    accentEndHex = 0xFFC9184A
                ),
                StickerItem(
                    id = "romantic_promise",
                    packId = "romantic_gifts",
                    label = "Promise Heart",
                    badgeEmoji = "🫶",
                    badgeSubtext = "PROMISE",
                    accentStartHex = 0xFFFF9A8B,
                    accentEndHex = 0xFFFF6A88
                )
            )
        ),
        StickerPack(
            id = "cute_love",
            title = "Love & Cute",
            description = "Playful hearts, hugs, kisses & affectionate notes",
            iconEmoji = "🥰",
            isBuiltIn = true,
            stickers = listOf(
                StickerItem("cute_sending_hugs", "cute_love", "Sending Hugs", badgeEmoji = "🫂", badgeSubtext = "BIG HUG", accentStartHex = 0xFF74C69D, accentEndHex = 0xFF2D6A4F),
                StickerItem("cute_miss_you", "cute_love", "Miss You", badgeEmoji = "🥺", badgeSubtext = "MISS U", accentStartHex = 0xFFFFB5A7, accentEndHex = 0xFFF28482),
                StickerItem("cute_muah", "cute_love", "Muah!", badgeEmoji = "💋", badgeSubtext = "MUAH!", accentStartHex = 0xFFFF4D6D, accentEndHex = 0xFFA4133C),
                StickerItem("cute_forever", "cute_love", "Forever", badgeEmoji = "♾️", badgeSubtext = "FOREVER", accentStartHex = 0xFF48CAE4, accentEndHex = 0xFF0077B6),
                StickerItem("cute_blush", "cute_love", "Blushing", badgeEmoji = "🥰", badgeSubtext = "AWWW", accentStartHex = 0xFFFF8FAB, accentEndHex = 0xFFFB6F92),
                StickerItem("cute_heartbeat", "cute_love", "Heartbeat", badgeEmoji = "💓", badgeSubtext = "MY LOVE", accentStartHex = 0xFFF72585, accentEndHex = 0xFF7209B7),
                StickerItem("cute_butterfly", "cute_love", "Butterfly Kiss", badgeEmoji = "🦋", badgeSubtext = "SWEET", accentStartHex = 0xFF9D4EDD, accentEndHex = 0xFF5A189A),
                StickerItem("cute_bouquet", "cute_love", "Flower Bouquet", badgeEmoji = "💐", badgeSubtext = "FLOWERS", accentStartHex = 0xFF52B788, accentEndHex = 0xFF1B4332)
            )
        ),
        StickerPack(
            id = "reactions",
            title = "Reactions",
            description = "Everyday expressive reactions for fast replies",
            iconEmoji = "😂",
            isBuiltIn = true,
            stickers = listOf(
                StickerItem("react_yes", "reactions", "YES!", badgeEmoji = "👍", badgeSubtext = "YES!", accentStartHex = 0xFF25D366, accentEndHex = 0xFF128C7E),
                StickerItem("react_omg", "reactions", "OMG!", badgeEmoji = "😱", badgeSubtext = "OMG!", accentStartHex = 0xFFFF9F1C, accentEndHex = 0xFFE71D36),
                StickerItem("react_lol", "reactions", "LOL", badgeEmoji = "🤣", badgeSubtext = "HAHA!", accentStartHex = 0xFFFFD166, accentEndHex = 0xFFF77F00),
                StickerItem("react_thanks", "reactions", "Thank You", badgeEmoji = "🙏", badgeSubtext = "THANKS", accentStartHex = 0xFF4CC9F0, accentEndHex = 0xFF4361EE),
                StickerItem("react_congrats", "reactions", "Congrats", badgeEmoji = "🎉", badgeSubtext = "YAY!", accentStartHex = 0xFF9B5DE5, accentEndHex = 0xFFF15BB5),
                StickerItem("react_gm", "reactions", "Good Morning", badgeEmoji = "☀️", badgeSubtext = "MORNING", accentStartHex = 0xFFFFBE0B, accentEndHex = 0xFFFB5607),
                StickerItem("react_gn", "reactions", "Good Night", badgeEmoji = "🌙", badgeSubtext = "GOODNIGHT", accentStartHex = 0xFF3A0CA3, accentEndHex = 0xFF4361EE),
                StickerItem("react_sorry", "reactions", "Sorry", badgeEmoji = "😔", badgeSubtext = "SORRY", accentStartHex = 0xFF6C757D, accentEndHex = 0xFF343A40),
                StickerItem("react_fire", "reactions", "On Fire", badgeEmoji = "🔥", badgeSubtext = "LIT!", accentStartHex = 0xFFFF6D00, accentEndHex = 0xFFD00000),
                StickerItem("react_cheers", "reactions", "Cheers", badgeEmoji = "🥂", badgeSubtext = "CHEERS", accentStartHex = 0xFF00B4D8, accentEndHex = 0xFF03045E)
            )
        ),
        StickerPack(
            id = "wishes_party",
            title = "Wishes & Gifts",
            description = "Birthday wishes, celebrations, dates & sweet surprises",
            iconEmoji = "🎁",
            isBuiltIn = true,
            stickers = listOf(
                StickerItem("wish_bday", "wishes_party", "Happy Birthday", badgeEmoji = "🎂", badgeSubtext = "HBD!", accentStartHex = 0xFFFF70A6, accentEndHex = 0xFFFF9770),
                StickerItem("wish_surprise", "wishes_party", "Surprise!", badgeEmoji = "🎁", badgeSubtext = "SURPRISE", accentStartHex = 0xFF06D6A0, accentEndHex = 0xFF118AB2),
                StickerItem("wish_cake", "wishes_party", "Sweet Treat", badgeEmoji = "🍰", badgeSubtext = "TREAT!", accentStartHex = 0xFFF48C06, accentEndHex = 0xFFDC2F02),
                StickerItem("wish_sparkle", "wishes_party", "You Shine", badgeEmoji = "✨", badgeSubtext = "SHINE!", accentStartHex = 0xFFFFC300, accentEndHex = 0xFFFF8800),
                StickerItem("wish_coffee", "wishes_party", "Coffee Date", badgeEmoji = "☕", badgeSubtext = "COFFEE?", accentStartHex = 0xFF8D5524, accentEndHex = 0xFF4E2A1E),
                StickerItem("wish_movie", "wishes_party", "Movie Night", badgeEmoji = "🎬", badgeSubtext = "MOVIE?", accentStartHex = 0xFF3A86FF, accentEndHex = 0xFF8338EC),
                StickerItem("wish_balloon", "wishes_party", "Party Time", badgeEmoji = "🎈", badgeSubtext = "PARTY!", accentStartHex = 0xFFEF476F, accentEndHex = 0xFFFFD166),
                StickerItem("wish_care", "wishes_party", "Take Care", badgeEmoji = "🍵", badgeSubtext = "CARE!", accentStartHex = 0xFF2EC4B6, accentEndHex = 0xFF011627)
            )
        ),
        StickerPack(
            id = "everyday_greetings",
            title = "Everyday Quick",
            description = "Crisp teal & vibrant quick reply stickers for daily chats",
            iconEmoji = "💬",
            isBuiltIn = true,
            stickers = listOf(
                StickerItem("daily_ok", "everyday_greetings", "OK!", badgeEmoji = "👌", badgeSubtext = "OK!", accentStartHex = 0xFF00A884, accentEndHex = 0xFF006D5B),
                StickerItem("daily_brb", "everyday_greetings", "Be Right Back", badgeEmoji = "⏳", badgeSubtext = "BRB", accentStartHex = 0xFF0096C7, accentEndHex = 0xFF023E8A),
                StickerItem("daily_omw", "everyday_greetings", "On My Way", badgeEmoji = "🚗", badgeSubtext = "OMW!", accentStartHex = 0xFF2A9D8F, accentEndHex = 0xFF264653),
                StickerItem("daily_nice", "everyday_greetings", "Nice!", badgeEmoji = "😎", badgeSubtext = "NICE!", accentStartHex = 0xFF00B4D8, accentEndHex = 0xFF0077B6),
                StickerItem("daily_wait", "everyday_greetings", "Wait a Sec", badgeEmoji = "✋", badgeSubtext = "WAIT", accentStartHex = 0xFFE9C46A, accentEndHex = 0xFFF4A261),
                StickerItem("daily_call", "everyday_greetings", "Call Me", badgeEmoji = "📞", badgeSubtext = "CALL ME", accentStartHex = 0xFF16A34A, accentEndHex = 0xFF14532D),
                StickerItem("daily_done", "everyday_greetings", "Done", badgeEmoji = "✅", badgeSubtext = "DONE!", accentStartHex = 0xFF0D9488, accentEndHex = 0xFF115E59),
                StickerItem("daily_dreams", "everyday_greetings", "Sweet Dreams", badgeEmoji = "💤", badgeSubtext = "SLEEP", accentStartHex = 0xFF4F46E5, accentEndHex = 0xFF312E81)
            )
        )
    )

    private val builtInStickersById: Map<String, StickerItem> =
        builtInStickerPacks.flatMap { it.stickers }.associateBy { it.id }

    val defaultInstalledPackIds: Set<String> =
        builtInStickerPacks.map { it.id }.toSet()

    fun emojisForCategory(category: EmojiCategory): List<EmojiEntry> =
        if (category == EmojiCategory.RECENT) emptyList()
        else allEmojis.filter { it.category == category }

    fun searchEmojis(query: String): List<EmojiEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allEmojis
        return allEmojis.filter {
            it.name.lowercase().contains(q) ||
                it.keywords.lowercase().contains(q) ||
                it.category.label.lowercase().contains(q) ||
                it.emoji.contains(q)
        }
    }

    fun searchStickers(
        query: String,
        stickers: List<StickerItem>,
        packsById: Map<String, StickerPack> = builtInStickerPacks.associateBy { it.id }
    ): List<StickerItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return stickers
        return stickers.filter { sticker ->
            val pack = packsById[sticker.packId]
            sticker.label.lowercase().contains(q) ||
                sticker.badgeSubtext.lowercase().contains(q) ||
                sticker.badgeEmoji.contains(q) ||
                sticker.id.lowercase().contains(q) ||
                pack?.title?.lowercase()?.contains(q) == true ||
                pack?.description?.lowercase()?.contains(q) == true
        }
    }

    /**
     * Filters [allMatching] stickers down to an optional active search scope (pack id, favorites, or recents).
     * When [scopePackId] is null or blank, returns all matching stickers.
     */
    fun applySearchScope(
        allMatching: List<StickerItem>,
        scopePackId: String?,
        favoriteIds: Set<String> = emptySet(),
        recentIds: Set<String> = emptySet()
    ): List<StickerItem> = when {
        scopePackId.isNullOrBlank() -> allMatching
        scopePackId == "__favorites__" -> allMatching.filter { favoriteIds.contains(it.id) }
        scopePackId == "__recent__" -> allMatching.filter { recentIds.contains(it.id) }
        scopePackId == "__all__" -> allMatching
        else -> allMatching.filter { it.packId == scopePackId }
    }

    /** Counts matching stickers per pack id for displaying category highlight badges. */
    fun matchCountsByPack(matchingStickers: List<StickerItem>): Map<String, Int> =
        matchingStickers.groupingBy { it.packId }.eachCount()

    fun findBuiltInStickerByKey(key: String): StickerItem? {
        if (key.isBlank()) return null
        val normalized = key.removePrefix(STICKER_FILE_PREFIX).substringBeforeLast('.')
        return builtInStickersById[normalized]
    }
}

package com.example.domain.engine

import com.example.domain.model.CaseTransform
import com.example.domain.model.CloudStyleTemplate
import com.example.domain.model.CloudTemplateSource
import com.example.domain.model.CompatibilityReport
import com.example.domain.model.DigitStyle
import com.example.domain.model.DividerSymbol
import com.example.domain.model.FrameCategory
import com.example.domain.model.FramePreset
import com.example.domain.model.GameProfile
import com.example.domain.model.GeneratedStyleItem
import com.example.domain.model.InstantFeedResult
import com.example.domain.model.OverlayEffect
import com.example.domain.model.SanitizationResult
import com.example.domain.model.StyleVibeCategory
import com.example.domain.model.UnicodeFontStyle
import java.text.BreakIterator
import kotlin.random.Random

object NicknameStylizerEngine {

    // Free Fire / BGMI invisible space characters
    const val INVISIBLE_FF_SPACE = "\u3164" // Hangul Filler
    const val INVISIBLE_BRAILLE_SPACE = "\u2800" // Braille Blank

    private const val MAX_FEED_CACHE_SIZE = 16

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val CAMEL_SPLIT_REGEX = Regex("(?<=[a-z])(?=[A-Z])")
    private val graphemeIterator = ThreadLocal.withInitial { BreakIterator.getCharacterInstance() }

    private data class FeedCacheKey(
        val input: String,
        val smartSplit: Boolean,
        val seed: Int,
        val game: GameProfile,
        val gameFilterEnabled: Boolean,
        val vibeFilter: StyleVibeCategory,
        val clanTag: String,
        val templatesSignature: Int,
        val includeDynamicCombos: Boolean
    )

    private val feedCache = object : LinkedHashMap<FeedCacheKey, InstantFeedResult>(MAX_FEED_CACHE_SIZE + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FeedCacheKey, InstantFeedResult>?): Boolean {
            return size > MAX_FEED_CACHE_SIZE
        }
    }
    private val fontCompatCache = HashMap<Pair<String, GameProfile>, Boolean>()
    private val frameCompatCache = HashMap<Pair<String, GameProfile>, Boolean>()
    private val dividerCompatCache = HashMap<Pair<String, GameProfile>, Boolean>()

    enum class RandomNamePattern {
        ADJECTIVE_NOUN,
        NOUN_NOUN,
        COLOR_NOUN
    }

    val randomAdjectives = listOf(
        "Silent", "Astral", "Savage", "Rogue", "Mystic", "Fierce", "Frozen", "Solar",
        "Lunar", "Toxic", "Stealth", "Apex", "Cursed", "Sacred", "Swift", "Wicked",
        "Iron", "Hollow", "Blazing", "Deadly", "Cosmic", "Ancient", "Cyber", "Fallen",
        "Vicious", "Glacial", "Atomic", "Radiant", "Wild", "Noble", "Vengeful", "Spectral",
        "Stormy", "Hyper", "Grim", "Lethal", "Royal", "Electric", "Arcane", "Feral",
        "Vivid", "Nimble", "Eternal", "Raging", "Velvet"
    )

    val randomColors = listOf(
        "Crimson", "Obsidian", "Scarlet", "Cobalt", "Emerald", "Amber", "Ivory", "Violet",
        "Silver", "Golden", "Jade", "Azure", "Onyx", "Ruby", "Sapphire", "Neon",
        "Indigo", "Slate", "Pearl", "Copper", "Bronze", "Cyan", "Sable", "Ebony",
        "Platinum", "Ashen", "Coral", "Teal", "Garnet", "Beryl"
    )

    val randomNouns = listOf(
        "Wolf", "Viper", "Reaper", "Knight", "Sniper", "Titan", "Dragon", "Falcon",
        "Ronin", "Samurai", "Ghost", "Raven", "Hunter", "Stalker", "Fox", "Specter",
        "Blade", "Arrow", "Tiger", "Panther", "Hawk", "Cobra", "Monarch", "Wraith",
        "Demon", "Phoenix", "Lynx", "Oracle", "Drifter", "Nomad", "Striker", "Bandit",
        "Shogun", "Serpent", "Tempest", "Eclipse", "Jackal", "Cipher", "Valkyrie", "Corsair",
        "Paladin", "Sentinel", "Gazer", "Maverick", "Shadow", "Storm", "Nova", "Flame",
        "Frost", "Spire", "Ranger", "Kitsune", "Sovereign", "Fang", "Phantom"
    )

    fun generateRandomBaseName(
        pattern: RandomNamePattern? = null,
        random: Random = Random.Default
    ): String {
        val chosenPattern = pattern ?: RandomNamePattern.entries.random(random)
        val second = randomNouns.random(random)
        val first = when (chosenPattern) {
            RandomNamePattern.ADJECTIVE_NOUN ->
                randomAdjectives.filterNot { it.equals(second, ignoreCase = true) }.random(random)
            RandomNamePattern.COLOR_NOUN ->
                randomColors.filterNot { it.equals(second, ignoreCase = true) }.random(random)
            RandomNamePattern.NOUN_NOUN ->
                randomNouns.filterNot { it.equals(second, ignoreCase = true) }.random(random)
        }
        return "$first$second"
    }

    fun generateRandomBaseNames(
        count: Int = 6,
        random: Random = Random.Default
    ): List<String> {
        if (count <= 0) return emptyList()
        val result = linkedSetOf<String>()
        val patterns = RandomNamePattern.entries.shuffled(random)
        var attempts = 0
        while (result.size < count && attempts < count * 8) {
            val pattern = patterns[attempts % patterns.size]
            result.add(generateRandomBaseName(pattern = pattern, random = random))
            attempts++
        }
        return result.toList()
    }

    // Curated gaming & fantasy roots for automatic compound word splitting (e.g. Stargazer -> Star + gazer)
    private val compoundRoots = listOf(
        "shadow", "dragon", "phoenix", "hunter", "sniper", "slayer", "killer", "master",
        "legend", "knight", "wizard", "reaper", "phantom", "specter", "demon", "angel",
        "cyber", "hyper", "ultra", "omega", "alpha", "titan", "viper", "cobra", "storm",
        "flame", "frost", "blaze", "flash", "ghost", "blood", "night", "light", "dark",
        "star", "gazer", "moon", "wolf", "hawk", "lion", "king", "queen", "lord", "boss",
        "blade", "sword", "arrow", "spark", "shock", "venom", "toxic", "chaos", "void",
        "neon", "nova", "zero", "apex", "soul", "spirit", "death", "doom", "rage", "fury",
        "fire", "ice", "iron", "gold", "silver", "royal", "ninja", "ronin", "samurai",
        "gamer", "play", "pro", "god", "boy", "girl", "man", "breaker", "walker",
        "runner", "rider", "maker", "seeker", "keeper", "bringer", "born", "fall", "strike",
        "crimson", "silent", "solar", "lunar"
    ).sortedByDescending { it.length }

    private val smallCapsMap = mapOf(
        'a' to "ᴀ", 'b' to "ʙ", 'c' to "ᴄ", 'd' to "ᴅ", 'e' to "ᴇ", 'f' to "ꜰ",
        'g' to "ɢ", 'h' to "ʜ", 'i' to "ɪ", 'j' to "ᴊ", 'k' to "ᴋ", 'l' to "ʟ",
        'm' to "ᴍ", 'n' to "ɴ", 'o' to "ᴏ", 'p' to "ᴘ", 'q' to "ǫ", 'r' to "ʀ",
        's' to "ꜱ", 't' to "ᴛ", 'u' to "ᴜ", 'v' to "ᴠ", 'w' to "ᴡ", 'x' to "x",
        'y' to "ʏ", 'z' to "ᴢ"
    )

    // Curated, crisp, readable lookalike glyphs (no awkward umbrellas or currency clutter)
    private val proGamerMixMap: Map<Char, List<String>> = mapOf(
        'a' to listOf("ค", "Δ", "ᴀ", "α"),
        'b' to listOf("乃", "ʙ", "β", "ɮ"),
        'c' to listOf("匚", "ᴄ", "¢", "ƈ"),
        'd' to listOf("Đ", "刀", "ᴅ", "∂"),
        'e' to listOf("Ɇ", "乇", "ᴇ", "Σ"),
        'f' to listOf("下", "ꜰ", "ƒ", "Ŧ"),
        'g' to listOf("Ꮆ", "ɢ", "ǥ", "G"),
        'h' to listOf("卄", "ʜ", "н", "ɦ"),
        'i' to listOf("ɪ", "工", "ɨ", "I"),
        'j' to listOf("J", "ﾌ", "ᴊ", "ʝ"),
        'k' to listOf("K", "₭", "ᴋ", "长"),
        'l' to listOf("ㄥ", "ʟ", "ℓ", "Ł"),
        'm' to listOf("ΠΠ", "爪", "ϻ", "м"),
        'n' to listOf("几", "И", "ɴ", "η"),
        'o' to listOf("❂", "⊘", "Ø", "σ"),
        'p' to listOf("尸", "ᴘ", "ρ", "Ƥ"),
        'q' to listOf("Q", "ǫ", "Ɋ", "զ"),
        'r' to listOf("尺", "ʀ", "Я", "я"),
        's' to listOf("Ş", "ꜱ", "乡", "丂"),
        't' to listOf("Ƭ", "ᴛ", "ㄒ", "ｲ"),
        'u' to listOf("ㄩ", "ᴜ", "υ", "Ʉ"),
        'v' to listOf("V", "ᴠ", "ᐯ", "ѵ"),
        'w' to listOf("山", "ᴡ", "ω", "Щ"),
        'x' to listOf("Ӿ", "メ", "×", "乂"),
        'y' to listOf("Y", "ʏ", "ყ", "ㄚ"),
        'z' to listOf("乙", "Ƶ", "ᴢ", "ʑ")
    )

    private val cyberKanjiMap = mapOf(
        'a' to "卂", 'b' to "乃", 'c' to "匚", 'd' to "刀", 'e' to "乇", 'f' to "下",
        'g' to "Ꮆ", 'h' to "卄", 'i' to "工", 'j' to "ﾌ", 'k' to "长", 'l' to "ㄥ",
        'm' to "爪", 'n' to "几", 'o' to "ㄖ", 'p' to "尸", 'q' to "Ɋ", 'r' to "尺",
        's' to "丂", 't' to "ㄒ", 'u' to "ㄩ", 'v' to "ᐯ", 'w' to "山", 'x' to "乂",
        'y' to "ㄚ", 'z' to "乙"
    )

    private val greekMythMap = mapOf(
        'a' to "Λ", 'b' to "ß", 'c' to "Ƈ", 'd' to "Ð", 'e' to "Σ", 'f' to "Ŧ",
        'g' to "₲", 'h' to "Ή", 'i' to "I", 'j' to "J", 'k' to "K", 'l' to "Ł",
        'm' to "M", 'n' to "П", 'o' to "Ө", 'p' to "P", 'q' to "Q", 'r' to "Я",
        's' to "Ƨ", 't' to "Ƭ", 'u' to "Ц", 'v' to "V", 'w' to "Щ", 'x' to "Ж",
        'y' to "Y", 'z' to "Z"
    )

    private val scriptDisplayMap = mapOf(
        'a' to "α", 'b' to "в", 'c' to "¢", 'd' to "∂", 'e' to "є", 'f' to "ƒ",
        'g' to "g", 'h' to "н", 'i' to "ι", 'j' to "נ", 'k' to "к", 'l' to "ℓ",
        'm' to "м", 'n' to "η", 'o' to "σ", 'p' to "ρ", 'q' to "q", 'r' to "я",
        's' to "ѕ", 't' to "т", 'u' to "υ", 'v' to "ν", 'w' to "ω", 'x' to "χ",
        'y' to "у", 'z' to "z"
    )

    private val upsideDownMap = mapOf(
        'a' to "ɐ", 'b' to "q", 'c' to "ɔ", 'd' to "p", 'e' to "ǝ", 'f' to "ɟ",
        'g' to "ƃ", 'h' to "ɥ", 'i' to "ı", 'j' to "ɾ", 'k' to "ʞ", 'l' to "l",
        'm' to "ɯ", 'n' to "u", 'o' to "o", 'p' to "d", 'q' to "b", 'r' to "ɹ",
        's' to "s", 't' to "ʇ", 'u' to "n", 'v' to "ʌ", 'w' to "ʍ", 'x' to "x",
        'y' to "ʎ", 'z' to "z"
    )

    val fontStyles: List<UnicodeFontStyle> = listOf(
        UnicodeFontStyle(
            id = "small_caps",
            name = "Small Caps",
            samplePreview = "ꜱᴛᴀʀɢᴀᴢᴇʀ",
            mapper = { word, _ ->
                buildString {
                    for (ch in word.lowercase()) {
                        append(smallCapsMap[ch] ?: ch)
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "gamer_mix",
            name = "Pro Gamer Mix",
            samplePreview = "Ƭ❂几ΠΠ⊘Y",
            isRandomized = true,
            mapper = { word, seed ->
                val rng = Random(seed + word.hashCode())
                var occurrence = 0
                buildString {
                    for (ch in word) {
                        val lower = ch.lowercaseChar()
                        val options = proGamerMixMap[lower]
                        if (options != null) {
                            val index = (rng.nextInt(options.size) + occurrence) % options.size
                            append(options[index])
                            occurrence++
                        } else {
                            append(ch)
                        }
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "clean_title",
            name = "Clean Original",
            samplePreview = "The King",
            preservesCase = true,
            mapper = { word, _ -> word }
        ),
        UnicodeFontStyle(
            id = "cyber_kanji",
            name = "Cyber Katana",
            samplePreview = "丂ㄒ卂尺",
            mapper = { word, _ ->
                buildString {
                    for (ch in word.lowercase()) {
                        append(cyberKanjiMap[ch] ?: ch)
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "bold_fraktur",
            name = "Royal Gothic",
            samplePreview = "𝔖𝔱𝔞𝔯𝔎𝔦𝔫𝔤",
            usesSupplementaryUnicode = true,
            preservesCase = true,
            mapper = { word, _ -> mapMathRange(word, 0x1D56C, 0x1D586) }
        ),
        UnicodeFontStyle(
            id = "royal_script",
            name = "Royal Script",
            samplePreview = "𝓢𝓽𝓪𝓻𝓚𝓲𝓷𝓰",
            usesSupplementaryUnicode = true,
            preservesCase = true,
            mapper = { word, _ -> mapMathRange(word, 0x1D4D0, 0x1D4EA) }
        ),
        UnicodeFontStyle(
            id = "double_struck",
            name = "Double Struck",
            samplePreview = "𝕊𝕥𝕒𝕣𝕂𝕚𝕟𝕘",
            usesSupplementaryUnicode = true,
            preservesCase = true,
            mapper = { word, _ -> mapDoubleStruck(word) }
        ),
        UnicodeFontStyle(
            id = "bold_sans",
            name = "Bold Sans",
            samplePreview = "𝗦𝘁𝗮𝗿𝗞𝗶𝗻𝗴",
            usesSupplementaryUnicode = true,
            preservesCase = true,
            mapper = { word, _ -> mapMathRange(word, 0x1D5D4, 0x1D5EE) }
        ),
        UnicodeFontStyle(
            id = "bold_serif",
            name = "Bold Serif",
            samplePreview = "𝐒𝐭𝐚𝐫𝐊𝐢𝐧𝐠",
            usesSupplementaryUnicode = true,
            preservesCase = true,
            mapper = { word, _ -> mapMathRange(word, 0x1D400, 0x1D41A) }
        ),
        UnicodeFontStyle(
            id = "monospace",
            name = "Mono Code",
            samplePreview = "𝚂𝚝𝚊𝚛𝙺𝚒𝚗𝚐",
            usesSupplementaryUnicode = true,
            preservesCase = true,
            mapper = { word, _ -> mapMathRange(word, 0x1D670, 0x1D68A) }
        ),
        UnicodeFontStyle(
            id = "greek_myth",
            name = "Mythic Caps",
            samplePreview = "ƧƬΛЯKІП",
            mapper = { word, _ ->
                buildString {
                    for (ch in word.lowercase()) {
                        append(greekMythMap[ch] ?: ch.uppercase())
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "script_bmp",
            name = "Soft Aesthetic",
            samplePreview = "ѕтαяgαzєя",
            mapper = { word, _ ->
                buildString {
                    for (ch in word.lowercase()) {
                        append(scriptDisplayMap[ch] ?: ch)
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "circled",
            name = "Bubble",
            samplePreview = "Ⓢⓣⓐⓡ",
            preservesCase = true,
            mapper = { word, _ ->
                buildString {
                    for (ch in word) {
                        when (ch) {
                            in 'A'..'Z' -> append((0x24B6 + (ch - 'A')).toChar())
                            in 'a'..'z' -> append((0x24D0 + (ch - 'a')).toChar())
                            else -> append(ch)
                        }
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "neg_circled",
            name = "Dark Bubble",
            samplePreview = "🅢🅣🅐🅡",
            usesSupplementaryUnicode = true,
            mapper = { word, _ ->
                buildString {
                    for (ch in word.uppercase()) {
                        if (ch in 'A'..'Z') {
                            append(String(Character.toChars(0x1F150 + (ch - 'A'))))
                        } else {
                            append(ch)
                        }
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "squared",
            name = "Block Tile",
            samplePreview = "🅂🅃🄰🅁",
            usesSupplementaryUnicode = true,
            mapper = { word, _ ->
                buildString {
                    for (ch in word.uppercase()) {
                        if (ch in 'A'..'Z') {
                            append(String(Character.toChars(0x1F130 + (ch - 'A'))))
                        } else {
                            append(ch)
                        }
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "fullwidth",
            name = "Vaporwave",
            samplePreview = "Ｓｔａｒ",
            preservesCase = true,
            mapper = { word, _ ->
                buildString {
                    for (ch in word) {
                        if (ch in '!'..'~') {
                            append((0xFF01 + (ch - '!')).toChar())
                        } else {
                            append(ch)
                        }
                    }
                }
            }
        ),
        UnicodeFontStyle(
            id = "upside_down",
            name = "Flipped",
            samplePreview = "ɹǝzɐƃɹɐʇs",
            mapper = { word, _ ->
                word.lowercase().reversed().map { upsideDownMap[it] ?: it }.joinToString("")
            }
        )
    )

    val framePresets: List<FramePreset> = listOf(
        FramePreset("none", "No Frame", FrameCategory.ALL, "", ""),
        FramePreset("orbit_tail", "Orbit Tail", FrameCategory.CYBER, "\u23AF\u20DD", "࿐"),
        FramePreset("kaomoji_x", "Shadow Mask", FrameCategory.KAOMOJI, "", "[×͜×]"),
        FramePreset("royal_orbit", "Royal Orbit", FrameCategory.ROYAL, "\u23AF\u20DD么", "♛༻"),
        FramePreset("legend_wings", "Legend Wings", FrameCategory.ROYAL, "꧁༺", "༻꧂"),
        FramePreset("star_shuriken", "Star Shuriken", FrameCategory.CLAN, "★彡", "彡★"),
        FramePreset("katana_brackets", "Katana Box", FrameCategory.CYBER, "『", "』"),
        FramePreset("heavy_brackets", "Heavy Bracket", FrameCategory.CYBER, "【", "】"),
        FramePreset("clan_me", "Clan Me", FrameCategory.CLAN, "么", "么"),
        FramePreset("su_emblem", "Pro Crown", FrameCategory.CLAN, "亗", "亗"),
        FramePreset("blade_wings", "Blade Edge", FrameCategory.CYBER, "◥", "◤"),
        FramePreset("diamond_crest", "Diamond Crest", FrameCategory.ROYAL, "❖", "❖"),
        FramePreset("smile_op", "Smiley OP", FrameCategory.KAOMOJI, "", "ツ"),
        FramePreset("face_uwu", "Viper Face", FrameCategory.KAOMOJI, "乡", "×͜×"),
        FramePreset("crown_wings", "Monarch", FrameCategory.ROYAL, "♛", "♛"),
        FramePreset("lightning", "Volt Surge", FrameCategory.CYBER, "⚡", "⚡"),
        FramePreset("sword_duel", "Duelist", FrameCategory.CLAN, "⚔", "⚔"),
        FramePreset("mystic_seal", "Mystic Seal", FrameCategory.ROYAL, "۝", "۝"),
        FramePreset("angel_feather", "Feather", FrameCategory.ROYAL, "༺", "༻"),
        FramePreset("minimal_dot", "Nano Dot", FrameCategory.CYBER, "·", "·"),
        FramePreset("toxic_skull", "Phantom", FrameCategory.CLAN, "☠", "☠"),
        FramePreset("cyber_slash", "Slash", FrameCategory.CYBER, "〆", "〆"),
        FramePreset("bracket_dot", "Bracket Dot", FrameCategory.CYBER, "「", "」"),
        FramePreset("double_arrow", "Apex Wing", FrameCategory.CLAN, "«", "»"),
        FramePreset("balinese_tail", "Balinese Tail", FrameCategory.ROYAL, "", "᭄"),
        FramePreset("orbit_bali", "Orbit Swirl", FrameCategory.CYBER, "\u23AF\u20DD", "᭄"),
        FramePreset("tibetan_wing", "Tibetan Swirl", FrameCategory.ROYAL, "༄", "᭄"),
        FramePreset("royal_bali_wings", "Royal Swirl", FrameCategory.ROYAL, "꧁", "᭄꧂"),
        FramePreset("feather_swirl", "Feather Swirl", FrameCategory.ROYAL, "༺", "᭄༻"),
        FramePreset("javanese_crest", "Sovereign Seal", FrameCategory.ROYAL, "꧅", "꧅"),
        FramePreset("sinhala_loop", "Infinity Loop", FrameCategory.CYBER, "෴", "෴"),
        FramePreset("tibetan_scroll", "Sacred Scroll", FrameCategory.ROYAL, "༒", "༒"),
        FramePreset("clan_noma", "Shadow Noma", FrameCategory.CLAN, "々", "々"),
        FramePreset("cosmic_flare", "Cosmic Flare", FrameCategory.CYBER, "✦", "✦"),
        FramePreset("frost_crest", "Frost Crest", FrameCategory.ROYAL, "❄", "❄"),
        FramePreset("curved_edge", "Curved Edge", FrameCategory.CYBER, "╰", "╯"),
        FramePreset("crest_brackets", "Crest Box", FrameCategory.CLAN, "〔", "〕"),
        FramePreset("bali_crown", "Swirl Crown", FrameCategory.CLAN, "亗", "᭄"),
        FramePreset("kaomoji_wing", "Winged Mask", FrameCategory.KAOMOJI, "༄", "[×͜×]᭄"),
        FramePreset("oni_fang", "Oni Slash", FrameCategory.KAOMOJI, "〆", "ツ᭄")
    )

    val dividerSymbols: List<DividerSymbol> = listOf(
        DividerSymbol("star_strike", "✰\u0336", "Crossed Star"),
        DividerSymbol("flower", "✿", "Sakura"),
        DividerSymbol("atom", "⚛", "Atom"),
        DividerSymbol("cross", "×", "Cross"),
        DividerSymbol("katana", "メ", "Katana"),
        DividerSymbol("star", "★", "Star"),
        DividerSymbol("volt", "⚡", "Volt"),
        DividerSymbol("bullet", "•", "Dot"),
        DividerSymbol("diamond", "❖", "Diamond"),
        DividerSymbol("crown", "♛", "Crown"),
        DividerSymbol("clan_me", "么", "Clan"),
        DividerSymbol("tail", "࿐", "Swoosh"),
        DividerSymbol("balinese_swirl", "᭄", "Bali Swirl"),
        DividerSymbol("tibetan_crest", "༄", "Crest"),
        DividerSymbol("noma_clan", "々", "Noma"),
        DividerSymbol("sparkle", "✦", "Sparkle"),
        DividerSymbol("prism", "◈", "Prism"),
        DividerSymbol("infinity_swirl", "෴", "Loop"),
        DividerSymbol("scroll", "༒", "Scroll"),
        DividerSymbol("crossed_swords", "⚔", "Swords"),
        DividerSymbol("slash", "〆", "Seal"),
        DividerSymbol("ff_invisible", INVISIBLE_FF_SPACE, "FF Blank"),
        DividerSymbol("underscore", "_", "Underscore"),
        DividerSymbol("pipe", "|", "Pipe"),
        DividerSymbol("space", " ", "Space")
    )

    val quickSymbols: List<String> = listOf(
        "᭄", "࿐", "༄", "༆", "࿇", "༒", "꧅", "꧄", "෴", "᭟", "᭚",
        "么", "ツ", "♛", "༻", "꧁", "꧂", "×͜×", "✿", "⚛", "✰\u0336",
        "亗", "乡", "々", "\u23AF\u20DD", "メ", "⚡", "★", "✦", "✧", "◈",
        "❖", "✺", "❄", "⚔", "〆", "☠", "⁴⁴⁴", "⁷⁷⁷", "ᴼᴾ", "ʸᵀ", "ᵀᴹ",
        "『", "』", "〔", "〕", "╰", "╯", "◥", "◤"
    )

    val quickClanPresets: List<String> = listOf(
        "", "『TG』", "么", "亗", "༄", "᭄", "々", "[OP]", "乡", "「Pro」", "꧁SG꧂", "〔VIP〕"
    )

    fun getVariantsForChar(ch: Char): List<String> {
        val lower = ch.lowercaseChar()
        if (ch == ' ') return listOf(" ", INVISIBLE_FF_SPACE, "·", "✿", "⚛", "✰\u0336", "᭄", "༄", "々", "✦", "◈", "෴", "×", "メ", "_")
        if (ch in '0'..'9') {
            return DigitStyle.entries.map { styleDigits(ch.toString(), it) }.distinct()
        }
        val list = mutableListOf(ch.toString())
        if (ch.uppercaseChar() != ch) list.add(ch.uppercaseChar().toString())
        if (ch.lowercaseChar() != ch) list.add(ch.lowercaseChar().toString())
        smallCapsMap[lower]?.let { list.add(it) }
        proGamerMixMap[lower]?.let { list.addAll(it) }
        cyberKanjiMap[lower]?.let { list.add(it) }
        greekMythMap[lower]?.let { list.add(it) }
        scriptDisplayMap[lower]?.let { list.add(it) }
        if (lower in 'a'..'z') {
            list.add((0x24D0 + (lower - 'a')).toChar().toString())
            list.add(String(Character.toChars(0x1D56C + (lower - 'a'))))
            list.add(String(Character.toChars(0x1D4D0 + (lower - 'a'))))
            list.add(String(Character.toChars(0x1D5D4 + (lower - 'a'))))
        }
        return list.distinct()
    }

    fun applyCaseTransform(word: String, transform: CaseTransform): String {
        return when (transform) {
            CaseTransform.AUTO -> word
            CaseTransform.UPPER -> word.uppercase()
            CaseTransform.LOWER -> word.lowercase()
            CaseTransform.TITLE -> word.lowercase().replaceFirstChar { it.uppercase() }
            CaseTransform.ALTERNATING -> word.mapIndexed { idx, c ->
                if (idx % 2 == 0) c.lowercaseChar() else c.uppercaseChar()
            }.joinToString("")
        }
    }

    fun styleDigits(text: String, digitStyle: DigitStyle): String {
        if (digitStyle == DigitStyle.NORMAL) return text
        val superscripts = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        val subscripts = "₀₁₂₃₄₅₆₇₈₉"
        val circled = "⓪①②③④⑤⑥⑦⑧⑨"
        return buildString {
            for (ch in text) {
                if (ch in '0'..'9') {
                    val d = ch - '0'
                    when (digitStyle) {
                        DigitStyle.NORMAL -> append(ch)
                        DigitStyle.SUPERSCRIPT -> append(superscripts[d])
                        DigitStyle.SUBSCRIPT -> append(subscripts[d])
                        DigitStyle.CIRCLED -> append(circled[d])
                        DigitStyle.BOLD_SANS -> append(String(Character.toChars(0x1D7EC + d)))
                        DigitStyle.DOUBLE_STRUCK -> append(String(Character.toChars(0x1D7D8 + d)))
                    }
                } else {
                    append(ch)
                }
            }
        }
    }

    private fun mapMathRange(word: String, upperStart: Int, lowerStart: Int): String {
        return buildString {
            for (ch in word) {
                when (ch) {
                    in 'A'..'Z' -> append(String(Character.toChars(upperStart + (ch - 'A'))))
                    in 'a'..'z' -> append(String(Character.toChars(lowerStart + (ch - 'a'))))
                    else -> append(ch)
                }
            }
        }
    }

    private fun mapDoubleStruck(word: String): String {
        val exceptions = mapOf(
            'C' to "ℂ", 'H' to "ℍ", 'N' to "ℕ", 'P' to "ℙ",
            'Q' to "ℚ", 'R' to "ℝ", 'Z' to "ℤ"
        )
        return buildString {
            for (ch in word) {
                val special = exceptions[ch]
                when {
                    special != null -> append(special)
                    ch in 'A'..'Z' -> append(String(Character.toChars(0x1D538 + (ch - 'A'))))
                    ch in 'a'..'z' -> append(String(Character.toChars(0x1D552 + (ch - 'a'))))
                    else -> append(ch)
                }
            }
        }
    }

    fun smartSplitWords(input: String, enabled: Boolean): List<String> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return emptyList()

        val spaceTokens = trimmed.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (!enabled) return spaceTokens

        val result = mutableListOf<String>()
        for (token in spaceTokens) {
            val camelTokens = token.split(CAMEL_SPLIT_REGEX).filter { it.isNotEmpty() }
            for (camel in camelTokens) {
                if (camel.length >= 6 && camelTokens.size == 1 && spaceTokens.size == 1) {
                    result.addAll(trySplitCompoundWord(camel))
                } else {
                    result.add(camel)
                }
            }
        }
        return result
    }

    private fun trySplitCompoundWord(word: String): List<String> {
        val lower = word.lowercase()
        for (root in compoundRoots) {
            if (lower.startsWith(root) && lower.length - root.length >= 3) {
                val tail = word.substring(root.length)
                if (tail.any { it.isLetter() }) {
                    return listOf(word.substring(0, root.length), tail)
                }
            }
            if (lower.endsWith(root) && lower.length - root.length >= 3) {
                val splitIdx = word.length - root.length
                val head = word.substring(0, splitIdx)
                if (head.any { it.isLetter() }) {
                    return listOf(head, word.substring(splitIdx))
                }
            }
        }
        return listOf(word)
    }

    fun applyOverlay(text: String, overlay: OverlayEffect): String {
        if (overlay == OverlayEffect.NONE || text.isEmpty()) return text
        val combining = overlay.combiningChar
        val result = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val segment = text.substring(i, i + charCount)
            result.append(segment)
            if (!Character.isWhitespace(cp) &&
                Character.getType(cp) != Character.NON_SPACING_MARK.toInt() &&
                Character.getType(cp) != Character.ENCLOSING_MARK.toInt()
            ) {
                result.append(combining)
            }
            i += charCount
        }
        return result.toString()
    }

    fun stylize(
        input: String,
        font: UnicodeFontStyle,
        leftFrame: String,
        rightFrame: String,
        divider: String,
        overlay: OverlayEffect = OverlayEffect.NONE,
        smartSplit: Boolean = true,
        seed: Int = 0,
        clanTag: String = "",
        digitStyle: DigitStyle = DigitStyle.NORMAL,
        caseTransform: CaseTransform = CaseTransform.AUTO,
        letterOverrides: Map<Int, String> = emptyMap()
    ): String {
        val words = smartSplitWords(input, smartSplit)
        if (words.isEmpty()) return ""

        val styledBody = if (letterOverrides.isNotEmpty()) {
            // Apply per-character overrides onto the raw input directly before framing
            val rawChars = input.trim()
            val mapped = buildString {
                rawChars.forEachIndexed { idx, c ->
                    val override = letterOverrides[idx]
                    if (override != null) {
                        append(override)
                    } else if (c == ' ') {
                        append(divider)
                    } else {
                        val transformed = applyCaseTransform(c.toString(), caseTransform)
                        val fontChar = font.mapper(transformed, seed + idx * 13)
                        append(styleDigits(fontChar, digitStyle))
                    }
                }
            }
            applyOverlay(mapped, overlay)
        } else {
            val styledWords = words.mapIndexed { idx, w ->
                val cased = applyCaseTransform(w, caseTransform)
                val mapped = font.mapper(cased, seed + idx * 31)
                val withDigits = styleDigits(mapped, digitStyle)
                applyOverlay(withDigits, overlay)
            }
            styledWords.joinToString(divider)
        }

        val prefixTag = if (clanTag.isNotBlank()) "$clanTag " else ""
        return "$prefixTag$leftFrame$styledBody$rightFrame"
    }

    fun measureGraphemes(text: String): Int {
        if (text.isEmpty()) return 0
        var isSimpleAscii = true
        for (i in text.indices) {
            if (text[i].code >= 0x0300) {
                isSimpleAscii = false
                break
            }
        }
        if (isSimpleAscii) return text.length

        val iterator = graphemeIterator.get() ?: BreakIterator.getCharacterInstance()
        iterator.setText(text)
        var count = 0
        while (iterator.next() != BreakIterator.DONE) {
            count++
        }
        return count
    }

    fun isCodePointSupported(cp: Int, game: GameProfile): Boolean {
        val rule = game.rule
        if (cp == ' '.code && !rule.allowsAsciiSpace) return false
        if (!rule.allowsSupplementaryBlocks && cp > 0xFFFF) return false

        val type = Character.getType(cp)
        if (!rule.allowsCombiningMarks &&
            (type == Character.NON_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt())
        ) {
            return false
        }

        if (!rule.allowsEmojis && (cp >= 0x1F300 || cp == 0x26A1 || cp == 0x2694 || cp == 0x2620)) {
            return false
        }

        for (blocked in rule.blockedRanges) {
            if (cp in blocked.startCodePoint..blocked.endCodePoint) {
                return false
            }
        }
        return true
    }

    fun checkCompatibility(
        text: String,
        game: GameProfile,
        isFilterActive: Boolean = true
    ): CompatibilityReport {
        val utf16 = text.length
        val graphemes = measureGraphemes(text)
        val withinLength = utf16 <= game.maxUtf16Length

        val reasons = linkedSetOf<String>()
        if (isFilterActive) {
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                if (!isCodePointSupported(cp, game)) {
                    val rule = game.rule
                    when {
                        cp == ' '.code && !rule.allowsAsciiSpace ->
                            reasons.add("Spaces disallowed (use ${rule.spaceReplacement})")
                        !rule.allowsSupplementaryBlocks && cp > 0xFFFF ->
                            reasons.add("Supplementary 3D/Math/Emoji blocks show □")
                        !rule.allowsCombiningMarks &&
                            (Character.getType(cp) == Character.NON_SPACING_MARK.toInt() ||
                                Character.getType(cp) == Character.ENCLOSING_MARK.toInt()) ->
                            reasons.add("Combining marks unsupported in ${game.shortName}")
                        else -> {
                            val matchingRange = rule.blockedRanges.firstOrNull {
                                cp in it.startCodePoint..it.endCodePoint
                            }
                            reasons.add(matchingRange?.reason ?: "Unsupported Unicode symbol")
                        }
                    }
                }
                i += Character.charCount(cp)
            }
        }

        val hasUnsupported = reasons.isNotEmpty()
        val status = when {
            !isFilterActive -> "$utf16 chars • $graphemes glyphs"
            !withinLength && hasUnsupported -> "$utf16/${game.maxUtf16Length} over • Unsafe glyphs"
            !withinLength -> "$utf16/${game.maxUtf16Length} over ${game.shortName} limit"
            hasUnsupported -> "Unsafe for ${game.shortName}"
            else -> "$utf16/${game.maxUtf16Length} • ${game.shortName} Safe"
        }

        return CompatibilityReport(
            isFilterActive = isFilterActive,
            utf16Length = utf16,
            graphemeLength = graphemes,
            maxAllowed = game.maxUtf16Length,
            isWithinLength = withinLength,
            hasUnsupportedGlyphs = hasUnsupported,
            unsupportedReasons = reasons.toList(),
            statusText = status
        )
    }

    fun sanitizeForGame(text: String, game: GameProfile): SanitizationResult {
        val rule = game.rule
        val builder = StringBuilder()
        var removedCount = 0
        var replacedSpaces = false

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (cp == ' '.code && !rule.allowsAsciiSpace) {
                builder.append(rule.spaceReplacement)
                replacedSpaces = true
            } else if (isCodePointSupported(cp, game)) {
                builder.append(text, i, i + charCount)
            } else {
                removedCount++
            }
            i += charCount
        }

        return SanitizationResult(
            sanitizedText = builder.toString(),
            removedCount = removedCount,
            replacedSpaces = replacedSpaces
        )
    }

    fun isFontCompatible(font: UnicodeFontStyle, game: GameProfile): Boolean {
        val key = font.id to game
        synchronized(fontCompatCache) {
            fontCompatCache[key]?.let { return it }
        }
        val compatible = if (!game.allowsSupplementaryBlocks && font.usesSupplementaryUnicode) {
            false
        } else {
            val sample = font.mapper("Stargazer", 42)
            checkCompatibility(sample, game, isFilterActive = true).hasUnsupportedGlyphs.not()
        }
        synchronized(fontCompatCache) {
            fontCompatCache[key] = compatible
        }
        return compatible
    }

    fun isFrameCompatible(frame: FramePreset, game: GameProfile): Boolean {
        val key = frame.id to game
        synchronized(frameCompatCache) {
            frameCompatCache[key]?.let { return it }
        }
        val combined = frame.left + frame.right
        val compatible = checkCompatibility(combined, game, isFilterActive = true).hasUnsupportedGlyphs.not()
        synchronized(frameCompatCache) {
            frameCompatCache[key] = compatible
        }
        return compatible
    }

    fun isDividerCompatible(divider: DividerSymbol, game: GameProfile): Boolean {
        val key = divider.id to game
        synchronized(dividerCompatCache) {
            dividerCompatCache[key]?.let { return it }
        }
        val compatible = checkCompatibility(divider.symbol, game, isFilterActive = true).hasUnsupportedGlyphs.not()
        synchronized(dividerCompatCache) {
            dividerCompatCache[key] = compatible
        }
        return compatible
    }

    fun isOverlayCompatible(overlay: OverlayEffect, game: GameProfile): Boolean {
        if (overlay == OverlayEffect.NONE) return true
        return game.allowsCombiningMarks
    }

    private data class CuratedRecipe(
        val id: String? = null,
        val title: String,
        val fontId: String,
        val left: String,
        val right: String,
        val divider: String,
        val category: StyleVibeCategory,
        val overlay: OverlayEffect = OverlayEffect.NONE,
        val digitStyle: DigitStyle = DigitStyle.SUPERSCRIPT,
        val isSignature: Boolean = false,
        val source: CloudTemplateSource = CloudTemplateSource.CURATED,
        val description: String = ""
    )

    private val fontsById: Map<String, UnicodeFontStyle> by lazy { fontStyles.associateBy { it.id } }

    private val baseCuratedRecipes = listOf(
        CuratedRecipe(title = "Starlight Orbit", fontId = "small_caps", left = "\u23AF\u20DD", right = "࿐", divider = "✰\u0336", category = StyleVibeCategory.SIGNATURE, isSignature = true),
        CuratedRecipe(title = "Royal Orbit Crown", fontId = "clean_title", left = "\u23AF\u20DD么", right = "♛༻", divider = "⚛", category = StyleVibeCategory.SIGNATURE, isSignature = true),
        CuratedRecipe(title = "Legend Wings", fontId = "small_caps", left = "꧁༺", right = "༻꧂", divider = "★", category = StyleVibeCategory.ROYAL, isSignature = true),
        CuratedRecipe(title = "Shadow Mask Pro", fontId = "small_caps", left = "", right = "[×͜×]", divider = "✿", category = StyleVibeCategory.KAOMOJI, isSignature = true),
        CuratedRecipe(title = "Apex Mix Mask", fontId = "gamer_mix", left = "", right = "[×͜×]", divider = "✿", category = StyleVibeCategory.PRO_SWEAT, isSignature = true),
        CuratedRecipe(title = "Compact Pro", fontId = "small_caps", left = "亗", right = "亗", divider = "•", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Compact Clean", fontId = "small_caps", left = "", right = "", divider = "×", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Compact Mythic", fontId = "greek_myth", left = "", right = "", divider = "_", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Shuriken Clan", fontId = "small_caps", left = "★彡", right = "彡★", divider = "メ", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Katana Strike", fontId = "cyber_kanji", left = "『", right = "』", divider = "×", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Viper Kaomoji", fontId = "greek_myth", left = "乡", right = "×͜×", divider = "✿", category = StyleVibeCategory.KAOMOJI),
        CuratedRecipe(title = "Royal Gothic", fontId = "bold_fraktur", left = "꧁", right = "꧂", divider = "♛", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Monarch Script", fontId = "royal_script", left = "♛", right = "♛", divider = "❖", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Volt Surge", fontId = "bold_sans", left = "⚡", right = "⚡", divider = "×", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Phantom Crossed", fontId = "small_caps", left = "〆", right = "〆", divider = "✰\u0336", category = StyleVibeCategory.PRO_SWEAT, overlay = OverlayEffect.STRIKETHROUGH),
        CuratedRecipe(title = "Smiley Duelist", fontId = "small_caps", left = "", right = "ツ", divider = "⚛", category = StyleVibeCategory.KAOMOJI),
        CuratedRecipe(title = "Apex Blade", fontId = "greek_myth", left = "◥", right = "◤", divider = "メ", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Double Struck Pro", fontId = "double_struck", left = "【", right = "】", divider = "•", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Dark Bubble", fontId = "neg_circled", left = "❖", right = "❖", divider = " ", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Block Squad", fontId = "squared", left = "「", right = "」", divider = " ", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Vaporwave Dream", fontId = "fullwidth", left = "『", right = "』", divider = "✿", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Soft Aesthetic", fontId = "script_bmp", left = "༺", right = "༻", divider = "✿", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Nano Minimal", fontId = "small_caps", left = "·", right = "·", divider = INVISIBLE_FF_SPACE, category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Mystic Seal", fontId = "gamer_mix", left = "۝", right = "۝", divider = "⚛", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Mono Terminal", fontId = "monospace", left = "「", right = "」", divider = "|", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Bubble Pop", fontId = "circled", left = "★", right = "★", divider = " ", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Bold Emperor", fontId = "bold_serif", left = "么", right = "♛", divider = "❖", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Swirl Orbit", fontId = "small_caps", left = "\u23AF\u20DD", right = "᭄", divider = "✰\u0336", category = StyleVibeCategory.SIGNATURE, isSignature = true),
        CuratedRecipe(title = "Tibetan Bali Wing", fontId = "small_caps", left = "༄", right = "᭄", divider = "✿", category = StyleVibeCategory.ROYAL, isSignature = true),
        CuratedRecipe(title = "Royal Bali Crest", fontId = "clean_title", left = "꧁", right = "᭄꧂", divider = "✦", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Feather Swirl", fontId = "small_caps", left = "༺", right = "᭄༻", divider = "々", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Sovereign Javanese", fontId = "greek_myth", left = "꧅", right = "꧅", divider = "◈", category = StyleVibeCategory.ROYAL),
        CuratedRecipe(title = "Infinity Sinhala", fontId = "small_caps", left = "෴", right = "෴", divider = "✦", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Shadow Noma Clan", fontId = "gamer_mix", left = "々", right = "᭄", divider = "メ", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Oni Mask Swirl", fontId = "small_caps", left = "〆", right = "ツ᭄", divider = "★", category = StyleVibeCategory.KAOMOJI),
        CuratedRecipe(title = "Sacred Scroll", fontId = "script_bmp", left = "༒", right = "༒", divider = "✿", category = StyleVibeCategory.AESTHETIC),
        CuratedRecipe(title = "Curved Cyber Edge", fontId = "cyber_kanji", left = "╰", right = "╯", divider = "◈", category = StyleVibeCategory.PRO_SWEAT),
        CuratedRecipe(title = "Swirl Crown Pro", fontId = "small_caps", left = "亗", right = "᭄", divider = "•", category = StyleVibeCategory.PRO_SWEAT)
    )

    val starterTemplateSeeds: List<CloudStyleTemplate> by lazy {
        baseCuratedRecipes.mapIndexed { idx, r ->
            val slug = r.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            CloudStyleTemplate(
                id = "seed_${idx.toString().padStart(2, '0')}_$slug",
                title = r.title,
                fontId = r.fontId,
                leftFrame = r.left,
                rightFrame = r.right,
                divider = r.divider,
                overlayId = r.overlay.id,
                digitStyleId = r.digitStyle.id,
                categoryId = r.category.id,
                source = CloudTemplateSource.CURATED.id,
                description = "",
                featuredSignature = r.isSignature,
                sortOrder = 100 + idx
            )
        }
    }

    fun warmLightweightCache(
        defaultInput: String = "Stargazer",
        gameFilter: GameProfile = GameProfile.FREE_FIRE,
        gameFilterEnabled: Boolean = false,
        cloudTemplates: List<CloudStyleTemplate> = starterTemplateSeeds
    ) {
        generateInstantFeed(
            input = defaultInput,
            smartSplit = true,
            seed = 42,
            gameFilter = gameFilter,
            gameFilterEnabled = gameFilterEnabled,
            vibeFilter = StyleVibeCategory.ALL,
            cloudTemplates = cloudTemplates
        )
    }

    fun clearCache() {
        synchronized(feedCache) { feedCache.clear() }
        synchronized(fontCompatCache) { fontCompatCache.clear() }
        synchronized(frameCompatCache) { frameCompatCache.clear() }
        synchronized(dividerCompatCache) { dividerCompatCache.clear() }
    }

    fun feedCacheSize(): Int = synchronized(feedCache) { feedCache.size }

    fun generateInstantFeed(
        input: String,
        smartSplit: Boolean,
        seed: Int,
        gameFilter: GameProfile,
        gameFilterEnabled: Boolean = false,
        vibeFilter: StyleVibeCategory = StyleVibeCategory.ALL,
        clanTag: String = "",
        cloudTemplates: List<CloudStyleTemplate> = starterTemplateSeeds,
        includeDynamicCombos: Boolean = true
    ): InstantFeedResult {
        val safeInput = input.ifBlank { "Stargazer" }
        val templatesSig = cloudTemplates.fold(17) { acc, t ->
            31 * acc + t.id.hashCode() + t.title.hashCode() + t.leftFrame.hashCode() + t.rightFrame.hashCode() + t.divider.hashCode()
        }
        val cacheKey = FeedCacheKey(
            input = safeInput,
            smartSplit = smartSplit,
            seed = seed,
            game = gameFilter,
            gameFilterEnabled = gameFilterEnabled,
            vibeFilter = vibeFilter,
            clanTag = clanTag,
            templatesSignature = templatesSig,
            includeDynamicCombos = includeDynamicCombos
        )
        synchronized(feedCache) {
            feedCache[cacheKey]?.let { return it }
        }

        val orderedCloud = cloudTemplates.sortedWith(
            compareBy<CloudStyleTemplate>(
                {
                    when (it.templateSource) {
                        CloudTemplateSource.MUSE -> 0
                        CloudTemplateSource.STUDIO -> 1
                        CloudTemplateSource.CURATED -> 2
                    }
                },
                { it.sortOrder },
                { it.title }
            )
        )

        val curatedRecipes = ArrayList<CuratedRecipe>(orderedCloud.size + 36).apply {
            orderedCloud.forEach { tpl ->
                add(
                    CuratedRecipe(
                        id = tpl.id,
                        title = tpl.title,
                        fontId = tpl.fontId,
                        left = tpl.leftFrame,
                        right = tpl.rightFrame,
                        divider = tpl.divider,
                        category = tpl.vibeCategory,
                        overlay = tpl.overlayEffect,
                        digitStyle = tpl.digitStyle,
                        isSignature = tpl.featuredSignature,
                        source = tpl.templateSource,
                        description = tpl.description
                    )
                )
            }
        }

        if (includeDynamicCombos && orderedCloud.isNotEmpty()) {
            val extraFrames = framePresets.filter { it.id != "none" }
            val extraDividers = dividerSymbols
            val comboRng = Random(seed + 997)
            for (i in 0 until 24) {
                val font = fontStyles[(i + seed) % fontStyles.size]
                val frame = extraFrames[(i * 3 + comboRng.nextInt(extraFrames.size)) % extraFrames.size]
                val div = extraDividers[(i * 5 + comboRng.nextInt(extraDividers.size)) % extraDividers.size]
                val overlay = if (i % 9 == 4) OverlayEffect.SLASH else OverlayEffect.NONE
                val category = when (frame.category) {
                    FrameCategory.ROYAL -> StyleVibeCategory.ROYAL
                    FrameCategory.KAOMOJI -> StyleVibeCategory.KAOMOJI
                    FrameCategory.CLAN -> StyleVibeCategory.PRO_SWEAT
                    else -> StyleVibeCategory.AESTHETIC
                }
                curatedRecipes.add(
                    CuratedRecipe(
                        title = "${font.name} × ${frame.name}",
                        fontId = font.id,
                        left = frame.left,
                        right = frame.right,
                        divider = div.symbol,
                        category = category,
                        overlay = overlay
                    )
                )
            }
        }

        val items = curatedRecipes.mapIndexed { index, recipe ->
            val font = fontsById[recipe.fontId] ?: fontStyles.first()
            val effectiveDivider = if (gameFilterEnabled && recipe.divider == " " && !gameFilter.rule.allowsAsciiSpace) {
                gameFilter.rule.spaceReplacement
            } else {
                recipe.divider
            }
            val effectiveClanTag = if (gameFilterEnabled && !gameFilter.rule.allowsAsciiSpace) {
                clanTag.replace(" ", gameFilter.rule.spaceReplacement)
            } else {
                clanTag
            }

            var styled = stylize(
                input = safeInput,
                font = font,
                leftFrame = recipe.left,
                rightFrame = recipe.right,
                divider = effectiveDivider,
                overlay = recipe.overlay,
                smartSplit = smartSplit,
                seed = seed + index * 17,
                clanTag = effectiveClanTag,
                digitStyle = recipe.digitStyle
            )
            if (gameFilterEnabled && !gameFilter.rule.allowsAsciiSpace && styled.contains(' ')) {
                styled = styled.replace(" ", gameFilter.rule.spaceReplacement)
            }

            val compat = checkCompatibility(styled, gameFilter, isFilterActive = gameFilterEnabled)
            GeneratedStyleItem(
                id = recipe.id?.let { "tpl_$it" } ?: "preset_${index}_${recipe.fontId}",
                presetTitle = recipe.title,
                styledText = styled,
                fontStyleId = font.id,
                leftFrame = recipe.left,
                rightFrame = recipe.right,
                divider = effectiveDivider,
                overlay = recipe.overlay,
                category = recipe.category,
                utf16Length = compat.utf16Length,
                graphemeLength = compat.graphemeLength,
                compatibility = compat,
                isFeaturedSignature = recipe.isSignature,
                templateId = recipe.id,
                templateSource = recipe.source,
                templateDescription = recipe.description
            )
        }.distinctBy { it.styledText }

        val vibeFiltered = if (vibeFilter == StyleVibeCategory.ALL) {
            items
        } else {
            items.filter { it.category == vibeFilter }
        }

        val result = if (!gameFilterEnabled) {
            InstantFeedResult(
                items = vibeFiltered,
                totalGeneratedCount = vibeFiltered.size,
                filteredOutCount = 0
            )
        } else {
            val compatible = vibeFiltered.filter { it.compatibility.isCompatible }
            InstantFeedResult(
                items = compatible,
                totalGeneratedCount = vibeFiltered.size,
                filteredOutCount = vibeFiltered.size - compatible.size
            )
        }

        synchronized(feedCache) {
            feedCache[cacheKey] = result
        }
        return result
    }
}

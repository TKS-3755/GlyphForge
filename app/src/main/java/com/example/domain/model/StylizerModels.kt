package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class UnicodeRangeRule(
    val startCodePoint: Int,
    val endCodePoint: Int,
    val reason: String
)

data class GameCompatibilityRule(
    val maxUtf16Length: Int,
    val allowsSupplementaryBlocks: Boolean,
    val allowsEmojis: Boolean,
    val allowsCombiningMarks: Boolean,
    val allowsAsciiSpace: Boolean,
    val spaceReplacement: String = " ",
    val blockedRanges: List<UnicodeRangeRule> = emptyList(),
    val ruleSummary: String
)

enum class GameProfile(
    val id: String,
    val displayName: String,
    val shortName: String,
    val rule: GameCompatibilityRule
) {
    FREE_FIRE(
        id = "free_fire",
        displayName = "Free Fire (12)",
        shortName = "Free Fire",
        rule = GameCompatibilityRule(
            maxUtf16Length = 12,
            allowsSupplementaryBlocks = false,
            allowsEmojis = false,
            allowsCombiningMarks = true,
            allowsAsciiSpace = false,
            spaceReplacement = "\u3164",
            blockedRanges = listOf(
                UnicodeRangeRule(0x1D400, 0x1D7FF, "Math stylized blocks show □ in Free Fire"),
                UnicodeRangeRule(0x1F100, 0x1FAFF, "Emoji & tile blocks unsupported")
            ),
            ruleSummary = "12 UTF-16 max • No spaces/emojis • BMP symbols OK"
        )
    ),
    BGMI_PUBG(
        id = "bgmi_pubg",
        displayName = "PUBG / BGMI (14)",
        shortName = "PUBG/BGMI",
        rule = GameCompatibilityRule(
            maxUtf16Length = 14,
            allowsSupplementaryBlocks = false,
            allowsEmojis = false,
            allowsCombiningMarks = false,
            allowsAsciiSpace = true,
            spaceReplacement = " ",
            blockedRanges = listOf(
                UnicodeRangeRule(0x0300, 0x036F, "Combining diacritics break in PUBG font"),
                UnicodeRangeRule(0x20D0, 0x20FF, "Combining symbol overlays break in PUBG"),
                UnicodeRangeRule(0x1D400, 0x1FAFF, "Supplementary math/emoji blocks show □")
            ),
            ruleSummary = "14 UTF-16 max • No combining marks, math blocks, or emojis"
        )
    ),
    COD_MOBILE(
        id = "cod_mobile",
        displayName = "COD Mobile (14)",
        shortName = "CODM",
        rule = GameCompatibilityRule(
            maxUtf16Length = 14,
            allowsSupplementaryBlocks = false,
            allowsEmojis = false,
            allowsCombiningMarks = false,
            allowsAsciiSpace = false,
            spaceReplacement = "_",
            blockedRanges = listOf(
                UnicodeRangeRule(0x0300, 0x036F, "Combining marks unsupported in CODM"),
                UnicodeRangeRule(0x20D0, 0x20FF, "Combining overlays unsupported in CODM"),
                UnicodeRangeRule(0x1D400, 0x1FAFF, "Supplementary math/emoji blocks show □")
            ),
            ruleSummary = "14 UTF-16 max • No spaces, combining marks, or emojis"
        )
    ),
    DISCORD(
        id = "discord",
        displayName = "Discord (32)",
        shortName = "Discord",
        rule = GameCompatibilityRule(
            maxUtf16Length = 32,
            allowsSupplementaryBlocks = true,
            allowsEmojis = true,
            allowsCombiningMarks = true,
            allowsAsciiSpace = true,
            ruleSummary = "32 chars max • Full Unicode & emoji supported"
        )
    ),
    INSTAGRAM(
        id = "instagram",
        displayName = "Insta Bio (30)",
        shortName = "Insta Bio",
        rule = GameCompatibilityRule(
            maxUtf16Length = 30,
            allowsSupplementaryBlocks = true,
            allowsEmojis = true,
            allowsCombiningMarks = true,
            allowsAsciiSpace = true,
            ruleSummary = "30 chars max • Full Unicode & decorative symbols"
        )
    );

    val maxUtf16Length: Int get() = rule.maxUtf16Length
    val allowsSupplementaryBlocks: Boolean get() = rule.allowsSupplementaryBlocks
    val allowsEmojis: Boolean get() = rule.allowsEmojis
    val allowsCombiningMarks: Boolean get() = rule.allowsCombiningMarks
}

enum class StyleVibeCategory(val id: String, val label: String) {
    ALL("all", "All Vibes"),
    SIGNATURE("signature", "Signature"),
    PRO_SWEAT("pro_sweat", "Pro / Clan"),
    ROYAL("royal", "Royal & Wings"),
    KAOMOJI("kaomoji", "Kaomoji"),
    AESTHETIC("aesthetic", "Aesthetic / Bio");

    companion object {
        fun fromId(id: String?): StyleVibeCategory {
            return entries.firstOrNull { it.id == id && it != ALL } ?: SIGNATURE
        }
    }
}

enum class FrameCategory(val label: String) {
    ALL("All"),
    ROYAL("Royal"),
    CYBER("Cyber"),
    KAOMOJI("Kaomoji"),
    CLAN("Clan")
}

enum class DigitStyle(val id: String, val label: String) {
    NORMAL("normal", "123"),
    SUPERSCRIPT("super", "¹²³"),
    SUBSCRIPT("sub", "₁₂₃"),
    BOLD_SANS("bold", "𝟭𝟮𝟯"),
    DOUBLE_STRUCK("double", "𝟙𝟚𝟛"),
    CIRCLED("circled", "①②③");

    companion object {
        fun fromId(id: String?): DigitStyle {
            return entries.firstOrNull { it.id == id } ?: SUPERSCRIPT
        }
    }
}

enum class CaseTransform(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    UPPER("upper", "ABC"),
    LOWER("lower", "abc"),
    TITLE("title", "Abc"),
    ALTERNATING("alt", "aBc")
}

enum class GamePreviewMode(val id: String, val label: String) {
    NONE("none", "Plain"),
    LOBBY_TAG("lobby", "Lobby HUD"),
    KILL_FEED("kill_feed", "Kill Feed"),
    SOCIAL_BIO("bio", "Profile Bio")
}

data class UnicodeFontStyle(
    val id: String,
    val name: String,
    val samplePreview: String,
    val isRandomized: Boolean = false,
    val usesSupplementaryUnicode: Boolean = false,
    val preservesCase: Boolean = false,
    val mapper: (String, Int) -> String
)

data class FramePreset(
    val id: String,
    val name: String,
    val category: FrameCategory,
    val left: String,
    val right: String
)

data class DividerSymbol(
    val id: String,
    val symbol: String,
    val label: String
)

enum class OverlayEffect(
    val id: String,
    val label: String,
    val combiningChar: String
) {
    NONE("none", "None", ""),
    STRIKETHROUGH("strike", "Strike ̶", "\u0336"),
    UNDERLINE("under", "Under ̲", "\u0332"),
    SLASH("slash", "Slash ̷", "\u0337"),
    CIRCLE("circle", "Bubble ⃝", "\u20DD"),
    DOUBLE_LINE("double", "Double ̳", "\u0333");

    companion object {
        fun fromId(id: String?): OverlayEffect {
            return entries.firstOrNull { it.id == id } ?: NONE
        }
    }
}

enum class CloudTemplateSource(val id: String, val label: String) {
    CURATED("curated", "Curated"),
    MUSE("muse", "Muse AI"),
    STUDIO("studio", "Studio");

    companion object {
        fun fromId(id: String?): CloudTemplateSource {
            return entries.firstOrNull { it.id == id } ?: CURATED
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudStyleTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Custom Style",
    val fontId: String = "small_caps",
    val leftFrame: String = "",
    val rightFrame: String = "",
    val divider: String = "•",
    val overlayId: String = "none",
    val digitStyleId: String = "super",
    val categoryId: String = "signature",
    val source: String = "curated",
    val description: String = "",
    val featuredSignature: Boolean = false,
    val sortOrder: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val vibeCategory: StyleVibeCategory
        get() = StyleVibeCategory.fromId(categoryId)

    val overlayEffect: OverlayEffect
        get() = OverlayEffect.fromId(overlayId)

    val digitStyle: DigitStyle
        get() = DigitStyle.fromId(digitStyleId)

    val templateSource: CloudTemplateSource
        get() = CloudTemplateSource.fromId(source)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val safeTitle = title.trim().ifBlank { "Custom Style" }.take(64)
        val safeFont = fontId.trim().ifBlank { "small_caps" }.take(32)
        val safeLeft = leftFrame.take(16)
        val safeRight = rightFrame.take(16)
        val safeDivider = divider.take(12)
        val safeOverlay = OverlayEffect.fromId(overlayId).id
        val safeDigits = DigitStyle.fromId(digitStyleId).id
        val safeCategory = StyleVibeCategory.fromId(categoryId).id
        val safeSource = CloudTemplateSource.fromId(source).id
        val safeDescription = description.trim().take(240)
        val safeSortOrder = sortOrder.coerceIn(0, 100000)

        return mapOf(
            "userId" to ownerUid,
            "title" to safeTitle,
            "fontId" to safeFont,
            "leftFrame" to safeLeft,
            "rightFrame" to safeRight,
            "divider" to safeDivider,
            "overlayId" to safeOverlay,
            "digitStyleId" to safeDigits,
            "categoryId" to safeCategory,
            "source" to safeSource,
            "description" to safeDescription,
            "featuredSignature" to featuredSignature,
            "sortOrder" to safeSortOrder,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val smartSplitEnabled: Boolean = true,
    val gameFilterEnabled: Boolean = false,
    val selectedGameId: String = GameProfile.FREE_FIRE.id,
    val darkThemeEnabled: Boolean = true,
    val clanTag: String = "",
    val templatesSeededVersion: Int = 0,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val gameProfile: GameProfile
        get() = GameProfile.entries.firstOrNull { it.id == selectedGameId } ?: GameProfile.FREE_FIRE
}

data class CompatibilityReport(
    val isFilterActive: Boolean,
    val utf16Length: Int,
    val graphemeLength: Int,
    val maxAllowed: Int,
    val isWithinLength: Boolean,
    val hasUnsupportedGlyphs: Boolean,
    val unsupportedReasons: List<String>,
    val statusText: String
) {
    val isCompatible: Boolean
        get() = !isFilterActive || (isWithinLength && !hasUnsupportedGlyphs)
}

data class SanitizationResult(
    val sanitizedText: String,
    val removedCount: Int,
    val replacedSpaces: Boolean
)

data class InstantFeedResult(
    val items: List<GeneratedStyleItem>,
    val totalGeneratedCount: Int,
    val filteredOutCount: Int
)

data class GeneratedStyleItem(
    val id: String,
    val presetTitle: String,
    val styledText: String,
    val fontStyleId: String,
    val leftFrame: String,
    val rightFrame: String,
    val divider: String,
    val overlay: OverlayEffect,
    val category: StyleVibeCategory,
    val utf16Length: Int,
    val graphemeLength: Int,
    val compatibility: CompatibilityReport,
    val isFeaturedSignature: Boolean = false,
    val templateId: String? = null,
    val templateSource: CloudTemplateSource = CloudTemplateSource.CURATED,
    val templateDescription: String = ""
)

data class SavedNickname(
    val id: String,
    val styledText: String,
    val rawInput: String,
    val styleTag: String,
    val timestampMillis: Long
)

const val MAX_SESSION_HISTORY = 10

data class SessionHistoryEntry(
    val id: String,
    val styledText: String,
    val rawInput: String,
    val styleTag: String,
    val source: String,
    val timestampMillis: Long,
    val styleItem: GeneratedStyleItem? = null
)

fun appendSessionHistory(
    current: List<SessionHistoryEntry>,
    newEntry: SessionHistoryEntry,
    maxSize: Int = MAX_SESSION_HISTORY
): List<SessionHistoryEntry> {
    if (newEntry.styledText.isBlank()) return current
    val deduplicated = current.filterNot { it.styledText == newEntry.styledText }
    return (listOf(newEntry) + deduplicated).take(maxSize)
}

fun formatBulkNicknamesForClipboard(
    nicknames: List<String>,
    separator: String = "\n"
): String {
    return nicknames
        .asSequence()
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(separator)
}

const val MAX_PINNED_CLIPBOARD = 15

fun togglePinnedClipboardItem(
    current: List<SavedNickname>,
    item: SavedNickname,
    maxPinned: Int = MAX_PINNED_CLIPBOARD
): List<SavedNickname> {
    if (item.styledText.isBlank()) return current
    val existingIndex = current.indexOfFirst { it.styledText == item.styledText }
    return if (existingIndex >= 0) {
        current.filterNot { it.styledText == item.styledText }
    } else {
        (listOf(item) + current).take(maxPinned)
    }
}

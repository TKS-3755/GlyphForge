package com.example

import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.CaseTransform
import com.example.domain.model.CloudStyleTemplate
import com.example.domain.model.CloudTemplateSource
import com.example.domain.model.DigitStyle
import com.example.domain.model.GameProfile
import com.example.domain.model.MAX_PINNED_CLIPBOARD
import com.example.domain.model.MAX_SESSION_HISTORY
import com.example.domain.model.OverlayEffect
import com.example.domain.model.SavedNickname
import com.example.domain.model.SessionHistoryEntry
import com.example.domain.model.StyleVibeCategory
import com.example.domain.model.appendSessionHistory
import com.example.domain.model.formatBulkNicknamesForClipboard
import com.example.domain.model.togglePinnedClipboardItem
import com.example.ui.export.NicknameCardExporter
import com.example.ui.export.NicknameShareHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NicknameStylizerEngineTest {

    @Test
    fun `smartSplit splits compound words and spaces accurately`() {
        assertEquals(listOf("Star", "gazer"), NicknameStylizerEngine.smartSplitWords("Stargazer", true))
        assertEquals(listOf("Stargazer"), NicknameStylizerEngine.smartSplitWords("Stargazer", false))
        assertEquals(listOf("Tonmoy", "KS"), NicknameStylizerEngine.smartSplitWords("Tonmoy KS", true))
        assertEquals(listOf("Shadow", "Wolf"), NicknameStylizerEngine.smartSplitWords("ShadowWolf", true))
    }

    @Test
    fun `stylize reproduces signature examples accurately`() {
        val smallCaps = NicknameStylizerEngine.fontStyles.first { it.id == "small_caps" }
        val cleanTitle = NicknameStylizerEngine.fontStyles.first { it.id == "clean_title" }

        val stargazer = NicknameStylizerEngine.stylize(
            input = "Stargazer",
            font = smallCaps,
            leftFrame = "\u23AF\u20DD",
            rightFrame = "࿐",
            divider = "✰\u0336",
            smartSplit = true
        )
        assertEquals("\u23AF\u20DDꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ࿐", stargazer)

        val theKing = NicknameStylizerEngine.stylize(
            input = "The King",
            font = cleanTitle,
            leftFrame = "\u23AF\u20DD么",
            rightFrame = "♛༻",
            divider = "⚛",
            smartSplit = true
        )
        assertEquals("\u23AF\u20DD么The⚛King♛༻", theKing)
    }

    @Test
    fun `letter overrides, digits, clan tag, and case transform work cleanly`() {
        val cleanTitle = NicknameStylizerEngine.fontStyles.first { it.id == "clean_title" }

        val withClanAndDigits = NicknameStylizerEngine.stylize(
            input = "Nova444",
            font = cleanTitle,
            leftFrame = "",
            rightFrame = "",
            divider = " ",
            clanTag = "『TG』",
            digitStyle = DigitStyle.SUPERSCRIPT,
            caseTransform = CaseTransform.UPPER
        )
        assertEquals("『TG』 NOVA⁴⁴⁴", withClanAndDigits)

        val customTonmoy = NicknameStylizerEngine.stylize(
            input = "Tonmoy",
            font = cleanTitle,
            leftFrame = "",
            rightFrame = "[×͜×]",
            divider = "✿",
            letterOverrides = mapOf(0 to "Ƭ", 1 to "❂", 2 to "几", 3 to "ΠΠ", 4 to "⊘", 5 to "Y")
        )
        assertEquals("Ƭ❂几ΠΠ⊘Y[×͜×]", customTonmoy)

        assertTrue(NicknameStylizerEngine.getVariantsForChar('o').contains("❂"))
        assertTrue(NicknameStylizerEngine.getVariantsForChar('o').contains("⊘"))
    }

    @Test
    fun `compatibility detects Free Fire 12-char limit, spaces, and PUBG combining marks`() {
        val shortName = "ꜱᴛᴀʀ"
        val shortCompat = NicknameStylizerEngine.checkCompatibility(shortName, GameProfile.FREE_FIRE, isFilterActive = true)
        assertTrue(shortCompat.isCompatible)

        val spaceName = "Star King"
        val spaceCompat = NicknameStylizerEngine.checkCompatibility(spaceName, GameProfile.FREE_FIRE, isFilterActive = true)
        assertTrue(spaceCompat.hasUnsupportedGlyphs)
        assertFalse(spaceCompat.isCompatible)

        val combiningName = "ꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ"
        val pubgCompat = NicknameStylizerEngine.checkCompatibility(combiningName, GameProfile.BGMI_PUBG, isFilterActive = true)
        assertTrue(pubgCompat.hasUnsupportedGlyphs)
        assertFalse(pubgCompat.isCompatible)

        val gothic = NicknameStylizerEngine.stylize(
            input = "King",
            font = NicknameStylizerEngine.fontStyles.first { it.id == "bold_fraktur" },
            leftFrame = "",
            rightFrame = "",
            divider = " ",
            overlay = OverlayEffect.NONE
        )
        val bgmiGothic = NicknameStylizerEngine.checkCompatibility(gothic, GameProfile.BGMI_PUBG, isFilterActive = true)
        assertTrue(bgmiGothic.hasUnsupportedGlyphs)
        assertFalse(bgmiGothic.isCompatible)

        // When filter toggle is OFF, compatibility passes
        val unfiltered = NicknameStylizerEngine.checkCompatibility(gothic, GameProfile.BGMI_PUBG, isFilterActive = false)
        assertTrue(unfiltered.isCompatible)
    }

    @Test
    fun `sanitizeForGame strips unsupported chars and replaces spaces`() {
        val messy = "⚡Star King\u0336"
        val ffSanitized = NicknameStylizerEngine.sanitizeForGame(messy, GameProfile.FREE_FIRE)
        assertEquals("Star\u3164King\u0336", ffSanitized.sanitizedText)
        assertEquals(1, ffSanitized.removedCount)
        assertTrue(ffSanitized.replacedSpaces)

        val pubgSanitized = NicknameStylizerEngine.sanitizeForGame(messy, GameProfile.BGMI_PUBG)
        assertEquals("Star King", pubgSanitized.sanitizedText)
        assertEquals(2, pubgSanitized.removedCount)
    }

    @Test
    fun `instant feed filters strictly when gameFilterEnabled is true`() {
        val unfiltered = NicknameStylizerEngine.generateInstantFeed(
            input = "Tonmoy KS",
            smartSplit = true,
            seed = 42,
            gameFilter = GameProfile.BGMI_PUBG,
            gameFilterEnabled = false,
            vibeFilter = StyleVibeCategory.ALL
        )
        val filtered = NicknameStylizerEngine.generateInstantFeed(
            input = "Tonmoy KS",
            smartSplit = true,
            seed = 42,
            gameFilter = GameProfile.BGMI_PUBG,
            gameFilterEnabled = true,
            vibeFilter = StyleVibeCategory.ALL
        )
        assertTrue(filtered.filteredOutCount > 0)
        assertTrue(filtered.items.size < unfiltered.items.size)
        assertTrue(filtered.items.all { it.compatibility.isCompatible })
    }

    @Test
    fun `random base name generator creates Adjective+Noun, Noun+Noun, and Color+Noun combos`() {
        val adjNoun = NicknameStylizerEngine.generateRandomBaseName(
            pattern = NicknameStylizerEngine.RandomNamePattern.ADJECTIVE_NOUN,
            random = kotlin.random.Random(7)
        )
        val adjParts = NicknameStylizerEngine.smartSplitWords(adjNoun, true)
        assertEquals(2, adjParts.size)
        assertTrue(NicknameStylizerEngine.randomAdjectives.contains(adjParts[0]))
        assertTrue(NicknameStylizerEngine.randomNouns.contains(adjParts[1]))

        val colorNoun = NicknameStylizerEngine.generateRandomBaseName(
            pattern = NicknameStylizerEngine.RandomNamePattern.COLOR_NOUN,
            random = kotlin.random.Random(11)
        )
        val colorParts = NicknameStylizerEngine.smartSplitWords(colorNoun, true)
        assertEquals(2, colorParts.size)
        assertTrue(NicknameStylizerEngine.randomColors.contains(colorParts[0]))
        assertTrue(NicknameStylizerEngine.randomNouns.contains(colorParts[1]))

        repeat(25) { seed ->
            val nounNoun = NicknameStylizerEngine.generateRandomBaseName(
                pattern = NicknameStylizerEngine.RandomNamePattern.NOUN_NOUN,
                random = kotlin.random.Random(seed)
            )
            val nounParts = NicknameStylizerEngine.smartSplitWords(nounNoun, true)
            assertEquals(2, nounParts.size)
            assertTrue(NicknameStylizerEngine.randomNouns.contains(nounParts[0]))
            assertTrue(NicknameStylizerEngine.randomNouns.contains(nounParts[1]))
            assertFalse(nounParts[0].equals(nounParts[1], ignoreCase = true))
        }

        val batch = NicknameStylizerEngine.generateRandomBaseNames(count = 6, random = kotlin.random.Random(99))
        assertEquals(6, batch.size)
        assertEquals(6, batch.toSet().size)
    }

    @Test
    fun `session history retains last 10 generated nicknames newest-first and deduplicates`() {
        var history = emptyList<SessionHistoryEntry>()
        for (i in 1..14) {
            history = appendSessionHistory(
                current = history,
                newEntry = SessionHistoryEntry(
                    id = "id_$i",
                    styledText = "Nick_$i",
                    rawInput = "Raw$i",
                    styleTag = "Small Caps",
                    source = "Random Roll",
                    timestampMillis = i.toLong()
                )
            )
        }
        assertEquals(MAX_SESSION_HISTORY, history.size)
        assertEquals("Nick_14", history.first().styledText)
        assertEquals("Nick_5", history.last().styledText)

        // Regenerating an older entry moves it back to index 0 without increasing count past 10
        history = appendSessionHistory(
            current = history,
            newEntry = SessionHistoryEntry(
                id = "id_repeat",
                styledText = "Nick_7",
                rawInput = "Raw7",
                styleTag = "Small Caps",
                source = "Shuffle",
                timestampMillis = 99L
            )
        )
        assertEquals(MAX_SESSION_HISTORY, history.size)
        assertEquals("Nick_7", history.first().styledText)
        assertEquals(1, history.count { it.styledText == "Nick_7" })
    }

    @Test
    fun `lightweight cache warms up cleanly, returns identical cached feed, and clears on reset`() {
        NicknameStylizerEngine.clearCache()
        assertEquals(0, NicknameStylizerEngine.feedCacheSize())

        NicknameStylizerEngine.warmLightweightCache(
            defaultInput = "Stargazer",
            gameFilter = GameProfile.FREE_FIRE,
            gameFilterEnabled = false
        )
        assertEquals(1, NicknameStylizerEngine.feedCacheSize())

        val firstHit = NicknameStylizerEngine.generateInstantFeed(
            input = "Stargazer",
            smartSplit = true,
            seed = 42,
            gameFilter = GameProfile.FREE_FIRE,
            gameFilterEnabled = false,
            vibeFilter = StyleVibeCategory.ALL
        )
        val secondHit = NicknameStylizerEngine.generateInstantFeed(
            input = "Stargazer",
            smartSplit = true,
            seed = 42,
            gameFilter = GameProfile.FREE_FIRE,
            gameFilterEnabled = false,
            vibeFilter = StyleVibeCategory.ALL
        )
        assertTrue(firstHit.items.isNotEmpty())
        assertEquals(firstHit, secondHit)
        assertEquals(1, NicknameStylizerEngine.feedCacheSize())

        NicknameStylizerEngine.clearCache()
        assertEquals(0, NicknameStylizerEngine.feedCacheSize())
    }

    @Test
    fun `bulk copy formatter deduplicates, skips blanks, and joins with newlines`() {
        val formatted = formatBulkNicknamesForClipboard(
            listOf(
                "\u23AF\u20DDꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ࿐",
                "   ",
                "Ƭ❂几ΠΠ⊘Y✿KŞ[×͜×]",
                "\u23AF\u20DDꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ࿐",
                "Star\u3164King"
            )
        )
        assertEquals(
            "\u23AF\u20DDꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ࿐\nƬ❂几ΠΠ⊘Y✿KŞ[×͜×]\nStar\u3164King",
            formatted
        )
        assertEquals("", formatBulkNicknamesForClipboard(listOf("", "  ")))
    }

    @Test
    fun `export card filename generator sanitizes symbols and handles blank names`() {
        val file1 = NicknameCardExporter.buildExportFileName("⎯⃝‍ꜱᴛᴀʀ✰ɢᴀᴢᴇʀ࿐", timestampMillis = 123456L)
        assertEquals("GlyphForge_Nickname_123456.png", file1)

        val file2 = NicknameCardExporter.buildExportFileName("  Tonmoy KS! ", timestampMillis = 987654L)
        assertEquals("GlyphForge_Tonmoy_KS_987654.png", file2)
    }

    @Test
    fun `clipboard pin toggle adds newest first, unpins on second toggle, and respects cap`() {
        var pinned = emptyList<SavedNickname>()
        for (i in 1..(MAX_PINNED_CLIPBOARD + 3)) {
            pinned = togglePinnedClipboardItem(
                current = pinned,
                item = SavedNickname(
                    id = "p_$i",
                    styledText = "Pinned_$i",
                    rawInput = "Base$i",
                    styleTag = "Small Caps",
                    timestampMillis = i.toLong()
                )
            )
        }
        assertEquals(MAX_PINNED_CLIPBOARD, pinned.size)
        assertEquals("Pinned_${MAX_PINNED_CLIPBOARD + 3}", pinned.first().styledText)

        // Toggle an existing item removes it
        val target = pinned[1]
        pinned = togglePinnedClipboardItem(pinned, target)
        assertEquals(MAX_PINNED_CLIPBOARD - 1, pinned.size)
        assertFalse(pinned.any { it.styledText == target.styledText })
    }

    @Test
    fun `share payload builder preserves exact Unicode text and builds rich metadata`() {
        assertNull(NicknameShareHelper.buildSingleSharePayload("   "))

        val single = NicknameShareHelper.buildSingleSharePayload(
            styledText = "⎯⃝ꜱᴛᴀʀ✰ɢᴀᴢᴇʀ࿐",
            styleTag = "Starlight Orbit"
        )
        assertNotNull(single)
        assertEquals("⎯⃝ꜱᴛᴀʀ✰ɢᴀᴢᴇʀ࿐", single!!.text)
        assertEquals("⎯⃝ꜱᴛᴀʀ✰ɢᴀᴢᴇʀ࿐ (Starlight Orbit)", single.title)
        assertEquals("GlyphForge Nickname • Starlight Orbit", single.subject)

        val bulk = NicknameShareHelper.buildBulkSharePayload(
            listOf("ꜱᴛᴀʀ", "   ", "Ƭ❂几ΠΠ⊘Y", "ꜱᴛᴀʀ")
        )
        assertNotNull(bulk)
        assertEquals("ꜱᴛᴀʀ\nƬ❂几ΠΠ⊘Y", bulk!!.text)
        assertEquals("2 GlyphForge Nicknames", bulk.title)
        assertNull(NicknameShareHelper.buildBulkSharePayload(listOf("", " ")))
    }

    @Test
    fun `calligraphic wing and swirl glyphs integrate into frames, dividers, symbols, and game-safe feed`() {
        val newGlyphs = listOf("᭄", "༄", "꧅", "෴", "༒", "々", "✦", "◈")
        assertTrue(NicknameStylizerEngine.quickSymbols.containsAll(newGlyphs))

        val balineseFrame = NicknameStylizerEngine.framePresets.firstOrNull { it.id == "tibetan_wing" }
        assertNotNull(balineseFrame)
        assertEquals("༄", balineseFrame!!.left)
        assertEquals("᭄", balineseFrame.right)

        val baliDivider = NicknameStylizerEngine.dividerSymbols.firstOrNull { it.id == "balinese_swirl" }
        assertNotNull(baliDivider)
        assertEquals("᭄", baliDivider!!.symbol)

        // Calligraphic frames without combining marks pass both Free Fire and PUBG/BGMI glyph checks
        listOf("balinese_tail", "tibetan_wing", "royal_bali_wings", "javanese_crest", "sinhala_loop", "clan_noma")
            .forEach { frameId ->
                val frame = NicknameStylizerEngine.framePresets.first { it.id == frameId }
                assertTrue("$frameId should be Free Fire glyph-safe", NicknameStylizerEngine.isFrameCompatible(frame, GameProfile.FREE_FIRE))
                assertTrue("$frameId should be PUBG glyph-safe", NicknameStylizerEngine.isFrameCompatible(frame, GameProfile.BGMI_PUBG))
            }

        val orbitBali = NicknameStylizerEngine.framePresets.first { it.id == "orbit_bali" }
        assertTrue(NicknameStylizerEngine.isFrameCompatible(orbitBali, GameProfile.FREE_FIRE))
        assertFalse(NicknameStylizerEngine.isFrameCompatible(orbitBali, GameProfile.BGMI_PUBG))

        NicknameStylizerEngine.clearCache()
        val feed = NicknameStylizerEngine.generateInstantFeed(
            input = "Star",
            smartSplit = true,
            seed = 42,
            gameFilter = GameProfile.FREE_FIRE,
            gameFilterEnabled = true,
            vibeFilter = StyleVibeCategory.ALL
        )
        assertTrue(feed.items.any { it.styledText.contains("᭄") })
    }

    @Test
    fun `cloud template create map matches strict 15 firestore keys and enforces bounds`() {
        val template = CloudStyleTemplate(
            id = "muse_test_doc",
            title = "A".repeat(80),
            fontId = "small_caps",
            leftFrame = "༄".repeat(25),
            rightFrame = "᭄".repeat(25),
            divider = "◈".repeat(20),
            overlayId = "unknown_overlay",
            digitStyleId = "unknown_digit",
            categoryId = "all",
            source = "muse",
            description = "D".repeat(300),
            featuredSignature = true,
            sortOrder = -50
        )

        val payload = template.toCreateMap(ownerUid = "uid_123")
        val expectedKeys = setOf(
            "userId", "title", "fontId", "leftFrame", "rightFrame", "divider",
            "overlayId", "digitStyleId", "categoryId", "source", "description",
            "featuredSignature", "sortOrder", "createdAt", "updatedAt"
        )
        assertEquals(15, payload.size)
        assertEquals(expectedKeys, payload.keys)
        assertFalse(payload.containsKey("id"))
        assertEquals("uid_123", payload["userId"])
        assertEquals(64, (payload["title"] as String).length)
        assertEquals(16, (payload["leftFrame"] as String).length)
        assertEquals(16, (payload["rightFrame"] as String).length)
        assertEquals(12, (payload["divider"] as String).length)
        assertEquals("none", payload["overlayId"])
        assertEquals("super", payload["digitStyleId"])
        assertEquals("signature", payload["categoryId"])
        assertEquals("muse", payload["source"])
        assertEquals(240, (payload["description"] as String).length)
        assertEquals(0, payload["sortOrder"])
    }

    @Test
    fun `cloud feed orders Muse templates before Studio and Curated templates`() {
        val templates = listOf(
            CloudStyleTemplate(
                id = "curated_1",
                title = "Curated Crown",
                fontId = "small_caps",
                leftFrame = "亗",
                rightFrame = "亗",
                divider = "•",
                categoryId = "pro_sweat",
                source = CloudTemplateSource.CURATED.id,
                sortOrder = 100
            ),
            CloudStyleTemplate(
                id = "studio_1",
                title = "Studio Nova",
                fontId = "clean_title",
                leftFrame = "『",
                rightFrame = "』",
                divider = "×",
                categoryId = "signature",
                source = CloudTemplateSource.STUDIO.id,
                sortOrder = 10
            ),
            CloudStyleTemplate(
                id = "muse_1",
                title = "Muse Orbit",
                fontId = "small_caps",
                leftFrame = "༄",
                rightFrame = "᭄",
                divider = "✦",
                categoryId = "royal",
                source = CloudTemplateSource.MUSE.id,
                description = "Forged by GlyphMuse",
                sortOrder = 5
            )
        )

        NicknameStylizerEngine.clearCache()
        val result = NicknameStylizerEngine.generateInstantFeed(
            input = "ShadowFox",
            smartSplit = true,
            seed = 42,
            gameFilter = GameProfile.FREE_FIRE,
            gameFilterEnabled = false,
            vibeFilter = StyleVibeCategory.ALL,
            cloudTemplates = templates,
            includeDynamicCombos = false
        )

        assertEquals(3, result.items.size)
        assertEquals(CloudTemplateSource.MUSE, result.items[0].templateSource)
        assertEquals("muse_1", result.items[0].templateId)
        assertEquals("Forged by GlyphMuse", result.items[0].templateDescription)
        assertEquals(CloudTemplateSource.STUDIO, result.items[1].templateSource)
        assertEquals(CloudTemplateSource.CURATED, result.items[2].templateSource)
    }
}

package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.VaultRepository
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.CaseTransform
import com.example.domain.model.CompatibilityReport
import com.example.domain.model.DigitStyle
import com.example.domain.model.FrameCategory
import com.example.domain.model.GamePreviewMode
import com.example.domain.model.GameProfile
import com.example.domain.model.GeneratedStyleItem
import com.example.domain.model.OverlayEffect
import com.example.domain.model.SavedNickname
import com.example.domain.model.SessionHistoryEntry
import com.example.domain.model.StyleVibeCategory
import com.example.domain.model.UnicodeFontStyle
import com.example.domain.model.appendSessionHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.random.Random

data class AppBootState(
    val isReady: Boolean = false,
    val statusText: String = "Cleaning past session..."
)

data class StudioConfig(
    val selectedFont: UnicodeFontStyle = NicknameStylizerEngine.fontStyles.first(),
    val leftFrame: String = "\u23AF\u20DD",
    val rightFrame: String = "࿐",
    val selectedFrameCategory: FrameCategory = FrameCategory.ALL,
    val divider: String = "✰\u0336",
    val overlay: OverlayEffect = OverlayEffect.NONE,
    val digitStyle: DigitStyle = DigitStyle.SUPERSCRIPT,
    val caseTransform: CaseTransform = CaseTransform.AUTO,
    val letterOverrides: Map<Int, String> = emptyMap(),
    val previewMode: GamePreviewMode = GamePreviewMode.NONE
)

data class GlyphForgeUiState(
    val inputText: String = "Stargazer",
    val clanTag: String = "",
    val smartSplitEnabled: Boolean = true,
    val gameFilterEnabled: Boolean = false,
    val selectedGame: GameProfile = GameProfile.FREE_FIRE,
    val selectedVibe: StyleVibeCategory = StyleVibeCategory.ALL,
    val darkThemeEnabled: Boolean = true,
    val shuffleSeed: Int = 42,
    val instantStyles: List<GeneratedStyleItem> = emptyList(),
    val totalGeneratedCount: Int = 0,
    val filteredOutCount: Int = 0,
    val studioConfig: StudioConfig = StudioConfig(),
    val studioPreview: String = "",
    val studioCompatibility: CompatibilityReport = NicknameStylizerEngine.checkCompatibility(
        text = "",
        game = GameProfile.FREE_FIRE,
        isFilterActive = false
    ),
    val suggestionNames: List<String> = emptyList(),
    val sessionHistory: List<SessionHistoryEntry> = emptyList(),
    val favorites: List<SavedNickname> = emptyList(),
    val history: List<SavedNickname> = emptyList(),
    val pinnedClipboard: List<SavedNickname> = emptyList()
) {
    val favoriteTexts: Set<String>
        get() = favorites.map { it.styledText }.toSet()

    val pinnedClipboardTexts: Set<String>
        get() = pinnedClipboard.map { it.styledText }.toSet()
}

private data class WorkingParams(
    val inputText: String,
    val clanTag: String,
    val smartSplit: Boolean,
    val gameFilterEnabled: Boolean,
    val selectedGame: GameProfile,
    val selectedVibe: StyleVibeCategory,
    val darkTheme: Boolean,
    val shuffleSeed: Int,
    val studioConfig: StudioConfig
)

class GlyphForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = VaultRepository(application.applicationContext)

    private val inputTextFlow = MutableStateFlow("Stargazer")
    private val clanTagFlow = MutableStateFlow("")
    private val vibeFilterFlow = MutableStateFlow(StyleVibeCategory.ALL)
    private val shuffleSeedFlow = MutableStateFlow(42)
    private val studioConfigFlow = MutableStateFlow(StudioConfig())
    private val suggestionNamesFlow = MutableStateFlow<List<String>>(emptyList())
    private val sessionHistoryFlow = MutableStateFlow<List<SessionHistoryEntry>>(emptyList())
    private val _bootState = MutableStateFlow(AppBootState())
    val bootState: StateFlow<AppBootState> = _bootState.asStateFlow()

    init {
        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            _bootState.value = AppBootState(isReady = false, statusText = "Cleaning past session...")
            withContext(Dispatchers.IO) {
                repository.cleanupStaleSessionData()
            }

            _bootState.value = AppBootState(isReady = false, statusText = "Warming lightweight glyph cache...")
            withContext(Dispatchers.Default) {
                NicknameStylizerEngine.clearCache()
                NicknameStylizerEngine.warmLightweightCache(
                    defaultInput = "Stargazer",
                    gameFilter = GameProfile.FREE_FIRE,
                    gameFilterEnabled = false
                )
                suggestionNamesFlow.value = NicknameStylizerEngine.generateRandomBaseNames(6)
            }

            // Ensure initial background feed emission has arrived before dismissing splash
            uiState.first { it.instantStyles.isNotEmpty() }

            val elapsed = System.currentTimeMillis() - startTime
            if (elapsed < 420L) {
                delay(420L - elapsed)
            }
            _bootState.value = AppBootState(isReady = true, statusText = "Ready")
        }
    }

    private val baseParamsFlow = combine(
        inputTextFlow,
        clanTagFlow,
        repository.smartSplitFlow,
        repository.gameFilterEnabledFlow,
        repository.gameProfileFlow
    ) { input, clanTag, smartSplit, filterEnabled, game ->
        listOf(input, clanTag, smartSplit, filterEnabled, game)
    }

    private val extraParamsFlow = combine(
        vibeFilterFlow,
        repository.darkThemeFlow,
        shuffleSeedFlow,
        studioConfigFlow
    ) { vibe, darkTheme, seed, studio ->
        listOf(vibe, darkTheme, seed, studio)
    }

    private val workingParamsFlow = combine(baseParamsFlow, extraParamsFlow) { base, extra ->
        WorkingParams(
            inputText = base[0] as String,
            clanTag = base[1] as String,
            smartSplit = base[2] as Boolean,
            gameFilterEnabled = base[3] as Boolean,
            selectedGame = base[4] as GameProfile,
            selectedVibe = extra[0] as StyleVibeCategory,
            darkTheme = extra[1] as Boolean,
            shuffleSeed = extra[2] as Int,
            studioConfig = extra[3] as StudioConfig
        )
    }

    private val vaultDataFlow = combine(
        repository.favoritesFlow,
        repository.historyFlow,
        repository.pinnedClipboardFlow
    ) { favorites, history, pinned ->
        Triple(favorites, history, pinned)
    }

    val uiState: StateFlow<GlyphForgeUiState> = combine(
        workingParamsFlow,
        suggestionNamesFlow,
        sessionHistoryFlow,
        vaultDataFlow
    ) { params, suggestions, sessionHistory, vaultData ->
        val (favorites, history, pinnedClipboard) = vaultData
        val feedResult = NicknameStylizerEngine.generateInstantFeed(
            input = params.inputText,
            smartSplit = params.smartSplit,
            seed = params.shuffleSeed,
            gameFilter = params.selectedGame,
            gameFilterEnabled = params.gameFilterEnabled,
            vibeFilter = params.selectedVibe,
            clanTag = params.clanTag
        )
        val preview = buildStudioPreview(
            input = params.inputText,
            clanTag = params.clanTag,
            smartSplit = params.smartSplit,
            seed = params.shuffleSeed,
            config = params.studioConfig,
            gameFilterEnabled = params.gameFilterEnabled,
            selectedGame = params.selectedGame
        )
        val studioCompat = NicknameStylizerEngine.checkCompatibility(
            text = preview,
            game = params.selectedGame,
            isFilterActive = params.gameFilterEnabled
        )

        GlyphForgeUiState(
            inputText = params.inputText,
            clanTag = params.clanTag,
            smartSplitEnabled = params.smartSplit,
            gameFilterEnabled = params.gameFilterEnabled,
            selectedGame = params.selectedGame,
            selectedVibe = params.selectedVibe,
            darkThemeEnabled = params.darkTheme,
            shuffleSeed = params.shuffleSeed,
            instantStyles = feedResult.items,
            totalGeneratedCount = feedResult.totalGeneratedCount,
            filteredOutCount = feedResult.filteredOutCount,
            studioConfig = params.studioConfig,
            studioPreview = preview,
            studioCompatibility = studioCompat,
            suggestionNames = suggestions,
            sessionHistory = sessionHistory,
            favorites = favorites,
            history = history,
            pinnedClipboard = pinnedClipboard
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = GlyphForgeUiState(
                studioPreview = "\u23AF\u20DDꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ࿐"
            )
        )

    private fun buildStudioPreview(
        input: String,
        clanTag: String,
        smartSplit: Boolean,
        seed: Int,
        config: StudioConfig,
        gameFilterEnabled: Boolean,
        selectedGame: GameProfile
    ): String {
        val safeInput = input.ifBlank { "Stargazer" }
        val effectiveDivider = if (gameFilterEnabled && config.divider == " " && !selectedGame.rule.allowsAsciiSpace) {
            selectedGame.rule.spaceReplacement
        } else {
            config.divider
        }
        return NicknameStylizerEngine.stylize(
            input = safeInput,
            font = config.selectedFont,
            leftFrame = config.leftFrame,
            rightFrame = config.rightFrame,
            divider = effectiveDivider,
            overlay = config.overlay,
            smartSplit = smartSplit,
            seed = seed,
            clanTag = clanTag,
            digitStyle = config.digitStyle,
            caseTransform = config.caseTransform,
            letterOverrides = config.letterOverrides
        )
    }

    fun updateInputText(newText: String) {
        inputTextFlow.value = newText.take(40)
        studioConfigFlow.update { it.copy(letterOverrides = emptyMap()) }
    }

    fun commitTypedInput() {
        val raw = inputTextFlow.value.trim()
        if (raw.isNotEmpty()) {
            recordTopGeneratedForInput(raw, source = "Enter")
        }
    }

    fun pickRandomBaseName() {
        val current = inputTextFlow.value
        var next = NicknameStylizerEngine.generateRandomBaseName()
        var attempts = 0
        while (next == current && attempts < 5) {
            next = NicknameStylizerEngine.generateRandomBaseName()
            attempts++
        }
        updateInputText(next)
        recordTopGeneratedForInput(next, source = "Random Roll")
    }

    fun selectSuggestionName(name: String) {
        updateInputText(name)
        recordTopGeneratedForInput(name, source = "Suggestion")
    }

    fun refreshSuggestionNames() {
        suggestionNamesFlow.value = NicknameStylizerEngine.generateRandomBaseNames(6)
    }

    fun clearSessionHistory() {
        sessionHistoryFlow.value = emptyList()
    }

    fun recallSessionEntry(entry: SessionHistoryEntry) {
        if (entry.rawInput.isNotBlank()) {
            updateInputText(entry.rawInput)
        }
        entry.styleItem?.let { item ->
            val font = NicknameStylizerEngine.fontStyles.firstOrNull { it.id == item.fontStyleId }
                ?: NicknameStylizerEngine.fontStyles.first()
            studioConfigFlow.update {
                it.copy(
                    selectedFont = font,
                    leftFrame = item.leftFrame,
                    rightFrame = item.rightFrame,
                    divider = item.divider,
                    overlay = item.overlay,
                    letterOverrides = emptyMap()
                )
            }
        }
    }

    fun recordMuseSuggestions(suggestions: List<MuseSuggestedStyle>) {
        suggestions.asReversed().forEach { suggestion ->
            recordSessionEntry(
                styledText = suggestion.styledItem.styledText,
                rawInput = suggestion.baseName,
                styleTag = suggestion.styledItem.presetTitle,
                source = "Muse AI",
                styleItem = suggestion.styledItem
            )
        }
    }

    private fun recordTopGeneratedForInput(
        baseName: String,
        source: String,
        seedOverride: Int? = null
    ) {
        val snapshot = uiState.value
        val feed = NicknameStylizerEngine.generateInstantFeed(
            input = baseName,
            smartSplit = snapshot.smartSplitEnabled,
            seed = seedOverride ?: snapshot.shuffleSeed,
            gameFilter = snapshot.selectedGame,
            gameFilterEnabled = snapshot.gameFilterEnabled,
            vibeFilter = snapshot.selectedVibe,
            clanTag = snapshot.clanTag
        )
        val topItem = feed.items.firstOrNull() ?: return
        recordSessionEntry(
            styledText = topItem.styledText,
            rawInput = baseName,
            styleTag = topItem.presetTitle,
            source = source,
            styleItem = topItem
        )
    }

    private fun recordSessionEntry(
        styledText: String,
        rawInput: String,
        styleTag: String,
        source: String,
        styleItem: GeneratedStyleItem? = null
    ) {
        val entry = SessionHistoryEntry(
            id = UUID.randomUUID().toString(),
            styledText = styledText,
            rawInput = rawInput,
            styleTag = styleTag,
            source = source,
            timestampMillis = System.currentTimeMillis(),
            styleItem = styleItem
        )
        sessionHistoryFlow.update { current ->
            appendSessionHistory(current, entry)
        }
    }

    fun updateClanTag(tag: String) {
        clanTagFlow.value = tag.take(10)
    }

    fun selectVibeFilter(vibe: StyleVibeCategory) {
        vibeFilterFlow.value = vibe
    }

    fun toggleSmartSplit(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSmartSplit(enabled)
        }
    }

    fun toggleGameFilter(enabled: Boolean) {
        viewModelScope.launch {
            repository.setGameFilterEnabled(enabled)
        }
    }

    fun selectGameProfile(profile: GameProfile) {
        viewModelScope.launch {
            repository.setGameProfile(profile)
            if (!uiState.value.gameFilterEnabled) {
                repository.setGameFilterEnabled(true)
            }
        }
    }

    fun sanitizeStudioForGame() {
        val game = uiState.value.selectedGame
        studioConfigFlow.update { current ->
            val safeFont = if (NicknameStylizerEngine.isFontCompatible(current.selectedFont, game)) {
                current.selectedFont
            } else {
                NicknameStylizerEngine.fontStyles.first()
            }
            val safeLeft = NicknameStylizerEngine.sanitizeForGame(current.leftFrame, game).sanitizedText
            val safeRight = NicknameStylizerEngine.sanitizeForGame(current.rightFrame, game).sanitizedText
            val safeDivider = NicknameStylizerEngine.sanitizeForGame(current.divider, game).sanitizedText
                .ifEmpty { game.rule.spaceReplacement }
            val safeOverlay = if (NicknameStylizerEngine.isOverlayCompatible(current.overlay, game)) {
                current.overlay
            } else {
                OverlayEffect.NONE
            }
            val safeDigits = if (game.allowsSupplementaryBlocks) {
                current.digitStyle
            } else {
                DigitStyle.NORMAL
            }
            val safeOverrides = current.letterOverrides.mapValues { (_, glyph) ->
                NicknameStylizerEngine.sanitizeForGame(glyph, game).sanitizedText
            }.filterValues { it.isNotEmpty() }

            current.copy(
                selectedFont = safeFont,
                leftFrame = safeLeft,
                rightFrame = safeRight,
                divider = safeDivider,
                overlay = safeOverlay,
                digitStyle = safeDigits,
                letterOverrides = safeOverrides
            )
        }
    }

    fun toggleDarkTheme() {
        val current = uiState.value.darkThemeEnabled
        viewModelScope.launch {
            repository.setDarkTheme(!current)
        }
    }

    fun shuffleVariants() {
        val newSeed = shuffleSeedFlow.value + Random.nextInt(1, 97)
        shuffleSeedFlow.value = newSeed
        val raw = inputTextFlow.value.ifBlank { "Stargazer" }
        recordTopGeneratedForInput(raw, source = "Shuffle", seedOverride = newSeed)
    }

    fun selectStudioFont(font: UnicodeFontStyle) {
        studioConfigFlow.update { it.copy(selectedFont = font, letterOverrides = emptyMap()) }
    }

    fun selectStudioFrame(left: String, right: String) {
        studioConfigFlow.update { it.copy(leftFrame = left, rightFrame = right) }
    }

    fun updateStudioLeftFrame(left: String) {
        studioConfigFlow.update { it.copy(leftFrame = left.take(10)) }
    }

    fun updateStudioRightFrame(right: String) {
        studioConfigFlow.update { it.copy(rightFrame = right.take(10)) }
    }

    fun selectFrameCategory(category: FrameCategory) {
        studioConfigFlow.update { it.copy(selectedFrameCategory = category) }
    }

    fun selectStudioDivider(divider: String) {
        studioConfigFlow.update { it.copy(divider = divider) }
    }

    fun selectStudioOverlay(overlay: OverlayEffect) {
        studioConfigFlow.update { it.copy(overlay = overlay) }
    }

    fun selectDigitStyle(digitStyle: DigitStyle) {
        studioConfigFlow.update { it.copy(digitStyle = digitStyle) }
    }

    fun selectCaseTransform(caseTransform: CaseTransform) {
        studioConfigFlow.update { it.copy(caseTransform = caseTransform, letterOverrides = emptyMap()) }
    }

    fun selectPreviewMode(mode: GamePreviewMode) {
        studioConfigFlow.update { it.copy(previewMode = mode) }
    }

    fun setLetterOverride(index: Int, glyph: String) {
        studioConfigFlow.update { current ->
            val updated = current.letterOverrides.toMutableMap()
            updated[index] = glyph
            current.copy(letterOverrides = updated)
        }
    }

    fun clearLetterOverrides() {
        studioConfigFlow.update { it.copy(letterOverrides = emptyMap()) }
    }

    fun appendSymbolToLeft(symbol: String) {
        studioConfigFlow.update { it.copy(leftFrame = (it.leftFrame + symbol).take(10)) }
    }

    fun appendSymbolToRight(symbol: String) {
        studioConfigFlow.update { it.copy(rightFrame = (it.rightFrame + symbol).take(10)) }
    }

    fun randomizeStudioCombo() {
        val rng = Random(System.currentTimeMillis())
        val gameFilterEnabled = uiState.value.gameFilterEnabled
        val game = uiState.value.selectedGame

        val fonts = if (gameFilterEnabled) {
            NicknameStylizerEngine.fontStyles.filter { NicknameStylizerEngine.isFontCompatible(it, game) }
                .ifEmpty { NicknameStylizerEngine.fontStyles }
        } else {
            NicknameStylizerEngine.fontStyles
        }
        val frames = if (gameFilterEnabled) {
            NicknameStylizerEngine.framePresets.filter { NicknameStylizerEngine.isFrameCompatible(it, game) }
                .ifEmpty { NicknameStylizerEngine.framePresets }
        } else {
            NicknameStylizerEngine.framePresets.filter { it.id != "none" }
        }
        val dividers = if (gameFilterEnabled) {
            NicknameStylizerEngine.dividerSymbols.filter { NicknameStylizerEngine.isDividerCompatible(it, game) }
                .ifEmpty { NicknameStylizerEngine.dividerSymbols }
        } else {
            NicknameStylizerEngine.dividerSymbols
        }

        val font = fonts.random(rng)
        val frame = frames.random(rng)
        val divider = dividers.random(rng)
        val overlay = if (!gameFilterEnabled && rng.nextInt(5) == 0) OverlayEffect.STRIKETHROUGH else OverlayEffect.NONE

        val newConfig = studioConfigFlow.value.copy(
            selectedFont = font,
            leftFrame = frame.left,
            rightFrame = frame.right,
            divider = divider.symbol,
            overlay = overlay,
            letterOverrides = emptyMap()
        )
        studioConfigFlow.value = newConfig
        val snapshot = uiState.value
        val newSeed = shuffleSeedFlow.value + Random.nextInt(1, 97)
        shuffleSeedFlow.value = newSeed
        val preview = buildStudioPreview(
            input = snapshot.inputText,
            clanTag = snapshot.clanTag,
            smartSplit = snapshot.smartSplitEnabled,
            seed = newSeed,
            config = newConfig,
            gameFilterEnabled = snapshot.gameFilterEnabled,
            selectedGame = snapshot.selectedGame
        )
        recordSessionEntry(
            styledText = preview,
            rawInput = snapshot.inputText.ifBlank { "Stargazer" },
            styleTag = "Studio: ${font.name}",
            source = "Studio Mix"
        )
    }

    fun loadItemIntoStudio(item: GeneratedStyleItem) {
        val font = NicknameStylizerEngine.fontStyles.firstOrNull { it.id == item.fontStyleId }
            ?: NicknameStylizerEngine.fontStyles.first()
        studioConfigFlow.update {
            it.copy(
                selectedFont = font,
                leftFrame = item.leftFrame,
                rightFrame = item.rightFrame,
                divider = item.divider,
                overlay = item.overlay,
                letterOverrides = emptyMap()
            )
        }
        recordSessionEntry(
            styledText = item.styledText,
            rawInput = uiState.value.inputText.ifBlank { "Stargazer" },
            styleTag = item.presetTitle,
            source = "Studio",
            styleItem = item
        )
    }

    fun recordCopy(styledText: String, styleTag: String) {
        val raw = uiState.value.inputText.ifBlank { "Stargazer" }
        recordSessionEntry(
            styledText = styledText,
            rawInput = raw,
            styleTag = styleTag,
            source = "Copied"
        )
        viewModelScope.launch {
            repository.addToHistory(
                SavedNickname(
                    id = UUID.randomUUID().toString(),
                    styledText = styledText,
                    rawInput = raw,
                    styleTag = styleTag,
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun toggleFavorite(styledText: String, styleTag: String) {
        val raw = uiState.value.inputText.ifBlank { "Stargazer" }
        viewModelScope.launch {
            repository.toggleFavorite(
                SavedNickname(
                    id = UUID.randomUUID().toString(),
                    styledText = styledText,
                    rawInput = raw,
                    styleTag = styleTag,
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun removeFavorite(styledText: String) {
        viewModelScope.launch {
            repository.removeFavorite(styledText)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun removeClipboardHistoryItem(styledText: String) {
        viewModelScope.launch {
            repository.removeFromHistory(styledText)
        }
    }

    fun togglePinnedClipboard(
        styledText: String,
        rawInput: String = "",
        styleTag: String = "Pinned"
    ) {
        val cleanText = styledText.trim()
        if (cleanText.isEmpty()) return
        val fallbackRaw = rawInput.ifBlank { uiState.value.inputText.ifBlank { "Stargazer" } }
        viewModelScope.launch {
            repository.togglePinnedClipboard(
                SavedNickname(
                    id = UUID.randomUUID().toString(),
                    styledText = cleanText,
                    rawInput = fallbackRaw,
                    styleTag = styleTag.ifBlank { "Pinned" },
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun recordExternalClipboardImport(clipboardText: String) {
        val clean = clipboardText.trim().take(80)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.addToHistory(
                SavedNickname(
                    id = UUID.randomUUID().toString(),
                    styledText = clean,
                    rawInput = clean.take(20),
                    styleTag = "System Clipboard",
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
    }
}

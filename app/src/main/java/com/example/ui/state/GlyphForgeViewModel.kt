package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.CloudStreamState
import com.example.data.CloudStyleRepository
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.CaseTransform
import com.example.domain.model.CloudStyleTemplate
import com.example.domain.model.CloudTemplateSource
import com.example.domain.model.CloudUserPreferences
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val statusText: String = "Syncing cloud styles..."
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
    val cloudTemplatesCount: Int = 0,
    val museTemplatesCount: Int = 0,
    val studioTemplatesCount: Int = 0,
    val isCloudLoading: Boolean = true,
    val cloudError: String? = null,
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

private data class CloudVaultSnapshot(
    val templatesState: CloudStreamState<List<CloudStyleTemplate>>,
    val favorites: List<SavedNickname>,
    val history: List<SavedNickname>,
    val pinnedClipboard: List<SavedNickname>,
    val sessionHistory: List<SessionHistoryEntry>
)

class GlyphForgeViewModel(
    application: Application,
    private val userUid: String,
    private val repository: CloudStyleRepository
) : AndroidViewModel(application) {

    private val inputTextFlow = MutableStateFlow("Stargazer")
    private val localClanTagOverrideFlow = MutableStateFlow<String?>(null)
    private val vibeFilterFlow = MutableStateFlow(StyleVibeCategory.ALL)
    private val shuffleSeedFlow = MutableStateFlow(42)
    private val studioConfigFlow = MutableStateFlow(StudioConfig())
    private val suggestionNamesFlow = MutableStateFlow<List<String>>(emptyList())
    private val _bootState = MutableStateFlow(AppBootState())
    val bootState: StateFlow<AppBootState> = _bootState.asStateFlow()

    private val _cloudActionError = MutableStateFlow<String?>(null)
    val cloudActionError: StateFlow<String?> = _cloudActionError.asStateFlow()

    private var clanTagSyncJob: Job? = null

    private val preferencesFlow = repository.observePreferences(userUid)
    private val templatesFlow = repository.observeStyleTemplates(userUid)
    private val favoritesFlow = repository.observeFavorites(userUid)
    private val historyFlow = repository.observeClipboardHistory(userUid)
    private val pinnedClipboardFlow = repository.observePinnedClipboard(userUid)
    private val sessionHistoryFlow = repository.observeSessionHistory(userUid)

    init {
        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            _bootState.value = AppBootState(isReady = false, statusText = "Syncing Firebase style catalog...")

            val seedResult = repository.ensureCloudCatalogSeeded()
            if (seedResult.isFailure) {
                _cloudActionError.value = seedResult.exceptionOrNull()?.localizedMessage
                    ?: "Could not sync cloud templates."
            }

            withContext(Dispatchers.Default) {
                NicknameStylizerEngine.clearCache()
                suggestionNamesFlow.value = NicknameStylizerEngine.generateRandomBaseNames(6)
            }

            // Wait briefly for initial Firestore emission (or finish on error so user isn't blocked)
            uiState.first { !it.isCloudLoading || it.cloudError != null }

            val elapsed = System.currentTimeMillis() - startTime
            if (elapsed < 320L) {
                delay(320L - elapsed)
            }
            _bootState.value = AppBootState(isReady = true, statusText = "Synced with Firebase")
        }
    }

    private val baseParamsFlow = combine(
        inputTextFlow,
        localClanTagOverrideFlow,
        preferencesFlow
    ) { input, localClan, prefs ->
        Triple(input, localClan ?: prefs.clanTag, prefs)
    }

    private val workingParamsFlow = combine(
        baseParamsFlow,
        vibeFilterFlow,
        shuffleSeedFlow,
        studioConfigFlow
    ) { base, vibe, seed, studio ->
        val (input, clanTag, prefs) = base
        WorkingParams(
            inputText = input,
            clanTag = clanTag,
            smartSplit = prefs.smartSplitEnabled,
            gameFilterEnabled = prefs.gameFilterEnabled,
            selectedGame = prefs.gameProfile,
            selectedVibe = vibe,
            darkTheme = prefs.darkThemeEnabled,
            shuffleSeed = seed,
            studioConfig = studio
        )
    }

    private val cloudVaultFlow = combine(
        templatesFlow,
        favoritesFlow,
        historyFlow,
        pinnedClipboardFlow,
        sessionHistoryFlow
    ) { templatesState, favorites, history, pinned, sessionHistory ->
        CloudVaultSnapshot(
            templatesState = templatesState,
            favorites = favorites,
            history = history,
            pinnedClipboard = pinned,
            sessionHistory = sessionHistory
        )
    }

    val uiState: StateFlow<GlyphForgeUiState> = combine(
        workingParamsFlow,
        suggestionNamesFlow,
        cloudVaultFlow,
        _cloudActionError
    ) { params, suggestions, vault, actionError ->
        val isCloudLoading = vault.templatesState is CloudStreamState.Loading
        val streamError = (vault.templatesState as? CloudStreamState.Error)?.message
        val cloudTemplates = when (val state = vault.templatesState) {
            is CloudStreamState.Success -> state.data
            else -> emptyList()
        }

        val feedResult = NicknameStylizerEngine.generateInstantFeed(
            input = params.inputText,
            smartSplit = params.smartSplit,
            seed = params.shuffleSeed,
            gameFilter = params.selectedGame,
            gameFilterEnabled = params.gameFilterEnabled,
            vibeFilter = params.selectedVibe,
            clanTag = params.clanTag,
            cloudTemplates = cloudTemplates,
            includeDynamicCombos = false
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
            cloudTemplatesCount = cloudTemplates.size,
            museTemplatesCount = cloudTemplates.count { it.templateSource == CloudTemplateSource.MUSE },
            studioTemplatesCount = cloudTemplates.count { it.templateSource == CloudTemplateSource.STUDIO },
            isCloudLoading = isCloudLoading,
            cloudError = streamError ?: actionError,
            instantStyles = feedResult.items,
            totalGeneratedCount = feedResult.totalGeneratedCount,
            filteredOutCount = feedResult.filteredOutCount,
            studioConfig = params.studioConfig,
            studioPreview = preview,
            studioCompatibility = studioCompat,
            suggestionNames = suggestions,
            sessionHistory = vault.sessionHistory,
            favorites = vault.favorites,
            history = vault.history,
            pinnedClipboard = vault.pinnedClipboard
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

    fun dismissCloudError() {
        _cloudActionError.value = null
    }

    fun retryCloudSync() {
        _cloudActionError.value = null
        viewModelScope.launch {
            val res = repository.ensureCloudCatalogSeeded()
            res.onFailure { err ->
                _cloudActionError.value = err.localizedMessage ?: "Failed to sync cloud catalog."
            }
        }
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
        viewModelScope.launch {
            repository.clearSessionHistory().onFailure { err ->
                _cloudActionError.value = err.localizedMessage ?: "Failed to clear cloud session history."
            }
        }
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
        viewModelScope.launch {
            suggestions.asReversed().forEach { suggestion ->
                repository.addSessionEntry(
                    SessionHistoryEntry(
                        id = UUID.randomUUID().toString(),
                        styledText = suggestion.styledItem.styledText,
                        rawInput = suggestion.baseName,
                        styleTag = suggestion.styledItem.presetTitle,
                        source = "Muse AI",
                        timestampMillis = System.currentTimeMillis(),
                        styleItem = suggestion.styledItem
                    )
                )
            }
        }
    }

    private fun recordTopGeneratedForInput(
        baseName: String,
        source: String,
        seedOverride: Int? = null
    ) {
        val snapshot = uiState.value
        val topItem = snapshot.instantStyles.firstOrNull() ?: return
        val rendered = if (seedOverride != null) {
            val font = NicknameStylizerEngine.fontStyles.firstOrNull { it.id == topItem.fontStyleId }
                ?: NicknameStylizerEngine.fontStyles.first()
            NicknameStylizerEngine.stylize(
                input = baseName,
                font = font,
                leftFrame = topItem.leftFrame,
                rightFrame = topItem.rightFrame,
                divider = topItem.divider,
                overlay = topItem.overlay,
                smartSplit = snapshot.smartSplitEnabled,
                seed = seedOverride,
                clanTag = snapshot.clanTag
            )
        } else {
            val font = NicknameStylizerEngine.fontStyles.firstOrNull { it.id == topItem.fontStyleId }
                ?: NicknameStylizerEngine.fontStyles.first()
            NicknameStylizerEngine.stylize(
                input = baseName,
                font = font,
                leftFrame = topItem.leftFrame,
                rightFrame = topItem.rightFrame,
                divider = topItem.divider,
                overlay = topItem.overlay,
                smartSplit = snapshot.smartSplitEnabled,
                seed = snapshot.shuffleSeed,
                clanTag = snapshot.clanTag
            )
        }
        recordSessionEntry(
            styledText = rendered,
            rawInput = baseName,
            styleTag = topItem.presetTitle,
            source = source,
            styleItem = topItem.copy(styledText = rendered)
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
        viewModelScope.launch {
            repository.addSessionEntry(entry)
        }
    }

    fun updateClanTag(tag: String) {
        val safe = tag.take(10)
        localClanTagOverrideFlow.value = safe
        clanTagSyncJob?.cancel()
        clanTagSyncJob = viewModelScope.launch {
            delay(500)
            repository.updatePreferenceFields(mapOf("clanTag" to safe))
            localClanTagOverrideFlow.value = null
        }
    }

    fun selectVibeFilter(vibe: StyleVibeCategory) {
        vibeFilterFlow.value = vibe
    }

    fun toggleSmartSplit(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferenceFields(mapOf("smartSplitEnabled" to enabled))
                .onFailure { _cloudActionError.value = it.localizedMessage }
        }
    }

    fun toggleGameFilter(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferenceFields(mapOf("gameFilterEnabled" to enabled))
                .onFailure { _cloudActionError.value = it.localizedMessage }
        }
    }

    fun selectGameProfile(profile: GameProfile) {
        viewModelScope.launch {
            val updates = if (!uiState.value.gameFilterEnabled) {
                mapOf("selectedGameId" to profile.id, "gameFilterEnabled" to true)
            } else {
                mapOf("selectedGameId" to profile.id)
            }
            repository.updatePreferenceFields(updates)
                .onFailure { _cloudActionError.value = it.localizedMessage }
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
            repository.updatePreferenceFields(mapOf("darkThemeEnabled" to !current))
                .onFailure { _cloudActionError.value = it.localizedMessage }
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

    fun saveStudioAsCloudTemplate(
        titleInput: String,
        category: StyleVibeCategory,
        onResult: (Result<String>) -> Unit = {}
    ) {
        val config = studioConfigFlow.value
        val safeTitle = titleInput.trim().ifBlank { "Studio: ${config.selectedFont.name}" }.take(64)
        val safeCategory = if (category == StyleVibeCategory.ALL) StyleVibeCategory.SIGNATURE else category
        val template = CloudStyleTemplate(
            id = "studio_${UUID.randomUUID().toString().take(12)}",
            title = safeTitle,
            fontId = config.selectedFont.id,
            leftFrame = config.leftFrame.take(16),
            rightFrame = config.rightFrame.take(16),
            divider = config.divider.take(12),
            overlayId = config.overlay.id,
            digitStyleId = config.digitStyle.id,
            categoryId = safeCategory.id,
            source = CloudTemplateSource.STUDIO.id,
            description = "Custom template forged in Studio",
            featuredSignature = true,
            sortOrder = 10
        )
        viewModelScope.launch {
            val res = repository.submitStyleTemplate(template)
            res.onFailure { err ->
                _cloudActionError.value = err.localizedMessage ?: "Failed to save Studio template."
            }
            onResult(res)
        }
    }

    fun deleteCloudTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteStyleTemplate(templateId).onFailure { err ->
                _cloudActionError.value = err.localizedMessage ?: "Failed to remove cloud template."
            }
        }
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
            repository.addToClipboardHistory(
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
            repository.clearClipboardHistory()
        }
    }

    fun removeClipboardHistoryItem(styledText: String) {
        viewModelScope.launch {
            repository.removeFromClipboardHistory(styledText)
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
            repository.addToClipboardHistory(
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

    class Factory(
        private val application: Application,
        private val userUid: String,
        private val repository: CloudStyleRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GlyphForgeViewModel(application, userUid, repository) as T
        }
    }
}

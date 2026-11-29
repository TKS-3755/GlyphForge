package com.example.ui.state

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiServiceProvider
import com.example.ai.MuseApiException
import com.example.ai.MuseSuggestionRaw
import com.example.ai.MuseTemplateRaw
import com.example.ai.NicknameMuseService
import com.example.ai.SecureAiSecretStorage
import com.example.data.CloudStyleRepository
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.CloudStyleTemplate
import com.example.domain.model.CloudTemplateSource
import com.example.domain.model.DigitStyle
import com.example.domain.model.GameProfile
import com.example.domain.model.GeneratedStyleItem
import com.example.domain.model.OverlayEffect
import com.example.domain.model.StyleVibeCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "MuseViewModel"

sealed interface TemplateCloudStatus {
    data object Pending : TemplateCloudStatus
    data object Submitting : TemplateCloudStatus
    data class Saved(val docId: String) : TemplateCloudStatus
    data class Failed(val reason: String) : TemplateCloudStatus
}

data class MuseSuggestedStyle(
    val id: String,
    val baseName: String,
    val whyItFits: String,
    val styledItem: GeneratedStyleItem
)

data class MuseGeneratedTemplate(
    val localId: String,
    val cloudTemplate: CloudStyleTemplate,
    val previewItem: GeneratedStyleItem,
    val cloudStatus: TemplateCloudStatus = TemplateCloudStatus.Pending
)

data class MuseChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val suggestions: List<MuseSuggestedStyle> = emptyList(),
    val templates: List<MuseGeneratedTemplate> = emptyList()
)

data class MuseUiState(
    val selectedProvider: AiServiceProvider = AiServiceProvider.FIREBASE_AI,
    val isProviderConfigured: Boolean = true,
    val showProviderSetup: Boolean = false,
    val autoSubmitTemplates: Boolean = true,
    val providerKeyHints: Map<AiServiceProvider, String?> = emptyMap(),
    val setupError: String? = null,
    val messages: List<MuseChatMessage> = initialMessages(),
    val quickReplies: List<String> = initialQuickReplies(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null,
    val lastErrorNeedsAuth: Boolean = false
)

private fun initialMessages(): List<MuseChatMessage> = listOf(
    MuseChatMessage(
        id = "welcome_msg",
        isFromUser = false,
        text = "Take a breath—finding a name or building your own template shouldn't feel overwhelming. Tell me your vibe, or ask me to invent brand-new reusable glyph templates and I'll publish them straight to your Firebase catalog."
    )
)

private fun initialQuickReplies(): List<String> = listOf(
    "Invent 2 new custom templates & save to cloud",
    "Design a dark royal crest template with ༄ and ᭄",
    "I'm a calm silent sniper",
    "Short & deadly for Free Fire"
)

class MuseViewModel(
    application: Application,
    @Suppress("unused") private val userUid: String,
    private val cloudRepository: CloudStyleRepository
) : AndroidViewModel(application) {

    private val secretStorage = SecureAiSecretStorage(application.applicationContext)
    private val museService = NicknameMuseService()

    private val _uiState = MutableStateFlow(
        MuseUiState(
            selectedProvider = secretStorage.getSelectedProvider(),
            isProviderConfigured = if (!secretStorage.getSelectedProvider().requiresApiKey) {
                true
            } else {
                secretStorage.hasSecretFor(secretStorage.getSelectedProvider())
            },
            showProviderSetup = secretStorage.getSelectedProvider().requiresApiKey &&
                !secretStorage.hasSecretFor(secretStorage.getSelectedProvider()),
            providerKeyHints = secretStorage.getAllMaskedHints()
        )
    )
    val uiState: StateFlow<MuseUiState> = _uiState.asStateFlow()

    fun toggleAutoSubmitTemplates(enabled: Boolean) {
        _uiState.update { it.copy(autoSubmitTemplates = enabled) }
    }

    fun openProviderSetup() {
        _uiState.update {
            it.copy(
                showProviderSetup = true,
                setupError = null,
                providerKeyHints = secretStorage.getAllMaskedHints()
            )
        }
    }

    fun closeProviderSetup() {
        if (_uiState.value.isProviderConfigured) {
            _uiState.update { it.copy(showProviderSetup = false, setupError = null) }
        }
    }

    fun saveProviderSetup(provider: AiServiceProvider, rawApiKeyInput: String) {
        val trimmedKey = rawApiKeyInput.trim()
        val hasExisting = secretStorage.hasSecretFor(provider)
        if (provider.requiresApiKey && trimmedKey.isEmpty() && !hasExisting) {
            _uiState.update {
                it.copy(setupError = "Please enter your ${provider.displayName} API secret to continue.")
            }
            return
        }

        viewModelScope.launch {
            try {
                val previousProvider = _uiState.value.selectedProvider
                withContext(Dispatchers.IO) {
                    secretStorage.saveProviderConfig(provider, trimmedKey.ifEmpty { null })
                }
                if (previousProvider != provider) {
                    museService.resetSession()
                }
                _uiState.update {
                    it.copy(
                        selectedProvider = provider,
                        isProviderConfigured = true,
                        showProviderSetup = false,
                        providerKeyHints = secretStorage.getAllMaskedHints(),
                        setupError = null,
                        errorMessage = null,
                        lastErrorNeedsAuth = false
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to encrypt & store local API secret", e)
                _uiState.update {
                    it.copy(setupError = "Could not encrypt secret locally: ${e.localizedMessage ?: "Keystore error"}")
                }
            }
        }
    }

    fun deleteStoredSecret(provider: AiServiceProvider) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                secretStorage.clearSecretFor(provider)
            }
            val stillUsable = !provider.requiresApiKey
            _uiState.update {
                it.copy(
                    providerKeyHints = secretStorage.getAllMaskedHints(),
                    isProviderConfigured = if (it.selectedProvider == provider) stillUsable else it.isProviderConfigured,
                    setupError = null
                )
            }
        }
    }

    fun forgeNewTemplatePrompt(
        currentBaseName: String,
        clanTag: String,
        smartSplit: Boolean,
        gameFilterEnabled: Boolean,
        selectedGame: GameProfile
    ) {
        sendMessage(
            userText = "Please invent 2 original, contrasting style templates in generatedTemplates for my tag '$currentBaseName' using unique calligraphic/crest glyphs so they can be saved to Firebase.",
            currentBaseName = currentBaseName,
            clanTag = clanTag,
            smartSplit = smartSplit,
            gameFilterEnabled = gameFilterEnabled,
            selectedGame = selectedGame
        )
    }

    fun sendMessage(
        userText: String,
        currentBaseName: String,
        clanTag: String,
        smartSplit: Boolean,
        gameFilterEnabled: Boolean,
        selectedGame: GameProfile
    ) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty() || _uiState.value.isLoading) return

        val stateSnapshot = _uiState.value
        val provider = stateSnapshot.selectedProvider
        if (!stateSnapshot.isProviderConfigured || (provider.requiresApiKey && !secretStorage.hasSecretFor(provider))) {
            _uiState.update {
                it.copy(
                    showProviderSetup = true,
                    setupError = "Select an AI service and save your API secret first."
                )
            }
            return
        }

        val userMsg = MuseChatMessage(
            id = UUID.randomUUID().toString(),
            isFromUser = true,
            text = trimmed
        )

        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                isLoading = true,
                errorMessage = null,
                lastFailedPrompt = null,
                lastErrorNeedsAuth = false
            )
        }

        viewModelScope.launch {
            try {
                val decryptedKey = withContext(Dispatchers.IO) {
                    secretStorage.getDecryptedApiKey(provider)
                }
                if (provider.requiresApiKey && decryptedKey.isNullOrBlank()) {
                    throw MuseApiException(
                        isAuthError = true,
                        message = "Encrypted key for ${provider.displayName} is missing or unreadable. Re-enter your API secret."
                    )
                }

                val result = museService.sendMessage(
                    provider = provider,
                    apiKey = decryptedKey,
                    userMessage = trimmed,
                    currentInputName = currentBaseName,
                    gameFilterEnabled = gameFilterEnabled,
                    selectedGame = selectedGame
                )

                val renderedSuggestions = result.suggestions.mapIndexed { idx, raw ->
                    buildSuggestedStyle(
                        raw = raw,
                        index = idx,
                        clanTag = clanTag,
                        smartSplit = smartSplit,
                        gameFilterEnabled = gameFilterEnabled,
                        selectedGame = selectedGame
                    )
                }

                val autoSubmit = _uiState.value.autoSubmitTemplates
                val renderedTemplates = result.generatedTemplates.mapIndexed { idx, raw ->
                    buildGeneratedTemplate(
                        raw = raw,
                        index = idx,
                        previewBaseName = currentBaseName.ifBlank { "Stargazer" },
                        clanTag = clanTag,
                        smartSplit = smartSplit,
                        gameFilterEnabled = gameFilterEnabled,
                        selectedGame = selectedGame,
                        initialStatus = if (autoSubmit) TemplateCloudStatus.Submitting else TemplateCloudStatus.Pending
                    )
                }

                val assistantMsgId = UUID.randomUUID().toString()
                val assistantMsg = MuseChatMessage(
                    id = assistantMsgId,
                    isFromUser = false,
                    text = result.reply,
                    suggestions = renderedSuggestions,
                    templates = renderedTemplates
                )

                _uiState.update {
                    it.copy(
                        messages = it.messages + assistantMsg,
                        quickReplies = result.quickReplies.ifEmpty {
                            listOf("Invent 2 more templates", "Make them cleaner for Free Fire", "Try a darker cyber style")
                        },
                        isLoading = false,
                        errorMessage = null,
                        lastFailedPrompt = null,
                        lastErrorNeedsAuth = false
                    )
                }

                if (autoSubmit && renderedTemplates.isNotEmpty()) {
                    renderedTemplates.forEach { tpl ->
                        submitTemplateInternal(assistantMsgId, tpl.localId, tpl.cloudTemplate)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Muse request timed out", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Muse took too long to respond (60s timeout). Tap retry to try again.",
                        lastFailedPrompt = trimmed,
                        lastErrorNeedsAuth = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: MuseApiException) {
                Log.e(TAG, "Muse provider API error", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message,
                        lastFailedPrompt = trimmed,
                        lastErrorNeedsAuth = e.isAuthError
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Muse chat failed", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Couldn't reach ${provider.displayName} right now. Check connection and retry.",
                        lastFailedPrompt = trimmed,
                        lastErrorNeedsAuth = false
                    )
                }
            }
        }
    }

    fun submitTemplateToCloud(messageId: String, templateLocalId: String) {
        val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val tpl = msg.templates.firstOrNull { it.localId == templateLocalId } ?: return
        if (tpl.cloudStatus is TemplateCloudStatus.Submitting || tpl.cloudStatus is TemplateCloudStatus.Saved) {
            return
        }
        updateTemplateStatus(messageId, templateLocalId, TemplateCloudStatus.Submitting)
        viewModelScope.launch {
            submitTemplateInternal(messageId, templateLocalId, tpl.cloudTemplate)
        }
    }

    private suspend fun submitTemplateInternal(
        messageId: String,
        templateLocalId: String,
        template: CloudStyleTemplate
    ) {
        val res = cloudRepository.submitStyleTemplate(template)
        res.onSuccess { docId ->
            updateTemplateStatus(messageId, templateLocalId, TemplateCloudStatus.Saved(docId))
        }.onFailure { err ->
            updateTemplateStatus(
                messageId,
                templateLocalId,
                TemplateCloudStatus.Failed(err.localizedMessage ?: "Cloud submit failed")
            )
        }
    }

    private fun updateTemplateStatus(
        messageId: String,
        templateLocalId: String,
        newStatus: TemplateCloudStatus
    ) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id != messageId) {
                        msg
                    } else {
                        msg.copy(
                            templates = msg.templates.map { tpl ->
                                if (tpl.localId == templateLocalId) {
                                    tpl.copy(cloudStatus = newStatus)
                                } else {
                                    tpl
                                }
                            }
                        )
                    }
                }
            )
        }
    }

    fun resetConversation() {
        museService.resetSession()
        _uiState.update {
            it.copy(
                messages = initialMessages(),
                quickReplies = initialQuickReplies(),
                isLoading = false,
                errorMessage = null,
                lastFailedPrompt = null,
                lastErrorNeedsAuth = false
            )
        }
    }

    private fun buildGeneratedTemplate(
        raw: MuseTemplateRaw,
        index: Int,
        previewBaseName: String,
        clanTag: String,
        smartSplit: Boolean,
        gameFilterEnabled: Boolean,
        selectedGame: GameProfile,
        initialStatus: TemplateCloudStatus
    ): MuseGeneratedTemplate {
        var font = NicknameStylizerEngine.fontStyles.firstOrNull { it.id == raw.fontId }
            ?: NicknameStylizerEngine.fontStyles.first()
        var overlay = OverlayEffect.fromId(raw.overlayId)
        var digitStyle = DigitStyle.fromId(raw.digitStyleId)
        val category = StyleVibeCategory.fromId(raw.categoryId)

        var left = raw.leftFrame.take(16)
        var right = raw.rightFrame.take(16)
        var divider = raw.divider.ifEmpty { "•" }.take(12)

        if (gameFilterEnabled) {
            if (!NicknameStylizerEngine.isFontCompatible(font, selectedGame)) {
                font = NicknameStylizerEngine.fontStyles.first { it.id == "small_caps" }
            }
            if (!NicknameStylizerEngine.isOverlayCompatible(overlay, selectedGame)) {
                overlay = OverlayEffect.NONE
            }
            if (!selectedGame.allowsSupplementaryBlocks) {
                digitStyle = DigitStyle.NORMAL
            }
            left = NicknameStylizerEngine.sanitizeForGame(left, selectedGame).sanitizedText
            right = NicknameStylizerEngine.sanitizeForGame(right, selectedGame).sanitizedText
            divider = NicknameStylizerEngine.sanitizeForGame(divider, selectedGame).sanitizedText
                .ifEmpty { selectedGame.rule.spaceReplacement }
        }

        val effectiveDivider = if (gameFilterEnabled && divider == " " && !selectedGame.rule.allowsAsciiSpace) {
            selectedGame.rule.spaceReplacement
        } else {
            divider
        }
        val effectiveClan = if (gameFilterEnabled && !selectedGame.rule.allowsAsciiSpace) {
            clanTag.replace(" ", selectedGame.rule.spaceReplacement)
        } else {
            clanTag
        }

        var previewStyled = NicknameStylizerEngine.stylize(
            input = previewBaseName,
            font = font,
            leftFrame = left,
            rightFrame = right,
            divider = effectiveDivider,
            overlay = overlay,
            smartSplit = smartSplit,
            seed = 77 + index * 19,
            clanTag = effectiveClan,
            digitStyle = digitStyle
        )
        if (gameFilterEnabled && !selectedGame.rule.allowsAsciiSpace && previewStyled.contains(' ')) {
            previewStyled = previewStyled.replace(" ", selectedGame.rule.spaceReplacement)
        }

        val compat = NicknameStylizerEngine.checkCompatibility(
            text = previewStyled,
            game = selectedGame,
            isFilterActive = gameFilterEnabled
        )

        val slug = raw.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(24)
        val docId = "muse_${slug}_${UUID.randomUUID().toString().take(8)}"
        val cloudTemplate = CloudStyleTemplate(
            id = docId,
            title = raw.title.take(64),
            fontId = font.id,
            leftFrame = left,
            rightFrame = right,
            divider = effectiveDivider,
            overlayId = overlay.id,
            digitStyleId = digitStyle.id,
            categoryId = category.id,
            source = CloudTemplateSource.MUSE.id,
            description = raw.description.take(240),
            featuredSignature = true,
            sortOrder = 5
        )

        val previewItem = GeneratedStyleItem(
            id = "tpl_$docId",
            presetTitle = cloudTemplate.title,
            styledText = previewStyled,
            fontStyleId = font.id,
            leftFrame = left,
            rightFrame = right,
            divider = effectiveDivider,
            overlay = overlay,
            category = category,
            utf16Length = compat.utf16Length,
            graphemeLength = compat.graphemeLength,
            compatibility = compat,
            isFeaturedSignature = true,
            templateId = docId,
            templateSource = CloudTemplateSource.MUSE,
            templateDescription = cloudTemplate.description
        )

        return MuseGeneratedTemplate(
            localId = docId,
            cloudTemplate = cloudTemplate,
            previewItem = previewItem,
            cloudStatus = initialStatus
        )
    }

    private fun buildSuggestedStyle(
        raw: MuseSuggestionRaw,
        index: Int,
        clanTag: String,
        smartSplit: Boolean,
        gameFilterEnabled: Boolean,
        selectedGame: GameProfile
    ): MuseSuggestedStyle {
        var font = NicknameStylizerEngine.fontStyles.firstOrNull { it.id == raw.fontId }
            ?: NicknameStylizerEngine.fontStyles.first()
        var frame = NicknameStylizerEngine.framePresets.firstOrNull { it.id == raw.frameId }
            ?: NicknameStylizerEngine.framePresets.first()
        var divider = NicknameStylizerEngine.dividerSymbols.firstOrNull { it.id == raw.dividerId }
            ?: NicknameStylizerEngine.dividerSymbols.first()

        if (gameFilterEnabled) {
            if (!NicknameStylizerEngine.isFontCompatible(font, selectedGame)) {
                font = NicknameStylizerEngine.fontStyles.first { it.id == "small_caps" }
            }
            if (!NicknameStylizerEngine.isFrameCompatible(frame, selectedGame)) {
                frame = NicknameStylizerEngine.framePresets.firstOrNull {
                    it.id != "none" && NicknameStylizerEngine.isFrameCompatible(it, selectedGame)
                } ?: NicknameStylizerEngine.framePresets.first()
            }
            if (!NicknameStylizerEngine.isDividerCompatible(divider, selectedGame)) {
                divider = NicknameStylizerEngine.dividerSymbols.firstOrNull {
                    NicknameStylizerEngine.isDividerCompatible(it, selectedGame)
                } ?: NicknameStylizerEngine.dividerSymbols.last()
            }
        }

        val effectiveDivider = if (gameFilterEnabled && divider.symbol == " " && !selectedGame.rule.allowsAsciiSpace) {
            selectedGame.rule.spaceReplacement
        } else {
            divider.symbol
        }
        val effectiveClan = if (gameFilterEnabled && !selectedGame.rule.allowsAsciiSpace) {
            clanTag.replace(" ", selectedGame.rule.spaceReplacement)
        } else {
            clanTag
        }

        var styled = NicknameStylizerEngine.stylize(
            input = raw.baseName,
            font = font,
            leftFrame = frame.left,
            rightFrame = frame.right,
            divider = effectiveDivider,
            overlay = OverlayEffect.NONE,
            smartSplit = smartSplit,
            seed = 101 + index * 29,
            clanTag = effectiveClan
        )
        if (gameFilterEnabled && !selectedGame.rule.allowsAsciiSpace && styled.contains(' ')) {
            styled = styled.replace(" ", selectedGame.rule.spaceReplacement)
        }

        val compat = NicknameStylizerEngine.checkCompatibility(
            text = styled,
            game = selectedGame,
            isFilterActive = gameFilterEnabled
        )

        val item = GeneratedStyleItem(
            id = "muse_${UUID.randomUUID()}",
            presetTitle = "Muse • ${font.name}",
            styledText = styled,
            fontStyleId = font.id,
            leftFrame = frame.left,
            rightFrame = frame.right,
            divider = effectiveDivider,
            overlay = OverlayEffect.NONE,
            category = StyleVibeCategory.SIGNATURE,
            utf16Length = compat.utf16Length,
            graphemeLength = compat.graphemeLength,
            compatibility = compat,
            isFeaturedSignature = true
        )

        return MuseSuggestedStyle(
            id = item.id,
            baseName = raw.baseName,
            whyItFits = raw.whyItFits,
            styledItem = item
        )
    }

    class Factory(
        private val application: Application,
        private val userUid: String,
        private val cloudRepository: CloudStyleRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MuseViewModel(application, userUid, cloudRepository) as T
        }
    }
}

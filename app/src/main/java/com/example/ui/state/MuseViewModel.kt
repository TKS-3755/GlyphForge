package com.example.ui.state

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiServiceProvider
import com.example.ai.MuseApiException
import com.example.ai.MuseSuggestionRaw
import com.example.ai.NicknameMuseService
import com.example.ai.SecureAiSecretStorage
import com.example.domain.engine.NicknameStylizerEngine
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

data class MuseSuggestedStyle(
    val id: String,
    val baseName: String,
    val whyItFits: String,
    val styledItem: GeneratedStyleItem
)

data class MuseChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val suggestions: List<MuseSuggestedStyle> = emptyList()
)

data class MuseUiState(
    val selectedProvider: AiServiceProvider = AiServiceProvider.FIREBASE_AI,
    val isProviderConfigured: Boolean = false,
    val showProviderSetup: Boolean = true,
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
        text = "Take a breath—finding a name that actually feels like you shouldn't feel like scrolling forever. Tell me how you want people to feel when they see your tag, or share your real name or playstyle, and we'll craft 2–3 signature options together."
    )
)

private fun initialQuickReplies(): List<String> = listOf(
    "Too many choices, help me pick one",
    "I'm a calm silent sniper",
    "Make my real name sound iconic",
    "Short & deadly for Free Fire"
)

class MuseViewModel(application: Application) : AndroidViewModel(application) {

    private val secretStorage = SecureAiSecretStorage(application.applicationContext)
    private val museService = NicknameMuseService()

    private val _uiState = MutableStateFlow(
        MuseUiState(
            selectedProvider = secretStorage.getSelectedProvider(),
            isProviderConfigured = secretStorage.isSetupCompleted(),
            showProviderSetup = !secretStorage.isSetupCompleted(),
            providerKeyHints = secretStorage.getAllMaskedHints()
        )
    )
    val uiState: StateFlow<MuseUiState> = _uiState.asStateFlow()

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
                    setupError = "Select an AI service and save your local API key first."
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

                val assistantMsg = MuseChatMessage(
                    id = UUID.randomUUID().toString(),
                    isFromUser = false,
                    text = result.reply,
                    suggestions = renderedSuggestions
                )

                _uiState.update {
                    it.copy(
                        messages = it.messages + assistantMsg,
                        quickReplies = result.quickReplies.ifEmpty {
                            listOf("Make them shorter", "More aggressive vibe", "Try another angle")
                        },
                        isLoading = false,
                        errorMessage = null,
                        lastFailedPrompt = null,
                        lastErrorNeedsAuth = false
                    )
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
}

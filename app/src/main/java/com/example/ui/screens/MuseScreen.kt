package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiServiceProvider
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.GeneratedStyleItem
import com.example.ui.state.MuseChatMessage
import com.example.ui.state.MuseGeneratedTemplate
import com.example.ui.state.MuseSuggestedStyle
import com.example.ui.state.MuseUiState
import com.example.ui.state.TemplateCloudStatus
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.EmeraldSafe

@Composable
fun MuseScreen(
    museState: MuseUiState,
    favoriteTexts: Set<String>,
    recentlyCopiedText: String?,
    gameFilterLabel: String?,
    onOpenProviderSetup: () -> Unit,
    onCloseProviderSetup: () -> Unit,
    onSaveProviderSetup: (AiServiceProvider, String) -> Unit,
    onDeleteProviderSecret: (AiServiceProvider) -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryLast: (String) -> Unit,
    onResetChat: () -> Unit,
    onCopyItem: (GeneratedStyleItem) -> Unit,
    onToggleFavorite: (GeneratedStyleItem) -> Unit,
    onUseBaseName: (String) -> Unit,
    onOpenInStudio: (MuseSuggestedStyle) -> Unit,
    onShareItem: (GeneratedStyleItem) -> Unit = {},
    onOpenClipboardManager: () -> Unit = {},
    onForgeTemplateClick: () -> Unit = {},
    onToggleAutoSubmitTemplates: (Boolean) -> Unit = {},
    onSubmitTemplateToCloud: (messageId: String, templateLocalId: String) -> Unit = { _, _ -> },
    onOpenTemplateInStudio: (GeneratedStyleItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var draftText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(museState.messages.size, museState.isLoading) {
        if (museState.messages.isNotEmpty()) {
            listState.animateScrollToItem(museState.messages.lastIndex)
        }
    }

    fun submitDraft() {
        val text = draftText.trim()
        if (text.isNotEmpty() && !museState.isLoading) {
            draftText = ""
            onSendMessage(text)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Muse Header Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    )
                )
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.secondary,
                                            MaterialTheme.colorScheme.primary
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "GlyphMuse • Identity Coach",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (gameFilterLabel != null) {
                                    "Tailoring for $gameFilterLabel"
                                } else {
                                    "Calmly find or craft your signature tag"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenClipboardManager,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("muse_clipboard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Open Clipboard Manager",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onResetChat,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("muse_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Start new coaching session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Active AI Service & Encrypted Key Selector Chip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenProviderSetup)
                        .testTag("muse_service_selector_chip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (museState.selectedProvider.requiresApiKey) Icons.Filled.Lock else Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = EmeraldSafe,
                                modifier = Modifier.size(16.dp)
                            )
                            val savedHint = museState.providerKeyHints[museState.selectedProvider]
                            val statusLabel = when {
                                !museState.isProviderConfigured -> "Select AI Service & API Secret"
                                !museState.selectedProvider.requiresApiKey -> "${museState.selectedProvider.displayName} • Built-in"
                                savedHint != null -> "${museState.selectedProvider.displayName} • AES ($savedHint)"
                                else -> "${museState.selectedProvider.displayName} • Key needed"
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Auto-publish cloud templates toggle + 1-tap Forge Template CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Switch(
                            checked = museState.autoSubmitTemplates,
                            onCheckedChange = onToggleAutoSubmitTemplates,
                            modifier = Modifier.testTag("muse_auto_publish_switch")
                        )
                        Text(
                            text = "Auto-publish templates to Firebase",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = onForgeTemplateClick,
                        enabled = !museState.isLoading && museState.isProviderConfigured,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("muse_forge_template_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Forge Template",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (museState.showProviderSetup) {
            AiProviderSetupPanel(
                currentProvider = museState.selectedProvider,
                isProviderConfigured = museState.isProviderConfigured,
                keyHints = museState.providerKeyHints,
                setupError = museState.setupError,
                onSave = onSaveProviderSetup,
                onDeleteKey = onDeleteProviderSecret,
                onCancel = onCloseProviderSetup,
                modifier = Modifier.weight(1f)
            )
        } else {
            // Chat Feed
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(museState.messages, key = { it.id }) { msg ->
                    MuseMessageBubble(
                        message = msg,
                        favoriteTexts = favoriteTexts,
                        recentlyCopiedText = recentlyCopiedText,
                        onCopyItem = onCopyItem,
                        onToggleFavorite = onToggleFavorite,
                        onUseBaseName = onUseBaseName,
                        onOpenInStudio = onOpenInStudio,
                        onShareItem = onShareItem,
                        onSubmitTemplateToCloud = { templateLocalId ->
                            onSubmitTemplateToCloud(msg.id, templateLocalId)
                        },
                        onOpenTemplateInStudio = onOpenTemplateInStudio
                    )
                }

                if (museState.isLoading) {
                    item(key = "loading_indicator") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Muse is reflecting via ${museState.selectedProvider.displayName}...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (museState.errorMessage != null) {
                    item(key = "error_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CoralWarn.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CoralWarn.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = CoralWarn,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = museState.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CoralWarn,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (museState.lastFailedPrompt != null) {
                                        OutlinedButton(
                                            onClick = { onRetryLast(museState.lastFailedPrompt) },
                                            border = BorderStroke(1.dp, CoralWarn),
                                            modifier = Modifier.testTag("muse_retry_button")
                                        ) {
                                            Text("Retry", color = CoralWarn)
                                        }
                                    }
                                    if (museState.lastErrorNeedsAuth) {
                                        OutlinedButton(
                                            onClick = onOpenProviderSetup,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        ) {
                                            Text("Update Key")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick-Reply Starter / Guidance Chips
            if (museState.quickReplies.isNotEmpty() && !museState.isLoading) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(museState.quickReplies) { prompt ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSendMessage(prompt) }
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Chat Input Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            text = "Share your vibe, name, or feeling...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("muse_input_field")
                )

                Surface(
                    shape = CircleShape,
                    color = if (draftText.isNotBlank() && !museState.isLoading) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable(enabled = draftText.isNotBlank() && !museState.isLoading) {
                            submitDraft()
                        }
                        .testTag("muse_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message to Muse",
                            tint = if (draftText.isNotBlank() && !museState.isLoading) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiProviderSetupPanel(
    currentProvider: AiServiceProvider,
    isProviderConfigured: Boolean,
    keyHints: Map<AiServiceProvider, String?>,
    setupError: String?,
    onSave: (AiServiceProvider, String) -> Unit,
    onDeleteKey: (AiServiceProvider) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProvider by remember(currentProvider) { mutableStateOf(currentProvider) }
    var apiSecretInput by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    val savedHint = keyHints[selectedProvider]

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Choose AI Service for GlyphMuse",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "Select which AI backend powers your coaching session. If you choose a direct API service, your API secret is encrypted locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AiServiceProvider.entries.forEach { provider ->
                    val isSelected = provider == selectedProvider
                    val hint = keyHints[provider]
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                selectedProvider = provider
                                apiSecretInput = ""
                            }
                            .testTag("ai_provider_${provider.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    selectedProvider = provider
                                    apiSecretInput = ""
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = provider.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${provider.subtitle} (${provider.modelLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hint != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = EmeraldSafe.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSafe,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedProvider.requiresApiKey) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = apiSecretInput,
                            onValueChange = { apiSecretInput = it },
                            label = { Text("${selectedProvider.displayName} Secret Key") },
                            placeholder = {
                                Text(
                                    if (savedHint != null) {
                                        "Encrypted key saved ($savedHint) — leave blank to keep"
                                    } else {
                                        "Enter key (${selectedProvider.keyHint})"
                                    }
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showSecret) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            trailingIcon = {
                                IconButton(onClick = { showSecret = !showSecret }) {
                                    Icon(
                                        imageVector = if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showSecret) "Hide API key" else "Show API key"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("muse_api_key_input")
                        )

                        if (savedHint != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldSafe,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "AES-encrypted key saved ($savedHint)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSafe
                                    )
                                }
                                TextButton(
                                    onClick = { onDeleteKey(selectedProvider) },
                                    modifier = Modifier.testTag("delete_saved_key_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        tint = CoralWarn,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete Key", color = CoralWarn)
                                }
                            }
                        }
                    }
                }

                // Local AES-256-GCM Trust & Privacy Guarantee
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldSafe.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "AES-256-GCM Local Encryption: Your API secret is encrypted with Android Keystore, excluded from cloud backups, never logged, and sent only to your selected AI service.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (setupError != null) {
                    Text(
                        text = setupError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralWarn
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isProviderConfigured) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancel")
                        }
                    }
                    Button(
                        onClick = { onSave(selectedProvider, apiSecretInput) },
                        modifier = Modifier
                            .weight(1.4f)
                            .minimumInteractiveComponentSize()
                            .testTag("save_ai_provider_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = when {
                                !selectedProvider.requiresApiKey -> "Use ${selectedProvider.displayName}"
                                apiSecretInput.isBlank() && savedHint != null -> "Use Saved Key"
                                else -> "Encrypt & Save"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MuseMessageBubble(
    message: MuseChatMessage,
    favoriteTexts: Set<String>,
    recentlyCopiedText: String?,
    onCopyItem: (GeneratedStyleItem) -> Unit,
    onToggleFavorite: (GeneratedStyleItem) -> Unit,
    onUseBaseName: (String) -> Unit,
    onOpenInStudio: (MuseSuggestedStyle) -> Unit,
    onShareItem: (GeneratedStyleItem) -> Unit,
    onSubmitTemplateToCloud: (String) -> Unit,
    onOpenTemplateInStudio: (GeneratedStyleItem) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isFromUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                bottomEnd = if (message.isFromUser) 4.dp else 18.dp
            ),
            color = if (message.isFromUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (message.isFromUser) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                }
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isFromUser) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
            )
        }

        if (message.templates.isNotEmpty()) {
            message.templates.forEach { tpl ->
                MuseGeneratedTemplateCard(
                    template = tpl,
                    isFavorite = tpl.previewItem.styledText in favoriteTexts,
                    isCopied = recentlyCopiedText == tpl.previewItem.styledText,
                    onCopy = { onCopyItem(tpl.previewItem) },
                    onShare = { onShareItem(tpl.previewItem) },
                    onToggleFavorite = { onToggleFavorite(tpl.previewItem) },
                    onOpenInStudio = { onOpenTemplateInStudio(tpl.previewItem) },
                    onSubmitToCloud = { onSubmitTemplateToCloud(tpl.localId) }
                )
            }
        }

        if (message.suggestions.isNotEmpty()) {
            message.suggestions.forEach { suggestion ->
                MuseSuggestionCard(
                    suggestion = suggestion,
                    isFavorite = suggestion.styledItem.styledText in favoriteTexts,
                    isCopied = recentlyCopiedText == suggestion.styledItem.styledText,
                    onCopy = { onCopyItem(suggestion.styledItem) },
                    onToggleFavorite = { onToggleFavorite(suggestion.styledItem) },
                    onUseBaseName = { onUseBaseName(suggestion.baseName) },
                    onOpenInStudio = { onOpenInStudio(suggestion) },
                    onShare = { onShareItem(suggestion.styledItem) }
                )
            }
        }
    }
}

@Composable
private fun MuseSuggestionCard(
    suggestion: MuseSuggestedStyle,
    isFavorite: Boolean,
    isCopied: Boolean,
    onCopy: () -> Unit,
    onToggleFavorite: () -> Unit,
    onUseBaseName: () -> Unit,
    onOpenInStudio: () -> Unit,
    onShare: () -> Unit
) {
    val item = suggestion.styledItem
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        border = BorderStroke(
            width = 1.2.dp,
            brush = Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f),
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                )
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Base: ${suggestion.baseName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Surface(
                    shape = CircleShape,
                    color = if (item.compatibility.isCompatible) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        CoralWarn.copy(alpha = 0.16f)
                    }
                ) {
                    Text(
                        text = item.compatibility.statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.compatibility.isCompatible) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            CoralWarn
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCopy)
            ) {
                Text(
                    text = item.styledText,
                    fontFamily = FontFamily.Default,
                    fontSize = 21.sp,
                    lineHeight = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Text(
                text = suggestion.whyItFits,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onCopy,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("muse_copy_button_${item.id}"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isCopied) EmeraldSafe else MaterialTheme.colorScheme.primary,
                            contentColor = if (isCopied) Color.White else MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCopied) "Copied!" else "Copy",
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    FilledTonalButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("muse_share_button_${item.id}"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onUseBaseName,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("More Styles", maxLines = 1, softWrap = false)
                    }

                    TextButton(
                        onClick = onOpenInStudio,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Studio", maxLines = 1, softWrap = false)
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("muse_favorite_button_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Save suggestion",
                            tint = if (isFavorite) CoralWarn else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MuseGeneratedTemplateCard(
    template: MuseGeneratedTemplate,
    isFavorite: Boolean,
    isCopied: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenInStudio: () -> Unit,
    onSubmitToCloud: () -> Unit
) {
    val cloud = template.cloudTemplate
    val item = template.previewItem
    val fontLabel = NicknameStylizerEngine.fontStyles
        .firstOrNull { it.id == cloud.fontId }
        ?.name
        ?: cloud.fontId

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(
            width = 1.4.dp,
            brush = Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                    EmeraldSafe.copy(alpha = 0.75f)
                )
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Muse AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = cloud.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = item.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCopy)
            ) {
                Text(
                    text = item.styledText,
                    fontFamily = FontFamily.Default,
                    fontSize = 21.sp,
                    lineHeight = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (cloud.description.isNotBlank()) {
                Text(
                    text = cloud.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val dividerPreview = if (cloud.divider == " ") "␣" else cloud.divider
            Text(
                text = "$fontLabel • ${cloud.leftFrame}[name]${cloud.rightFrame} • $dividerPreview",
                fontFamily = FontFamily.Default,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Firebase Cloud Status / Submit CTA
            when (val status = template.cloudStatus) {
                is TemplateCloudStatus.Submitting -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Submitting template to Firebase...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                is TemplateCloudStatus.Saved -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldSafe.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = null,
                                tint = EmeraldSafe,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Saved to Firebase — live in Generator",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldSafe
                            )
                        }
                    }
                }
                is TemplateCloudStatus.Pending, is TemplateCloudStatus.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (status is TemplateCloudStatus.Failed) {
                            Text(
                                text = status.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralWarn
                            )
                        }
                        FilledTonalButton(
                            onClick = onSubmitToCloud,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("muse_submit_template_${template.localId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (status is TemplateCloudStatus.Failed) "Retry Submit to Firebase" else "Submit to Firebase"
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("muse_tpl_copy_${template.localId}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCopied) EmeraldSafe else MaterialTheme.colorScheme.primary,
                        contentColor = if (isCopied) Color.White else MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isCopied) "Copied!" else "Copy", maxLines = 1, softWrap = false)
                }

                FilledTonalButton(
                    onClick = onShare,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("muse_tpl_share_${template.localId}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share template preview",
                        modifier = Modifier.size(16.dp)
                    )
                }

                OutlinedButton(
                    onClick = onOpenInStudio,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("muse_tpl_studio_${template.localId}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Studio", maxLines = 1, softWrap = false)
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("muse_tpl_favorite_${template.localId}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Save generated template preview",
                        tint = if (isFavorite) CoralWarn else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

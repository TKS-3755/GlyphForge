package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import com.example.domain.model.CloudTemplateSource
import com.example.domain.model.GameProfile
import com.example.domain.model.GeneratedStyleItem
import com.example.domain.model.SessionHistoryEntry
import com.example.domain.model.StyleVibeCategory
import com.example.ui.components.GameCompatibilityPanel
import com.example.ui.components.NameInputPanel
import com.example.ui.components.SessionHistoryPanel
import com.example.ui.components.StyledNameCard
import com.example.ui.components.VibeFilterBar
import com.example.ui.state.GlyphForgeUiState
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.EmeraldSafe

@Composable
fun GeneratorScreen(
    uiState: GlyphForgeUiState,
    recentlyCopiedText: String?,
    onInputChange: (String) -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onSubmitInput: () -> Unit = {},
    onRandomBaseName: () -> Unit,
    onRefreshSuggestions: () -> Unit,
    onCopySessionEntry: (SessionHistoryEntry) -> Unit,
    onRecallSessionEntry: (SessionHistoryEntry) -> Unit,
    onClearSessionHistory: () -> Unit,
    onBulkCopySessionEntries: (List<SessionHistoryEntry>) -> Unit = {},
    onShareSessionEntry: (SessionHistoryEntry) -> Unit = {},
    onBulkShareSessionEntries: (List<SessionHistoryEntry>) -> Unit = {},
    onClanTagChange: (String) -> Unit,
    onSmartSplitToggle: (Boolean) -> Unit,
    onCopyInvisibleSpace: () -> Unit,
    onToggleGameFilter: (Boolean) -> Unit,
    onSelectGame: (GameProfile) -> Unit,
    onSelectVibe: (StyleVibeCategory) -> Unit,
    onShuffle: () -> Unit,
    onToggleTheme: () -> Unit,
    onCopyItem: (GeneratedStyleItem) -> Unit,
    onToggleFavorite: (GeneratedStyleItem) -> Unit,
    onCustomizeItem: (GeneratedStyleItem) -> Unit,
    onExportCard: (GeneratedStyleItem) -> Unit = {},
    onShareItem: (GeneratedStyleItem) -> Unit = {},
    onDeleteCloudTemplate: (String) -> Unit = {},
    onRetryCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Header Card
            item(span = { GridItemSpan(columns) }) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_forge_banner),
                            contentDescription = stringResource(R.string.hero_banner_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xFF090D16).copy(alpha = 0.92f),
                                            Color(0xFF090D16).copy(alpha = 0.65f),
                                            Color(0xFF090D16).copy(alpha = 0.85f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (uiState.cloudError == null) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = if (uiState.cloudError == null) EmeraldSafe else CoralWarn,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (uiState.isCloudLoading) {
                                            "Syncing cloud templates..."
                                        } else {
                                            "${uiState.cloudTemplatesCount} Firebase Templates • ${uiState.museTemplatesCount} Muse"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFCBD5E1)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .minimumInteractiveComponentSize()
                                    .testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.darkThemeEnabled) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = "Toggle light or dark theme",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Input, Clan Tag, FF Blank & Smart Split Controls
            item(span = { GridItemSpan(columns) }) {
                NameInputPanel(
                    inputText = uiState.inputText,
                    suggestionNames = uiState.suggestionNames,
                    onInputChange = onInputChange,
                    onSelectSuggestion = onSelectSuggestion,
                    onSubmitInput = onSubmitInput,
                    onRandomBaseName = onRandomBaseName,
                    onRefreshSuggestions = onRefreshSuggestions,
                    clanTag = uiState.clanTag,
                    onClanTagChange = onClanTagChange,
                    smartSplitEnabled = uiState.smartSplitEnabled,
                    onSmartSplitToggle = onSmartSplitToggle,
                    onCopyInvisibleSpace = onCopyInvisibleSpace
                )
            }

            // Session-based History (last 10 generated nicknames)
            item(span = { GridItemSpan(columns) }) {
                SessionHistoryPanel(
                    entries = uiState.sessionHistory,
                    recentlyCopiedText = recentlyCopiedText,
                    onCopyEntry = onCopySessionEntry,
                    onRecallEntry = onRecallSessionEntry,
                    onClearSession = onClearSessionHistory,
                    onBulkCopyEntries = onBulkCopySessionEntries,
                    onShareEntry = onShareSessionEntry,
                    onBulkShareEntries = onBulkShareSessionEntries
                )
            }

            // Game Compatibility Toggle + Presets + Vibe Filter + Shuffle Header
            item(span = { GridItemSpan(columns) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GameCompatibilityPanel(
                        gameFilterEnabled = uiState.gameFilterEnabled,
                        selectedGame = uiState.selectedGame,
                        onToggleGameFilter = onToggleGameFilter,
                        onSelectGame = onSelectGame
                    )
                    VibeFilterBar(
                        selectedVibe = uiState.selectedVibe,
                        onSelectVibe = onSelectVibe
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.gameFilterEnabled) {
                                    "${uiState.instantStyles.size} ${uiState.selectedGame.shortName} Safe Styles"
                                } else {
                                    "${uiState.instantStyles.size} Curated Styles"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (uiState.gameFilterEnabled && uiState.filteredOutCount > 0) {
                                Text(
                                    text = "${uiState.filteredOutCount} unsupported or over-limit styles hidden",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onShuffle,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("shuffle_styles_button"),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Casino,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.shuffle_action),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (uiState.cloudError != null) {
                item(span = { GridItemSpan(columns) }) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CoralWarn.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, CoralWarn.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.cloudError,
                                style = MaterialTheme.typography.bodySmall,
                                color = CoralWarn,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onRetryCloudSync,
                                border = BorderStroke(1.dp, CoralWarn)
                            ) {
                                Text("Retry", color = CoralWarn)
                            }
                        }
                    }
                }
            }

            if (uiState.instantStyles.isEmpty()) {
                item(span = { GridItemSpan(columns) }) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (uiState.isCloudLoading) {
                                    "Loading your cloud style templates from Firebase..."
                                } else {
                                    "No styles fit ${uiState.selectedGame.shortName} (${uiState.selectedGame.maxUtf16Length} char max)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (uiState.isCloudLoading) {
                                    "Fetching curated, Muse AI, and Studio templates."
                                } else {
                                    "Try shortening your base name or clan tag, or switch off the strict compatibility filter."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!uiState.isCloudLoading) {
                                OutlinedButton(
                                    onClick = { onToggleGameFilter(false) },
                                    modifier = Modifier.testTag("disable_strict_filter_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FilterAltOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Show All Styles")
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = uiState.instantStyles,
                    key = { it.id }
                ) { item ->
                    val tplId = item.templateId
                    val canDelete = tplId != null && item.templateSource != CloudTemplateSource.CURATED
                    StyledNameCard(
                        item = item,
                        isFavorite = item.styledText in uiState.favoriteTexts,
                        isRecentlyCopied = recentlyCopiedText == item.styledText,
                        onCopy = { onCopyItem(item) },
                        onToggleFavorite = { onToggleFavorite(item) },
                        onCustomize = { onCustomizeItem(item) },
                        onExportCard = { onExportCard(item) },
                        onShare = { onShareItem(item) },
                        onDeleteTemplate = if (canDelete && tplId != null) {
                            { onDeleteCloudTemplate(tplId) }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.CaseTransform
import com.example.domain.model.DigitStyle
import com.example.domain.model.FrameCategory
import com.example.domain.model.GamePreviewMode
import com.example.domain.model.GameProfile
import com.example.domain.model.OverlayEffect
import com.example.domain.model.StyleVibeCategory
import com.example.domain.model.UnicodeFontStyle
import com.example.ui.components.GameCompatibilityPanel
import com.example.ui.components.InGamePreviewBox
import com.example.ui.components.LengthMeterBar
import com.example.ui.components.NameInputPanel
import com.example.ui.state.GlyphForgeUiState
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.EmeraldSafe

@Composable
fun StudioScreen(
    uiState: GlyphForgeUiState,
    recentlyCopiedText: String?,
    onInputChange: (String) -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onSubmitInput: () -> Unit = {},
    onRandomBaseName: () -> Unit,
    onRefreshSuggestions: () -> Unit,
    onClanTagChange: (String) -> Unit,
    onSmartSplitToggle: (Boolean) -> Unit,
    onCopyInvisibleSpace: () -> Unit,
    onToggleGameFilter: (Boolean) -> Unit,
    onSelectGame: (GameProfile) -> Unit,
    onSanitizeStudio: () -> Unit,
    onSelectFont: (UnicodeFontStyle) -> Unit,
    onSelectFrame: (String, String) -> Unit,
    onUpdateLeftFrame: (String) -> Unit,
    onUpdateRightFrame: (String) -> Unit,
    onSelectFrameCategory: (FrameCategory) -> Unit,
    onSelectDivider: (String) -> Unit,
    onSelectOverlay: (OverlayEffect) -> Unit,
    onSelectDigitStyle: (DigitStyle) -> Unit,
    onSelectCaseTransform: (CaseTransform) -> Unit,
    onSelectPreviewMode: (GamePreviewMode) -> Unit,
    onSetLetterOverride: (Int, String) -> Unit,
    onClearLetterOverrides: () -> Unit,
    onAppendSymbolLeft: (String) -> Unit,
    onAppendSymbolRight: (String) -> Unit,
    onRandomizeCombo: () -> Unit,
    onCopyPreview: () -> Unit,
    onSharePreview: () -> Unit,
    onExportCard: () -> Unit = {},
    onToggleFavoritePreview: () -> Unit,
    onSaveCloudTemplate: (title: String, category: StyleVibeCategory) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var activeSection by rememberSaveable { mutableIntStateOf(0) }
    val sectionTitles = listOf("Frames", "Fonts", "Letter Swap", "Dividers", "FX & Pad")
    var showSaveTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var templateTitleDraft by rememberSaveable { mutableStateOf("") }
    var templateCategoryDraft by rememberSaveable { mutableStateOf(StyleVibeCategory.SIGNATURE) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(0.45f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        StudioPreviewCard(
                            uiState = uiState,
                            isCopied = recentlyCopiedText == uiState.studioPreview,
                            onSelectPreviewMode = onSelectPreviewMode,
                            onSanitizeStudio = onSanitizeStudio,
                            onCopy = onCopyPreview,
                            onShare = onSharePreview,
                            onExportCard = onExportCard,
                            onRandomize = onRandomizeCombo,
                            onToggleFavorite = onToggleFavoritePreview,
                            onOpenSaveTemplate = {
                                templateTitleDraft = "${uiState.studioConfig.selectedFont.name} Craft"
                                showSaveTemplateDialog = true
                            }
                        )
                    }
                    item {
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
                    item {
                        GameCompatibilityPanel(
                            gameFilterEnabled = uiState.gameFilterEnabled,
                            selectedGame = uiState.selectedGame,
                            onToggleGameFilter = onToggleGameFilter,
                            onSelectGame = onSelectGame
                        )
                    }
                }
                Column(modifier = Modifier.weight(0.55f)) {
                    StudioBuilderControls(
                        activeSection = activeSection,
                        sectionTitles = sectionTitles,
                        onSelectSection = { activeSection = it },
                        uiState = uiState,
                        onSelectFont = onSelectFont,
                        onSelectFrame = onSelectFrame,
                        onUpdateLeftFrame = onUpdateLeftFrame,
                        onUpdateRightFrame = onUpdateRightFrame,
                        onSelectFrameCategory = onSelectFrameCategory,
                        onSelectDivider = onSelectDivider,
                        onSelectOverlay = onSelectOverlay,
                        onSelectDigitStyle = onSelectDigitStyle,
                        onSelectCaseTransform = onSelectCaseTransform,
                        onSetLetterOverride = onSetLetterOverride,
                        onClearLetterOverrides = onClearLetterOverrides,
                        onAppendSymbolLeft = onAppendSymbolLeft,
                        onAppendSymbolRight = onAppendSymbolRight
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    StudioPreviewCard(
                        uiState = uiState,
                        isCopied = recentlyCopiedText == uiState.studioPreview,
                        onSelectPreviewMode = onSelectPreviewMode,
                        onSanitizeStudio = onSanitizeStudio,
                        onCopy = onCopyPreview,
                        onShare = onSharePreview,
                        onExportCard = onExportCard,
                        onRandomize = onRandomizeCombo,
                        onToggleFavorite = onToggleFavoritePreview,
                        onOpenSaveTemplate = {
                            templateTitleDraft = "${uiState.studioConfig.selectedFont.name} Craft"
                            showSaveTemplateDialog = true
                        }
                    )
                }
                item {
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
                item {
                    GameCompatibilityPanel(
                        gameFilterEnabled = uiState.gameFilterEnabled,
                        selectedGame = uiState.selectedGame,
                        onToggleGameFilter = onToggleGameFilter,
                        onSelectGame = onSelectGame
                    )
                }
                item {
                    StudioBuilderControls(
                        activeSection = activeSection,
                        sectionTitles = sectionTitles,
                        onSelectSection = { activeSection = it },
                        uiState = uiState,
                        onSelectFont = onSelectFont,
                        onSelectFrame = onSelectFrame,
                        onUpdateLeftFrame = onUpdateLeftFrame,
                        onUpdateRightFrame = onUpdateRightFrame,
                        onSelectFrameCategory = onSelectFrameCategory,
                        onSelectDivider = onSelectDivider,
                        onSelectOverlay = onSelectOverlay,
                        onSelectDigitStyle = onSelectDigitStyle,
                        onSelectCaseTransform = onSelectCaseTransform,
                        onSetLetterOverride = onSetLetterOverride,
                        onClearLetterOverrides = onClearLetterOverrides,
                        onAppendSymbolLeft = onAppendSymbolLeft,
                        onAppendSymbolRight = onAppendSymbolRight
                    )
                }
            }
        }
    }

    if (showSaveTemplateDialog) {
        SaveCloudTemplateDialog(
            previewText = uiState.studioPreview,
            title = templateTitleDraft,
            selectedCategory = templateCategoryDraft,
            onTitleChange = { templateTitleDraft = it.take(64) },
            onSelectCategory = { templateCategoryDraft = it },
            onDismiss = { showSaveTemplateDialog = false },
            onConfirm = {
                onSaveCloudTemplate(templateTitleDraft, templateCategoryDraft)
                showSaveTemplateDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaveCloudTemplateDialog(
    previewText: String,
    title: String,
    selectedCategory: StyleVibeCategory,
    onTitleChange: (String) -> Unit,
    onSelectCategory: (StyleVibeCategory) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val assignableCategories = listOf(
        StyleVibeCategory.SIGNATURE,
        StyleVibeCategory.PRO_SWEAT,
        StyleVibeCategory.ROYAL,
        StyleVibeCategory.KAOMOJI,
        StyleVibeCategory.AESTHETIC
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Save Cloud Style Template",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewText,
                        fontFamily = FontFamily.Default,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("Template Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_template_title_input")
                )
                Text(
                    text = "Vibe Category",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    assignableCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("studio_template_cat_${cat.id}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("studio_confirm_save_template_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudUpload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save to Firebase")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun StudioPreviewCard(
    uiState: GlyphForgeUiState,
    isCopied: Boolean,
    onSelectPreviewMode: (GamePreviewMode) -> Unit,
    onSanitizeStudio: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onExportCard: () -> Unit,
    onRandomize: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSaveTemplate: () -> Unit
) {
    val isFavorite = uiState.studioPreview in uiState.favoriteTexts
    val config = uiState.studioConfig

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
                )
            )
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Custom Studio Preview",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${config.selectedFont.name} • ${config.overlay.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(GamePreviewMode.entries) { mode ->
                    FilterChip(
                        selected = config.previewMode == mode,
                        onClick = { onSelectPreviewMode(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("preview_mode_${mode.id}")
                    )
                }
            }

            InGamePreviewBox(
                styledText = uiState.studioPreview,
                mode = config.previewMode,
                onClick = onCopy
            )

            LengthMeterBar(compatibility = uiState.studioCompatibility)

            if (uiState.gameFilterEnabled && uiState.studioCompatibility.hasUnsupportedGlyphs) {
                OutlinedButton(
                    onClick = onSanitizeStudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sanitize_studio_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CoralWarn.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        tint = CoralWarn,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Strip Unsupported Glyphs for ${uiState.selectedGame.shortName}",
                        color = CoralWarn
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            .testTag("studio_copy_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isCopied) EmeraldSafe else MaterialTheme.colorScheme.primary,
                            contentColor = if (isCopied) Color.White else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isCopied) "Copied!" else stringResource(R.string.copy_action),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    FilledTonalButton(
                        onClick = onShare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_share_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.share_action),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onRandomize,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("studio_randomize_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Casino,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Mix Combo", maxLines = 1, softWrap = false)
                    }

                    FilledTonalButton(
                        onClick = onOpenSaveTemplate,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("studio_save_template_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Save Template", maxLines = 1, softWrap = false)
                    }

                    IconButton(
                        onClick = onExportCard,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_export_card_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = stringResource(R.string.export_card_action),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove from vault" else "Save to vault",
                            tint = if (isFavorite) CoralWarn else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioBuilderControls(
    activeSection: Int,
    sectionTitles: List<String>,
    onSelectSection: (Int) -> Unit,
    uiState: GlyphForgeUiState,
    onSelectFont: (UnicodeFontStyle) -> Unit,
    onSelectFrame: (String, String) -> Unit,
    onUpdateLeftFrame: (String) -> Unit,
    onUpdateRightFrame: (String) -> Unit,
    onSelectFrameCategory: (FrameCategory) -> Unit,
    onSelectDivider: (String) -> Unit,
    onSelectOverlay: (OverlayEffect) -> Unit,
    onSelectDigitStyle: (DigitStyle) -> Unit,
    onSelectCaseTransform: (CaseTransform) -> Unit,
    onSetLetterOverride: (Int, String) -> Unit,
    onClearLetterOverrides: () -> Unit,
    onAppendSymbolLeft: (String) -> Unit,
    onAppendSymbolRight: (String) -> Unit
) {
    val config = uiState.studioConfig
    val filterActive = uiState.gameFilterEnabled
    val activeGame = uiState.selectedGame

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScrollableTabRow(
            selectedTabIndex = activeSection,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 8.dp,
            modifier = Modifier.clip(RoundedCornerShape(14.dp))
        ) {
            sectionTitles.forEachIndexed { index, title ->
                Tab(
                    selected = activeSection == index,
                    onClick = { onSelectSection(index) },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("studio_tab_${title.lowercase().replace(" ", "_")}")
                )
            }
        }

        when (activeSection) {
            // 0: FRAMES
            0 -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = config.leftFrame,
                            onValueChange = onUpdateLeftFrame,
                            label = { Text("Left Wing") },
                            singleLine = true,
                            trailingIcon = {
                                if (config.leftFrame.isNotEmpty()) {
                                    IconButton(onClick = { onUpdateLeftFrame("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear left wing")
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("left_frame_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = config.rightFrame,
                            onValueChange = onUpdateRightFrame,
                            label = { Text("Right Wing") },
                            singleLine = true,
                            trailingIcon = {
                                if (config.rightFrame.isNotEmpty()) {
                                    IconButton(onClick = { onUpdateRightFrame("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear right wing")
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("right_frame_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FrameCategory.entries) { cat ->
                            FilterChip(
                                selected = config.selectedFrameCategory == cat,
                                onClick = { onSelectFrameCategory(cat) },
                                label = { Text(cat.label) }
                            )
                        }
                    }

                    val byCategory = if (config.selectedFrameCategory == FrameCategory.ALL) {
                        NicknameStylizerEngine.framePresets
                    } else {
                        NicknameStylizerEngine.framePresets.filter {
                            it.category == config.selectedFrameCategory || it.id == "none"
                        }
                    }
                    val filteredFrames = if (filterActive) {
                        byCategory.filter { NicknameStylizerEngine.isFrameCompatible(it, activeGame) }
                    } else {
                        byCategory
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 2
                    ) {
                        filteredFrames.forEach { preset ->
                            val selected = config.leftFrame == preset.left && config.rightFrame == preset.right
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectFrame(preset.left, preset.right) }
                                    .testTag("frame_preset_${preset.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${preset.left} Name ${preset.right}",
                                        fontFamily = FontFamily.Default,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1: FONTS
            1 -> {
                val previewWord = uiState.inputText.ifBlank { "Stargazer" }
                val visibleFonts = if (filterActive) {
                    NicknameStylizerEngine.fontStyles.filter { NicknameStylizerEngine.isFontCompatible(it, activeGame) }
                } else {
                    NicknameStylizerEngine.fontStyles
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2
                ) {
                    visibleFonts.forEach { font ->
                        val selected = config.selectedFont.id == font.id
                        val liveSample = font.mapper(previewWord, uiState.shuffleSeed)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectFont(font) }
                                .testTag("font_style_${font.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = liveSample,
                                    fontFamily = FontFamily.Default,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = font.name + if (font.isRandomized) " (Mix)" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2: LETTER-BY-LETTER SWAPPER
            2 -> {
                val rawChars = uiState.inputText.ifBlank { "Stargazer" }.trim()
                var selectedCharIndex by rememberSaveable(rawChars) { mutableIntStateOf(0) }
                val safeIndex = selectedCharIndex.coerceIn(0, (rawChars.length - 1).coerceAtLeast(0))
                val activeChar = rawChars.getOrNull(safeIndex) ?: 'A'
                val allVariants = NicknameStylizerEngine.getVariantsForChar(activeChar)
                val variants = if (filterActive) {
                    allVariants.filter { glyph ->
                        NicknameStylizerEngine.checkCompatibility(glyph, activeGame, isFilterActive = true).hasUnsupportedGlyphs.not()
                    }.ifEmpty { listOf(activeChar.toString()) }
                } else {
                    allVariants
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tap any letter to pick its exact glyph:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (config.letterOverrides.isNotEmpty()) {
                            TextButton(
                                onClick = onClearLetterOverrides,
                                modifier = Modifier.testTag("reset_letter_overrides_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(rawChars.length) { idx ->
                            val ch = rawChars[idx]
                            val currentGlyph = config.letterOverrides[idx]
                                ?: if (ch == ' ') config.divider else config.selectedFont.mapper(ch.toString(), uiState.shuffleSeed + idx * 13)
                            val isSelected = idx == safeIndex

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedCharIndex = idx }
                                    .testTag("letter_slot_$idx")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (currentGlyph == " ") "␣" else currentGlyph,
                                        fontFamily = FontFamily.Default,
                                        fontSize = 20.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (ch == ' ') "space" else ch.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Glyph options for '${if (activeChar == ' ') "space" else activeChar}':",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        variants.forEachIndexed { vIdx, glyph ->
                            val isChosen = config.letterOverrides[safeIndex] == glyph
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChosen) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (isChosen) 1.5.dp else 1.dp,
                                    color = if (isChosen) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    }
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSetLetterOverride(safeIndex, glyph) }
                                    .testTag("letter_variant_$vIdx")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when (glyph) {
                                            " " -> "␣"
                                            NicknameStylizerEngine.INVISIBLE_FF_SPACE -> "FF␣"
                                            else -> glyph
                                        },
                                        fontFamily = FontFamily.Default,
                                        fontSize = 20.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3: DIVIDERS
            3 -> {
                val visibleDividers = if (filterActive) {
                    NicknameStylizerEngine.dividerSymbols.filter { NicknameStylizerEngine.isDividerCompatible(it, activeGame) }
                } else {
                    NicknameStylizerEngine.dividerSymbols
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Inserted between spaces or smart-split words (e.g. Star ✰̶ Gazer). Includes FF Blank (ㅤ) for invisible gaps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 3
                    ) {
                        visibleDividers.forEach { div ->
                            val selected = config.divider == div.symbol
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectDivider(div.symbol) }
                                    .testTag("divider_${div.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = when (div.symbol) {
                                            " " -> "␣"
                                            NicknameStylizerEngine.INVISIBLE_FF_SPACE -> "ㅤ(FF)"
                                            else -> div.symbol
                                        },
                                        fontFamily = FontFamily.Default,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = div.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4: FX, DIGITS, CASE & SYMBOL PAD
            4 -> {
                var appendToRight by rememberSaveable { mutableStateOf(true) }

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Case Transform",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CaseTransform.entries) { transform ->
                            FilterChip(
                                selected = config.caseTransform == transform,
                                onClick = { onSelectCaseTransform(transform) },
                                label = { Text(transform.label) },
                                modifier = Modifier.testTag("case_${transform.id}")
                            )
                        }
                    }

                    Text(
                        text = "Number Styling (0-9)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DigitStyle.entries) { dStyle ->
                            val isDigitSafe = !filterActive || activeGame.allowsSupplementaryBlocks ||
                                (dStyle != DigitStyle.BOLD_SANS && dStyle != DigitStyle.DOUBLE_STRUCK)
                            FilterChip(
                                selected = config.digitStyle == dStyle,
                                onClick = { if (isDigitSafe) onSelectDigitStyle(dStyle) },
                                enabled = isDigitSafe,
                                label = { Text(dStyle.label, fontFamily = FontFamily.Default) },
                                modifier = Modifier
                                    .alpha(if (isDigitSafe) 1f else 0.45f)
                                    .testTag("digit_${dStyle.id}")
                            )
                        }
                    }

                    Text(
                        text = "Combining Overlay Effect",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(OverlayEffect.entries) { fx ->
                            val isFxSafe = !filterActive || NicknameStylizerEngine.isOverlayCompatible(fx, activeGame)
                            FilterChip(
                                selected = config.overlay == fx,
                                onClick = { if (isFxSafe) onSelectOverlay(fx) },
                                enabled = isFxSafe,
                                label = { Text(fx.label) },
                                modifier = Modifier
                                    .alpha(if (isFxSafe) 1f else 0.45f)
                                    .testTag("overlay_${fx.id}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tap Symbol / Badge to Append",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !appendToRight,
                                onClick = { appendToRight = false },
                                label = { Text("To Left") }
                            )
                            FilterChip(
                                selected = appendToRight,
                                onClick = { appendToRight = true },
                                label = { Text("To Right") }
                            )
                        }
                    }

                    val visibleSymbols = if (filterActive) {
                        NicknameStylizerEngine.quickSymbols.filter { sym ->
                            NicknameStylizerEngine.checkCompatibility(sym, activeGame, isFilterActive = true).hasUnsupportedGlyphs.not()
                        }
                    } else {
                        NicknameStylizerEngine.quickSymbols
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        visibleSymbols.forEachIndexed { idx, sym ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (appendToRight) onAppendSymbolRight(sym) else onAppendSymbolLeft(sym)
                                    }
                                    .testTag("quick_symbol_$idx")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = sym,
                                        fontFamily = FontFamily.Default,
                                        fontSize = 20.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

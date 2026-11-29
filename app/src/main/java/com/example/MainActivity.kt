package com.example

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.auth.AuthManager
import com.example.data.CloudStyleRepository
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.formatBulkNicknamesForClipboard
import com.example.ui.components.CardExportDialog
import com.example.ui.components.ClipboardManagerSheet
import com.example.ui.components.StartupSplashScreen
import com.example.ui.export.CardArtTheme
import com.example.ui.export.NicknameCardExporter
import com.example.ui.export.NicknameCardRequest
import com.example.ui.export.NicknameShareHelper
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GeneratorScreen
import com.example.ui.screens.MuseScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.state.GlyphForgeViewModel
import com.example.ui.state.MuseViewModel
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.GlyphForgeTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val ROUTE_GENERATOR = "generator"
const val ROUTE_STUDIO = "studio"
const val ROUTE_MUSE = "muse"
const val ROUTE_VAULT = "vault"

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        applySystemBars(darkTheme = true)
        setContent {
            AppContent(
                activityContext = this,
                onThemeChanged = ::applySystemBars
            )
        }
    }

    private fun applySystemBars(darkTheme: Boolean) {
        if (darkTheme) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
                navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(
                    Color.Transparent.toArgb(),
                    Color.Transparent.toArgb()
                ),
                navigationBarStyle = SystemBarStyle.light(
                    Color.Transparent.toArgb(),
                    Color.Transparent.toArgb()
                )
            )
        }
    }
}

@Composable
private fun AppContent(
    activityContext: Context,
    onThemeChanged: (Boolean) -> Unit
) {
    val appContext = activityContext.applicationContext as Application
    val authManager = remember(appContext) { AuthManager(appContext) }
    val currentUser by authManager.currentUserFlow.collectAsStateWithLifecycle(
        initialValue = authManager.currentUser()
    )
    val authScope = rememberCoroutineScope()
    var isAuthLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var attemptedSilentSignIn by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(currentUser?.uid, attemptedSilentSignIn) {
        if (currentUser == null && !attemptedSilentSignIn) {
            attemptedSilentSignIn = true
            authManager.attemptAutoSignIn()
        }
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        LaunchedEffect(Unit) {
            onThemeChanged(true)
        }
        GlyphForgeTheme(darkTheme = true) {
            AuthScreen(
                isLoading = isAuthLoading,
                errorMessage = authError,
                onGoogleSignInClick = {
                    if (!isAuthLoading) {
                        authScope.launch {
                            isAuthLoading = true
                            authError = null
                            try {
                                authManager.signInWithGoogle(activityContext).onFailure { err ->
                                    authError = err.localizedMessage
                                        ?: "Google Sign-In failed. Please try again."
                                }
                            } finally {
                                isAuthLoading = false
                            }
                        }
                    }
                }
            )
        }
    } else {
        key(signedInUser.uid) {
            val cloudRepository = remember(signedInUser.uid) {
                CloudStyleRepository(appContext)
            }
            val viewModel: GlyphForgeViewModel = viewModel(
                key = "glyph_vm_${signedInUser.uid}",
                factory = GlyphForgeViewModel.Factory(
                    application = appContext,
                    userUid = signedInUser.uid,
                    repository = cloudRepository
                )
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val bootState by viewModel.bootState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.darkThemeEnabled) {
                onThemeChanged(uiState.darkThemeEnabled)
            }

            GlyphForgeTheme(darkTheme = uiState.darkThemeEnabled) {
                AnimatedContent(
                    targetState = bootState.isReady,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(260)) togetherWith fadeOut(animationSpec = tween(220))
                    },
                    label = "startup_transition"
                ) { isReady ->
                    if (!isReady) {
                        StartupSplashScreen(statusText = bootState.statusText)
                    } else {
                        GlyphForgeApp(
                            userUid = signedInUser.uid,
                            userEmail = signedInUser.email,
                            cloudRepository = cloudRepository,
                            viewModel = viewModel,
                            uiState = uiState,
                            onSignOut = {
                                authScope.launch {
                                    authManager.signOut()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlyphForgeApp(
    userUid: String,
    userEmail: String?,
    cloudRepository: CloudStyleRepository,
    viewModel: GlyphForgeViewModel,
    uiState: com.example.ui.state.GlyphForgeUiState,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_GENERATOR

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var recentlyCopiedText by remember { mutableStateOf<String?>(null) }
    var snackbarJob by remember { mutableStateOf<Job?>(null) }
    var cardExportRequest by remember { mutableStateOf<NicknameCardRequest?>(null) }
    var isSavingCard by remember { mutableStateOf(false) }
    var cardExportError by remember { mutableStateOf<String?>(null) }
    var pendingSaveParams by remember { mutableStateOf<Triple<NicknameCardRequest, CardArtTheme, Boolean>?>(null) }
    var showClipboardOverlay by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(recentlyCopiedText) {
        if (recentlyCopiedText != null) {
            delay(1800)
            recentlyCopiedText = null
        }
    }

    fun showSubtleCopiedFeedback(message: String) {
        snackbarJob?.cancel()
        snackbarJob = scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val showJob = launch {
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Indefinite
                )
            }
            delay(1650)
            snackbarHostState.currentSnackbarData?.dismiss()
            showJob.cancel()
        }
    }

    fun copyNickname(styledText: String, styleTag: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("GlyphForge Nickname", styledText))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        recentlyCopiedText = styledText
        viewModel.recordCopy(styledText, styleTag)
        showSubtleCopiedFeedback(context.getString(R.string.copied_snackbar, styledText))
    }

    fun copyBulkNicknames(nicknames: List<String>) {
        val valid = nicknames.filter { it.isNotBlank() }.distinct()
        val formatted = formatBulkNicknamesForClipboard(valid)
        if (formatted.isEmpty()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("GlyphForge Nicknames", formatted))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val label = if (valid.size == 1) {
            context.getString(R.string.copied_snackbar, valid.first())
        } else {
            context.getString(R.string.bulk_copied_snackbar, valid.size)
        }
        showSubtleCopiedFeedback(label)
    }

    fun copyInvisibleSpace() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText("Free Fire Invisible Space", NicknameStylizerEngine.INVISIBLE_FF_SPACE)
        )
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        showSubtleCopiedFeedback("Copied!  Free Fire invisible space (ㅤ)")
    }

    fun shareNickname(styledText: String, styleTag: String = "") {
        val payload = NicknameShareHelper.buildSingleSharePayload(
            styledText = styledText,
            styleTag = styleTag
        ) ?: return
        NicknameShareHelper.shareToApps(
            context = context,
            payload = payload,
            chooserTitle = context.getString(R.string.share_chooser_title)
        ).onFailure {
            showSubtleCopiedFeedback(context.getString(R.string.share_error_snackbar))
        }
    }

    fun shareBulkNicknames(nicknames: List<String>) {
        val payload = NicknameShareHelper.buildBulkSharePayload(nicknames) ?: return
        val distinctCount = nicknames.filter { it.isNotBlank() }.distinct().size
        val chooserTitle = if (distinctCount <= 1) {
            context.getString(R.string.share_chooser_title)
        } else {
            context.getString(R.string.share_chooser_bulk_title, distinctCount)
        }
        NicknameShareHelper.shareToApps(
            context = context,
            payload = payload,
            chooserTitle = chooserTitle
        ).onFailure {
            showSubtleCopiedFeedback(context.getString(R.string.share_error_snackbar))
        }
    }

    fun executeGallerySave(
        request: NicknameCardRequest,
        theme: CardArtTheme,
        showBadges: Boolean
    ) {
        if (isSavingCard) return
        scope.launch {
            isSavingCard = true
            cardExportError = null
            val result = NicknameCardExporter.saveCardToGallery(
                context = context,
                request = request,
                theme = theme,
                showMetadataBadges = showBadges
            )
            isSavingCard = false
            result.onSuccess { saved ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                cardExportRequest = null
                showSubtleCopiedFeedback("${context.getString(R.string.card_saved_snackbar)} (${saved.displayName})")
            }.onFailure { err ->
                cardExportError = err.message ?: "Failed to save image card to gallery."
            }
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingSaveParams
        pendingSaveParams = null
        if (granted && pending != null) {
            executeGallerySave(pending.first, pending.second, pending.third)
        } else if (!granted) {
            cardExportError = "Storage permission is needed to save to Gallery on Android 9 or below."
        }
    }

    fun requestSaveCardToGallery(
        request: NicknameCardRequest,
        theme: CardArtTheme,
        showBadges: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            executeGallerySave(request, theme, showBadges)
        } else {
            pendingSaveParams = Triple(request, theme, showBadges)
            legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun openCardExporter(
        styledText: String,
        rawInput: String,
        styleTag: String,
        utf16Length: Int = styledText.length,
        graphemeLength: Int = NicknameStylizerEngine.measureGraphemes(styledText)
    ) {
        cardExportError = null
        val gameBadge = if (uiState.gameFilterEnabled) {
            "${uiState.selectedGame.shortName} Safe"
        } else {
            null
        }
        cardExportRequest = NicknameCardRequest(
            styledText = styledText,
            rawInput = rawInput,
            styleTag = styleTag,
            clanTag = uiState.clanTag,
            gameBadge = gameBadge,
            utf16Length = utf16Length,
            graphemeLength = graphemeLength
        )
    }

    fun grabSystemClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipText = clipboard.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (clipText.isNotEmpty()) {
            viewModel.recordExternalClipboardImport(clipText)
            showSubtleCopiedFeedback("Imported into Clipboard Manager")
        } else {
            showSubtleCopiedFeedback("System clipboard is empty")
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(
                route = ROUTE_GENERATOR,
                labelRes = R.string.nav_generator,
                selectedIcon = Icons.Filled.AutoAwesome,
                unselectedIcon = Icons.Outlined.AutoAwesome,
                testTag = "nav_generator"
            ),
            NavDestination(
                route = ROUTE_STUDIO,
                labelRes = R.string.nav_studio,
                selectedIcon = Icons.Filled.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_studio"
            ),
            NavDestination(
                route = ROUTE_MUSE,
                labelRes = R.string.nav_muse,
                selectedIcon = Icons.Filled.Psychology,
                unselectedIcon = Icons.Outlined.Psychology,
                testTag = "nav_muse"
            ),
            NavDestination(
                route = ROUTE_VAULT,
                labelRes = R.string.nav_saved,
                selectedIcon = Icons.Filled.Bookmarks,
                unselectedIcon = Icons.Outlined.Bookmarks,
                testTag = "nav_vault"
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.94f),
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.55f)),
                            modifier = Modifier.widthIn(max = 420.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldSafe,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = data.visuals.message,
                                    fontFamily = FontFamily.Default,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute != ROUTE_MUSE) {
                    val clipCount = uiState.pinnedClipboard.size + uiState.history.size
                    ExtendedFloatingActionButton(
                        onClick = { showClipboardOverlay = true },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = stringResource(R.string.clipboard_manager_cd)
                            )
                        },
                        text = {
                            Text(
                                text = if (clipCount > 0) "Clipboard ($clipCount)" else "Clipboard",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.testTag("open_clipboard_manager_fab")
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    NavTabIcon(
                                        dest = dest,
                                        selected = selected,
                                        vaultCount = uiState.favorites.size
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    NavTabIcon(
                                        dest = dest,
                                        selected = selected,
                                        vaultCount = uiState.favorites.size
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_GENERATOR,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_GENERATOR) {
                        GeneratorScreen(
                            uiState = uiState,
                            recentlyCopiedText = recentlyCopiedText,
                            onInputChange = viewModel::updateInputText,
                            onSelectSuggestion = viewModel::selectSuggestionName,
                            onSubmitInput = viewModel::commitTypedInput,
                            onRandomBaseName = viewModel::pickRandomBaseName,
                            onRefreshSuggestions = viewModel::refreshSuggestionNames,
                            onCopySessionEntry = { entry -> copyNickname(entry.styledText, entry.styleTag) },
                            onRecallSessionEntry = { entry -> viewModel.recallSessionEntry(entry) },
                            onClearSessionHistory = viewModel::clearSessionHistory,
                            onBulkCopySessionEntries = { entries ->
                                copyBulkNicknames(entries.map { it.styledText })
                            },
                            onShareSessionEntry = { entry ->
                                shareNickname(entry.styledText, entry.styleTag)
                            },
                            onBulkShareSessionEntries = { entries ->
                                shareBulkNicknames(entries.map { it.styledText })
                            },
                            onClanTagChange = viewModel::updateClanTag,
                            onSmartSplitToggle = viewModel::toggleSmartSplit,
                            onCopyInvisibleSpace = ::copyInvisibleSpace,
                            onToggleGameFilter = viewModel::toggleGameFilter,
                            onSelectGame = viewModel::selectGameProfile,
                            onSelectVibe = viewModel::selectVibeFilter,
                            onShuffle = viewModel::shuffleVariants,
                            onToggleTheme = viewModel::toggleDarkTheme,
                            onCopyItem = { item -> copyNickname(item.styledText, item.presetTitle) },
                            onToggleFavorite = { item ->
                                viewModel.toggleFavorite(item.styledText, item.presetTitle)
                            },
                            onCustomizeItem = { item ->
                                viewModel.loadItemIntoStudio(item)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onExportCard = { item ->
                                openCardExporter(
                                    styledText = item.styledText,
                                    rawInput = uiState.inputText.ifBlank { "Stargazer" },
                                    styleTag = item.presetTitle,
                                    utf16Length = item.utf16Length,
                                    graphemeLength = item.graphemeLength
                                )
                            },
                            onShareItem = { item ->
                                shareNickname(item.styledText, item.presetTitle)
                            },
                            onDeleteCloudTemplate = viewModel::deleteCloudTemplate,
                            onRetryCloudSync = viewModel::retryCloudSync
                        )
                    }

                    composable(ROUTE_STUDIO) {
                        StudioScreen(
                            uiState = uiState,
                            recentlyCopiedText = recentlyCopiedText,
                            onInputChange = viewModel::updateInputText,
                            onSelectSuggestion = viewModel::selectSuggestionName,
                            onSubmitInput = viewModel::commitTypedInput,
                            onRandomBaseName = viewModel::pickRandomBaseName,
                            onRefreshSuggestions = viewModel::refreshSuggestionNames,
                            onClanTagChange = viewModel::updateClanTag,
                            onSmartSplitToggle = viewModel::toggleSmartSplit,
                            onCopyInvisibleSpace = ::copyInvisibleSpace,
                            onToggleGameFilter = viewModel::toggleGameFilter,
                            onSelectGame = viewModel::selectGameProfile,
                            onSanitizeStudio = viewModel::sanitizeStudioForGame,
                            onSelectFont = viewModel::selectStudioFont,
                            onSelectFrame = viewModel::selectStudioFrame,
                            onUpdateLeftFrame = viewModel::updateStudioLeftFrame,
                            onUpdateRightFrame = viewModel::updateStudioRightFrame,
                            onSelectFrameCategory = viewModel::selectFrameCategory,
                            onSelectDivider = viewModel::selectStudioDivider,
                            onSelectOverlay = viewModel::selectStudioOverlay,
                            onSelectDigitStyle = viewModel::selectDigitStyle,
                            onSelectCaseTransform = viewModel::selectCaseTransform,
                            onSelectPreviewMode = viewModel::selectPreviewMode,
                            onSetLetterOverride = viewModel::setLetterOverride,
                            onClearLetterOverrides = viewModel::clearLetterOverrides,
                            onAppendSymbolLeft = viewModel::appendSymbolToLeft,
                            onAppendSymbolRight = viewModel::appendSymbolToRight,
                            onRandomizeCombo = viewModel::randomizeStudioCombo,
                            onCopyPreview = {
                                copyNickname(
                                    uiState.studioPreview,
                                    "Studio: ${uiState.studioConfig.selectedFont.name}"
                                )
                            },
                            onSharePreview = {
                                shareNickname(
                                    uiState.studioPreview,
                                    "Studio: ${uiState.studioConfig.selectedFont.name}"
                                )
                            },
                            onExportCard = {
                                openCardExporter(
                                    styledText = uiState.studioPreview,
                                    rawInput = uiState.inputText.ifBlank { "Stargazer" },
                                    styleTag = "Studio: ${uiState.studioConfig.selectedFont.name}",
                                    utf16Length = uiState.studioCompatibility.utf16Length,
                                    graphemeLength = uiState.studioCompatibility.graphemeLength
                                )
                            },
                            onToggleFavoritePreview = {
                                viewModel.toggleFavorite(
                                    uiState.studioPreview,
                                    "Studio: ${uiState.studioConfig.selectedFont.name}"
                                )
                            },
                            onSaveCloudTemplate = { title, category ->
                                viewModel.saveStudioAsCloudTemplate(title, category) { result ->
                                    result.onSuccess {
                                        showSubtleCopiedFeedback("Template saved to Firebase catalog!")
                                    }.onFailure { err ->
                                        showSubtleCopiedFeedback(
                                            err.localizedMessage ?: "Failed to save template to Firebase"
                                        )
                                    }
                                }
                            }
                        )
                    }

                    composable(ROUTE_MUSE) {
                        val appContext = context.applicationContext as Application
                        val museViewModel: MuseViewModel = viewModel(
                            key = "muse_vm_$userUid",
                            factory = MuseViewModel.Factory(
                                application = appContext,
                                userUid = userUid,
                                cloudRepository = cloudRepository
                            )
                        )
                        val museState by museViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(museState.messages.size) {
                            val latest = museState.messages.lastOrNull()
                            if (latest != null && !latest.isFromUser && latest.suggestions.isNotEmpty()) {
                                viewModel.recordMuseSuggestions(latest.suggestions)
                            }
                        }
                        MuseScreen(
                            museState = museState,
                            favoriteTexts = uiState.favoriteTexts,
                            recentlyCopiedText = recentlyCopiedText,
                            gameFilterLabel = if (uiState.gameFilterEnabled) {
                                uiState.selectedGame.displayName
                            } else {
                                null
                            },
                            onOpenProviderSetup = museViewModel::openProviderSetup,
                            onCloseProviderSetup = museViewModel::closeProviderSetup,
                            onSaveProviderSetup = museViewModel::saveProviderSetup,
                            onDeleteProviderSecret = museViewModel::deleteStoredSecret,
                            onSendMessage = { text ->
                                museViewModel.sendMessage(
                                    userText = text,
                                    currentBaseName = uiState.inputText,
                                    clanTag = uiState.clanTag,
                                    smartSplit = uiState.smartSplitEnabled,
                                    gameFilterEnabled = uiState.gameFilterEnabled,
                                    selectedGame = uiState.selectedGame
                                )
                            },
                            onRetryLast = { failedPrompt ->
                                museViewModel.sendMessage(
                                    userText = failedPrompt,
                                    currentBaseName = uiState.inputText,
                                    clanTag = uiState.clanTag,
                                    smartSplit = uiState.smartSplitEnabled,
                                    gameFilterEnabled = uiState.gameFilterEnabled,
                                    selectedGame = uiState.selectedGame
                                )
                            },
                            onResetChat = museViewModel::resetConversation,
                            onCopyItem = { item -> copyNickname(item.styledText, item.presetTitle) },
                            onToggleFavorite = { item ->
                                viewModel.toggleFavorite(item.styledText, item.presetTitle)
                            },
                            onUseBaseName = { baseName ->
                                viewModel.updateInputText(baseName)
                                navigateTo(ROUTE_GENERATOR)
                            },
                            onOpenInStudio = { suggestion ->
                                viewModel.updateInputText(suggestion.baseName)
                                viewModel.loadItemIntoStudio(suggestion.styledItem)
                                navigateTo(ROUTE_STUDIO)
                            },
                            onShareItem = { item -> shareNickname(item.styledText, item.presetTitle) },
                            onOpenClipboardManager = { showClipboardOverlay = true },
                            onForgeTemplateClick = {
                                museViewModel.forgeNewTemplatePrompt(
                                    currentBaseName = uiState.inputText,
                                    clanTag = uiState.clanTag,
                                    smartSplit = uiState.smartSplitEnabled,
                                    gameFilterEnabled = uiState.gameFilterEnabled,
                                    selectedGame = uiState.selectedGame
                                )
                            },
                            onToggleAutoSubmitTemplates = museViewModel::toggleAutoSubmitTemplates,
                            onSubmitTemplateToCloud = museViewModel::submitTemplateToCloud,
                            onOpenTemplateInStudio = { item ->
                                viewModel.loadItemIntoStudio(item)
                                navigateTo(ROUTE_STUDIO)
                            }
                        )
                    }

                    composable(ROUTE_VAULT) {
                        VaultScreen(
                            uiState = uiState,
                            recentlyCopiedText = recentlyCopiedText,
                            onCopy = { saved -> copyNickname(saved.styledText, saved.styleTag) },
                            onShare = { saved -> shareNickname(saved.styledText, saved.styleTag) },
                            onRemoveFavorite = viewModel::removeFavorite,
                            onClearHistory = viewModel::clearHistory,
                            onCopySessionEntry = { entry -> copyNickname(entry.styledText, entry.styleTag) },
                            onRecallSessionEntry = { entry ->
                                viewModel.recallSessionEntry(entry)
                                navigateTo(ROUTE_GENERATOR)
                            },
                            onClearSessionHistory = viewModel::clearSessionHistory,
                            onBulkCopyNicknames = ::copyBulkNicknames,
                            onShareSessionEntry = { entry -> shareNickname(entry.styledText, entry.styleTag) },
                            onBulkShareNicknames = ::shareBulkNicknames,
                            onExportCard = { styledText, rawInput, styleTag ->
                                openCardExporter(
                                    styledText = styledText,
                                    rawInput = rawInput,
                                    styleTag = styleTag
                                )
                            },
                            userEmail = userEmail,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }

    cardExportRequest?.let { request ->
        CardExportDialog(
            request = request,
            isSaving = isSavingCard,
            errorMessage = cardExportError,
            onDismiss = {
                if (!isSavingCard) {
                    cardExportRequest = null
                    cardExportError = null
                }
            },
            onSaveToGallery = { theme, showBadges ->
                requestSaveCardToGallery(request, theme, showBadges)
            }
        )
    }

    if (showClipboardOverlay) {
        ClipboardManagerSheet(
            pinnedItems = uiState.pinnedClipboard,
            recentItems = uiState.history,
            pinnedTexts = uiState.pinnedClipboardTexts,
            recentlyCopiedText = recentlyCopiedText,
            onDismiss = { showClipboardOverlay = false },
            onCopyItem = { clip -> copyNickname(clip.styledText, clip.styleTag) },
            onTogglePin = { clip ->
                viewModel.togglePinnedClipboard(
                    styledText = clip.styledText,
                    rawInput = clip.rawInput,
                    styleTag = clip.styleTag
                )
            },
            onRemoveRecent = { clip -> viewModel.removeClipboardHistoryItem(clip.styledText) },
            onClearRecent = viewModel::clearHistory,
            onCopyAllPinned = {
                copyBulkNicknames(uiState.pinnedClipboard.map { it.styledText })
            },
            onGrabSystemClipboard = ::grabSystemClipboard,
            onExportCard = { clip ->
                showClipboardOverlay = false
                openCardExporter(
                    styledText = clip.styledText,
                    rawInput = clip.rawInput,
                    styleTag = clip.styleTag
                )
            },
            onShareItem = { clip -> shareNickname(clip.styledText, clip.styleTag) },
            onShareAllPinned = {
                shareBulkNicknames(uiState.pinnedClipboard.map { it.styledText })
            }
        )
    }
}

@Composable
private fun NavTabIcon(
    dest: NavDestination,
    selected: Boolean,
    vaultCount: Int
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest.route == ROUTE_VAULT && vaultCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(vaultCount.coerceAtMost(99).toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(dest.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(dest.labelRes))
    }
}

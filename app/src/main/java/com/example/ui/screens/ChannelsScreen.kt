package com.example.ui.screens

import android.util.Log
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.example.CrashDiagnostics
import com.example.R
import com.example.data.ChannelEntity
import com.example.ui.ChannelsScreenState
import com.example.ui.IptvViewModel
import com.example.ui.components.AppIcons
import com.example.ui.components.GoogleTvTopTabBar
import com.example.ui.components.LeanbackChannelCard
import com.example.ui.components.TopTab
import com.example.ui.components.TvAlertDialog
import com.example.ui.components.TvDialogPillButton
import com.example.ui.components.TvSideNavScaffold
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.OnFocusPillColor
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private const val LOG_TAG = "LiveIPTV"
private val ChannelCardShape = RoundedCornerShape(16.dp)

@Composable
fun ChannelsScreen(
    state: ChannelsScreenState,
    pagedChannels: LazyPagingItems<ChannelEntity>,
    showLogos: Boolean,
    isBusy: Boolean,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onBack: () -> Unit,
    showTopNav: Boolean = state.favoritesOnly,
    onNavigateHome: () -> Unit = onBack,
    onNavigateChannels: () -> Unit = {},
    onNavigateFavorites: () -> Unit = {},
    onNavigateRecordings: () -> Unit = {},
    onNavigateSettings: () -> Unit = {},
    onSearchChange: (String) -> Unit,
    onSelectGroup: (String?) -> Unit,
    onRetry: () -> Unit = { pagedChannels.retry() },
    onRefresh: () -> Unit,
    onOpenChannel: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onStartRecording: (ChannelEntity) -> Unit,
    updateBadgeTag: String? = null,
    onClickUpdateBadge: () -> Unit = onNavigateSettings
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var channelOptionsTarget by remember { mutableStateOf<ChannelEntity?>(null) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var focusedChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    var focusedIndex by remember { mutableIntStateOf(1) }
    var hasAutoFocusedGrid by remember { mutableStateOf(false) }

    val gridFirstFocusRequester = remember { FocusRequester() }
    val sidebarFocusRequester = remember { FocusRequester() }
    val topSearchFocusRequester = remember { FocusRequester() }

    val refreshState = pagedChannels.loadState.refresh
    val appendState = pagedChannels.loadState.append
    val itemCount = pagedChannels.itemCount

    DisposableEffect(state.favoritesOnly) {
        CrashDiagnostics.logChannelsStep(
            context = context,
            step = "ui_channels_enter favoritesOnly=${state.favoritesOnly} gridView=$isGridView showLogos=$showLogos",
            channelCount = state.totalCount,
            groupCount = state.groups.size
        )
        onDispose {
            CrashDiagnostics.markChannelsTraceAborted(context, "screen_disposed")
        }
    }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    LaunchedEffect(refreshState, itemCount, state.groups.size, state.totalCount) {
        when (refreshState) {
            is LoadState.Loading -> {
                CrashDiagnostics.logChannelsStep(
                    context = context,
                    step = "ui_paging_refresh_loading",
                    channelCount = itemCount,
                    groupCount = state.groups.size
                )
            }
            is LoadState.Error -> {
                Log.e(LOG_TAG, "Channels paging refresh error", refreshState.error)
                CrashDiagnostics.logChannelsStep(
                    context = context,
                    step = "ui_paging_refresh_error",
                    channelCount = itemCount,
                    groupCount = state.groups.size,
                    error = refreshState.error,
                    isFailure = true
                )
            }
            is LoadState.NotLoading -> {
                CrashDiagnostics.logChannelsStep(
                    context = context,
                    step = "ui_paging_refresh_not_loading endReached=${refreshState.endOfPaginationReached}",
                    channelCount = itemCount,
                    groupCount = state.groups.size
                )
                if (refreshState.endOfPaginationReached || itemCount > 0) {
                    // Wait two rendered frames so layout/draw crashes inside the grid stay caught by trace.txt.
                    withFrameNanos { }
                    withFrameNanos { }
                    CrashDiagnostics.markChannelsTraceDone(
                        context = context,
                        channelCount = state.totalCount.coerceAtLeast(itemCount),
                        groupCount = state.groups.size
                    )
                }
            }
        }
    }

    LaunchedEffect(state.errorMessage) {
        if (state.errorMessage != null) {
            CrashDiagnostics.logChannelsStep(
                context = context,
                step = "ui_state_error_message msg=${state.errorMessage}",
                channelCount = state.filteredCount,
                groupCount = state.groups.size,
                isFailure = true
            )
        }
    }

    LaunchedEffect(appendState) {
        if (appendState is LoadState.Error) {
            Log.e(LOG_TAG, "Channels paging append error", appendState.error)
            CrashDiagnostics.logChannelsStep(
                context = context,
                step = "ui_paging_append_error",
                channelCount = itemCount,
                groupCount = state.groups.size,
                error = appendState.error,
                isFailure = true
            )
        }
    }

    val firstSnapshotChannel = if (itemCount > 0) pagedChannels.peek(0) else null
    LaunchedEffect(firstSnapshotChannel?.id, itemCount) {
        if (focusedChannel == null && firstSnapshotChannel != null) {
            focusedChannel = firstSnapshotChannel
            focusedIndex = 1
        }
        if (itemCount > 0 && !hasAutoFocusedGrid) {
            hasAutoFocusedGrid = true
            delay(50L)
            runCatching { gridFirstFocusRequester.requestFocus() }
        }
    }

    val combinedErrorMessage = state.errorMessage
        ?: (refreshState as? LoadState.Error)?.error?.localizedMessage
        ?: if (refreshState is LoadState.Error) "" else null

    val bgTop = CinemaBackgroundTop
    val bgBottom = CinemaBackground
    val bgBrush = remember(bgTop, bgBottom) { Brush.verticalGradient(colors = listOf(bgTop, bgBottom)) }

    Scaffold(
        containerColor = bgBottom,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        val mainContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1360.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 32.dp, top = 16.dp, bottom = 14.dp)
                ) {
                    // Leanback Header Bar (compact, remote-clean)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!showTopNav) {
                            val palette = LocalAppColors.current
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(palette.surface.copy(alpha = if (palette.isDark) 0.72f else 0.92f))
                                    .border(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.22f else 0.70f), CircleShape)
                                    .testTag("channels_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (state.favoritesOnly) {
                                        stringResource(R.string.nav_favorites)
                                    } else {
                                        state.playlist?.name ?: stringResource(R.string.all_groups)
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = LocalAppColors.current.broadcastBlue.copy(
                                        alpha = if (LocalAppColors.current.isDark) 0.18f else 0.12f
                                    )
                                ) {
                                    Text(
                                        text = if (state.filteredCount == state.totalCount) {
                                            "${state.totalCount}"
                                        } else {
                                            "${state.filteredCount}/${state.totalCount}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = LocalAppColors.current.broadcastBlue,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (state.searchQuery.isNotBlank()) {
                                    stringResource(R.string.channels_search_active, state.searchQuery)
                                } else if (state.favoritesOnly) {
                                    stringResource(R.string.channels_fav_subtitle)
                                } else {
                                    stringResource(R.string.channels_unified_subtitle)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (state.searchQuery.isNotBlank()) {
                            Surface(
                                onClick = { onSearchChange("") },
                                shape = RoundedCornerShape(999.dp),
                                color = LocalAppColors.current.surface.copy(alpha = if (LocalAppColors.current.isDark) 0.78f else 0.94f),
                                border = BorderStroke(1.dp, BroadcastBlue.copy(alpha = 0.65f)),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = BroadcastBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = state.searchQuery,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        LeanbackHeaderPillButton(
                            icon = Icons.Rounded.Search,
                            label = stringResource(R.string.action_search),
                            testTag = "channel_search_trigger",
                            modifier = Modifier
                                .focusRequester(topSearchFocusRequester)
                                .focusProperties { down = gridFirstFocusRequester },
                            onClick = { showSearchDialog = true }
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        val headerPalette = LocalAppColors.current
                        IconButton(
                            onClick = { isGridView = !isGridView },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(headerPalette.surface.copy(alpha = if (headerPalette.isDark) 0.72f else 0.92f))
                                .border(1.dp, headerPalette.glassBorder.copy(alpha = if (headerPalette.isDark) 0.22f else 0.70f), CircleShape)
                                .focusProperties { down = gridFirstFocusRequester }
                                .testTag("toggle_channels_layout_button")
                        ) {
                            Icon(
                                imageVector = if (isGridView) AppIcons.ViewList else AppIcons.GridView,
                                contentDescription = if (isGridView) "Affichage en liste" else "Affichage en grille Leanback",
                                tint = BroadcastBlue
                            )
                        }

                        if (!state.favoritesOnly) {
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = onRefresh,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(headerPalette.surface.copy(alpha = if (headerPalette.isDark) 0.72f else 0.92f))
                                    .border(1.dp, headerPalette.glassBorder.copy(alpha = if (headerPalette.isDark) 0.22f else 0.70f), CircleShape)
                                    .focusProperties { down = gridFirstFocusRequester }
                                    .testTag("refresh_channels_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.refresh_button),
                                    tint = BroadcastBlue
                                )
                            }
                        }
                    }

                    if (isBusy || (refreshState is LoadState.Loading && itemCount > 0)) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp)),
                            color = BroadcastBlue
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isCompactLayout = maxWidth < 640.dp
                        val useTwoPane = !state.favoritesOnly && maxWidth >= 680.dp
                        val showSpotlight = !isCompactLayout && isGridView && itemCount > 0 && combinedErrorMessage == null

                        if (state.favoritesOnly) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (showSpotlight) {
                                    LeanbackSpotlightBanner(
                                        channelNumber = focusedIndex,
                                        channel = focusedChannel ?: firstSnapshotChannel,
                                        showLogos = showLogos
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                                PagedChannelsBody(
                                    pagedChannels = pagedChannels,
                                    errorMessage = combinedErrorMessage,
                                    showLogos = showLogos,
                                    isGridView = isGridView,
                                    isCompact = isCompactLayout,
                                    emptyMessage = "Aucune chaîne en favori.",
                                    firstFocusRequester = gridFirstFocusRequester,
                                    leftFocusRequester = null,
                                    upFocusRequester = topSearchFocusRequester,
                                    onRetry = onRetry,
                                    onChannelFocused = { idx, ch ->
                                        focusedIndex = idx
                                        focusedChannel = ch
                                    },
                                    onOpenChannel = onOpenChannel,
                                    onLongClickChannel = { channelOptionsTarget = it },
                                    onQuickFavorite = onToggleFavorite,
                                    onQuickRecord = onStartRecording
                                )
                            }
                        } else if (useTwoPane) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                // Left Leanback Category Rail
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    modifier = Modifier
                                        .width(228.dp)
                                        .fillMaxHeight()
                                        .padding(end = 18.dp)
                                        .focusGroup()
                                ) {
                                    item(key = "grp_all_root") {
                                        GroupSidebarItem(
                                            name = stringResource(R.string.all_groups),
                                            count = state.totalCount,
                                            selected = state.selectedGroup == null,
                                            modifier = Modifier
                                                .focusRequester(sidebarFocusRequester)
                                                .focusProperties { right = gridFirstFocusRequester },
                                            onClick = { onSelectGroup(null) }
                                        )
                                    }
                                    items(
                                        items = state.groups,
                                        key = { grp ->
                                            if (grp.isFavoritesCategory) "fav_cat" else "grp_${grp.name}"
                                        }
                                    ) { grp ->
                                        val filterKey = if (grp.isFavoritesCategory) IptvViewModel.GROUP_FAVORITES else grp.name
                                        GroupSidebarItem(
                                            name = grp.name,
                                            count = grp.count,
                                            selected = state.selectedGroup == filterKey,
                                            modifier = Modifier.focusProperties { right = gridFirstFocusRequester },
                                            onClick = { onSelectGroup(filterKey) }
                                        )
                                    }
                                }

                                // Right Leanback Spotlight + Paged Grid
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    if (showSpotlight) {
                                        LeanbackSpotlightBanner(
                                            channelNumber = focusedIndex,
                                            channel = focusedChannel ?: firstSnapshotChannel,
                                            showLogos = showLogos
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                    }
                                    PagedChannelsBody(
                                        pagedChannels = pagedChannels,
                                        errorMessage = combinedErrorMessage,
                                        showLogos = showLogos,
                                        isGridView = isGridView,
                                        isCompact = false,
                                        emptyMessage = "Aucune chaîne ne correspond à votre recherche.",
                                        firstFocusRequester = gridFirstFocusRequester,
                                        leftFocusRequester = sidebarFocusRequester,
                                        upFocusRequester = topSearchFocusRequester,
                                        onRetry = onRetry,
                                        onChannelFocused = { idx, ch ->
                                            focusedIndex = idx
                                            focusedChannel = ch
                                        },
                                        onOpenChannel = onOpenChannel,
                                        onLongClickChannel = { channelOptionsTarget = it },
                                        onQuickFavorite = onToggleFavorite,
                                        onQuickRecord = onStartRecording
                                    )
                                }
                            }
                        } else {
                            // Compact Phone / Narrow Window Layout
                            Column(modifier = Modifier.fillMaxSize()) {
                                val allCountLabel = stringResource(R.string.player_all_count, state.totalCount)
                                val tabEntries = remember(state.groups, state.totalCount, allCountLabel) {
                                    buildList {
                                        add(null to allCountLabel)
                                        state.groups.forEach { grp ->
                                            val key = if (grp.isFavoritesCategory) IptvViewModel.GROUP_FAVORITES else grp.name
                                            add(key to "${grp.name} (${grp.count})")
                                        }
                                    }
                                }
                                val selectedTabIdx = remember(tabEntries, state.selectedGroup) {
                                    tabEntries.indexOfFirst { it.first == state.selectedGroup }.coerceAtLeast(0)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    GoogleTvTopTabBar(
                                        tabs = tabEntries.map { it.second },
                                        selectedIndex = selectedTabIdx,
                                        onSelectTab = { idx ->
                                            tabEntries.getOrNull(idx)?.let { onSelectGroup(it.first) }
                                        },
                                        testTagPrefix = "channels_group_tab"
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                PagedChannelsBody(
                                    pagedChannels = pagedChannels,
                                    errorMessage = combinedErrorMessage,
                                    showLogos = showLogos,
                                    isGridView = isGridView,
                                    isCompact = isCompactLayout,
                                    emptyMessage = "Aucune chaîne ne correspond à votre recherche.",
                                    firstFocusRequester = gridFirstFocusRequester,
                                    leftFocusRequester = null,
                                    upFocusRequester = topSearchFocusRequester,
                                    onRetry = onRetry,
                                    onChannelFocused = { idx, ch ->
                                        focusedIndex = idx
                                        focusedChannel = ch
                                    },
                                    onOpenChannel = onOpenChannel,
                                    onLongClickChannel = { channelOptionsTarget = it },
                                    onQuickFavorite = onToggleFavorite,
                                    onQuickRecord = onStartRecording
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showTopNav) {
            TvSideNavScaffold(
                activeTab = if (state.favoritesOnly) TopTab.FAVORITES else TopTab.CHANNELS,
                onNavigateHome = onNavigateHome,
                onNavigateChannels = onNavigateChannels,
                onNavigateFavorites = onNavigateFavorites,
                onNavigateRecordings = onNavigateRecordings,
                onNavigateSettings = onNavigateSettings,
                updateBadgeTag = updateBadgeTag,
                onClickUpdateBadge = onClickUpdateBadge,
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBrush)
                    .padding(innerPadding)
            ) {
                mainContent()
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBrush)
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                mainContent()
            }
        }
    }

    if (showSearchDialog) {
        var draftQuery by remember(state.searchQuery) { mutableStateOf(state.searchQuery) }
        val searchFieldFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            delay(50L)
            runCatching { searchFieldFocus.requestFocus() }
        }
        TvAlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = stringResource(R.string.search_channel_hint),
            content = {
                OutlinedTextField(
                    value = draftQuery,
                    onValueChange = {
                        draftQuery = it
                        onSearchChange(it)
                    },
                    placeholder = { Text(stringResource(R.string.search_channel_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (draftQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    draftQuery = ""
                                    onSearchChange("")
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_clear)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { showSearchDialog = false }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFieldFocus)
                        .testTag("channel_search_input")
                )
            },
            confirmButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.player_show_count, state.filteredCount),
                    isPrimary = true,
                    onClick = { showSearchDialog = false }
                )
            },
            dismissButton = if (draftQuery.isNotEmpty()) {
                {
                    TvDialogPillButton(
                        label = stringResource(R.string.action_reset),
                        onClick = {
                            onSearchChange("")
                            showSearchDialog = false
                        }
                    )
                }
            } else null
        )
    }

    channelOptionsTarget?.let { target ->
        TvAlertDialog(
            onDismissRequest = { channelOptionsTarget = null },
            title = target.name,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            channelOptionsTarget = null
                            onOpenChannel(target)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = CinemaSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = BroadcastBlue
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = stringResource(R.string.action_play_fullscreen), color = TextPrimary)
                        }
                    }

                    Surface(
                        onClick = {
                            channelOptionsTarget = null
                            onToggleFavorite(target)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = CinemaSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                imageVector = if (target.isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
                                contentDescription = null,
                                tint = FavoriteGold
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(
                                    if (target.isFavorite) R.string.action_remove_favorite
                                    else R.string.action_add_favorite
                                ),
                                color = TextPrimary
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            channelOptionsTarget = null
                            onStartRecording(target)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = CinemaSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.FiberManualRecord,
                                contentDescription = null,
                                tint = RecordingRed
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.overlay_rec),
                                color = TextPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TvDialogPillButton(
                    label = stringResource(R.string.action_cancel),
                    onClick = { channelOptionsTarget = null }
                )
            }
        )
    }
}

@Composable
private fun LeanbackHeaderPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val palette = LocalAppColors.current
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.045f else 1f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
        label = "header_pill_scale"
    )
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(1.5.dp, palette.focusBorder) }
    val unfocusedBorder = remember(palette.glassBorder, palette.isDark) {
        BorderStroke(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.22f else 0.72f))
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (isFocused) {
            palette.focusBorder
        } else {
            palette.surface.copy(alpha = if (palette.isDark) 0.72f else 0.92f)
        },
        border = if (isFocused) focusedBorder else unfocusedBorder,
        shadowElevation = if (isFocused) 12.dp else if (palette.isDark) 4.dp else 2.dp,
        modifier = modifier
            .height(48.dp)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isFocused) OnFocusPillColor else BroadcastBlue,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isFocused) OnFocusPillColor else TextPrimary
            )
        }
    }
}

@Composable
private fun LeanbackSpotlightBanner(
    channelNumber: Int,
    channel: ChannelEntity?,
    showLogos: Boolean
) {
    if (channel == null) return
    val palette = LocalAppColors.current
    val spotlightBrush = remember(palette.heroStart, palette.heroEnd) {
        Brush.horizontalGradient(
            0.0f to palette.heroStart.copy(alpha = 0.96f),
            0.62f to palette.heroEnd.copy(alpha = 0.92f),
            1.0f to palette.heroGlow.copy(alpha = 0.28f)
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f),
                    palette.broadcastBlue.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(spotlightBrush)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp, 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x88080F1D))
            ) {
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel.logoUrl else null,
                    channelName = if (showLogos) channel.name else null,
                    channelGroup = if (showLogos) channel.groupTitle else null,
                    tvgId = if (showLogos) channel.tvgId else null,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x2834D399)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color(0xFF34D399), CircleShape)
                            )
                            Text(
                                text = "CH %02d  •  %s".format(channelNumber, channel.groupTitle.uppercase()),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF34D399),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (channel.isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favori",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpotlightKeyHint(key = "OK", action = "Lire")
                    SpotlightKeyHint(key = "Menu", action = "Options")
                    SpotlightKeyHint(key = "Jaune", action = "Favori")
                }
            }
        }
    }
}

@Composable
private fun SpotlightKeyHint(key: String, action: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(5.dp),
            color = Color(0x2EFFFFFF)
        ) {
            Text(
                text = key,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
        Text(
            text = action,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCAD6EA)
        )
    }
}

@Composable
private fun GroupSidebarItem(
    name: String,
    count: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalAppColors.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
        label = "group_pill_scale"
    )

    val bg = when {
        isFocused -> palette.focusBorder
        selected -> palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
        else -> palette.surface.copy(alpha = if (palette.isDark) 0.56f else 0.88f)
    }
    val textColor = when {
        isFocused -> palette.onFocusPill
        selected -> if (palette.isDark) Color.White else palette.broadcastBlue
        else -> palette.textPrimary.copy(alpha = 0.90f)
    }
    val countBg = when {
        isFocused -> palette.onFocusPill.copy(alpha = 0.12f)
        selected -> palette.broadcastBlue.copy(alpha = if (palette.isDark) 0.28f else 0.18f)
        else -> if (palette.isDark) Color.White.copy(alpha = 0.08f) else palette.surfaceVariant
    }
    val countColor = when {
        isFocused -> palette.onFocusPill
        selected -> palette.broadcastBlue
        else -> palette.textSecondary
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = when {
            isFocused -> BorderStroke(1.5.dp, palette.focusBorder)
            selected -> BorderStroke(1.dp, palette.broadcastBlue.copy(alpha = 0.50f))
            else -> BorderStroke(1.dp, palette.glassBorder.copy(alpha = if (palette.isDark) 0.16f else 0.65f))
        },
        shadowElevation = if (isFocused) 10.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isFocused) palette.onFocusPill else palette.broadcastBlue)
                )
                Spacer(modifier = Modifier.width(9.dp))
            }
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = countBg
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = countColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun PagedChannelsBody(
    pagedChannels: LazyPagingItems<ChannelEntity>,
    errorMessage: String?,
    showLogos: Boolean,
    isGridView: Boolean,
    isCompact: Boolean,
    emptyMessage: String,
    firstFocusRequester: FocusRequester,
    leftFocusRequester: FocusRequester?,
    upFocusRequester: FocusRequester?,
    onRetry: () -> Unit,
    onChannelFocused: (Int, ChannelEntity) -> Unit,
    onOpenChannel: (ChannelEntity) -> Unit,
    onLongClickChannel: (ChannelEntity) -> Unit,
    onQuickFavorite: (ChannelEntity) -> Unit,
    onQuickRecord: (ChannelEntity) -> Unit
) {
    val refreshState = pagedChannels.loadState.refresh
    val appendState = pagedChannels.loadState.append
    val itemCount = pagedChannels.itemCount

    if (errorMessage != null && itemCount == 0) {
        ChannelsErrorState(
            detail = errorMessage,
            firstFocusRequester = firstFocusRequester,
            onRetry = onRetry
        )
        return
    }

    if (refreshState is LoadState.Loading && itemCount == 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = BroadcastBlue)
        }
        return
    }

    if (itemCount == 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = AppIcons.Tv,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(46.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary
                )
            }
        }
        return
    }

    if (isGridView) {
        val gridState = rememberLazyGridState()
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columnCount = if (isCompact) {
                2
            } else {
                (maxWidth / 192.dp).toInt().coerceIn(2, 5)
            }

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .focusGroup()
                    .testTag("leanback_channels_grid")
            ) {
                items(
                    count = pagedChannels.itemCount,
                    key = pagedChannels.itemKey { "grid_ch_${it.id}" },
                    contentType = pagedChannels.itemContentType { "channel" }
                ) { index ->
                    val channel = pagedChannels[index] ?: return@items
                    val isFirstRow = index < columnCount
                    val isFirstCol = index % columnCount == 0

                    LeanbackChannelCard(
                        channelNumber = index + 1,
                        channel = channel,
                        showLogos = showLogos,
                        modifier = Modifier
                            .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                            .focusProperties {
                                if (isFirstCol && leftFocusRequester != null) {
                                    left = leftFocusRequester
                                }
                                if (isFirstRow && upFocusRequester != null) {
                                    up = upFocusRequester
                                }
                            },
                        onFocused = { onChannelFocused(index + 1, channel) },
                        onClick = { onOpenChannel(channel) },
                        onLongClick = { onLongClickChannel(channel) },
                        onQuickFavorite = { onQuickFavorite(channel) },
                        onQuickRecord = { onQuickRecord(channel) }
                    )
                }

                when (appendState) {
                    is LoadState.Loading -> {
                        item(key = "grid_append_loading", span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = BroadcastBlue,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp
                                )
                            }
                        }
                    }
                    is LoadState.Error -> {
                        item(key = "grid_append_error", span = { GridItemSpan(maxLineSpan) }) {
                            ChannelsAppendRetryRow(onRetry = { pagedChannels.retry() })
                        }
                    }
                    else -> Unit
                }
            }
        }
    } else {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusGroup()
        ) {
            items(
                count = pagedChannels.itemCount,
                key = pagedChannels.itemKey { "list_ch_${it.id}" },
                contentType = pagedChannels.itemContentType { "channel" }
            ) { index ->
                val channel = pagedChannels[index] ?: return@items
                ChannelRowCard(
                    index = index + 1,
                    channel = channel,
                    showLogos = showLogos,
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                        .focusProperties {
                            if (leftFocusRequester != null) left = leftFocusRequester
                            if (index == 0 && upFocusRequester != null) up = upFocusRequester
                        },
                    onFocused = { onChannelFocused(index + 1, channel) },
                    onClick = { onOpenChannel(channel) },
                    onLongClick = { onLongClickChannel(channel) }
                )
            }

            when (appendState) {
                is LoadState.Loading -> {
                    item(key = "list_append_loading") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = BroadcastBlue,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    }
                }
                is LoadState.Error -> {
                    item(key = "list_append_error") {
                        ChannelsAppendRetryRow(onRetry = { pagedChannels.retry() })
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun ChannelsErrorState(
    detail: String,
    firstFocusRequester: FocusRequester,
    onRetry: () -> Unit
) {
    val palette = LocalAppColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("channels_error_state")
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surface.copy(alpha = if (palette.isDark) 0.90f else 0.96f),
            border = BorderStroke(1.dp, palette.outlineSubtle),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                Icon(
                    imageVector = AppIcons.WarningAmber,
                    contentDescription = null,
                    tint = palette.recordingRed,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = stringResource(R.string.channels_load_error),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TvDialogPillButton(
                    label = stringResource(R.string.action_retry),
                    isPrimary = true,
                    testTag = "channels_retry_button",
                    modifier = Modifier.focusRequester(firstFocusRequester),
                    onClick = onRetry
                )
            }
        }
    }
}

@Composable
private fun ChannelsAppendRetryRow(
    onRetry: () -> Unit
) {
    val palette = LocalAppColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.channels_load_error),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        TvDialogPillButton(
            label = stringResource(R.string.action_retry),
            isPrimary = false,
            testTag = "channels_append_retry_button",
            onClick = onRetry
        )
    }
}

@Composable
private fun ChannelRowCard(
    index: Int,
    channel: ChannelEntity,
    showLogos: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val palette = LocalAppColors.current
    val focusedBorder = remember(palette.focusBorder) { BorderStroke(2.5.dp, palette.focusBorder) }
    val unfocusedBorder = remember(palette.outlineSubtle) { BorderStroke(1.dp, palette.outlineSubtle) }

    Surface(
        onClick = onClick,
        shape = ChannelCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) focusedBorder else unfocusedBorder,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .testTag("channel_card_${channel.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelThumbBox(
                logoUrl = if (showLogos) channel.logoUrl else null,
                channelName = if (showLogos) channel.name else null,
                channelGroup = if (showLogos) channel.groupTitle else null,
                tvgId = if (showLogos) channel.tvgId else null,
                modifier = Modifier.size(76.dp, 46.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$index. ${channel.name}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = channel.groupTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (channel.isFavorite) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Favori",
                    tint = FavoriteGold,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(22.dp)
                )
            }

            IconButton(
                onClick = onLongClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options pour ${channel.name}",
                    tint = TextSecondary
                )
            }
        }
    }
}

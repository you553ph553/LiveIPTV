package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChannelEntity
import com.example.ui.ChannelsScreenState
import com.example.ui.IptvViewModel
import com.example.ui.components.TopNavBar
import com.example.ui.components.TopTab
import com.example.ui.theme.BroadcastBlue
import com.example.ui.theme.BroadcastBlueDeep
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceElevated
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val ChannelsBgBrush = Brush.verticalGradient(colors = listOf(CinemaBackgroundTop, CinemaBackground))
private val SpotlightBrush = Brush.horizontalGradient(colors = listOf(BroadcastBlueDeep, CinemaSurface))
private val ChannelCardShape = RoundedCornerShape(16.dp)
private val FocusedChannelBorder = BorderStroke(2.5.dp, Color.White)
private val UnfocusedChannelBorder = BorderStroke(1.dp, Color(0xFF232938))
private val NumberBadgeBg = Color(0xCC07090D)

@Composable
fun ChannelsScreen(
    state: ChannelsScreenState,
    showLogos: Boolean,
    isBusy: Boolean,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onBack: () -> Unit,
    onNavigateHome: () -> Unit = onBack,
    onNavigateMultiView: () -> Unit = {},
    onNavigateRecordings: () -> Unit = {},
    onNavigateSettings: () -> Unit = {},
    onSearchChange: (String) -> Unit,
    onSelectGroup: (String?) -> Unit,
    onRefresh: () -> Unit,
    onOpenChannel: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onStartRecording: (ChannelEntity) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var channelOptionsTarget by remember { mutableStateOf<ChannelEntity?>(null) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var focusedChannel by remember { mutableStateOf<ChannelEntity?>(null) }
    val gridFirstFocusRequester = remember { FocusRequester() }
    val sidebarFocusRequester = remember { FocusRequester() }

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    LaunchedEffect(state.channels) {
        val currentFocused = focusedChannel
        if (currentFocused == null || state.channels.none { it.id == currentFocused.id }) {
            focusedChannel = state.channels.firstOrNull()
        }
    }

    Scaffold(
        containerColor = CinemaBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ChannelsBgBrush)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1280.dp)
            ) {
                if (state.favoritesOnly) {
                    TopNavBar(
                        activeTab = TopTab.FAVORITES,
                        onNavigateHome = onNavigateHome,
                        onNavigateFavorites = {},
                        onNavigateMultiView = onNavigateMultiView,
                        onNavigateRecordings = onNavigateRecordings,
                        onNavigateSettings = onNavigateSettings
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = if (state.favoritesOnly) 4.dp else 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!state.favoritesOnly) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("channels_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.favoritesOnly) {
                                    stringResource(R.string.nav_favorites)
                                } else {
                                    state.playlist?.name ?: "Chaînes"
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val countText = if (state.channels.size == state.totalCount) {
                                "${state.channels.size} chaînes"
                            } else {
                                "${state.channels.size} sur ${state.totalCount} chaînes"
                            }
                            Text(
                                text = "$countText • OK : lire  •  Appui long : options",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { isGridView = !isGridView },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_channels_layout_button")
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = if (isGridView) "Affichage en liste" else "Affichage en grille Leanback",
                                tint = BroadcastBlue
                            )
                        }

                        if (!state.favoritesOnly) {
                            IconButton(
                                onClick = onRefresh,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .size(48.dp)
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

                    if (isBusy) {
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
                        val isCompactLayout = maxWidth < 560.dp
                        val useTwoPane = !state.favoritesOnly && maxWidth >= 680.dp
                        val showSpotlight = maxWidth >= 680.dp && isGridView && state.channels.isNotEmpty()

                        if (state.favoritesOnly) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (showSpotlight) {
                                    LeanbackSpotlightHeader(
                                        channel = focusedChannel ?: state.channels.firstOrNull(),
                                        showLogos = showLogos,
                                        onPlay = { ch -> onOpenChannel(ch) },
                                        onOptions = { ch -> channelOptionsTarget = ch }
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                                SearchChannelField(
                                    query = state.searchQuery,
                                    onQueryChange = onSearchChange,
                                    onSearchDone = { keyboardController?.hide() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                ChannelsBody(
                                    channels = state.channels,
                                    showLogos = showLogos,
                                    isGridView = isGridView,
                                    isCompact = isCompactLayout,
                                    emptyMessage = "Aucune chaîne en favori.",
                                    firstFocusRequester = gridFirstFocusRequester,
                                    leftFocusRequester = null,
                                    onChannelFocused = { focusedChannel = it },
                                    onOpenChannel = onOpenChannel,
                                    onLongClickChannel = { channelOptionsTarget = it }
                                )
                            }
                        } else if (useTwoPane) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    modifier = Modifier
                                        .width(232.dp)
                                        .fillMaxHeight()
                                        .padding(end = 18.dp)
                                        .focusGroup()
                                ) {
                                    item(key = "grp_all") {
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
                                    items(state.groups, key = {
                                        if (it.isFavoritesCategory) IptvViewModel.GROUP_FAVORITES else it.name
                                    }) { grp ->
                                        val key = if (grp.isFavoritesCategory) IptvViewModel.GROUP_FAVORITES else grp.name
                                        GroupSidebarItem(
                                            name = grp.name,
                                            count = grp.count,
                                            selected = state.selectedGroup == key,
                                            modifier = Modifier.focusProperties { right = gridFirstFocusRequester },
                                            onClick = { onSelectGroup(key) }
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    if (showSpotlight) {
                                        LeanbackSpotlightHeader(
                                            channel = focusedChannel ?: state.channels.firstOrNull(),
                                            showLogos = showLogos,
                                            onPlay = { ch -> onOpenChannel(ch) },
                                            onOptions = { ch -> channelOptionsTarget = ch }
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                    }
                                    SearchChannelField(
                                        query = state.searchQuery,
                                        onQueryChange = onSearchChange,
                                        onSearchDone = { keyboardController?.hide() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ChannelsBody(
                                        channels = state.channels,
                                        showLogos = showLogos,
                                        isGridView = isGridView,
                                        isCompact = false,
                                        emptyMessage = "Aucune chaîne ne correspond à votre recherche.",
                                        firstFocusRequester = gridFirstFocusRequester,
                                        leftFocusRequester = sidebarFocusRequester,
                                        onChannelFocused = { focusedChannel = it },
                                        onOpenChannel = onOpenChannel,
                                        onLongClickChannel = { channelOptionsTarget = it }
                                    )
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                SearchChannelField(
                                    query = state.searchQuery,
                                    onQueryChange = onSearchChange,
                                    onSearchDone = { keyboardController?.hide() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = state.selectedGroup == null,
                                        onClick = { onSelectGroup(null) },
                                        label = { Text("${stringResource(R.string.all_groups)} (${state.totalCount})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CinemaSurfaceElevated,
                                            selectedLabelColor = BroadcastBlue
                                        )
                                    )
                                    state.groups.forEach { grp ->
                                        val key = if (grp.isFavoritesCategory) IptvViewModel.GROUP_FAVORITES else grp.name
                                        FilterChip(
                                            selected = state.selectedGroup == key,
                                            onClick = { onSelectGroup(key) },
                                            label = { Text("${grp.name} (${grp.count})") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CinemaSurfaceElevated,
                                                selectedLabelColor = BroadcastBlue
                                            )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                ChannelsBody(
                                    channels = state.channels,
                                    showLogos = showLogos,
                                    isGridView = isGridView,
                                    isCompact = isCompactLayout,
                                    emptyMessage = "Aucune chaîne ne correspond à votre recherche.",
                                    firstFocusRequester = gridFirstFocusRequester,
                                    leftFocusRequester = null,
                                    onChannelFocused = { focusedChannel = it },
                                    onOpenChannel = onOpenChannel,
                                    onLongClickChannel = { channelOptionsTarget = it }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    channelOptionsTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { channelOptionsTarget = null },
            title = {
                Text(
                    text = target.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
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
                            Text(text = "Lire", color = TextPrimary)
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
                                imageVector = if (target.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = null,
                                tint = FavoriteGold
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (target.isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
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
                                imageVector = Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                tint = RecordingRed
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Enregistrer",
                                color = TextPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { channelOptionsTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun LeanbackSpotlightHeader(
    channel: ChannelEntity?,
    showLogos: Boolean,
    onPlay: (ChannelEntity) -> Unit,
    onOptions: (ChannelEntity) -> Unit
) {
    if (channel == null) return
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CinemaSurface,
        border = UnfocusedChannelBorder,
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(SpotlightBrush)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelThumbBox(
                logoUrl = if (showLogos) channel.logoUrl else null,
                modifier = Modifier.size(104.dp, 64.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(LiveEmerald, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = channel.groupTitle.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LiveEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Flèches : parcourir la grille  •  Gauche : catégories  •  OK : lire",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB8C0CC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Surface(
                onClick = { onPlay(channel) },
                shape = RoundedCornerShape(12.dp),
                color = BroadcastBlue,
                modifier = Modifier.height(44.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF07090D),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Regarder",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF07090D)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = { onOptions(channel) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options pour ${channel.name}",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun SearchChannelField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.search_channel_hint)) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Effacer")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearchDone() }),
        modifier = modifier.testTag("channel_search_input")
    )
}

@Composable
private fun GroupSidebarItem(
    name: String,
    count: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = when {
        isFocused -> TextPrimary
        selected -> CinemaSurfaceElevated
        else -> CinemaSurface
    }
    val textColor = if (isFocused) Color(0xFF07090D) else TextPrimary
    val countColor = if (isFocused) Color(0xFF3C4043) else TextSecondary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = if (isFocused) BorderStroke(2.dp, Color.White) else null,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Normal,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = countColor
            )
        }
    }
}

@Composable
private fun ChannelsBody(
    channels: List<ChannelEntity>,
    showLogos: Boolean,
    isGridView: Boolean,
    isCompact: Boolean,
    emptyMessage: String,
    firstFocusRequester: FocusRequester,
    leftFocusRequester: FocusRequester?,
    onChannelFocused: (ChannelEntity) -> Unit,
    onOpenChannel: (ChannelEntity) -> Unit,
    onLongClickChannel: (ChannelEntity) -> Unit
) {
    if (channels.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Tv,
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
        val columns = if (isCompact) {
            GridCells.Fixed(2)
        } else {
            GridCells.Adaptive(minSize = 182.dp)
        }

        LazyVerticalGrid(
            state = gridState,
            columns = columns,
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusGroup()
                .testTag("leanback_channels_grid")
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, channel ->
                LeanbackChannelGridCard(
                    index = index + 1,
                    channel = channel,
                    showLogos = showLogos,
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                        .then(
                            if (leftFocusRequester != null && index == 0) {
                                Modifier.focusProperties { left = leftFocusRequester }
                            } else {
                                Modifier
                            }
                        ),
                    onFocused = { onChannelFocused(channel) },
                    onClick = { onOpenChannel(channel) },
                    onLongClick = { onLongClickChannel(channel) }
                )
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusGroup()
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, channel ->
                ChannelRowCard(
                    index = index + 1,
                    channel = channel,
                    showLogos = showLogos,
                    modifier = if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier,
                    onFocused = { onChannelFocused(channel) },
                    onClick = { onOpenChannel(channel) },
                    onLongClick = { onLongClickChannel(channel) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LeanbackChannelGridCard(
    index: Int,
    channel: ChannelEntity,
    showLogos: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "leanbackCardScale"
    )

    Surface(
        shape = ChannelCardShape,
        color = if (isFocused) CinemaSurfaceElevated else CinemaSurface,
        border = if (isFocused) FocusedChannelBorder else UnfocusedChannelBorder,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focusState ->
                isFocused = focusState.isFocused
                if (focusState.isFocused) onFocused()
            }
            .clip(ChannelCardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("channel_card_${channel.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                ChannelThumbBox(
                    logoUrl = if (showLogos) channel.logoUrl else null,
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NumberBadgeBg,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "$index",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isFocused) BroadcastBlue else TextPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                if (channel.isFavorite) {
                    Surface(
                        shape = CircleShape,
                        color = NumberBadgeBg,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Favori",
                            tint = FavoriteGold,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }

                if (isFocused) {
                    Surface(
                        shape = CircleShape,
                        color = BroadcastBlue,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color(0xFF07090D),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isFocused) Color.White else TextPrimary,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = channel.groupTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isFocused) Color(0xFFD0D7E5) else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onLongClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options pour ${channel.name}",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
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

    Surface(
        shape = ChannelCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) FocusedChannelBorder else UnfocusedChannelBorder,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(ChannelCardShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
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

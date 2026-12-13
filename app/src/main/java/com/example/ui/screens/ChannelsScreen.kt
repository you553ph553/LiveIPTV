package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.ui.theme.CinemaBackground
import com.example.ui.theme.CinemaBackgroundTop
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceElevated
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val ChannelsBgBrush = Brush.verticalGradient(colors = listOf(CinemaBackgroundTop, CinemaBackground))
private val ChannelCardShape = RoundedCornerShape(14.dp)
private val FocusedChannelBorder = BorderStroke(2.dp, Color.White)
private val UnfocusedChannelBorder = BorderStroke(1.dp, Color(0xFF2B2F38))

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

    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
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
                    .widthIn(max = 1200.dp)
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
                                text = "$countText • Appui long : lire / favori / enregistrer",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                        val useTwoPane = !state.favoritesOnly && maxWidth >= 680.dp

                        if (state.favoritesOnly) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                SearchChannelField(
                                    query = state.searchQuery,
                                    onQueryChange = onSearchChange,
                                    onSearchDone = { keyboardController?.hide() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                ChannelsListBody(
                                    channels = state.channels,
                                    showLogos = showLogos,
                                    emptyMessage = "Aucune chaîne en favori.",
                                    onOpenChannel = onOpenChannel,
                                    onLongClickChannel = { channelOptionsTarget = it }
                                )
                            }
                        } else if (useTwoPane) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .width(240.dp)
                                        .fillMaxHeight()
                                        .padding(end = 18.dp)
                                ) {
                                    item {
                                        GroupSidebarItem(
                                            name = stringResource(R.string.all_groups),
                                            count = state.totalCount,
                                            selected = state.selectedGroup == null,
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
                                            onClick = { onSelectGroup(key) }
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    SearchChannelField(
                                        query = state.searchQuery,
                                        onQueryChange = onSearchChange,
                                        onSearchDone = { keyboardController?.hide() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ChannelsListBody(
                                        channels = state.channels,
                                        showLogos = showLogos,
                                        emptyMessage = "Aucune chaîne ne correspond à votre recherche.",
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
                                ChannelsListBody(
                                    channels = state.channels,
                                    showLogos = showLogos,
                                    emptyMessage = "Aucune chaîne ne correspond à votre recherche.",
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
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val bg = when {
        isFocused -> TextPrimary
        selected -> CinemaSurfaceElevated
        else -> CinemaSurface
    }
    val textColor = if (isFocused) Color(0xFF0E1014) else TextPrimary
    val countColor = if (isFocused) Color(0xFF3C4043) else TextSecondary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = if (isFocused) BorderStroke(2.dp, Color.White) else null,
        modifier = Modifier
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
private fun ChannelsListBody(
    channels: List<ChannelEntity>,
    showLogos: Boolean,
    emptyMessage: String,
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
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(channels, key = { _, ch -> ch.id }) { index, channel ->
                ChannelRowCard(
                    index = index + 1,
                    channel = channel,
                    showLogos = showLogos,
                    onClick = { onOpenChannel(channel) },
                    onLongClick = { onLongClickChannel(channel) }
                )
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
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = ChannelCardShape,
        color = if (isFocused) CinemaSurfaceVariant else CinemaSurface,
        border = if (isFocused) FocusedChannelBorder else UnfocusedChannelBorder,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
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

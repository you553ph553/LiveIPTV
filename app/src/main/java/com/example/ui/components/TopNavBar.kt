package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaSurfaceVariant
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TopTab {
    HOME,
    FAVORITES,
    MULTI_VIEW,
    RECORDINGS,
    SETTINGS,
    NONE
}

@Composable
fun TopNavBar(
    activeTab: TopTab,
    onNavigateHome: () -> Unit,
    onNavigateFavorites: () -> Unit,
    onNavigateMultiView: () -> Unit,
    onNavigateRecordings: () -> Unit,
    onNavigateSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var clockText by remember { mutableStateOf(formatCurrentTime()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatCurrentTime()
            delay(15_000L)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                modifier = Modifier.size(38.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_artwork),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.padding(3.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavPill(
                label = stringResource(R.string.nav_home),
                icon = Icons.Rounded.Home,
                selected = activeTab == TopTab.HOME,
                testTag = "nav_home",
                onClick = onNavigateHome
            )
            NavPill(
                label = stringResource(R.string.nav_favorites),
                icon = Icons.Rounded.Star,
                selected = activeTab == TopTab.FAVORITES,
                testTag = "nav_favorites",
                onClick = onNavigateFavorites
            )
            NavPill(
                label = stringResource(R.string.overlay_multi),
                icon = Icons.Rounded.GridView,
                selected = activeTab == TopTab.MULTI_VIEW,
                testTag = "nav_multiview",
                onClick = onNavigateMultiView
            )
            NavPill(
                label = stringResource(R.string.nav_recordings),
                icon = Icons.Rounded.FiberManualRecord,
                selected = activeTab == TopTab.RECORDINGS,
                testTag = "nav_recordings",
                onClick = onNavigateRecordings
            )
            NavPill(
                label = stringResource(R.string.nav_settings),
                icon = Icons.Rounded.Settings,
                selected = activeTab == TopTab.SETTINGS,
                testTag = "nav_settings",
                onClick = onNavigateSettings
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = clockText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            modifier = Modifier.testTag("topbar_clock")
        )
    }
}

private fun formatCurrentTime(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}

@Composable
private fun NavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val containerColor = when {
        isFocused -> TextPrimary
        selected -> CinemaSurfaceVariant
        else -> CinemaSurface
    }
    val contentColor = when {
        isFocused -> Color(0xFF0E1014)
        selected -> TextPrimary
        else -> TextSecondary
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = containerColor,
        border = if (isFocused) BorderStroke(2.dp, Color.White) else null,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

package app.neptube.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.neptube.data.db.PlaylistSummary
import app.neptube.data.model.VideoItem
import app.neptube.player.PlayerUiState
import app.neptube.ui.components.ChipRow
import app.neptube.ui.components.VideoThumbnail
import app.neptube.ui.components.SmallThumbnailShape
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeptubeSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = NeptubeTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface, contentColor = colors.ink) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { content() }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = NeptubeTheme.colors.ink, supporting: String? = null) {
    val colors = NeptubeTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = tint)
        Text(label, Modifier.weight(1f).padding(start = 20.dp), style = Type.Headline, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (supporting != null) Text(supporting, style = Type.Label, color = colors.muted)
    }
}

/** The menu behind the three dots on any video, and the Save button on the watch page. */
@Composable
fun VideoMenuSheet(
    video: VideoItem,
    playlists: List<PlaylistSummary>,
    containing: Set<Long>,
    inHistory: Boolean,
    startInPlaylists: Boolean,
    onTogglePlaylist: (PlaylistSummary) -> Unit,
    onNewPlaylist: () -> Unit,
    onOpenChannel: (() -> Unit)?,
    onShare: () -> Unit,
    onRemoveFromHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NeptubeTheme.colors
    var choosingPlaylist by remember { mutableStateOf(startInPlaylists) }
    val watchLater = playlists.firstOrNull { it.watchLater }

    NeptubeSheet(onDismiss) {
        Row(Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            VideoThumbnail(video, Modifier.width(96.dp), SmallThumbnailShape)
            Column(Modifier.padding(start = 14.dp)) {
                Text(video.title, style = Type.BodyStrong, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(video.channelName, style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (choosingPlaylist) {
            playlists.forEach { playlist ->
                val added = playlist.id in containing
                SheetRow(
                    icon = if (added) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    label = playlist.name,
                    onClick = { onTogglePlaylist(playlist) },
                    tint = if (added) colors.primaryText else colors.muted,
                    supporting = if (added) "Added" else null,
                )
            }
            SheetRow(Icons.Rounded.Add, "New playlist", onNewPlaylist)
        } else {
            if (watchLater != null) {
                val added = watchLater.id in containing
                SheetRow(Icons.Rounded.Schedule, if (added) "Remove from Watch later" else "Save to Watch later", {
                    onTogglePlaylist(watchLater)
                    onDismiss()
                })
            }
            SheetRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "Save to playlist", { choosingPlaylist = true })
            if (onOpenChannel != null) SheetRow(Icons.Rounded.Person, "Go to channel", onOpenChannel)
            SheetRow(Icons.Rounded.Share, "Share", onShare)
            if (inHistory) SheetRow(Icons.Rounded.History, "Remove from history", onRemoveFromHistory)
        }
    }
}

private val Speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** Quality and speed for the video that is playing. */
@Composable
fun PlaybackOptionsSheet(
    state: PlayerUiState,
    onMaxHeight: (Int) -> Unit,
    onSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NeptubeTheme.colors
    NeptubeSheet(onDismiss) {
        Text("Quality", Modifier.padding(horizontal = 24.dp), style = Type.Section, color = colors.ink)
        val heights = listOf(0) + state.availableHeights
        Text(
            when {
                state.audioOnly -> "Audio only is on, so no video is being downloaded."
                state.availableHeights.isEmpty() -> "Quality options appear once the video starts."
                else -> "The player picks the best quality up to the limit you choose."
            },
            Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            style = Type.Label,
            color = colors.muted,
        )
        ChipRow(
            options = heights,
            // A saved limit taller than anything on offer behaves like Auto, so show it as such.
            selected = if (state.maxHeight in heights) state.maxHeight else heights.filter { it != 0 && it <= state.maxHeight }.maxOrNull() ?: 0,
            label = ::qualityLabel,
            onSelect = onMaxHeight,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )

        if (state.video?.isLive != true) {
            Text("Speed", Modifier.padding(horizontal = 24.dp), style = Type.Section, color = colors.ink)
            ChipRow(
                options = Speeds,
                selected = Speeds.minBy { kotlin.math.abs(it - state.speed) },
                label = { if (it == 1f) "Normal" else "${it.toString().removeSuffix(".0")}×" },
                onSelect = onSpeed,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
        }
    }
}

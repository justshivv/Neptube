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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.ui.draw.clip
import app.neptube.ui.components.ChoiceRow
import app.neptube.ui.components.NeptubeSwitch
import app.neptube.ui.theme.Motion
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

private fun speedLabel(speed: Float) = if (speed == 1f) "Normal" else "${speed.toString().removeSuffix(".0")}×"

/** What a quality is commonly called, where it has a name. */
private fun qualityNote(height: Int) = when (height) {
    4320 -> "8K"
    2160 -> "4K"
    1080 -> "Full HD"
    720 -> "HD"
    else -> null
}

/** The pages of the playback options sheet: the menu, and one list per setting with choices. */
enum class OptionsPage { Menu, Quality, Speed }

/** Quality, speed and audio-only for the video that is playing. */
@Composable
fun PlaybackOptionsSheet(
    state: PlayerUiState,
    onMaxHeight: (Int) -> Unit,
    onSpeed: (Float) -> Unit,
    onAudioOnly: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    startPage: OptionsPage = OptionsPage.Menu,
) {
    val colors = NeptubeTheme.colors
    var page by remember { mutableStateOf(startPage) }
    val heights = listOf(0) + state.availableHeights
    // A saved limit taller than anything on offer behaves like the best there is, so show that.
    val chosen = if (state.maxHeight in heights) state.maxHeight else heights.filter { it != 0 && it <= state.maxHeight }.maxOrNull() ?: 0
    val speed = Speeds.minBy { kotlin.math.abs(it - state.speed) }

    NeptubeSheet(onDismiss) {
        AnimatedContent(
            page,
            transitionSpec = {
                val into = if (targetState == OptionsPage.Menu) -1 else 1
                (slideInHorizontally(Motion.standard()) { it / 5 * into } + fadeIn(Motion.standard())) togetherWith
                    (slideOutHorizontally(Motion.standard(Motion.Quick)) { -it / 5 * into } + fadeOut(Motion.standard(Motion.Quick))) using
                    SizeTransform(clip = false) { _, _ -> Motion.settle() }
            },
            label = "optionsPage",
        ) { shown ->
            Column {
                when (shown) {
                    OptionsPage.Menu -> {
                        SheetHeading("Playback")
                        MenuRow(
                            Icons.Rounded.HighQuality,
                            "Quality",
                            when {
                                state.audioOnly -> "Audio only"
                                chosen != 0 -> qualityLabel(chosen)
                                state.playingHeight > 0 -> "Auto · ${qualityLabel(state.playingHeight)}"
                                else -> "Auto"
                            },
                        ) { page = OptionsPage.Quality }
                        if (state.video?.isLive != true) {
                            MenuRow(Icons.Rounded.Speed, "Speed", speedLabel(speed)) { page = OptionsPage.Speed }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .toggleable(state.audioOnly, role = Role.Switch, onValueChange = onAudioOnly)
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Headphones, null, Modifier.size(24.dp), tint = colors.ink)
                            Column(Modifier.weight(1f).padding(start = 20.dp, end = 14.dp)) {
                                Text("Audio only", style = Type.Headline, color = colors.ink)
                                Text("Sound without the picture. Uses far less data.", Modifier.padding(top = 3.dp), style = Type.Label, color = colors.muted)
                            }
                            NeptubeSwitch(state.audioOnly)
                        }
                    }

                    OptionsPage.Quality -> {
                        SheetHeading("Quality", onBack = { page = OptionsPage.Menu })
                        Text(
                            when {
                                state.audioOnly -> "Audio only is on, so no picture is being loaded."
                                state.availableHeights.isEmpty() -> "The choices appear once the video starts."
                                else -> "Auto picks the best your connection keeps up with. A number is the most it may use."
                            },
                            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                            style = Type.Label,
                            color = colors.muted,
                        )
                        Column(Modifier.selectableGroup()) {
                            heights.forEach { height ->
                                ChoiceRow(qualityLabel(height), height == chosen, {
                                    onMaxHeight(height)
                                    page = OptionsPage.Menu
                                }, note = qualityNote(height))
                            }
                        }
                    }

                    OptionsPage.Speed -> {
                        SheetHeading("Speed", onBack = { page = OptionsPage.Menu })
                        Column(Modifier.selectableGroup()) {
                            Speeds.forEach { option ->
                                ChoiceRow(speedLabel(option), option == speed, {
                                    onSpeed(option)
                                    page = OptionsPage.Menu
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetHeading(title: String, onBack: (() -> Unit)? = null) {
    val colors = NeptubeTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else 24.dp, end = 24.dp, bottom = 10.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back to playback options", onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(24.dp), tint = colors.ink)
            }
        }
        Text(title, Modifier.padding(start = if (onBack != null) 4.dp else 0.dp), style = Type.Section, color = colors.ink)
    }
}

/** A setting on the menu page: what it is, what it is set to, and a way in. */
@Composable
private fun MenuRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    val colors = NeptubeTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(start = 24.dp, end = 16.dp).height(60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = colors.ink)
        Text(label, Modifier.weight(1f).padding(start = 20.dp), style = Type.Headline, color = colors.ink)
        Text(value, style = Type.Body, color = colors.muted)
        Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 4.dp).size(22.dp), tint = colors.muted)
    }
}

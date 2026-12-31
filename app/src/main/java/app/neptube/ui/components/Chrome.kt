package app.neptube.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.neptube.data.model.VideoItem
import app.neptube.ui.glass.GlassIconButton
import app.neptube.ui.glass.GlassSurface
import app.neptube.ui.glass.LocalBackdrop
import app.neptube.ui.glass.pressScale
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** Space at the bottom of the screen covered by the floating tab bar and mini player. */
val LocalBottomChromeHeight = compositionLocalOf { 0.dp }

val TopBarHeight = 48.dp

/**
 * A screen whose content scrolls underneath a floating glass top bar.
 *
 * The content (and the ambient glow behind it) is recorded into a layer, and the top bar
 * refracts that layer. [content] receives the padding it should apply as list content padding
 * so the first and last rows clear the bars but still scroll beneath them.
 */
@Composable
fun GlassScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val colors = NeptubeTheme.colors
    val backdrop = rememberLayerBackdrop()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val padding = PaddingValues(top = statusBar + TopBarHeight + 16.dp, bottom = LocalBottomChromeHeight.current + 16.dp)

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            AmbientBackground()
            content(padding)
            // Keeps status bar icons readable while content scrolls beneath them.
            Box(
                Modifier.fillMaxWidth().height(statusBar + 28.dp).drawBehind {
                    drawRect(Brush.verticalGradient(listOf(colors.background.copy(alpha = 0.7f), Color.Transparent)))
                },
            )
        }
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            Box(Modifier.fillMaxWidth().padding(top = statusBar + 8.dp, start = 16.dp, end = 16.dp).height(TopBarHeight), content = topBar)
        }
    }
}

/** Back button on the left, optional title pill, actions on the right. For pushed screens. */
@Composable
fun BoxScope.DetailTopBar(onBack: () -> Unit, title: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
        if (title != null) {
            Spacer(Modifier.width(8.dp))
            GlassSurface(Modifier.weight(1f, fill = false).height(TopBarHeight)) {
                Text(
                    title,
                    Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
                    style = Type.BodyStrong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

data class NavTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/**
 * Floating tab bar: a glass capsule holding the tabs, with search as its own glass button
 * beside it. A highlight slides behind the selected tab.
 */
@Composable
fun GlassNavBar(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NeptubeTheme.colors
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp).height(NavBarHeight), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassSurface(Modifier.weight(1f).fillMaxHeight()) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(5.dp)) {
                val tabWidth = maxWidth / tabs.size
                if (selectedIndex >= 0) {
                    val x by animateDpAsState(tabWidth * selectedIndex, Motion.liquid(), label = "tabIndicator")
                    Box(
                        Modifier
                            .offset(x = x)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(colors.ink.copy(alpha = if (colors.isDark) 0.14f else 0.09f)),
                    )
                }
                Row(Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = index == selectedIndex
                        val interaction = remember { MutableInteractionSource() }
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pressScale(interaction, pressedScale = 0.9f)
                                .clip(CircleShape)
                                .clickable(interaction, indication = null, role = Role.Tab) { onSelect(index) }
                                .semantics { this.selected = selected },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val tint = if (selected) colors.ink else colors.muted
                            Icon(if (selected) tab.selectedIcon else tab.icon, null, Modifier.size(22.dp), tint = tint)
                            Text(
                                tab.label,
                                Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp),
                                style = Type.Caption,
                                color = tint,
                                maxLines = 1,
                                softWrap = false,
                                // Four tabs share the capsule; long labels step down rather than clip.
                                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
                            )
                        }
                    }
                }
            }
        }
        GlassIconButton(Icons.Rounded.Search, "Search", onSearch, size = NavBarHeight)
    }
}

val NavBarHeight = 64.dp
val MiniPlayerHeight = 64.dp

/** The collapsed player: artwork, title, play/pause and close, with progress along the bottom edge. */
@Composable
fun MiniPlayer(
    video: VideoItem,
    isPlaying: Boolean,
    progress: Float,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    GlassSurface(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(MiniPlayerHeight)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(MiniPlayerShape)
            .clickable(interaction, indication = null, onClickLabel = "Open player", onClick = onExpand),
        shape = MiniPlayerShape,
        tint = NeptubeTheme.ambient.first,
    ) {
        Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NetworkImage(video.thumbnailUrl, null, Modifier.height(48.dp).aspectRatio(16f / 9f), RoundedCornerShape(14.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(video.title, style = Type.BodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(video.channelName, style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onTogglePlay) {
                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play", Modifier.size(28.dp))
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, "Close player", Modifier.size(22.dp), tint = colors.muted)
            }
        }
        Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 22.dp).fillMaxWidth().height(2.dp)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(colors.accent))
        }
    }
}

private val MiniPlayerShape = RoundedCornerShape(24.dp)

/** Large display title at the top of a tab's scrolling content. */
@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    val colors = NeptubeTheme.colors
    Column(modifier.padding(horizontal = 16.dp)) {
        Text(title, style = Type.LargeTitle, color = colors.ink)
        if (subtitle != null) {
            Text(subtitle, Modifier.padding(top = 2.dp), style = Type.Body, color = colors.muted)
        }
    }
}


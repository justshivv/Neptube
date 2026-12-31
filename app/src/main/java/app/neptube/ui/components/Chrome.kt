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
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.neptube.data.model.VideoItem
import app.neptube.ui.glass.GlassIconButton
import app.neptube.ui.glass.GlassSurface
import app.neptube.ui.glass.MorphingGlass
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
 * The content is recorded into a layer, and the top bar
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
        Box(Modifier.fillMaxSize().background(colors.background).layerBackdrop(backdrop)) {
            content(padding)
            // Keeps status bar icons readable while content scrolls beneath them.
            Box(Modifier.fillMaxWidth().height(statusBar).background(colors.background.copy(alpha = 0.86f)))
        }
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            Box(Modifier.fillMaxWidth().padding(top = statusBar + 8.dp, start = 16.dp, end = 16.dp).height(TopBarHeight), content = topBar)
        }
    }
}

val AppBarHeight = 54.dp
val AppBarStripHeight = 52.dp

/**
 * A tab's screen: a frosted app bar fixed to the top with the page name and its actions, an
 * optional [strip] of filters attached beneath it, and content that scrolls underneath both.
 */
@Composable
fun TabScaffold(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    strip: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val colors = NeptubeTheme.colors
    val backdrop = rememberLayerBackdrop()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barHeight = statusBar + AppBarHeight + if (strip != null) AppBarStripHeight else 0.dp
    val padding = PaddingValues(top = barHeight + 14.dp, bottom = LocalBottomChromeHeight.current + 16.dp)

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(colors.background).layerBackdrop(backdrop)) { content(padding) }
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            MorphingGlass(lift = 0f, cornerRadius = 0.dp, modifier = Modifier.fillMaxWidth().height(barHeight)) {
                Column(Modifier.fillMaxWidth().padding(top = statusBar)) {
                    Row(
                        Modifier.fillMaxWidth().height(AppBarHeight).padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title, Modifier.weight(1f), style = Type.Title, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        actions()
                    }
                    if (strip != null) Box(Modifier.fillMaxWidth().height(AppBarStripHeight), contentAlignment = Alignment.CenterStart) { strip() }
                }
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(colors.hairline))
            }
        }
    }
}

/** A plain icon in the app bar. */
@Composable
fun AppBarAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(46.dp)) {
        Icon(icon, description, Modifier.size(24.dp), tint = NeptubeTheme.colors.ink)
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
 * The surface at the bottom of the screen that holds the mini player and the tab bar. With
 * [pill] at 0 it is one full-width frosted bar fixed to the bottom edge. As [pill] rises to 1
 * it lifts off the edge into a floating glass pill. Over video it is solid black and stays put.
 */
@Composable
fun DockSurface(solid: Boolean, pill: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = NeptubeTheme.colors
    @Suppress("NAME_SHADOWING") val pill = pill.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth()) {
        if (solid) {
            Column(Modifier.fillMaxWidth().background(Color.Black), content = content)
        } else {
            MorphingGlass(lift = pill, cornerRadius = DockPillRadius, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), content = content)
            }
        }
        // The hairline belongs to the docked bar; the pill has its own rim.
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.hairline.copy(alpha = colors.hairline.alpha * (1f - pill))))
    }
}

private val DockPillRadius = 31.dp

/**
 * The tab bar: evenly spaced destinations, then search at the end. A highlight covers the whole
 * selected tab, icon and label together, and slides across when the selection changes. Search
 * is an action, not a tab, so it is never highlighted.
 */
@Composable
fun TabBar(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    /** How far the dock has lifted into a pill, 0 to 1. The highlight rounds off to sit inside it. */
    pill: Float = 0f,
) {
    val colors = NeptubeTheme.colors
    @Suppress("NAME_SHADOWING") val pill = pill.coerceIn(0f, 1f)
    val highlightShape = RoundedCornerShape(18.dp + 7.dp * pill)
    Row(modifier.fillMaxWidth().height(TabBarHeight), horizontalArrangement = Arrangement.Center) {
        Row(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight().padding(horizontal = 4.dp + 2.dp * pill),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val tabWidth = maxWidth / tabs.size
                if (selectedIndex >= 0) {
                    val x by animateDpAsState(tabWidth * selectedIndex, Motion.liquid(), label = "tabHighlight")
                    Box(
                        Modifier
                            .offset(x = x)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .padding(horizontal = TabHighlightInset, vertical = 6.dp)
                            .clip(highlightShape)
                            .background(colors.ink.copy(alpha = if (colors.isDark) 0.14f else 0.09f)),
                    )
                }
                Row(Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = index == selectedIndex
                        val interaction = remember { MutableInteractionSource() }
                        val tint by animateColorAsState(if (selected) colors.ink else colors.muted, Motion.standard(), label = "tabTint")
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pressScale(interaction, pressedScale = 0.92f)
                                .clickable(interaction, indication = null, role = Role.Tab) { onSelect(index) }
                                .semantics { this.selected = selected }
                                // The label is laid out inside the highlight, so it can never run past its edge.
                                .padding(horizontal = TabHighlightInset + 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(if (selected) tab.selectedIcon else tab.icon, null, Modifier.size(24.dp), tint = tint)
                            Text(
                                tab.label,
                                Modifier.padding(top = 3.dp),
                                style = Type.Caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                                color = tint,
                                maxLines = 1,
                                softWrap = false,
                                // A long label steps down in size on a narrow phone rather than clip.
                                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.5.sp, stepSize = 0.25.sp),
                            )
                        }
                    }
                }
            }
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(56.dp)
                    .pressScale(interaction, pressedScale = 0.9f)
                    .clip(CircleShape)
                    .clickable(interaction, indication = null, role = Role.Button, onClick = onSearch),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Search, "Search", Modifier.size(26.dp), tint = colors.ink)
            }
        }
    }
}

private val TabHighlightInset = 3.dp

val TabBarHeight = 62.dp
val MiniPlayerHeight = 60.dp

/**
 * The collapsed player, as the top row of the dock: artwork, title, play/pause and close,
 * with progress drawn along its top edge.
 */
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
    Box(modifier.fillMaxWidth().height(MiniPlayerHeight).clickable(onClickLabel = "Open player", onClick = onExpand)) {
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NetworkImage(video.thumbnailUrl, null, Modifier.height(42.dp).aspectRatio(16f / 9f), RoundedCornerShape(8.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(video.title, style = Type.BodyStrong, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(video.channelName, style = Type.Label, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onTogglePlay) {
                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play", Modifier.size(28.dp), tint = colors.ink)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, "Close player", Modifier.size(22.dp), tint = colors.muted)
            }
        }
        Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(2.dp).background(colors.ink.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(colors.accent))
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(colors.hairline))
    }
}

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


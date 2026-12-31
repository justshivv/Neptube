package app.neptube.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.unit.Dp
import app.neptube.ui.components.ChoiceRow
import app.neptube.ui.components.NeptubeSwitch
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import app.neptube.R
import app.neptube.ui.glass.pressScale
import app.neptube.ui.theme.DarkColors
import app.neptube.ui.theme.LightColors
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeColors
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.neptube.AppContainer
import app.neptube.BuildConfig
import app.neptube.data.settings.GoogleProfile
import app.neptube.data.settings.Settings
import app.neptube.data.settings.SkipCategory
import app.neptube.data.settings.ThemeMode
import app.neptube.ui.components.Avatar
import app.neptube.ui.components.ChipRow
import app.neptube.ui.components.DetailTopBar
import app.neptube.ui.components.GlassScaffold
import app.neptube.ui.components.PrimaryButton
import app.neptube.ui.components.QuietButton
import app.neptube.ui.components.ScreenTitle
import app.neptube.ui.glass.supportsLiveGlass
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class AccountUiState(
    val busy: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val store = container.settings

    val settings: StateFlow<Settings> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val profile: StateFlow<GoogleProfile?> = store.googleProfile.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _account = MutableStateFlow(AccountUiState())
    val account: StateFlow<AccountUiState> = _account.asStateFlow()
    init {
        // Coming back from the sign-in page: bring the account's subscriptions over once.
        viewModelScope.launch {
            store.googleProfile.map { it != null }.distinctUntilChanged().drop(1).filter { it }.collect { syncSubscriptions() }
        }
    }

    fun setTheme(mode: ThemeMode) = edit { store.setThemeMode(mode) }
    fun setReduceTransparency(on: Boolean) = edit { store.setReduceTransparency(on) }
    fun setSponsorBlock(on: Boolean) = edit { store.setSponsorBlockEnabled(on) }
    fun setSkipCategory(id: String, on: Boolean) = edit { store.setSkipCategory(id, on) }
    fun setAutoplay(on: Boolean) = edit { store.setAutoplayNext(on) }
    fun setBackground(on: Boolean) = edit { store.setBackgroundPlayback(on) }
    fun setSaveHistory(on: Boolean) = edit { store.setSaveHistory(on) }
    fun clearHistory() = edit { container.library.clearHistory() }
    fun clearSearches() = edit { container.library.clearSearches() }

    fun setMaxHeight(height: Int) {
        edit { store.setMaxVideoHeight(height) }
        container.player.setMaxHeight(height)
    }

    fun syncSubscriptions() {
        _account.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            _account.value = try {
                val added = container.library.importSubscriptions(container.google.subscriptions())
                launch { container.library.refreshFeed() }
                AccountUiState(message = importMessage(added))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                AccountUiState(message = failure.message ?: "Couldn't sync subscriptions.")
            }
        }
    }

    fun signOut() {
        edit { container.google.signOut() }
        _account.value = AccountUiState()
    }

    private fun importMessage(added: Int) = when (added) {
        0 -> "Subscriptions are up to date."
        1 -> "Added 1 channel from your account."
        else -> "Added $added channels from your account."
    }

    private fun edit(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

private val QualityOptions = listOf(0, 2160, 1440, 1080, 720, 480, 360)

fun qualityLabel(height: Int) = if (height == 0) "Auto" else "${height}p"

/** The pages of Settings. The first lists the others, each with what it is set to. */
enum class SettingsPage(val title: String) {
    Overview("Settings"),
    Appearance("Appearance"),
    Playback("Playback"),
    SponsorBlock("SponsorBlock"),
    Privacy("Privacy"),
}

@Composable
fun SettingsRoute() {
    val container = LocalContainer.current
    val viewModel = viewModel { SettingsViewModel(container) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    SettingsScreen(settings, profile, account, viewModel)
}

private val ContentMaxWidth = 640.dp
private val PanelShape = RoundedCornerShape(26.dp)

@Composable
fun SettingsScreen(
    settings: Settings,
    profile: GoogleProfile?,
    account: AccountUiState,
    actions: SettingsViewModel?,
    startPage: SettingsPage = SettingsPage.Overview,
) {
    val nav = LocalNav.current
    var page by rememberSaveable { mutableStateOf(startPage) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val up: () -> Unit = { if (page == SettingsPage.Overview) nav.back() else page = SettingsPage.Overview }
    BackHandler(page != SettingsPage.Overview) { page = SettingsPage.Overview }

    GlassScaffold(topBar = { DetailTopBar(up, page.title) }) { padding ->
        AnimatedContent(
            page,
            Modifier.fillMaxSize(),
            transitionSpec = {
                // The same motion as moving between screens: a page slides in over the first page
                // from the right, and slides back off to the right to uncover it.
                val back = targetState == SettingsPage.Overview
                val motion = Motion.standard<IntOffset>(360)
                if (back) {
                    (slideInHorizontally(motion) { -it / 4 } togetherWith slideOutHorizontally(motion) { it }).apply { targetContentZIndex = -1f }
                } else {
                    (slideInHorizontally(motion) { it } togetherWith slideOutHorizontally(motion) { -it / 4 }).apply { targetContentZIndex = 1f }
                }
            },
            label = "settingsPage",
        ) { shown ->
            LazyColumn(
                // Solid, so the page beneath does not show through while this one slides over it.
                Modifier.fillMaxSize().background(NeptubeTheme.colors.background),
                contentPadding = padding,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (shown) {
                    SettingsPage.Overview -> {
                        item("account") { AccountPanel(profile, account, actions) }
                        item("pages") {
                            Panel {
                                PageRow(Icons.Rounded.Palette, "Appearance", settings.appearanceSummary()) { page = SettingsPage.Appearance }
                                RowDivider()
                                PageRow(Icons.Rounded.PlayCircle, "Playback", settings.playbackSummary()) { page = SettingsPage.Playback }
                                RowDivider()
                                PageRow(Icons.Rounded.FastForward, "SponsorBlock", settings.sponsorBlockSummary()) { page = SettingsPage.SponsorBlock }
                                RowDivider()
                                PageRow(Icons.Rounded.Shield, "Privacy", settings.privacySummary()) { page = SettingsPage.Privacy }
                            }
                        }
                        item("about") { AboutPanel() }
                    }

                    SettingsPage.Appearance -> {
                        item("theme") { Panel { ThemePicker(settings.themeMode) { actions?.setTheme(it) } } }
                        item("glass") {
                            Panel {
                                ToggleRow(
                                    "Reduce transparency",
                                    if (supportsLiveGlass) "Solid surfaces in place of glass. Easier to read and lighter on the battery."
                                    else "Live glass needs Android 12 or newer, so this device always uses solid surfaces.",
                                    settings.reduceTransparency || !supportsLiveGlass,
                                    icon = Icons.Rounded.BlurOff,
                                    enabled = supportsLiveGlass,
                                ) { actions?.setReduceTransparency(it) }
                            }
                        }
                    }

                    SettingsPage.Playback -> {
                        item("behaviour") {
                            Panel {
                                ToggleRow("Autoplay the next video", null, settings.autoplayNext, Icons.Rounded.SkipNext) { actions?.setAutoplay(it) }
                                RowDivider()
                                ToggleRow(
                                    "Keep playing in the background",
                                    "Audio carries on when you leave the app or lock the screen.",
                                    settings.backgroundPlayback,
                                    Icons.Rounded.Headphones,
                                ) { actions?.setBackground(it) }
                            }
                        }
                        item("quality") {
                            Panel("Highest quality", "Higher qualities use more data. Auto follows your connection. You can change it for one video from the player.") {
                                Column(Modifier.selectableGroup().padding(vertical = 6.dp)) {
                                    QualityOptions.forEach { height ->
                                        ChoiceRow(
                                            qualityLabel(height),
                                            height == settings.maxVideoHeight,
                                            { actions?.setMaxHeight(height) },
                                            note = when (height) {
                                                2160 -> "4K"
                                                1080 -> "Full HD"
                                                720 -> "HD"
                                                else -> null
                                            },
                                            horizontalPadding = 20.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsPage.SponsorBlock -> {
                        item("switch") {
                            Panel(note = "Uses the community-maintained SponsorBlock database. Only a short hash of the video ID is sent.") {
                                ToggleRow("Skip marked segments", null, settings.sponsorBlockEnabled, Icons.Rounded.FastForward) { actions?.setSponsorBlock(it) }
                            }
                        }
                        item("kinds") {
                            AnimatedVisibility(settings.sponsorBlockEnabled) {
                                Panel("What to skip") {
                                    SkipCategory.entries.forEachIndexed { index, category ->
                                        if (index > 0) RowDivider(start = 20.dp)
                                        ToggleRow(category.label, category.description, category.id in settings.skipCategories) {
                                            actions?.setSkipCategory(category.id, it)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsPage.Privacy -> {
                        item("history") {
                            Panel(note = "History stays on this phone. It is what Continue watching and resume positions are made from.") {
                                ToggleRow("Save watch and search history", null, settings.saveHistory, Icons.Rounded.History) { actions?.setSaveHistory(it) }
                            }
                        }
                        item("clear") {
                            Panel {
                                SettingRow("Clear watch history", null, Icons.Rounded.DeleteSweep, Modifier.clickable(role = Role.Button) { confirmClearHistory = true })
                                RowDivider()
                                SettingRow("Clear search history", null, Icons.Rounded.SearchOff, Modifier.clickable(role = Role.Button) { actions?.clearSearches() })
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear watch history?", style = Type.Section) },
            text = { Text("This removes every video from your history and forgets where you stopped watching. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    actions?.clearHistory()
                    confirmClearHistory = false
                }) { Text("Clear history") }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } },
        )
    }
}

private fun Settings.appearanceSummary(): String {
    val theme = when (themeMode) {
        ThemeMode.System -> "Follows the phone"
        ThemeMode.Dark -> "Dark"
        ThemeMode.Light -> "Light"
    }
    return if (reduceTransparency || !supportsLiveGlass) "$theme · solid surfaces" else "$theme · glass"
}

private fun Settings.playbackSummary(): String =
    (if (maxVideoHeight == 0) "Auto quality" else "Up to ${maxVideoHeight}p") + " · autoplay " + if (autoplayNext) "on" else "off"

private fun Settings.sponsorBlockSummary(): String = when {
    !sponsorBlockEnabled -> "Off"
    skipCategories.isEmpty() -> "On, with nothing chosen to skip"
    skipCategories.size == 1 -> "Skips 1 kind of segment"
    else -> "Skips ${skipCategories.size} kinds of segment"
}

private fun Settings.privacySummary(): String = if (saveHistory) "History is kept on this phone" else "History is not kept"

/** Who is signed in, or the invitation to sign in. Sits first because it changes what the app can show. */
@Composable
private fun AccountPanel(profile: GoogleProfile?, account: AccountUiState, actions: SettingsViewModel?) {
    val colors = NeptubeTheme.colors
    val nav = LocalNav.current

    Column(
        Modifier
            .widthIn(max = ContentMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(PanelShape)
            .background(colors.ink.copy(alpha = 0.06f))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (profile != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile.avatarUrl, profile.name, size = 60.dp)
                Column(Modifier.padding(start = 16.dp).weight(1f)) {
                    Text(profile.name, style = Type.Title, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(13.dp), tint = colors.muted)
                        Text("Session encrypted on this phone", Modifier.padding(start = 6.dp), style = Type.Label, color = colors.muted)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton("Sync subscriptions", { actions?.syncSubscriptions() }, icon = Icons.Rounded.Sync, enabled = !account.busy)
                QuietButton("Sign out", { actions?.signOut() })
            }
        } else {
            Text("Bring your YouTube along", style = Type.Title, color = colors.ink)
            Text(
                "Sign in to get your own home feed, subscriptions, playlists and liked videos. Your password goes only to Google's " +
                    "own page, and the session that comes back is stored encrypted on this phone.",
                style = Type.Body,
                color = colors.muted,
            )
            PrimaryButton("Sign in with Google", nav.openSignIn, Modifier.padding(top = 4.dp), enabled = !account.busy)
        }
        if (account.busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = colors.ink, strokeWidth = 2.dp)
                Text("Reading your subscriptions…", Modifier.padding(start = 10.dp), style = Type.Label, color = colors.muted)
            }
        }
        account.message?.let { Text(it, style = Type.BodyStrong, color = colors.ink) }
    }
}

/** A group of rows on one quiet panel, with an optional name above and an explanation below. */
@Composable
private fun Panel(title: String? = null, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = NeptubeTheme.colors
    Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 12.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp), style = Type.Headline, color = colors.ink)
        Column(Modifier.fillMaxWidth().clip(PanelShape).background(colors.ink.copy(alpha = 0.06f)), content = content)
        if (note != null) Text(note, Modifier.padding(start = 10.dp, top = 10.dp, end = 10.dp), style = Type.Label, color = colors.muted)
    }
}

/** Starts where the row text starts, so the icons read as one column. */
@Composable
private fun RowDivider(start: Dp = 68.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(1.dp).background(NeptubeTheme.colors.hairline))
}

/** A row on the first page that opens one of the others and says what it is set to. */
@Composable
private fun PageRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    SettingRow(title, summary, icon, Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = NeptubeTheme.colors.muted)
    }
}

/** One line of a panel: an icon, a title, an optional explanation, and whatever sits at the end. */
@Composable
private fun SettingRow(
    title: String,
    description: String?,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = NeptubeTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 66.dp)
            .alpha(if (enabled) 1f else 0.55f)
            .padding(start = if (icon != null) 16.dp else 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(colors.ink.copy(alpha = 0.09f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(21.dp), tint = colors.ink)
            }
        }
        Column(Modifier.weight(1f).padding(start = if (icon != null) 14.dp else 0.dp, end = if (trailing != null) 14.dp else 0.dp)) {
            Text(title, style = Type.Headline, color = colors.ink)
            if (description != null) Text(description, Modifier.padding(top = 3.dp), style = Type.Label, color = colors.muted)
        }
        trailing?.invoke()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String?,
    checked: Boolean,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    SettingRow(
        title,
        description,
        icon,
        Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        enabled = enabled,
    ) { NeptubeSwitch(checked, enabled) }
}

/** Three small pictures of the app, one per theme, so the choice is visible before it is made. */
@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 18.dp, end = 16.dp, bottom = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeMode.entries.forEach { mode ->
            ThemeTile(mode, mode == selected, { onSelect(mode) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ThemeTile(mode: ThemeMode, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val ring by animateColorAsState(if (selected) colors.primaryText else Color.Transparent, Motion.standard(), label = "themeRing")
    val outer = RoundedCornerShape(20.dp)
    val inner = RoundedCornerShape(15.dp)

    Column(
        modifier.pressScale(interaction).selectable(selected, interaction, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.84f).border(2.dp, ring, outer).padding(5.dp).clip(inner).border(1.dp, colors.hairline, inner)) {
            when (mode) {
                ThemeMode.Dark -> MiniScreen(DarkColors)
                ThemeMode.Light -> MiniScreen(LightColors)
                ThemeMode.System -> {
                    // Follows the phone, so it shows both, split corner to corner.
                    MiniScreen(DarkColors)
                    MiniScreen(LightColors, Modifier.clip(LowerRightHalf))
                }
            }
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.padding(end = 4.dp).size(16.dp), tint = colors.primaryText)
            Text(mode.name, style = Type.BodyStrong, color = if (selected) colors.primaryText else colors.ink)
        }
    }
}

private val LowerRightHalf = GenericShape { size, _ ->
    moveTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** A thumbnail-sized sketch of the home screen in the given palette: artwork, two lines of text, the tab bar. */
@Composable
private fun MiniScreen(palette: NeptubeColors, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(palette.background)
        val pad = w * 0.11f
        val artHeight = (w - pad * 2) * 9f / 16f
        drawRoundRect(
            palette.ink.copy(alpha = 0.16f),
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, artHeight),
            cornerRadius = CornerRadius(w * 0.07f),
        )
        val line = h * 0.045f
        val textTop = pad + artHeight + h * 0.07f
        drawRoundRect(palette.ink.copy(alpha = 0.85f), Offset(pad, textTop), Size(w * 0.56f, line), CornerRadius(line / 2))
        drawRoundRect(palette.ink.copy(alpha = 0.38f), Offset(pad, textTop + line * 2.1f), Size(w * 0.36f, line), CornerRadius(line / 2))

        val barHeight = h * 0.14f
        val barTop = h - pad - barHeight
        drawRoundRect(palette.ink.copy(alpha = 0.14f), Offset(pad, barTop), Size(w - pad * 2, barHeight), CornerRadius(barHeight / 2))
        val dot = barHeight * 0.22f
        val step = (w - pad * 2) / 4f
        for (index in 0 until 3) {
            drawCircle(
                palette.ink.copy(alpha = if (index == 0) 0.95f else 0.4f),
                radius = dot,
                center = Offset(pad + step * (index + 1), barTop + barHeight / 2),
            )
        }
    }
}

@Composable
private fun AboutPanel() {
    val colors = NeptubeTheme.colors
    Row(
        Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 12.dp).clip(PanelShape).background(colors.ink.copy(alpha = 0.06f)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(17.dp)), contentAlignment = Alignment.Center) {
            // The launcher layers are drawn for a 108dp canvas of which the middle two thirds show.
            Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(84.dp))
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(84.dp))
        }
        Column(Modifier.padding(start = 16.dp)) {
            Text("Neptube ${BuildConfig.VERSION_NAME}", style = Type.Headline, color = colors.ink)
            Text(
                "Free software under the GNU GPL v3. No ads and no tracking. Video data comes from NewPipe Extractor, skip segments from SponsorBlock (CC BY-NC-SA 4.0).",
                Modifier.padding(top = 4.dp),
                style = Type.Label,
                color = colors.muted,
            )
        }
    }
}

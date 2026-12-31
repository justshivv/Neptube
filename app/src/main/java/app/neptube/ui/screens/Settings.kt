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
import androidx.compose.ui.unit.dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
fun SettingsScreen(settings: Settings, profile: GoogleProfile?, account: AccountUiState, actions: SettingsViewModel?) {
    val nav = LocalNav.current
    var confirmClearHistory by remember { mutableStateOf(false) }

    GlassScaffold(topBar = { DetailTopBar(nav.back) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = padding,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            item("title") { ScreenTitle("Settings", Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) }

            item("account") { AccountPanel(profile, account, actions) }

            item("appearance") {
                Section("Appearance") {
                    ThemePicker(settings.themeMode) { actions?.setTheme(it) }
                    RowDivider()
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

            item("playback") {
                Section("Playback") {
                    SettingRow("Highest quality", "Higher resolutions use more data. Auto follows your connection.", Icons.Rounded.HighQuality)
                    ChipRow(QualityOptions, settings.maxVideoHeight, ::qualityLabel, { actions?.setMaxHeight(it) }, Modifier.padding(bottom = 14.dp))
                    RowDivider()
                    ToggleRow("Autoplay the next video", null, settings.autoplayNext, Icons.Rounded.SkipNext) { actions?.setAutoplay(it) }
                    RowDivider()
                    ToggleRow("Keep playing in the background", "Audio carries on when you leave the app or lock the screen.", settings.backgroundPlayback, Icons.Rounded.Headphones) {
                        actions?.setBackground(it)
                    }
                }
            }

            item("sponsorblock") {
                Section("SponsorBlock") {
                    ToggleRow(
                        "Skip marked segments",
                        "Uses the community-maintained SponsorBlock database. Only a short hash of the video ID is sent.",
                        settings.sponsorBlockEnabled,
                        Icons.Rounded.FastForward,
                    ) { actions?.setSponsorBlock(it) }
                    AnimatedVisibility(settings.sponsorBlockEnabled) {
                        Column {
                            SkipCategory.entries.forEach { category ->
                                RowDivider()
                                // No icon: these sit indented under the switch they belong to.
                                ToggleRow(category.label, category.description, category.id in settings.skipCategories) {
                                    actions?.setSkipCategory(category.id, it)
                                }
                            }
                        }
                    }
                }
            }

            item("privacy") {
                Section("Privacy") {
                    ToggleRow("Save watch and search history", "Stored on this device only.", settings.saveHistory, Icons.Rounded.History) { actions?.setSaveHistory(it) }
                    RowDivider()
                    SettingRow("Clear watch history", null, Icons.Rounded.DeleteSweep, Modifier.clickable(role = Role.Button) { confirmClearHistory = true })
                    RowDivider()
                    SettingRow("Clear search history", null, Icons.Rounded.SearchOff, Modifier.clickable(role = Role.Button) { actions?.clearSearches() })
                }
            }

            item("about") { AboutPanel() }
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

/**
 * The account, as the one coloured panel on the page. Signed out it carries the invitation
 * to sign in; signed in it shows who is signed in and what can be done about it.
 */
@Composable
private fun AccountPanel(profile: GoogleProfile?, account: AccountUiState, actions: SettingsViewModel?) {
    val colors = NeptubeTheme.colors
    val nav = LocalNav.current
    val wash = if (colors.isDark) 0.62f else 0.30f

    Column(
        Modifier
            .widthIn(max = ContentMaxWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(30.dp))
            .drawBehind {
                drawRect(Brush.linearGradient(listOf(colors.primary.copy(alpha = wash), colors.primary.copy(alpha = wash * 0.35f))))
                // The citron moon from the app icon, rising out of the corner.
                val radius = size.height * 0.62f
                drawCircle(
                    Brush.radialGradient(
                        listOf(colors.accent.copy(alpha = if (colors.isDark) 0.42f else 0.60f), Color.Transparent),
                        center = Offset(size.width, 0f),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(size.width, 0f),
                )
            }
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (profile != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile.avatarUrl, profile.name, size = 60.dp)
                Column(Modifier.padding(start = 16.dp).weight(1f)) {
                    Text(profile.name, style = Type.Title, color = colors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(13.dp), tint = colors.ink.copy(alpha = 0.8f))
                        Text("Session encrypted on this phone", Modifier.padding(start = 6.dp), style = Type.Label, color = colors.ink.copy(alpha = 0.8f))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                InkButton("Sync subscriptions", { actions?.syncSubscriptions() }, icon = Icons.Rounded.Sync, enabled = !account.busy)
                QuietButton("Sign out", { actions?.signOut() })
            }
        } else {
            Text("Bring your YouTube along", Modifier.padding(end = 56.dp), style = Type.Title, color = colors.ink)
            Text(
                "Sign in to see your subscriptions, playlists and liked videos here. Your password goes only to Google's own page, " +
                    "and the session that comes back is stored encrypted on this phone.",
                style = Type.Body,
                color = colors.ink.copy(alpha = 0.84f),
            )
            InkButton("Sign in with Google", nav.openSignIn, Modifier.padding(top = 4.dp), enabled = !account.busy)
        }
        if (account.busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = colors.ink, strokeWidth = 2.dp)
                Text("Reading your subscriptions…", Modifier.padding(start = 10.dp), style = Type.Label, color = colors.ink.copy(alpha = 0.84f))
            }
        }
        account.message?.let { Text(it, style = Type.BodyStrong, color = colors.ink) }
    }
}

/** A solid button in the text colour, for use on top of the coloured account panel. */
@Composable
private fun InkButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(CircleShape)
            .background(colors.ink)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = colors.background)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = Type.BodyStrong, color = colors.background, maxLines = 1)
    }
}

/** A titled group of rows on one quiet panel. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = NeptubeTheme.colors
    Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(title, Modifier.padding(start = 6.dp, bottom = 10.dp), style = Type.Section, color = colors.ink)
        Column(Modifier.fillMaxWidth().clip(PanelShape).background(colors.ink.copy(alpha = 0.06f)), content = content)
    }
}

/** Starts where the row text starts, so the icons read as one column. */
@Composable
private fun RowDivider() {
    Box(Modifier.padding(start = 68.dp).fillMaxWidth().height(1.dp).background(NeptubeTheme.colors.hairline))
}

/** One line of a section: an icon (or the space for one), a title, an optional explanation. */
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
        modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).alpha(if (enabled) 1f else 0.55f).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).then(
                if (icon != null) Modifier.background(colors.primary.copy(alpha = if (colors.isDark) 0.45f else 0.12f)) else Modifier,
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = if (colors.isDark) colors.ink else colors.primaryText)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = if (trailing != null) 14.dp else 0.dp)) {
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
    val colors = NeptubeTheme.colors
    SettingRow(
        title,
        description,
        icon,
        Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        enabled = enabled,
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.primary,
                checkedThumbColor = colors.onPrimary,
                uncheckedTrackColor = colors.ink.copy(alpha = 0.10f),
                uncheckedThumbColor = colors.muted,
                uncheckedBorderColor = colors.ink.copy(alpha = 0.22f),
            ),
        )
    }
}

/** Three small pictures of the app, one per theme, so the choice is visible before it is made. */
@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        drawCircle(
            Brush.radialGradient(listOf(palette.primary.copy(alpha = if (palette.isDark) 0.75f else 0.40f), Color.Transparent), center = Offset(0f, 0f), radius = w * 1.05f),
            radius = w * 1.05f,
            center = Offset(0f, 0f),
        )
        val pad = w * 0.11f
        val artHeight = (w - pad * 2) * 9f / 16f
        drawRoundRect(
            Brush.linearGradient(listOf(palette.primary, palette.accent), start = Offset(pad, pad), end = Offset(w - pad, pad + artHeight)),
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
                if (index == 0) palette.primaryText else palette.ink.copy(alpha = 0.45f),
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
        Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 16.dp).clip(PanelShape).background(colors.ink.copy(alpha = 0.06f)).padding(18.dp),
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

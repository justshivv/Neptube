package app.neptube.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.unit.dp
import app.neptube.ui.glass.pressScale
import app.neptube.ui.theme.Motion
import app.neptube.ui.theme.NeptubeTheme
import app.neptube.ui.theme.Type

@Composable
fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NeptubeTheme.colors
    val background by animateColorAsState(if (selected) colors.ink else colors.ink.copy(alpha = 0.08f), Motion.standard(Motion.Quick), label = "chipBg")
    val content by animateColorAsState(if (selected) colors.background else colors.ink, Motion.standard(Motion.Quick), label = "chipFg")
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(interaction, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.BodyStrong, color = content, maxLines = 1)
    }
}

@Composable
fun <T> ChipRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { option ->
            FilterChip(label(option), option == selected, { onSelect(option) })
        }
    }
}

@Composable
fun PrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(if (enabled) colors.primary else colors.ink.copy(alpha = 0.12f))
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val content = if (enabled) colors.onPrimary else colors.muted
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = content)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = Type.BodyStrong, color = content, maxLines = 1)
    }
}

@Composable
fun QuietButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = NeptubeTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .border(1.dp, colors.ink.copy(alpha = 0.22f), CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = colors.ink)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = Type.BodyStrong, color = colors.ink, maxLines = 1)
    }
}

/** Follow button. Filled while not following, quiet once following. */
@Composable
fun SubscribeButton(subscribed: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = NeptubeTheme.colors
    val background by animateColorAsState(if (subscribed) colors.ink.copy(alpha = 0.10f) else colors.ink, Motion.standard(), label = "subBg")
    val content by animateColorAsState(if (subscribed) colors.ink else colors.background, Motion.standard(), label = "subFg")
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction)
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onToggle)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (subscribed) "Subscribed" else "Subscribe", style = Type.BodyStrong, color = content, maxLines = 1)
    }
}

/** Explains why a screen is empty and what to do about it. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    val colors = NeptubeTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(colors.ink.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(32.dp), tint = colors.primaryText)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = Type.Section, color = colors.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(message, Modifier.widthIn(max = 320.dp), style = Type.Body, color = colors.muted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(24.dp))
            action()
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val colors = NeptubeTheme.colors
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = Type.Section, color = colors.ink)
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 12.dp, vertical = 10.dp),
                style = Type.BodyStrong,
                color = colors.primaryText,
            )
        }
    }
}

/** The app's on/off switch. Display only: the row around it takes the tap. */
@Composable
fun NeptubeSwitch(checked: Boolean, enabled: Boolean = true) {
    val colors = NeptubeTheme.colors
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

/** One option of a pick-one list: its name, an optional note beside it, and a mark when it is the choice. */
@Composable
fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    horizontalPadding: Dp = 24.dp,
) {
    val colors = NeptubeTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(minHeight = 54.dp)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.Headline, color = colors.ink)
        if (note != null) Text(note, Modifier.padding(start = 10.dp), style = Type.Label, color = colors.muted)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(24.dp).clip(CircleShape).then(
                if (selected) Modifier.background(colors.primary) else Modifier.border(1.5.dp, colors.ink.copy(alpha = 0.22f), CircleShape),
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
        }
    }
}

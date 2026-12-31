package app.neptube.ui.components

import app.neptube.data.model.VideoItem
import java.util.Locale

fun formatDuration(totalSeconds: Long): String {
    if (totalSeconds < 0) return ""
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun formatTime(millis: Long): String = formatDuration((millis / 1000).coerceAtLeast(0))

fun formatCount(count: Long): String = when {
    count < 0 -> ""
    count < 1_000 -> count.toString()
    count < 10_000 -> trimmed(count / 1_000.0, "K")
    count < 1_000_000 -> "${count / 1_000}K"
    count < 10_000_000 -> trimmed(count / 1_000_000.0, "M")
    count < 1_000_000_000 -> "${count / 1_000_000}M"
    else -> trimmed(count / 1_000_000_000.0, "B")
}

private fun trimmed(value: Double, suffix: String): String {
    val text = String.format(Locale.US, "%.1f", value)
    return text.removeSuffix(".0") + suffix
}

/** "Channel · 1.2M views · 3 days ago", leaving out whatever is unknown. */
fun VideoItem.metaLine(includeChannel: Boolean = true): String = buildList {
    if (includeChannel && channelName.isNotBlank()) add(channelName)
    if (isLive) {
        if (viewCount > 0) add("${formatCount(viewCount)} watching")
    } else {
        if (viewCount >= 0) add("${formatCount(viewCount)} views")
        uploadedText?.takeIf { it.isNotBlank() }?.let(::add)
    }
}.joinToString(" · ")

fun formatSubscribers(count: Long): String = if (count < 0) "" else "${formatCount(count)} subscribers"

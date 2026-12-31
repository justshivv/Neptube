package app.neptube.data.google

import app.neptube.data.model.ChannelItem
import app.neptube.data.model.PlaylistItem
import app.neptube.data.model.VideoItem
import app.neptube.data.settings.GoogleProfile
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject

/*
 * Readers for the pages YouTube serves to a signed-in browser. The layout of these pages
 * changes often and differs between accounts, so nothing here walks a fixed path: each reader
 * looks for the item shapes it knows anywhere in the answer and takes what it finds.
 */

/** Every object stored under [key], at any depth. Items of a list come back in list order. */
internal fun JsonObject.findAll(key: String): List<JsonObject> {
    val found = ArrayList<JsonObject>()
    fun walk(node: Any?) {
        when (node) {
            is JsonObject -> for ((name, value) in node) {
                if (name == key && value is JsonObject) found += value
                walk(value)
            }
            is JsonArray -> node.forEach(::walk)
        }
    }
    walk(this)
    return found
}

private fun JsonObject.textOf(key: String): String? {
    // The parser hands back an empty object for a missing key, so look at what is really there.
    val node = when (val value = get(key)) {
        is String -> return value
        is JsonObject -> value
        else -> return null
    }
    node.getString("simpleText")?.let { return it }
    node.getString("content")?.let { return it }
    return node.getArray("runs")?.mapNotNull { (it as? JsonObject)?.getString("text") }?.joinToString("")?.takeIf { it.isNotEmpty() }
}

private fun String.absoluteUrl() = if (startsWith("//")) "https:$this" else this

/** The largest entry of a `thumbnails` or `sources` list. */
private fun JsonArray?.largest(): String? =
    this?.mapNotNull { it as? JsonObject }?.maxByOrNull { it.getInt("width", 0) }?.getString("url")?.absoluteUrl()

/** The image held directly under [key], in the older `{thumbnails: []}` form. */
private fun JsonObject.thumbnailOf(key: String): String? = getObject(key)?.getArray("thumbnails").largest()

/** The first image anywhere below this object, in the newer `{image: {sources: []}}` form. */
private fun JsonObject.imageBelow(): String? = findAll("image").firstNotNullOfOrNull { it.getArray("sources").largest() }

/** "29,836 views", "2.6M views" or "1.2K" to a number; -1 when the text holds none. */
internal fun countFromText(text: String?): Long {
    val match = Regex("""(\d[\d.,]*)\s*([KMB])?""", RegexOption.IGNORE_CASE).find(text ?: return -1) ?: return -1
    val digits = match.groupValues[1]
    val scale = when (match.groupValues[2].uppercase()) {
        "K" -> 1_000.0
        "M" -> 1_000_000.0
        "B" -> 1_000_000_000.0
        else -> return digits.filter(Char::isDigit).toLongOrNull() ?: -1
    }
    return ((digits.replace(",", "").toDoubleOrNull() ?: return -1) * scale).toLong()
}

private fun JsonObject.firstChannelId(): String? =
    findAll("browseEndpoint").firstNotNullOfOrNull { endpoint -> endpoint.getString("browseId")?.takeIf { it.startsWith("UC") } }

/** "1:02:03" or "4:05" to seconds; anything else to -1. */
internal fun clockToSeconds(text: String?): Long {
    val parts = text?.trim()?.split(':')?.map { it.toLongOrNull() ?: return -1 } ?: return -1
    if (parts.size !in 2..3) return -1
    return parts.fold(0L) { total, part -> total * 60 + part }
}

private fun JsonObject.lockupTitle(): String? =
    getObject("metadata")?.getObject("lockupMetadataViewModel")?.textOf("title")

/** Text parts of the lines under a lockup's title: channel, then views and age. */
private fun JsonObject.lockupRows(): List<List<String>> =
    findAll("contentMetadataViewModel").firstOrNull()?.getArray("metadataRows").orEmpty().map { row ->
        (row as? JsonObject)?.getArray("metadataParts").orEmpty().mapNotNull { (it as? JsonObject)?.textOf("text") }
    }

/**
 * Videos from any list page: a home feed, a playlist, search results. Three generations of
 * item are in use on YouTube at once, so all three are read. Ads and shorts shelves use other
 * item kinds and are left out simply by not being looked for.
 */
internal fun parseAccountVideos(json: JsonObject): List<VideoItem> {
    val feed = (json.findAll("videoRenderer") + json.findAll("gridVideoRenderer") + json.findAll("compactVideoRenderer")).mapNotNull { item ->
        val id = item.getString("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val byline = listOf("ownerText", "longBylineText", "shortBylineText").firstOrNull { item.textOf(it) != null }
        val live = item.findAll("metadataBadgeRenderer").any { it.getString("style") == "BADGE_STYLE_TYPE_LIVE_NOW" }
        VideoItem(
            id = id,
            title = item.textOf("title").orEmpty(),
            channelName = byline?.let { item.textOf(it) }.orEmpty(),
            channelId = byline?.let { item.getObject(it)?.firstChannelId() },
            thumbnailUrl = item.thumbnailOf("thumbnail") ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            channelAvatarUrl = item.findAll("channelThumbnailWithLinkRenderer").firstOrNull()?.thumbnailOf("thumbnail"),
            durationSeconds = clockToSeconds(item.textOf("lengthText")),
            viewCount = if (live) -1 else countFromText(item.textOf("viewCountText") ?: item.textOf("shortViewCountText")),
            uploadedText = item.textOf("publishedTimeText"),
            isLive = live,
        )
    }
    val classic = json.findAll("playlistVideoRenderer").mapNotNull { item ->
        val id = item.getString("videoId") ?: return@mapNotNull null
        // Deleted and private videos come back without an owner.
        val owner = item.textOf("shortBylineText") ?: return@mapNotNull null
        VideoItem(
            id = id,
            title = item.textOf("title").orEmpty(),
            channelName = owner,
            channelId = item.getObject("shortBylineText")?.firstChannelId(),
            thumbnailUrl = item.thumbnailOf("thumbnail") ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            durationSeconds = item.getString("lengthSeconds")?.toLongOrNull() ?: -1,
        )
    }
    val lockups = json.findAll("lockupViewModel").mapNotNull { item ->
        if (item.getString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return@mapNotNull null
        val id = item.getString("contentId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val rows = item.lockupRows()
        val owner = rows.firstOrNull()?.firstOrNull() ?: return@mapNotNull null
        val facts = rows.getOrNull(1).orEmpty()
        VideoItem(
            id = id,
            title = item.lockupTitle().orEmpty(),
            channelName = owner,
            channelId = item.getObject("metadata")?.firstChannelId(),
            thumbnailUrl = item.getObject("contentImage")?.imageBelow() ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            channelAvatarUrl = item.findAll("avatarViewModel").firstOrNull()?.imageBelow(),
            durationSeconds = item.findAll("thumbnailBadgeViewModel").firstNotNullOfOrNull { badge ->
                clockToSeconds(badge.getString("text")).takeIf { it >= 0 }
            } ?: -1,
            viewCount = countFromText(facts.firstOrNull()),
            uploadedText = facts.lastOrNull()?.takeIf { facts.size > 1 },
        )
    }
    return (feed + classic + lockups).distinctBy { it.id }
}

internal fun parseAccountPlaylists(json: JsonObject): List<PlaylistItem> {
    val lockups = json.findAll("lockupViewModel").mapNotNull { item ->
        if (item.getString("contentType") != "LOCKUP_CONTENT_TYPE_PLAYLIST") return@mapNotNull null
        val id = item.getString("contentId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        PlaylistItem(
            id = id,
            title = item.lockupTitle().orEmpty(),
            thumbnailUrl = item.getObject("contentImage")?.imageBelow(),
            videoCount = item.findAll("thumbnailBadgeViewModel").firstNotNullOfOrNull { badge ->
                badge.getString("text")?.filter(Char::isDigit)?.toLongOrNull()
            } ?: -1,
        )
    }
    val classic = (json.findAll("gridPlaylistRenderer") + json.findAll("playlistRenderer")).mapNotNull { item ->
        val id = item.getString("playlistId") ?: return@mapNotNull null
        PlaylistItem(
            id = id,
            title = item.textOf("title").orEmpty(),
            thumbnailUrl = item.thumbnailOf("thumbnail") ?: item.findAll("thumbnail").firstNotNullOfOrNull { it.getArray("thumbnails").largest() },
            videoCount = (item.textOf("videoCountText") ?: item.getString("videoCount"))?.filter(Char::isDigit)?.toLongOrNull() ?: -1,
        )
    }
    return (lockups + classic).filter { it.title.isNotBlank() }.distinctBy { it.id }
}

internal fun parseAccountChannels(json: JsonObject): List<ChannelItem> =
    (json.findAll("channelRenderer") + json.findAll("gridChannelRenderer")).mapNotNull { item ->
        val id = item.getString("channelId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val name = item.textOf("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        ChannelItem(id = id, name = name, avatarUrl = item.thumbnailOf("thumbnail"))
    }.distinctBy { it.id }

/** The handle for the next page of a list, when there is one. */
internal fun parseBrowseContinuation(json: JsonObject): String? =
    (json.findAll("continuationItemRenderer") + json.findAll("continuationItemViewModel"))
        .flatMap { it.findAll("continuationCommand") }
        .mapNotNull { it.getString("token")?.takeIf(String::isNotBlank) }
        .lastOrNull()

/** YouTube says in every answer whether it treated the request as signed in. */
internal fun parseSignedIn(json: JsonObject): Boolean =
    json.getObject("responseContext")?.getArray("serviceTrackingParams").orEmpty()
        .flatMap { (it as? JsonObject)?.getArray("params").orEmpty() }
        .any { (it as? JsonObject)?.getString("key") == "logged_in" && it.getString("value") == "1" }

internal fun parseProfile(json: JsonObject): GoogleProfile? {
    val header = json.findAll("activeAccountHeaderRenderer").firstOrNull() ?: return null
    val name = header.textOf("accountName")?.takeIf { it.isNotBlank() } ?: return null
    return GoogleProfile(name, header.thumbnailOf("accountPhoto"))
}

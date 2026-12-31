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

/** The largest image in a `thumbnails` or `sources` list found under this object. */
private fun JsonObject.bestImage(): String? {
    val lists = findAll("thumbnail").mapNotNull { it.getArray("thumbnails") } +
        listOfNotNull(getArray("thumbnails")) +
        findAll("image").mapNotNull { it.getArray("sources") }
    return lists.firstOrNull { it.isNotEmpty() }
        ?.mapNotNull { it as? JsonObject }
        ?.maxByOrNull { it.getInt("width", 0) }
        ?.getString("url")
        ?.absoluteUrl()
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

internal fun parseAccountVideos(json: JsonObject): List<VideoItem> {
    val classic = json.findAll("playlistVideoRenderer").mapNotNull { item ->
        val id = item.getString("videoId") ?: return@mapNotNull null
        // Deleted and private videos come back without an owner.
        val owner = item.textOf("shortBylineText") ?: return@mapNotNull null
        VideoItem(
            id = id,
            title = item.textOf("title").orEmpty(),
            channelName = owner,
            channelId = item.getObject("shortBylineText")?.firstChannelId(),
            thumbnailUrl = item.bestImage() ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            durationSeconds = item.getString("lengthSeconds")?.toLongOrNull() ?: -1,
        )
    }
    val lockups = json.findAll("lockupViewModel").mapNotNull { item ->
        if (item.getString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return@mapNotNull null
        val id = item.getString("contentId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val rows = item.lockupRows()
        val owner = rows.firstOrNull()?.firstOrNull() ?: return@mapNotNull null
        VideoItem(
            id = id,
            title = item.lockupTitle().orEmpty(),
            channelName = owner,
            channelId = item.getObject("metadata")?.firstChannelId(),
            thumbnailUrl = item.getObject("contentImage")?.bestImage() ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            durationSeconds = item.findAll("thumbnailBadgeViewModel").firstNotNullOfOrNull { badge ->
                clockToSeconds(badge.getString("text")).takeIf { it >= 0 }
            } ?: -1,
            uploadedText = rows.getOrNull(1)?.lastOrNull()?.takeIf { rows[1].size > 1 },
        )
    }
    return (classic + lockups).distinctBy { it.id }
}

internal fun parseAccountPlaylists(json: JsonObject): List<PlaylistItem> {
    val lockups = json.findAll("lockupViewModel").mapNotNull { item ->
        if (item.getString("contentType") != "LOCKUP_CONTENT_TYPE_PLAYLIST") return@mapNotNull null
        val id = item.getString("contentId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        PlaylistItem(
            id = id,
            title = item.lockupTitle().orEmpty(),
            thumbnailUrl = item.getObject("contentImage")?.bestImage(),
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
            thumbnailUrl = item.bestImage(),
            videoCount = (item.textOf("videoCountText") ?: item.getString("videoCount"))?.filter(Char::isDigit)?.toLongOrNull() ?: -1,
        )
    }
    return (lockups + classic).filter { it.title.isNotBlank() }.distinctBy { it.id }
}

internal fun parseAccountChannels(json: JsonObject): List<ChannelItem> =
    (json.findAll("channelRenderer") + json.findAll("gridChannelRenderer")).mapNotNull { item ->
        val id = item.getString("channelId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val name = item.textOf("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        ChannelItem(id = id, name = name, avatarUrl = item.bestImage())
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
    return GoogleProfile(name, header.getObject("accountPhoto")?.bestImage() ?: header.bestImage())
}

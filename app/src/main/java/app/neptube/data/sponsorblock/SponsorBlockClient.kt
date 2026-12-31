package app.neptube.data.sponsorblock

import app.neptube.data.model.SkipSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest

/**
 * Fetches crowd-sourced skip segments from SponsorBlock.
 *
 * Uses the hash-prefix endpoint: only the first four hex characters of the video id's SHA-256
 * are sent, and the matching video is picked out locally, so the server never learns exactly
 * which video is being watched.
 */
class SponsorBlockClient(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun segments(videoId: String, categories: Set<String>): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (categories.isEmpty()) return@withContext emptyList()

        val prefix = sha256(videoId).take(4)
        val url = "$BASE_URL/api/skipSegments/$prefix".toHttpUrl().newBuilder()
            .addQueryParameter("categories", categories.joinToString(",", "[", "]") { "\"$it\"" })
            .addQueryParameter("actionTypes", "[\"skip\"]")
            .build()

        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            // 404 means nobody has submitted segments for any video with this prefix.
            if (!response.isSuccessful) return@withContext emptyList()
            val videos = json.decodeFromString<List<HashedVideo>>(response.body.string())
            videos.firstOrNull { it.videoID == videoId }?.segments.orEmpty()
                .filter { it.segment.size == 2 && it.segment[1] > it.segment[0] }
                .map { SkipSegment((it.segment[0] * 1000).toLong(), (it.segment[1] * 1000).toLong(), it.category) }
                .sortedBy { it.startMs }
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }

    @Serializable
    private data class HashedVideo(val videoID: String, val segments: List<Segment> = emptyList())

    @Serializable
    private data class Segment(val segment: List<Double> = emptyList(), val category: String = "")

    private companion object {
        const val BASE_URL = "https://sponsor.ajay.app"
    }
}

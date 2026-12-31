package app.neptube

import app.neptube.data.youtube.parseShortsSequence
import com.grack.nanojson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsFeedParsingTest {
    @Test
    fun readsIdsFramesAndTheContinuation() {
        val json = JsonParser.`object`().from(
            """
            {
              "entries": [
                {"command": {"reelWatchEndpoint": {"videoId": "aaaaaaaaaaa", "thumbnail": {"thumbnails": [{"url": "https://i.ytimg.com/vi/aaaaaaaaaaa/frame0.jpg", "width": 1080, "height": 1920}]}}}},
                {"command": {"reelWatchEndpoint": {"videoId": "bbbbbbbbbbb"}}},
                {"command": {"reelWatchEndpoint": {"videoId": "aaaaaaaaaaa"}}},
                {"command": {"somethingElse": {}}},
                {"command": {"reelWatchEndpoint": {"videoId": ""}}}
              ],
              "continuationEndpoint": {"continuationCommand": {"token": "NEXT"}}
            }
            """.trimIndent(),
        )
        val page = parseShortsSequence(json)

        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), page.items.map { it.id })
        assertEquals("https://i.ytimg.com/vi/aaaaaaaaaaa/frame0.jpg", page.items[0].thumbnailUrl)
        assertEquals("https://i.ytimg.com/vi/bbbbbbbbbbb/oar2.jpg", page.items[1].thumbnailUrl)
        assertTrue(page.items.all { it.isShort })
        assertEquals("NEXT", page.continuation)
    }

    @Test
    fun anEmptyAnswerIsAnEmptyPage() {
        val page = parseShortsSequence(JsonParser.`object`().from("{}"))
        assertTrue(page.items.isEmpty())
        assertNull(page.continuation)
    }
}

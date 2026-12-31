package app.neptube

import app.neptube.data.google.GoogleAccount
import app.neptube.data.google.clockToSeconds
import app.neptube.data.google.countFromText
import app.neptube.data.google.parseAccountChannels
import app.neptube.data.google.parseAccountPlaylists
import app.neptube.data.google.parseAccountVideos
import app.neptube.data.google.parseBrowseContinuation
import app.neptube.data.google.parseProfile
import app.neptube.data.google.parseSignedIn
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTest {
    private fun json(text: String): JsonObject = JsonParser.`object`().from(text)

    @Test
    fun aSessionNeedsOneOfTheApiCookies() {
        assertTrue(GoogleAccount.isSignedInSession("PREF=f6=1; SAPISID=abc; LOGIN_INFO=x"))
        assertTrue(GoogleAccount.isSignedInSession("__Secure-3PAPISID=abc"))
        assertFalse(GoogleAccount.isSignedInSession("PREF=f6=1; VISITOR_INFO1_LIVE=abc; NOTSAPISID=1"))
        assertFalse(GoogleAccount.isSignedInSession("SAPISID="))
        assertFalse(GoogleAccount.isSignedInSession(null))
    }

    @Test
    fun authorizationIsTheHashYouTubePagesSend() {
        val header = GoogleAccount.sessionAuthorization("PREF=1; SAPISID=abc/DEF_123; __Secure-1PAPISID=one-P", 1_700_000_000)
        assertEquals("SAPISIDHASH 1700000000_d348e3cbc57ad4a9c7ba0fda856efe4edf39af42 SAPISID1PHASH 1700000000_f1c3b1d775fcd1bae8d6a0e1808c38ca76a96339", header)
        assertNull(GoogleAccount.sessionAuthorization("PREF=1", 1_700_000_000))
    }

    @Test
    fun readsVideosFromARealPlaylistPage() {
        val page = json(javaClass.getResource("/playlist-page.json")!!.readText())
        val videos = parseAccountVideos(page)

        assertEquals(listOf("GvgqDSnpRQM", "V4DDt30Aat4", "XDgC4FMftpg"), videos.map { it.id })
        val first = videos.first()
        assertEquals("Andrew Willis, Skatepark Engineer", first.title)
        assertEquals("Google Search Stories", first.channelName)
        assertEquals("UCvceBgMIpKb4zK1ss-Sh90w", first.channelId)
        assertEquals(90, first.durationSeconds)
        assertTrue(first.thumbnailUrl!!.startsWith("https://i.ytimg.com/vi/GvgqDSnpRQM/"))

        assertNotNull(parseBrowseContinuation(page))
        assertFalse(parseSignedIn(page))
    }

    @Test
    fun readsVideosFromARealFeedPage() {
        val videos = parseAccountVideos(json(javaClass.getResource("/video-list-page.json")!!.readText()))

        assertEquals(3, videos.size)
        val first = videos.first()
        assertEquals("i02ogbpGlyw", first.id)
        assertEquals("Folding Bikes - Bikepacking for World Touring!", first.title)
        assertEquals("hobocyclist", first.channelName)
        assertEquals("UCj2e4WJGenNP6botVgAo0VA", first.channelId)
        assertEquals(374, first.durationSeconds)
        assertEquals(29_836, first.viewCount)
        assertEquals("4 years ago", first.uploadedText)
        assertTrue(first.thumbnailUrl!!.startsWith("https://i.ytimg.com/vi/i02ogbpGlyw/"))
        assertTrue(first.channelAvatarUrl!!.startsWith("https://yt3.ggpht.com/"))
    }

    @Test
    fun countText() {
        assertEquals(29_836, countFromText("29,836 views"))
        assertEquals(2_600_000, countFromText("2.6M views"))
        assertEquals(29_000, countFromText("29K views"))
        assertEquals(-1, countFromText("No views"))
        assertEquals(-1, countFromText(null))
    }

    @Test
    fun readsTheOlderPlaylistRowsAndSkipsRemovedVideos() {
        val page = json(
            """
            {"contents": [
              {"playlistVideoRenderer": {"videoId": "aaaaaaaaaaa", "title": {"runs": [{"text": "Kept"}]}, "lengthSeconds": "125",
                "shortBylineText": {"runs": [{"text": "Owner", "navigationEndpoint": {"browseEndpoint": {"browseId": "UCowner"}}}]},
                "thumbnail": {"thumbnails": [{"url": "//i.ytimg.com/small.jpg", "width": 120}, {"url": "//i.ytimg.com/big.jpg", "width": 480}]}}},
              {"playlistVideoRenderer": {"videoId": "bbbbbbbbbbb", "title": {"simpleText": "[Deleted video]"}}}
            ]}
            """,
        )
        val videos = parseAccountVideos(page)
        assertEquals(1, videos.size)
        assertEquals("Kept", videos[0].title)
        assertEquals("Owner", videos[0].channelName)
        assertEquals("UCowner", videos[0].channelId)
        assertEquals(125, videos[0].durationSeconds)
        assertEquals("https://i.ytimg.com/big.jpg", videos[0].thumbnailUrl)
    }

    @Test
    fun readsSubscriptions() {
        val page = json(
            """
            {"responseContext": {"serviceTrackingParams": [{"params": [{"key": "logged_in", "value": "1"}]}]},
             "contents": {"shelf": {"items": [
              {"channelRenderer": {"channelId": "UCone", "title": {"simpleText": "One"}, "thumbnail": {"thumbnails": [{"url": "//yt3.ggpht.com/one=s88", "width": 88}]}}},
              {"channelRenderer": {"channelId": "UCtwo", "title": {"simpleText": "Two"}}},
              {"channelRenderer": {"channelId": "UCone", "title": {"simpleText": "One again"}}},
              {"continuationItemRenderer": {"continuationEndpoint": {"continuationCommand": {"token": "NEXT"}}}}
             ]}}}
            """,
        )
        val channels = parseAccountChannels(page)
        assertEquals(listOf("UCone", "UCtwo"), channels.map { it.id })
        assertEquals("One", channels[0].name)
        assertEquals("https://yt3.ggpht.com/one=s88", channels[0].avatarUrl)
        assertEquals("NEXT", parseBrowseContinuation(page))
        assertTrue(parseSignedIn(page))
    }

    @Test
    fun readsPlaylistsAndLeavesVideosOut() {
        val page = json(
            """
            {"items": [
              {"lockupViewModel": {"contentId": "PLmine", "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                "contentImage": {"collectionThumbnailViewModel": {"primaryThumbnail": {"thumbnailViewModel": {
                  "image": {"sources": [{"url": "https://i.ytimg.com/vi/x/hq.jpg", "width": 480}]},
                  "overlays": [{"thumbnailOverlayBadgeViewModel": {"thumbnailBadges": [{"thumbnailBadgeViewModel": {"text": "12 videos"}}]}}]}}}},
                "metadata": {"lockupMetadataViewModel": {"title": {"content": "Road trips"}}}}},
              {"lockupViewModel": {"contentId": "vvvvvvvvvvv", "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                "metadata": {"lockupMetadataViewModel": {"title": {"content": "A video"}}}}}
            ]}
            """,
        )
        val playlists = parseAccountPlaylists(page)
        assertEquals(1, playlists.size)
        assertEquals("PLmine", playlists[0].id)
        assertEquals("Road trips", playlists[0].title)
        assertEquals(12, playlists[0].videoCount)
        assertEquals("https://i.ytimg.com/vi/x/hq.jpg", playlists[0].thumbnailUrl)
    }

    @Test
    fun readsWhoIsSignedIn() {
        val menu = json(
            """
            {"actions": [{"openPopupAction": {"popup": {"multiPageMenuRenderer": {"header": {"activeAccountHeaderRenderer": {
              "accountName": {"simpleText": "Sample Viewer"},
              "accountPhoto": {"thumbnails": [{"url": "https://yt3.ggpht.com/me=s108", "width": 108}]}}}}}}}]}
            """,
        )
        val profile = parseProfile(menu)!!
        assertEquals("Sample Viewer", profile.name)
        assertEquals("https://yt3.ggpht.com/me=s108", profile.avatarUrl)
        assertNull(parseProfile(json("""{"actions": []}""")))
    }

    @Test
    fun clockText() {
        assertEquals(90, clockToSeconds("1:30"))
        assertEquals(3723, clockToSeconds("1:02:03"))
        assertEquals(-1, clockToSeconds("LIVE"))
        assertEquals(-1, clockToSeconds(null))
    }
}

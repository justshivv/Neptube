package app.neptube

import app.neptube.data.model.AudioKind
import app.neptube.data.model.AudioOption
import app.neptube.data.model.StreamDetails
import app.neptube.data.model.StreamOption
import app.neptube.data.model.qualityTier
import app.neptube.data.youtube.uploadLabel
import app.neptube.player.fileHeights
import app.neptube.player.files
import app.neptube.player.playsFromFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamChoiceTest {
    private fun details(video: List<StreamOption>, audio: List<AudioOption>) = StreamDetails(
        video = SampleVideos[0],
        descriptionHtml = "",
        likeCount = 0,
        subscriberCount = 0,
        hlsUrl = null,
        dashUrl = null,
        videoStreams = video,
        audioStreams = audio,
        captions = emptyList(),
        related = emptyList(),
    )

    private fun picture(height: Int, codec: String = "avc1") =
        StreamOption("https://example.invalid/v$height$codec", height, 30, "video/mp4", codec, height * 4000, videoOnly = true)

    private fun sound(name: String, kind: AudioKind, bitrate: Int = 128_000) =
        AudioOption("https://example.invalid/a-$name", "audio/mp4", "mp4a", bitrate, kind, name)

    @Test
    fun originalSoundBeatsADubEvenAtALowerBitrate() {
        val files = details(
            listOf(picture(720)),
            listOf(sound("en", AudioKind.Alternative, 160_000), sound("hi", AudioKind.Original, 128_000), sound("es", AudioKind.Alternative)),
        ).files(maxHeight = 0)
        assertEquals("hi", files?.audio?.language)
    }

    @Test
    fun aDubIsOnlyPlayedWhenThereIsNothingElse() {
        val only = details(listOf(picture(720)), listOf(sound("en", AudioKind.Alternative))).files(0)
        assertEquals("en", only?.audio?.language)

        val unlabelled = details(listOf(picture(720)), listOf(sound("en", AudioKind.Alternative, 160_000), sound("und", AudioKind.Only))).files(0)
        assertEquals("und", unlabelled?.audio?.language)
    }

    @Test
    fun pictureStaysWithinTheChosenHeight() {
        val streams = listOf(picture(2160, "vp9"), picture(1080, "vp9"), picture(1080), picture(480))
        assertEquals("https://example.invalid/v1080avc1", details(streams, emptyList()).files(1080)?.video?.url)
        assertEquals(2160, details(streams, emptyList()).files(0)?.video?.height)
        assertNull(details(emptyList(), emptyList()).files(0))
    }

    @Test
    fun aQualityIsNamedByItsTierNotItsHeight() {
        assertEquals(1080, qualityTier(1920, 1080))
        // Wider than 16:9, so shorter than 1080, yet still what everyone calls 1080p.
        assertEquals(1080, qualityTier(1920, 960))
        // Upright.
        assertEquals(1080, qualityTier(1080, 1920))
        assertEquals(720, qualityTier(1280, 720))
        assertEquals(480, qualityTier(854, 480))
        assertEquals(480, qualityTier(640, 480))
        assertEquals(2160, qualityTier(3840, 2160))
        assertEquals(720, qualityTier(0, 720))
    }

    @Test
    fun aDubbedVideoPlaysFromFilesAndOffersEveryQuality() {
        val streams = listOf(picture(1080), picture(1080, "vp9"), picture(720), picture(360))
        val dubbed = details(streams, listOf(sound("hi", AudioKind.Original), sound("en", AudioKind.Alternative)))
        assertTrue(dubbed.playsFromFiles(preferFiles = false))
        assertEquals(listOf(1080, 720, 360), dubbed.fileHeights())
        // Choosing a lower quality is choosing another file.
        assertEquals("https://example.invalid/v720avc1", dubbed.files(720)?.video?.url)

        val plain = details(streams, listOf(sound("und", AudioKind.Only))).copy(dashUrl = "https://example.invalid/manifest.mpd")
        assertFalse(plain.playsFromFiles(preferFiles = false))
        assertTrue(plain.playsFromFiles(preferFiles = true))
    }

    @Test
    fun aMachineDateBecomesAnAge() {
        val now = 1_800_000_000_000
        val day = 24 * 60 * 60 * 1000L
        assertEquals("1 week ago", uploadLabel("2026-12-24T07:54:30-08:00", now - 7 * day, now))
        assertEquals("3 hours ago", uploadLabel(null, now - 3 * 60 * 60 * 1000L, now))
        assertEquals("2 years ago", uploadLabel("2024-01-01", now - 800 * day, now))
        // Text that is already readable is kept.
        assertEquals("3 days ago", uploadLabel("3 days ago", now - 3 * day, now))
        assertNull(uploadLabel(null, null, now))
    }
}

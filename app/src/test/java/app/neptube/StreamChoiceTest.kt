package app.neptube

import app.neptube.data.model.AudioKind
import app.neptube.data.model.AudioOption
import app.neptube.data.model.StreamDetails
import app.neptube.data.model.StreamOption
import app.neptube.player.files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}

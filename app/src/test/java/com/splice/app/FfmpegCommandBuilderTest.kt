package com.splice.app

import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.engine.processor.FfmpegCommandBuilder
import com.splice.app.engine.processor.MediaMetadataTag
import com.splice.app.engine.processor.TrimRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCommandBuilderTest {

    @Test
    fun `builds mp3 command with trim and bitrate metadata`() {
        val cmd = FfmpegCommandBuilder.buildCommand(
            inputPath = "file:///tmp/in.mp4",
            outputPath = "/tmp/out.mp3",
            format = MediaFormat.MP3,
            quality = OutputQuality.AUDIO_192,
            trim = TrimRange(startMs = 10_000L, endMs = 70_000L),
            metadata = MediaMetadataTag(title = "Podcast Eps 1", artist = "Splice")
        )
        assertTrue(cmd.contains("-ss"))
        assertTrue(cmd.contains("-to"))
        assertTrue(cmd.contains("libmp3lame"))
        assertTrue(cmd.contains("192k"))
        assertTrue(cmd.contains("title=Podcast Eps 1"))
    }

    @Test
    fun `downgrades quality cleanly under low storage guard`() {
        assertEquals(OutputQuality.AUDIO_128, OutputQuality.downgradeForLowStorage(OutputQuality.AUDIO_320))
        assertEquals(OutputQuality.AUDIO_128, OutputQuality.downgradeForLowStorage(OutputQuality.AUDIO_192))
        assertEquals(OutputQuality.VIDEO_480P, OutputQuality.downgradeForLowStorage(OutputQuality.VIDEO_1080P))
        assertEquals(OutputQuality.VIDEO_480P, OutputQuality.downgradeForLowStorage(OutputQuality.VIDEO_720P))
    }
}

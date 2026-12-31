package de.luma.gallery.data

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class VideoCompositionTest {
    private val source = GalleryMedia("v", Uri.parse("content://media/external/video/media/1"), "A.mp4", "Camera", 0, true, 10_000)
    @Test fun completeTimelineRoundTripsWithOrderTimingAndOldProjectsRemainReadable() {
        val extra = VideoClip("extra", source.copy(id = "second", uri = Uri.parse("content://test/second")), 1000, 5000, speed = 2f, volume = .3f)
        val recipe = VideoRecipe(500, 3500, speed = .5f, brightness = .2f, contrast = .3f, saturation = -.2f,
            caption = PhotoText("caption", "Two\nlines"), extraClips = listOf(extra), clipOrder = listOf("extra", "primary"),
            music = VideoMusic("content://test/audio", "Song", 4000, .4f), fadeInMs = 1000, fadeOutMs = 2000, outputHeight = 720, bitrate = 3_000_000, transitionMs = 800)
        assertEquals(recipe, RecipeJson.readVideo(RecipeJson.video(recipe)))
        assertEquals(listOf("extra", "primary"), recipe.orderedClips(source).map { it.id })
        assertEquals(8000L, recipe.outputDuration(source))
        assertTrue(recipe.isValid(source.durationMs))
        assertFalse(recipe.copy(extraClips = listOf(extra.copy(endMs = 20_000))).isValid(source.durationMs))
        assertEquals(VideoRecipe(0, 2000, true), RecipeJson.readVideo("""{"version":1,"start":0,"end":2000,"mute":true}"""))
        assertTrue(runCatching { RecipeJson.readVideo("""{"version":3}""") }.isFailure)
    }
    @Test fun pcmVolumeAndFadesPreserveStereoTimingAndClampAmplifiedFloatSamples() {
        val processor = VolumeAudioProcessor(.5f, 2000, 1000, 1000)
        processor.configure(AudioProcessor.AudioFormat(1000, 2, C.ENCODING_PCM_16BIT)); processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val input = ByteBuffer.allocateDirect(8000).order(ByteOrder.nativeOrder())
        repeat(4000) { input.putShort(10_000) }; input.flip(); processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())
        assertEquals(0, output.getShort(0).toInt())
        assertEquals(2500, output.getShort(500 * 4).toInt())
        assertEquals(output.getShort(500 * 4), output.getShort(500 * 4 + 2))
        assertEquals(5000, output.getShort(1000 * 4).toInt())
        assertEquals(2500, output.getShort(1500 * 4).toInt())
        processor.flush(AudioProcessor.StreamMetadata(1_500_000))
        val seeked = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).putShort(10_000).putShort(10_000).apply { flip() }
        processor.queueInput(seeked)
        assertEquals(2500, processor.output.order(ByteOrder.nativeOrder()).getShort(0).toInt())
        val trimmed = VolumeAudioProcessor(1f, 2000, 1000, originUs = 4_000_000)
        trimmed.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT)); trimmed.flush(AudioProcessor.StreamMetadata(4_500_000))
        trimmed.queueInput(ByteBuffer.allocateDirect(2).order(ByteOrder.nativeOrder()).putShort(10_000).apply { flip() })
        assertEquals(5000, trimmed.output.order(ByteOrder.nativeOrder()).getShort(0).toInt())
        val float = VolumeAudioProcessor(2f, 1000)
        float.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_FLOAT)); float.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val samples = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).putFloat(.8f).putFloat(-.8f).apply { flip() }
        float.queueInput(samples)
        val actual = float.output.order(ByteOrder.nativeOrder())
        assertEquals(1f, actual.float, 0f); assertEquals(-1f, actual.float, 0f)
    }
    @Test fun sharedCompositionKeepsClippedDurationsAndBoundsMusicToTimeline() {
        val extra = VideoClip("second", source.copy(uri = Uri.parse("content://test/second")), 1000, 5000, speed = 2f)
        val recipe = VideoRecipe(0, 3000, extraClips = listOf(extra),
            music = VideoMusic("content://test/song", "Long song", 60_000), transitionMs = 500)
        val composition = VideoCompositionFactory.create(source, recipe, SourceInfo(1920, 1080))
        assertEquals(2, composition.sequences.size)
        val clips = composition.sequences[0].editedMediaItems
        assertEquals(2, clips.size)
        assertEquals(androidx.media3.common.audio.SpeedProvider.DEFAULT, clips[1].speedProvider)
        assertEquals(2f, (clips[1].effects.videoEffects.first() as androidx.media3.effect.TimestampAdjustment).speedProvider.getSpeed(0), 0f)
        assertTrue(clips[1].effects.audioProcessors.first() is androidx.media3.common.audio.SpeedChangingAudioProcessor)
        assertEquals(10_000_000L, clips[0].durationUs)
        assertEquals(3000L, clips[0].mediaItem.clippingConfiguration.endPositionMs)
        assertEquals(1000L, clips[1].mediaItem.clippingConfiguration.startPositionMs)
        assertTrue(clips.all { clip -> clip.effects.videoEffects.any { it is VideoFade } })
        val second = clips[1].effects.videoEffects.filterIsInstance<VideoFade>().single()
        assertEquals(0f, second.getMatrix(3_000_000, false)[0], 0f)
        assertEquals(1f, second.getMatrix(4_000_000, false)[0], 0f)
        val faded = VideoCompositionFactory.create(source, recipe.copy(extraClips = listOf(extra, extra.copy(id = "third")), fadeInMs = 1000, fadeOutMs = 1000, transitionMs = 0), SourceInfo(1920, 1080))
        // Die Blenden liegen auf dem fertig gemischten Ton, nicht zusätzlich auf den Clips
        assertTrue(faded.sequences.flatMap { it.editedMediaItems }.none { item -> item.effects.audioProcessors.size > (if (item.speedProvider.getSpeed(0) == 1f) 1 else 2) })
        assertEquals(1, faded.effects.audioProcessors.size)
        val audio = composition.sequences[1]
        assertTrue(audio.isLooping)
        assertEquals(setOf(C.TRACK_TYPE_AUDIO), audio.trackTypes)
        assertTrue(audio.editedMediaItems.single().removeVideo)
        assertEquals(5000L, audio.editedMediaItems.single().mediaItem.clippingConfiguration.endPositionMs)
        assertEquals(60_000_000L, audio.editedMediaItems.single().durationUs)
    }
    @Test fun transitionUsesOutputTimeAndDoesNotConsumeTheMiddleOfShortClips() {
        val fade = VideoFade(1000, 2000)
        assertEquals(0f, fade.gain(0), 0f)
        assertEquals(.5f, fade.gain(250_000), .001f)
        assertEquals(1f, fade.gain(500_000), 0f)
        assertEquals(.5f, fade.gain(750_000), .001f)
        assertEquals(0f, fade.gain(1_000_000), 0f)
        val matrix = fade.getMatrix(250_000, false)
        assertEquals(.5f, matrix[0], 0f); assertEquals(.5f, matrix[5], 0f)
        assertEquals(.5f, matrix[10], 0f); assertEquals(1f, matrix[15], 0f)
        assertEquals(1f, VideoFade(1000, 0).gain(0), 0f)
        assertEquals(80_000_012L, VideoClip("long", source.copy(durationMs = 60_000_000), endMs = 20_000_003, speed = .25f).outputDurationMs)
        assertFalse(VideoRecipe(0, 100_000_000).isValid(100_000_000))
        assertTrue(runCatching { VideoMusic("content://test/music", "overflow", Long.MAX_VALUE) }.isFailure)
    }
    @Test fun unknownVideoDurationCanBeDisplayedWithoutMakingAnExportableTimeline() {
        val unknown = source.copy(durationMs = 0)
        val recipe = VideoRecipe(0, 0)
        val clips = recipe.orderedClips(unknown)
        assertEquals(1, clips.size)
        assertEquals(0L, clips.single().outputDurationMs)
        assertFalse(clips.single().valid())
        assertFalse(recipe.isValid(0))
        assertFalse(recipe.copy(endMs = 1000).isValid(Long.MAX_VALUE))
    }
    @Test fun exportJournalPreservesBatchAndResumePositionWithoutFutureVersionFallback() {
        val photo = source.copy(isVideo = false, durationMs = 0)
        val request = ExportRequest(items = listOf(photo, photo.copy(id = "two")), photo = PhotoRecipe(exposure = .5f), completed = 1)
        assertEquals(request, ExportRequest.read(request.json()))
        assertTrue(runCatching { ExportRequest.read(request.json().replace("\"version\":1", "\"version\":2")) }.isFailure)
        assertTrue(runCatching { request.copy(completed = 3) }.isFailure)
        assertTrue(runCatching { ExportRequest(items = listOf(source), photo = PhotoRecipe()) }.isFailure)
    }
    private fun mapped(adjustment: androidx.media3.effect.TimestampAdjustment, inputUs: Long): Long { var result = -1L; adjustment.timestampMap.calculateOutputTimeUs(inputUs) { result = it }; return result }
    @Test fun exportSpeedOfLaterClipsKeepsTheirTimelinePositionAndNeedsNoAudioTrack() {
        val second = VideoClip("second", source.copy(id = "second", uri = Uri.parse("content://test/second")), 0, 4000, speed = 2f, mute = true)
        val recipe = VideoRecipe(0, 10_000, mute = true, extraClips = listOf(second), transitionMs = 500)
        val clips = VideoCompositionFactory.create(source, recipe, SourceInfo(1920, 1080)).sequences.single().editedMediaItems
        assertTrue(clips[0].effects.videoEffects.none { it is androidx.media3.effect.TimestampAdjustment })
        val adjustment = clips[1].effects.videoEffects.first() as androidx.media3.effect.TimestampAdjustment
        assertEquals(10_000_000L, mapped(adjustment, 10_000_000))
        assertEquals(11_000_000L, mapped(adjustment, 12_000_000))
        assertEquals(12_000_000L, mapped(adjustment, 14_000_000))
        assertEquals(2_000_000L, adjustment.getDurationAfterEffectApplied(4_000_000))
        val fade = clips[1].effects.videoEffects.filterIsInstance<VideoFade>().single()
        assertEquals(0f, fade.getMatrix(mapped(adjustment, 10_000_000), false)[0], 0f)
        assertEquals(1f, fade.getMatrix(mapped(adjustment, 12_000_000), false)[0], 0f)
        val preview = VideoCompositionFactory.create(source, recipe, SourceInfo(1920, 1080), preview = true).sequences.single().editedMediaItems
        assertEquals(2f, preview[1].speedProvider.getSpeed(0), 0f)
        assertTrue(preview[1].effects.videoEffects.none { it is androidx.media3.effect.TimestampAdjustment })
    }
    @Test fun crossfadeChannelOffsetsIncludeGapsAndSpeedAdjustedDurations() {
        val a = VideoClip("a", source, 0, 4000); val b = VideoClip("b", source, 0, 4000, speed = 2f); val c = VideoClip("c", source, 0, 3000)
        val timeline = VideoRecipe(0, 4000, includeSource = false, extraClips = listOf(a, b, c), crossfadeMs = 1000).timeline(source)
        assertEquals(listOf(0L, 3000L, 4000L), timeline.map { it.startMs })
        assertEquals(listOf(0L, 3_000_000L, 4_000_000L), VideoCompositionFactory.clipOffsetsUs(timeline, true))
        assertEquals(listOf(0L, 4_000_000L, 6_000_000L), VideoCompositionFactory.clipOffsetsUs(timeline, false))
        assertEquals(3_500_000L, VideoEffects.speedAdjustedUs(4_000_000, 3_000_000, 2f))
    }
    @Test fun clipFadesFollowTimelinePositionInPreviewAndStartAtZeroInExport() {
        fun gain(processor: VolumeAudioProcessor, offsetUs: Long): Int {
            processor.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT)); processor.flush(AudioProcessor.StreamMetadata(offsetUs))
            processor.queueInput(ByteBuffer.allocateDirect(2).order(ByteOrder.nativeOrder()).putShort(10_000).apply { flip() })
            return processor.output.order(ByteOrder.nativeOrder()).getShort(0).toInt()
        }
        assertEquals(10_000, gain(VolumeAudioProcessor(1f, 5000, 0, 1000, originUs = 4_000_000), 4_000_000))
        assertEquals(5000, gain(VolumeAudioProcessor(1f, 5000, 1000, originUs = 4_000_000, speed = 2f), 2_250_000))
        assertEquals(0, gain(VolumeAudioProcessor(1f, 5000, 1000, originUs = 4_000_000, speed = 2f), 0))
        val track = VideoAudioTrack("t", VideoMusic("content://test/song", "Song", 20_000, 1f), timelineStartMs = 2000, lengthMs = 6000, fadeInMs = 1000)
        val composition = VideoCompositionFactory.create(source, VideoRecipe(0, 10_000, audioTracks = listOf(track)), SourceInfo(1920, 1080), preview = true)
        val processor = composition.sequences.last().editedMediaItems.first { it.effects.audioProcessors.isNotEmpty() }.effects.audioProcessors.single() as VolumeAudioProcessor
        assertEquals(5000, gain(processor, 2_500_000))
    }
    private fun masterGain(recipe: VideoRecipe, atMs: Int): Int {
        val processor = VideoCompositionFactory.create(source, recipe, SourceInfo(1920, 1080)).effects.audioProcessors.single()
        val input = ByteBuffer.allocateDirect(atMs * 2 + 2).order(ByteOrder.nativeOrder()).apply { while (hasRemaining()) putShort(10_000); flip() }
        processor.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT)); processor.flush(AudioProcessor.StreamMetadata(0)); processor.queueInput(input)
        return processor.output.order(ByteOrder.nativeOrder()).getShort(atMs * 2).toInt()
    }
    // Geteilter Clip: die Blende ist länger als der letzte Teil und läuft ohne Sprung über den Schnitt
    @Test fun masterFadesRunAcrossClipBoundaries() {
        val parts = listOf(VideoClip("a", source, 0, 4000), VideoClip("b", source, 0, 4000))
        val fadeOut = VideoRecipe(0, 4000, includeSource = false, extraClips = parts, fadeOutMs = 6000)
        assertEquals(10_000, masterGain(fadeOut, 1000)); assertEquals(6668, masterGain(fadeOut, 3999), 5); assertEquals(6666, masterGain(fadeOut, 4000), 5)
        val fadeIn = VideoRecipe(0, 4000, includeSource = false, extraClips = parts, fadeInMs = 6000)
        assertEquals(6665, masterGain(fadeIn, 3999), 5); assertEquals(6666, masterGain(fadeIn, 4000), 5); assertEquals(10_000, masterGain(fadeIn, 7000))
    }
    // Stummer Clip mit Musik: sie muss am Ende leiser werden statt abzubrechen; Keyframes gelten weiter
    @Test fun fadesReachTheMusicAndKeepKeyframes() {
        val music = VideoRecipe(0, 10_000, mute = true, music = VideoMusic("content://test/song", "Song", 60_000), fadeOutMs = 5000)
        assertEquals(10_000, masterGain(music, 4000)); assertEquals(5000, masterGain(music, 7500), 5); assertEquals(20, masterGain(music, 9990), 5)
        assertEquals(2500, masterGain(music.copy(keyframes = listOf(VideoKeyframe(0, volume = .5f))), 7500), 5)
    }
    private fun assertEquals(expected: Int, actual: Int, delta: Int) = assertEquals(expected.toFloat(), actual.toFloat(), delta.toFloat())
    @Test fun captionIsDrawnOnceForTheWholeTimeline() {
        val extra = VideoClip("second", source.copy(uri = Uri.parse("content://test/second")), 0, 4000)
        val recipe = VideoRecipe(0, 4000, caption = PhotoText("caption", "Hi", background = true), extraClips = listOf(extra), crossfadeMs = 1000)
        val composition = VideoCompositionFactory.create(source, recipe, SourceInfo(1920, 1080))
        assertTrue(composition.sequences.flatMap { it.editedMediaItems }.none { item -> item.effects.videoEffects.any { it is androidx.media3.effect.OverlayEffect } })
        assertEquals(1, composition.effects.videoEffects.count { it is androidx.media3.effect.OverlayEffect })
        assertTrue(VideoEffects.visual(recipe).any { it is androidx.media3.effect.OverlayEffect })
    }
}

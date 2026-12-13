package com.example

import com.example.domain.voice.TextChunker
import com.example.service.voice.MediaAudioExtractor
import com.example.service.voice.Mp3AudioExporter
import com.example.service.voice.PcmWavCodec
import com.example.service.voice.VoiceQualityValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class ExampleUnitTest {

    @Test
    fun `TextChunker preserves short text and splits long text at sentence boundaries`() {
        assertTrue(TextChunker.splitForSynthesis("   ").isEmpty())

        val shortText = "Hello Chimex Voice."
        assertEquals(listOf(shortText), TextChunker.splitForSynthesis(shortText, maxCharsPerChunk = 100))

        val longScript = buildString {
            repeat(12) { idx ->
                append("Sentence number $idx brings studio clarity to every creator. ")
            }
        }
        val chunks = TextChunker.splitForSynthesis(longScript, maxCharsPerChunk = 180)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.length <= 180 })
        assertTrue(chunks.first().startsWith("Sentence number 0"))
    }

    @Test
    fun `PcmWavCodec round-trips WAV header and computes real waveform peaks`() {
        val sampleRate = 24_000
        val sampleCount = 2_400 // 100ms
        val pcmBuffer = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 18_000.0).toInt().toShort()
            pcmBuffer.putShort(s)
        }
        val rawPcm = pcmBuffer.array()
        val wavBytes = PcmWavCodec.createWavBytes(rawPcm, sampleRateHz = sampleRate, channels = 1, bitsPerSample = 16)
        assertEquals(44 + rawPcm.size, wavBytes.size)

        val decoded = PcmWavCodec.extractPcmFromWavOrRaw(wavBytes)
        assertEquals(sampleRate, decoded.sampleRateHz)
        assertEquals(1, decoded.channels)
        assertEquals(16, decoded.bitsPerSample)
        assertEquals(rawPcm.size, decoded.pcmBytes.size)

        val durationMs = PcmWavCodec.computeDurationMs(decoded.pcmBytes.size, sampleRate, 1, 16)
        assertEquals(100L, durationMs)

        val peaks = PcmWavCodec.computeWaveformPeaks(decoded.pcmBytes, barCount = 32)
        assertEquals(32, peaks.size)
        assertTrue(peaks.all { it in 0.15f..1.0f })
    }

    @Test
    fun `Mp3AudioExporter encodes synthetic WAV to valid MP3 file`() {
        val sampleRate = 24_000
        val sampleCount = 12_000 // 500ms
        val pcmBuffer = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val s = (sin(2.0 * PI * 523.25 * i / sampleRate) * 16_000.0).toInt().toShort()
            pcmBuffer.putShort(s)
        }
        val wavBytes = PcmWavCodec.createWavBytes(pcmBuffer.array(), sampleRateHz = sampleRate)
        val tmpWav = File.createTempFile("chimex_test_", ".wav")
        val tmpMp3 = File.createTempFile("chimex_test_", ".mp3")
        try {
            tmpWav.writeBytes(wavBytes)
            Mp3AudioExporter.encodeWavFileToMp3File(tmpWav, tmpMp3)
            val mp3Bytes = tmpMp3.readBytes()
            assertTrue("MP3 output should be non-empty", mp3Bytes.size > 512)
            // MPEG frame sync (0xFF 0xEx/0xFx) or ID3 tag header
            val b0 = mp3Bytes[0].toInt() and 0xFF
            val b1 = mp3Bytes[1].toInt() and 0xFF
            val hasMpegSync = b0 == 0xFF && (b1 and 0xE0) == 0xE0
            val hasId3 = b0 == 'I'.code && b1 == 'D'.code && (mp3Bytes[2].toInt() and 0xFF) == '3'.code
            assertTrue("Expected valid MPEG sync or ID3 header in MP3 bytes", hasMpegSync || hasId3)
        } finally {
            tmpWav.delete()
            tmpMp3.delete()
        }
    }

    @Test
    fun `VoiceQualityValidator rejects short and silent samples and accepts clean speech cadence`() {
        val sampleRate = 16_000

        // 1. Short 1s clip -> rejected
        val shortPcm = ByteBuffer.allocate(sampleRate * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleRate) {
            shortPcm.putShort((sin(2.0 * PI * 220.0 * i / sampleRate) * 12_000.0).toInt().toShort())
        }
        val shortReport = VoiceQualityValidator.analyzePcm16Mono(shortPcm.array(), sampleRate)
        assertFalse(shortReport.isAcceptable)
        assertEquals("Needs Retake", shortReport.qualityLabel)

        // 2. Silent 5s clip -> rejected
        val silentPcm = ByteArray(sampleRate * 5 * 2)
        val silentReport = VoiceQualityValidator.analyzePcm16Mono(silentPcm, sampleRate)
        assertFalse(silentReport.isAcceptable)

        // 3. Clean 6s speech-like clip (quiet room baseline in 30% frames, clean vocal tone in 70% frames)
        val totalSamples = sampleRate * 6
        val cleanBuf = ByteBuffer.allocate(totalSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until totalSamples) {
            val isSpeechSegment = (i % (sampleRate / 2)) < (sampleRate * 35 / 100)
            val amplitude = if (isSpeechSegment) 14_000.0 else 120.0
            cleanBuf.putShort((sin(2.0 * PI * 190.0 * i / sampleRate) * amplitude).toInt().toShort())
        }
        val cleanReport = VoiceQualityValidator.analyzePcm16Mono(cleanBuf.array(), sampleRate)
        assertTrue(cleanReport.isAcceptable)
        assertTrue("Expected SNR >= 14 dB, got ${cleanReport.snrDb}", cleanReport.snrDb >= 14.0)
        assertTrue("Expected qualityScore >= 68, got ${cleanReport.qualityScore}", cleanReport.qualityScore >= 68)

        // 4. Heavily clipped 5s clip -> triggers distortion penalty
        val clippedSamples = sampleRate * 5
        val clippedBuf = ByteBuffer.allocate(clippedSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until clippedSamples) {
            clippedBuf.putShort(if (i % 2 == 0) 32_767 else -32_767)
        }
        val clippedReport = VoiceQualityValidator.analyzePcm16Mono(clippedBuf.array(), sampleRate)
        assertTrue(clippedReport.clippedSamplePercent > 50.0)
        assertTrue(clippedReport.recommendations.any { it.contains("distortion", ignoreCase = true) })
    }

    @Test
    fun `MediaAudioExtractor downmixToMono16Bit averages stereo frames accurately`() {
        val stereo = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        stereo.putShort(10_000)
        stereo.putShort(20_000) // frame 0 avg = 15000
        stereo.putShort(-4_000)
        stereo.putShort(4_000)  // frame 1 avg = 0

        val monoBytes = MediaAudioExtractor.downmixToMono16Bit(stereo.array(), channelCount = 2)
        assertEquals(4, monoBytes.size)
        val monoBuf = ByteBuffer.wrap(monoBytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(15_000.toShort(), monoBuf.getShort(0))
        assertEquals(0.toShort(), monoBuf.getShort(2))
    }

    @Test
    fun `GeminiAiVoiceProvider keeps odd-boundary streamed PCM chunks aligned and parses sample rates`() {
        assertEquals(24_000, com.example.service.voice.GeminiAiVoiceProvider.parseSampleRateFromMime("audio/l16;rate=24000"))
        assertEquals(16_000, com.example.service.voice.GeminiAiVoiceProvider.parseSampleRateFromMime("AUDIO/L16; rate=16000; endianness=little-endian"))
        assertEquals(null, com.example.service.voice.GeminiAiVoiceProvider.parseSampleRateFromMime("audio/wav"))

        val out = java.io.ByteArrayOutputStream()
        var carry: Byte? = null
        // Chunk 1: 3 bytes (1 sample + 1 odd byte)
        carry = com.example.service.voice.GeminiAiVoiceProvider.appendEvenAlignedPcm(
            out,
            byteArrayOf(0x01, 0x02, 0x03),
            carry
        )
        assertEquals(2, out.size())
        assertEquals(0x03.toByte(), carry)

        // Chunk 2: 3 bytes -> combined with carry (0x03 + 0x04 = sample 2, plus 0x05 + 0x06 = sample 3)
        carry = com.example.service.voice.GeminiAiVoiceProvider.appendEvenAlignedPcm(
            out,
            byteArrayOf(0x04, 0x05, 0x06),
            carry
        )
        assertEquals(null, carry)
        assertEquals(6, out.size())
        assertTrue(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06).contentEquals(out.toByteArray()))
    }

    @Test
    fun `FirebaseAiDiagnostics explains App Check 403 and disabled API clearly`() {
        val prevInjected = com.example.core.AppCheckDiagnostics.launchTokenInjected
        val prevUuid = com.example.core.AppCheckDiagnostics.activeDebugTokenUuid
        try {
            com.example.core.AppCheckDiagnostics.launchTokenInjected = false
            com.example.core.AppCheckDiagnostics.activeDebugTokenUuid = "11111111-2222-3333-4444-555555555555"
            val appCheckErr = com.example.core.FirebaseAiDiagnostics.formatAiError(
                IllegalStateException("HTTP 403 Firebase App Check token is invalid"),
                "Gemini Text-to-Speech"
            )
            assertTrue(appCheckErr.message!!.contains("App Check"))
            assertTrue(appCheckErr.message!!.contains("11111111-2222-3333-4444-555555555555"))

            val disabledErr = com.example.core.FirebaseAiDiagnostics.formatAiError(
                IllegalStateException("Firebase AI Logic API is disabled for this project"),
                "Voice Cloning AI Profiling"
            )
            assertTrue(disabledErr.message!!.contains("not enabled"))
        } finally {
            com.example.core.AppCheckDiagnostics.launchTokenInjected = prevInjected
            com.example.core.AppCheckDiagnostics.activeDebugTokenUuid = prevUuid
        }
    }

    @Test
    fun `Mp3AudioExporter encodes 16kHz microphone WAV cleanly to valid MP3`() {
        val sampleRate = 16_000
        val sampleCount = 8_000 // 500ms
        val pcmBuffer = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val s = (sin(2.0 * PI * 330.0 * i / sampleRate) * 14_000.0).toInt().toShort()
            pcmBuffer.putShort(s)
        }
        val wavBytes = PcmWavCodec.createWavBytes(pcmBuffer.array(), sampleRateHz = sampleRate, channels = 1, bitsPerSample = 16)
        val tmpWav = File.createTempFile("chimex_mic_16k_", ".wav")
        val tmpMp3 = File.createTempFile("chimex_mic_16k_", ".mp3")
        try {
            tmpWav.writeBytes(wavBytes)
            Mp3AudioExporter.encodeWavFileToMp3File(tmpWav, tmpMp3)
            assertTrue(tmpMp3.length() > 512L)
        } finally {
            tmpWav.delete()
            tmpMp3.delete()
        }
    }

    @Test
    fun `MonetizationManager validates AdMob unit IDs and SubscriptionPlan tiers`() {
        assertFalse(com.example.service.monetization.MonetizationManager.isUnitConfigured("UNCONFIGURED"))
        assertFalse(com.example.service.monetization.MonetizationManager.isUnitConfigured(""))
        assertTrue(
            com.example.service.monetization.MonetizationManager.isUnitConfigured(
                "ca-app-pub-3940256099942544/6300978111"
            )
        )
        assertTrue(com.example.domain.model.SubscriptionPlan.CREATOR_PRO_MONTHLY.adFree)
        assertFalse(com.example.domain.model.SubscriptionPlan.FREE.adFree)
    }

    @Test
    fun `ChimexRoadmap organizes full platform into Phases 1 through 4`() {
        val phases = com.example.domain.model.ChimexRoadmap
        assertEquals(4, phases.size)
        assertEquals(listOf(1, 2, 3, 4), phases.map { it.number })
        assertTrue(phases.all { it.status == com.example.domain.model.PhaseState.COMPLETED })
    }
}

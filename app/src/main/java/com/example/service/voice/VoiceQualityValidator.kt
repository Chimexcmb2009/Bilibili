package com.example.service.voice

import com.example.domain.model.VoiceQualityReport
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

object VoiceQualityValidator {
    const val MIN_DURATION_MS = 4_000L
    const val IDEAL_MIN_DURATION_MS = 8_000L
    const val MAX_SAMPLE_DURATION_MS = 120_000L

    fun analyzePcm16Mono(
        pcmBytes: ByteArray,
        sampleRateHz: Int,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): VoiceQualityReport {
        val durationMs = PcmWavCodec.computeDurationMs(
            pcmByteCount = pcmBytes.size,
            sampleRateHz = sampleRateHz,
            channels = channels,
            bitsPerSample = bitsPerSample
        )

        if (pcmBytes.size < 4 || sampleRateHz <= 0) {
            return VoiceQualityReport(
                durationMs = durationMs,
                rmsDbfs = -96.0,
                peakDbfs = -96.0,
                clippedSamplePercent = 0.0,
                snrDb = 0.0,
                silencePercent = 100.0,
                qualityScore = 0,
                qualityLabel = "Needs Retake",
                isAcceptable = false,
                recommendations = listOf("No audible speech data captured. Record or import a clear voice clip.")
            )
        }

        val sampleCount = pcmBytes.size / 2
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

        var sumSquares = 0.0
        var peakAbs = 0
        var clippedCount = 0

        val frameSamples = ((sampleRateHz * 20) / 1000).coerceAtLeast(160)
        val frameRmsValues = ArrayList<Double>(sampleCount / frameSamples + 1)
        var frameSqSum = 0.0
        var frameIdx = 0
        var silentFrames = 0

        for (i in 0 until sampleCount) {
            val s = buffer.getShort(i * 2).toInt()
            val absS = abs(s)
            if (absS > peakAbs) peakAbs = absS
            if (absS >= 32_700) clippedCount++
            val norm = s / 32768.0
            sumSquares += norm * norm
            frameSqSum += norm * norm
            frameIdx++
            if (frameIdx == frameSamples) {
                val frameRms = sqrt(frameSqSum / frameSamples)
                frameRmsValues.add(frameRms)
                if (frameRms < 0.008) silentFrames++
                frameSqSum = 0.0
                frameIdx = 0
            }
        }
        if (frameIdx > 0) {
            val frameRms = sqrt(frameSqSum / frameIdx)
            frameRmsValues.add(frameRms)
            if (frameRms < 0.008) silentFrames++
        }

        val totalRms = sqrt(sumSquares / sampleCount.coerceAtLeast(1))
        val rmsDbfs = if (totalRms > 1e-6) (20.0 * log10(totalRms)).coerceIn(-96.0, 0.0) else -96.0
        val peakNorm = peakAbs / 32768.0
        val peakDbfs = if (peakNorm > 1e-6) (20.0 * log10(peakNorm)).coerceIn(-96.0, 0.0) else -96.0
        val clippedPercent = (clippedCount.toDouble() * 100.0) / sampleCount.coerceAtLeast(1)
        val totalFrames = frameRmsValues.size.coerceAtLeast(1)
        val silencePercent = (silentFrames.toDouble() * 100.0) / totalFrames

        // Estimate noise floor (lowest 20% of frame energies) vs speech peak (upper 30% of frames)
        val sortedFrames = frameRmsValues.sorted()
        val noiseSliceCount = (sortedFrames.size * 0.2).toInt().coerceAtLeast(1)
        val speechSliceStart = (sortedFrames.size * 0.7).toInt().coerceAtMost((sortedFrames.size - 1).coerceAtLeast(0))
        val noiseFloorRms = sortedFrames.take(noiseSliceCount).average().coerceAtLeast(1e-5)
        val speechRms = sortedFrames.drop(speechSliceStart).ifEmpty { sortedFrames }.average().coerceAtLeast(1e-5)
        val snrDb = (20.0 * log10(speechRms / noiseFloorRms)).coerceIn(0.0, 60.0)

        var score = 100
        val recommendations = mutableListOf<String>()

        when {
            durationMs < MIN_DURATION_MS -> {
                score -= 45
                recommendations.add(
                    String.format("Sample is too short (%.1fs). Capture at least 4 seconds of clear speech.", durationMs / 1000.0)
                )
            }
            durationMs < IDEAL_MIN_DURATION_MS -> {
                score -= 10
                recommendations.add("8–20 seconds produces richer cadence & vocal consistency.")
            }
        }

        if (rmsDbfs < -46.0 || silencePercent > 82.0) {
            score -= 40
            recommendations.add("Audio is mostly silent or too quiet. Speak closer to the microphone.")
        } else if (rmsDbfs < -34.0) {
            score -= 14
            recommendations.add("Voice input level is slightly low. Speak slightly louder for crisp fidelity.")
        }

        if (clippedPercent > 2.5) {
            score -= 25
            recommendations.add("Audio distortion detected (${String.format("%.1f", clippedPercent)}% clipped). Hold device slightly farther away.")
        } else if (clippedPercent > 0.75) {
            score -= 10
            recommendations.add("Minor microphone peaks detected; soften sudden loud syllables.")
        }

        if (snrDb < 8.0 && rmsDbfs >= -46.0) {
            score -= 22
            recommendations.add("Background noise is noticeable (SNR ${snrDb.roundToInt()} dB). Move to a quieter room.")
        } else if (snrDb < 14.0 && rmsDbfs >= -46.0) {
            score -= 8
        }

        val finalScore = score.coerceIn(0, 100)
        val acceptable = durationMs >= MIN_DURATION_MS &&
            rmsDbfs >= -46.0 &&
            silencePercent <= 82.0 &&
            finalScore >= 45

        val label = when {
            !acceptable -> "Needs Retake"
            finalScore >= 85 -> "Excellent"
            finalScore >= 68 -> "Good"
            else -> "Fair"
        }

        if (recommendations.isEmpty()) {
            recommendations.add("Clean studio speech level (${rmsDbfs.roundToInt()} dBFS, SNR ${snrDb.roundToInt()} dB).")
        }

        return VoiceQualityReport(
            durationMs = durationMs,
            rmsDbfs = rmsDbfs,
            peakDbfs = peakDbfs,
            clippedSamplePercent = clippedPercent,
            snrDb = snrDb,
            silencePercent = silencePercent,
            qualityScore = finalScore,
            qualityLabel = label,
            isAcceptable = acceptable,
            recommendations = recommendations
        )
    }
}

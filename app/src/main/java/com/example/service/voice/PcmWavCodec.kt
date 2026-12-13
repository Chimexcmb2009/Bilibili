package com.example.service.voice

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

data class PcmData(
    val pcmBytes: ByteArray,
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int
)

object PcmWavCodec {
    const val DEFAULT_GEMINI_SAMPLE_RATE = 24_000
    const val DEFAULT_CHANNELS = 1
    const val DEFAULT_BITS_PER_SAMPLE = 16

    fun createWavBytes(
        pcmBytes: ByteArray,
        sampleRateHz: Int = DEFAULT_GEMINI_SAMPLE_RATE,
        channels: Int = DEFAULT_CHANNELS,
        bitsPerSample: Int = DEFAULT_BITS_PER_SAMPLE
    ): ByteArray {
        val byteRate = sampleRateHz * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmBytes.size
        val chunkSize = 36 + dataSize

        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(chunkSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM subchunk size
        header.putShort(1.toShort()) // AudioFormat = 1 (PCM)
        header.putShort(channels.toShort())
        header.putInt(sampleRateHz)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())
        out.write(pcmBytes)
        return out.toByteArray()
    }

    fun extractPcmFromWavOrRaw(
        bytes: ByteArray,
        fallbackSampleRateHz: Int = DEFAULT_GEMINI_SAMPLE_RATE,
        fallbackChannels: Int = DEFAULT_CHANNELS,
        fallbackBitsPerSample: Int = DEFAULT_BITS_PER_SAMPLE
    ): PcmData {
        if (bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
        ) {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var channels = fallbackChannels
            var sampleRate = fallbackSampleRateHz
            var bitsPerSample = fallbackBitsPerSample
            var offset = 12
            while (offset + 8 <= bytes.size) {
                val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = buffer.getInt(offset + 4).coerceAtLeast(0)
                val payloadStart = offset + 8
                if (chunkId == "fmt " && chunkSize >= 16 && payloadStart + 16 <= bytes.size) {
                    channels = buffer.getShort(payloadStart + 2).toInt() and 0xFFFF
                    sampleRate = buffer.getInt(payloadStart + 4)
                    bitsPerSample = buffer.getShort(payloadStart + 14).toInt() and 0xFFFF
                } else if (chunkId == "data" && payloadStart <= bytes.size) {
                    val end = minOf(payloadStart + chunkSize, bytes.size)
                    return PcmData(
                        pcmBytes = bytes.copyOfRange(payloadStart, end),
                        sampleRateHz = sampleRate.coerceAtLeast(8_000),
                        channels = channels.coerceIn(1, 2),
                        bitsPerSample = bitsPerSample.takeIf { it == 8 || it == 16 } ?: 16
                    )
                }
                val paddedSize = chunkSize + (chunkSize and 1)
                offset = payloadStart + paddedSize
            }
        }

        return PcmData(
            pcmBytes = bytes,
            sampleRateHz = fallbackSampleRateHz,
            channels = fallbackChannels,
            bitsPerSample = fallbackBitsPerSample
        )
    }

    fun computeDurationMs(
        pcmByteCount: Int,
        sampleRateHz: Int,
        channels: Int,
        bitsPerSample: Int
    ): Long {
        val bytesPerSecond = sampleRateHz.toLong() * channels.toLong() * (bitsPerSample / 8).coerceAtLeast(1)
        if (bytesPerSecond <= 0L) return 0L
        return (pcmByteCount.toLong() * 1000L) / bytesPerSecond
    }

    fun computeWaveformPeaks(pcmBytes: ByteArray, barCount: Int = 44): List<Float> {
        if (barCount <= 0) return emptyList()
        if (pcmBytes.size < 2) return List(barCount) { 0.22f }

        val sampleCount = pcmBytes.size / 2
        val samplesPerBar = (sampleCount / barCount).coerceAtLeast(1)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        val rawLevels = MutableList(barCount) { 0f }

        for (bar in 0 until barCount) {
            val startSample = bar * samplesPerBar
            if (startSample >= sampleCount) {
                rawLevels[bar] = 0.15f
                continue
            }
            val endSample = minOf((bar + 1) * samplesPerBar, sampleCount)
            var sumSquares = 0.0
            var maxAbs = 0f
            var count = 0
            val step = ((endSample - startSample) / 64).coerceAtLeast(1)
            var s = startSample
            while (s < endSample) {
                val sample = buffer.getShort(s * 2).toFloat() / 32768f
                val a = abs(sample)
                if (a > maxAbs) maxAbs = a
                sumSquares += (sample * sample).toDouble()
                count++
                s += step
            }
            val rms = if (count > 0) sqrt(sumSquares / count).toFloat() else 0f
            rawLevels[bar] = (0.6f * rms + 0.4f * maxAbs).coerceIn(0f, 1f)
        }

        val peak = rawLevels.maxOrNull()?.takeIf { it > 0.02f } ?: 1f
        return rawLevels.map { level ->
            ((level / peak) * 0.85f + 0.15f).coerceIn(0.15f, 1.0f)
        }
    }
}

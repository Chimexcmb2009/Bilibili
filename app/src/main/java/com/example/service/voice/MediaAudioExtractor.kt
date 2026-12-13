package com.example.service.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.domain.model.CapturedVoiceSample
import com.example.domain.model.SynthesizedAudio
import com.example.domain.model.VoiceSampleSourceType
import com.example.service.ChimexBackendClient
import com.example.service.ExtractAudioPayload
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

data class SelectedMediaMetadata(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isVideo: Boolean
)

object MediaAudioExtractor {
    private const val MAX_EXTRACTION_DURATION_US = 45_000_000L // 45s cap for fast voice cloning
    private const val MAX_BACKEND_UPLOAD_BYTES = 18 * 1024 * 1024L

    fun inspectSelectedMedia(context: Context, uri: Uri, forceVideoHint: Boolean? = null): SelectedMediaMetadata {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri).orEmpty()
        var displayName = "voice_sample"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    displayName = cursor.getString(nameIdx).orEmpty().ifBlank { displayName }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }
        }

        val isVideo = forceVideoHint ?: (
            rawMime.startsWith("video/") ||
                displayName.endsWith(".mp4", ignoreCase = true) ||
                displayName.endsWith(".mov", ignoreCase = true) ||
                displayName.endsWith(".mkv", ignoreCase = true) ||
                displayName.endsWith(".webm", ignoreCase = true)
            )
        val normalizedMime = rawMime.ifBlank { if (isVideo) "video/mp4" else "audio/mpeg" }

        return SelectedMediaMetadata(
            uri = uri,
            displayName = displayName,
            mimeType = normalizedMime,
            sizeBytes = sizeBytes,
            isVideo = isVideo
        )
    }

    suspend fun extractAndValidateSample(
        context: Context,
        metadata: SelectedMediaMetadata,
        onStatus: (String) -> Unit = {}
    ): Result<CapturedVoiceSample> = withContext(Dispatchers.IO) {
        try {
            var extractedViaBackend = false
            var decodedAudio: DecodedPcmResult? = null

            // Attempt authenticated Cloud Backend extraction first when configured & within size limit
            val backendApi = ChimexBackendClient.createAuthApiOrNull()
            if (backendApi != null && metadata.sizeBytes in 1L..MAX_BACKEND_UPLOAD_BYTES) {
                onStatus("Sending media to Chimex Cloud Audio Extractor...")
                val backendResult = tryBackendExtraction(context, backendApi, metadata)
                if (backendResult != null) {
                    decodedAudio = backendResult
                    extractedViaBackend = true
                }
            }

            if (decodedAudio == null) {
                onStatus(
                    if (metadata.isVideo) "Extracting audio track from video..." else "Decoding audio file & checking quality..."
                )
                decodedAudio = decodeUriAudioToMono16Pcm(context, metadata.uri)
            }

            val finalPcm = decodedAudio
            if (finalPcm.pcmBytes.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("No decodable speech audio track was found in ${metadata.displayName}.")
                )
            }

            onStatus("Validating signal clarity & encoding MP3 sample...")
            val quality = VoiceQualityValidator.analyzePcm16Mono(
                pcmBytes = finalPcm.pcmBytes,
                sampleRateHz = finalPcm.sampleRateHz,
                channels = 1,
                bitsPerSample = 16
            )
            val peaks = PcmWavCodec.computeWaveformPeaks(finalPcm.pcmBytes)
            val synthesized = SynthesizedAudio(
                pcmData = finalPcm.pcmBytes,
                sampleRateHz = finalPcm.sampleRateHz,
                channels = 1,
                bitsPerSample = 16,
                durationMs = quality.durationMs,
                waveformPeaks = peaks
            )
            val sampleId = "media_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            val exported = Mp3AudioExporter.saveSynthesizedAsMp3(
                context = context,
                audio = synthesized,
                generationId = sampleId
            ).getOrThrow()

            Result.success(
                CapturedVoiceSample(
                    sampleId = sampleId,
                    sourceType = if (metadata.isVideo) VoiceSampleSourceType.VIDEO_EXTRACTION else VoiceSampleSourceType.AUDIO_UPLOAD,
                    sourceDisplayName = metadata.displayName,
                    sampleRateHz = finalPcm.sampleRateHz,
                    channels = 1,
                    bitsPerSample = 16,
                    pcmBytes = finalPcm.pcmBytes,
                    mp3FileName = exported.fileName,
                    mp3SizeBytes = exported.sizeBytes,
                    durationMs = quality.durationMs,
                    waveformPeaks = peaks,
                    quality = quality,
                    extractedViaBackend = extractedViaBackend
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun tryBackendExtraction(
        context: Context,
        backendApi: com.example.service.ChimexAuthBackendApi,
        metadata: SelectedMediaMetadata
    ): DecodedPcmResult? {
        return try {
            val token = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token ?: return null
            val rawBytes = context.contentResolver.openInputStream(metadata.uri)?.use { it.readBytes() } ?: return null
            if (rawBytes.isEmpty() || rawBytes.size > MAX_BACKEND_UPLOAD_BYTES) return null

            val encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            val response = backendApi.extractAudioFromMedia(
                bearerAuth = "Bearer $token",
                payload = ExtractAudioPayload(
                    fileName = metadata.displayName,
                    mimeType = metadata.mimeType,
                    mediaBase64 = encoded
                )
            )
            val body = response.body()
            if (!response.isSuccessful || body?.ok != true || body.audioBase64.isNullOrBlank()) {
                return null
            }

            val returnedBytes = Base64.decode(body.audioBase64, Base64.DEFAULT)
            if (body.audioMimeType == "audio/wav") {
                val parsed = PcmWavCodec.extractPcmFromWavOrRaw(returnedBytes)
                DecodedPcmResult(parsed.pcmBytes, parsed.sampleRateHz)
            } else {
                val tempFile = File(context.cacheDir, "backend_ext_${UUID.randomUUID()}.mp3")
                try {
                    tempFile.writeBytes(returnedBytes)
                    decodeFileAudioToMono16Pcm(tempFile)
                } finally {
                    tempFile.delete()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private data class DecodedPcmResult(
        val pcmBytes: ByteArray,
        val sampleRateHz: Int
    )

    private fun decodeUriAudioToMono16Pcm(context: Context, uri: Uri): DecodedPcmResult {
        val extractor = MediaExtractor()
        val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
        try {
            if (afd != null) {
                if (afd.declaredLength >= 0L) {
                    extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.declaredLength)
                } else {
                    extractor.setDataSource(afd.fileDescriptor)
                }
            } else {
                extractor.setDataSource(context, uri, null)
            }
            return decodeAudioTrackWithMediaCodec(extractor)
        } finally {
            runCatching { extractor.release() }
            runCatching { afd?.close() }
        }
    }

    private fun decodeFileAudioToMono16Pcm(file: File): DecodedPcmResult {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            return decodeAudioTrackWithMediaCodec(extractor)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun decodeAudioTrackWithMediaCodec(extractor: MediaExtractor): DecodedPcmResult {
        var audioTrackIndex = -1
        var trackFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                trackFormat = fmt
                break
            }
        }
        val selectedFormat = trackFormat
            ?: throw IllegalStateException("No audio track found inside the selected media file.")
        val mime = selectedFormat.getString(MediaFormat.KEY_MIME)
            ?: throw IllegalStateException("Missing audio MIME type.")

        extractor.selectTrack(audioTrackIndex)

        var sampleRate = if (selectedFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            selectedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else {
            24_000
        }
        var channelCount = if (selectedFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            selectedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        } else {
            1
        }

        // Fast-path if already raw PCM
        if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
            val rawOut = ByteArrayOutputStream()
            val buf = ByteBuffer.allocate(16 * 1024)
            while (true) {
                val read = extractor.readSampleData(buf, 0)
                if (read < 0 || extractor.sampleTime > MAX_EXTRACTION_DURATION_US) break
                val bytes = ByteArray(read)
                buf.position(0)
                buf.get(bytes)
                rawOut.write(downmixToMono16Bit(bytes, channelCount))
                buf.clear()
                extractor.advance()
            }
            return DecodedPcmResult(rawOut.toByteArray(), sampleRate)
        }

        val codec = MediaCodec.createDecoderByType(mime)
        val pcmOut = ByteArrayOutputStream()
        try {
            codec.configure(selectedFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var firstPresentationUs = -1L

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            val sampleTime = extractor.sampleTime
                            if (sampleSize < 0 || (firstPresentationUs >= 0L && sampleTime - firstPresentationUs > MAX_EXTRACTION_DURATION_US)) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                if (firstPresentationUs < 0L && sampleTime >= 0L) {
                                    firstPresentationUs = sampleTime
                                }
                                codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                    outputIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outputIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val rawChunk = ByteArray(bufferInfo.size)
                            outBuf.get(rawChunk)
                            pcmOut.write(downmixToMono16Bit(rawChunk, channelCount))
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            return DecodedPcmResult(pcmOut.toByteArray(), sampleRate)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    internal fun downmixToMono16Bit(interleavedPcm: ByteArray, channelCount: Int): ByteArray {
        if (channelCount <= 1) return interleavedPcm
        val frameBytes = channelCount * 2
        val frameCount = interleavedPcm.size / frameBytes
        if (frameCount <= 0) return ByteArray(0)

        val src = ByteBuffer.wrap(interleavedPcm).order(ByteOrder.LITTLE_ENDIAN)
        val dst = ByteArray(frameCount * 2)
        val dstBuf = ByteBuffer.wrap(dst).order(ByteOrder.LITTLE_ENDIAN)

        for (f in 0 until frameCount) {
            var sum = 0
            val baseOffset = f * frameBytes
            for (ch in 0 until channelCount) {
                sum += src.getShort(baseOffset + ch * 2).toInt()
            }
            val mono = (sum / channelCount).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            dstBuf.putShort(mono)
        }
        return dst
    }
}

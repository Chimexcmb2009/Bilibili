package com.example.service.voice

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.model.SynthesizedAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import de.sciss.jump3r.Main as Jump3rMain
import java.io.File
import java.util.UUID

data class ExportedAudioFile(
    val file: File,
    val fileName: String,
    val format: String,
    val sizeBytes: Long
)

object Mp3AudioExporter {
    private const val AUDIO_FOLDER_NAME = "chimex_audio"

    fun appAudioDirectory(context: Context): File {
        val dir = File(context.filesDir, AUDIO_FOLDER_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun resolveAudioFile(context: Context, fileName: String): File {
        val safeName = File(fileName).name
        return File(appAudioDirectory(context), safeName)
    }

    /**
     * Pure-JVM helper to transcode a WAV file to a genuine MP3 file via Jump3r (LAME Java port).
     */
    fun encodeWavFileToMp3File(wavFile: File, mp3File: File) {
        val args = arrayOf(
            "-b", "128",
            "-q", "2",
            "--silent",
            wavFile.absolutePath,
            mp3File.absolutePath
        )
        Jump3rMain().run(args)
        check(mp3File.exists() && mp3File.length() > 0L) {
            "MP3 encoder produced an empty output file."
        }
    }

    suspend fun saveSynthesizedAsMp3(
        context: Context,
        audio: SynthesizedAudio,
        generationId: String
    ): Result<ExportedAudioFile> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = generationId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val audioDir = appAudioDirectory(context)
            val tempWav = File(context.cacheDir, "tmp_${safeId}_${UUID.randomUUID()}.wav")
            val targetMp3 = File(audioDir, "chimex_$safeId.mp3")

            try {
                val wavBytes = PcmWavCodec.createWavBytes(
                    pcmBytes = audio.pcmData,
                    sampleRateHz = audio.sampleRateHz,
                    channels = audio.channels,
                    bitsPerSample = audio.bitsPerSample
                )
                tempWav.writeBytes(wavBytes)
                encodeWavFileToMp3File(tempWav, targetMp3)
                ExportedAudioFile(
                    file = targetMp3,
                    fileName = targetMp3.name,
                    format = "mp3",
                    sizeBytes = targetMp3.length()
                )
            } finally {
                tempWav.delete()
            }
        }
    }

    suspend fun exportMp3ToPublicDownloads(
        context: Context,
        sourceMp3File: File,
        displayTitle: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceMp3File.exists() && sourceMp3File.length() > 0L) {
                "Local MP3 file is missing. Regenerate or re-select audio."
            }
            val cleanStem = displayTitle
                .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                .trim('_')
                .take(40)
                .ifBlank { "chimex_voice" }
            val exportName = "${cleanStem}_${System.currentTimeMillis() % 100000}.mp3"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, exportName)
                    put(MediaStore.Downloads.MIME_TYPE, "audio/mpeg")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/Chimex Voice"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Unable to create Downloads entry.")

                resolver.openOutputStream(uri)?.use { out ->
                    sourceMp3File.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Unable to open Downloads output stream.")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Saved $exportName to Downloads/Chimex Voice"
            } else {
                val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                    ?: context.filesDir
                if (!musicDir.exists()) musicDir.mkdirs()
                val destFile = File(musicDir, exportName)
                sourceMp3File.copyTo(destFile, overwrite = true)
                "Saved $exportName to ${destFile.name}"
            }
        }
    }

    fun createShareAudioIntent(
        context: Context,
        audioFile: File,
        title: String
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            audioFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "Created with Chimex Voice Studio")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share Audio").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

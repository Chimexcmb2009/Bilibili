package com.example.domain.voice

import com.example.domain.model.SynthesisProgress
import com.example.domain.model.SynthesizedAudio
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceSynthesisRequest

interface AiVoiceProvider {
    val providerId: VoiceProviderId
    val displayName: String
    val supportsStyleDirection: Boolean
    val supportsRateAndPitch: Boolean

    suspend fun getAvailableVoices(): Result<List<VoiceCatalogItem>>

    suspend fun synthesize(
        request: VoiceSynthesisRequest,
        onProgress: (SynthesisProgress) -> Unit = {}
    ): Result<SynthesizedAudio>
}

object TextChunker {
    private val SENTENCE_BOUNDARY_REGEX = Regex("(?<=[.!?\\n])\\s+")

    /**
     * Splits long scripts cleanly along paragraph and sentence boundaries so each
     * synthesis call completes quickly with predictable progress updates.
     */
    fun splitForSynthesis(text: String, maxCharsPerChunk: Int = 450): List<String> {
        val normalized = text.trim()
        if (normalized.isEmpty()) return emptyList()
        if (normalized.length <= maxCharsPerChunk) return listOf(normalized)

        val paragraphs = normalized
            .split(Regex("\\n{2,}"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        fun flushCurrent() {
            if (current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                current.clear()
            }
        }

        for (paragraph in paragraphs) {
            val sentences = paragraph
                .split(SENTENCE_BOUNDARY_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            for (sentence in sentences) {
                if (sentence.length > maxCharsPerChunk) {
                    flushCurrent()
                    val words = sentence.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    for (word in words) {
                        if (word.length > maxCharsPerChunk) {
                            flushCurrent()
                            var idx = 0
                            while (idx < word.length) {
                                val end = minOf(idx + maxCharsPerChunk, word.length)
                                chunks.add(word.substring(idx, end))
                                idx = end
                            }
                        } else if (current.isEmpty()) {
                            current.append(word)
                        } else if (current.length + 1 + word.length <= maxCharsPerChunk) {
                            current.append(' ').append(word)
                        } else {
                            flushCurrent()
                            current.append(word)
                        }
                    }
                } else if (current.isEmpty()) {
                    current.append(sentence)
                } else if (current.length + 1 + sentence.length <= maxCharsPerChunk) {
                    current.append(' ').append(sentence)
                } else {
                    flushCurrent()
                    current.append(sentence)
                }
            }
            flushCurrent()
        }

        flushCurrent()
        return chunks
    }
}

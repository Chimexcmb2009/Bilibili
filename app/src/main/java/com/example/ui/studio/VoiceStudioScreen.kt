package com.example.ui.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ChimexSupportedLanguages
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceProviderId
import com.example.service.voice.AudioPlaybackState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.components.StudioAudioPlayerCard
import java.util.Locale

private val GeminiStylePresets = listOf(
    "" to "Natural",
    "warm, conversational studio narrator" to "Warm Narrator",
    "cheerful and friendly" to "Cheerful",
    "crisp broadcast anchor" to "Broadcast",
    "soft, calm and intimate" to "Calm & Soft",
    "energetic and enthusiastic" to "Energetic"
)

private val GeminiInlineTags = listOf(
    "<short pause>" to "+ Short Pause",
    "<long pause>" to "+ Long Pause",
    "<chuckle>" to "+ Chuckle",
    "<sigh>" to "+ Sigh",
    "<whispers>" to "+ Whisper"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceStudioScreen(
    editorState: StudioEditorUiState,
    playbackState: AudioPlaybackState,
    onSelectProvider: (VoiceProviderId) -> Unit,
    onScriptChange: (String) -> Unit,
    onAppendTag: (String) -> Unit,
    onSelectVoice: (VoiceCatalogItem) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onStyleChange: (String) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onPreviewVoice: () -> Unit,
    onGenerateSpeech: () -> Unit,
    onCancelSynthesis: () -> Unit,
    onPlayPauseActive: () -> Unit,
    onSeekAudio: (Float) -> Unit,
    onToggleFavorite: (generationId: String, favorite: Boolean) -> Unit,
    onDownloadMp3: (generationId: String, fileName: String, title: String) -> Unit,
    onShareAudio: (fileName: String, title: String) -> Unit,
    onOpenVoicesTab: () -> Unit,
    onOpenVoiceCloning: () -> Unit = {},
    onOpenLibrary: () -> Unit,
    onDismissMessages: () -> Unit,
    bottomPadding: PaddingValues
) {
    var showVoicePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottomPadding)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = editorState.selectedProvider.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onOpenLibrary,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("studio_open_library_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CollectionsBookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.studio_open_library),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (editorState.errorMessage != null) {
                GlassStatusBanner(
                    title = "Synthesis Notice",
                    message = editorState.errorMessage,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissMessages
                )
            }

            if (editorState.statusMessage != null) {
                GlassStatusBanner(
                    title = "Studio Update",
                    message = editorState.statusMessage,
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    actionLabel = "Open Library",
                    onActionClick = onOpenLibrary
                )
            }

            // Provider selector card
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Voice Engine Provider", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VoiceProviderId.entries.forEach { provider ->
                            val selected = editorState.selectedProvider == provider
                            Surface(
                                onClick = { onSelectProvider(provider) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                },
                                modifier = Modifier
                                    .widthIn(min = 148.dp)
                                    .heightIn(min = 56.dp)
                                    .testTag("studio_provider_${provider.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (provider) {
                                            VoiceProviderId.GEMINI_AI_LOGIC -> Icons.Rounded.GraphicEq
                                            VoiceProviderId.ANDROID_TTS -> Icons.Rounded.PhoneAndroid
                                            VoiceProviderId.CUSTOM_CLONE -> Icons.Rounded.Mic
                                        },
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = provider.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = provider.badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (editorState.selectedProvider == VoiceProviderId.ANDROID_TTS &&
                        editorState.deviceVoicesNotice != null
                    ) {
                        Text(
                            text = editorState.deviceVoicesNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (editorState.selectedProvider == VoiceProviderId.CUSTOM_CLONE &&
                        editorState.customClonedVoices.isEmpty()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No cloned voice profiles yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onOpenVoiceCloning,
                                modifier = Modifier.testTag("studio_create_clone_button")
                            ) {
                                Text("Create Custom Voice")
                            }
                        }
                    }
                }
            }

            // Selected voice + language/accent card
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showVoicePicker = true }
                                .testTag("studio_pick_voice_button")
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = editorState.selectedVoice.name,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${editorState.selectedVoice.toneLabel} • Tap to change",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        TextButton(
                            onClick = onOpenVoicesTab,
                            modifier = Modifier.testTag("studio_browse_voices_button")
                        ) {
                            Text("All Voices")
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Language & Accent",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChimexSupportedLanguages.forEach { lang ->
                            FilterChip(
                                selected = editorState.selectedLanguageCode == lang.code,
                                onClick = { onSelectLanguage(lang.code) },
                                label = { Text("${lang.label}") },
                                modifier = Modifier.testTag("studio_lang_${lang.code}")
                            )
                        }
                    }
                }
            }

            // Text script editor card
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Voice Script", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val chunkInfo = if (editorState.estimatedChunkCount > 1) {
                                "${editorState.scriptText.length} chars • ${editorState.estimatedChunkCount} chunks"
                            } else {
                                "${editorState.scriptText.length}/10000"
                            }
                            Text(
                                text = chunkInfo,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (editorState.scriptText.isNotEmpty()) {
                                IconButton(
                                    onClick = { onScriptChange("") },
                                    modifier = Modifier.testTag("studio_clear_script_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear script"
                                    )
                                }
                            }
                        }
                    }

                    GlassTextField(
                        value = editorState.scriptText,
                        onValueChange = onScriptChange,
                        label = "Text to speak",
                        placeholder = "Enter narration, podcast script, or multi-sentence text. Long scripts automatically stream in chunks.",
                        singleLine = false,
                        minLines = 5,
                        testTag = "studio_script_input"
                    )

                    if (editorState.selectedProvider == VoiceProviderId.GEMINI_AI_LOGIC) {
                        Text(
                            text = "Vocal Direction Tags",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GeminiInlineTags.forEach { (tag, label) ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onAppendTag(tag) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("studio_tag_${tag.filter { it.isLetterOrDigit() }}")
                                )
                            }
                        }
                    }
                }
            }

            // Supported speaking parameters card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Speaking Parameters", style = MaterialTheme.typography.titleMedium)
                    }

                    if (editorState.selectedVoice.supportsStyleDirection) {
                        Text(
                            text = "Delivery Style Preset",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GeminiStylePresets.forEach { (styleValue, label) ->
                                FilterChip(
                                    selected = editorState.styleDirection == styleValue,
                                    onClick = { onStyleChange(styleValue) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        GlassTextField(
                            value = editorState.styleDirection,
                            onValueChange = onStyleChange,
                            label = "Custom Delivery Style (optional)",
                            placeholder = "e.g., calm documentary storyteller",
                            testTag = "studio_style_input"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Speaking Pace", style = MaterialTheme.typography.labelLarge)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0.8f to "Slow", 1.0f to "Normal", 1.25f to "Brisk").forEach { (rate, label) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(editorState.speechSpeed - rate) < 0.05f,
                                        onClick = { onSpeedChange(rate) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Speaking Rate", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = String.format(Locale.US, "%.2fx", editorState.speechSpeed),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = editorState.speechSpeed,
                                onValueChange = onSpeedChange,
                                valueRange = 0.5f..2.0f,
                                colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.testTag("studio_speed_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Voice Pitch", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = String.format(Locale.US, "%.2fx", editorState.speechPitch),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = editorState.speechPitch,
                                onValueChange = onPitchChange,
                                valueRange = 0.5f..2.0f,
                                colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.testTag("studio_pitch_slider")
                            )
                        }
                    }
                }
            }

            if (editorState.isSynthesizing) {
                val progress = editorState.synthesisProgress
                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = progress?.statusLabel ?: "Synthesizing audio...",
                                style = MaterialTheme.typography.titleSmall
                            )
                            TextButton(
                                onClick = onCancelSynthesis,
                                modifier = Modifier.testTag("studio_cancel_button")
                            ) {
                                Text("Cancel")
                            }
                        }
                        if (progress != null && progress.totalChunks > 0) {
                            LinearProgressIndicator(
                                progress = { progress.fraction.coerceAtLeast(0.08f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (editorState.errorMessage != null) {
                GlassStatusBanner(
                    title = "Synthesis Error",
                    message = editorState.errorMessage,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissMessages,
                    modifier = Modifier.testTag("studio_inline_error_banner")
                )
            }

            if (editorState.statusMessage != null && editorState.errorMessage == null) {
                GlassStatusBanner(
                    title = "Studio Status",
                    message = editorState.statusMessage,
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    actionLabel = "Open Library",
                    onActionClick = onOpenLibrary
                )
            }

            // Action Buttons: Preview & Generate
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassSecondaryButton(
                    text = if (editorState.previewingVoiceId != null) "Previewing..." else stringResource(R.string.studio_preview_cta),
                    onClick = onPreviewVoice,
                    enabled = !editorState.isSynthesizing,
                    isLoading = editorState.previewingVoiceId != null,
                    leadingIcon = Icons.Rounded.PlayArrow,
                    modifier = Modifier.weight(0.95f),
                    testTag = "studio_preview_button"
                )
                GlassPrimaryButton(
                    text = stringResource(R.string.studio_generate_cta),
                    onClick = onGenerateSpeech,
                    enabled = !editorState.isSynthesizing && editorState.previewingVoiceId == null,
                    isLoading = editorState.isSynthesizing,
                    leadingIcon = Icons.Rounded.GraphicEq,
                    modifier = Modifier.weight(1.25f),
                    testTag = "studio_generate_button"
                )
            }

            // Active Playback & Export Card
            editorState.activeClip?.let { clip ->
                StudioAudioPlayerCard(
                    title = clip.title,
                    subtitle = "${clip.voiceName} • ${clip.languageCode} • ${clip.providerId.badgeLabel}",
                    durationMs = clip.durationMs,
                    fileSizeBytes = clip.fileSizeBytes,
                    format = "mp3",
                    waveformPeaks = clip.waveformPeaks,
                    isThisTrackActive = playbackState.activeTrackId == clip.generationId,
                    playbackState = playbackState,
                    favorite = clip.favorite,
                    downloaded = clip.downloaded,
                    onPlayPause = onPlayPauseActive,
                    onSeek = onSeekAudio,
                    onToggleFavorite = { onToggleFavorite(clip.generationId, clip.favorite) },
                    onDownloadMp3 = { onDownloadMp3(clip.generationId, clip.fileName, clip.title) },
                    onShare = { onShareAudio(clip.fileName, clip.title) }
                )
            }
        }
    }

    if (showVoicePicker) {
        ModalBottomSheet(
            onDismissRequest = { showVoicePicker = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Select ${editorState.selectedProvider.displayName} Voice",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(editorState.currentProviderVoices, key = { it.id }) { voice ->
                        val selected = voice.id == editorState.selectedVoice.id
                        GlassCard(
                            strong = selected,
                            onClick = {
                                onSelectVoice(voice)
                                showVoicePicker = false
                            },
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("picker_voice_${voice.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voice.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = voice.toneLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

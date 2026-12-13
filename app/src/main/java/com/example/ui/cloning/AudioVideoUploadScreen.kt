package com.example.ui.cloning

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.service.voice.AudioPlaybackState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.formatByteSize

@Composable
fun AudioVideoUploadScreen(
    uiState: VoiceCloningUiState,
    playbackState: AudioPlaybackState,
    onMediaPicked: (Uri, Boolean?) -> Unit,
    onToggleSamplePlayback: () -> Unit,
    onSeekSample: (Float) -> Unit,
    onDiscardSample: () -> Unit,
    onDismissMessages: () -> Unit,
    onContinueToCloning: () -> Unit,
    onBack: () -> Unit
) {
    // Zero-permission Photo Picker for Videos (Google Play Policy compliant)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onMediaPicked(uri, true)
    }

    // Zero-permission Storage Access Framework picker for Audio files
    val audioDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onMediaPicked(uri, false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("upload_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cloning_upload_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Extract speech cleanly from MP4/WebM videos or MP3/WAV/M4A files",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.errorMessage != null) {
                GlassStatusBanner(
                    title = "Media Extraction Notice",
                    message = uiState.errorMessage,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissMessages
                )
            }

            if (!uiState.consentComplete) {
                GlassStatusBanner(
                    title = "Consent Verification Required",
                    message = "Return to Voice Cloning Studio and confirm speaker consent before uploading media.",
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    actionLabel = "Go to Consent",
                    onActionClick = onBack
                )
            }

            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose Speech Source", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Chimex extracts up to 45 seconds of mono speech audio, runs acoustic quality checks, and prepares it for neural voice profiling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassPrimaryButton(
                            text = "Select Video",
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            enabled = uiState.consentComplete && !uiState.isExtractingMedia,
                            leadingIcon = Icons.Rounded.VideoLibrary,
                            modifier = Modifier.weight(1f),
                            testTag = "upload_pick_video_button"
                        )
                        GlassSecondaryButton(
                            text = "Select Audio",
                            onClick = { audioDocumentLauncher.launch(arrayOf("audio/*")) },
                            enabled = uiState.consentComplete && !uiState.isExtractingMedia,
                            leadingIcon = Icons.Rounded.AudioFile,
                            modifier = Modifier.weight(1f),
                            testTag = "upload_pick_audio_button"
                        )
                    }
                }
            }

            uiState.selectedMedia?.let { media ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Selected File", style = MaterialTheme.typography.labelLarge)
                        Text(media.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${media.mimeType} • ${if (media.sizeBytes > 0L) formatByteSize(media.sizeBytes) else "Streamed URI"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (uiState.isExtractingMedia) {
                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = uiState.extractionStatus ?: "Extracting audio...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            uiState.capturedSample?.let { sample ->
                VoiceSampleQualityCard(
                    sample = sample,
                    playbackState = playbackState,
                    onTogglePlayback = onToggleSamplePlayback,
                    onSeek = onSeekSample,
                    onDiscard = onDiscardSample
                )

                if (sample.quality.isAcceptable) {
                    GlassPrimaryButton(
                        text = "Use Sample in Voice Cloning",
                        onClick = onContinueToCloning,
                        leadingIcon = Icons.Rounded.CheckCircle,
                        testTag = "upload_continue_cloning_button"
                    )
                }
            }
        }
    }
}

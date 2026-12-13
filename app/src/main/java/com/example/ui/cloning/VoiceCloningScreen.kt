package com.example.ui.cloning

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.CapturedVoiceSample
import com.example.domain.model.ChimexSupportedLanguages
import com.example.domain.model.CustomVoiceRecord
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.RecordingLiveMeter
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.components.StudioWaveformSeekBar
import com.example.ui.components.formatByteSize
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalChimexGlassPalette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun VoiceCloningScreen(
    uiState: VoiceCloningUiState,
    meter: RecordingLiveMeter,
    playbackState: AudioPlaybackState,
    onVoiceNameChange: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onOwnsVoiceChange: (Boolean) -> Unit,
    onNoImpersonationChange: (Boolean) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit,
    onOpenMediaUpload: () -> Unit,
    onToggleSamplePlayback: () -> Unit,
    onSeekSample: (Float) -> Unit,
    onDiscardSample: () -> Unit,
    onAnalyzeAndCreate: () -> Unit,
    onUseCreatedVoiceInStudio: (CustomVoiceRecord) -> Unit,
    onDismissMessages: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val glass = LocalChimexGlassPalette.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartRecording()
        } else {
            onMicPermissionDenied()
        }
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
                    modifier = Modifier.testTag("cloning_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cloning_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Authorized mic recording & media audio cloning",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.errorMessage != null) {
                GlassStatusBanner(
                    title = "Voice Cloning Notice",
                    message = uiState.errorMessage,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissMessages
                )
            }

            if (uiState.statusMessage != null) {
                GlassStatusBanner(
                    title = "Cloning Status",
                    message = uiState.statusMessage,
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = MaterialTheme.colorScheme.tertiary
                )
            }

            // Step 1: Consent Verification
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("1. Consent & Rights Verification", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Chimex Voice requires explicit ownership or speaker authorization before capturing any voice sample.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = uiState.ownsVoiceOrAuthorized,
                            onCheckedChange = onOwnsVoiceChange,
                            modifier = Modifier.testTag("cloning_consent_ownership")
                        )
                        Text(
                            text = "This voice is mine, or I hold explicit consent from the speaker.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = uiState.pledgesNoImpersonation,
                            onCheckedChange = onNoImpersonationChange,
                            modifier = Modifier.testTag("cloning_consent_safety")
                        )
                        Text(
                            text = "I will never use this voice profile for impersonation, fraud, or deception.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Step 2: Capture Method (Microphone vs Audio/Video Upload)
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("2. Capture Speech Sample", style = MaterialTheme.typography.titleMedium)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Read cleanly in a quiet room (6–20 seconds):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "\"${stringResource(R.string.cloning_consent_phrase)}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (meter.isRecording) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recording • ${formatDurationMs(meter.elapsedMs)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "${meter.levelDbfs.roundToInt()} dBFS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                val bars = meter.recentLevels.ifEmpty { List(28) { 0.14f } }
                                val slotW = size.width / bars.size
                                val barW = (slotW * 0.56f).coerceAtLeast(3.dp.toPx())
                                val brush = Brush.horizontalGradient(
                                    listOf(glass.accentGradientStart, glass.accentGradientEnd)
                                )
                                bars.forEachIndexed { i, amp ->
                                    val h = (size.height * amp.coerceIn(0.12f, 1f)).coerceAtLeast(4.dp.toPx())
                                    val x = i * slotW + (slotW - barW) / 2f
                                    val y = (size.height - h) / 2f
                                    drawRoundRect(
                                        brush = brush,
                                        topLeft = Offset(x, y),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                    )
                                }
                            }

                            GlassPrimaryButton(
                                text = "Stop & Validate Recording",
                                onClick = onStopRecording,
                                leadingIcon = Icons.Rounded.Stop,
                                testTag = "cloning_stop_record_button"
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassPrimaryButton(
                                text = if (uiState.capturedSample == null) "Record Mic" else "Re-record",
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        onStartRecording()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                enabled = uiState.consentComplete && !uiState.isAnalyzingAndSaving,
                                leadingIcon = Icons.Rounded.Mic,
                                modifier = Modifier.weight(1f),
                                testTag = "cloning_start_record_button"
                            )
                            GlassSecondaryButton(
                                text = "Upload Audio/Video",
                                onClick = onOpenMediaUpload,
                                enabled = uiState.consentComplete && !uiState.isAnalyzingAndSaving,
                                leadingIcon = Icons.Rounded.UploadFile,
                                modifier = Modifier.weight(1f),
                                testTag = "cloning_open_upload_button"
                            )
                        }
                    }
                }
            }

            // Sample Quality & Waveform Preview
            uiState.capturedSample?.let { sample ->
                VoiceSampleQualityCard(
                    sample = sample,
                    playbackState = playbackState,
                    onTogglePlayback = onToggleSamplePlayback,
                    onSeek = onSeekSample,
                    onDiscard = onDiscardSample
                )
            }

            // Step 3: Name & Create Custom Voice Profile
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("3. Voice Identity & AI Profiling", style = MaterialTheme.typography.titleMedium)
                    }

                    GlassTextField(
                        value = uiState.voiceName,
                        onValueChange = onVoiceNameChange,
                        label = "Custom Voice Name",
                        placeholder = "e.g., Studio Narrator or My Podcast Voice",
                        testTag = "cloning_voice_name_input"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChimexSupportedLanguages.take(8).forEach { lang ->
                            FilterChip(
                                selected = uiState.selectedLanguageCode == lang.code,
                                onClick = { onSelectLanguage(lang.code) },
                                label = { Text(lang.label) }
                            )
                        }
                    }

                    if (uiState.isAnalyzingAndSaving) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = uiState.analysisStatus ?: "Profiling voice signature...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    if (uiState.errorMessage != null) {
                        GlassStatusBanner(
                            title = "Voice Cloning Error",
                            message = uiState.errorMessage,
                            icon = Icons.Rounded.ErrorOutline,
                            accentColor = MaterialTheme.colorScheme.error,
                            actionLabel = "Dismiss",
                            onActionClick = onDismissMessages,
                            modifier = Modifier.testTag("cloning_inline_error_banner")
                        )
                    }

                    if (uiState.statusMessage != null && uiState.errorMessage == null) {
                        GlassStatusBanner(
                            title = "Cloning Status",
                            message = uiState.statusMessage,
                            icon = Icons.Rounded.CheckCircle,
                            accentColor = MaterialTheme.colorScheme.tertiary
                        )
                    }

                    GlassPrimaryButton(
                        text = stringResource(R.string.cloning_cta),
                        onClick = onAnalyzeAndCreate,
                        enabled = uiState.consentComplete &&
                            uiState.capturedSample?.quality?.isAcceptable == true &&
                            !uiState.isAnalyzingAndSaving,
                        isLoading = uiState.isAnalyzingAndSaving,
                        leadingIcon = Icons.Rounded.GraphicEq,
                        testTag = "cloning_create_profile_button"
                    )
                }
            }

            uiState.createdVoice?.let { created ->
                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(8.dp))
                            Text("Custom Voice Created: ${created.name}", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "${created.vocalTimbre} • Matched Neural Base: ${created.baseVoiceId} • ${created.accent} (${created.languageCode})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GlassPrimaryButton(
                            text = "Use '${created.name}' in Voice Studio",
                            onClick = { onUseCreatedVoiceInStudio(created) },
                            leadingIcon = Icons.Rounded.GraphicEq,
                            testTag = "cloning_use_created_button"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceSampleQualityCard(
    sample: CapturedVoiceSample,
    playbackState: AudioPlaybackState,
    onTogglePlayback: () -> Unit,
    onSeek: (Float) -> Unit,
    onDiscard: () -> Unit
) {
    val isActive = playbackState.activeTrackId == sample.sampleId
    val isPlaying = isActive && playbackState.playing
    val progress = if (isActive) playbackState.progress else 0f
    val quality = sample.quality

    GlassCard(
        strong = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cloning_quality_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sample.sourceDisplayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${sample.sourceType.label} • ${formatDurationMs(sample.durationMs)} • ${formatByteSize(sample.mp3SizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (quality.isAcceptable) {
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${quality.qualityLabel} (${quality.qualityScore}/100)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (quality.isAcceptable) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onTogglePlayback,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("cloning_sample_play_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Preview sample",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    StudioWaveformSeekBar(
                        peaks = sample.waveformPeaks,
                        progress = progress,
                        isPlaying = isPlaying,
                        onSeek = onSeek,
                        height = 36.dp
                    )
                }
                IconButton(
                    onClick = onDiscard,
                    modifier = Modifier.testTag("cloning_sample_discard_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Discard sample",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Level: ${quality.rmsDbfs.roundToInt()} dBFS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "SNR: ${quality.snrDb.roundToInt()} dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "Clip: %.1f%%", quality.clippedSamplePercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            quality.recommendations.forEach { tip ->
                Text(
                    text = "• $tip",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (quality.isAcceptable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

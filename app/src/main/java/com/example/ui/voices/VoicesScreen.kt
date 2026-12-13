package com.example.ui.voices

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.UiState
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.SavedVoiceRecord
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceSampleSourceType
import com.example.service.voice.AudioPlaybackState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.studio.StudioEditorUiState

private enum class VoicesSection(val label: String) {
    DISCOVER("Discover Voices"),
    MY_VOICES("My Voices")
}

private enum class VoiceCatalogFilter(val label: String) {
    ALL("All"),
    CLONED("Custom Clones"),
    GEMINI("Gemini Cloud"),
    DEVICE("Device TTS"),
    FEMALE("Female"),
    MALE("Male")
}

@Composable
fun VoicesScreen(
    editorState: StudioEditorUiState,
    savedVoicesState: UiState<List<SavedVoiceRecord>>,
    customVoicesState: UiState<List<CustomVoiceRecord>> = UiState.Success(emptyList()),
    playbackState: AudioPlaybackState,
    onPreviewVoice: (VoiceCatalogItem) -> Unit,
    onPlayCustomSample: (CustomVoiceRecord) -> Unit = {},
    onToggleSaveVoice: (VoiceCatalogItem, Boolean) -> Unit,
    onRemoveSavedVoice: (SavedVoiceRecord) -> Unit,
    onRenameCustomVoice: (voiceId: String, newName: String) -> Unit = { _, _ -> },
    onDeleteCustomVoice: (CustomVoiceRecord) -> Unit = {},
    onUseVoiceInStudio: (VoiceCatalogItem) -> Unit,
    onRefreshDeviceVoices: () -> Unit,
    onOpenVoiceCloning: () -> Unit = {},
    onOpenMediaUpload: () -> Unit = {},
    bottomPadding: PaddingValues
) {
    var activeSection by rememberSaveable { mutableStateOf(VoicesSection.DISCOVER) }
    var activeFilter by rememberSaveable { mutableStateOf(VoiceCatalogFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var renamingVoice by remember { mutableStateOf<CustomVoiceRecord?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingVoice by remember { mutableStateOf<CustomVoiceRecord?>(null) }

    val savedRecords = (savedVoicesState as? UiState.Success<List<SavedVoiceRecord>>)?.data.orEmpty()
    val customRecords = (customVoicesState as? UiState.Success<List<CustomVoiceRecord>>)?.data.orEmpty()
    val savedVoiceIds = remember(savedRecords) {
        savedRecords.map { it.voiceId }.toSet()
    }

    val filteredVoices = remember(editorState.allCatalogVoices, activeFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        editorState.allCatalogVoices.filter { voice ->
            val matchesFilter = when (activeFilter) {
                VoiceCatalogFilter.ALL -> true
                VoiceCatalogFilter.CLONED -> voice.providerId == VoiceProviderId.CUSTOM_CLONE
                VoiceCatalogFilter.GEMINI -> voice.providerId == VoiceProviderId.GEMINI_AI_LOGIC
                VoiceCatalogFilter.DEVICE -> voice.providerId == VoiceProviderId.ANDROID_TTS
                VoiceCatalogFilter.FEMALE -> voice.gender.equals("Female", ignoreCase = true)
                VoiceCatalogFilter.MALE -> voice.gender.equals("Male", ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                voice.name.lowercase().contains(q) ||
                voice.toneLabel.lowercase().contains(q) ||
                voice.accentLabel.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 16.dp,
                bottom = bottomPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.voices_title),
                            style = MaterialTheme.typography.headlineLarge
                        )
                        Row {
                            IconButton(
                                onClick = onOpenVoiceCloning,
                                modifier = Modifier.testTag("voices_clone_shortcut")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Create custom voice")
                            }
                            IconButton(
                                onClick = onRefreshDeviceVoices,
                                modifier = Modifier.testTag("voices_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh device voices")
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoicesSection.entries.forEach { section ->
                            FilterChip(
                                selected = activeSection == section,
                                onClick = { activeSection = section },
                                label = { Text(section.label) },
                                modifier = Modifier.testTag("voices_tab_${section.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (activeSection == VoicesSection.DISCOVER) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "Search voices, tones, or accents",
                            leadingIcon = Icons.Rounded.Search,
                            testTag = "voices_search_input"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceCatalogFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = activeFilter == filter,
                                    onClick = { activeFilter = filter },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.testTag("voices_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (filteredVoices.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No voices match your current filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredVoices, key = { it.id }) { voice ->
                        val isSaved = voice.voiceId in savedVoiceIds
                        val isPreviewLoading = editorState.previewingVoiceId == voice.id
                        val isPreviewPlaying = playbackState.activeTrackId == "preview_${voice.id}" && playbackState.playing

                        VoiceCatalogCard(
                            voice = voice,
                            isSaved = isSaved,
                            isSelectedInStudio = editorState.selectedVoice.id == voice.id,
                            isPreviewLoading = isPreviewLoading,
                            isPreviewPlaying = isPreviewPlaying,
                            onPreview = { onPreviewVoice(voice) },
                            onToggleSave = { onToggleSaveVoice(voice, isSaved) },
                            onUseInStudio = { onUseVoiceInStudio(voice) }
                        )
                    }
                }
            } else {
                // MY VOICES section — Voice Cloning CTA + Custom Cloned Voices + Bookmarked Voices
                item {
                    GlassCard(
                        strong = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voices_create_clone_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Authorized Voice Cloning", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Record a microphone sample or extract speech from video & audio files with consent verification.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassPrimaryButton(
                                    text = "Voice Cloning Studio",
                                    onClick = onOpenVoiceCloning,
                                    leadingIcon = Icons.Rounded.Mic,
                                    modifier = Modifier.weight(1.1f),
                                    testTag = "voices_open_cloning_button"
                                )
                                GlassSecondaryButton(
                                    text = "Upload Media",
                                    onClick = onOpenMediaUpload,
                                    leadingIcon = Icons.Rounded.UploadFile,
                                    modifier = Modifier.weight(0.9f),
                                    testTag = "voices_open_upload_button"
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Custom Cloned Voices (${customRecords.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                when (customVoicesState) {
                    is UiState.Loading -> {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Loading your custom voice profiles...")
                                }
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            GlassStatusBanner(
                                title = "Custom Voices Sync Issue",
                                message = customVoicesState.message,
                                icon = Icons.Rounded.Mic,
                                accentColor = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (customRecords.isEmpty()) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No custom cloned voices yet. Tap Voice Cloning Studio above to capture and verify your voice profile.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(customRecords, key = { "custom_${it.docId}" }) { custom ->
                                val catalogVoice = custom.toVoiceCatalogItem()
                                val isClonePlaying = playbackState.activeTrackId == "preview_${catalogVoice.id}" && playbackState.playing
                                val isSamplePlaying = playbackState.activeTrackId == "sample_${custom.docId}" && playbackState.playing

                                CustomVoiceProfileCard(
                                    record = custom,
                                    isClonePreviewLoading = editorState.previewingVoiceId == catalogVoice.id,
                                    isClonePlaying = isClonePlaying,
                                    isSamplePlaying = isSamplePlaying,
                                    onPlaySample = { onPlayCustomSample(custom) },
                                    onPreviewClone = { onPreviewVoice(catalogVoice) },
                                    onRename = {
                                        renamingVoice = custom
                                        renameText = custom.name
                                    },
                                    onDelete = { deletingVoice = custom },
                                    onUseInStudio = { onUseVoiceInStudio(catalogVoice) }
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Bookmarked Catalog Voices (${savedRecords.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                when (savedVoicesState) {
                    is UiState.Loading -> {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Loading your saved voices...")
                                }
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            GlassStatusBanner(
                                title = "Saved Voices Sync Issue",
                                message = savedVoicesState.message,
                                icon = Icons.Rounded.Mic,
                                accentColor = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (savedRecords.isEmpty()) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("No Saved Voices Yet", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Bookmark any voice in Discover Voices for instant access across your devices.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(savedRecords, key = { it.docId }) { saved ->
                                val matchingCatalog = editorState.allCatalogVoices.firstOrNull {
                                    it.voiceId == saved.voiceId && it.providerId.id == saved.providerId
                                }
                                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = saved.name.take(2).uppercase(),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(saved.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "${saved.toneLabel} • ${saved.languageCode}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (matchingCatalog != null) {
                                            TextButton(onClick = { onUseVoiceInStudio(matchingCatalog) }) {
                                                Text("Use")
                                            }
                                        }
                                        IconButton(onClick = { onRemoveSavedVoice(saved) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bookmark,
                                                contentDescription = "Remove saved voice",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingVoice?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingVoice = null },
            title = { Text("Rename Custom Voice") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { if (it.length <= 80) renameText = it },
                    label = { Text("Voice Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameCustomVoice(target.docId, renameText)
                        renamingVoice = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingVoice = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    deletingVoice?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingVoice = null },
            title = { Text("Delete Custom Voice?") },
            text = { Text("Remove '${target.name}' and its local voice sample? Previously generated MP3s stay in your Library.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCustomVoice(target)
                        deletingVoice = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingVoice = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CustomVoiceProfileCard(
    record: CustomVoiceRecord,
    isClonePreviewLoading: Boolean,
    isClonePlaying: Boolean,
    isSamplePlaying: Boolean,
    onPlaySample: () -> Unit,
    onPreviewClone: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onUseInStudio: () -> Unit
) {
    GlassCard(
        strong = true,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_voice_card_${record.docId}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = record.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${record.qualityScore}/100",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Text(
                        text = "${VoiceSampleSourceType.fromId(record.sourceType).label} • ${record.accent} • ${record.languageCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = record.vocalTimbre,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRename, modifier = Modifier.testTag("custom_voice_rename_${record.docId}")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename custom voice")
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("custom_voice_delete_${record.docId}")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete custom voice", tint = MaterialTheme.colorScheme.error)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onPlaySample,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("custom_voice_sample_${record.docId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSamplePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play raw sample",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sample", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Surface(
                    onClick = onPreviewClone,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("custom_voice_preview_${record.docId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isClonePreviewLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (isClonePlaying) Icons.Rounded.Pause else Icons.Rounded.GraphicEq,
                                contentDescription = "Preview AI voice",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("AI Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Spacer(Modifier.weight(1f))

                Surface(
                    onClick = onUseInStudio,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("custom_voice_use_${record.docId}")
                ) {
                    Text(
                        text = "Use in Studio",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceCatalogCard(
    voice: VoiceCatalogItem,
    isSaved: Boolean,
    isSelectedInStudio: Boolean,
    isPreviewLoading: Boolean,
    isPreviewPlaying: Boolean,
    onPreview: () -> Unit,
    onToggleSave: () -> Unit,
    onUseInStudio: () -> Unit
) {
    GlassCard(
        strong = isSelectedInStudio,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_card_${voice.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = voice.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = voice.providerId.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Text(
                        text = "${voice.toneLabel} • ${voice.accentLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier.testTag("voice_bookmark_${voice.id}")
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isSaved) "Remove bookmark" else "Save voice",
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onPreview,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("voice_preview_${voice.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isPreviewLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Preview voice",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isPreviewPlaying) "Pause" else "Preview",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    onClick = onUseInStudio,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("voice_use_${voice.id}")
                ) {
                    Text(
                        text = if (isSelectedInStudio) "Active in Studio" else "Use in Studio",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

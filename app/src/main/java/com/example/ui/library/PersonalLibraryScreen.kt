package com.example.ui.library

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.UiState
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.LibraryFilter
import com.example.domain.model.LibrarySort
import com.example.domain.model.SavedVoiceRecord
import com.example.service.voice.AudioPlaybackState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.components.formatByteSize
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalChimexGlassPalette

@Composable
fun PersonalLibraryScreen(
    generationsState: UiState<List<AudioGenerationRecord>>,
    savedVoicesState: UiState<List<SavedVoiceRecord>>,
    playbackState: AudioPlaybackState,
    searchQuery: String,
    activeFilter: LibraryFilter,
    activeSort: LibrarySort,
    statusMessage: String?,
    errorMessage: String?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    onPlayOrToggle: (AudioGenerationRecord) -> Unit,
    onSeekAudio: (Float) -> Unit,
    onToggleFavorite: (AudioGenerationRecord) -> Unit,
    onDownloadMp3: (AudioGenerationRecord) -> Unit,
    onShareAudio: (AudioGenerationRecord) -> Unit,
    onPublishToSocial: ((AudioGenerationRecord) -> Unit)? = null,
    onRenameGeneration: (generationId: String, newTitle: String) -> Unit,
    onDeleteGeneration: (AudioGenerationRecord) -> Unit,
    onRemoveSavedVoice: (SavedVoiceRecord) -> Unit,
    onOpenStudio: () -> Unit,
    onDismissMessages: () -> Unit,
    onBack: () -> Unit
) {
    var pendingRename by remember { mutableStateOf<AudioGenerationRecord?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<AudioGenerationRecord?>(null) }

    val allRecords = (generationsState as? UiState.Success<List<AudioGenerationRecord>>)?.data.orEmpty()
    val savedVoices = (savedVoicesState as? UiState.Success<List<SavedVoiceRecord>>)?.data.orEmpty()

    val filteredRecords = remember(allRecords, searchQuery, activeFilter, activeSort) {
        val q = searchQuery.trim().lowercase()
        val filtered = allRecords.filter { item ->
            val matchesFilter = when (activeFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.FAVORITES -> item.favorite
                LibraryFilter.DOWNLOADED -> item.downloaded
            }
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.text.lowercase().contains(q) ||
                item.voiceName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        when (activeSort) {
            LibrarySort.NEWEST -> filtered.sortedByDescending { it.createdAt?.seconds ?: 0L }
            LibrarySort.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            LibrarySort.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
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
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("library_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.library_title),
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "${allRecords.size} recordings • ${savedVoices.size} saved voices",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (statusMessage != null) {
                        GlassStatusBanner(
                            title = "Library Update",
                            message = statusMessage,
                            icon = Icons.Rounded.CheckCircle,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            actionLabel = "Dismiss",
                            onActionClick = onDismissMessages
                        )
                    }
                    if (errorMessage != null) {
                        GlassStatusBanner(
                            title = "Library Notice",
                            message = errorMessage,
                            icon = Icons.Rounded.ErrorOutline,
                            accentColor = MaterialTheme.colorScheme.error,
                            actionLabel = "Dismiss",
                            onActionClick = onDismissMessages
                        )
                    }

                    GlassTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        label = "Search recordings or voices",
                        leadingIcon = Icons.Rounded.Search,
                        testTag = "library_search_input"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LibraryFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { onFilterChange(filter) },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sort:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LibrarySort.entries.forEach { sort ->
                            FilterChip(
                                selected = activeSort == sort,
                                onClick = { onSortChange(sort) },
                                label = { Text(sort.label) },
                                modifier = Modifier.testTag("library_sort_${sort.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (savedVoices.isNotEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Saved Voices (${savedVoices.size})", style = MaterialTheme.typography.titleMedium)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                savedVoices.forEach { saved ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { onRemoveSavedVoice(saved) },
                                        label = { Text("${saved.name} (${saved.languageCode}) ×") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (generationsState) {
                is UiState.Loading -> {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Loading your Personal Library...")
                            }
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        GlassStatusBanner(
                            title = "Library Sync Error",
                            message = generationsState.message,
                            icon = Icons.Rounded.ErrorOutline,
                            accentColor = MaterialTheme.colorScheme.error
                        )
                    }
                }

                is UiState.Success -> {
                    if (filteredRecords.isEmpty()) {
                        item {
                            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = if (allRecords.isEmpty()) {
                                            stringResource(R.string.library_empty_title)
                                        } else {
                                            "No Matching Clips"
                                        },
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = if (allRecords.isEmpty()) {
                                            stringResource(R.string.library_empty_subtitle)
                                        } else {
                                            "Try clearing your search or switching library filter chips."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    GlassPrimaryButton(
                                        text = "Open AI Voice Studio",
                                        onClick = onOpenStudio,
                                        leadingIcon = Icons.Rounded.GraphicEq,
                                        testTag = "library_empty_studio_cta"
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredRecords, key = { it.docId }) { record ->
                            val isActive = playbackState.activeTrackId == record.docId
                            LibraryClipCard(
                                record = record,
                                isActiveTrack = isActive,
                                playbackState = playbackState,
                                onPlayPause = { onPlayOrToggle(record) },
                                onSeek = onSeekAudio,
                                onToggleFavorite = { onToggleFavorite(record) },
                                onDownload = { onDownloadMp3(record) },
                                onShare = { onShareAudio(record) },
                                onPublishToSocial = onPublishToSocial?.let { cb -> { cb(record) } },
                                onRequestRename = {
                                    renameDraft = record.title
                                    pendingRename = record
                                },
                                onRequestDelete = { pendingDelete = record }
                            )
                        }
                    }
                }
            }
        }
    }

    pendingRename?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text("Rename Recording") },
            text = {
                GlassTextField(
                    value = renameDraft,
                    onValueChange = { if (it.length <= 120) renameDraft = it },
                    label = "Title",
                    testTag = "library_rename_input"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameGeneration(target.docId, renameDraft)
                        pendingRename = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Recording?") },
            text = { Text("Remove \"${target.title}\" and its exported MP3 from your library?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGeneration(target)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LibraryClipCard(
    record: AudioGenerationRecord,
    isActiveTrack: Boolean,
    playbackState: AudioPlaybackState,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onPublishToSocial: (() -> Unit)?,
    onRequestRename: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val glass = LocalChimexGlassPalette.current
    val isPlaying = isActiveTrack && playbackState.playing

    GlassCard(
        strong = isActiveTrack,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_card_${record.docId}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("library_play_${record.docId}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(glass.accentGradientStart, glass.accentGradientEnd)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${record.voiceName} • ${record.languageCode} • ${formatDurationMs(record.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${record.format.uppercase()} ${formatByteSize(record.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = record.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (isActiveTrack) {
                Column {
                    Slider(
                        value = playbackState.progress,
                        onValueChange = onSeek,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(playbackState.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDurationMs(playbackState.durationMs.coerceAtLeast(record.durationMs)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("library_favorite_${record.docId}")
                ) {
                    Icon(
                        imageVector = if (record.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (record.favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDownload,
                    modifier = Modifier.testTag("library_download_${record.docId}")
                ) {
                    Icon(
                        imageVector = if (record.downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        contentDescription = "Download MP3",
                        tint = if (record.downloaded) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("library_share_${record.docId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share MP3",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (onPublishToSocial != null) {
                    IconButton(
                        onClick = onPublishToSocial,
                        modifier = Modifier.testTag("library_publish_feed_${record.docId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Share to Social Feed",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                IconButton(
                    onClick = onRequestRename,
                    modifier = Modifier.testTag("library_rename_${record.docId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DriveFileRenameOutline,
                        contentDescription = "Rename",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier.testTag("library_delete_${record.docId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

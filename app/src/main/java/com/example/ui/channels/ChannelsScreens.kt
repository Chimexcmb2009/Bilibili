package com.example.ui.channels

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.ChannelMember
import com.example.domain.model.ChannelPost
import com.example.domain.model.CommunityChannel
import com.example.domain.model.CreatorDirectoryEntry
import com.example.service.voice.AudioPlaybackState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassTextField

@Composable
fun ChannelsDirectorySection(
    channels: List<CommunityChannel>,
    searchQuery: String,
    isSubmitting: Boolean,
    onSearchChange: (String) -> Unit,
    onCreateChannel: (name: String, description: String, isPrivate: Boolean, avatarUri: Uri?) -> Unit,
    onOpenChannel: (CommunityChannel) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreateChannelDialog(
            isSubmitting = isSubmitting,
            onCreate = { name, desc, priv, uri ->
                onCreateChannel(name, desc, priv, uri)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Voice Channels", style = MaterialTheme.typography.titleLarge)
            GlassPrimaryButton(
                text = "New Channel",
                onClick = { showCreateDialog = true },
                leadingIcon = Icons.Rounded.Add,
                modifier = Modifier.widthIn(min = 130.dp),
                testTag = "create_channel_button"
            )
        }

        GlassTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            label = "Discover public channels",
            leadingIcon = Icons.Rounded.Search,
            testTag = "channels_search_input"
        )

        if (channels.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No channels available yet. Create a public or private voice community above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            channels.forEach { ch ->
                GlassCard(
                    onClick = { onOpenChannel(ch) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("channel_card_${ch.docId}"),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (ch.isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(ch.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${if (ch.isPrivate) "Private" else "Public"} • ${ch.subscriberCount} subscribers",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (ch.description.isNotBlank()) {
                                    Text(ch.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelDetailScreen(
    channel: CommunityChannel,
    currentUserId: String,
    members: List<ChannelMember>,
    posts: List<ChannelPost>,
    creatorsDirectory: List<CreatorDirectoryEntry>,
    generations: List<AudioGenerationRecord>,
    playbackState: AudioPlaybackState,
    isSubmitting: Boolean,
    onToggleSubscribe: (Boolean) -> Unit,
    onAddMember: (uid: String, username: String, makeAdmin: Boolean) -> Unit,
    onPublishPost: (title: String, body: String, isAnnouncement: Boolean, audioUri: Uri?, clip: AudioGenerationRecord?) -> Unit,
    onPlayAudio: (ChannelPost) -> Unit,
    onBack: () -> Unit
) {
    val isAdmin = currentUserId in channel.adminUids || channel.ownerUid == currentUserId
    val isSubscribed = members.any { it.userId == currentUserId } || isAdmin
    var showComposer by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }

    if (showComposer) {
        CreateChannelPostDialog(
            generations = generations,
            isSubmitting = isSubmitting,
            onPublish = { title, body, ann, uri, clip ->
                onPublishPost(title, body, ann, uri, clip)
                showComposer = false
            },
            onDismiss = { showComposer = false }
        )
    }

    if (showMembersDialog) {
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            title = { Text("Channel Members & Admins (${members.size})") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    members.forEach { m ->
                        Text("@${m.username} • ${m.role}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (isAdmin && creatorsDirectory.isNotEmpty()) {
                        Text("Add Member / Admin", style = MaterialTheme.typography.labelLarge)
                        creatorsDirectory.filter { c -> members.none { it.userId == c.userId } }.take(6).forEach { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("@${c.username}", style = MaterialTheme.typography.bodySmall)
                                Row {
                                    TextButton(onClick = { onAddMember(c.userId, c.username, false) }) { Text("Add") }
                                    TextButton(onClick = { onAddMember(c.userId, c.username, true) }) { Text("+Admin") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMembersDialog = false }) { Text("Close") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("channel_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Text(channel.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { showMembersDialog = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Members")
                }
            }

            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${if (channel.isPrivate) "Private Community" else "Public Channel"} • ${channel.subscriberCount} subscribers",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (channel.description.isNotBlank()) {
                        Text(channel.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (channel.ownerUid != currentUserId) {
                            GlassSecondaryButton(
                                text = if (isSubscribed) "Subscribed ✓" else "Subscribe",
                                onClick = { onToggleSubscribe(isSubscribed) },
                                modifier = Modifier.weight(1f),
                                testTag = "channel_subscribe_button"
                            )
                        }
                        if (isAdmin) {
                            GlassPrimaryButton(
                                text = "Broadcast Post",
                                onClick = { showComposer = true },
                                leadingIcon = Icons.Rounded.Campaign,
                                modifier = Modifier.weight(1f),
                                testTag = "channel_post_button"
                            )
                        }
                    }
                }
            }

            if (posts.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No announcements or audio broadcasts yet.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                posts.forEach { post ->
                    val playing = playbackState.activeTrackId == "cpost_${post.docId}" && playbackState.playing
                    GlassCard(
                        strong = post.isAnnouncement,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("channel_post_card_${post.docId}")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (post.isAnnouncement) {
                                Text("ANNOUNCEMENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (post.title.isNotBlank()) {
                                Text(post.title, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(post.body, style = MaterialTheme.typography.bodyMedium)
                            if (post.audioUrl.isNotBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                        .clickable { onPlayAudio(post) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play broadcast audio",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (playing) "Playing Broadcast..." else "Play Channel Audio")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateChannelDialog(
    isSubmitting: Boolean,
    onCreate: (name: String, description: String, isPrivate: Boolean, avatarUri: Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) avatarUri = uri
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Create Voice Channel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassTextField(value = name, onValueChange = { if (it.length <= 80) name = it }, label = "Channel Name", testTag = "channel_name_input")
                GlassTextField(value = description, onValueChange = { if (it.length <= 300) description = it }, label = "Description", singleLine = false, minLines = 2)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Private Channel", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it }, modifier = Modifier.testTag("channel_private_switch"))
                }
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (avatarUri != null) "Cover Photo Selected ✓" else "Pick Cover Image")
                }
            }
        },
        confirmButton = {
            GlassPrimaryButton(
                text = "Create",
                onClick = { onCreate(name, description, isPrivate, avatarUri) },
                isLoading = isSubmitting,
                testTag = "submit_create_channel"
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateChannelPostDialog(
    generations: List<AudioGenerationRecord>,
    isSubmitting: Boolean,
    onPublish: (title: String, body: String, isAnnouncement: Boolean, audioUri: Uri?, clip: AudioGenerationRecord?) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var isAnnouncement by remember { mutableStateOf(false) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var clip by remember { mutableStateOf<AudioGenerationRecord?>(null) }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) audioUri = uri
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Publish to Channel") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassTextField(value = title, onValueChange = { title = it }, label = "Title / Headline", testTag = "channel_post_title_input")
                GlassTextField(value = body, onValueChange = { body = it }, label = "Update or announcement", singleLine = false, minLines = 3, testTag = "channel_post_body_input")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pin as Announcement", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isAnnouncement, onCheckedChange = { isAnnouncement = it })
                }
                OutlinedButton(onClick = { audioPicker.launch("audio/*") }) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (audioUri != null) "Audio Attached ✓" else "Attach Audio File")
                }
                generations.take(3).forEach { gen ->
                    val picked = clip?.docId == gen.docId
                    TextButton(onClick = { clip = if (picked) null else gen }) {
                        Text(if (picked) "✓ Attached: ${gen.title}" else "Attach Studio Clip: ${gen.title}")
                    }
                }
            }
        },
        confirmButton = {
            GlassPrimaryButton(
                text = "Publish",
                onClick = { onPublish(title, body, isAnnouncement, audioUri, clip) },
                isLoading = isSubmitting,
                testTag = "submit_channel_post"
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

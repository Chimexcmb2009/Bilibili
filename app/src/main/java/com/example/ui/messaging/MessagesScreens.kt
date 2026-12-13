package com.example.ui.messaging

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.CallSession
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatThread
import com.example.domain.model.CommunityChannel
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.PresenceRecord
import com.example.domain.model.UserPrivateProfile
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.RecordingLiveMeter
import com.example.ui.channels.ChannelsDirectorySection
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField

enum class ConnectSegment(val label: String) {
    CHATS("Chats & Groups"),
    CHANNELS("Channels"),
    CALLS("Call History")
}

@Composable
fun ConnectHubScreen(
    currentUserId: String,
    chats: List<ChatThread>,
    channels: List<CommunityChannel>,
    channelSearch: String,
    callHistory: List<CallSession>,
    creators: List<CreatorDirectoryEntry>,
    friendUids: Set<String>,
    presenceMap: Map<String, PresenceRecord>,
    isSending: Boolean,
    errorMessage: String?,
    onStartDirectChat: (CreatorDirectoryEntry, Boolean) -> Unit,
    onCreateGroup: (String, String, List<String>, Uri?, Boolean, Boolean) -> Unit,
    onOpenChat: (ChatThread) -> Unit,
    onChannelSearchChange: (String) -> Unit,
    onCreateChannel: (String, String, Boolean, Uri?) -> Unit,
    onOpenChannel: (CommunityChannel) -> Unit,
    onRedialCall: (peerUid: String, peerName: String, isVideo: Boolean) -> Unit,
    onDismissError: () -> Unit,
    bottomPadding: PaddingValues
) {
    var selectedSegment by remember { mutableStateOf(ConnectSegment.CHATS) }
    var showNewDmDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    if (showNewDmDialog) {
        NewDirectChatDialog(
            creators = creators,
            friendUids = friendUids,
            onSelectCreator = { creator, isFriend ->
                showNewDmDialog = false
                onStartDirectChat(creator, isFriend)
            },
            onDismiss = { showNewDmDialog = false }
        )
    }

    if (showNewGroupDialog) {
        CreateGroupDialog(
            creators = creators,
            isCreating = isSending,
            onCreateGroup = { name, desc, members, uri, msgAdmins, addAdmins ->
                showNewGroupDialog = false
                onCreateGroup(name, desc, members, uri, msgAdmins, addAdmins)
            },
            onDismiss = { showNewGroupDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottomPadding)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Connect Hub", style = MaterialTheme.typography.headlineLarge)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConnectSegment.entries.forEach { seg ->
                    FilterChip(
                        selected = selectedSegment == seg,
                        onClick = { selectedSegment = seg },
                        label = { Text(seg.label) },
                        modifier = Modifier.testTag("connect_tab_${seg.name.lowercase()}")
                    )
                }
            }

            errorMessage?.let { err ->
                GlassStatusBanner(
                    title = "Communication Notice",
                    message = err,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissError
                )
            }

            when (selectedSegment) {
                ConnectSegment.CHATS -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassSecondaryButton(
                            text = "New Chat",
                            onClick = { showNewDmDialog = true },
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.weight(1f),
                            testTag = "new_direct_chat_button"
                        )
                        GlassSecondaryButton(
                            text = "New Group",
                            onClick = { showNewGroupDialog = true },
                            leadingIcon = Icons.Rounded.GroupAdd,
                            modifier = Modifier.weight(1f),
                            testTag = "new_group_chat_button"
                        )
                    }

                    if (chats.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No 1:1 chats or groups yet. Start a direct chat with a creator or create a voice group above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        chats.forEach { chat ->
                            val peerUid = chat.memberUids.firstOrNull { it != currentUserId }
                            val peerCreator = peerUid?.let { id -> creators.firstOrNull { it.userId == id } }
                            val title = if (chat.isGroup) chat.name else (peerCreator?.fullName ?: chat.name.ifBlank { "Creator" })
                            val peerOnline = !chat.isGroup && peerUid != null &&
                                (presenceMap[peerUid]?.let { it.online && it.showOnlineStatus } == true)
                            val someoneTyping = chat.typingUids.any { it != currentUserId }

                            GlassCard(
                                onClick = { onOpenChat(chat) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_thread_${chat.docId}"),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (chat.isGroup) Icons.Rounded.Group else Icons.Rounded.Mic,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(title, style = MaterialTheme.typography.titleMedium)
                                            if (peerOnline) {
                                                Spacer(Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.tertiary)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (someoneTyping) "Typing..." else chat.lastMessageText.ifBlank { "Tap to chat or send a voice note" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (someoneTyping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ConnectSegment.CHANNELS -> {
                    ChannelsDirectorySection(
                        channels = channels,
                        searchQuery = channelSearch,
                        isSubmitting = isSending,
                        onSearchChange = onChannelSearchChange,
                        onCreateChannel = onCreateChannel,
                        onOpenChannel = onOpenChannel
                    )
                }

                ConnectSegment.CALLS -> {
                    if (callHistory.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No audio or video calls yet. Start a WebRTC call from any 1:1 chat or creator profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        callHistory.forEach { call ->
                            val isOutgoing = call.callerUid == currentUserId
                            val peerUid = if (isOutgoing) call.calleeUid else call.callerUid
                            val peerName = if (isOutgoing) call.calleeName else call.callerName
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("call_history_${call.docId}"),
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(peerName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${if (isOutgoing) "Outgoing" else "Incoming"} ${call.callType} • ${call.status} (${call.durationSec}s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRedialCall(peerUid, peerName, call.callType == "video") },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            if (call.callType == "video") Icons.Rounded.Videocam else Icons.Rounded.Call,
                                            contentDescription = "Redial"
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

@Composable
fun ChatDetailScreen(
    chat: ChatThread,
    profile: UserPrivateProfile,
    messages: List<ChatMessage>,
    creators: List<CreatorDirectoryEntry>,
    presenceMap: Map<String, PresenceRecord>,
    generations: List<AudioGenerationRecord>,
    recorderMeter: RecordingLiveMeter,
    playbackState: AudioPlaybackState,
    uiState: MessagingUiState,
    onTypingChanged: (Boolean) -> Unit,
    onSendText: (String) -> Unit,
    onSendImage: (Uri, String) -> Unit,
    onSendAudio: (Uri?, AudioGenerationRecord?) -> Unit,
    onStartVoiceNote: () -> Unit,
    onStopVoiceNote: () -> Unit,
    onMicPermissionDenied: () -> Unit,
    onPlayAudio: (ChatMessage) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onUpdateGroupSettings: (String, String, Boolean, Boolean) -> Unit,
    onUpdateGroupMembersAdmins: (List<String>, List<String>) -> Unit,
    onStartCall: (peerUid: String, peerName: String, isVideo: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var draftText by remember { mutableStateOf("") }
    var showGroupDialog by remember { mutableStateOf(false) }

    val peerUid = if (!chat.isGroup) chat.memberUids.firstOrNull { it != profile.userId } else null
    val peerCreator = peerUid?.let { id -> creators.firstOrNull { it.userId == id } }
    val chatTitle = if (chat.isGroup) chat.name else (peerCreator?.fullName ?: chat.name.ifBlank { "Direct Chat" })
    val peerOnline = !chat.isGroup && peerUid != null &&
        (presenceMap[peerUid]?.let { it.online && it.showOnlineStatus } == true)
    val someoneTyping = chat.typingUids.any { it != profile.userId }

    val isAdmin = profile.userId in chat.adminUids
    val canSendMessages = !chat.onlyAdminsCanMessage || isAdmin

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartVoiceNote() else onMicPermissionDenied()
    }
    val callPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSendImage(uri, draftText)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onSendAudio(uri, null)
    }

    if (showGroupDialog && chat.isGroup) {
        GroupManagementDialog(
            chat = chat,
            currentUserId = profile.userId,
            creators = creators,
            onUpdateSettings = onUpdateGroupSettings,
            onUpdateMembersAdmins = onUpdateGroupMembersAdmins,
            onDismiss = { showGroupDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(chatTitle, style = MaterialTheme.typography.titleMedium)
                val subtitle = when {
                    someoneTyping -> "Typing..."
                    chat.isGroup -> "${chat.memberUids.size} members"
                    peerOnline -> "Online"
                    else -> "Direct message"
                }
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (!chat.isGroup && peerUid != null) {
                IconButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            onStartCall(peerUid, chatTitle, false)
                        } else {
                            callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("chat_audio_call_button")
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Start Audio Call")
                }
                IconButton(
                    onClick = {
                        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (hasAudio && hasCam) {
                            onStartCall(peerUid, chatTitle, true)
                        } else {
                            callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("chat_video_call_button")
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Start Video Call")
                }
            } else if (chat.isGroup) {
                IconButton(
                    onClick = { showGroupDialog = true },
                    modifier = Modifier.size(48.dp).testTag("group_info_button")
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = "Group Info")
                }
            }
        }

        uiState.errorMessage?.let { err ->
            Spacer(Modifier.height(6.dp))
            GlassStatusBanner(
                title = "Messaging Error",
                message = err,
                icon = Icons.Rounded.ErrorOutline,
                accentColor = MaterialTheme.colorScheme.error
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.docId }) { msg ->
                val isMine = msg.senderUid == profile.userId
                val isPlaying = playbackState.activeTrackId == "msg_${msg.docId}" && playbackState.playing
                val canDelete = !msg.deleted && (isMine || isAdmin)
                val readByPeer = msg.readByUids.any { it != profile.userId }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    GlassCard(
                        strong = isMine,
                        modifier = Modifier
                            .widthIn(max = 310.dp)
                            .testTag("message_bubble_${msg.docId}"),
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (chat.isGroup && !isMine) {
                                Text(msg.senderName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (msg.deleted) {
                                Text(
                                    "This message was deleted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                if (msg.messageType == "image" && msg.mediaUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = msg.mediaUrl,
                                        contentDescription = "Shared photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                                if ((msg.messageType == "voice" || msg.messageType == "audio") && msg.mediaUrl.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                            .clickable { onPlayAudio(msg) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play voice message",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (msg.messageType == "voice") "Voice Note (${(msg.audioDurationMs / 1000L).coerceAtLeast(1L)}s)" else msg.text,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                if (msg.text.isNotBlank() && msg.messageType != "voice") {
                                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!msg.deleted) {
                                    listOf("❤️", "👍", "🔥").forEach { emoji ->
                                        Text(
                                            text = emoji,
                                            modifier = Modifier
                                                .clickable { onToggleReaction(msg, emoji) }
                                                .padding(2.dp)
                                        )
                                    }
                                }
                                if (msg.reactions.isNotEmpty()) {
                                    Text(
                                        msg.reactions.values.distinct().joinToString(" "),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (isMine) {
                                    Text(
                                        if (readByPeer) "Read" else "Sent",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (canDelete) {
                                    IconButton(
                                        onClick = { onDeleteMessage(msg.docId) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete message", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!canSendMessages) {
            Text(
                "Only group administrators can send messages in this group.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp)
            )
        } else {
            if (recorderMeter.isRecording) {
                Text(
                    "Recording voice note (${recorderMeter.elapsedMs / 1000}s)... Tap Stop to send.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Send image")
                }
                IconButton(
                    onClick = { audioPicker.launch("audio/*") },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = "Share audio file")
                }
                GlassTextField(
                    value = draftText,
                    onValueChange = {
                        draftText = it
                        onTypingChanged(it.isNotBlank())
                    },
                    label = "Message...",
                    modifier = Modifier.weight(1f),
                    testTag = "chat_message_input"
                )
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        if (recorderMeter.isRecording) {
                            onStopVoiceNote()
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            onStartVoiceNote()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("chat_voice_note_button")
                ) {
                    Icon(
                        if (recorderMeter.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = "Voice note",
                        tint = if (recorderMeter.isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        if (draftText.isNotBlank()) {
                            onSendText(draftText)
                            draftText = ""
                            onTypingChanged(false)
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                }
            }
        }
    }
}

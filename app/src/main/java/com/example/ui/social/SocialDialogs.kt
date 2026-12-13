package com.example.ui.social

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.PostComment
import com.example.domain.model.SocialPost
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.profile.AvatarDisplay

@Composable
fun CreatePostDialog(
    generations: List<AudioGenerationRecord>,
    customVoices: List<CustomVoiceRecord>,
    allowVoiceSharing: Boolean,
    isPublishing: Boolean,
    initialGeneration: AudioGenerationRecord? = null,
    onPublish: (
        text: String,
        visibility: String,
        imageUri: Uri?,
        audioUri: Uri?,
        generation: AudioGenerationRecord?,
        sharedVoice: CustomVoiceRecord?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var postText by remember { mutableStateOf(initialGeneration?.title ?: "") }
    var visibility by remember { mutableStateOf("public") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAudioUri by remember { mutableStateOf<Uri?>(null) }
    var selectedGeneration by remember { mutableStateOf(initialGeneration) }
    var selectedVoice by remember { mutableStateOf<CustomVoiceRecord?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) selectedImageUri = uri }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) selectedAudioUri = uri }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        title = { Text("Create Voice Post") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassTextField(
                    value = postText,
                    onValueChange = { if (it.length <= 2000) postText = it },
                    label = "Share an update, script, or voice note...",
                    singleLine = false,
                    minLines = 3,
                    testTag = "create_post_text_input"
                )

                Text("Audience", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("public" to "Public", "followers" to "Followers", "friends" to "Friends").forEach { (key, label) ->
                        FilterChip(
                            selected = visibility == key,
                            onClick = { visibility = key },
                            label = { Text(label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("post_attach_image")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedImageUri != null) "Photo ✓" else "Image")
                    }
                    OutlinedButton(
                        onClick = { audioPicker.launch("audio/*") },
                        modifier = Modifier.testTag("post_attach_audio")
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedAudioUri != null) "Audio ✓" else "Audio")
                    }
                }

                if (generations.isNotEmpty()) {
                    Text("Attach Library Clip", style = MaterialTheme.typography.labelLarge)
                    generations.take(4).forEach { gen ->
                        val picked = selectedGeneration?.docId == gen.docId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (picked) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
                                )
                                .clickable { selectedGeneration = if (picked) null else gen }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${gen.title} (${gen.voiceName})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (picked) Text("Selected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (customVoices.isNotEmpty() && allowVoiceSharing) {
                    Text("Share Custom Voice", style = MaterialTheme.typography.labelLarge)
                    customVoices.take(3).forEach { voice ->
                        val picked = selectedVoice?.docId == voice.docId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (picked) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
                                )
                                .clickable { selectedVoice = if (picked) null else voice }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${voice.name} • ${voice.languageCode}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (picked) Text("Shared", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            GlassPrimaryButton(
                text = "Publish",
                onClick = {
                    onPublish(postText, visibility, selectedImageUri, selectedAudioUri, selectedGeneration, selectedVoice)
                },
                isLoading = isPublishing,
                testTag = "publish_post_submit"
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPublishing) { Text("Cancel") }
        }
    )
}

@Composable
fun PostCommentsDialog(
    post: SocialPost,
    comments: List<PostComment>,
    onSubmitComment: (text: String, replyTo: PostComment?) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<PostComment?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Comments (${post.commentsCount})") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (comments.isEmpty()) {
                    Text(
                        "No comments yet. Start the conversation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(comments, key = { it.docId }) { cmt ->
                            val isReply = cmt.parentCommentId.isNotBlank()
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (isReply) 18.dp else 0.dp),
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${cmt.authorName} @${cmt.authorUsername}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        TextButton(
                                            onClick = { replyTarget = cmt },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply", modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reply", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Text(cmt.text, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                replyTarget?.let { target ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Replying to @${target.authorUsername}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = { replyTarget = null }) { Text("Clear") }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 800) draft = it },
                        label = "Write a comment...",
                        modifier = Modifier.weight(1f),
                        testTag = "comment_input"
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSubmitComment(draft, replyTarget)
                                draft = ""
                                replyTarget = null
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("submit_comment_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send comment")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun CreatorProfileDialog(
    creator: CreatorDirectoryEntry,
    isFollowing: Boolean,
    isFriend: Boolean,
    hasPendingRequest: Boolean,
    onToggleFollow: () -> Unit,
    onSendFriendRequest: () -> Unit,
    onRemoveFriend: () -> Unit,
    onStartChat: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onBlockUser: () -> Unit,
    onReportUser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showReportBox by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarDisplay(avatarUrl = creator.avatarUrl, sizeDp = 44)
                Spacer(Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(creator.fullName, style = MaterialTheme.typography.titleMedium)
                        if (creator.verified) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.Verified, contentDescription = "Verified", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text("@${creator.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (creator.bio.isNotBlank()) {
                    Text(creator.bio, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = if (creator.privateAccount) "Private Account • Friend approval required for calls" else "Public Creator Account",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPrimaryButton(
                        text = if (isFollowing) "Following" else "Follow",
                        onClick = onToggleFollow,
                        modifier = Modifier.weight(1f),
                        testTag = "creator_follow_button"
                    )
                    GlassSecondaryButton(
                        text = when {
                            isFriend -> "Friends ✓"
                            hasPendingRequest -> "Requested"
                            else -> "Add Friend"
                        },
                        onClick = {
                            when {
                                isFriend -> onRemoveFriend()
                                !hasPendingRequest -> onSendFriendRequest()
                            }
                        },
                        leadingIcon = Icons.Rounded.PersonAdd,
                        modifier = Modifier.weight(1f),
                        testTag = "creator_friend_button"
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onStartChat,
                        modifier = Modifier.weight(1f).testTag("creator_chat_button")
                    ) {
                        Icon(Icons.Rounded.ChatBubble, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Message")
                    }
                    IconButton(
                        onClick = onStartAudioCall,
                        modifier = Modifier.size(48.dp).testTag("creator_audio_call_button")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Audio Call")
                    }
                    IconButton(
                        onClick = onStartVideoCall,
                        modifier = Modifier.size(48.dp).testTag("creator_video_call_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video Call")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onBlockUser,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("creator_block_button")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Block")
                    }
                    TextButton(
                        onClick = { showReportBox = !showReportBox },
                        modifier = Modifier.testTag("creator_report_toggle")
                    ) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Report")
                    }
                }

                if (showReportBox) {
                    GlassTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        label = "Reason for report",
                        testTag = "creator_report_input"
                    )
                    GlassSecondaryButton(
                        text = "Submit Report",
                        onClick = {
                            if (reportReason.trim().length >= 3) {
                                onReportUser(reportReason.trim())
                                showReportBox = false
                                reportReason = ""
                            }
                        }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

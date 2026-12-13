package com.example.ui.messaging

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.ChatThread
import com.example.domain.model.CreatorDirectoryEntry
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.profile.AvatarDisplay

@Composable
fun NewDirectChatDialog(
    creators: List<CreatorDirectoryEntry>,
    friendUids: Set<String>,
    onSelectCreator: (CreatorDirectoryEntry, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start Direct Message") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (creators.isEmpty()) {
                    Text("No creators discovered yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    creators.forEach { creator ->
                        val isFriend = creator.userId in friendUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCreator(creator, isFriend) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarDisplay(avatarUrl = creator.avatarUrl, sizeDp = 36)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(creator.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "@${creator.username} ${if (isFriend) "• Friend" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun CreateGroupDialog(
    creators: List<CreatorDirectoryEntry>,
    isCreating: Boolean,
    onCreateGroup: (
        name: String,
        description: String,
        memberUids: List<String>,
        avatarUri: Uri?,
        onlyAdminsCanMessage: Boolean,
        onlyAdminsCanAddMembers: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedMemberUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var onlyAdminsMessage by remember { mutableStateOf(false) }
    var onlyAdminsAdd by remember { mutableStateOf(true) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) avatarUri = uri
    }

    AlertDialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        title = { Text("Create Voice Group") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = "Group Name",
                    testTag = "group_name_input"
                )
                GlassTextField(
                    value = description,
                    onValueChange = { if (it.length <= 240) description = it },
                    label = "Group Description",
                    singleLine = false,
                    minLines = 2
                )
                OutlinedButton(
                    onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                ) {
                    Text(if (avatarUri != null) "Group Picture Selected ✓" else "Choose Group Picture")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Only admins can message", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = onlyAdminsMessage, onCheckedChange = { onlyAdminsMessage = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Only admins can add members", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = onlyAdminsAdd, onCheckedChange = { onlyAdminsAdd = it })
                }

                if (creators.isNotEmpty()) {
                    Text("Add Members", style = MaterialTheme.typography.labelLarge)
                    creators.take(15).forEach { creator ->
                        val checked = creator.userId in selectedMemberUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedMemberUids = if (checked) {
                                        selectedMemberUids - creator.userId
                                    } else {
                                        selectedMemberUids + creator.userId
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedMemberUids = if (it) selectedMemberUids + creator.userId else selectedMemberUids - creator.userId
                                }
                            )
                            Text("${creator.fullName} (@${creator.username})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            GlassPrimaryButton(
                text = "Create Group",
                onClick = {
                    onCreateGroup(
                        name,
                        description,
                        selectedMemberUids.toList(),
                        avatarUri,
                        onlyAdminsMessage,
                        onlyAdminsAdd
                    )
                },
                isLoading = isCreating,
                testTag = "submit_create_group"
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun GroupManagementDialog(
    chat: ChatThread,
    currentUserId: String,
    creators: List<CreatorDirectoryEntry>,
    onUpdateSettings: (name: String, desc: String, onlyAdminsMsg: Boolean, onlyAdminsAdd: Boolean) -> Unit,
    onUpdateMembersAdmins: (memberUids: List<String>, adminUids: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val isAdmin = currentUserId in chat.adminUids
    val canAddMembers = isAdmin || !chat.onlyAdminsCanAddMembers
    var name by remember { mutableStateOf(chat.name) }
    var description by remember { mutableStateOf(chat.description) }
    var onlyAdminsMsg by remember { mutableStateOf(chat.onlyAdminsCanMessage) }
    var onlyAdminsAdd by remember { mutableStateOf(chat.onlyAdminsCanAddMembers) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group Info & Permissions") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isAdmin) {
                    GlassTextField(value = name, onValueChange = { name = it }, label = "Group Name")
                    GlassTextField(value = description, onValueChange = { description = it }, label = "Description")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Only admins can message", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = onlyAdminsMsg, onCheckedChange = { onlyAdminsMsg = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Only admins can add members", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = onlyAdminsAdd, onCheckedChange = { onlyAdminsAdd = it })
                    }
                    GlassPrimaryButton(
                        text = "Save Group Settings",
                        onClick = { onUpdateSettings(name, description, onlyAdminsMsg, onlyAdminsAdd) }
                    )
                } else {
                    Text(chat.name, style = MaterialTheme.typography.titleMedium)
                    if (chat.description.isNotBlank()) Text(chat.description, style = MaterialTheme.typography.bodySmall)
                }

                Text("Members (${chat.memberUids.size})", style = MaterialTheme.typography.labelLarge)
                chat.memberUids.forEach { uid ->
                    val creator = creators.firstOrNull { it.userId == uid }
                    val label = when {
                        uid == currentUserId -> "You"
                        creator != null -> "${creator.fullName} (@${creator.username})"
                        else -> uid.take(12)
                    }
                    val memberIsAdmin = uid in chat.adminUids
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$label ${if (memberIsAdmin) "• Admin" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAdmin && uid != currentUserId) {
                            Row {
                                TextButton(onClick = {
                                    val nextAdmins = if (memberIsAdmin) chat.adminUids - uid else chat.adminUids + uid
                                    onUpdateMembersAdmins(chat.memberUids, nextAdmins)
                                }) {
                                    Text(if (memberIsAdmin) "Demote" else "Make Admin")
                                }
                                TextButton(onClick = {
                                    onUpdateMembersAdmins(chat.memberUids - uid, chat.adminUids - uid)
                                }) {
                                    Text("Remove")
                                }
                            }
                        }
                    }
                }

                if (canAddMembers) {
                    val candidates = creators.filter { it.userId !in chat.memberUids }
                    if (candidates.isNotEmpty()) {
                        Text("Add Member", style = MaterialTheme.typography.labelLarge)
                        candidates.take(8).forEach { cand ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("@${cand.username}", style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = {
                                    onUpdateMembersAdmins(chat.memberUids + cand.userId, chat.adminUids)
                                }) {
                                    Text("+ Add")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

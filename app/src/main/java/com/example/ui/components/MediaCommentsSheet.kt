package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SpeakerNotesOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaComment
import com.example.data.MediaGalleryPost
import com.example.data.Member
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator

@Composable
fun MediaCommentsSheetDialog(
    post: MediaGalleryPost,
    comments: List<MediaComment>,
    currentUserId: String,
    isAdmin: Boolean,
    globalCommentsEnabled: Boolean,
    isCurrentMemberMuted: Boolean,
    allMembers: List<Member> = emptyList(),
    onAddComment: (text: String, parentCommentId: String, replyToAuthorName: String) -> Unit,
    onEditComment: (MediaComment, String) -> Unit,
    onDeleteComment: (MediaComment) -> Unit,
    onToggleMemberMute: ((Member, Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val postKey = post.id.ifBlank { post.mediaCode }
    val postComments = remember(comments, postKey) {
        comments.filter { it.mediaId == postKey }
    }

    var newCommentText by remember { mutableStateOf("") }
    var replyingToComment by remember { mutableStateOf<MediaComment?>(null) }
    var inputError by remember { mutableStateOf<String?>(null) }
    var editingComment by remember { mutableStateOf<MediaComment?>(null) }
    var editBuffer by remember { mutableStateOf("") }
    var editError by remember { mutableStateOf<String?>(null) }
    var deletingComment by remember { mutableStateOf<MediaComment?>(null) }

    val canPostComment = isAdmin || (globalCommentsEnabled && !isCurrentMemberMuted)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Comment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "মন্তব্যসমূহ (${BengaliFormatters.formatCount(postComments.size)})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = post.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = true
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("media_comments_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করুন")
                    }
                }

                HorizontalDivider()

                // Comment List
                if (postComments.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Comment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "এখনো কোনো মন্তব্য নেই। প্রথম মন্তব্যটি লিখুন!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(postComments, key = { it.id.ifBlank { it.commentCode } }) { comment ->
                            val isOwn = comment.authorId == currentUserId
                            val isAuthorAdmin = comment.authorRole == "SUPER_ADMIN"
                            val matchedMember = remember(allMembers, comment.authorId) {
                                allMembers.firstOrNull { it.userId == comment.authorId }
                            }

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isAuthorAdmin) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("comment_item_${comment.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isAuthorAdmin) SomitiBluePrimary
                                                        else MaterialTheme.colorScheme.primaryContainer
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isAuthorAdmin) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = comment.authorName.take(1).uppercase(),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            }
                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = comment.authorName,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (comment.authorMemberCode.isNotBlank()) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = if (isAuthorAdmin) {
                                                                SomitiBluePrimary.copy(alpha = 0.14f)
                                                            } else {
                                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                                            }
                                                        ) {
                                                            Text(
                                                                text = if (isAuthorAdmin) "সুপার এডমিন" else comment.authorMemberCode,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (isAuthorAdmin) SomitiBluePrimary else MaterialTheme.colorScheme.primary,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                val timeLabel = buildString {
                                                    append(BengaliFormatters.formatTimestampBn(comment.createdAt).ifBlank { "এইমাত্র" })
                                                    if (comment.edited) append(" • (সম্পাদিত)")
                                                }
                                                Text(
                                                    text = timeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        Row {
                                            if (canPostComment) {
                                                IconButton(
                                                    onClick = { replyingToComment = comment },
                                                    modifier = Modifier.size(34.dp).testTag("reply_comment_${comment.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                                                        contentDescription = "উত্তর দিন",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            if (isOwn) {
                                                IconButton(
                                                    onClick = {
                                                        editingComment = comment
                                                        editBuffer = comment.text
                                                        editError = null
                                                    },
                                                    modifier = Modifier.size(34.dp).testTag("edit_comment_${comment.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Edit,
                                                        contentDescription = "সম্পাদনা",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            if (isOwn || isAdmin) {
                                                IconButton(
                                                    onClick = { deletingComment = comment },
                                                    modifier = Modifier.size(34.dp).testTag("delete_comment_${comment.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Delete,
                                                        contentDescription = "মুছুন",
                                                        tint = SomitiRedError,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            if (isAdmin && !isOwn && matchedMember != null && onToggleMemberMute != null) {
                                                IconButton(
                                                    onClick = {
                                                        onToggleMemberMute(matchedMember, !matchedMember.commentsDisabled)
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Block,
                                                        contentDescription = if (matchedMember.commentsDisabled) "মন্তব্য অনুমতি চালু" else "সদস্যকে মিউট করুন",
                                                        tint = if (matchedMember.commentsDisabled) SomitiRedError else SomitiAmberPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (comment.replyToAuthorName.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                        ) {
                                            Text(
                                                text = "↩ ${comment.replyToAuthorName}-এর উত্তরে",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Composer or Disabled Notice
                if (!canPostComment) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SomitiAmberPrimary.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SpeakerNotesOff,
                                contentDescription = null,
                                tint = SomitiAmberPrimary
                            )
                            Text(
                                text = if (!globalCommentsEnabled) {
                                    "সমিতির সুপার এডমিন বর্তমানে মিডিয়া গ্যালারিতে মন্তব্য বন্ধ রেখেছেন।"
                                } else {
                                    "সুপার এডমিন আপনার মন্তব্য করার অনুমতি সাময়িকভাবে বন্ধ করেছেন।"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        replyingToComment?.let { target ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${target.authorName}-কে উত্তর দিচ্ছেন",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    IconButton(
                                        onClick = { replyingToComment = null },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "উত্তর বাতিল", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newCommentText,
                                onValueChange = {
                                    if (it.length <= 500) {
                                        newCommentText = it
                                        inputError = null
                                    }
                                },
                                placeholder = {
                                    Text(
                                        if (replyingToComment != null) "${replyingToComment?.authorName}-কে উত্তর লিখুন..."
                                        else "আপনার মন্তব্য লিখুন..."
                                    )
                                },
                                maxLines = 3,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("media_comment_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                            Button(
                                onClick = {
                                    PhoneAndInputValidator.validateAndCleanComment(newCommentText).fold(
                                        onSuccess = { cleaned ->
                                            val target = replyingToComment
                                            onAddComment(
                                                cleaned,
                                                target?.id.orEmpty(),
                                                target?.authorName.orEmpty()
                                            )
                                            newCommentText = ""
                                            replyingToComment = null
                                            inputError = null
                                        },
                                        onFailure = { err ->
                                            inputError = err.localizedMessage ?: "অবৈধ মন্তব্য।"
                                        }
                                    )
                                },
                                enabled = newCommentText.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("media_comment_send_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "মন্তব্য পাঠান",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (inputError != null) {
                            Text(
                                text = inputError!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    editingComment?.let { target ->
        AlertDialog(
            onDismissRequest = { editingComment = null },
            title = { Text("মন্তব্য সম্পাদনা করুন", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editBuffer,
                        onValueChange = {
                            if (it.length <= 500) {
                                editBuffer = it
                                editError = null
                            }
                        },
                        label = { Text("মন্তব্য") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("edit_comment_input")
                    )
                    if (editError != null) {
                        Text(editError!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        PhoneAndInputValidator.validateAndCleanComment(editBuffer).fold(
                            onSuccess = { cleaned ->
                                onEditComment(target, cleaned)
                                editingComment = null
                            },
                            onFailure = { err ->
                                editError = err.localizedMessage ?: "অবৈধ মন্তব্য।"
                            }
                        )
                    },
                    modifier = Modifier.testTag("edit_comment_save_btn")
                ) {
                    Text("সংরক্ষণ")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingComment = null }) { Text("বাতিল") }
            }
        )
    }

    deletingComment?.let { target ->
        ConfirmationDialog(
            title = "মন্তব্য মুছে ফেলবেন?",
            message = "আপনি কি নিশ্চিত যে এই মন্তব্যটি স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                onDeleteComment(target)
                deletingComment = null
            },
            onDismiss = { deletingComment = null }
        )
    }
}

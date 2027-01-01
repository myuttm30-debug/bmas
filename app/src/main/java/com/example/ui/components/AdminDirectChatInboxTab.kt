package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DirectChatMessage
import com.example.data.DirectMessageThread
import com.example.data.Member
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator

@Composable
fun AdminDirectChatInboxTab(
    members: List<Member>,
    threads: List<DirectMessageThread>,
    activeChatMemberId: String,
    activeChatMessages: List<DirectChatMessage>,
    isSending: Boolean,
    onOpenThread: (String) -> Unit,
    onCloseThread: () -> Unit,
    onSendMessage: (Member, String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    onStartOnlineCall: (Member, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var callConfirmMember by remember { mutableStateOf<Member?>(null) }

    val activeThread = remember(threads, activeChatMemberId) {
        threads.firstOrNull { it.memberId == activeChatMemberId }
    }
    val activeMember = remember(members, activeChatMemberId, activeThread) {
        members.firstOrNull { it.id == activeChatMemberId } ?: activeThread?.let { t ->
            Member(
                id = t.memberId,
                userId = t.memberUserId,
                memberCode = t.memberCode,
                name = t.memberName,
                phone = t.memberPhone,
                photoUrl = t.memberPhotoUrl.takeIf { it.isNotBlank() }
            )
        }
    }

    if (activeChatMemberId.isNotBlank() && activeMember != null) {
        BackHandler { onCloseThread() }
        val requestOnlineCallPerms = rememberCallPermissionRequester { callType ->
            onStartOnlineCall(activeMember, callType)
        }
        val subtitle = buildString {
            if (activeMember.memberCode.isNotBlank()) append("আইডি: ${activeMember.memberCode}")
            val dialable = PhoneAndInputValidator.sanitizeDialablePhone(activeMember.phone)
            if (dialable.isNotBlank()) {
                if (isNotEmpty()) append(" • ")
                append(PhoneAndInputValidator.formatBangladeshPhoneDisplay(dialable))
            }
        }
        DirectChatConversationView(
            viewerRole = "ADMIN",
            partnerTitle = activeMember.name.ifBlank { "সদস্য" },
            partnerSubtitle = subtitle,
            partnerPhone = activeMember.phone,
            canCallPartner = true,
            canSendMessage = true,
            messages = activeChatMessages,
            isSending = isSending,
            onBack = onCloseThread,
            onRequestCall = { callConfirmMember = activeMember },
            onSendMessage = { txt, onDone ->
                onSendMessage(activeMember, txt, onDone)
            },
            modifier = modifier.fillMaxSize(),
            onRequestOnlineAudioCall = if (activeMember.userId.isNotBlank()) {
                { requestOnlineCallPerms("AUDIO") }
            } else null,
            onRequestOnlineVideoCall = if (activeMember.userId.isNotBlank()) {
                { requestOnlineCallPerms("VIDEO") }
            } else null
        )
    } else {
        val cleanQuery = searchQuery.trim().lowercase()
        val regularMembers = remember(members) {
            members.filter { !it.role.equals("SUPER_ADMIN", ignoreCase = true) }
        }
        val memberById = remember(regularMembers) { regularMembers.associateBy { it.id } }
        val filteredThreads = remember(threads, cleanQuery) {
            threads.filter { t ->
                cleanQuery.isBlank() ||
                    t.memberName.lowercase().contains(cleanQuery) ||
                    t.memberCode.lowercase().contains(cleanQuery) ||
                    t.memberPhone.lowercase().contains(cleanQuery) ||
                    t.lastMessageText.lowercase().contains(cleanQuery)
            }.sortedWith(
                compareByDescending<DirectMessageThread> { it.unreadForAdmin > 0 }
                    .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    .thenByDescending { it.lastMessageAtIso }
            )
        }
        val threadedMemberIds = remember(threads) { threads.map { it.memberId }.toSet() }
        val membersWithoutThread = remember(regularMembers, threadedMemberIds, cleanQuery) {
            regularMembers.filter { m ->
                m.id !in threadedMemberIds && (
                    cleanQuery.isBlank() ||
                        m.name.lowercase().contains(cleanQuery) ||
                        m.memberCode.lowercase().contains(cleanQuery) ||
                        m.phone.lowercase().contains(cleanQuery)
                )
            }.sortedBy { it.name }
        }

        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .testTag("admin_direct_chat_inbox_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SomitiSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "সদস্যের নাম বা আইডি দিয়ে চ্যাট খুঁজুন...",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_direct_chat_search")
                )
            }

            item {
                val totalUnread = threads.sumOf { it.unreadForAdmin.coerceAtLeast(0) }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(
                        title = "চলমান কথোপকথন (${BengaliFormatters.formatCount(filteredThreads.size)})"
                    )
                    Text(
                        text = if (totalUnread > 0) {
                            "অপঠিত বার্তা: ${BengaliFormatters.formatCount(totalUnread)}টি"
                        } else {
                            "সদস্যদের সাথে সরাসরি বার্তা বিনিময়"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (filteredThreads.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Forum,
                        title = "কোনো চলমান চ্যাট পাওয়া যায়নি",
                        subtitle = "নিচের সদস্য তালিকা থেকে যেকোনো সদস্য নির্বাচন করে মেসেজ বা কল করতে পারবেন।"
                    )
                }
            } else {
                items(filteredThreads, key = { it.id.ifBlank { it.memberId } }) { thread ->
                    val linkedMember = memberById[thread.memberId]
                    val phone = linkedMember?.phone?.takeIf { it.isNotBlank() } ?: thread.memberPhone
                    val dialable = PhoneAndInputValidator.sanitizeDialablePhone(phone)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(thread.memberId) }
                            .testTag("admin_chat_thread_${thread.memberCode.ifBlank { thread.memberId }}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (thread.unreadForAdmin > 0) {
                                SomitiBlueContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (thread.unreadForAdmin > 0) {
                                SomitiBluePrimary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MemberAvatarImage(
                                name = thread.memberName,
                                photoUrl = linkedMember?.photoUrl ?: thread.memberPhotoUrl.takeIf { it.isNotBlank() },
                                size = 46.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${thread.memberName} (${thread.memberCode})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (thread.unreadForAdmin > 0) {
                                        Badge(
                                            containerColor = SomitiBluePrimary,
                                            contentColor = Color.White
                                        ) {
                                            Text(BengaliFormatters.formatCount(thread.unreadForAdmin))
                                        }
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (thread.lastSenderRole == "ADMIN") append("আপনি: ")
                                        append(thread.lastMessageText)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (thread.unreadForAdmin > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = BengaliFormatters.formatIsoDateTimeBn(thread.lastMessageAtIso),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SomitiBlueDeep
                                )
                            }
                            if (dialable.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        callConfirmMember = linkedMember ?: Member(
                                            id = thread.memberId,
                                            memberCode = thread.memberCode,
                                            name = thread.memberName,
                                            phone = phone
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = "সদস্যকে কল করুন",
                                        tint = SomitiBluePrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (membersWithoutThread.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SectionHeader(
                            title = "নতুন কথোপকথন শুরু করুন (${BengaliFormatters.formatCount(membersWithoutThread.size)})"
                        )
                        Text(
                            text = "যেকোনো সদস্যকে সরাসরি মেসেজ বা কল করুন",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(membersWithoutThread, key = { "new_${it.id}" }) { member ->
                    val dialable = PhoneAndInputValidator.sanitizeDialablePhone(member.phone)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(member.id) }
                            .testTag("admin_start_chat_${member.memberCode}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MemberAvatarImage(name = member.name, photoUrl = member.photoUrl, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "আইডি: ${member.memberCode}${if (member.phone.isNotBlank()) " • ${member.phone}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (dialable.isNotBlank()) {
                                IconButton(
                                    onClick = { callConfirmMember = member },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = "সদস্যকে কল করুন",
                                        tint = SomitiBluePrimary
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = SomitiBlueContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "মেসেজ শুরু করুন",
                                        tint = SomitiBluePrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    callConfirmMember?.let { target ->
        DialConfirmationDialog(
            recipientName = target.name.ifBlank { "সদস্য" },
            recipientRoleLabel = "সদস্য (${target.memberCode})",
            phoneNumber = target.phone,
            onDismiss = { callConfirmMember = null },
            onConfirmCall = { sanitized ->
                callConfirmMember = null
                launchPhoneDialer(context, sanitized) { err ->
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

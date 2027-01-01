package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DirectChatMessage
import com.example.data.SocietySettings
import com.example.ui.theme.SomitiAmberContainer
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenLight
import com.example.ui.theme.SomitiOnAmberContainer
import com.example.ui.theme.SomitiOnBlueContainer
import com.example.ui.theme.SomitiSkyBlue
import com.example.ui.theme.SomitiSkyContainer
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator

fun launchPhoneDialer(
    context: Context,
    rawPhone: String,
    onError: (String) -> Unit
) {
    val dialable = PhoneAndInputValidator.sanitizeDialablePhone(rawPhone)
    if (dialable.isBlank()) {
        onError("সঠিক মোবাইল নম্বর পাওয়া যায়নি।")
        return
    }
    runCatching {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialable")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onError("এই ডিভাইসে ফোন ডায়ালার খোলা যায়নি।")
    }
}

@Composable
fun DialConfirmationDialog(
    recipientName: String,
    recipientRoleLabel: String,
    phoneNumber: String,
    extraNote: String = "",
    onDismiss: () -> Unit,
    onConfirmCall: (String) -> Unit
) {
    val cleanDialable = remember(phoneNumber) {
        PhoneAndInputValidator.sanitizeDialablePhone(phoneNumber)
    }
    val displayPhone = remember(phoneNumber, cleanDialable) {
        if (cleanDialable.isBlank()) "ফোন নম্বর সংরক্ষিত নেই"
        else PhoneAndInputValidator.formatBangladeshPhoneDisplay(cleanDialable)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = SomitiBlueContainer,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "ফোন কল",
                        tint = SomitiBluePrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = "অফলাইন সিম কল নিশ্চিত করুন",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$recipientRoleLabel: $recipientName",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (cleanDialable.isNotBlank()) SomitiSkyContainer else SomitiAmberContainer,
                    border = BorderStroke(
                        1.dp,
                        if (cleanDialable.isNotBlank()) SomitiBluePrimary.copy(alpha = 0.25f) else Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = if (cleanDialable.isNotBlank()) SomitiBlueDeep else SomitiOnAmberContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = displayPhone,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (cleanDialable.isNotBlank()) SomitiBlueDeep else SomitiOnAmberContainer
                        )
                    }
                }
                if (extraNote.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = extraNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (cleanDialable.isNotBlank()) {
                    Text(
                        text = "নিশ্চিত করলে ফোনের ডায়ালার অ্যাপ খুলবে, সেখান থেকে আপনি কল করতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCall(cleanDialable) },
                enabled = cleanDialable.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SomitiBluePrimary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_dial_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("ডায়ালার খুলুন")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_dial_button")
            ) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun ContactAdminQuickCard(
    settings: SocietySettings,
    unreadChatCount: Int,
    onRequestCallAdmin: () -> Unit,
    onOpenDirectChat: () -> Unit,
    modifier: Modifier = Modifier,
    onStartOnlineAudioCall: (() -> Unit)? = null,
    onStartOnlineVideoCall: (() -> Unit)? = null,
    onOpenCallHistory: (() -> Unit)? = null
) {
    val dialableAdminPhone = remember(settings.contactPhone) {
        PhoneAndInputValidator.sanitizeDialablePhone(settings.contactPhone)
    }
    val callAvailable = settings.memberCallEnabled && dialableAdminPhone.isNotBlank()
    val onlineCallAvailable = settings.onlineCallEnabled
    val chatAvailable = settings.memberDirectChatEnabled

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.22f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SupportAgent,
                                contentDescription = "এডমিনের সাথে যোগাযোগ",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "যোগাযোগ করুন (Contact Admin)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (settings.adminContactHoursNote.isNotBlank()) {
                                settings.adminContactHoursNote
                            } else {
                                "জরুরি প্রয়োজনে এডমিনকে কল বা সরাসরি মেসেজ করুন"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (unreadChatCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFFFF1F2)
                        ) {
                            Text(
                                text = "${BengaliFormatters.formatCount(unreadChatCount)} নতুন",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFBE123C),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (settings.memberCallEnabled && dialableAdminPhone.isNotBlank()) {
                    Text(
                        text = "হেল্পলাইন: ${PhoneAndInputValidator.formatBangladeshPhoneDisplay(dialableAdminPhone)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SomitiBlueDeep
                    )
                }

                if (onStartOnlineAudioCall != null || onStartOnlineVideoCall != null) {
                    Text(
                        text = "অনলাইন ইন্টারনেট কল (অ্যাপ-টু-অ্যাপ)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SomitiBluePrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onStartOnlineAudioCall != null) {
                            FilledTonalButton(
                                onClick = onStartOnlineAudioCall,
                                enabled = onlineCallAvailable,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("contact_admin_online_audio_btn")
                            ) {
                                Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("অনলাইন অডিও", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (onStartOnlineVideoCall != null) {
                            FilledTonalButton(
                                onClick = onStartOnlineVideoCall,
                                enabled = onlineCallAvailable,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("contact_admin_online_video_btn")
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("অনলাইন ভিডিও", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRequestCallAdmin,
                        enabled = callAvailable,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (callAvailable) SomitiBluePrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("contact_admin_call_button")
                    ) {
                        Icon(
                            imageVector = if (callAvailable) Icons.Rounded.Call else Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "অফলাইন সিম কল",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onOpenDirectChat,
                        enabled = chatAvailable,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SomitiBluePrimary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("contact_admin_message_button")
                    ) {
                        Icon(
                            imageVector = if (chatAvailable) Icons.Rounded.ChatBubbleOutline else Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Admin-কে মেসেজ করুন",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (unreadChatCount > 0) {
                            Spacer(Modifier.width(4.dp))
                            Badge(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White
                            ) {
                                Text(BengaliFormatters.formatCount(unreadChatCount))
                            }
                        }
                    }
                }

                if (!settings.memberCallEnabled || !settings.memberDirectChatEnabled || !settings.onlineCallEnabled) {
                    val disabledParts = buildList {
                        if (!settings.onlineCallEnabled) add("অনলাইন কল")
                        if (!settings.memberCallEnabled) add("অফলাইন সিম কল")
                        if (!settings.memberDirectChatEnabled) add("সরাসরি চ্যাট")
                    }
                    Text(
                        text = "নোট: এডমিন বর্তমানে ${disabledParts.joinToString(" ও ")} সুবিধা বন্ধ রেখেছেন।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onOpenCallHistory != null) {
                    TextButton(
                        onClick = onOpenCallHistory,
                        modifier = Modifier
                            .align(Alignment.End)
                            .minimumInteractiveComponentSize()
                            .testTag("contact_admin_call_history_btn")
                    ) {
                        Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("অনলাইন কল ইতিহাস দেখুন →")
                    }
                }
            }
        }
    }
}

@Composable
fun DirectChatConversationView(
    viewerRole: String, // "ADMIN" or "MEMBER"
    partnerTitle: String,
    partnerSubtitle: String,
    partnerPhone: String,
    canCallPartner: Boolean,
    canSendMessage: Boolean,
    disabledNotice: String = "",
    messages: List<DirectChatMessage>,
    isSending: Boolean,
    onBack: (() -> Unit)? = null,
    onRequestCall: (() -> Unit)? = null,
    onSendMessage: (String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    onRequestOnlineAudioCall: (() -> Unit)? = null,
    onRequestOnlineVideoCall: (() -> Unit)? = null
) {
    val cleanViewer = viewerRole.uppercase()
    val dialablePhone = remember(partnerPhone) {
        PhoneAndInputValidator.sanitizeDialablePhone(partnerPhone)
    }
    var draft by rememberSaveable(partnerTitle) { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Conversation Header
        Surface(
            color = SomitiBlueDeep,
            contentColor = Color.White,
            shadowElevation = 3.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("direct_chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "ফিরে যান",
                            tint = Color.White
                        )
                    }
                } else {
                    Spacer(Modifier.width(6.dp))
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = partnerTitle.trim().firstOrNull()?.uppercase() ?: "স",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partnerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (partnerSubtitle.isNotBlank()) {
                        Text(
                            text = partnerSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onRequestOnlineAudioCall != null) {
                    IconButton(
                        onClick = onRequestOnlineAudioCall,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("direct_chat_online_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneInTalk,
                            contentDescription = "অনলাইন অডিও কল",
                            tint = Color.White
                        )
                    }
                }
                if (onRequestOnlineVideoCall != null) {
                    IconButton(
                        onClick = onRequestOnlineVideoCall,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("direct_chat_online_video_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "অনলাইন ভিডিও কল",
                            tint = Color.White
                        )
                    }
                }
                if (canCallPartner && dialablePhone.isNotBlank() && onRequestCall != null) {
                    FilledTonalButton(
                        onClick = onRequestCall,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("direct_chat_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "অফলাইন সিম কল",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("সিম", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Message List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SomitiBlueContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = SomitiBluePrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Text(
                        text = "কথোপকথন এখনো শুরু হয়নি",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (cleanViewer == "ADMIN") {
                            "এই সদস্যকে সরাসরি বার্তা পাঠাতে নিচের বক্সে লিখে পাঠান বাটনে ট্যাপ করুন।"
                        } else {
                            "সঞ্চয়, কিস্তি, ঋণ বা যেকোনো প্রশ্নে সরাসরি এডমিনকে মেসেজ পাঠান।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("direct_chat_message_list"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(messages, key = { _, item -> item.id.ifBlank { item.messageCode } }) { idx, msg ->
                        val datePrefix = msg.sentDateTimeIso.take(10)
                        val prevDatePrefix = messages.getOrNull(idx - 1)?.sentDateTimeIso?.take(10)
                        if (datePrefix.isNotBlank() && datePrefix != prevDatePrefix) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = SomitiBlueContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = BengaliFormatters.formatIsoDateBn(datePrefix),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SomitiOnBlueContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        val isMine = msg.senderRole.equals(cleanViewer, ignoreCase = true)
                        val isReadByOther = if (cleanViewer == "ADMIN") msg.readByMember else msg.readByAdmin
                        val timeOnly = msg.sentDateTimeIso.split(" ").getOrNull(1)?.take(5).orEmpty()
                        val timeBn = if (timeOnly.isNotBlank()) BengaliFormatters.toBengaliDigits(timeOnly) else ""

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (isMine) 16.dp else 4.dp,
                                    bottomEnd = if (isMine) 4.dp else 16.dp
                                ),
                                color = if (isMine) SomitiBluePrimary else MaterialTheme.colorScheme.surface,
                                border = if (isMine) null else BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                                ),
                                shadowElevation = 1.dp,
                                modifier = Modifier.widthIn(min = 90.dp, max = 300.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (!isMine) {
                                        Text(
                                            text = if (msg.senderRole == "ADMIN") {
                                                msg.senderName.ifBlank { "সুপার এডমিন" }
                                            } else {
                                                msg.senderName.ifBlank { msg.memberName }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SomitiBluePrimary
                                        )
                                    }
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.align(Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (timeBn.isNotBlank()) {
                                            Text(
                                                text = timeBn,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isMine) {
                                                    Color.White.copy(alpha = 0.80f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                        if (isMine) {
                                            Icon(
                                                imageVector = if (isReadByOther) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                contentDescription = if (isReadByOther) "পঠিত" else "প্রেরিত",
                                                tint = if (isReadByOther) SomitiGreenLight else Color.White.copy(alpha = 0.78f),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isReadByOther) "পঠিত" else "প্রেরিত",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isReadByOther) SomitiGreenLight else Color.White.copy(alpha = 0.78f)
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

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

        // Composer / Disabled Notice
        if (!canSendMessage) {
            Surface(
                color = SomitiAmberContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = SomitiOnAmberContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = disabledNotice.ifBlank { "এডমিন কর্তৃক সরাসরি মেসেজ পাঠানো সাময়িকভাবে বন্ধ আছে।" },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = SomitiOnAmberContainer
                    )
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 1500) draft = it },
                        placeholder = { Text("আপনার মেসেজ লিখুন...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SomitiBluePrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("direct_chat_input")
                    )
                    FilledIconButton(
                        onClick = {
                            val textToSend = draft.trim()
                            if (textToSend.isNotEmpty() && !isSending) {
                                onSendMessage(textToSend) { draft = "" }
                            }
                        },
                        enabled = draft.trim().isNotEmpty() && !isSending,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = SomitiBluePrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("direct_chat_send_button")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "মেসেজ পাঠান"
                            )
                        }
                    }
                }
            }
        }
    }
}

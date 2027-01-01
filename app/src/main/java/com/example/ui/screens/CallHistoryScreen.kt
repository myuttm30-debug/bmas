package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CallSessionRecord
import com.example.data.Member
import com.example.data.SocietySettings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.components.rememberCallPermissionRequester
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueContainer
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator

@Composable
fun CallHistoryScreen(
    callSessions: List<CallSessionRecord>,
    members: List<Member>,
    settings: SocietySettings,
    isAdmin: Boolean,
    currentMember: Member? = null,
    onStartOnlineCall: (targetMember: Member?, callType: String) -> Unit,
    onDialOfflinePhone: (name: String, roleLabel: String, phone: String) -> Unit,
    onOpenDirectChat: (Member) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") } // ALL | AUDIO | VIDEO | MISSED
    var pendingCallTarget by remember { mutableStateOf<Member?>(null) }

    val requestCallPerms = rememberCallPermissionRequester { callType ->
        onStartOnlineCall(pendingCallTarget, callType)
    }

    val memberById = remember(members) { members.associateBy { it.id } }

    val totalCount = callSessions.size
    val missedCount = remember(callSessions) { callSessions.count { it.status == "MISSED" } }
    val connectedCount = remember(callSessions) { callSessions.count { it.status == "ENDED" || it.status == "ACTIVE" } }

    val filteredCalls = remember(callSessions, searchQuery, filterMode) {
        val q = searchQuery.trim().lowercase()
        callSessions.filter { rec ->
            val modeOk = when (filterMode) {
                "AUDIO" -> rec.callType.equals("AUDIO", ignoreCase = true)
                "VIDEO" -> rec.callType.equals("VIDEO", ignoreCase = true)
                "MISSED" -> rec.status == "MISSED"
                else -> true
            }
            val queryOk = q.isBlank() ||
                rec.memberName.lowercase().contains(q) ||
                rec.memberCode.lowercase().contains(q) ||
                rec.callerName.lowercase().contains(q) ||
                rec.callCode.lowercase().contains(q)
            modeOk && queryOk
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("call_history_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Hero Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isAdmin) "অনলাইন কল ইতিহাস ও যোগাযোগ" else "আমার কল ইতিহাস ও এডমিন কল",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CallStatPill("মোট কল", BengaliFormatters.formatCount(totalCount), Modifier.weight(1f))
                        CallStatPill("সংযুক্ত", BengaliFormatters.formatCount(connectedCount), Modifier.weight(1f))
                        CallStatPill("মিসড কল", BengaliFormatters.formatCount(missedCount), Modifier.weight(1f))
                    }
                }
            }
        }

        // Member Quick-Call Admin Bar (Online Audio, Online Video, Offline SIM clearly separated)
        if (!isAdmin && currentMember != null) {
            item {
                val adminDialable = PhoneAndInputValidator.sanitizeDialablePhone(settings.contactPhone)
                val offlineAllowed = settings.memberCallEnabled && adminDialable.isNotBlank()
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, SomitiBluePrimary.copy(alpha = 0.22f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "সুপার এডমিনের সাথে সরাসরি কল করুন",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    pendingCallTarget = currentMember
                                    requestCallPerms("AUDIO")
                                },
                                enabled = settings.onlineCallEnabled,
                                colors = ButtonDefaults.buttonColors(containerColor = SomitiBluePrimary, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("call_history_online_audio_admin_btn")
                            ) {
                                Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("অনলাইন অডিও", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    pendingCallTarget = currentMember
                                    requestCallPerms("VIDEO")
                                },
                                enabled = settings.onlineCallEnabled,
                                colors = ButtonDefaults.buttonColors(containerColor = SomitiBlueDeep, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("call_history_online_video_admin_btn")
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("অনলাইন ভিডিও", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onDialOfflinePhone(
                                    settings.societyNameBn.ifBlank { "সমিতি এডমিন" },
                                    "সমিতি হেল্পলাইন (অফলাইন সিম কল)",
                                    settings.contactPhone
                                )
                            },
                            enabled = offlineAllowed,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("call_history_offline_sim_admin_btn")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (offlineAllowed) {
                                    "অফলাইন সিম কল (${PhoneAndInputValidator.formatBangladeshPhoneDisplay(adminDialable)})"
                                } else {
                                    "অফলাইন সিম কল উপলব্ধ নয়"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        // Search & Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SomitiSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "নাম, সদস্য আইডি বা কল কোড খুঁজুন...",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_history_search")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val options = listOf(
                        "ALL" to "সকল ($totalCount)",
                        "AUDIO" to "অডিও কল",
                        "VIDEO" to "ভিডিও কল",
                        "MISSED" to "মিসড ($missedCount)"
                    )
                    items(options) { (key, label) ->
                        FilterChip(
                            selected = filterMode == key,
                            onClick = { filterMode = key },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        if (filteredCalls.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.PhoneInTalk,
                    title = "কোনো কল রেকর্ড পাওয়া যায়নি",
                    subtitle = if (isAdmin) {
                        "সদস্য প্রোফাইল বা চ্যাট থেকে অনলাইন অডিও/ভিডিও কল শুরু করলে এখানে তালিকা দেখাবে।"
                    } else {
                        "উপরের বাটন থেকে এডমিনকে অনলাইন অডিও বা ভিডিও কল করতে পারেন।"
                    }
                )
            }
        } else {
            items(filteredCalls, key = { it.callCode.ifBlank { it.id } }) { rec ->
                val isVideo = rec.callType.equals("VIDEO", ignoreCase = true)
                val isOutgoingForViewer = if (isAdmin) rec.callerRole == "ADMIN" else rec.callerRole == "MEMBER"
                val targetMember = memberById[rec.memberId] ?: currentMember ?: Member(
                    id = rec.memberId,
                    userId = rec.memberUserId,
                    memberCode = rec.memberCode,
                    name = rec.memberName
                )
                val statusColor = when (rec.status) {
                    "ENDED", "ACTIVE" -> SomitiGreenPrimary
                    "MISSED", "REJECTED" -> SomitiRedError
                    "RINGING" -> SomitiBluePrimary
                    else -> SomitiAmberPrimary
                }
                val directionIcon = when {
                    rec.status == "MISSED" -> Icons.Rounded.CallMissed
                    isOutgoingForViewer -> Icons.Rounded.CallMade
                    else -> Icons.Rounded.CallReceived
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_history_item_${rec.callCode}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (rec.status == "MISSED") SomitiRedError.copy(alpha = 0.3f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isVideo) SomitiBlueContainer else SomitiBluePrimary.copy(alpha = 0.12f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Rounded.Videocam else directionIcon,
                                        contentDescription = null,
                                        tint = if (rec.status == "MISSED") SomitiRedError else SomitiBluePrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAdmin) {
                                        "${rec.memberName.ifBlank { rec.callerName }} (${rec.memberCode})"
                                    } else {
                                        "সুপার এডমিন"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(if (isOutgoingForViewer) "আউটগোয়িং" else "ইনকামিং")
                                        append(" • ")
                                        append(BengaliFormatters.callTypeLabel(rec.callType))
                                        if (rec.durationSeconds > 0L) {
                                            append(" • ")
                                            append(BengaliFormatters.formatDurationSecondsBn(rec.durationSeconds))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = BengaliFormatters.callStatusLabel(rec.status),
                                color = statusColor
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = BengaliFormatters.formatIsoDateTimeBn(rec.startedAtIso),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        pendingCallTarget = targetMember
                                        requestCallPerms("AUDIO")
                                    },
                                    enabled = if (isAdmin) targetMember.userId.isNotBlank() else settings.onlineCallEnabled,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhoneInTalk,
                                        contentDescription = "অনলাইন অডিও কল ব্যাক",
                                        tint = SomitiBluePrimary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        pendingCallTarget = targetMember
                                        requestCallPerms("VIDEO")
                                    },
                                    enabled = if (isAdmin) targetMember.userId.isNotBlank() else settings.onlineCallEnabled,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = "অনলাইন ভিডিও কল ব্যাক",
                                        tint = SomitiBlueDeep
                                    )
                                }
                                if (isAdmin && targetMember.id.isNotBlank()) {
                                    IconButton(
                                        onClick = { onOpenDirectChat(targetMember) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChatBubbleOutline,
                                            contentDescription = "মেসেজ করুন",
                                            tint = SomitiGreenPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CallStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.16f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}

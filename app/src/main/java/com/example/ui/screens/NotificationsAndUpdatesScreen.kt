package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ActivityLog
import com.example.data.Member
import com.example.data.NotificationItem
import com.example.data.SocietyConstants
import com.example.data.SocietyUpdate
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullScreenSingleImageDialog
import com.example.ui.components.MediaThumbnailImage
import com.example.ui.components.StatusPill
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun NotificationsAndUpdatesScreen(
    currentUserId: String,
    isAdmin: Boolean,
    initialTab: Int = 0,
    members: List<Member>,
    notifications: List<NotificationItem>,
    updates: List<SocietyUpdate>,
    activityLogs: List<ActivityLog>,
    onSendNotification: (
        title: String,
        message: String,
        targetType: String,
        targetUserId: String,
        targetMemberName: String
    ) -> Unit,
    onMarkRead: (String) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onCreateUpdate: (title: String, content: String, category: String, published: Boolean, imageUri: Uri?) -> Unit,
    onEditUpdate: (id: String, title: String, content: String, category: String, published: Boolean, newImageUri: Uri?, removeExistingImage: Boolean) -> Unit,
    onDeleteUpdate: (id: String, title: String) -> Unit,
    onOpenNotificationTarget: ((NotificationItem) -> Unit)? = null
) {
    val tabs = if (isAdmin) {
        listOf("নোটিফিকেশন", "সাম্প্রতিক আপডেট", "কার্যক্রম লগ")
    } else {
        listOf("নোটিফিকেশন", "সাম্প্রতিক আপডেট")
    }

    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    LaunchedEffect(initialTab) {
        selectedTab = initialTab.coerceIn(0, tabs.lastIndex)
    }

    var showSendNotiDialog by remember { mutableStateOf(false) }
    var showCreateUpdateDialog by remember { mutableStateOf(false) }
    var editingUpdate by remember { mutableStateOf<SocietyUpdate?>(null) }
    var deletingUpdate by remember { mutableStateOf<SocietyUpdate?>(null) }
    var viewingUpdateImage by remember { mutableStateOf<SocietyUpdate?>(null) }

    Scaffold(
        floatingActionButton = {
            if (isAdmin && selectedTab in 0..1) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 0) showSendNotiDialog = true
                        else showCreateUpdateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag(if (selectedTab == 0) "fab_send_notification" else "fab_create_update")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "নতুন যোগ করুন")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, style = MaterialTheme.typography.labelLarge) }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Notifications & Announcements Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (notifications.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = "কোনো নোটিফিকেশন নেই",
                                    subtitle = if (isAdmin) "সদস্যদের জন্য ঘোষণা বা ব্যক্তিগত নোটিফিকেশন পাঠাতে '+' বাটনে ট্যাপ করুন।" else "সমিতির সকল ঘোষণা ও নোটিফিকেশন এখানে দেখা যাবে।"
                                )
                            }
                        } else {
                            items(notifications, key = { it.id }) { noti ->
                                val isUnread = currentUserId !in noti.readByUids
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isUnread) onMarkRead(noti.id)
                                            if (noti.deepLinkType.isNotBlank() || noti.category in listOf("SAVINGS_PLAN", "FDR_OFFER")) {
                                                onOpenNotificationTarget?.invoke(noti)
                                            }
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isUnread) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = noti.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            StatusPill(
                                                text = if (noti.targetType == "ALL") "সকল সদস্য" else noti.targetMemberName,
                                                statusKey = if (isUnread) "PENDING" else "ACTIVE"
                                            )
                                        }
                                        Text(
                                            text = noti.message,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        if (noti.deepLinkType == "SAVINGS_PLAN" || noti.category == "SAVINGS_PLAN") {
                                            Text(
                                                text = "সঞ্চয় ও মুনাফার পরিকল্পনা দেখুন →",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else if (noti.deepLinkType == "FDR_OFFER" || noti.category == "FDR_OFFER") {
                                            Text(
                                                text = "FDR অফার দেখুন →",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${BengaliFormatters.formatTimestampBn(noti.createdAt)} • ${noti.createdByName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (isUnread) {
                                                    TextButton(onClick = { onMarkRead(noti.id) }) {
                                                        Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Text("পঠিত", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                                if (isAdmin) {
                                                    IconButton(onClick = { onDeleteNotification(noti.id) }) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> {
                    // Recent Updates Chronological Feed (Newest first, older below)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (updates.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Campaign,
                                    title = "কোনো সাম্প্রতিক আপডেট নেই",
                                    subtitle = if (isAdmin) "সমিতির সর্বশেষ আপডেট প্রকাশ করতে '+' বাটনে ট্যাপ করুন।" else "প্রকাশিত আপডেটগুলো এখানে দেখা যাবে।"
                                )
                            }
                        } else {
                            items(updates, key = { it.id }) { upd ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(
                                                text = BengaliFormatters.updateCategoryLabel(upd.category),
                                                statusKey = if (upd.published) "PUBLISHED" else "DRAFT"
                                            )
                                            if (isAdmin) {
                                                Row {
                                                    IconButton(onClick = { editingUpdate = upd }) {
                                                        Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা", tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                    IconButton(onClick = { deletingUpdate = upd }) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                                                    }
                                                }
                                            }
                                        }
                                        if (!upd.imageUrl.isNullOrBlank()) {
                                            MediaThumbnailImage(
                                                url = upd.imageUrl,
                                                contentDescription = upd.title,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(180.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { viewingUpdateImage = upd }
                                            )
                                        }
                                        Text(
                                            text = upd.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = upd.content,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = "${BengaliFormatters.formatTimestampBn(upd.createdAt)} • ${upd.authorName}" +
                                                if (!upd.published) " • (খসড়া)" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                2 -> {
                    // Admin Immutable Activity Logs
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activityLogs.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.History,
                                    title = "কোনো কার্যক্রম লগ নেই",
                                    subtitle = "সকল আর্থিক ও প্রশাসনিক কাজের অডিট লগ এখানে স্বয়ংক্রিয়ভাবে সংরক্ষিত হবে।"
                                )
                            }
                        } else {
                            items(activityLogs, key = { it.id }) { log ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = log.action,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = SomitiGreenPrimary
                                            )
                                            Text(
                                                text = BengaliFormatters.roleLabel(log.actorRole),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(text = log.details, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "${log.actorName} • ${BengaliFormatters.formatTimestampBn(log.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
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

    if (showSendNotiDialog && isAdmin) {
        SendNotificationDialog(
            members = members,
            onDismiss = { showSendNotiDialog = false },
            onSend = { title, msg, targetType, targetUid, targetName ->
                onSendNotification(title, msg, targetType, targetUid, targetName)
                showSendNotiDialog = false
            }
        )
    }

    if (showCreateUpdateDialog && isAdmin) {
        UpdateEditorDialog(
            title = "নতুন আপডেট প্রকাশ করুন",
            initialUpdate = null,
            onDismiss = { showCreateUpdateDialog = false },
            onSave = { t, c, cat, pub, imgUri, _ ->
                onCreateUpdate(t, c, cat, pub, imgUri)
                showCreateUpdateDialog = false
            }
        )
    }

    editingUpdate?.let { upd ->
        UpdateEditorDialog(
            title = "আপডেট সম্পাদনা করুন",
            initialUpdate = upd,
            onDismiss = { editingUpdate = null },
            onSave = { t, c, cat, pub, newUri, removeImg ->
                onEditUpdate(upd.id, t, c, cat, pub, newUri, removeImg)
                editingUpdate = null
            }
        )
    }

    deletingUpdate?.let { upd ->
        ConfirmationDialog(
            title = "আপডেট মুছে ফেলবেন?",
            message = "'${upd.title}' আপডেটটি স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                onDeleteUpdate(upd.id, upd.title)
                deletingUpdate = null
            },
            onDismiss = { deletingUpdate = null }
        )
    }

    viewingUpdateImage?.let { upd ->
        val img = upd.imageUrl
        if (!img.isNullOrBlank()) {
            FullScreenSingleImageDialog(
                imageUrl = img,
                title = upd.title,
                description = upd.content,
                dateLabel = BengaliFormatters.formatTimestampBn(upd.createdAt),
                onDismiss = { viewingUpdateImage = null }
            )
        }
    }
}

@Composable
private fun SendNotificationDialog(
    members: List<Member>,
    onDismiss: () -> Unit,
    onSend: (String, String, String, String, String) -> Unit
) {
    var targetType by remember { mutableStateOf("ALL") }
    var selectedMember by remember { mutableStateOf(members.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নোটিফিকেশন / ঘোষণা পাঠান", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = targetType == "ALL",
                        onClick = { targetType = "ALL" },
                        label = { Text("সকল সদস্য") }
                    )
                    FilterChip(
                        selected = targetType == "MEMBER",
                        onClick = { targetType = "MEMBER" },
                        label = { Text("নির্দিষ্ট সদস্য") }
                    )
                }

                if (targetType == "MEMBER") {
                    Box {
                        OutlinedTextField(
                            value = selectedMember?.let { "${it.name} (${it.memberCode})" } ?: "সদস্য নির্বাচন করুন",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("প্রাপক সদস্য") },
                            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { expanded = true })
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.name} (${m.memberCode})") },
                                    onClick = { selectedMember = m; expanded = false }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = null },
                    label = { Text("শিরোনাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("noti_title_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it; error = null },
                    label = { Text("বিস্তারিত বার্তা *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("noti_message_input")
                )

                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> error = "শিরোনাম লিখুন।"
                        message.trim().length < 2 -> error = "বার্তা লিখুন।"
                        targetType == "MEMBER" && selectedMember == null -> error = "সদস্য নির্বাচন করুন।"
                        else -> {
                            val uid = if (targetType == "ALL") "ALL" else selectedMember!!.userId
                            val name = if (targetType == "ALL") "সকল সদস্য" else selectedMember!!.name
                            onSend(title.trim(), message.trim(), targetType, uid, name)
                        }
                    }
                },
                modifier = Modifier.testTag("noti_send_button")
            ) {
                Text("পাঠান")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun UpdateEditorDialog(
    title: String,
    initialUpdate: SocietyUpdate?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Boolean, Uri?, Boolean) -> Unit
) {
    var headline by remember { mutableStateOf(initialUpdate?.title ?: "") }
    var content by remember { mutableStateOf(initialUpdate?.content ?: "") }
    var category by remember { mutableStateOf(initialUpdate?.category ?: "NOTICE") }
    var published by remember { mutableStateOf(initialUpdate?.published ?: true) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var removeExistingImage by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            removeExistingImage = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.UPDATE_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(BengaliFormatters.updateCategoryLabel(cat)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = headline,
                    onValueChange = { headline = it; error = null },
                    label = { Text("আপডেটের শিরোনাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("update_title_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it; error = null },
                    label = { Text("বিস্তারিত বিবরণ *") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("update_content_input")
                )

                // Zero-permission Photo Picker for Global Announcement Image
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("update_attach_image_btn")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (selectedImageUri != null || (!initialUpdate?.imageUrl.isNullOrBlank() && !removeExistingImage)) "ঘোষণার ছবি পরিবর্তন করুন" else "ঘোষণার সাথে ছবি সংযুক্ত করুন (ঐচ্ছিক)")
                }

                when {
                    selectedImageUri != null -> {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = selectedImageUri,
                                contentDescription = "নির্বাচিত ঘোষণার ছবি",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            IconButton(
                                onClick = { selectedImageUri = null },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "ছবি সরান", tint = SomitiRedError)
                            }
                        }
                    }
                    !initialUpdate?.imageUrl.isNullOrBlank() && !removeExistingImage -> {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            MediaThumbnailImage(
                                url = initialUpdate!!.imageUrl!!,
                                contentDescription = initialUpdate.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            IconButton(
                                onClick = { removeExistingImage = true },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "ছবি মুছুন", tint = SomitiRedError)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("সদস্যদের জন্য প্রকাশ করুন")
                    Switch(checked = published, onCheckedChange = { published = it })
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        headline.trim().length < 2 -> error = "শিরোনাম লিখুন।"
                        content.trim().length < 2 -> error = "বিবরণ লিখুন।"
                        else -> onSave(
                            headline.trim(),
                            content.trim(),
                            category,
                            published,
                            selectedImageUri,
                            removeExistingImage
                        )
                    }
                },
                modifier = Modifier.testTag("update_save_button")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

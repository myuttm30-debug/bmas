package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.MediaComment
import com.example.data.MediaGalleryPost
import com.example.data.MediaUploadProgress
import com.example.data.Member
import com.example.data.SocietyConstants
import com.example.data.StorageHealthStatus
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.FullPersonNameText
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.MediaCommentsSheetDialog
import com.example.ui.components.MediaThumbnailImage
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.StatusPill
import com.example.ui.components.mediaCategoryLabelBn
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.util.BengaliFormatters

@Composable
fun AdminMediaGalleryScreen(
    mediaPosts: List<MediaGalleryPost>,
    members: List<Member>,
    uploadProgress: MediaUploadProgress,
    isBusy: Boolean,
    openUploadImmediately: Boolean = false,
    onConsumeOpenUpload: () -> Unit = {},
    onUploadAndSave: (
        title: String,
        description: String,
        category: String,
        uris: List<Uri>,
        publishImmediately: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ) -> Unit,
    onEditPost: (
        post: MediaGalleryPost,
        title: String,
        description: String,
        category: String,
        published: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ) -> Unit,
    onTogglePinned: (MediaGalleryPost) -> Unit,
    onTogglePublished: (MediaGalleryPost) -> Unit,
    onDeletePost: (MediaGalleryPost) -> Unit,
    currentUserId: String = "",
    mediaComments: List<MediaComment> = emptyList(),
    globalCommentsEnabled: Boolean = true,
    onToggleGlobalComments: (Boolean) -> Unit = {},
    onAddComment: (MediaGalleryPost, String, String, String) -> Unit = { _, _, _, _ -> },
    onEditComment: (MediaComment, String) -> Unit = { _, _ -> },
    onDeleteComment: (MediaComment) -> Unit = {},
    onToggleMemberMute: (Member, Boolean) -> Unit = { _, _ -> },
    storageHealthStatus: StorageHealthStatus = StorageHealthStatus(),
    onCheckStorageHealth: () -> Unit = {}
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    var categoryFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }

    var showUploadDialog by remember { mutableStateOf(false) }
    var editingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }
    var deletingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }
    var viewingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }
    var viewingInitialIndex by remember { mutableIntStateOf(0) }
    var commentingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }

    LaunchedEffect(openUploadImmediately) {
        if (openUploadImmediately) {
            showUploadDialog = true
            onConsumeOpenUpload()
        }
    }

    val publishedCount = remember(mediaPosts) { mediaPosts.count { it.published } }
    val draftCount = remember(mediaPosts) { mediaPosts.count { !it.published } }
    val pinnedCount = remember(mediaPosts) { mediaPosts.count { it.pinned } }
    val hasFallbackPosts = remember(mediaPosts) {
        mediaPosts.any { it.storageBackend == "FIRESTORE_INLINE_FALLBACK" }
    }

    val filteredPosts = remember(mediaPosts, statusFilter, categoryFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        mediaPosts.filter { post ->
            val matchStatus = when (statusFilter) {
                "PUBLISHED" -> post.published
                "DRAFT" -> !post.published
                "PINNED" -> post.pinned
                else -> true
            }
            val matchCategory = categoryFilter == "ALL" || post.category == categoryFilter
            val matchQuery = q.isEmpty() ||
                post.title.lowercase().contains(q) ||
                post.description.lowercase().contains(q) ||
                post.mediaCode.lowercase().contains(q)
            matchStatus && matchCategory && matchQuery
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showUploadDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_upload_media")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "নতুন মিডিয়া আপলোড")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Summary Metrics
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "এডমিন মিডিয়া গ্যালারি (Admin Media Gallery)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "শুধুমাত্র সুপার এডমিন আপলোড, সম্পাদনা ও প্রকাশ করতে পারবেন • প্রকাশিত ছবি সকল সদস্যের অ্যাপে রিয়েল-টাইমে সিঙ্ক হয়",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showUploadDialog = true },
                                enabled = !isBusy && !uploadProgress.isUploading,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("admin_media_upload_btn")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("আপলোড", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MediaStatChip("মোট", BengaliFormatters.formatCount(mediaPosts.size), SomitiBluePrimary, Modifier.weight(1f))
                            MediaStatChip("প্রকাশিত", BengaliFormatters.formatCount(publishedCount), SomitiGreenPrimary, Modifier.weight(1f))
                            MediaStatChip("খসড়া", BengaliFormatters.formatCount(draftCount), SomitiAmberPrimary, Modifier.weight(1f))
                            MediaStatChip("পিন", BengaliFormatters.formatCount(pinnedCount), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Live Upload Progress Bar
            if (uploadProgress.isUploading) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = uploadProgress.statusLabel.ifBlank { "মিডিয়া আপলোড হচ্ছে..." },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            LinearProgressIndicator(
                                progress = { uploadProgress.fraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Firebase Storage HD Diagnostic & Global Comments Control Bar
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                Icon(
                                    imageVector = if (storageHealthStatus.isReady) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = if (storageHealthStatus.isReady) SomitiGreenPrimary else SomitiAmberPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Firebase Storage HD আপলোড স্ট্যাটাস",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = storageHealthStatus.detailMessage.ifBlank { storageHealthStatus.statusTitle },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onCheckStorageHealth,
                                enabled = !storageHealthStatus.isChecking,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("admin_storage_health_check_btn")
                            ) {
                                Text(
                                    text = if (storageHealthStatus.isChecking) "যাচাই..." else "যাচাই করুন",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Comment, contentDescription = null, tint = SomitiBluePrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "গ্যালারিতে সদস্যদের মন্তব্য (${BengaliFormatters.formatCount(mediaComments.size)})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Switch(
                                checked = globalCommentsEnabled,
                                onCheckedChange = onToggleGlobalComments,
                                modifier = Modifier.testTag("admin_gallery_global_comments_switch")
                            )
                        }

                        if (hasFallbackPosts && !storageHealthStatus.isReady) {
                            Text(
                                text = "নির্দেশনা: পূর্ণ HD (১৫ MB পর্যন্ত) ছবির জন্য Firebase Console (gen-lang-client-0960187539) → Storage → Get Started চালু করে storage.rules প্রয়োগ করুন।",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Search & Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "শিরোনাম, বিবরণ বা কোড দিয়ে খুঁজুন...",
                        tag = "admin_media_search_input"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "ALL" to "সকল",
                            "PUBLISHED" to "প্রকাশিত",
                            "DRAFT" to "খসড়া (Draft)",
                            "PINNED" to "পিন করা"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { statusFilter = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = categoryFilter == "ALL",
                            onClick = { categoryFilter = "ALL" },
                            label = { Text("সব ধরন") }
                        )
                        SocietyConstants.MEDIA_CATEGORIES.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = cat },
                                label = { Text(mediaCategoryLabelBn(cat)) }
                            )
                        }
                    }
                }
            }

            if (filteredPosts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "কোনো মিডিয়া পোস্ট পাওয়া যায়নি",
                        subtitle = "ছবি, পোস্টার, নোটিশ বা ঘোষণা আপলোড করতে '+' বাটনে ট্যাপ করুন।"
                    )
                }
            } else {
                items(filteredPosts, key = { it.id.ifBlank { it.mediaCode } }) { post ->
                    val postKey = post.id.ifBlank { post.mediaCode }
                    val postCommentCount = mediaComments.count { it.mediaId == postKey }
                    AdminMediaPostCard(
                        post = post,
                        commentCount = postCommentCount,
                        onOpenAtIndex = { idx ->
                            viewingInitialIndex = idx
                            viewingPost = post
                        },
                        onOpenComments = { commentingPost = post },
                        onTogglePinned = { onTogglePinned(post) },
                        onTogglePublished = { onTogglePublished(post) },
                        onEdit = { editingPost = post },
                        onDelete = { deletingPost = post }
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showUploadDialog) {
        AdminMediaUploadDialog(
            members = members,
            onDismiss = { showUploadDialog = false },
            onSubmit = { title, desc, cat, uris, publishNow, pinned, audienceType, targetUids, sendAnn ->
                onUploadAndSave(title, desc, cat, uris, publishNow, pinned, audienceType, targetUids, sendAnn)
                showUploadDialog = false
            }
        )
    }

    editingPost?.let { post ->
        AdminMediaEditDialog(
            post = post,
            members = members,
            onDismiss = { editingPost = null },
            onSave = { title, desc, cat, published, pinned, audienceType, targetUids, sendAnn ->
                onEditPost(post, title, desc, cat, published, pinned, audienceType, targetUids, sendAnn)
                editingPost = null
            }
        )
    }

    deletingPost?.let { post ->
        ConfirmationDialog(
            title = "মিডিয়া পোস্ট মুছে ফেলবেন?",
            message = "আপনি কি নিশ্চিত যে \"${post.title}\" এবং এর সাথে সংযুক্ত ${BengaliFormatters.formatCount(post.mediaUrls.size)}টি ফাইল স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = {
                onDeletePost(post)
                deletingPost = null
            },
            onDismiss = { deletingPost = null }
        )
    }

    viewingPost?.let { post ->
        val postKey = post.id.ifBlank { post.mediaCode }
        FullScreenMediaViewerDialog(
            post = post,
            initialIndex = viewingInitialIndex,
            onDismiss = { viewingPost = null },
            commentCount = mediaComments.count { it.mediaId == postKey },
            onOpenComments = {
                viewingPost = null
                commentingPost = post
            }
        )
    }

    commentingPost?.let { post ->
        MediaCommentsSheetDialog(
            post = post,
            comments = mediaComments,
            currentUserId = currentUserId,
            isAdmin = true,
            globalCommentsEnabled = globalCommentsEnabled,
            isCurrentMemberMuted = false,
            allMembers = members,
            onAddComment = { text, parentId, replyTo -> onAddComment(post, text, parentId, replyTo) },
            onEditComment = onEditComment,
            onDeleteComment = onDeleteComment,
            onToggleMemberMute = onToggleMemberMute,
            onDismiss = { commentingPost = null }
        )
    }
}

@Composable
private fun MediaStatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AdminMediaPostCard(
    post: MediaGalleryPost,
    commentCount: Int,
    onOpenAtIndex: (Int) -> Unit,
    onOpenComments: () -> Unit,
    onTogglePinned: () -> Unit,
    onTogglePublished: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_media_card_${post.mediaCode}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Hero Image Preview (Aspect Ratio Preserved)
            val coverUrl = post.mediaUrls.firstOrNull().orEmpty()
            if (coverUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 170.dp, max = 350.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable { onOpenAtIndex(0) },
                    contentAlignment = Alignment.Center
                ) {
                    MediaThumbnailImage(
                        url = coverUrl,
                        contentDescription = post.title,
                        mimeType = post.mimeTypes.firstOrNull(),
                        fileName = post.fileNames.firstOrNull(),
                        contentScale = ContentScale.Fit,
                        maxDecodePx = 1080,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 170.dp, max = 350.dp)
                    )
                    // Top-left status & pin chips
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = if (post.published) "প্রকাশিত" else "খসড়া",
                            statusKey = if (post.published) "PUBLISHED" else "DRAFT"
                        )
                        if (post.pinned) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SomitiAmberPrimary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    Text("পিন করা", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    // Top-right multi-image count
                    if (post.mediaUrls.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "+${BengaliFormatters.formatCount(post.mediaUrls.size)} ফাইল",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (post.mediaUrls.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(post.mediaUrls) { idx, thumbUrl ->
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onOpenAtIndex(idx) }
                        ) {
                            MediaThumbnailImage(
                                url = thumbUrl,
                                contentDescription = "${post.title} ছবি ${idx + 1}",
                                mimeType = post.mimeTypes.getOrNull(idx),
                                fileName = post.fileNames.getOrNull(idx),
                                contentScale = ContentScale.Crop,
                                maxDecodePx = 220,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = post.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        softWrap = true
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = mediaCategoryLabelBn(post.category),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (post.description.isNotBlank()) {
                    ExpandableDetailText(
                        text = post.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        collapsedLines = 3
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (post.audienceType == "ALL") Icons.Rounded.Public else Icons.Rounded.Group,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (post.audienceType == "ALL") {
                                "সকল সদস্য"
                            } else {
                                "নির্দিষ্ট ${BengaliFormatters.formatCount(post.targetMemberUids.size)} জন সদস্য"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = BengaliFormatters.formatTimestampBn(post.createdAt).ifBlank { post.uploadDate },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                // Admin Controls Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = { onOpenAtIndex(0) }) {
                            Icon(Icons.Rounded.Visibility, contentDescription = "দেখুন", tint = SomitiBluePrimary)
                        }
                        IconButton(onClick = onTogglePinned) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = if (post.pinned) "আনপিন" else "পিন",
                                tint = if (post.pinned) SomitiAmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onTogglePublished) {
                            Icon(
                                if (post.published) Icons.Rounded.Drafts else Icons.Rounded.Publish,
                                contentDescription = if (post.published) "খসড়ায় নিন" else "প্রকাশ করুন",
                                tint = if (post.published) MaterialTheme.colorScheme.onSurfaceVariant else SomitiGreenPrimary
                            )
                        }
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Rounded.Edit, contentDescription = "সম্পাদনা", tint = SomitiBluePrimary)
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = "মুছুন", tint = SomitiRedError)
                        }
                    }
                    TextButton(
                        onClick = onOpenComments,
                        modifier = Modifier.testTag("admin_media_comments_btn_${post.mediaCode}")
                    ) {
                        Icon(Icons.Rounded.Comment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("মন্তব্য (${BengaliFormatters.formatCount(commentCount)})", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMediaUploadDialog(
    members: List<Member>,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        description: String,
        category: String,
        uris: List<Uri>,
        publishImmediately: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("PHOTO") }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pinned by remember { mutableStateOf(false) }
    var audienceType by remember { mutableStateOf("ALL") }
    var selectedMemberUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sendAnnouncement by remember { mutableStateOf(true) }
    var memberSearch by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (up to 6 images)
    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = (selectedUris + uris).distinct().take(6)
            errorMsg = null
        }
    }

    // Zero-permission SAF picker for permitted image or PDF documents
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUris = (selectedUris + uri).distinct().take(6)
            errorMsg = null
        }
    }

    val eligibleMembers = remember(members, memberSearch) {
        val q = memberSearch.trim().lowercase()
        members.filter {
            it.userId.isNotBlank() &&
                it.status == "ACTIVE" &&
                (q.isEmpty() || it.name.lowercase().contains(q) || it.memberCode.lowercase().contains(q))
        }
    }

    fun validateAndSubmit(publishNow: Boolean) {
        when {
            selectedUris.isEmpty() -> errorMsg = "কমপক্ষে একটি ছবি বা মিডিয়া ফাইল নির্বাচন করুন।"
            title.trim().length < 2 -> errorMsg = "শিরোনাম কমপক্ষে ২ অক্ষরের হতে হবে।"
            audienceType == "SELECTED" && selectedMemberUids.isEmpty() ->
                errorMsg = "কমপক্ষে একজন সক্রিয় সদস্য নির্বাচন করুন।"
            else -> onSubmit(
                title.trim(),
                description.trim(),
                category,
                selectedUris,
                publishNow,
                pinned,
                audienceType,
                selectedMemberUids.toList(),
                sendAnnouncement
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন মিডিয়া আপলোড", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Picker Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_multiple_images_btn")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ছবি নির্বাচন", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { documentPicker.launch(arrayOf("image/*", "application/pdf")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_document_btn")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ডকুমেন্ট/PDF", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Live Preview Strip BEFORE Publishing
                if (selectedUris.isNotEmpty()) {
                    Text(
                        text = "নির্বাচিত ফাইল প্রিভিউ (${BengaliFormatters.formatCount(selectedUris.size)}/৬)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectedUris.forEachIndexed { idx, uri ->
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "নির্বাচিত ছবি ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { selectedUris = selectedUris.filterNot { it == uri } },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(26.dp)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "সরান",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("শিরোনাম *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorMsg = null },
                    label = { Text("বিস্তারিত বিবরণ") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_desc_input")
                )

                Text("ক্যাটাগরি নির্বাচন করুন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.MEDIA_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(mediaCategoryLabelBn(cat), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Audience Selector
                Text("কে দেখতে পারবে?", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = audienceType == "ALL",
                        onClick = { audienceType = "ALL"; errorMsg = null },
                        label = { Text("সকল সদস্য") }
                    )
                    FilterChip(
                        selected = audienceType == "SELECTED",
                        onClick = { audienceType = "SELECTED"; errorMsg = null },
                        label = { Text("নির্দিষ্ট সদস্য (${BengaliFormatters.formatCount(selectedMemberUids.size)})") }
                    )
                }

                if (audienceType == "SELECTED") {
                    OutlinedTextField(
                        value = memberSearch,
                        onValueChange = { memberSearch = it },
                        label = { Text("সদস্য খুঁজুন...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(6.dp)
                        ) {
                            if (eligibleMembers.isEmpty()) {
                                Text(
                                    text = "কোনো সক্রিয় অ্যাপ-অ্যাকাউন্টধারী সদস্য পাওয়া যায়নি।",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            } else {
                                eligibleMembers.forEach { member ->
                                    val checked = member.userId in selectedMemberUids
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedMemberUids = if (checked) {
                                                    selectedMemberUids - member.userId
                                                } else {
                                                    selectedMemberUids + member.userId
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChecked ->
                                                selectedMemberUids = if (isChecked) {
                                                    selectedMemberUids + member.userId
                                                } else {
                                                    selectedMemberUids - member.userId
                                                }
                                            }
                                        )
                                        FullPersonNameText(
                                            name = "${member.name} (${member.memberCode})",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("গুরুত্বপূর্ণ ঘোষণা হিসেবে পিন করুন", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = pinned, onCheckedChange = { pinned = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("প্রকাশের সাথে সাথে নোটিফিকেশন পাঠান", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = sendAnnouncement, onCheckedChange = { sendAnnouncement = it })
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { validateAndSubmit(publishNow = false) },
                    modifier = Modifier.testTag("media_save_draft_btn")
                ) {
                    Text("খসড়া")
                }
                Button(
                    onClick = { validateAndSubmit(publishNow = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = SomitiGreenPrimary),
                    modifier = Modifier.testTag("media_publish_now_btn")
                ) {
                    Text("প্রকাশ করুন")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

@Composable
private fun AdminMediaEditDialog(
    post: MediaGalleryPost,
    members: List<Member>,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        category: String,
        published: Boolean,
        pinned: Boolean,
        audienceType: String,
        targetMemberUids: List<String>,
        sendAnnouncement: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf(post.title) }
    var description by remember { mutableStateOf(post.description) }
    var category by remember { mutableStateOf(post.category) }
    var published by remember { mutableStateOf(post.published) }
    var pinned by remember { mutableStateOf(post.pinned) }
    var audienceType by remember { mutableStateOf(post.audienceType) }
    var selectedMemberUids by remember { mutableStateOf(post.targetMemberUids.toSet()) }
    var sendAnnouncement by remember { mutableStateOf(post.sendAnnouncement) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activeMembers = remember(members) {
        members.filter { it.userId.isNotBlank() && it.status == "ACTIVE" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("মিডিয়া পোস্ট সম্পাদনা", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("শিরোনাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorMsg = null },
                    label = { Text("বিস্তারিত বিবরণ") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocietyConstants.MEDIA_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(mediaCategoryLabelBn(cat), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = audienceType == "ALL",
                        onClick = { audienceType = "ALL" },
                        label = { Text("সকল সদস্য") }
                    )
                    FilterChip(
                        selected = audienceType == "SELECTED",
                        onClick = { audienceType = "SELECTED" },
                        label = { Text("নির্দিষ্ট সদস্য (${BengaliFormatters.formatCount(selectedMemberUids.size)})") }
                    )
                }
                if (audienceType == "SELECTED") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 130.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(4.dp)
                        ) {
                            activeMembers.forEach { member ->
                                val checked = member.userId in selectedMemberUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedMemberUids = if (checked) selectedMemberUids - member.userId else selectedMemberUids + member.userId
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { c ->
                                            selectedMemberUids = if (c) selectedMemberUids + member.userId else selectedMemberUids - member.userId
                                        }
                                    )
                                    Text("${member.name} (${member.memberCode})", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("প্রকাশিত রাখুন (Published)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = published, onCheckedChange = { published = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("পিন করা ঘোষণা", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = pinned, onCheckedChange = { pinned = it })
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> errorMsg = "শিরোনাম কমপক্ষে ২ অক্ষরের হতে হবে।"
                        audienceType == "SELECTED" && selectedMemberUids.isEmpty() -> errorMsg = "কমপক্ষে একজন সদস্য নির্বাচন করুন।"
                        else -> onSave(
                            title.trim(),
                            description.trim(),
                            category,
                            published,
                            pinned,
                            audienceType,
                            selectedMemberUids.toList(),
                            sendAnnouncement
                        )
                    }
                }
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

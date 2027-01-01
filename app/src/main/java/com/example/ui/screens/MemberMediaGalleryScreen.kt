package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaComment
import com.example.data.MediaGalleryPost
import com.example.data.SocietyConstants
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableDetailText
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.MediaCommentsSheetDialog
import com.example.ui.components.MediaThumbnailImage
import com.example.ui.components.SectionHeader
import com.example.ui.components.SomitiSearchField
import com.example.ui.components.mediaCategoryLabelBn
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.util.BengaliFormatters

/**
 * Strictly read-only Member Media Gallery screen.
 * Displays ONLY published media posts authorized for all members or specifically targeted to this member.
 * Automatically synchronizes in real time whenever Super Admin publishes new images or announcements.
 */
@Composable
fun MemberMediaGalleryScreen(
    mediaPosts: List<MediaGalleryPost>,
    mediaComments: List<MediaComment> = emptyList(),
    currentUserId: String = "",
    globalCommentsEnabled: Boolean = true,
    isCurrentMemberMuted: Boolean = false,
    onAddComment: (MediaGalleryPost, String, String, String) -> Unit = { _, _, _, _ -> },
    onEditComment: (MediaComment, String) -> Unit = { _, _ -> },
    onDeleteComment: (MediaComment) -> Unit = {}
) {
    var categoryFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var viewingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }
    var viewingInitialIndex by remember { mutableIntStateOf(0) }
    var commentingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }

    val publishedPosts = remember(mediaPosts) { mediaPosts.filter { it.published } }
    val filteredPosts = remember(publishedPosts, categoryFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        publishedPosts.filter { post ->
            val matchCat = categoryFilter == "ALL" || post.category == categoryFilter
            val matchQ = q.isEmpty() ||
                post.title.lowercase().contains(q) ||
                post.description.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columnCount = if (maxWidth >= 600.dp) 2 else 1

        LazyVerticalGrid(
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(span = { GridItemSpan(columnCount) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "সমিতির মিডিয়া গ্যালারি ও ঘোষণা",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "সমিতির প্রকাশিত সকল ছবি, পোস্টার, নোটিশ ও অনুষ্ঠান স্মৃতি এখানে রিয়েল-টাইমে দেখতে পাবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SomitiSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "ছবি বা ঘোষণার শিরোনাম খুঁজুন...",
                        tag = "member_media_search_input"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = categoryFilter == "ALL",
                            onClick = { categoryFilter = "ALL" },
                            label = { Text("সকল (${BengaliFormatters.formatCount(publishedPosts.size)})") }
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
                item(span = { GridItemSpan(columnCount) }) {
                    EmptyStateCard(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "কোনো প্রকাশিত মিডিয়া নেই",
                        subtitle = "সুপার এডমিন নতুন ছবি, পোস্টার বা ঘোষণা প্রকাশ করলে স্বয়ংক্রিয়ভাবে এখানে দেখা যাবে।"
                    )
                }
            } else {
                items(
                    items = filteredPosts,
                    key = { it.id.ifBlank { it.mediaCode } }
                ) { post ->
                    val postKey = post.id.ifBlank { post.mediaCode }
                    val postCommentCount = mediaComments.count { it.mediaId == postKey }
                    MemberMediaCard(
                        post = post,
                        commentCount = postCommentCount,
                        onOpenAtIndex = { idx ->
                            viewingInitialIndex = idx
                            viewingPost = post
                        },
                        onOpenComments = { commentingPost = post }
                    )
                }
            }

            item(span = { GridItemSpan(columnCount) }) {
                Spacer(Modifier.height(24.dp))
            }
        }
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
            isAdmin = false,
            globalCommentsEnabled = globalCommentsEnabled,
            isCurrentMemberMuted = isCurrentMemberMuted,
            onAddComment = { text, parentId, replyTo -> onAddComment(post, text, parentId, replyTo) },
            onEditComment = onEditComment,
            onDeleteComment = onDeleteComment,
            onDismiss = { commentingPost = null }
        )
    }
}

@Composable
private fun MemberMediaCard(
    post: MediaGalleryPost,
    commentCount: Int,
    onOpenAtIndex: (Int) -> Unit,
    onOpenComments: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenAtIndex(0) }
            .testTag("member_media_card_${post.mediaCode}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            val coverUrl = post.mediaUrls.firstOrNull().orEmpty()
            if (coverUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 170.dp, max = 360.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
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
                            .heightIn(min = 170.dp, max = 360.dp)
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                                    Text("গুরুত্বপূর্ণ", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = mediaCategoryLabelBn(post.category),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (post.mediaUrls.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.7f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${BengaliFormatters.formatCount(post.mediaUrls.size)}টি ছবি",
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
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(post.mediaUrls) { idx, thumbUrl ->
                        Box(
                            modifier = Modifier
                                .size(54.dp)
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
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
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
                    Text(
                        text = BengaliFormatters.formatTimestampBn(post.createdAt).ifBlank { post.uploadDate },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "পূর্ণ ছবি দেখুন →",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SomitiBluePrimary
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (commentCount > 0) {
                            "${BengaliFormatters.formatCount(commentCount)}টি মন্তব্য"
                        } else {
                            "কোনো মন্তব্য নেই"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onOpenComments,
                        modifier = Modifier.testTag("member_media_comments_btn_${post.mediaCode}")
                    ) {
                        Icon(Icons.Rounded.Comment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("মন্তব্য করুন", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/**
 * Embedded Member Dashboard section showcasing Global Announcement Images (pinned/announcement)
 * and a visual preview of the Society Media Gallery with instant full-screen viewing.
 */
@Composable
fun MemberDashboardMediaSection(
    mediaPosts: List<MediaGalleryPost>,
    onOpenFullGallery: () -> Unit
) {
    val published = remember(mediaPosts) { mediaPosts.filter { it.published } }
    val pinnedOrAnnouncement = remember(published) {
        published.firstOrNull { it.pinned || it.category == "ANNOUNCEMENT" || it.sendAnnouncement }
    }
    var viewingPost by remember { mutableStateOf<MediaGalleryPost?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Spotlight Global Announcement Image Banner
        if (pinnedOrAnnouncement != null && pinnedOrAnnouncement.mediaUrls.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewingPost = pinnedOrAnnouncement }
                    .testTag("member_dashboard_announcement_image_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 320.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        MediaThumbnailImage(
                            url = pinnedOrAnnouncement.mediaUrls.first(),
                            contentDescription = pinnedOrAnnouncement.title,
                            mimeType = pinnedOrAnnouncement.mimeTypes.firstOrNull(),
                            fileName = pinnedOrAnnouncement.fileNames.firstOrNull(),
                            contentScale = ContentScale.Fit,
                            maxDecodePx = 1080,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 320.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SomitiAmberPrimary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.PushPin, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                Text(
                                    text = "সমিতির বিশেষ ঘোষণা",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = pinnedOrAnnouncement.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (pinnedOrAnnouncement.description.isNotBlank()) {
                            ExpandableDetailText(
                                text = pinnedOrAnnouncement.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                collapsedLines = 2
                            )
                        }
                        Text(
                            text = "${BengaliFormatters.formatTimestampBn(pinnedOrAnnouncement.createdAt).ifBlank { pinnedOrAnnouncement.uploadDate }} • পূর্ণ ছবি দেখতে ট্যাপ করুন",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Media Gallery Section Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("member_dashboard_media_gallery_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    title = "মিডিয়া গ্যালারি (${BengaliFormatters.formatCount(published.size)})",
                    actionLabel = "সব দেখুন →",
                    onActionClick = onOpenFullGallery
                )
                if (published.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenFullGallery() }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SomitiBluePrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = SomitiBluePrimary)
                        }
                        Text(
                            text = "সমিতির নতুন ছবি, পোস্টার ও নোটিশ প্রকাশিত হলে স্বয়ংক্রিয়ভাবে এখানে দেখা যাবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = published.take(10),
                            key = { it.id.ifBlank { it.mediaCode } }
                        ) { post ->
                            Card(
                                modifier = Modifier
                                    .width(196.dp)
                                    .clickable { viewingPost = post },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(136.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        MediaThumbnailImage(
                                            url = post.mediaUrls.firstOrNull().orEmpty(),
                                            contentDescription = post.title,
                                            mimeType = post.mimeTypes.firstOrNull(),
                                            fileName = post.fileNames.firstOrNull(),
                                            contentScale = ContentScale.Fit,
                                            maxDecodePx = 560,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = post.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = mediaCategoryLabelBn(post.category),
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

    viewingPost?.let { post ->
        FullScreenMediaViewerDialog(
            post = post,
            onDismiss = { viewingPost = null }
        )
    }
}

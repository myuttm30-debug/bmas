package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.MediaGalleryPost
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBluePrimary
import com.example.util.BengaliFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

fun mediaCategoryLabelBn(category: String): String = when (category) {
    "PHOTO" -> "ছবি / ফটো"
    "POSTER" -> "পোস্টার"
    "NOTICE" -> "নোটিশ"
    "EVENT" -> "অনুষ্ঠানের ছবি"
    "ANNOUNCEMENT" -> "সমিতির ঘোষণা"
    "DOCUMENT" -> "গুরুত্বপূর্ণ ডকুমেন্ট"
    else -> category
}

fun isPdfMediaItem(url: String, mimeType: String?, fileName: String?): Boolean {
    return mimeType.equals("application/pdf", ignoreCase = true) ||
        fileName.orEmpty().endsWith(".pdf", ignoreCase = true) ||
        url.substringBefore('?').endsWith(".pdf", ignoreCase = true)
}

/**
 * Memory-safe LRU cache for decoded inline Base64 data-URI images so gallery scrolling
 * and viewer swiping render instantaneously without re-decoding on the main thread.
 */
private object MediaBitmapCache {
    private val maxCacheKb: Int = run {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemKb / 10).coerceIn(8 * 1024, 24 * 1024)
    }

    private val lru = object : LruCache<String, ImageBitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
        }
    }

    fun get(key: String): ImageBitmap? = lru.get(key)

    fun put(key: String, bitmap: ImageBitmap) {
        lru.put(key, bitmap)
    }
}

private fun calculateSampleSize(srcWidth: Int, srcHeight: Int, maxDimPx: Int): Int {
    if (maxDimPx <= 0 || srcWidth <= 0 || srcHeight <= 0) return 1
    var inSample = 1
    val largest = max(srcWidth, srcHeight)
    while (largest / (inSample * 2) >= maxDimPx) {
        inSample *= 2
    }
    return inSample
}

@Composable
private fun rememberDecodedBase64Bitmap(
    dataUri: String,
    maxDimensionPx: Int
): Pair<ImageBitmap?, Boolean> {
    val cacheKey = remember(dataUri, maxDimensionPx) {
        "${dataUri.hashCode()}_${dataUri.length}_$maxDimensionPx"
    }
    val cachedImmediately = remember(cacheKey) { MediaBitmapCache.get(cacheKey) }
    var isFailed by remember(cacheKey) { mutableStateOf(false) }

    val decoded by produceState<ImageBitmap?>(initialValue = cachedImmediately, key1 = cacheKey) {
        if (value != null) return@produceState
        val bmp = withContext(Dispatchers.Default) {
            runCatching {
                val base64Part = dataUri.substringAfter("base64,", "")
                if (base64Part.isBlank()) return@runCatching null
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                if (maxDimensionPx > 0) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                } else {
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                }
            }.getOrNull()
        }
        if (bmp != null) {
            MediaBitmapCache.put(cacheKey, bmp)
            value = bmp
        } else {
            isFailed = true
        }
    }
    return decoded to isFailed
}

@Composable
fun MediaThumbnailImage(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    mimeType: String? = null,
    fileName: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    maxDecodePx: Int = 960
) {
    if (isPdfMediaItem(url, mimeType, fileName)) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = contentDescription,
                    tint = SomitiBluePrimary,
                    modifier = Modifier.size(38.dp)
                )
                Text(
                    text = fileName?.ifBlank { "PDF ডকুমেন্ট" } ?: "PDF ডকুমেন্ট",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    softWrap = true,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    if (url.startsWith("data:image/", ignoreCase = true)) {
        val (decodedBitmap, decodeFailed) = rememberDecodedBase64Bitmap(url, maxDecodePx)
        when {
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier
                )
            }
            decodeFailed -> {
                Box(
                    modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = contentDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                Box(
                    modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    )
                }
            }
        }
    } else {
        val context = LocalContext.current
        val request = remember(url, maxDecodePx) {
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .apply {
                    if (maxDecodePx > 0) size(maxDecodePx)
                }
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

@Composable
fun MemberAvatarImage(
    name: String,
    photoUrl: String?,
    modifier: Modifier = Modifier,
    previewUri: Uri? = null,
    size: Dp = 44.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val cleanUrl = photoUrl?.trim().orEmpty()
    val circleMod = modifier
        .size(size)
        .clip(CircleShape)
        .background(containerColor)

    when {
        previewUri != null -> {
            AsyncImage(
                model = previewUri,
                contentDescription = "${name.ifBlank { "সদস্য" }} প্রোফাইল ছবি",
                contentScale = ContentScale.Crop,
                modifier = circleMod
            )
        }
        cleanUrl.startsWith("data:image/", ignoreCase = true) -> {
            val (decodedBitmap, _) = rememberDecodedBase64Bitmap(cleanUrl, maxDimensionPx = 256)
            if (decodedBitmap != null) {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "${name.ifBlank { "সদস্য" }} প্রোফাইল ছবি",
                    contentScale = ContentScale.Crop,
                    modifier = circleMod
                )
            } else {
                Box(modifier = circleMod, contentAlignment = Alignment.Center) {
                    Text(
                        text = name.trim().take(1).uppercase().ifBlank { "?" },
                        style = if (size >= 60.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                }
            }
        }
        cleanUrl.isNotBlank() -> {
            val context = LocalContext.current
            val request = remember(cleanUrl) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .size(256)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = "${name.ifBlank { "সদস্য" }} প্রোফাইল ছবি",
                contentScale = ContentScale.Crop,
                modifier = circleMod
            )
        }
        else -> {
            Box(modifier = circleMod, contentAlignment = Alignment.Center) {
                Text(
                    text = name.trim().take(1).uppercase().ifBlank { "?" },
                    style = if (size >= 60.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
fun FullScreenMediaViewerDialog(
    post: MediaGalleryPost,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
    commentCount: Int? = null,
    onOpenComments: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val total = post.mediaUrls.size.coerceAtLeast(1)
    val clampedInitial = initialIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = clampedInitial, pageCount = { total })
    val thumbListState = rememberLazyListState()
    var activePageZoomScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(pagerState.currentPage) {
        activePageZoomScale = 1f
        if (total > 1) {
            runCatching { thumbListState.animateScrollToItem(pagerState.currentPage) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("full_screen_media_viewer_dialog"),
            color = Color(0xFF0A0F18)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                val isLandscape = maxWidth > maxHeight

                @Composable
                fun TopHeaderBar(modifier: Modifier = Modifier) {
                    Row(
                        modifier = modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (post.pinned) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "পিন করা",
                                    tint = SomitiAmberPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = post.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (total > 1) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${BengaliFormatters.formatCount(pagerState.currentPage + 1)} / ${BengaliFormatters.formatCount(total)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .testTag("media_viewer_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "বন্ধ করুন",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                @Composable
                fun MediaPagerViewport(modifier: Modifier = Modifier) {
                    Box(
                        modifier = modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = activePageZoomScale <= 1.02f,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            val url = post.mediaUrls.getOrNull(pageIndex).orEmpty()
                            val mime = post.mimeTypes.getOrNull(pageIndex)
                            val fileName = post.fileNames.getOrNull(pageIndex)
                            val isPdf = isPdfMediaItem(url, mime, fileName)

                            if (isPdf) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp)
                                ) {
                                    Spacer(Modifier.weight(1f))
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = "PDF ডকুমেন্ট",
                                        tint = Color.White,
                                        modifier = Modifier.size(72.dp)
                                    )
                                    Text(
                                        text = fileName?.ifBlank { "সমিতির ডকুমেন্ট (PDF)" } ?: "সমিতির ডকুমেন্ট (PDF)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    if (url.startsWith("http", ignoreCase = true)) {
                                        Button(
                                            onClick = {
                                                runCatching {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    context.startActivity(intent)
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("ডকুমেন্ট খুলুন")
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                            } else if (url.isNotBlank()) {
                                ZoomableMediaPage(
                                    url = url,
                                    contentDescription = "${post.title} (${pageIndex + 1})",
                                    mimeType = mime,
                                    fileName = fileName,
                                    isCurrentPage = pagerState.currentPage == pageIndex,
                                    onZoomScaleChanged = { newScale ->
                                        if (pagerState.currentPage == pageIndex) {
                                            activePageZoomScale = newScale
                                        }
                                    }
                                )
                            }
                        }

                        if (total > 1 && activePageZoomScale <= 1.02f) {
                            if (pagerState.currentPage > 0) {
                                IconButton(
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 6.dp)
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.52f))
                                        .testTag("media_viewer_prev_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = "পূর্ববর্তী ছবি",
                                        tint = Color.White
                                    )
                                }
                            }
                            if (pagerState.currentPage < total - 1) {
                                IconButton(
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 6.dp)
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.52f))
                                        .testTag("media_viewer_next_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "পরবর্তী ছবি",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        if (activePageZoomScale > 1.05f) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                                    .clickable {
                                        // Trigger reset via page re-settle or user double tap
                                        activePageZoomScale = 1f
                                    }
                                    .testTag("media_viewer_zoom_indicator")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ZoomOutMap,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${String.format("%.1f", activePageZoomScale)}x • ডাবল ট্যাপে রিসেট",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                @Composable
                fun MetadataAndThumbnailsSheet(modifier: Modifier = Modifier) {
                    Surface(
                        color = Color(0xFF151C27),
                        shape = if (isLandscape) {
                            RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                        } else {
                            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        },
                        modifier = modifier
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SomitiBluePrimary.copy(alpha = 0.28f)
                                ) {
                                    Text(
                                        text = mediaCategoryLabelBn(post.category),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF93C5FD),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = BengaliFormatters.formatTimestampBn(post.createdAt).ifBlank { post.uploadDate },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }

                            if (post.description.isNotBlank()) {
                                Text(
                                    text = post.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "প্রকাশক: ${post.authorName.ifBlank { "সুপার এডমিন" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.68f),
                                    modifier = Modifier.weight(1f)
                                )
                                if (onOpenComments != null) {
                                    Button(
                                        onClick = onOpenComments,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SomitiBluePrimary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("media_viewer_comments_btn")
                                    ) {
                                        Icon(Icons.Rounded.Comment, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        val countLabel = if (commentCount != null) {
                                            "মন্তব্য (${BengaliFormatters.formatCount(commentCount)})"
                                        } else {
                                            "মন্তব্য"
                                        }
                                        Text(countLabel, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            if (total > 1) {
                                LazyRow(
                                    state = thumbListState,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(post.mediaUrls) { idx, thumbUrl ->
                                        val isSelected = idx == pagerState.currentPage
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(
                                                    width = if (isSelected) 2.dp else 1.dp,
                                                    color = if (isSelected) SomitiAmberPrimary else Color.White.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .background(Color(0xFF0A0F18))
                                                .clickable {
                                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                                }
                                                .testTag("media_viewer_thumb_$idx")
                                        ) {
                                            MediaThumbnailImage(
                                                url = thumbUrl,
                                                contentDescription = "থাম্বনেইল ${idx + 1}",
                                                mimeType = post.mimeTypes.getOrNull(idx),
                                                fileName = post.fileNames.getOrNull(idx),
                                                contentScale = ContentScale.Crop,
                                                maxDecodePx = 220,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(9.dp))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLandscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            TopHeaderBar()
                            MediaPagerViewport(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        MetadataAndThumbnailsSheet(
                            modifier = Modifier
                                .widthIn(min = 250.dp, max = 330.dp)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TopHeaderBar()
                        MediaPagerViewport(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        )
                        MetadataAndThumbnailsSheet(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 250.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableMediaPage(
    url: String,
    contentDescription: String,
    mimeType: String?,
    fileName: String?,
    isCurrentPage: Boolean,
    onZoomScaleChanged: (Float) -> Unit
) {
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun clampOffset(raw: Offset, currentScale: Float): Offset {
        if (currentScale <= 1.01f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (currentScale - 1f)) / 2f
        val maxY = (containerSize.height * (currentScale - 1f)) / 2f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(url) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                        onZoomScaleChanged(scale)
                    }
                )
            }
            .pointerInput(url) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = nextScale
                            offset = if (nextScale <= 1.02f) {
                                Offset.Zero
                            } else {
                                clampOffset(offset + panChange, nextScale)
                            }
                            onZoomScaleChanged(scale)
                            if (pointerCount >= 2 || scale > 1.02f) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        MediaThumbnailImage(
            url = url,
            contentDescription = contentDescription,
            mimeType = mimeType,
            fileName = fileName,
            contentScale = ContentScale.Fit,
            maxDecodePx = 1920,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

@Composable
fun FullScreenSingleImageDialog(
    title: String,
    description: String,
    dateLabel: String,
    imageUrl: String,
    onDismiss: () -> Unit
) {
    FullScreenMediaViewerDialog(
        post = MediaGalleryPost(
            id = "preview",
            title = title,
            description = description,
            category = "ANNOUNCEMENT",
            mediaUrls = listOf(imageUrl),
            uploadDate = dateLabel,
            authorName = "সুপার এডমিন"
        ),
        initialIndex = 0,
        onDismiss = onDismiss
    )
}

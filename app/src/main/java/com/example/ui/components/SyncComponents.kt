package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Diversity3
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.SocietySettings
import com.example.data.SyncIndicatorState
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters

/**
 * Renders the dynamic uploaded logo if present, or falls back to the selected iconPreset emblem
 * or bundled default society icon.
 */
@Composable
fun SocietyLogoAvatar(
    logoUri: String,
    iconPreset: String = "DEFAULT",
    size: Dp = 50.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    if (logoUri.isNotBlank()) {
        AsyncImage(
            model = logoUri,
            contentDescription = "সমিতির লোগো",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    } else if (iconPreset.isNotBlank() && iconPreset != "DEFAULT") {
        val (icon, colors) = when (iconPreset) {
            "SHIELD_HANDS" -> Icons.Rounded.Security to listOf(SomitiBlueDeep, SomitiSkyBlue)
            "CRESCENT_STAR" -> Icons.Rounded.Star to listOf(SomitiBluePrimary, SomitiAmberPrimary)
            "BANK_VAULT" -> Icons.Rounded.AccountBalance to listOf(SomitiBlueDeep, SomitiBluePrimary)
            "COMMUNITY_TREE" -> Icons.Rounded.Diversity3 to listOf(SomitiSkyBlue, SomitiBluePrimary)
            else -> Icons.Rounded.AccountBalance to listOf(SomitiBlueDeep, SomitiSkyBlue)
        }
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "সমিতির লোগো",
                tint = Color.White,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    } else {
        Image(
            painter = painterResource(id = R.drawable.app_icon_astha_1795095652104),
            contentDescription = "সমিতির লোগো",
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    }
}

/**
 * Full-width society header snippet guaranteeing full non-truncated multi-line Bangla & English names.
 */
@Composable
fun SocietyBrandingHeader(
    settings: SocietySettings,
    logoSize: Dp = 50.dp,
    titleColor: Color = Color.White,
    subtitleColor: Color = Color.White.copy(alpha = 0.88f),
    showTagline: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        SocietyLogoAvatar(
            logoUri = settings.logoUri,
            iconPreset = settings.iconPreset,
            size = logoSize
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FullCompanyNameText(
                name = settings.societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" },
                style = MaterialTheme.typography.titleLarge,
                color = titleColor
            )
            if (settings.societyNameEn.isNotBlank()) {
                Text(
                    text = settings.societyNameEn,
                    style = MaterialTheme.typography.labelMedium,
                    color = subtitleColor,
                    softWrap = true
                )
            }
            if (showTagline && settings.appTaglineBn.isNotBlank()) {
                Text(
                    text = settings.appTaglineBn,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor.copy(alpha = 0.82f),
                    softWrap = true
                )
            }
        }
    }
}

/**
 * Compact 4-state live sync badge suitable for headers & top bars.
 */
@Composable
fun SyncStatusCompactChip(
    syncIndicatorState: SyncIndicatorState,
    pendingSyncCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bgColor, fgColor, label, icon) = when (syncIndicatorState) {
        SyncIndicatorState.OFFLINE -> Quadruple(
            SomitiAmberPrimary.copy(alpha = 0.24f),
            Color.White,
            if (pendingSyncCount > 0) "অফলাইন (${BengaliFormatters.formatCount(pendingSyncCount)} অপেক্ষমাণ)" else "অফলাইন",
            Icons.Rounded.CloudOff
        )
        SyncIndicatorState.SYNCING -> Quadruple(
            Color.White.copy(alpha = 0.2f),
            Color.White,
            "সিঙ্ক হচ্ছে...",
            Icons.Rounded.Sync
        )
        SyncIndicatorState.SYNC_PENDING -> Quadruple(
            SomitiAmberPrimary.copy(alpha = 0.28f),
            Color.White,
            "সিঙ্ক অপেক্ষমাণ (${BengaliFormatters.formatCount(pendingSyncCount)})",
            Icons.Rounded.CloudQueue
        )
        SyncIndicatorState.ONLINE_ALL_SYNCED -> Quadruple(
            Color.White.copy(alpha = 0.16f),
            Color.White,
            "অনলাইন • সিঙ্ক সম্পন্ন",
            Icons.Rounded.CloudDone
        )
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = modifier
            .clickable { onClick() }
            .testTag("sync_status_compact_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fgColor
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

/**
 * Three-dot overflow menu for Admin & Member TopBars and Dashboard headers.
 */
@Composable
fun ThreeDotTopBarMenu(
    isAdmin: Boolean,
    isDarkMode: Boolean,
    pendingSyncCount: Int = 0,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onToggleDarkMode: () -> Unit,
    onRefreshSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenBranding: (() -> Unit)? = null,
    onOpenSyncQueue: (() -> Unit)? = null,
    onOpenBackup: (() -> Unit)? = null,
    onOpenHelp: (() -> Unit)? = null,
    onOpenAppInfo: () -> Unit,
    onSignOut: () -> Unit,
    tag: String = "topbar_three_dot_menu"
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(tag)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "অতিরিক্ত মেনু",
                tint = tint
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(if (isAdmin) "প্রোফাইল" else "আমার প্রোফাইল") },
                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    onOpenProfile()
                }
            )
            if (isAdmin && onOpenBranding != null) {
                DropdownMenuItem(
                    text = { Text("অ্যাপ ব্র্যান্ডিং") },
                    leadingIcon = { Icon(Icons.Rounded.Brush, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        expanded = false
                        onOpenBranding()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(if (isAdmin) "সেটিংস" else "অ্যাকাউন্ট সেটিংস") },
                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    onOpenSettings()
                }
            )
            DropdownMenuItem(
                text = {
                    val suffix = if (pendingSyncCount > 0) " (${BengaliFormatters.formatCount(pendingSyncCount)})" else ""
                    Text("রিফ্রেশ$suffix")
                },
                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    onRefreshSync()
                }
            )
            DropdownMenuItem(
                text = {
                    val badge = if (pendingSyncCount > 0) " (${BengaliFormatters.formatCount(pendingSyncCount)})" else ""
                    Text("সিঙ্ক স্ট্যাটাস$badge")
                },
                leadingIcon = { Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    (onOpenSyncQueue ?: onOpenAppInfo).invoke()
                }
            )
            if (isAdmin && onOpenBackup != null) {
                DropdownMenuItem(
                    text = { Text("ব্যাকআপ") },
                    leadingIcon = { Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        expanded = false
                        onOpenBackup()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("নোটিফিকেশন") },
                leadingIcon = { Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    onOpenNotifications()
                }
            )
            DropdownMenuItem(
                text = { Text(if (isDarkMode) "লাইট মোড" else "ডার্ক মোড") },
                leadingIcon = {
                    Icon(
                        if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                onClick = {
                    expanded = false
                    onToggleDarkMode()
                }
            )
            if (onOpenHelp != null) {
                DropdownMenuItem(
                    text = { Text("সাহায্য ও সহায়তা (Help)") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        expanded = false
                        onOpenHelp()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("অ্যাপ সম্পর্কে (About)") },
                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    expanded = false
                    onOpenAppInfo()
                }
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("লগআউট", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) },
                leadingIcon = {
                    Icon(
                        Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onSignOut()
                }
            )
        }
    }
}

@Composable
fun HelpSupportDialog(
    settings: SocietySettings,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("সহায়তা ও ব্যবহার নির্দেশিকা", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "• নিচের প্যানেলটি ওপরের দিকে টানলে (Swipe Up) সকল বিভাগ ও সার্চ মেনু খুলবে।\n" +
                        "• ইন্টারনেট না থাকলেও সঞ্চয়, ঋণ বা সদস্য তথ্য দেখুন এবং পরিবর্তন করুন—সংযোগ ফিরলেই স্বয়ংক্রিয়ভাবে সিঙ্ক হবে।\n" +
                        "• লেনদেন বা পেমেন্ট সংক্রান্ত সহায়তার জন্য সমিতির অফিসে যোগাযোগ করুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider()
                if (settings.contactPhone.isNotBlank()) {
                    InfoLine("হেল্পলাইন", settings.contactPhone)
                }
                if (settings.contactEmail.isNotBlank()) {
                    InfoLine("সাপোর্ট ইমেইল", settings.contactEmail)
                }
                if (settings.address.isNotBlank()) {
                    InfoLine("কার্যালয়", settings.address)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("বুঝেছি")
            }
        }
    )
}

@Composable
fun AppInfoDialog(
    settings: SocietySettings,
    isOnline: Boolean,
    pendingSyncCount: Int,
    lastSyncedTimeLabel: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SocietyLogoAvatar(
                    logoUri = settings.logoUri,
                    iconPreset = settings.iconPreset,
                    size = 44.dp
                )
                Column {
                    FullCompanyNameText(
                        name = settings.societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = settings.societyNameEn.ifBlank { "Bondhu Mohol Astha Somiti" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (settings.appTaglineBn.isNotBlank()) {
                    Text(
                        text = settings.appTaglineBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                HorizontalDivider()
                InfoLine("সংস্করণ", "v${BuildConfig.VERSION_NAME} (Build ${BengaliFormatters.formatCount(BuildConfig.VERSION_CODE)})")
                InfoLine("সিঙ্ক অবস্থা", if (isOnline) "অনলাইন (সার্ভার সংযুক্ত)" else "অফলাইন (লোকাল Room ক্যাশ সক্রিয়)")
                InfoLine("অপেক্ষমাণ অফলাইন কাজ", "${BengaliFormatters.formatCount(pendingSyncCount)}টি")
                if (lastSyncedTimeLabel.isNotBlank()) {
                    InfoLine("সর্বশেষ সিঙ্ক", lastSyncedTimeLabel)
                }
                if (settings.contactPhone.isNotBlank()) {
                    InfoLine("হেল্পলাইন", settings.contactPhone)
                }
                if (settings.contactEmail.isNotBlank()) {
                    InfoLine("ইমেইল", settings.contactEmail)
                }
                if (settings.address.isNotBlank()) {
                    InfoLine("কার্যালয়", settings.address)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SomitiBluePrimary.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SomitiBluePrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Firebase Firestore ক্লাউড ও Room অফলাইন ডেটাবেস দ্বারা সুরক্ষিত।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("ঠিক আছে")
            }
        }
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Material 3 Refresh icon button with continuous 360-degree rotating animation while syncing.
 */
@Composable
fun AnimatedRefreshButton(
    isRefreshing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    contentDescription: String = "ডেটা রিফ্রেশ করুন",
    tag: String = "global_refresh_button"
) {
    val rotation = if (isRefreshing) {
        val infiniteTransition = rememberInfiniteTransition(label = "refresh_spin")
        val angle by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "refresh_angle"
        )
        angle
    } else {
        0f
    }

    IconButton(
        onClick = onClick,
        enabled = !isRefreshing,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = contentDescription,
            tint = if (isRefreshing) tint.copy(alpha = 0.85f) else tint,
            modifier = Modifier.rotate(rotation)
        )
    }
}

/**
 * Live Offline & Synchronization indicator banner shown automatically across dashboards & screens.
 */
@Composable
fun OfflineSyncStatusBanner(
    isOnline: Boolean,
    isRefreshing: Boolean,
    lastSyncedTimeLabel: String,
    onRetrySync: () -> Unit,
    pendingSyncCount: Int = 0,
    syncIndicatorState: SyncIndicatorState = when {
        !isOnline -> SyncIndicatorState.OFFLINE
        isRefreshing -> SyncIndicatorState.SYNCING
        pendingSyncCount > 0 -> SyncIndicatorState.SYNC_PENDING
        else -> SyncIndicatorState.ONLINE_ALL_SYNCED
    },
    onOpenSyncQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val visible = syncIndicatorState != SyncIndicatorState.ONLINE_ALL_SYNCED
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        when (syncIndicatorState) {
            SyncIndicatorState.OFFLINE -> {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_status_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = "অফলাইন",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            val pendingText = if (pendingSyncCount > 0) {
                                " • ${BengaliFormatters.formatCount(pendingSyncCount)}টি কাজ অফলাইন কিউতে"
                            } else ""
                            Text(
                                text = "অফলাইন মোড$pendingText${if (lastSyncedTimeLabel.isNotBlank()) " ($lastSyncedTimeLabel)" else ""} • সংযোগ ফিরলে স্বয়ংক্রিয় সিঙ্ক হবে",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        TextButton(
                            onClick = onOpenSyncQueue ?: onRetrySync,
                            modifier = Modifier.testTag("offline_retry_button")
                        ) {
                            Text(
                                text = if (pendingSyncCount > 0 && onOpenSyncQueue != null) "কিউ দেখুন" else "চেষ্টা করুন",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
            SyncIndicatorState.SYNCING -> {
                val infiniteTransition = rememberInfiniteTransition(label = "sync_banner_spin")
                val angle by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 900, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "sync_banner_angle"
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("syncing_status_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "সিঙ্ক হচ্ছে",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(angle)
                        )
                        Text(
                            text = "সার্ভারের সাথে তথ্য সিঙ্ক হচ্ছে...",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            SyncIndicatorState.SYNC_PENDING -> {
                Surface(
                    color = SomitiAmberPrimary.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_pending_status_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = "সিঙ্ক অপেক্ষমাণ",
                                tint = SomitiAmberPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${BengaliFormatters.formatCount(pendingSyncCount)}টি অফলাইন পরিবর্তন সিঙ্কের অপেক্ষায় রয়েছে",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row {
                            if (onOpenSyncQueue != null) {
                                TextButton(onClick = onOpenSyncQueue) {
                                    Text("কিউ")
                                }
                            }
                            TextButton(onClick = onRetrySync) {
                                Text("সিঙ্ক করুন", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            SyncIndicatorState.ONLINE_ALL_SYNCED -> Unit
        }
    }
}

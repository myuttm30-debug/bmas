package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters

enum class BottomNavPanelState {
    COLLAPSED,
    EXPANDED,
    FULL_MENU
}

data class NavMenuEntry(
    val id: String,
    val titleBn: String,
    val keywords: String,
    val category: String, // "FINANCE" | "MEMBERS" | "SYSTEM"
    val icon: ImageVector,
    val accentColor: Color = SomitiBluePrimary,
    val badgeCount: Int = 0,
    val isSelected: Boolean = false,
    val onClick: () -> Unit
)

data class CollapsedNavTab(
    val id: String,
    val titleBn: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
    val isSelected: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Real interactive 3-state Bottom Drag / Swipe Navigation Panel:
 * - COLLAPSED: sleek compact bar with visible drag handle + 4 primary tabs + All Menu button
 * - EXPANDED: swipe/drag up (~58% height) revealing role-scoped categorized Grid Menu
 * - FULL_MENU: swipe/drag up further (~92% height) with live Bengali/English Search + Category chips
 */
@Composable
fun ExpandableBottomNavPanel(
    collapsedTabs: List<CollapsedNavTab>,
    allMenuEntries: List<NavMenuEntry>,
    roleLabel: String,
    panelState: BottomNavPanelState,
    onPanelStateChange: (BottomNavPanelState) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var dragDeltaPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    BackHandler(enabled = panelState != BottomNavPanelState.COLLAPSED) {
        onPanelStateChange(BottomNavPanelState.COLLAPSED)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalHeight = maxHeight
        val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val collapsedHeight: Dp = 80.dp + navBarBottomPadding
        val expandedHeight: Dp = (totalHeight * 0.58f).coerceAtLeast(320.dp + navBarBottomPadding).coerceAtMost(totalHeight - 48.dp)
        val fullMenuHeight: Dp = (totalHeight * 0.91f).coerceAtLeast(420.dp + navBarBottomPadding).coerceAtMost(totalHeight - 16.dp)

        val baseTargetHeight = when (panelState) {
            BottomNavPanelState.COLLAPSED -> collapsedHeight
            BottomNavPanelState.EXPANDED -> expandedHeight
            BottomNavPanelState.FULL_MENU -> fullMenuHeight
        }

        val liveDragDp = with(density) { (-dragDeltaPx).toDp() }
        val targetWithDrag = (baseTargetHeight + liveDragDp).coerceIn(collapsedHeight, fullMenuHeight)

        val animatedHeight by animateDpAsState(
            targetValue = if (dragDeltaPx != 0f) targetWithDrag else baseTargetHeight,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "bottom_panel_height"
        )

        // Dim scrim when Expanded or Full Menu
        AnimatedVisibility(
            visible = panelState != BottomNavPanelState.COLLAPSED,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        onPanelStateChange(BottomNavPanelState.COLLAPSED)
                    }
            )
        }

        // Bottom Sheet Navigation Surface
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(animatedHeight)
                .testTag("expandable_bottom_nav_panel"),
            shape = RoundedCornerShape(
                topStart = if (panelState == BottomNavPanelState.COLLAPSED) 18.dp else 24.dp,
                topEnd = if (panelState == BottomNavPanelState.COLLAPSED) 18.dp else 24.dp
            ),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                // Interactive Drag Handle Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(panelState) {
                            detectVerticalDragGestures(
                                onDragStart = { dragDeltaPx = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    dragDeltaPx += dragAmount
                                },
                                onDragEnd = {
                                    val thresholdPx = with(density) { 44.dp.toPx() }
                                    when {
                                        dragDeltaPx < -thresholdPx -> {
                                            onPanelStateChange(
                                                when (panelState) {
                                                    BottomNavPanelState.COLLAPSED -> BottomNavPanelState.EXPANDED
                                                    BottomNavPanelState.EXPANDED -> BottomNavPanelState.FULL_MENU
                                                    BottomNavPanelState.FULL_MENU -> BottomNavPanelState.FULL_MENU
                                                }
                                            )
                                        }
                                        dragDeltaPx > thresholdPx -> {
                                            onPanelStateChange(
                                                when (panelState) {
                                                    BottomNavPanelState.FULL_MENU -> BottomNavPanelState.EXPANDED
                                                    BottomNavPanelState.EXPANDED -> BottomNavPanelState.COLLAPSED
                                                    BottomNavPanelState.COLLAPSED -> BottomNavPanelState.COLLAPSED
                                                }
                                            )
                                        }
                                    }
                                    dragDeltaPx = 0f
                                },
                                onDragCancel = { dragDeltaPx = 0f }
                            )
                        }
                        .padding(top = 6.dp, bottom = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.36f))
                            .clickable {
                                onPanelStateChange(
                                    when (panelState) {
                                        BottomNavPanelState.COLLAPSED -> BottomNavPanelState.EXPANDED
                                        BottomNavPanelState.EXPANDED -> BottomNavPanelState.FULL_MENU
                                        BottomNavPanelState.FULL_MENU -> BottomNavPanelState.COLLAPSED
                                    }
                                )
                            }
                            .testTag("bottom_nav_drag_handle")
                    )

                    if (panelState == BottomNavPanelState.COLLAPSED) {
                        Spacer(Modifier.height(2.dp))
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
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
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.horizontalGradient(listOf(SomitiBlueDeep, SomitiBluePrimary))
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Apps,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (panelState == BottomNavPanelState.FULL_MENU) "সকল বিভাগ ও অনুসন্ধান" else "দ্রুত নেভিগেশন মেনু",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$roleLabel • নিচে টানলে বন্ধ হবে",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (panelState == BottomNavPanelState.EXPANDED) {
                                    TextButton(
                                        onClick = { onPanelStateChange(BottomNavPanelState.FULL_MENU) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("bottom_nav_full_menu_btn")
                                    ) {
                                        Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("পূর্ণ মেনু", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    TextButton(
                                        onClick = { onPanelStateChange(BottomNavPanelState.EXPANDED) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("সংক্ষিপ্ত", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                IconButton(
                                    onClick = { onPanelStateChange(BottomNavPanelState.COLLAPSED) },
                                    modifier = Modifier.testTag("bottom_nav_collapse_btn")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "মেনু বন্ধ করুন")
                                }
                            }
                        }
                    }
                }

                // State Content
                if (panelState == BottomNavPanelState.COLLAPSED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        collapsedTabs.forEach { tab ->
                            CollapsedNavItem(
                                tab = tab,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        // All Menu / Swipe-up Trigger Tab
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPanelStateChange(BottomNavPanelState.EXPANDED) }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("bottom_nav_open_menu_tab"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "সকল মেনু",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = "মেনু",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    if (panelState == BottomNavPanelState.FULL_MENU) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SomitiSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = "বিভাগ খুঁজুন (যেমন: ঋণ, সঞ্চয়, FDR, রিপোর্ট, Settings)...",
                                tag = "bottom_nav_search_input"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "ALL" to "সকল (${BengaliFormatters.formatCount(allMenuEntries.size)})",
                                    "FINANCE" to "আর্থিক ও ব্যাংকিং",
                                    "MEMBERS" to "সদস্য ও এলাকা",
                                    "SYSTEM" to "যোগাযোগ ও সিস্টেম"
                                ).forEach { (catKey, label) ->
                                    FilterChip(
                                        selected = selectedCategory == catKey,
                                        onClick = { selectedCategory = catKey },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }

                    val filteredEntries = remember(allMenuEntries, searchQuery, selectedCategory, panelState) {
                        val q = searchQuery.trim().lowercase()
                        allMenuEntries.filter { entry ->
                            val catMatch = panelState != BottomNavPanelState.FULL_MENU ||
                                selectedCategory == "ALL" ||
                                entry.category == selectedCategory
                            val queryMatch = q.isEmpty() ||
                                entry.titleBn.lowercase().contains(q) ||
                                entry.keywords.lowercase().contains(q)
                            catMatch && queryMatch
                        }
                    }

                    if (filteredEntries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "কোনো বিভাগ খুঁজে পাওয়া যায়নি",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 84.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredEntries, key = { it.id }) { item ->
                                NavGridMenuTile(
                                    entry = item,
                                    onClick = {
                                        searchQuery = ""
                                        onPanelStateChange(BottomNavPanelState.COLLAPSED)
                                        item.onClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsedNavItem(
    tab: CollapsedNavTab,
    modifier: Modifier = Modifier
) {
    val activeColor = if (tab.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = tab.onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("collapsed_tab_${tab.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    if (tab.isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else Color.Transparent
                )
                .padding(horizontal = 10.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            BadgedBox(
                badge = {
                    if (tab.badgeCount > 0) {
                        Badge { Text(BengaliFormatters.formatCount(tab.badgeCount)) }
                    }
                }
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.titleBn,
                    tint = activeColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Text(
            text = tab.titleBn,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (tab.isSelected) FontWeight.Bold else FontWeight.Medium,
            color = activeColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NavGridMenuTile(
    entry: NavMenuEntry,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("nav_grid_item_${entry.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (entry.isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (entry.isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            BadgedBox(
                badge = {
                    if (entry.badgeCount > 0) {
                        Badge { Text(BengaliFormatters.formatCount(entry.badgeCount)) }
                    }
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (entry.isSelected) MaterialTheme.colorScheme.primary
                            else entry.accentColor.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = entry.titleBn,
                        tint = if (entry.isSelected) Color.White else entry.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = entry.titleBn,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (entry.isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (entry.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

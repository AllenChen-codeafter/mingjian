package com.dsh.musicplayer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun ArtistLibraryView(
    artists: List<ArtistSummary>,
    onSelect: (String) -> Unit,
    onCreateArtist: () -> Unit,
    onRenameArtist: (ArtistSummary) -> Unit,
    onEditArtistAlbums: (ArtistSummary) -> Unit,
    modifier: Modifier = Modifier,
    isPageActive: Boolean = true,
    onReorderArtists: ((List<String>) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var reorderEntryGeneration by rememberSaveable { mutableIntStateOf(0) }
    val enterReorderMode = {
        reorderEntryGeneration += 1
        reorderMode = true
    }
    val reorderAvailable = onReorderArtists != null && artists.size > 1
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (!reorderMode) return@rememberReorderableLazyListState
        val fromIndex = artists.indexOfFirst { it.id == from.key }
        val toIndex = artists.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            onReorderArtists?.invoke(artists.moveElement(fromIndex, toIndex).map { it.id })
        }
    }
    LaunchedEffect(isPageActive, reorderAvailable) {
        if (!isPageActive || !reorderAvailable) reorderMode = false
    }
    BackHandler(enabled = isPageActive && reorderMode) { reorderMode = false }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 76.dp),
    ) {
        item(key = "artist-actions") {
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("歌手", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        when {
                            reorderMode -> "拖动手柄排序"
                            reorderAvailable -> "长按歌手排序，右侧菜单可编辑"
                            else -> "选择查看专辑，右侧菜单可编辑"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                if (reorderAvailable) {
                    TextButton(onClick = {
                        if (reorderMode) reorderMode = false else enterReorderMode()
                    }) { Text(if (reorderMode) "完成" else "排序") }
                }
                IconButton(
                    onClick = onCreateArtist,
                    enabled = !reorderMode,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "新建歌手")
                }
            }
        }
        if (artists.isEmpty()) {
            item(key = "artist-empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(modifier = Modifier.padding(22.dp)) {
                        Text("还没有歌手", fontWeight = FontWeight.SemiBold)
                        Text(
                            "可新建歌手并关联专辑，或导入专辑后自动分组",
                            modifier = Modifier.padding(top = 5.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        itemsIndexed(artists, key = { _, artist -> artist.id }) { index, artist ->
            ReorderableItem(
                state = reorderState,
                key = artist.id,
                enabled = reorderMode,
            ) { dragging ->
                var wasDragging by remember(artist.id) { mutableStateOf(false) }
                LaunchedEffect(dragging) {
                    if (dragging && !wasDragging) {
                        FeedbackController.reorderPickup()
                    } else if (!dragging && wasDragging) {
                        FeedbackController.reorderDrop()
                    }
                    wasDragging = dragging
                }
                ArtistLibraryRow(
                    artist = artist,
                    reorderMode = reorderMode,
                    entryGeneration = reorderEntryGeneration,
                    position = index + 1,
                    dragging = dragging,
                    onSelect = { onSelect(artist.id) },
                    onLongClick = if (reorderAvailable && !reorderMode) enterReorderMode else null,
                    onRenameArtist = { onRenameArtist(artist) },
                    onEditArtistAlbums = { onEditArtistAlbums(artist) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableCollectionItemScope.ArtistLibraryRow(
    artist: ArtistSummary,
    reorderMode: Boolean,
    entryGeneration: Int,
    position: Int,
    dragging: Boolean,
    onSelect: () -> Unit,
    onRenameArtist: () -> Unit,
    onEditArtistAlbums: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    var menuExpanded by remember(artist.id) { mutableStateOf(false) }
    LaunchedEffect(reorderMode) { if (reorderMode) menuExpanded = false }
    val entranceScale = rememberReorderEntranceScale(
        reorderMode = reorderMode,
        entryGeneration = entryGeneration,
        identity = artist.id,
        position = position,
    )
    Surface(
        modifier = modifier.fillMaxWidth().height(72.dp)
            .reorderEditScale(entranceScale, dragging),
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        border = reorderEditBorder(reorderMode, dragging),
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).height(72.dp)
                    .combinedClickable(
                        onClickLabel = "查看${artist.name}的专辑",
                        onClick = { if (!reorderMode) onSelect() },
                        onLongClick = if (reorderMode) null else onLongClick,
                        onLongClickLabel = "调整歌手顺序",
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color(0xFF242A31)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        artist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "${artist.albumIds.size} 张专辑 · ${artist.trackCount} 首歌曲",
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
            if (reorderMode) {
                Box(modifier = Modifier.size(56.dp).draggableHandle(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.DragHandle,
                        contentDescription = "拖动调整歌手顺序",
                        tint = reorderEditHandleColor(dragging),
                    )
                }
            } else {
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "编辑${artist.name}")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("重命名歌手") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRenameArtist()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("编辑关联专辑") },
                            leadingIcon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditArtistAlbums()
                            },
                        )
                    }
                }
            }
        }
    }
}

package com.dsh.musicplayer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Locale
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private val ActiveAlbumRowColor = Color(0xFF20291B)

private data class UnifiedAlbumTrack(
    val title: String,
    val subtitle: String,
    val playlistKey: String,
    val trailing: String? = null,
)

private data class UnifiedAlbum(
    val id: String,
    val sourceId: String,
    val title: String,
    val artist: String,
    val coverUri: String?,
    val tracks: List<UnifiedAlbumTrack>,
    val artistNames: Set<String>,
    val localIndexes: List<Int>?,
    val folderName: String? = null,
    val starred: Boolean = false,
    val sortOrder: Int? = null,
)

@Composable
internal fun UnifiedAlbumsView(
    tracks: List<TrackItem>,
    cueAlbums: List<CueAlbum>,
    albumCustomizations: Map<String, AlbumCustomization>,
    folderAlbumTitles: Map<String, String> = emptyMap(),
    preparingAlbumIds: Set<String> = emptySet(),
    preparingProgress: Map<String, Int> = emptyMap(),
    onRenameAlbum: (String, String) -> Boolean,
    onToggleAlbumStarred: (String) -> Unit,
    onReorderAlbums: (List<String>) -> Unit,
    playlistKeys: Set<String>,
    onAddToPlaylist: (String) -> Unit,
    currentLocalIndex: Int,
    activeCueAlbumId: String?,
    activeCueTrackIndex: Int,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onPlayLocal: (Int) -> Unit,
    onPlayCue: (String, Int) -> Unit,
    onDeleteLocal: (String) -> Unit,
    onDeleteCue: (String) -> Unit,
    onDetailChange: (Boolean) -> Unit = {},
    isPageActive: Boolean = true,
    artistName: String? = null,
    artistAlbumIds: Set<String>? = null,
    onBackToArtists: () -> Unit = {},
    onRenameArtist: () -> Unit = {},
    onEditArtistAlbums: () -> Unit = {},
    onRemoveArtistAlbum: (String) -> Unit = {},
) {
    val albums = remember(
        tracks,
        cueAlbums,
        albumCustomizations,
        folderAlbumTitles,
        artistName,
        artistAlbumIds,
    ) {
        MingJianPerf.measure("album_view_build", tracks.size) {
        val local = groupAlbums(tracks).map { entry ->
            val albumTracks = entry.indexes.map { tracks[it] }
            val multipleArtists = albumTracks.map { it.artist }.distinct().size > 1
            val albumArtistNames = localAlbumArtistNames(albumTracks)
            UnifiedAlbum(
                id = "local:${entry.id}",
                sourceId = entry.id,
                title = entry.name,
                artist = if (multipleArtists) albumArtistNames.joinToString(" / ") else entry.artist,
                coverUri = entry.artworkUri,
                tracks = albumTracks.map { track ->
                    UnifiedAlbumTrack(
                        title = track.title,
                        subtitle = if (multipleArtists) track.artist else "",
                        playlistKey = localPlaylistKey(track.uri),
                    )
                },
                artistNames = albumArtistNames,
                localIndexes = entry.indexes,
                folderName = folderAlbumTitles[entry.id.removePrefix("directory:")],
            )
        }
        val cue = cueAlbums.map { album ->
            val albumArtistNames = cueAlbumArtistNames(album)
            UnifiedAlbum(
                id = "cue:${album.id}",
                sourceId = album.id,
                title = album.title,
                artist = if (albumArtistNames.size > 1) albumArtistNames.joinToString(" / ") else album.artist,
                coverUri = album.coverUri,
                tracks = album.tracks.map { track ->
                    UnifiedAlbumTrack(
                        title = track.title,
                        subtitle = track.performer.takeIf { it.isNotBlank() && it != album.artist }.orEmpty(),
                        playlistKey = cuePlaylistKey(album.id, track.number),
                        trailing = formatAlbumTimestamp(track.startMs),
                    )
                },
                artistNames = albumArtistNames,
                localIndexes = null,
                folderName = folderAlbumTitles[album.directoryUri],
            )
        }
        (local + cue).map { album ->
            val customization = albumCustomizations[album.id]
            album.copy(
                title = album.folderName?.trim()?.takeIf { it.isNotBlank() }
                    ?: customization?.title?.takeIf { it.isNotBlank() }
                    ?: album.title,
                starred = customization?.starred == true,
                sortOrder = customization?.sortOrder,
            )
        }.sortedWith(
            compareByDescending<UnifiedAlbum> { it.starred }
                .thenBy { it.sortOrder ?: Int.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.getDefault()) }
                .thenBy { it.id },
        ).filter { album ->
            when {
                artistAlbumIds != null -> album.id in artistAlbumIds
                artistName == null -> true
                else -> artistName in album.artistNames
            }
        }
        }
    }
    val listState = rememberLazyListState()
    var autoScrolledPreparingIds by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(preparingAlbumIds, albums.map { it.id }) {
        val visiblePreparing = preparingAlbumIds.filter { id -> albums.any { it.id == id } }
        autoScrolledPreparingIds = autoScrolledPreparingIds.intersect(visiblePreparing)
        val targetId = visiblePreparing.firstOrNull { it !in autoScrolledPreparingIds } ?: return@LaunchedEffect
        val index = albums.indexOfFirst { it.id == targetId }
        if (index < 0) return@LaunchedEffect
        val headerCount = (if (artistName != null) 1 else 0) +
            (if (artistName == null && albums.size > 1) 1 else 0)
        listState.animateScrollToItem(headerCount + index)
        autoScrolledPreparingIds = autoScrolledPreparingIds + targetId
    }
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var reorderEntryGeneration by rememberSaveable { mutableIntStateOf(0) }
    var draggingAlbumId by remember { mutableStateOf<String?>(null) }
    val enterReorderMode = {
        reorderEntryGeneration += 1
        reorderMode = true
    }
    val reorderAvailable = artistName == null && albums.size > 1 && preparingAlbumIds.isEmpty()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (!reorderMode || artistName != null) return@rememberReorderableLazyListState
        val fromIndex = albums.indexOfFirst { it.id == from.key }
        val toIndex = albums.indexOfFirst { it.id == to.key }
        if (fromIndex < 0 || toIndex < 0) return@rememberReorderableLazyListState
        val ordered = albums.moveElementWithinGroup(fromIndex, toIndex) { left, right ->
            left.starred == right.starred
        }
        onReorderAlbums(ordered.map { it.id })
    }
    val artistFilterKey = artistAlbumIds ?: artistName
    var expandedAlbumIds by remember(artistFilterKey) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(albums.map { it.id }) {
        expandedAlbumIds = expandedAlbumIds.intersect(albums.mapTo(linkedSetOf()) { it.id })
    }
    var selectedAlbumId by rememberSaveable(artistFilterKey) { mutableStateOf<String?>(null) }
    val selectedAlbum = albums.firstOrNull { it.id == selectedAlbumId }
    val canEnterReorder = reorderAvailable && expandedAlbumIds.isEmpty() && selectedAlbum == null
    val draggingAlbumStarred = albums.firstOrNull { it.id == draggingAlbumId }?.starred
    LaunchedEffect(isPageActive, reorderAvailable, canEnterReorder) {
        if (!isPageActive || !reorderAvailable || !canEnterReorder) {
            reorderMode = false
            draggingAlbumId = null
        }
    }
    BackHandler(enabled = isPageActive && reorderMode && selectedAlbum == null) { reorderMode = false }
    LaunchedEffect(reorderState.isAnyItemDragging) {
        if (!reorderState.isAnyItemDragging) draggingAlbumId = null
    }
    LaunchedEffect(selectedAlbum != null) {
        onDetailChange(selectedAlbum != null)
    }

    LaunchedEffect(albums, selectedAlbumId) {
        if (selectedAlbumId != null && selectedAlbum == null) {
            selectedAlbumId = null
        }
    }
    BackHandler(enabled = selectedAlbum != null) {
        selectedAlbumId = null
    }
    BackHandler(enabled = selectedAlbum == null && artistName != null) {
        onBackToArtists()
    }

    if (selectedAlbum != null) {
        val localIndexes = selectedAlbum.localIndexes
        val active = selectedAlbum.isActive(currentLocalIndex, activeCueAlbumId)
        val activeTrackPosition = selectedAlbum.activeTrackPosition(
            currentLocalIndex = currentLocalIndex,
            activeCueAlbumId = activeCueAlbumId,
            activeCueTrackIndex = activeCueTrackIndex,
        )
        UnifiedAlbumDetail(
            album = selectedAlbum,
            active = active,
            activeTrackPosition = activeTrackPosition,
            isPlaying = isPlaying && active,
            onBack = { selectedAlbumId = null },
            onRename = { newName -> onRenameAlbum(selectedAlbum.id, newName) },
            onToggleStar = { onToggleAlbumStarred(selectedAlbum.id) },
            onTogglePlay = onTogglePlay,
            playlistKeys = playlistKeys,
            onAddToPlaylist = onAddToPlaylist,
            onPlayTrack = { trackIndex ->
                if (localIndexes == null) {
                    onPlayCue(selectedAlbum.sourceId, trackIndex)
                } else {
                    localIndexes.getOrNull(trackIndex)?.let(onPlayLocal)
                }
            },
        )
        return
    }

    if (albums.isEmpty()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (artistName != null) {
                ArtistAlbumsHeader(
                    artistName = artistName,
                    onBack = onBackToArtists,
                    onRenameArtist = onRenameArtist,
                    onEditArtistAlbums = onEditArtistAlbums,
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(modifier = Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (artistName == null) "还没有专辑" else "该歌手下没有专辑", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (artistName == null) "通过“选择专辑文件夹”导入" else "点击右上角“关联专辑”进行勾选",
                        modifier = Modifier.padding(top = 5.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 76.dp),
    ) {
        if (artistName != null) {
            item(key = "artist-albums-header") {
                ArtistAlbumsHeader(
                    artistName = artistName,
                    onBack = onBackToArtists,
                    onRenameArtist = onRenameArtist,
                    onEditArtistAlbums = onEditArtistAlbums,
                )
            }
        }
        if (artistName == null && albums.size > 1) {
            item(key = "album-reorder-hint") {
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (reorderMode) "拖动排序 · 星标组内调整" else "长按专辑排序 · 星标始终在前",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    TextButton(
                        onClick = { if (reorderMode) reorderMode = false else enterReorderMode() },
                        enabled = reorderMode || canEnterReorder,
                    ) { Text(if (reorderMode) "完成" else "调整顺序") }
                }
            }
        }
        itemsIndexed(albums, key = { _, album -> album.id }) { index, album ->
            val active = album.isActive(currentLocalIndex, activeCueAlbumId)
            val removingArtistLink = artistName != null
            var showDeleteConfirmation by rememberSaveable(album.id) { mutableStateOf(false) }
            ReorderableItem(
                state = reorderState,
                key = album.id,
                enabled = reorderMode && artistName == null &&
                    (draggingAlbumStarred == null || draggingAlbumStarred == album.starred),
            ) { dragging ->
                LaunchedEffect(dragging, album.id) {
                    if (dragging) {
                        draggingAlbumId = album.id
                        FeedbackController.reorderPickup()
                    } else if (draggingAlbumId == album.id) {
                        draggingAlbumId = null
                        FeedbackController.reorderDrop()
                    }
                }
                Column {
                    Box {
                UnifiedAlbumRow(
                    album = album,
                    active = active,
                    isPlaying = isPlaying && active,
                    preparing = album.id in preparingAlbumIds,
                    progress = preparingProgress[album.id],
                    removingArtistLink = removingArtistLink,
                    reorderMode = reorderMode,
                    entryGeneration = reorderEntryGeneration,
                    position = index + 1,
                    dragging = dragging,
                    onLongClick = if (canEnterReorder && !reorderMode) enterReorderMode else null,
                    onOpen = { selectedAlbumId = album.id },
                    onToggleStar = { onToggleAlbumStarred(album.id) },
                    onRequestDelete = {
                        expandedAlbumIds = expandedAlbumIds + album.id
                        showDeleteConfirmation = true
                    },
                    onMenuExpandedChange = { expanded ->
                        expandedAlbumIds = if (expanded) {
                            expandedAlbumIds + album.id
                        } else if (!showDeleteConfirmation) {
                            expandedAlbumIds - album.id
                        } else {
                            expandedAlbumIds
                        }
                    },
                )
                if (showDeleteConfirmation) {
                    AlertDialog(
                        onDismissRequest = {
                            showDeleteConfirmation = false
                            expandedAlbumIds = expandedAlbumIds - album.id
                        },
                        title = {
                            Text(if (removingArtistLink) {
                                "取消“${artistName}”与“${album.title}”的关联？"
                            } else {
                                "删除专辑“${album.title}”？"
                            })
                        },
                        text = {
                            Text(if (removingArtistLink) {
                                "只移除这位歌手与专辑的关联。专辑和歌曲仍保留在专辑库，不删除任何原文件。"
                            } else {
                                "只删除专辑和歌曲记录，不删除手机中的音频、CUE 或封面原文件。"
                            })
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showDeleteConfirmation = false
                                expandedAlbumIds = expandedAlbumIds - album.id
                                if (removingArtistLink) {
                                    onRemoveArtistAlbum(album.id)
                                } else if (album.localIndexes == null) {
                                    onDeleteCue(album.sourceId)
                                } else {
                                    onDeleteLocal(album.sourceId)
                                }
                            }) {
                                Text(
                                    if (removingArtistLink) "确认取消关联" else "确认删除",
                                    color = if (removingArtistLink) Color.Unspecified else MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showDeleteConfirmation = false
                                expandedAlbumIds = expandedAlbumIds - album.id
                            }) { Text("取消") }
                        },
                    )
                }
            }
            if (index < albums.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                )
            }
                }
            }
        }
    }
}

@Composable
private fun ArtistAlbumsHeader(
    artistName: String,
    onBack: () -> Unit,
    onRenameArtist: () -> Unit,
    onEditArtistAlbums: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回歌手列表")
        }
        Column(modifier = Modifier.padding(start = 4.dp).weight(1f)) {
            Text(
                artistName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "歌手专辑 · 可编辑名称与关联",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        IconButton(onClick = onRenameArtist, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Edit, contentDescription = "重命名歌手")
        }
        IconButton(onClick = onEditArtistAlbums, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.LibraryMusic, contentDescription = "编辑关联专辑")
        }
    }
}

private fun UnifiedAlbum.isActive(currentLocalIndex: Int, activeCueAlbumId: String?): Boolean {
    val indexes = localIndexes
    return if (indexes == null) sourceId == activeCueAlbumId else currentLocalIndex in indexes
}

private fun UnifiedAlbum.activeTrackPosition(
    currentLocalIndex: Int,
    activeCueAlbumId: String?,
    activeCueTrackIndex: Int,
): Int {
    if (!isActive(currentLocalIndex, activeCueAlbumId)) return -1
    val indexes = localIndexes
    return if (indexes == null) activeCueTrackIndex else indexes.indexOf(currentLocalIndex)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverProgressBorder(progress: Int?, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "coverProgress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "coverProgressPhase",
    )
    val trackColor = Color.Black.copy(alpha = 0.28f)
    val progressColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val strokeWidth = 3.dp.toPx()
        val inset = strokeWidth / 2f + 1.dp.toPx()
        val rect = Rect(
            left = inset,
            top = inset,
            right = size.width - inset,
            bottom = size.height - inset,
        )
        val radius = 8.dp.toPx()
        val path = Path().apply {
            moveTo(rect.left + radius, rect.top)
            lineTo(rect.right - radius, rect.top)
            arcTo(Rect(rect.right - radius * 2, rect.top, rect.right, rect.top + radius * 2), -90f, 90f, false)
            lineTo(rect.right, rect.bottom - radius)
            arcTo(Rect(rect.right - radius * 2, rect.bottom - radius * 2, rect.right, rect.bottom), 0f, 90f, false)
            lineTo(rect.left + radius, rect.bottom)
            arcTo(Rect(rect.left, rect.bottom - radius * 2, rect.left + radius * 2, rect.bottom), 90f, 90f, false)
            lineTo(rect.left, rect.top + radius)
            arcTo(Rect(rect.left, rect.top, rect.left + radius * 2, rect.top + radius * 2), 180f, 90f, false)
            close()
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val length = measure.length
        drawPath(path, trackColor, style = Stroke(strokeWidth))
        if (length <= 0f) return@Canvas
        fun segment(start: Float, end: Float) {
            if (end <= start) return
            val part = Path()
            measure.getSegment(start, end, part, true)
            drawPath(
                part,
                progressColor,
                style = Stroke(strokeWidth, cap = StrokeCap.Round),
            )
        }
        if (progress != null) {
            segment(0f, length * (progress.coerceIn(0, 100) / 100f))
        } else {
            val segmentLength = length * 0.22f
            val start = length * phase
            val end = start + segmentLength
            segment(start, minOf(end, length))
            if (end > length) segment(0f, end - length)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableCollectionItemScope.UnifiedAlbumRow(
    album: UnifiedAlbum,
    active: Boolean,
    isPlaying: Boolean,
    removingArtistLink: Boolean,
    onOpen: () -> Unit,
    onToggleStar: () -> Unit,
    onRequestDelete: () -> Unit,
    onMenuExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reorderMode: Boolean = false,
    entryGeneration: Int = 0,
    position: Int = 1,
    dragging: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    preparing: Boolean = false,
    progress: Int? = null,
) {
    var menuExpanded by remember(album.id) { mutableStateOf(false) }
    LaunchedEffect(reorderMode) {
        if (reorderMode) {
            menuExpanded = false
            onMenuExpandedChange(false)
        }
    }
    val entranceScale = rememberReorderEntranceScale(
        reorderMode = reorderMode,
        entryGeneration = entryGeneration,
        identity = album.id,
        position = position,
    )
    Surface(
        modifier = Modifier.fillMaxWidth().then(modifier).height(76.dp)
            .reorderEditScale(entranceScale, dragging),
        shape = RoundedCornerShape(12.dp),
        color = if (active) ActiveAlbumRowColor else Color.Transparent,
        border = reorderEditBorder(reorderMode, dragging),
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(76.dp).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).height(76.dp)
                    .combinedClickable(
                        enabled = !reorderMode && !preparing,
                        onClickLabel = "打开专辑详情",
                        onClick = { if (!reorderMode) onOpen() },
                        onLongClick = if (reorderMode) null else onLongClick,
                        onLongClickLabel = "调整专辑顺序",
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    UnifiedAlbumCover(album = album, size = 56.dp, placeholderSize = 28.dp)
                    if (preparing) {
                        CoverProgressBorder(
                            progress = progress,
                            modifier = Modifier.matchParentSize(),
                        )
                        if (progress != null) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        Color.Black.copy(alpha = 0.55f),
                                        RoundedCornerShape(6.dp),
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    "$progress%",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
                Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        album.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                    )
                    Row(
                        modifier = Modifier.padding(top = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (active) {
                            PlayingEqualizer(
                                isPlaying = isPlaying,
                                modifier = Modifier.size(16.dp).semantics {
                                    contentDescription = if (isPlaying) "正在播放" else "已暂停"
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            "${album.artist.ifBlank { "未知艺术家" }} · ${album.tracks.size} 首",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            if (reorderMode) {
                Box(modifier = Modifier.size(56.dp).draggableHandle(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.DragHandle,
                        contentDescription = "拖动调整专辑顺序",
                        tint = reorderEditHandleColor(dragging),
                    )
                }
            } else {
                Box {
                    IconButton(
                        onClick = {
                            menuExpanded = true
                            onMenuExpandedChange(true)
                        },
                        enabled = !preparing,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "专辑更多操作")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = {
                            menuExpanded = false
                            onMenuExpandedChange(false)
                        },
                    ) {
                        DropdownMenuItem(
                            text = { Text("专辑详情与重命名") },
                            leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMenuExpandedChange(false)
                                onOpen()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (album.starred) "取消星标" else "添加星标") },
                            leadingIcon = {
                                Icon(if (album.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onMenuExpandedChange(false)
                                onToggleStar()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (removingArtistLink) "取消关联" else "删除记录",
                                    color = if (removingArtistLink) Color.Unspecified else MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (removingArtistLink) Icons.Rounded.LinkOff else Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = if (removingArtistLink) Color.Unspecified else MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onMenuExpandedChange(false)
                                onRequestDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedAlbumDetail(
    album: UnifiedAlbum,
    active: Boolean,
    activeTrackPosition: Int,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onRename: (String) -> Boolean,
    onToggleStar: () -> Unit,
    onTogglePlay: () -> Unit,
    playlistKeys: Set<String>,
    onAddToPlaylist: (String) -> Unit,
    onPlayTrack: (Int) -> Unit,
) {
    var showRenameDialog by rememberSaveable(album.id) { mutableStateOf(false) }
    var renameText by rememberSaveable(album.id) { mutableStateOf(album.title) }
    var renameRejected by rememberSaveable(album.id) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回专辑库")
            }
            Text(
                "专辑",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            )
            IconButton(onClick = onToggleStar, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (album.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (album.starred) "取消星标" else "添加星标",
                    tint = if (album.starred) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = {
                    renameText = album.title
                    renameRejected = false
                    showRenameDialog = true
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "修改专辑名字")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 76.dp),
        ) {
        item {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnifiedAlbumCover(album = album, size = 96.dp, placeholderSize = 42.dp)
            Column(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                Text(
                    album.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    album.artist.ifBlank { "未知艺术家" },
                    modifier = Modifier.padding(top = 7.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                Text(
                    "${album.tracks.size} 首",
                    modifier = Modifier.padding(top = 5.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }
        }

        item {
        Button(
            onClick = {
                if (active) onTogglePlay() else onPlayTrack(0)
            },
            enabled = album.tracks.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(
                if (active && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(if (active && isPlaying) "暂停" else "播放", fontSize = 14.sp)
        }
        }
        item {
            Spacer(Modifier.height(18.dp))
        }

        item {
        Text(
            "${album.tracks.size} 首歌曲",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        }
            itemsIndexed(album.tracks) { index, track ->
                val current = index == activeTrackPosition
                UnifiedAlbumTrackRow(
                    index = index,
                    track = track,
                    current = current,
                    isPlaying = current && isPlaying,
                    inPlaylist = track.playlistKey in playlistKeys,
                    onAddToPlaylist = { onAddToPlaylist(track.playlistKey) },
                    onClick = { if (current) onTogglePlay() else onPlayTrack(index) },
                )
                if (index < album.tracks.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 42.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("修改专辑名字") },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = {
                            renameText = it
                            renameRejected = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("专辑名") },
                        singleLine = true,
                        isError = renameRejected,
                    )
                    if (renameRejected) {
                        Text(
                            "名字不能为空，且不超过 80 字",
                            modifier = Modifier.padding(top = 6.dp),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onRename(renameText)) {
                            showRenameDialog = false
                        } else {
                            renameRejected = true
                        }
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun UnifiedAlbumTrackRow(
    index: Int,
    track: UnifiedAlbumTrack,
    current: Boolean,
    isPlaying: Boolean,
    inPlaylist: Boolean,
    onAddToPlaylist: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (current) ActiveAlbumRowColor else Color.Transparent)
            .clickable(
                onClickLabel = if (current) {
                    if (isPlaying) "暂停当前歌曲" else "继续播放当前歌曲"
                } else {
                    "播放歌曲"
                },
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
            if (current) {
                PlayingEqualizer(
                    isPlaying = isPlaying,
                    modifier = Modifier
                        .size(18.dp)
                        .semantics {
                            contentDescription = if (isPlaying) "正在播放" else "已暂停"
                        },
                )
            } else {
                Text(
                    "%02d".format(index + 1),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
            )
            if (track.subtitle.isNotBlank()) {
                Text(
                    track.subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (current) {
            Text(
                if (isPlaying) "正在播放" else "已暂停",
                modifier = Modifier.padding(start = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        } else {
            track.trailing?.let {
                Text(
                    it,
                    modifier = Modifier.padding(start = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        IconButton(
            onClick = onAddToPlaylist,
            enabled = !inPlaylist,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                if (inPlaylist) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = if (inPlaylist) "已在播放列表" else "加入播放列表",
                tint = if (inPlaylist) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UnifiedAlbumCover(
    album: UnifiedAlbum,
    size: Dp,
    placeholderSize: Dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF242A31)),
        contentAlignment = Alignment.Center,
    ) {
        if (album.coverUri != null) {
            AsyncImage(
                model = album.coverUri,
                contentDescription = "${album.title}封面",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Rounded.Album,
                contentDescription = null,
                modifier = Modifier.size(placeholderSize),
            )
        }
    }
}

private fun formatAlbumTimestamp(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000
    return String.format(
        Locale.getDefault(),
        "%02d:%02d",
        (totalSeconds % 3600) / 60,
        totalSeconds % 60,
    )
}

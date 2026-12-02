package com.dsh.musicplayer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.net.URI
import java.util.Locale
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicApp(
    viewModel: MusicViewModel,
    onAddMusic: () -> Unit,
    onAddCueAlbum: () -> Unit,
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val cueAlbums by viewModel.cueAlbums.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val savedStations by viewModel.savedStations.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val radioSearching by viewModel.radioSearching.collectAsStateWithLifecycle()
    val radioError by viewModel.radioError.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by viewModel.isBuffering.collectAsStateWithLifecycle()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val currentRadioUrl by viewModel.currentRadioUrl.collectAsStateWithLifecycle()
    val position by viewModel.position.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val isLive by viewModel.isLive.collectAsStateWithLifecycle()
    val playbackMode by viewModel.playbackMode.collectAsStateWithLifecycle()
    val playbackError by viewModel.playbackError.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var radioView by rememberSaveable { mutableIntStateOf(if (savedStations.isEmpty()) 0 else 1) }
    var radioQuery by rememberSaveable { mutableStateOf("") }
    var manualRadioVisible by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(selectedTab, radioView, radioQuery) {
        if (selectedTab == 2 && radioView == 0) {
            delay(600)
            viewModel.searchRadio(radioQuery)
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("导入音乐") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showImportDialog = false
                            onAddMusic()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text("选择音频文件", fontWeight = FontWeight.Bold)
                            Text("MP3 / WAV / FLAC 等，支持多选", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showImportDialog = false
                            onAddCueAlbum()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text("选择 CUE 专辑文件夹", fontWeight = FontWeight.Bold)
                            Text("自动读取同目录 WAV 和封面", fontSize = 12.sp)
                        }
                    }
                    Text(
                        "看不到文件时，请在系统选择器侧栏进入“内部存储”。Android/data、Android/obb 和其他应用私有目录无法读取。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("取消") }
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空本地播放列表？") },
            text = { Text("只清除鸣涧中的歌曲和 CUE 专辑记录，不删除手机原文件，保留网络电台。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearLibrary()
                    showClearDialog = false
                    selectedTab = 0
                }) { Text("清空全部", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
            AppHeader()
            Button(
                onClick = { showImportDialog = true },
                enabled = !importing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (importing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                }
                Spacer(Modifier.width(8.dp))
                Text(if (importing) "正在导入…" else "导入音乐", fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("文件 / 文件夹", fontSize = 12.sp)
            }
            Text(
                "仅在本机读取；CUE 导入后请到“专辑库”查看",
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )

            if (playbackError != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            playbackError.orEmpty(),
                            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                        )
                        IconButton(onClick = viewModel::clearError) {
                            Icon(Icons.Rounded.Close, contentDescription = "关闭错误提示")
                        }
                    }
                }
            }

            PlayerCard(
                nowPlaying = nowPlaying,
                isPlaying = isPlaying,
                position = position,
                duration = duration,
                isLive = isLive,
                playbackMode = playbackMode,
                onTogglePlay = viewModel::togglePlay,
                onPrevious = viewModel::previous,
                onNext = viewModel::next,
                onSeek = viewModel::seekTo,
                onMode = viewModel::setPlaybackMode,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "音乐库",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (tracks.isNotEmpty() || cueAlbums.isNotEmpty()) {
                    TextButton(onClick = { showClearDialog = true }) {
                        Text("清空全部", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                divider = {},
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("播放列表 ${tracks.size}", fontSize = 12.sp, maxLines = 1) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("专辑库", fontSize = 12.sp) },
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("网络电台 ${savedStations.size}", fontSize = 12.sp, maxLines = 1) },
                )
            }
            Spacer(Modifier.height(14.dp))

            when (selectedTab) {
                0 -> PlaylistView(
                    tracks = tracks,
                    currentIndex = currentIndex,
                    playbackMode = playbackMode,
                    onPlay = viewModel::playTrack,
                    onDelete = viewModel::removeTrack,
                )
                1 -> AlbumsView(
                    tracks = tracks,
                    cueAlbums = cueAlbums,
                    onPlay = viewModel::playTrack,
                    onPlayAlbumTrack = viewModel::playAlbumTrack,
                    onDeleteAlbum = viewModel::removeAlbum,
                )
                else -> RadioView(
                    view = radioView,
                    onView = { radioView = it },
                    query = radioQuery,
                    onQuery = { radioQuery = it },
                    searching = radioSearching,
                    error = radioError,
                    results = searchResults,
                    saved = savedStations,
                    currentRadioUrl = currentRadioUrl,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    onTogglePlay = viewModel::togglePlay,
                    onPlay = viewModel::playRadio,
                    onSave = viewModel::saveRadio,
                    onDelete = viewModel::removeRadio,
                    manualVisible = manualRadioVisible,
                    onManualVisibleChange = { manualRadioVisible = it },
                    modifier = Modifier.fillMaxWidth().height(560.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AppHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                modifier = Modifier.padding(8.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            "鸣涧",
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.weight(1f))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Text(
                "本地音乐 · 网络电台",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerCard(
    nowPlaying: NowPlaying?,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    isLive: Boolean,
    playbackMode: Int,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onMode: (Int) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 84.dp, height = 92.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF7465D2), Color(0xFF423875)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (nowPlaying?.artworkUri != null) {
                        AsyncImage(
                            model = nowPlaying?.artworkUri,
                            contentDescription = "当前专辑封面",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(42.dp),
                            tint = Color(0xFFF1EDFF),
                        )
                    }
                }
                Column(modifier = Modifier.padding(start = 18.dp).weight(1f)) {
                    Text(
                        if (nowPlaying?.isRadio == true) "网络电台 · LIVE" else "当前曲目",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        nowPlaying?.title ?: "还没有音乐",
                        modifier = Modifier.padding(top = 7.dp, bottom = 5.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        nowPlaying?.subtitle ?: "从本地选择几首喜欢的歌吧",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val sliderValue = if (duration > 0) {
                (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            Slider(
                value = sliderValue,
                onValueChange = { onSeek((it * duration).toLong()) },
                enabled = !isLive && duration > 0,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (isLive) "LIVE" else formatTime(position),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (isLive) "直播" else formatTime(duration),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onPrevious,
                    enabled = nowPlaying != null,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首")
                }
                FilledIconButton(
                    onClick = onTogglePlay,
                    enabled = nowPlaying != null,
                    modifier = Modifier.padding(horizontal = 26.dp).size(62.dp),
                    shape = CircleShape,
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(30.dp),
                    )
                }
                FilledTonalIconButton(
                    onClick = onNext,
                    enabled = nowPlaying != null,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一首")
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            ) {
                val icons = listOf(Icons.Rounded.Repeat, Icons.Rounded.RepeatOne, Icons.Rounded.Shuffle)
                val labels = listOf("列表循环", "单曲循环", "随机播放")
                icons.forEachIndexed { index, icon ->
                    SegmentedButton(
                        selected = playbackMode == index,
                        onClick = { onMode(index) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = icons.size),
                        icon = {},
                    ) {
                        Icon(icon, contentDescription = labels[index], modifier = Modifier.size(21.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaylistView(
    tracks: List<TrackItem>,
    currentIndex: Int,
    playbackMode: Int,
    onPlay: (Int) -> Unit,
    onDelete: (Int) -> Unit,
) = FilteredPlaylistView(
    entries = playlistEntries(tracks),
    currentIndex = currentIndex,
    playbackMode = playbackMode,
    onPlay = { key ->
        tracks.indexOfFirst { localPlaylistKey(it.uri) == key }
            .takeIf { it >= 0 }?.let(onPlay)
    },
    onDelete = { key ->
        tracks.indexOfFirst { localPlaylistKey(it.uri) == key }
            .takeIf { it >= 0 }?.let(onDelete)
    },
    modifier = Modifier.fillMaxWidth().height(560.dp),
)

@Composable
internal fun PlaylistBar(
    playlists: List<Playlist>,
    activePlaylistId: String,
    onSelect: (String) -> Unit,
    onCreate: (String) -> Boolean,
    onRename: (String, String) -> Boolean,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var renameTargetId by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val active = playlists.firstOrNull { it.id == activePlaylistId }
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Text(
                active?.name ?: "播放列表",
                modifier = Modifier.fillMaxWidth().clickable { menuExpanded = true }
                    .padding(vertical = 10.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                playlists.forEach { playlist ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                playlist.name,
                                fontWeight = if (playlist.id == activePlaylistId) FontWeight.SemiBold
                                else FontWeight.Normal,
                                color = if (playlist.id == activePlaylistId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onSelect(playlist.id)
                        },
                    )
                }
                if (active != null) {
                    DropdownMenuItem(
                        text = { Text("重命名当前播放列表") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            newName = active.name
                            error = null
                            renameTargetId = active.id
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("新建播放列表") },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        newName = ""
                        error = null
                        showCreate = true
                    },
                )
            }
        }
    }
    if (showCreate || renameTargetId != null) {
        val renaming = renameTargetId != null
        AlertDialog(
            onDismissRequest = {
                showCreate = false
                renameTargetId = null
            },
            title = { Text(if (renaming) "重命名播放列表" else "新建播放列表") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("播放列表名称") },
                        placeholder = { Text("例如：通勤、睡前") },
                        singleLine = true,
                        isError = error != null,
                    )
                    error?.let {
                        Text(
                            it,
                            modifier = Modifier.padding(top = 6.dp),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val valid = sanitizePlaylistName(newName)
                    val target = renameTargetId
                    if (valid == null) {
                        error = "请输入 1–40 个字符"
                    } else if (target != null) {
                        if (onRename(target, valid)) {
                            renameTargetId = null
                        } else {
                            error = "播放列表名称已存在"
                        }
                    } else if (onCreate(valid)) {
                        showCreate = false
                    } else {
                        error = "播放列表名称已存在或数量已达上限"
                    }
                }) { Text(if (renaming) "保存" else "创建并打开") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreate = false
                    renameTargetId = null
                }) { Text("取消") }
            },
        )
    }
}

@Composable
internal fun FilteredPlaylistView(
    entries: List<PlaylistEntry>,
    currentIndex: Int,
    modifier: Modifier = Modifier,
    currentKey: String? = null,
    isPlaying: Boolean = false,
    onTogglePlay: () -> Unit = {},
    playbackMode: Int,
    onPlay: (String) -> Unit,
    onDelete: (String) -> Unit,
    isPageActive: Boolean = true,
    onMove: ((String, String) -> Unit)? = null,
) {
    val modeLabel = when (playbackMode) {
        0 -> "列表循环"
        1 -> "单曲循环"
        2 -> "随机播放"
        else -> "循环关闭"
    }
    val listState = rememberLazyListState()
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var reorderEntryGeneration by remember { mutableIntStateOf(0) }
    val enterReorderMode = {
        reorderEntryGeneration += 1
        reorderMode = true
    }
    val reorderAvailable = onMove != null && entries.size > 1
    val canEnterReorder = reorderAvailable
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (reorderMode) onMove?.invoke(from.key as String, to.key as String)
    }
    LaunchedEffect(reorderAvailable, isPageActive) {
        if (!reorderAvailable || !isPageActive) reorderMode = false
    }
    BackHandler(enabled = isPageActive && reorderMode) { reorderMode = false }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (entries.isEmpty()) {
                    "等待添加音乐"
                } else {
                    "${entries.size} 首 · $modeLabel" + when {
                        reorderMode -> " · 拖动排序"
                        reorderAvailable -> " · 长按歌曲排序"
                        else -> ""
                    }
                },
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            if (reorderAvailable) {
                TextButton(
                    onClick = { if (reorderMode) reorderMode = false else enterReorderMode() },
                    enabled = reorderMode || canEnterReorder,
                ) { Text(if (reorderMode) "完成" else "调整顺序") }
            }
        }
        if (entries.isEmpty()) {
            EmptyState("还没有歌曲", "导入音频，或在专辑详情中把歌曲加入播放列表")
            return@Column
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 76.dp),
        ) {
            items(entries.size, key = { entries[it].key }) { index ->
                val entry = entries[index]
                val track = entry.track
                val current = currentKey?.let { it == entry.key } ?: (entry.sourceIndex == currentIndex)
                ReorderableItem(
                    state = reorderState,
                    key = entry.key,
                    enabled = reorderMode,
                ) { dragging ->
                    var wasDragging by remember(entry.key) { mutableStateOf(false) }
                    LaunchedEffect(dragging) {
                        if (dragging && !wasDragging) {
                            FeedbackController.reorderPickup()
                        } else if (!dragging && wasDragging) {
                            FeedbackController.reorderDrop()
                        }
                        wasDragging = dragging
                    }
                    TrackRow(
                        track = track,
                        current = current,
                        isPlaying = isPlaying && current,
                        reorderMode = reorderMode,
                        entryGeneration = reorderEntryGeneration,
                        position = index + 1,
                        dragging = dragging,
                        onClick = {
                            if (current) onTogglePlay()
                            else onPlay(entry.key)
                        },
                        onLongClick = if (canEnterReorder && !reorderMode) enterReorderMode else null,
                        onDelete = { onDelete(entry.key) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableCollectionItemScope.TrackRow(
    track: TrackItem,
    current: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    reorderMode: Boolean = false,
    entryGeneration: Int = 0,
    position: Int = 1,
    dragging: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val entranceScale = rememberReorderEntranceScale(
        reorderMode = reorderMode,
        entryGeneration = entryGeneration,
        identity = track.uri,
        position = position,
    )
    var menuExpanded by remember(track.uri) { mutableStateOf(false) }
    var showDeleteConfirmation by rememberSaveable(track.uri) { mutableStateOf(false) }
    LaunchedEffect(reorderMode) {
        if (reorderMode) menuExpanded = false
    }
    Surface(
        modifier = Modifier.fillMaxWidth().then(modifier)
            .reorderEditScale(entranceScale, dragging)
            .clip(RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = if (current) Color(0xFF20291B) else Color.Transparent,
        border = reorderEditBorder(reorderMode, dragging),
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.height(76.dp).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).height(56.dp)
                    .combinedClickable(
                        onClick = { if (!reorderMode) onClick() },
                        onLongClick = if (reorderMode) null else onLongClick,
                        onLongClickLabel = "调整播放列表顺序",
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF242A31)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (track.artworkUri != null) {
                        AsyncImage(
                            model = track.artworkUri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = Color(0xFFF1EDFF),
                        )
                    }
                }
                Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                    )
                    Row(
                        modifier = Modifier.padding(top = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (current) {
                            PlayingEqualizer(
                                isPlaying = isPlaying,
                                modifier = Modifier.size(16.dp).semantics {
                                    contentDescription = if (isPlaying) "正在播放" else "已暂停"
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            "${track.artist} · ${track.album}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }
            if (reorderMode) {
                Box(modifier = Modifier.size(56.dp).draggableHandle(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.DragHandle,
                        contentDescription = "拖动调整播放列表顺序",
                        tint = reorderEditHandleColor(dragging),
                    )
                }
            } else {
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "播放列表更多操作")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = {
                                Text("从播放列表移除", color = MaterialTheme.colorScheme.error)
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                showDeleteConfirmation = true
                            },
                        )
                    }
                }
            }
        }
    }
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("从播放列表移除“${track.title}”？") },
            text = { Text("不删除专辑或手机中的音频、CUE 原文件。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirmation = false
                    onDelete()
                }) { Text("确认移除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) { Text("取消") }
            },
        )
    }
}

@Composable
internal fun AlbumsView(
    tracks: List<TrackItem>,
    cueAlbums: List<CueAlbum>,
    onPlay: (Int) -> Unit,
    onPlayAlbumTrack: (String, Int) -> Unit,
    onDeleteAlbum: (String) -> Unit,
) {
    val albums = remember(tracks) { groupAlbums(tracks) }
    if (albums.isEmpty() && cueAlbums.isEmpty()) {
        EmptyState("还没有专辑", "导入音乐文件夹或 CUE 专辑文件夹")
        return
    }

    if (cueAlbums.isNotEmpty()) {
        Text(
            "CUE 专辑 · 轻触展开分轨，更多菜单删除",
            modifier = Modifier.padding(bottom = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(cueAlbums, key = { it.id }) { album ->
                MoreDeleteContainer(
                    title = "删除“${album.title}”？",
                    message = "只删除 CUE 专辑和分轨记录，不删除 CUE、WAV 或封面原文件。",
                    onDelete = { onDeleteAlbum(album.id) },
                ) { onMore ->
                    CueAlbumCard(
                        album = album,
                        onPlayTrack = { index -> onPlayAlbumTrack(album.id, index) },
                        onMore = onMore,
                    )
                }
            }
        }
    }

    if (albums.isNotEmpty()) {
        Text(
            "本地音乐专辑",
            modifier = Modifier.padding(top = 16.dp, bottom = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(albums, key = { it.id }) { album ->
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                        album.indexes.firstOrNull()?.let(onPlay)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(10.dp)).background(
                                Brush.linearGradient(listOf(Color(0xFF6657BC), Color(0xFF332B59))),
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (album.artworkUri != null) {
                                AsyncImage(
                                    model = album.artworkUri,
                                    contentDescription = "${album.name}封面",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(36.dp))
                            }
                        }
                        Text(
                            album.name,
                            modifier = Modifier.padding(top = 8.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${album.artist} · ${album.indexes.size} 首",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CueAlbumCard(
    album: CueAlbum,
    onPlayTrack: (Int) -> Unit,
    onMore: () -> Unit,
) {
    var expanded by rememberSaveable(album.id) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(
                        Brush.linearGradient(listOf(Color(0xFF6657BC), Color(0xFF332B59))),
                    ),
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
                        Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(30.dp))
                    }
                }
                Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        album.title.ifBlank { "未命名 CUE 专辑" },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                    Text(
                        "${album.artist.ifBlank { "未知艺术家" }} · ${album.tracks.size} 首",
                        modifier = Modifier.padding(top = 5.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onMore, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "专辑更多操作")
                }
            }
            if (expanded) {
                album.tracks.forEachIndexed { index, track ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onPlayTrack(index) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "%02d".format(index + 1),
                            modifier = Modifier.width(30.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        Text(
                            track.title,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                        )
                        Text(
                            formatTime(track.startMs),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadioView(
    view: Int,
    onView: (Int) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    searching: Boolean,
    error: String?,
    results: List<RadioStation>,
    saved: List<RadioStation>,
    currentRadioUrl: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onTogglePlay: () -> Unit,
    onPlay: (RadioStation, Boolean) -> Unit,
    onSave: (RadioStation) -> Unit,
    onDelete: (RadioStation) -> Unit,
    modifier: Modifier = Modifier,
    isPageActive: Boolean = true,
    onMove: ((String, String) -> Unit)? = null,
    manualVisible: Boolean = true,
    onManualVisibleChange: (Boolean) -> Unit = {},
    manualEntryWhenHidden: Boolean = true,
) {
    var reorderMode by rememberSaveable { mutableStateOf(false) }
    var reorderEntryGeneration by remember { mutableIntStateOf(0) }
    val enterReorderMode = {
        reorderEntryGeneration += 1
        reorderMode = true
    }
    val reorderAvailable = onMove != null && saved.size > 1
    LaunchedEffect(view, manualVisible, reorderAvailable, isPageActive) {
        if (!isPageActive || view != 1 || manualVisible || !reorderAvailable) reorderMode = false
    }
    BackHandler(enabled = isPageActive && view == 1 && reorderMode) { reorderMode = false }
    Column(modifier = modifier) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = view == 0,
            onClick = {
                reorderMode = false
                onView(0)
            },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            icon = {},
        ) { Text("搜索电台") }
        SegmentedButton(
            selected = view == 1,
            onClick = { onView(1) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            icon = {},
        ) { Text("我的电台 ${saved.size}") }
    }
    Spacer(Modifier.height(12.dp))

    if (view == 0) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("留空查看热门中文台") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
        )
        if (searching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        }
        if (error != null) {
            Text(
                error,
                modifier = Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
            )
        }
        if (results.isNotEmpty()) {
            Text(
                if (query.isBlank()) "热门中文电台" else "搜索结果",
                modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 76.dp),
            ) {
                items(results, key = { it.url }) { station ->
                    RadioSearchRow(
                        station = station,
                        current = station.url == currentRadioUrl,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        saved = saved.any { it.url == station.url },
                        onPlay = {
                            if (station.url == currentRadioUrl) onTogglePlay()
                            else onPlay(station, true)
                        },
                        onSave = { onSave(station) },
                    )
                }
            }
        } else if (!searching && error == null) {
            EmptyState("没有找到电台", "换一个名称或稍后重试")
        }
    } else {
        val savedListState = rememberLazyListState()
        val reorderState = rememberReorderableLazyListState(savedListState) { from, to ->
            if (reorderMode) onMove?.invoke(from.key as String, to.key as String)
        }
        LaunchedEffect(manualVisible) {
            if (manualVisible) savedListState.scrollToItem(0)
        }
        if (manualVisible) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("手动添加直播地址", modifier = Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { onManualVisibleChange(false) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "收起手动添加")
                        }
                    }
                    ManualRadioForm(
                        saved = saved,
                        onSave = {
                            onSave(it)
                            onManualVisibleChange(false)
                        },
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    reorderMode -> "已保存 ${saved.size} 个 · 拖动排序"
                    reorderAvailable -> "已保存 ${saved.size} 个 · 长按节目排序"
                    else -> "已保存 ${saved.size} 个"
                },
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            if (reorderAvailable) {
                TextButton(onClick = {
                    if (reorderMode) reorderMode = false else enterReorderMode()
                }) {
                    Text(if (reorderMode) "完成" else "调整顺序")
                }
            }
        }
        LazyColumn(
            state = savedListState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 76.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (saved.isEmpty()) {
                item(key = "empty") {
                    Column {
                        EmptyState("还没有保存的电台", "从搜索结果保存，或手动添加直播地址")
                        OutlinedButton(
                            onClick = { onView(0) },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        ) { Text("去搜索") }
                    }
                }
            }
            items(saved.size, key = { saved[it].url }) { index ->
                val station = saved[index]
                ReorderableItem(
                    state = reorderState,
                    key = station.url,
                    enabled = reorderMode,
                ) { dragging ->
                    var wasDragging by remember(station.url) { mutableStateOf(false) }
                    LaunchedEffect(dragging) {
                        if (dragging && !wasDragging) {
                            FeedbackController.reorderPickup()
                        } else if (!dragging && wasDragging) {
                            FeedbackController.reorderDrop()
                        }
                        wasDragging = dragging
                    }
                    RadioSavedRow(
                        position = index + 1,
                        station = station,
                        current = station.url == currentRadioUrl,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        reorderMode = reorderMode,
                        entryGeneration = reorderEntryGeneration,
                        dragging = dragging,
                        onClick = {
                            if (station.url == currentRadioUrl) onTogglePlay()
                            else onPlay(station, false)
                        },
                        onLongClick = if (reorderAvailable && !reorderMode) {
                            enterReorderMode
                        } else {
                            null
                        },
                        onMoveToTop = if (index > 0 && onMove != null) {
                            { onMove?.invoke(station.url, saved.first().url) }
                        } else {
                            null
                        },
                        onDelete = { onDelete(station) },
                    )
                }
            }
            if (!manualVisible && manualEntryWhenHidden) {
                item(key = "manual-entry") {
                    TextButton(
                        onClick = { onManualVisibleChange(true) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("＋ 手动添加直播地址") }
                }
            }
        }
    }
    }
}

// 我的电台在原列表内切换弹性编辑与拖拽排序，不跳转独立页面。
@Composable
private fun RadioPositionBadge(position: Int, current: Boolean) {
    Box(
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(
            if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "%02d".format(position),
            color = if (current) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun RadioStationCard(
    station: RadioStation,
    current: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit,
) {
    val status = when {
        !current -> null
        isBuffering -> "正在缓冲"
        isPlaying -> "正在播放"
        else -> "已暂停"
    }
    Surface(
        modifier = Modifier.fillMaxWidth().then(modifier)
            .clip(RoundedCornerShape(12.dp)).clickable(onClick = onPlay),
        shape = RoundedCornerShape(12.dp),
        color = if (current) Color(0xFF20291B) else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.height(76.dp).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF242A31)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Radio,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = Color(0xFFF1EDFF),
                )
            }
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(
                    station.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (status != null) {
                    Text(
                        status,
                        modifier = Modifier.padding(top = 5.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            trailingContent()
        }
    }
}

@Composable
private fun RadioSearchRow(
    station: RadioStation,
    current: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    saved: Boolean,
    onPlay: () -> Unit,
    onSave: () -> Unit,
) {
    RadioStationCard(
        station = station,
        current = current,
        isPlaying = isPlaying,
        isBuffering = isBuffering,
        onPlay = onPlay,
    ) {
        IconButton(onClick = onSave, enabled = !saved, modifier = Modifier.size(48.dp)) {
            Icon(
                if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = if (saved) "已保存" else "保存到我的电台",
                tint = if (saved) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableCollectionItemScope.RadioSavedRow(
    position: Int,
    station: RadioStation,
    current: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    reorderMode: Boolean,
    entryGeneration: Int,
    dragging: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onMoveToTop: (() -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember(station.url) { mutableStateOf(false) }
    var showDeleteConfirmation by rememberSaveable(station.url) { mutableStateOf(false) }
    LaunchedEffect(reorderMode) {
        if (reorderMode) menuExpanded = false
    }
    val status = when {
        !current -> null
        isBuffering -> "正在缓冲"
        isPlaying -> "正在播放"
        else -> "已暂停"
    }
    val entranceScale = rememberReorderEntranceScale(
        reorderMode = reorderMode,
        entryGeneration = entryGeneration,
        identity = station.url,
        position = position,
    )
    Surface(
        modifier = Modifier.fillMaxWidth().then(modifier)
            .reorderEditScale(entranceScale, dragging)
            .clip(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = if (current) Color(0xFF20291B) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = reorderEditBorder(reorderMode, dragging),
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(84.dp).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).height(84.dp)
                    .combinedClickable(
                        onClick = { if (!reorderMode) onClick() },
                        onLongClick = if (reorderMode) null else onLongClick,
                        onLongClickLabel = "调整电台顺序",
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioPositionBadge(position, current)
                Column(modifier = Modifier.padding(horizontal = 12.dp).weight(1f)) {
                    Text(station.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    if (status != null) {
                        Row(modifier = Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isPlaying) {
                                PlayingEqualizer(
                                    isPlaying = true,
                                    modifier = Modifier.size(16.dp).semantics { contentDescription = "正在播放" },
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                status,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
            if (reorderMode) {
                Box(
                    modifier = Modifier.size(56.dp).draggableHandle(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DragHandle,
                        contentDescription = "拖动调整电台顺序",
                        tint = reorderEditHandleColor(dragging),
                    )
                }
            } else {
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "电台更多操作")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (onMoveToTop != null) {
                            DropdownMenuItem(
                                text = { Text("移到首位") },
                                leadingIcon = { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToTop()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("删除记录", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuExpanded = false
                                showDeleteConfirmation = true
                            },
                        )
                    }
                }
            }
        }
    }
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("删除“${station.name}”？") },
            text = { Text("只从我的电台删除这个收藏，不影响其他音乐记录。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirmation = false
                    onDelete()
                }) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ManualRadioForm(
    saved: List<RadioStation>,
    onSave: (RadioStation) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("电台名称") },
            singleLine = true,
        )
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("直播地址") },
            placeholder = { Text("https://example.com/live.mp3") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            singleLine = true,
        )
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        Button(
            onClick = {
                val normalizedName = name.trim()
                val normalizedUrl = url.trim()
                when {
                    normalizedName.isEmpty() || !validRadioUrl(normalizedUrl) ->
                        error = "请输入有效名称和 HTTP/HTTPS 直播地址"
                    saved.size >= 50 -> error = "最多保存 50 个电台"
                    saved.any { it.url == normalizedUrl } -> error = "这个直播地址已经保存"
                    else -> {
                        onSave(RadioStation(normalizedUrl, normalizedName, normalizedUrl))
                        name = ""
                        url = ""
                        error = null
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("添加电台") }
    }
}

@Composable
internal fun MoreDeleteContainer(
    title: String,
    message: String,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "删除记录",
    confirmActionLabel: String = "确认删除",
    destructive: Boolean = true,
    onMoveToTop: (() -> Unit)? = null,
    onExpandedChange: (Boolean) -> Unit = {},
    content: @Composable (onMore: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val actionColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    LaunchedEffect(expanded) { onExpandedChange(expanded) }

    Column(modifier = modifier.fillMaxWidth()) {
        content {
            expanded = !expanded
            confirming = false
        }
        if (expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (confirming && destructive) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                if (!confirming) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "管理这条记录",
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                        if (onMoveToTop != null) {
                            TextButton(onClick = {
                                confirming = false
                                expanded = false
                                onMoveToTop?.invoke()
                            }) { Text("移到首位") }
                        }
                        TextButton(onClick = { confirming = true }) {
                            Icon(
                                if (destructive) Icons.Rounded.Delete else Icons.Rounded.LinkOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(actionLabel, color = actionColor)
                        }
                    }
                } else {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            message,
                            modifier = Modifier.padding(top = 4.dp),
                            color = if (destructive) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontSize = 12.sp,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { confirming = false }) { Text("取消") }
                            TextButton(onClick = {
                                confirming = false
                                expanded = false
                                onDelete()
                            }) { Text(confirmActionLabel, color = actionColor) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, description: String) {
    Surface(
        modifier = Modifier.fillMaxWidth().border(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            RoundedCornerShape(14.dp),
        ),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(title, modifier = Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold)
            Text(
                description,
                modifier = Modifier.padding(top = 5.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    if (milliseconds <= 0) return "00:00"
    val totalSeconds = milliseconds / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

private fun validRadioUrl(value: String): Boolean = try {
    val uri = URI(value)
    (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
} catch (_: Exception) {
    false
}

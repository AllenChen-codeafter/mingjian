package com.dsh.musicplayer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TwoPageMusicApp(
    viewModel: MusicViewModel,
    onAddMusic: () -> Unit,
    onAddDirectory: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()
    var showImportPanel by remember { mutableStateOf(false) }
    var showTranscriptionLayer by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    FeedbackController.initialize(context.applicationContext)
    val globalIsPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val transcriptionState by viewModel.transcriptionState.collectAsStateWithLifecycle()
    val importFeedback by viewModel.importFeedback.collectAsStateWithLifecycle()
    LaunchedEffect(globalIsPlaying, transcriptionState.active) {
        FeedbackController.setMediaActive(globalIsPlaying || transcriptionState.active)
    }
    LaunchedEffect(importFeedback?.sequence) {
        val event = importFeedback ?: return@LaunchedEffect
        if (event.foreground) {
            if (event.success) {
                FeedbackController.success()
                FeedbackController.completionSound()
            } else {
                FeedbackController.warning()
            }
        }
        viewModel.consumeImportFeedback(event.sequence)
    }
    val externalConfigBackup = remember(context.applicationContext) {
        ExternalConfigBackup.getInstance(context.applicationContext)
    }
    val externalBackupState by externalConfigBackup.state.collectAsStateWithLifecycle()
    val activity = remember(context) { context.findActivity() }
    var autoRestoreAttempted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(externalConfigBackup) { externalConfigBackup.refreshAccess() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { externalConfigBackup.refreshAccess() }
    val mediaPermissions = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
        Build.VERSION.SDK_INT == 29 -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val permissionOnboarding = remember(context.applicationContext) {
        context.applicationContext.getSharedPreferences("permission_onboarding", Context.MODE_PRIVATE)
    }
    var showMediaPermissionPrompt by rememberSaveable { mutableStateOf(false) }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) externalConfigBackup.refreshAccess()
    }
    LaunchedEffect(Unit) {
        val granted = mediaPermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!granted && !permissionOnboarding.getBoolean("storage_prompt_v2_shown", false)) {
            permissionOnboarding.edit().putBoolean("storage_prompt_v2_shown", true).apply()
            showMediaPermissionPrompt = true
        }
    }
    LaunchedEffect(
        externalBackupState.authorized,
        externalBackupState.awaitingRestore,
        externalBackupState.busy,
        autoRestoreAttempted,
    ) {
        if (externalBackupState.authorized &&
            externalBackupState.awaitingRestore &&
            !externalBackupState.busy &&
            !autoRestoreAttempted
        ) {
            autoRestoreAttempted = true
            val onRestored: (() -> Unit)? = activity?.let { currentActivity ->
                {
                    viewModel.reloadRestoredConfiguration()
                    currentActivity.recreate()
                }
            }
            externalConfigBackup.restoreNow(onRestored)
        }
    }
    if (showMediaPermissionPrompt) {
        AlertDialog(
            onDismissRequest = { showMediaPermissionPrompt = false },
            title = { Text("允许访问音乐文件") },
            text = {
                Text(
                    "首次使用需要授予存储/音乐访问权限。鸣涧会用它读取本机音乐，" +
                        "并在 Android 10 上把配置备份和 APE 缓存写入公共 Documents/MingJian；" +
                        "不会上传文件，权限可以随时在系统设置里修改。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMediaPermissionPrompt = false
                    mediaPermissionLauncher.launch(mediaPermissions)
                }) { Text("允许") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMediaPermissionPrompt = false
                    launchApplicationPermissionSettings(context)
                }) { Text("去权限设置") }
            },
        )
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        BoxWithConstraints(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val selectPage: (Int) -> Unit = { page ->
                coroutineScope.launch {
                    val fromPage = pagerState.currentPage
                    val skipIntermediate = abs(page - fromPage) > 1
                    val navigate: suspend () -> Unit = {
                        if (skipIntermediate) pagerState.scrollToPage(page)
                        else pagerState.animateScrollToPage(page)
                    }
                    if (!MingJianPerf.enabled) {
                        navigate()
                        return@launch
                    }
                    val start = SystemClock.elapsedRealtimeNanos()
                    MingJianPerf.event(
                        "nav_start from=$fromPage to=$page mode=${if (skipIntermediate) "snap" else "animate"}",
                    )
                    try {
                        navigate()
                    } finally {
                        MingJianPerf.event(
                            "nav_end page=${pagerState.currentPage} durationMs=${MingJianPerf.elapsedMs(start)}",
                        )
                    }
                }
            }
            if (landscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    MainNavigationRail(
                        currentPage = pagerState.currentPage,
                        onSelect = selectPage,
                        onSettings = { showSettings = true },
                    )
                    MainPages(
                        viewModel = viewModel,
                        pagerState = pagerState,
                        onExpandTranscription = { showTranscriptionLayer = true },
                        onImport = { showImportPanel = true },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    MainPages(
                        viewModel = viewModel,
                        pagerState = pagerState,
                        onExpandTranscription = { showTranscriptionLayer = true },
                        onImport = { showImportPanel = true },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                    MainNavigationBar(
                        currentPage = pagerState.currentPage,
                        onSelect = selectPage,
                        onSettings = { showSettings = true },
                    )
                }
            }

            if (showImportPanel) {
                BackHandler { showImportPanel = false }
                ImportBottomPanel(
                    enabled = true,
                    onDismiss = { showImportPanel = false },
                    onFiles = {
                        showImportPanel = false
                        onAddMusic()
                    },
                    onCueFolder = {
                        showImportPanel = false
                        onAddDirectory()
                    },
                )
            }

            if (showSettings) {
                BackHandler { showSettings = false }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SettingsPage(
                        viewModel = viewModel,
                        externalConfigBackup = externalConfigBackup,
                        onBack = { showSettings = false },
                    )
                }
            }

            if (showTranscriptionLayer) {
                FullscreenTranscriptionLayer(
                    viewModel = viewModel,
                    onDismiss = { showTranscriptionLayer = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MainPages(
    viewModel: MusicViewModel,
    pagerState: PagerState,
    onExpandTranscription: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!MingJianPerf.enabled || !pagerState.isScrollInProgress) return@LaunchedEffect
        val start = SystemClock.elapsedRealtimeNanos()
        var previousFrame = 0L
        var frames = 0
        var maxFrameMs = 0L
        var over32Ms = 0
        MingJianPerf.event("pager_start current=${pagerState.currentPage} target=${pagerState.targetPage}")
        try {
            while (true) {
                val frame = withFrameNanos { it }
                if (previousFrame != 0L) {
                    val frameMs = (frame - previousFrame) / 1_000_000L
                    if (frameMs > maxFrameMs) maxFrameMs = frameMs
                    if (frameMs > 32L) over32Ms += 1
                }
                previousFrame = frame
                frames += 1
            }
        } finally {
            MingJianPerf.event(
                "pager_end settled=${pagerState.settledPage} frames=$frames " +
                    "durationMs=${MingJianPerf.elapsedMs(start)} maxFrameMs=$maxFrameMs over32Ms=$over32Ms",
            )
        }
    }
    HorizontalPager(state = pagerState, modifier = modifier, pageSpacing = 0.dp) { page ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (MingJianPerf.enabled) {
                DisposableEffect(page) {
                    MingJianPerf.event("page_composed page=$page")
                    onDispose { MingJianPerf.event("page_disposed page=$page") }
                }
            }
            when (page) {
                0 -> PlaybackPage(viewModel = viewModel, onExpandTranscription = onExpandTranscription)
                1 -> LibraryPage(
                    viewModel = viewModel,
                    onImport = onImport,
                    isPageActive = pagerState.currentPage == 1,
                )
                else -> RadioPage(
                    viewModel = viewModel,
                    pagerState = pagerState,
                )
            }
        }
    }
}

@Composable
private fun MainNavigationBar(
    currentPage: Int,
    onSelect: (Int) -> Unit,
    onSettings: () -> Unit,
) {
    val labels = listOf("播放", "音乐库", "电台", "设置")
    NavigationBar(
        modifier = Modifier.fillMaxWidth().height(72.dp),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
    ) {
        labels.forEachIndexed { index, label ->
            NavigationBarItem(
                selected = index < 3 && currentPage == index,
                onClick = { if (index == 3) onSettings() else onSelect(index) },
                icon = {
                    Icon(
                        when (index) {
                            0 -> Icons.Rounded.PlayArrow
                            1 -> Icons.Rounded.Album
                            2 -> Icons.Rounded.Radio
                            else -> Icons.Rounded.Settings
                        },
                        contentDescription = null,
                    )
                },
                label = { Text(label, fontSize = 12.sp) },
            )
        }
    }
}

@Composable
private fun MainNavigationRail(
    currentPage: Int,
    onSelect: (Int) -> Unit,
    onSettings: () -> Unit,
) {
    val labels = listOf("播放", "音乐库", "电台")
    NavigationRail(
        modifier = Modifier.width(72.dp).fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Spacer(Modifier.height(12.dp))
        labels.forEachIndexed { index, label ->
            NavigationRailItem(
                selected = currentPage == index,
                onClick = { onSelect(index) },
                icon = {
                    Icon(
                        when (index) {
                            0 -> Icons.Rounded.PlayArrow
                            1 -> Icons.Rounded.Album
                            else -> Icons.Rounded.Radio
                        },
                        contentDescription = null,
                    )
                },
                label = { Text(label, fontSize = 12.sp) },
            )
        }
        Spacer(Modifier.weight(1f))
        NavigationRailItem(
            selected = false,
            onClick = onSettings,
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text("设置", fontSize = 12.sp) },
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun BrandLogo() {
    Image(
        painter = painterResource(R.drawable.ic_brand_logo),
        contentDescription = "鸣涧潮生 M Logo",
        modifier = Modifier.width(30.dp).height(18.dp),
        contentScale = ContentScale.Fit,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackPage(
    viewModel: MusicViewModel,
    onExpandTranscription: () -> Unit,
) {
    if (MingJianPerf.enabled) SideEffect { MingJianPerf.count("playback_page_recompose") }
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by viewModel.isBuffering.collectAsStateWithLifecycle()
    val position by viewModel.position.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val isLive by viewModel.isLive.collectAsStateWithLifecycle()
    val playbackMode by viewModel.playbackMode.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        val landscape = maxWidth > maxHeight
        val compactHeight = maxHeight < 650.dp
        val largeFonts = LocalConfiguration.current.fontScale >= 1.2f
        val accessibleScrolling = !landscape && largeFonts
        val scrollableLandscapeDetails = landscape && largeFonts
        Column(
            modifier = Modifier.fillMaxSize().then(
                if (accessibleScrolling) Modifier.verticalScroll(rememberScrollState()) else Modifier,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = if (landscape) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandLogo()
                Image(
                    painter = painterResource(R.drawable.ic_brand_wordmark),
                    contentDescription = "鸣涧潮生",
                    modifier = Modifier.padding(start = 10.dp).width(82.dp).height(20.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            if (landscape) {
                Row(modifier = Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    PlaybackVisual(
                        nowPlaying = nowPlaying,
                        viewModel = viewModel,
                        isPlaying = isPlaying,
                        onExpandTranscription = onExpandTranscription,
                        modifier = Modifier.weight(0.85f).fillMaxHeight(),
                    )
                    PlaybackDetails(
                        viewModel = viewModel,
                        nowPlaying = nowPlaying,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        position = position,
                        duration = duration,
                        isLive = isLive,
                        playbackMode = playbackMode,
                        compact = true,
                        modifier = Modifier.weight(1.15f).fillMaxHeight().padding(start = 12.dp).then(
                            if (scrollableLandscapeDetails) Modifier.verticalScroll(rememberScrollState()) else Modifier,
                        ),
                    )
                }
            } else {
                PlaybackVisual(
                    nowPlaying = nowPlaying,
                    viewModel = viewModel,
                    isPlaying = isPlaying,
                    onExpandTranscription = onExpandTranscription,
                    modifier = if (accessibleScrolling) {
                        Modifier.fillMaxWidth().height(180.dp)
                    } else {
                        Modifier.fillMaxWidth().weight(1f)
                    },
                )
                PlaybackDetails(
                    viewModel = viewModel,
                    nowPlaying = nowPlaying,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    position = position,
                    duration = duration,
                    isLive = isLive,
                    playbackMode = playbackMode,
                    compact = compactHeight && !accessibleScrolling,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(if (landscape) 2.dp else 8.dp))
        }
    }
}

@Composable
private fun PlaybackVisual(
    viewModel: MusicViewModel,
    nowPlaying: NowPlaying?,
    isPlaying: Boolean,
    onExpandTranscription: () -> Unit,
    modifier: Modifier,
) {
    if (nowPlaying?.isRadio == true) {
        LiveTranscriptionPanel(
            viewModel = viewModel,
            isPlaying = isPlaying,
            onExpand = onExpandTranscription,
            modifier = modifier,
        )
    } else {
        PlaybackCover(
            nowPlaying = nowPlaying,
            isPlaying = isPlaying,
            modifier = modifier,
        )
    }
}

@Composable
private fun PlaybackCover(
    nowPlaying: NowPlaying?,
    isPlaying: Boolean,
    modifier: Modifier,
) {
    if (MingJianPerf.enabled) SideEffect { MingJianPerf.count("cover_recompose") }
    val rotation = rememberPlayingRotation(active = isPlaying && nowPlaying != null)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val coverSize = minOf(maxWidth, maxHeight)
        Surface(
            modifier = Modifier.size(coverSize).graphicsLayer { rotationZ = rotation },
            shape = CircleShape,
            color = Color.Transparent,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF242A31), Color(0xFF151820))),
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (nowPlaying?.artworkUri != null) {
                    AsyncImage(
                        model = nowPlaying?.artworkUri,
                        contentDescription = "当前专辑封面，播放时转动",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(coverSize * 0.25f),
                        tint = Color(0xFFF1EDFF),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTranscriptionPanel(
    viewModel: MusicViewModel,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier,
) {
    val transcription by viewModel.transcriptionState.collectAsStateWithLifecycle()
    val enabled by viewModel.transcriptionEnabled.collectAsStateWithLifecycle()
    val modelState by viewModel.asrModelState.collectAsStateWithLifecycle()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "实时字幕",
                    modifier = Modifier.weight(1f).height(48.dp)
                        .clickable(enabled = enabled, onClick = onExpand),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (transcription.error != null) {
                    Text(
                        "识别异常",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = viewModel::setTranscriptionEnabled,
                    enabled = enabled || modelState.status == AsrModelStatus.READY,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF10140D),
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedBorderColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = Color(0xFFE8EAE4),
                        uncheckedTrackColor = Color(0xFF454A50),
                        uncheckedBorderColor = Color(0xFF7A8087),
                    ),
                )
            }
            if (!enabled) {
                TranscriptionEmptyVisual(
                    message = "已关闭实时字幕\n打开上方开关后在此显示字幕",
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else if (transcription.lines.isEmpty() && transcription.partial.isEmpty()) {
                val message = transcription.error ?: when {
                    modelState.status != AsrModelStatus.READY -> "正在准备本机识别模型…"
                    transcription.active -> "等待电台语音…"
                    else -> "播放电台后开始识别"
                }
                TranscriptionEmptyVisual(
                    message = message,
                    isPlaying = isPlaying,
                    isError = transcription.error != null,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                TranscriptionCaptionList(
                    transcription = transcription,
                    compact = true,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TranscriptionEmptyVisual(
    message: String,
    isPlaying: Boolean,
    modifier: Modifier,
    isError: Boolean = false,
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val artSize = minOf(maxWidth * 0.55f, maxHeight * 0.55f, 168.dp).coerceAtLeast(72.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(artSize).clip(CircleShape).background(
                    Brush.radialGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ),
                    ),
                ),
                contentAlignment = Alignment.Center,
            ) {
                PlayingEqualizer(
                    isPlaying = isPlaying,
                    modifier = Modifier.width(artSize * 0.64f).height(artSize * 0.34f),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                )
            }
            Text(
                message,
                modifier = Modifier.padding(top = 14.dp),
                color = if (isError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackDetails(
    viewModel: MusicViewModel,
    nowPlaying: NowPlaying?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    position: Long,
    duration: Long,
    isLive: Boolean,
    playbackMode: Int,
    compact: Boolean,
    modifier: Modifier,
) {
    if (MingJianPerf.enabled) SideEffect { MingJianPerf.count("playback_details_recompose") }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            nowPlaying?.title ?: "还没有音乐",
            modifier = Modifier.fillMaxWidth().padding(top = if (compact) 6.dp else 10.dp),
            textAlign = TextAlign.Start,
            fontSize = if (compact) 20.sp else 24.sp,
            lineHeight = if (compact) 28.sp else 32.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!compact && nowPlaying?.isRadio != true) {
            Text(
                nowPlaying?.subtitle ?: "从音乐库选择喜欢的内容",
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                textAlign = TextAlign.Start,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (nowPlaying?.isRadio != true) {
            SyncedLyricsSection(viewModel = viewModel, position = position)
        }
        if (isBuffering && !compact) {
            Text(
                if (nowPlaying?.isRadio == true) "电台网络缓冲中…" else "音频缓冲中…",
                modifier = Modifier.padding(top = 3.dp),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (!isLive) {
            PlaybackSeekBar(
                position = position,
                duration = duration,
                onSeek = viewModel::seekTo,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Spacer(Modifier.width(8.dp))
                Text("LIVE · 网络电台", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = if (isLive) Arrangement.Center else Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLive) {
                Spacer(Modifier.weight(1f))
            } else {
                IconButton(
                    onClick = { viewModel.setPlaybackMode(if (playbackMode == 2) 0 else 2) },
                    enabled = nowPlaying != null,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = if (playbackMode == 2) "切换到列表循环" else "随机播放",
                        tint = if (playbackMode == 2) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = viewModel::previous,
                enabled = nowPlaying != null,
                modifier = Modifier.size(48.dp),
            ) { Icon(Icons.Rounded.SkipPrevious, contentDescription = if (isLive) "上一台" else "上一首") }
            FilledIconButton(
                onClick = { FeedbackController.playPause(); viewModel.togglePlay() },
                enabled = nowPlaying != null,
                modifier = Modifier.padding(horizontal = if (isLive) 24.dp else 0.dp).size(64.dp),
                shape = CircleShape,
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 3.dp,
                    )
                } else {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            IconButton(
                onClick = viewModel::next,
                enabled = nowPlaying != null,
                modifier = Modifier.size(48.dp),
            ) { Icon(Icons.Rounded.SkipNext, contentDescription = if (isLive) "下一台" else "下一首") }
            if (isLive) {
                Spacer(Modifier.weight(1f))
            } else {
                IconButton(
                    onClick = {
                        viewModel.setPlaybackMode(
                            when (playbackMode) {
                                0 -> 1
                                1 -> 3
                                3 -> 0
                                else -> 1
                            },
                        )
                    },
                    enabled = nowPlaying != null,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        if (playbackMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = when (playbackMode) {
                            0 -> "列表循环，点击切换单曲循环"
                            1 -> "单曲循环，点击关闭循环"
                            2 -> "随机播放，点击切换单曲循环"
                            else -> "循环已关闭，点击开启列表循环"
                        },
                        tint = if (playbackMode == 0 || playbackMode == 1) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FullscreenTranscriptionLayer(
    viewModel: MusicViewModel,
    onDismiss: () -> Unit,
) {
    val transcription by viewModel.transcriptionState.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by viewModel.isBuffering.collectAsStateWithLifecycle()
    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier.fillMaxSize().clickable(onClick = {}),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("实时字幕", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        nowPlaying?.title.orEmpty(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("收起")
                }
            }
            Text(
                when {
                    transcription.error != null -> transcription.error.orEmpty()
                    transcription.active -> "本机识别中 · 不使用麦克风"
                    else -> "识别已暂停"
                },
                color = if (transcription.error != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
            )
            if (transcription.lines.isEmpty() && transcription.partial.isEmpty()) {
                TranscriptionEmptyVisual(
                    message = transcription.error
                        ?: if (transcription.modelReady) "等待电台语音…" else "正在加载内置模型…",
                    isPlaying = isPlaying,
                    isError = transcription.error != null,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                TranscriptionCaptionList(
                    transcription = transcription,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 18.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "本机识别，结果可能有误",
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                FilledIconButton(
                    onClick = { FeedbackController.playPause(); viewModel.togglePlay() },
                    enabled = nowPlaying != null,
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "暂停" else "播放",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptionCaptionList(
    transcription: TranscriptionUiState,
    modifier: Modifier,
    compact: Boolean = false,
) {
    if (MingJianPerf.enabled) SideEffect { MingJianPerf.count("caption_recompose") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val itemCount = transcription.lines.size + if (transcription.partial.isEmpty()) 0 else 1
    var followLatest by rememberSaveable { mutableStateOf(true) }
    val atLatest by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            info.totalItemsCount == 0 || (
                last?.index == info.totalItemsCount - 1 &&
                    last.offset + last.size <= info.viewportEndOffset + 24
                )
        }
    }
    suspend fun scrollToLatest() {
        if (itemCount <= 0) return
        val lastIndex = itemCount - 1
        listState.scrollToItem(lastIndex)
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull { it.index == lastIndex }
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        if (last != null && last.size > viewport) {
            listState.scrollToItem(lastIndex, scrollOffset = last.size - viewport)
        }
    }
    LaunchedEffect(atLatest, listState.isScrollInProgress) {
        if (atLatest) followLatest = true
        else if (listState.isScrollInProgress) followLatest = false
    }
    LaunchedEffect(transcription.lines.size, transcription.partial) {
        MingJianPerf.count("caption_updates")
        if (followLatest && itemCount > 0) {
            MingJianPerf.count("caption_auto_scroll_calls")
            scrollToLatest()
        }
    }
    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp),
        ) {
            itemsIndexed(transcription.lines) { index, line ->
                val current = index == transcription.lines.lastIndex && transcription.partial.isEmpty()
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (current) {
                        Box(Modifier.width(2.dp).height(if (compact) 26.dp else 38.dp).background(MaterialTheme.colorScheme.primary))
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(
                        line,
                        modifier = Modifier.weight(1f),
                        color = if (current) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                        fontSize = if (compact) {
                            if (current) 16.sp else 13.sp
                        } else {
                            if (current) 26.sp else 18.sp
                        },
                        lineHeight = if (compact) {
                            if (current) 26.sp else 22.sp
                        } else {
                            if (current) 42.sp else 30.sp
                        },
                    )
                }
            }
            if (transcription.partial.isNotEmpty()) {
                item {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.width(2.dp).height(if (compact) 26.dp else 38.dp).background(MaterialTheme.colorScheme.primary))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            transcription.partial,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Medium,
                            fontSize = if (compact) 16.sp else 26.sp,
                            lineHeight = if (compact) 26.sp else 42.sp,
                        )
                    }
                }
            }
        }
        if (!atLatest && itemCount > 0) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shadowElevation = 4.dp,
            ) {
                TextButton(
                    onClick = {
                        followLatest = true
                        scope.launch { scrollToLatest() }
                    },
                    modifier = Modifier.height(48.dp),
                ) { Text("回到最新") }
            }
        }
    }
}

@Composable
private fun SyncedLyricsSection(
    viewModel: MusicViewModel,
    position: Long,
) {
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    if (lyrics.isEmpty()) return
    val currentIndex = remember(lyrics, position) { LrcParser.indexAt(lyrics, position) }
    val currentLine = lyrics.getOrNull(currentIndex)?.text
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                currentLine ?: "等待下一句歌词",
                color = if (currentLine != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryPage(
    viewModel: MusicViewModel,
    onImport: () -> Unit,
    isPageActive: Boolean,
) {
    if (MingJianPerf.enabled) SideEffect { MingJianPerf.count("library_page_recompose") }
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val playlistKeys by viewModel.playlistKeys.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val activePlaylistId by viewModel.activePlaylistId.collectAsStateWithLifecycle()
    val currentPlayableId by viewModel.currentPlayableId.collectAsStateWithLifecycle()
    val cueAlbums by viewModel.cueAlbums.collectAsStateWithLifecycle()
    val albumCustomizations by viewModel.albumCustomizations.collectAsStateWithLifecycle()
    val folderAlbumTitles by viewModel.folderAlbumTitles.collectAsStateWithLifecycle()
    val artistCustomizations by viewModel.artistCustomizations.collectAsStateWithLifecycle()
    val playlist = remember(tracks, cueAlbums, playlistKeys) {
        MingJianPerf.measure("library_playlist_entries", playlistKeys.size) {
            playlistEntries(tracks, cueAlbums, playlistKeys)
        }
    }
    val playlistKeySet = remember(playlistKeys) { playlistKeys.toSet() }
    val albumCount = remember(tracks, cueAlbums) {
        MingJianPerf.measure("library_album_count", tracks.size) {
            groupAlbums(tracks).size + cueAlbums.size
        }
    }
    val artists = remember(tracks, cueAlbums, artistCustomizations) {
        MingJianPerf.measure("library_group_artists", tracks.size) {
            groupArtists(tracks, cueAlbums, artistCustomizations)
        }
    }
    val artistAlbumOptions = remember(tracks, cueAlbums, albumCustomizations) {
        MingJianPerf.measure("library_artist_album_options", tracks.size) {
            artistAlbumOptions(tracks, cueAlbums, albumCustomizations)
        }
    }
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val preparingAlbumIds by viewModel.preparingAlbumIds.collectAsStateWithLifecycle()
    val preparingProgress by viewModel.preparingProgress.collectAsStateWithLifecycle()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val activeCueAlbumId by viewModel.activeCueAlbumId.collectAsStateWithLifecycle()
    val activeCueTrackIndex by viewModel.activeCueTrackIndex.collectAsStateWithLifecycle()
    val playbackMode by viewModel.playbackMode.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedArtistId by rememberSaveable { mutableStateOf<String?>(null) }
    var albumDetailOpen by remember { mutableStateOf(false) }
    var showCreateArtist by remember { mutableStateOf(false) }
    var renameArtistId by remember { mutableStateOf<String?>(null) }
    var editArtistAlbumsId by remember { mutableStateOf<String?>(null) }
    val selectedArtist = artists.firstOrNull { it.id == selectedArtistId }
    val artistToRename = artists.firstOrNull { it.id == renameArtistId }
    val artistToEditAlbums = artists.firstOrNull { it.id == editArtistAlbumsId }
    LaunchedEffect(selectedArtistId, artists) {
        if (selectedArtistId != null && selectedArtist == null) selectedArtistId = null
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        if (!albumDetailOpen) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_library_wordmark),
                contentDescription = "音乐库",
                modifier = Modifier.height(24.dp),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onImport, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = "导入音乐")
            }

        }
        if (importing && preparingAlbumIds.isEmpty()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
        }



        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            divider = {},
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("播放列表 ${playlist.size}", fontSize = 14.sp, maxLines = 1) },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("歌手 ${artists.size}", fontSize = 14.sp) },
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("专辑库 $albumCount", fontSize = 14.sp) },
            )
        }
        Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (selectedTab) {
                0 -> Column(modifier = Modifier.fillMaxSize()) {
                    PlaylistBar(
                        playlists = playlists,
                        activePlaylistId = activePlaylistId,
                        onSelect = viewModel::selectPlaylist,
                        onCreate = viewModel::createPlaylist,
                        onRename = viewModel::renamePlaylist,
                    )
                    FilteredPlaylistView(
                        entries = playlist,
                        currentIndex = currentIndex,
                        currentKey = currentPlayableId,
                        isPlaying = isPlaying,
                        isPageActive = isPageActive && selectedTab == 0,
                        onTogglePlay = { FeedbackController.playPause(); viewModel.togglePlay() },
                        playbackMode = playbackMode,
                        onPlay = viewModel::playPlaylistItem,
                        onDelete = viewModel::removePlaylistItem,
                        onMove = viewModel::movePlaylistItemByKey,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
                1, 2 -> {
                    val artistFilter = selectedArtist.takeIf { selectedTab == 1 }
                    if (selectedTab == 1 && artistFilter == null) {
                        ArtistLibraryView(
                            artists = artists,
                            onSelect = { selectedArtistId = it },
                            onCreateArtist = { showCreateArtist = true },
                            onRenameArtist = { renameArtistId = it.id },
                            onEditArtistAlbums = { editArtistAlbumsId = it.id },
                            onReorderArtists = viewModel::reorderArtists,
                            isPageActive = isPageActive && selectedTab == 1,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        UnifiedAlbumsView(
                            tracks = tracks,
                            cueAlbums = cueAlbums,
                            albumCustomizations = albumCustomizations,
                            folderAlbumTitles = folderAlbumTitles,
                            preparingAlbumIds = preparingAlbumIds,
                            preparingProgress = preparingProgress,
                            onRenameAlbum = viewModel::renameAlbum,
                            onToggleAlbumStarred = { FeedbackController.confirm(); viewModel.toggleAlbumStarred(it) },
                            onReorderAlbums = viewModel::reorderAlbums,
                            playlistKeys = playlistKeySet,
                            onAddToPlaylist = { FeedbackController.confirm(); viewModel.addToPlaylist(it) },
                            currentLocalIndex = currentIndex,
                            activeCueAlbumId = activeCueAlbumId,
                            activeCueTrackIndex = activeCueTrackIndex,
                            isPlaying = isPlaying,
                            onTogglePlay = { FeedbackController.playPause(); viewModel.togglePlay() },
                            onPlayLocal = viewModel::playTrack,
                            onPlayCue = viewModel::playAlbumTrack,
                            onDeleteLocal = viewModel::removeLocalAlbum,
                            onDeleteCue = viewModel::removeAlbum,
                            onDetailChange = { albumDetailOpen = it },
                            isPageActive = isPageActive && (selectedTab == 2 || artistFilter != null),
                            artistName = artistFilter?.name,
                            artistAlbumIds = artistFilter?.albumIds,
                            onBackToArtists = { selectedArtistId = null },
                            onRenameArtist = { renameArtistId = artistFilter?.id },
                            onEditArtistAlbums = { editArtistAlbumsId = artistFilter?.id },
                            onRemoveArtistAlbum = { albumId ->
                                artistFilter?.let { artist ->
                                    viewModel.setArtistAlbums(artist.id, artist.albumIds - albumId)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
    if (showCreateArtist) {
        ArtistNameDialog(
            title = "新建歌手",
            initialName = "",
            confirmLabel = "创建",
            onDismiss = { showCreateArtist = false },
            onConfirm = { name ->
                val id = viewModel.createArtist(name)
                if (id != null) {
                    selectedArtistId = id
                    editArtistAlbumsId = id
                }
                id != null
            },
        )
    }
    artistToRename?.let { artist ->
        ArtistNameDialog(
            title = "重命名歌手",
            initialName = artist.name,
            confirmLabel = "保存",
            onDismiss = { renameArtistId = null },
            onConfirm = { name -> viewModel.renameArtist(artist.id, name) },
        )
    }
    artistToEditAlbums?.let { artist ->
        ArtistAlbumsDialog(
            artist = artist,
            albums = artistAlbumOptions,
            onDismiss = { editArtistAlbumsId = null },
            onSave = { ids -> viewModel.setArtistAlbums(artist.id, ids) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RadioPage(
    viewModel: MusicViewModel,
    pagerState: PagerState,
) {
    if (MingJianPerf.enabled) SideEffect { MingJianPerf.count("radio_page_recompose") }
    val savedStations by viewModel.savedStations.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val radioSearching by viewModel.radioSearching.collectAsStateWithLifecycle()
    val radioError by viewModel.radioError.collectAsStateWithLifecycle()
    val currentRadioUrl by viewModel.currentRadioUrl.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by viewModel.isBuffering.collectAsStateWithLifecycle()
    var radioView by rememberSaveable { mutableIntStateOf(if (savedStations.isEmpty()) 0 else 1) }
    var radioQuery by rememberSaveable { mutableStateOf("") }
    var showManualRadio by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage, radioView, radioQuery) {
        if (pagerState.currentPage == 2 && radioView == 0) {
            delay(600)
            viewModel.searchRadio(radioQuery)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_radio_wordmark),
                contentDescription = "网络电台",
                modifier = Modifier.height(24.dp),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    radioView = 1
                    showManualRadio = true
                },
                modifier = Modifier.size(48.dp),
            ) { Icon(Icons.Rounded.Add, contentDescription = "手动添加直播地址") }
        }
        RadioView(
            view = radioView,
            onView = {
                radioView = it
                if (it == 0) showManualRadio = false
            },
            query = radioQuery,
            onQuery = { radioQuery = it },
            searching = radioSearching,
            error = radioError,
            results = searchResults,
            saved = savedStations,
            currentRadioUrl = currentRadioUrl,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            onTogglePlay = { FeedbackController.playPause(); viewModel.togglePlay() },
            onPlay = viewModel::playRadio,
            onSave = viewModel::saveRadio,
            onDelete = viewModel::removeRadio,
            isPageActive = pagerState.currentPage == 2,
            onMove = viewModel::moveRadioStationByUrl,
            manualVisible = showManualRadio,
            onManualVisibleChange = { showManualRadio = it },
            manualEntryWhenHidden = false,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsPage(
    viewModel: MusicViewModel,
    externalConfigBackup: ExternalConfigBackup,
    onBack: () -> Unit,
) {
    val playbackError by viewModel.playbackError.collectAsStateWithLifecycle()
    val apeCacheBytes by viewModel.apeCacheBytes.collectAsStateWithLifecycle()
    var showClearLibraryConfirmation by rememberSaveable { mutableStateOf(false) }
    var showClearApeCacheConfirmation by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refreshApeCacheSize() }
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "未知版本" }
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.padding(start = 8.dp).weight(1f)) {
                Text("设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "本机数据、关于与异常诊断",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (playbackError != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        playbackError.orEmpty(),
                        modifier = Modifier.weight(1f).padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.sp,
                    )
                    IconButton(onClick = viewModel::clearError) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭提示")
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("本机数据与网络", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text(
                    "音乐库、电台收藏和 LRC 歌词仅保存在本机，识别模型随 App 内置。电台搜索和播放需要联网，模型无需下载；实时字幕使用 sherpa-onnx 在设备处理音频，不采集麦克风，也不上传电台音频。",
                    modifier = Modifier.padding(top = 5.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                TextButton(
                    onClick = { showClearLibraryConfirmation = true },
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text("清空音乐库记录", color = MaterialTheme.colorScheme.error)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "APE 播放缓存：${formatCacheBytes(apeCacheBytes)}",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    TextButton(onClick = { showClearApeCacheConfirmation = true }) {
                        Text("清理")
                    }
                }
            }
        }
        InteractionFeedbackSettingsSection()
        ExternalConfigBackupSettingsSection(externalConfigBackup, viewModel)
        AsrSettingsSection(viewModel)
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("关于鸣涧", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text(
                    "Jetpack Compose + Media3 · $versionName",
                    modifier = Modifier.padding(top = 5.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                Text(
                    "sherpa-onnx：Apache-2.0；ONNX Runtime：MIT。许可与第三方声明已打包在 assets/licenses。",
                    modifier = Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                )
            }
        }
        PlaybackDiagnosticsSection()
        CrashReportSection()
        Spacer(Modifier.height(16.dp))
    }
    if (showClearApeCacheConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearApeCacheConfirmation = false },
            title = { Text("清理 APE 播放缓存？") },
            text = { Text("只删除已转换的 FLAC 临时缓存，不删除音乐原文件；下次播放 APE 会重新转换。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearApeCache()
                    showClearApeCacheConfirmation = false
                }) { Text("确认清理", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearApeCacheConfirmation = false }) { Text("取消") }
            },
        )
    }
    if (showClearLibraryConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearLibraryConfirmation = false },
            title = { Text("清空歌曲和 CUE 专辑记录？") },
            text = { Text("不删除手机原文件，保留网络电台。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearLibrary()
                        showClearLibraryConfirmation = false
                    },
                ) { Text("确认清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearLibraryConfirmation = false }) { Text("取消") }
            },
        )
    }
}

private fun formatCacheBytes(bytes: Long?): String = when {
    bytes == null -> "计算中…"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    bytes < 1024L * 1024L * 1024L -> "${bytes / (1024L * 1024L)} MB"
    else -> String.format(java.util.Locale.getDefault(), "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

@Composable
private fun InteractionFeedbackSettingsSection() {
    val context = LocalContext.current
    val preferences = remember(context.applicationContext) {
        context.applicationContext.getSharedPreferences("interaction_feedback", Context.MODE_PRIVATE)
    }
    var haptics by rememberSaveable {
        mutableStateOf(preferences.getBoolean("haptics_enabled", true))
    }
    var completionSound by rememberSaveable {
        mutableStateOf(preferences.getBoolean("completion_sound_enabled", false))
    }
    var backgroundNotification by rememberSaveable {
        mutableStateOf(
            preferences.getBoolean("background_completion_notifications", true),
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("交互反馈", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            FeedbackSwitchRow(
                title = "触感反馈",
                description = "播放、收藏、排序和导入结果",
                checked = haptics,
            ) {
                haptics = it
                FeedbackController.setHapticsEnabled(it)
            }
            FeedbackSwitchRow(
                title = "完成提示音",
                description = "仅导入完成时播放；播放/电台/字幕时自动静音",
                checked = completionSound,
            ) {
                completionSound = it
                FeedbackController.setCompletionSoundEnabled(it)
            }
            FeedbackSwitchRow(
                title = "后台完成通知",
                description = "App 在后台时只发通知，不振动、不播音",
                checked = backgroundNotification,
            ) {
                backgroundNotification = it
                FeedbackController.setBackgroundNotificationsEnabled(it)
            }
            Row {
                TextButton(
                    onClick = { FeedbackController.confirm() },
                    enabled = haptics,
                ) { Text("试触感") }
                TextButton(
                    onClick = { FeedbackController.completionSound(force = true) },
                    enabled = completionSound,
                ) { Text("试听提示音") }
            }
        }
    }
}

@Composable
private fun FeedbackSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp)
            Text(
                description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ExternalConfigBackupSettingsSection(manager: ExternalConfigBackup, viewModel: MusicViewModel) {
    val state by manager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var showRestoreConfirmation by rememberSaveable { mutableStateOf(false) }
    var showBackupOverwriteConfirmation by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("卸载后保留的配置备份", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(
                manager.relativePath,
                modifier = Modifier.padding(top = 6.dp),
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
            )
            Text(
                when {
                    !state.supported -> "仅支持 Android 11（API 30）及以上"
                    state.busy -> "正在处理备份操作…"
                    !state.authorized -> "未授权，未访问公共目录"
                    state.awaitingRestore -> "检测到旧备份 · 等待恢复，不会自动覆盖"
                    state.autoBackupEnabled -> "所有文件访问已授权 · 自动备份已开启"
                    else -> "所有文件访问已授权 · 自动备份未开启"
                },
                modifier = Modifier.padding(top = 4.dp),
                color = if (state.supported) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
            )
            if (state.message.isNotBlank()) {
                Text(
                    state.message,
                    modifier = Modifier.padding(top = 5.dp),
                    color = if (state.message.startsWith("备份失败") ||
                        state.message.startsWith("恢复失败") ||
                        state.message.startsWith("无法")
                    ) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
            state.lastBackupAt?.let { timestamp ->
                Text(
                    "最近成功备份：${formatDiagnosticTime(timestamp)}",
                    modifier = Modifier.padding(top = 3.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            if (state.supported) {
                if (!state.authorized) {
                    TextButton(
                        onClick = { launchExternalBackupAccessSettings(context, manager) },
                        enabled = !state.busy,
                    ) { Text("开启所有文件访问并启用备份") }
                } else if (!state.autoBackupEnabled) {
                    TextButton(
                        onClick = manager::enableAutoBackup,
                        enabled = !state.busy,
                    ) { Text("启用自动备份") }
                }
                if (state.autoBackupEnabled) {
                    TextButton(
                        onClick = manager::disableAutoBackup,
                        enabled = !state.busy,
                    ) { Text("停用自动备份（保留备份文件）") }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = {
                            if (state.awaitingRestore) showBackupOverwriteConfirmation = true
                            else manager.backupNow()
                        },
                        enabled = state.authorized && !state.busy,
                    ) { Text("立即备份") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { showRestoreConfirmation = true },
                        enabled = state.authorized && !state.busy,
                    ) { Text("恢复备份") }
                }
            }
            Text(
                "只备份音乐库、播放列表、电台、命名/关联和 LRC 等配置，不复制或修改音频，也不保存播放进度。仅保留最新一份，恢复会覆盖当前配置。",
                modifier = Modifier.padding(top = 5.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            Text(
                "系统“所有文件访问”授权范围较大，本功能只读写上述 JSON。卸载不会删除它，但卸载会撤销文件访问和原音乐文件夹的 SAF 授权；重装后需重新授权两者，才能恢复配置并继续读取原文件。JSON 含文件名、URI 和电台地址，请勿分享给不可信来源。",
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }

    if (showBackupOverwriteConfirmation) {
        AlertDialog(
            onDismissRequest = { showBackupOverwriteConfirmation = false },
            title = { Text("用当前空配置覆盖旧备份？") },
            text = { Text("检测到公共目录已有备份。只有确认不再需要恢复它，才继续立即备份。") },
            confirmButton = {
                TextButton(onClick = {
                    showBackupOverwriteConfirmation = false
                    manager.backupNow(overwriteConfirmed = true)
                }) { Text("确认覆盖", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showBackupOverwriteConfirmation = false }) { Text("取消") }
            },
        )
    }

    if (showRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmation = false },
            title = { Text("从公共目录恢复配置？") },
            text = {
                Text("将用 ${manager.relativePath} 覆盖当前白名单配置，然后重新载入界面。不会删除或修改音频，也不会恢复播放进度。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showRestoreConfirmation = false
                    val onRestored: (() -> Unit)? = activity?.let { currentActivity ->
                        {
                            viewModel.reloadRestoredConfiguration()
                            currentActivity.recreate()
                        }
                    }
                    manager.restoreNow(onRestored)
                }) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmation = false }) { Text("取消") }
            },
        )
    }
}

private fun launchApplicationPermissionSettings(context: Context) {
    val intent = Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
    if (context.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun launchExternalBackupAccessSettings(
    context: Context,
    manager: ExternalConfigBackup,
) {
    if (!manager.preparePermissionRequest()) return
    val intents = listOf(
        Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ),
        Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ),
    )
    for (intent in intents) {
        try {
            if (context.findActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        } catch (_: Exception) {
            // Some devices omit the app-specific page; try the general page next.
        }
    }
    manager.permissionSettingsFailed()
}

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        val base = current.baseContext
        if (base === current) break
        current = base
    }
    return null
}

@Composable
private fun AsrSettingsSection(viewModel: MusicViewModel) {
    val modelState by viewModel.asrModelState.collectAsStateWithLifecycle()
    val downloading = modelState.status == AsrModelStatus.DOWNLOADING
    val ready = modelState.status == AsrModelStatus.READY
    val transcriptionEnabled by viewModel.transcriptionEnabled.collectAsStateWithLifecycle()
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "本机实时字幕 · sherpa-onnx",
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
            )
            Text("实时字幕", modifier = Modifier.padding(top = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                if (transcriptionEnabled) "已在电台播放页开启，播放时在本机识别"
                else "已关闭；可在电台播放页的实时字幕栏开启",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            Text(
                modelState.message,
                modifier = Modifier.padding(top = 5.dp),
                color = if (modelState.status == AsrModelStatus.ERROR) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            if (downloading) {
                if (modelState.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { modelState.progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
            Text(
                if (modelState.bundled) {
                    "small 中英流式模型已随 App 内置，无需下载。识别完全在设备进行且仅前台运行，后台释放识别器但不停止电台；背景乐、多人重叠和噪声会降低准确率。"
                } else {
                    "small 中英流式模型约 60MB，建议 Wi-Fi。识别完全在设备进行且仅前台运行，后台释放识别器但不停止电台；背景乐、多人重叠和噪声会降低准确率。"
                },
                modifier = Modifier.padding(top = 7.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            if (!ready && !downloading) {
                TextButton(onClick = viewModel::downloadAsrModel) { Text("下载本机识别模型") }
            } else if (ready && !modelState.bundled) {
                TextButton(onClick = viewModel::deleteAsrModel) { Text("删除模型并关闭字幕") }
            } else if (modelState.bundled) {
                Text(
                    "可在电台播放页关闭实时字幕；内置模型不能单独删除。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            Text(
                "测试提示：模型权重许可尚需单独确认，不能据此视为已获商用授权。",
                modifier = Modifier.padding(top = 2.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun PlaybackDiagnosticsSection() {
    val context = LocalContext.current
    var events by remember { mutableStateOf(PlaybackDiagnostics.events(context)) }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("播放中断诊断", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(
                "记录音频焦点、输出设备、外部控制、播放错误和内存压力。只保留最近 20 条，不记录歌曲名、电台地址或音频。",
                modifier = Modifier.padding(top = 5.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            if (events.isEmpty()) {
                Text(
                    "暂无中断记录。若再次停止播放，请回到这里点“刷新”。",
                    modifier = Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            } else {
                events.take(4).forEach { event ->
                    Column(modifier = Modifier.padding(top = 9.dp)) {
                        Text(
                            "${formatDiagnosticTime(event.timestamp)} · ${event.category}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            event.detail,
                            modifier = Modifier.padding(top = 2.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { events = PlaybackDiagnostics.events(context) }) { Text("刷新") }
                if (events.isNotEmpty()) {
                    TextButton(onClick = {
                        PlaybackDiagnostics.clear(context)
                        events = emptyList()
                    }) { Text("清除") }
                }
            }
        }
    }
}

private fun formatDiagnosticTime(timestamp: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.getDefault())
        .format(java.util.Date(timestamp))

@Composable
private fun CrashReportSection() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var report by remember { mutableStateOf(CrashReporter.latestReport(context)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var copied by rememberSaveable { mutableStateOf(false) }
    var clearFailed by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("异常诊断", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(
                if (report == null) "暂无 App 自记录异常；旧系统日志需通过 logcat 读取。"
                else "检测到本机保存的异常日志，可复制后发来分析。",
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            report?.let { currentReport ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "查看") }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(currentReport))
                        copied = true
                    }) { Text(if (copied) "已复制" else "复制日志") }
                    TextButton(onClick = {
                        clearFailed = !CrashReporter.clearAll(context)
                        if (!clearFailed) {
                            report = null
                            expanded = false
                        }
                    }) { Text("清除") }
                }
                if (clearFailed) {
                    Text(
                        "部分异常文件未能删除，请稍后重试或在系统设置中清除应用数据。",
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
                if (expanded) {
                    Text(
                        currentReport.take(2400),
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportBottomPanel(
    enabled: Boolean,
    onDismiss: () -> Unit,
    onFiles: () -> Unit,
    onCueFolder: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable(
                enabled = enabled,
                onClick = onDismiss,
            ),
        )
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("导入音乐", modifier = Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss, enabled = enabled) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭导入面板")
                    }
                }
                ImportOption(
                    title = "选择音频文件",
                    description = "MP3 / WAV / FLAC 等，支持多选",
                    icon = { Icon(Icons.Rounded.MusicNote, contentDescription = null) },
                    enabled = enabled,
                    onClick = onFiles,
                )
                ImportOption(
                    title = "选择专辑文件夹",
                    description = "普通音频或 CUE，读取同目录封面",
                    icon = { Icon(Icons.Rounded.Album, contentDescription = null) },
                    enabled = enabled,
                    onClick = onCueFolder,
                )
                Text(
                    "看不到文件时，请在系统选择器侧栏进入“内部存储”。Android/data、Android/obb 和其他应用私有目录无法读取。",
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}

@Composable
private fun ImportOption(
    title: String,
    description: String,
    icon: @Composable () -> Unit,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(modifier = Modifier.padding(9.dp)) { icon() }
            }
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    description,
                    modifier = Modifier.padding(top = 3.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}

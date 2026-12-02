package com.dsh.musicplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

internal data class ArtistAlbumOption(
    val id: String,
    val title: String,
    val artist: String,
    val trackCount: Int,
)

internal fun artistAlbumOptions(
    tracks: List<TrackItem>,
    cueAlbums: List<CueAlbum>,
    customizations: Map<String, AlbumCustomization>,
): List<ArtistAlbumOption> {
    val local = groupAlbums(tracks).map { album ->
        val id = "local:${album.id}"
        val names = localAlbumArtistNames(album.indexes.map { tracks[it] })
        ArtistAlbumOption(
            id = id,
            title = customizations[id]?.title?.takeIf { it.isNotBlank() } ?: album.name,
            artist = if (names.size > 1) names.joinToString(" / ") else album.artist,
            trackCount = album.indexes.size,
        )
    }
    val cue = cueAlbums.map { album ->
        val id = "cue:${album.id}"
        val names = cueAlbumArtistNames(album)
        ArtistAlbumOption(
            id = id,
            title = customizations[id]?.title?.takeIf { it.isNotBlank() } ?: album.title,
            artist = if (names.size > 1) names.joinToString(" / ") else album.artist,
            trackCount = album.tracks.size,
        )
    }
    return (local + cue).sortedWith(
        compareBy<ArtistAlbumOption> { it.title.lowercase(Locale.getDefault()) }.thenBy { it.id },
    )
}

@Composable
internal fun ArtistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("歌手名称") },
                    placeholder = { Text("输入 1–80 个字符") },
                    singleLine = true,
                    isError = error != null,
                )
                error?.let {
                    Text(
                        it,
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    "只修改鸣涧内的显示名称，不修改音频标签。",
                    modifier = Modifier.padding(top = 10.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = name.trim()
                if (trimmed.isEmpty() || trimmed.length > 80) {
                    error = "请输入 1–80 个字符的歌手名称"
                } else if (onConfirm(trimmed)) {
                    onDismiss()
                } else {
                    error = "该歌手已存在，或当前歌手无法重命名"
                }
            }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun ArtistAlbumsDialog(
    artist: ArtistSummary,
    albums: List<ArtistAlbumOption>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Boolean,
) {
    var selectedIds by remember(artist.id, artist.albumIds) { mutableStateOf(artist.albumIds) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("关联专辑 · ${artist.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "勾选属于这位歌手的专辑；取消勾选会移除应用内关联。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                if (albums.size > 1) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { selectedIds = albums.mapTo(linkedSetOf()) { it.id } }) {
                            Text("全选")
                        }
                        TextButton(onClick = { selectedIds = emptySet() }) { Text("清空") }
                    }
                }
                if (albums.isEmpty()) {
                    Text(
                        "还没有可关联的专辑，请先导入专辑文件夹或 CUE。",
                        modifier = Modifier.padding(vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                        items(albums, key = { it.id }) { album ->
                            val checked = album.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - album.id else selectedIds + album.id
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (checked) selectedIds - album.id else selectedIds + album.id
                                    },
                                )
                                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                                    Text(
                                        album.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        "${album.artist} · ${album.trackCount} 首",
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
        },
        confirmButton = {
            TextButton(onClick = { if (onSave(selectedIds)) onDismiss() }) {
                Text("保存（${selectedIds.size}）")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

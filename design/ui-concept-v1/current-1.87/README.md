# 当前实现界面快照 · 1.87

本目录按当前 `1.87-native` 的 Jetpack Compose 结构重绘，用于让 `ui-concept-v1` 里的旧概念稿和当前实现对齐。

- 不是真机截图：当前测试机 Android 10 的截图通道受系统限制，无法稳定采集。
- 不是 v2 新设计方案：没有网格视图、播放页氛围背景、设置折叠等尚未实现的内容。
- 竖屏 10 张，横屏 3 张；横屏按当前 `MainNavigationRail + MainPages` 布局绘制。
- 重新生成：`python3 render_current_ui.py`。

| 文件 | 界面 |
| --- | --- |
| 01-player.png | 播放页 |
| 02-library-albums.png | 音乐库 · 专辑库（列表） |
| 03-library-playlist.png | 音乐库 · 播放列表 |
| 04-library-artists.png | 音乐库 · 歌手 |
| 05-album-detail.png | 专辑详情 |
| 06-radio-search.png | 电台 · 搜索 |
| 07-radio-mine.png | 电台 · 我的电台 |
| 08-import.png | 导入音乐底部面板 |
| 09-subtitle.png | 实时字幕 |
| 10-settings.png | 设置 |
| 11-landscape-player.png | 横屏 · 播放页 |
| 12-landscape-library.png | 横屏 · 音乐库 |
| 13-landscape-radio.png | 横屏 · 电台 |

## 与旧概念稿的关系

`ui-concept-v1` 根目录的 `01-playback.png` 到 `05-landscape.png` 是 1.20 时期的概念方向，保留作历史；当前实现以本目录为准。

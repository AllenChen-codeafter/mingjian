# 鸣涧播放中断与性能可靠性专项

## 结论先行

“打开资源消耗较大的应用后经常停止播放”不是一个可以由单一性能参数解释的问题。当前源码已具备 MediaSessionService、`mediaPlayback` 前台服务类型、Media3 通知链路、`WAKE_LOCK` 和 `C.WAKE_MODE_NETWORK`。Activity 销毁时只释放 MediaController，不释放 ExoPlayer；未发现页面离开就主动停止播放器的代码。

因此不能靠盲目增大 buffer、关闭音频焦点、申请 `largeHeap` 或忽略所有错误来宣称修复。优先区分：

1. 其他应用申请音频焦点，Media3 按规则暂停、降低音量或等待焦点恢复。
2. 系统/OEM 在内存压力或后台管控下终止进程/服务。
3. 网络电台连接失败或超时。
4. 耳机/蓝牙输出路径变化触发防外放暂停。
5. 通知栏、锁屏、蓝牙或其他媒体控制器发送暂停。
6. 真正的解码、音频渲染或主线程性能故障。

在用户手机上尚未取得中断事件前，以上都只是候选原因，不指定“根因已经确定”。

## 已核对的代码与 Media3 1.5.1 行为

- `PlaybackHost.kt`：进程级 ExoPlayer；`setAudioAttributes(..., true)` 启用自动音频焦点；`setHandleAudioBecomingNoisy(true)`；`setWakeMode(C.WAKE_MODE_NETWORK)`。
- `PlaybackService.kt`：MediaSessionService 持有 MediaSession，播放器不属于某个 Compose 页面。
- `AndroidManifest.xml`：Service 声明 `foregroundServiceType="mediaPlayback"`，并声明前台服务、媒体播放前台服务和唤醒权限。
- `ComposeMainActivity.kt`：只在 `onDestroy()` 释放 MediaControllerFuture，不调用 `player.stop()` 或 `player.release()`。
- 对本项目实际依赖的 Media3 1.5.1 AAR 字节码核对：`MediaSessionService.onTaskRemoved()` 仅在播放不在前台持续状态时 `stopSelf()`；正在持续播放时不会因为该回调直接暂停。
- Media3 音频焦点源码路径：永久丢失焦点会停止播放；暂时丢失会先抑制播放，焦点恢复时可继续；`AUDIO_BECOMING_NOISY` 可触发防外放暂停。公共 Player API 虽定义 `SUPPRESSED_TOO_LONG`，但本版本 `ExoPlayerImpl` 未找到实际触发点，不能将其列为已知根因。只有实际事件才能判断命中路径。

官方参考：

- [MediaSessionService API](https://developer.android.com/reference/androidx/media3/session/MediaSessionService)
- [Jetpack Media3 后台播放架构](https://developer.android.com/media/media3)
- [Android 音频焦点](https://developer.android.com/media/optimize/audio-focus)

## 本轮实现

### 1. 进程级中断诊断

诊断监听从页面 ViewModel 的生命周期问题中分离，放入 `PlaybackService`。页面不可见时仍记录：

- 永久/暂时音频焦点丢失和抑制过久；
- 输出设备变化；
- 外部媒体控制、普通暂停请求、媒体结束；
- 播放错误及 Media3 错误代码；
- 任务移除、低内存和严重内存压力回调；
- 上次处于播放状态但没有记录正常停止，下次启动时标记“可能异常结束”。

设置页新增“播放中断诊断”，可刷新、查看最近 4 条、清除；底层最多保留 20 条。只保存时间、类别和说明，不保存歌曲名、电台地址、账号或音频。

限制：系统直接强杀进程时不保证收到 `onDestroy()` 或低内存回调；“上次未正常结束”也可能来自强制停止、重启或测试安装，不能单独作为系统回收的确定证据。

### 2. 电台有界自动重连

仅满足全部条件时重试：

- 当前媒体使用 HTTP/HTTPS；
- 用户仍希望播放；
- 错误为 `ERROR_CODE_IO_NETWORK_CONNECTION_FAILED` 或 `ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT`；
- 当前没有排队中的重试。

最多 3 次，延迟分别为 2、4、6 秒；调用 `prepare()` 保留当前媒体。暂停、切换媒体或用户重新播放时取消并重置。不会重试本地文件、解码错误或所有 HTTP 状态错误，不会无限循环。成功恢复 `isPlaying` 后清除旧播放错误提示。

### 3. ASR 前台资源限制

实时字幕是前台可见功能，不应在后台持续占用模型内存和 CPU。Activity `onStart/onStop` 通知 ViewModel；后台停止并释放 sherpa-onnx 识别器，回前台后按当前电台状态重新启动。音乐 Service 和 ExoPlayer 不随 ASR 停止。

这项优化是避免新版增加资源压力，不代表旧版停止由 ASR 导致；旧版没有部署 ASR。

## 真机验收矩阵

| 场景 | 预期与判定 |
| --- | --- |
| 本地歌曲 + 打开无声大型应用 | 若停止，查看是否有音频焦点、普通暂停、任务/内存记录；无事件且通知消失，再优先查进程回收。 |
| 本地歌曲 + 视频/游戏发声 | 焦点事件符合系统规则；永久焦点不自动抢回，短暂焦点应能恢复。 |
| 播放中从最近任务移除 | 记录任务回调；持续前台播放按 Media3 默认逻辑应继续。 |
| 电台播放中断网再恢复 | 连接失败/超时时最多 3 次重连；记录每次尝试，成功后继续并清除旧错误。 |
| 电台 + ASR 开启后切后台 | 电台继续；识别器停止。回前台后识别可重新启动，不承诺后台字幕。 |
| 耳机/蓝牙输出变化 | 若记录 `AUDIO_BECOMING_NOISY`，属于防外放暂停。 |
| 通知栏/蓝牙暂停 | 记录外部媒体控制或普通暂停，不能误判为性能不足。 |
| 进程被强制结束后重开 | 可出现“上次未正常结束”；不自动在未知时间恢复声音。 |

## 尚未承诺解决的部分

- 未获得用户实际中断记录前，不能声称根因已消除。
- 未实现进程被杀后的队列/进度恢复和自动续播；需要单独设计持久化、用户意图与后台启动策略。
- 未改变永久音频焦点规则，未允许音乐与其他应用永久混音。
- 未申请忽略电池优化；OEM 后台白名单需用户在系统设置中确认，不能由代码强制。
- 未证明 CPU、内存、解码器或音频 underrun 是瓶颈；需要真机事件和必要的性能采样。
- 网络重连只覆盖连接失败/超时，不覆盖所有服务器、DNS、TLS 或解码故障。

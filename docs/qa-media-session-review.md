# 鸣涧 Android 1.7 MediaSession 与发布候选 QA 复审

- 日期：2026-11-28
- 对象：`versionCode 8` / `versionName 1.7` 当前稳定快照
- 范围：MediaSession 服务生命周期、系统控制与 ViewModel 同步、本地/CUE/电台切换、CUE 重导、日志清除、R8 与签名
- 约束：只写本文；未改源码或测试，未运行 Gradle，未安装 APK、未操作手机
- 证据口径：**代码事实**来自当前源码；**静态风险**仍需真机验证；**构建通过**只能依据 lead 的最终组合任务结果，不能由旧产物推断

## 1. 复审结论

**初版发现的播放状态恢复、系统电台切台、系统进度/模式同步、删除非当前电台、controller 失败提示和日志清除问题，当前均已有针对性代码修复，静态复审未发现新的未处理播放 P0/P1。**

但当前仍不能直接签署“1.7 可发布”：

1. 最终组合构建尚在执行，编译、androidTest 编译、lint、R8、APK/AAB 不能提前记为通过。
2. 生产签名仍缺外部证书与产物证据；无签名环境时允许 unsigned 是本地检查能力，不是生产发布资格。
3. 进程死亡后的媒体恢复明确未实现；所有服务化行为仍需 Android 版本与真机控制器矩阵验收。

## 2. 构建证据状态

lead 正在执行最终组合任务 `bash-45cda179c9af4930`，范围包括 test、androidTest compile、lint、assembleDebug、assembleRelease、bundleRelease。**本报告完成静态复审时结果尚待回传，因此全部标记为“执行中/未证实”，不写成功。**

复审中两处构建脚本/源码语法问题已先报告并修复：

- `MusicViewModel.kt:328-341`：CUE 重导的 `when`、外层 `try`、`catch/finally` 括号现已配对。
- `android/app/build.gradle:14-18`：部分签名环境变量的 `if` 已在 `android {}` 前正确关闭。

磁盘既有 `app-release-unsigned.apk` / `app-release.aab` 不能作为本轮证据；复审期间读取到的 `android/app/build/outputs/apk/release/output-metadata.json:14-16` 仍指向旧 **1.6 / versionCode 7** 产物。

## 3. P0

**当前源码没有已知未处理的 P0；最终构建门禁仍未闭合。** 若最终组合因 Kotlin、Gradle、R8、资源或打包失败，则该候选构建仍为 P0 阻断，必须修复后重新跑完整组合，不能沿用旧 APK/AAB。

## 4. P1

### P1-01（发布门禁）：尚无正式签名产物与证书链证据

- **标记：配置代码事实 + 待发布执行项；不是声称所有 release 都必须禁止本地 unsigned 构建。**
- **代码事实：** `android/app/build.gradle:7-16` 从四个 `MINGJIAN_RELEASE_*` 读取签名，部分非空但不完整会直接 `GradleException`，且错误文本不包含密码；`app/build.gradle:33-42,49-55` 只有四项齐全才关联 release signingConfig。四项全缺时仍可生成 unsigned 检查包。
- **复现路径：** 四项全缺时 release 可继续 unsigned；这与“正式签名已验收”是不同状态。只配置部分变量现在会提前失败，初版“部分配置也静默通过”的问题已修复。
- **验收标准：** 用受控上传密钥生成正式 AAB/APK，独立核验证书指纹、包名、versionCode、签名链和旧版升级路径；确认不是 Debug 签名。四项全缺、任缺一项、空值、错误密钥路径均应有符合 lane 定义的安全提示，不能泄露秘密。

### 播放 P1 修复复核

以下初版 P1 已关闭到“**静态修复，待真机**”状态：

| 初版问题 | 当前代码事实与精确位置 | 尚需验收 |
| --- | --- | --- |
| Activity 销毁重进后仍播放但 UI 空白、source 丢失 | `MusicViewModel.kt:163-215` 注册监听并恢复 local/cue/radio、模式、播放态和进度；`MusicViewModel.kt:803-850` 为三类 MediaItem 写入稳定来源前缀；`MusicViewModel.kt:621-625` 只移除 ViewModel listener，不释放共享播放器 | playing/paused × 三类媒体 × finish 重进/不保留活动；标题、封面、索引、LIVE、模式、位置与下一首一致 |
| 系统上下台只操作单个电台，不能遍历列表 | `MusicViewModel.kt:523-558` 建立真实电台 player 队列；`MusicViewModel.kt:685-699` App 上下台也直接操作同一队列；`MusicViewModel.kt:730-744` 从当前 MediaItem 同步 URL 和标题 | App、通知、蓝牙、系统媒体控制均切换正确 URL，搜索/收藏与循环边界不串队列 |

## 5. P2

### P2-01：进程死亡后的播放恢复明确未实现

- **标记：代码事实与产品范围缺口；同进程 Activity 重建恢复不等于进程恢复。**
- **复现路径：** 播放后由系统回收后台进程 → 再从最近任务或系统媒体入口恢复。内存单例已丢失，Service 新建的是空 player，没有队列、位置和来源的持久化恢复。
- **精确位置：** `PlaybackHost.kt:10-33` 仅持有进程内实例；`PlaybackService.kt:6-24` 只创建/释放 MediaSession，没有 `onPlaybackResumption`；`MusicViewModel.kt:31-38` 持久化媒体库而非播放会话。
- **验收标准：** 若首发不承诺进程恢复，应在发布说明中明确；若承诺，则实现 Media3 播放恢复、来源标识和队列重建。分别验证系统回收、用户强制停止（不应自动重启）和主动退出。

### P2-02：新增/置顶收藏只影响下一次建队顺序

- **标记：代码事实，lead 已确认作为低优先级范围项。**
- **复现路径：** 播放收藏电台队列期间新增收藏或重新收藏使其置顶 → 当前 player 队列不插入/重排该台；下一次 `playRadio` 才按最新收藏列表建队。
- **精确位置：** `MusicViewModel.kt:546-553` 只在 `playRadio` 建队；`MusicViewModel.kt:560-572` `saveRadio` 只更新状态与持久化。相比之下，删除非当前收藏已在 `MusicViewModel.kt:574-596` 同步 `removeMediaItem`。
- **建议与验收：** 明确当前队列是“开始播放时快照”还是实时收藏队列并写清行为；若要求实时，新增/置顶也应同步队列且不打断当前流。验收新增、置顶、删除当前/非当前、队首/队尾和 Activity 重建。

### P2-03：R8 已配置，但 mapping 归档、反混淆和 Release 运行时行为尚无证据

- **标记：配置代码事实 + 待执行项。**
- **精确位置：** `android/app/build.gradle:49-55` 已启用 `minifyEnabled true`、`shrinkResources true` 和 `proguard-android-optimize.txt`；`android/app/proguard-rules.pro:17-21` 保留 SourceFile/行号并重命名源文件属性。
- **风险：** 构建成功不证明 MediaSession、SAF、Compose 或 JSON 在 R8 后运行时正确；保留行号也不能替代 mapping。
- **验收标准：** 归档每次正式构建的 `mapping.txt`、APK/AAB、版本和校验值；制造一条 Release 异常并用对应 mapping 还原；对 Release 执行启动、导入、本地/CUE/电台播放和系统媒体控制冒烟。

## 6. 其他已修复问题的静态证据

| 项目 | 当前代码事实 | 状态 |
| --- | --- | --- |
| 系统 seek/repeat/shuffle 与 UI 同步 | `MusicViewModel.kt:101-140` 新增位置、repeat、shuffle listener；`MusicViewModel.kt:168-174` 从 player 统一映射模式 | 静态通过，待系统控制器真机验证 |
| MediaController 连接失败被静默吞掉 | `ComposeMainActivity.kt:58-73` 捕获连接异常；`MusicViewModel.kt:612-614` 给出“应用内播放仍可使用”的提示；`ComposeMainActivity.kt:112-115` 释放 future | 静态通过，待模拟绑定失败/重连 |
| 删除非当前 saved 电台仍留在播放队列 | `MusicViewModel.kt:574-596` 倒序删除匹配 mediaId 的 MediaItem，再同步当前电台 | 静态通过，待队列边界真机验证 |
| CUE 重导仍使用旧裁剪队列 | `MusicViewModel.kt:296-307` 当前专辑重导先 stop/clear 再替换；`MusicViewModel.kt:328-341` 提示重新选择分轨并 finally 收尾 | 静态通过，待确认通知消失且旧音频不再出声 |
| clearAll 只删摘要或失败假成功 | `CrashReporter.kt:59-72` 返回摘要与历史文件的实际删除结果；`TwoPageMusicApp.kt:597-611` 成功才清 UI，失败显示错误 | 静态通过，待正常/故障注入验证 |
| 服务与权限 | `PlaybackHost.kt:14-33` 共享 player、音频焦点/becoming noisy/wake mode；`PlaybackService.kt:19-24` 释放 MediaSession；`AndroidManifest.xml:4-8,34-41` FGS、mediaPlayback、通知、WAKE_LOCK 和 intent-filter 齐全 | 配置静态通过，待各 Android 版本后台行为 |
| player 生命周期 | `PlaybackHost.kt:9-33` 明确 process-scoped；Service 不释放共享 player，ViewModel 仅移除自身 listener | 符合当前设计；需观察无 Activity/Session 时闲置 decoder 与资源占用 |

## 7. 真机准入清单

1. Android 8/10/13/14/15：本地、CUE、电台在 playing/paused 下锁屏与后台 30 分钟，检查通知、进度、封面、FGS 和耗电。
2. finish 重进、不保留活动、系统回收、强制停止分别验证；不要把四种生命周期混为一个用例。
3. App、系统通知、蓝牙耳机、有线耳机、Android Auto/系统控制器分别执行播放暂停、上下首、seek、repeat、shuffle。
4. 音频焦点被其他 App 抢占、来电、拔耳机、becoming noisy；确认无双重播放、无状态卡住。
5. 当前 CUE 重导必须停止旧音频并清除通知；非当前 CUE 重导不中断播放。
6. 电台搜索/收藏队列中新增、置顶、删除当前/非当前，确认 URL、标题、UI 与系统控制一致。
7. 通知权限允许、拒绝、不再询问；确认后台播放、任务管理器可见性和停止入口符合系统版本行为。
8. Release R8 包完整冒烟，正式签名包另做证书指纹与升级安装核验。

## 8. Lead 最终集成补记

QA 上文记录的是静态复审完成时点；当时提到的执行任务尚未闭合。Lead 随后修正构建脚本并完成最终验证，最新权威结果为：

- 最终任务 `bash-3dd1a24d57834575`：**BUILD SUCCESSFUL**，包含 `testDebugUnitTest`、`compileDebugAndroidTestJavaWithJavac`、`lintDebug`、`assembleDebug`、`assembleRelease`、`bundleRelease`。
- 测试 XML 汇总 28/28 通过，Lint 0 errors / 13 warnings；Debug 为 1.7-native，Release 为 1.7。
- Release APK/AAB 已成功 R8 打包但仍 unsigned；mapping 已生成。没有把这写成生产签名或真机验收通过。
- 最新包名、权限、SHA-256 和剩余门槛统一见 `docs/release-candidate-1.7.md` 的 Lead 最终核验附录。

因此第 2 节“执行中/未证实”和旧 1.6 产物描述仅作为审计历史保留，不再代表最终候选状态。

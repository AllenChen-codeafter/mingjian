# 鸣涧 Android 1.6 QA 商用就绪审计

- 审计日期：2026-11-28
- 对象：`android/app/build.gradle` 中的 `versionCode 7` / `versionName 1.6`，原生 Compose 入口
- QA 范围：播放、CUE/普通目录导入、专辑与播放列表索引、删除、三页导航、异常记录
- 变更约束：只新增 `android/app/src/test/**` 和本文；未修改主源码，未安装 APK，未操作手机
- 证据级别：**已验证**表示有本次或明确的自动化执行结果；**静态推断**表示代码路径成立，但本轮未在 Android 设备复现，不能写成设备实测结论

## 1. 门禁结论

**本轮 JVM 单元测试门禁通过：28/28，失败 0、错误 0、跳过 0。P1-01 的主源码修复及策略回归已验证；商用完整版仍须明确 P1-02 的首发范围，并完成真实 SAF、播放生命周期与三页导航的设备验收。**

本轮未发现可直接证实的 P0（启动即崩溃、普遍数据破坏、全部不可播放等）。这不等于证明 P0 不存在：设备兼容、真实 SAF provider、音频解码、后台生命周期和崩溃恢复仍未做设备矩阵实测。

P1-02 是 README 已公开的 MediaSession/后台播放缺口，不是本轮新发现的回归；是否作为首发阻断项应由产品范围决定，但不能宣称已经具备完整后台播放能力。

## 2. 基线与本轮测试证据

### 2.1 已有基线（非 QA 本轮重复执行）

lead 已执行 Android 基线构建、lint 和签名核验；QA 按要求没有重复运行 `assembleDebug` 或 `lintDebug`。历史 lint 文本记录为 **0 errors / 13 warnings**，详见 `android/app/build/reports/lint-results-debug.txt`。

历史 `testDebugUnitTest` XML 的时间戳为 2026-11-28T11:23:07～11:23:08，记录为：

| 测试类 | 通过数 | 失败/错误 |
| --- | ---: | ---: |
| `CueParserTest` | 4 | 0 / 0 |
| `CueFileMatcherTest` | 4 | 0 / 0 |
| `DirectoryImportPolicyTest` | 4 | 0 / 0 |
| `AlbumGroupingTest` | 4 | 0 / 0 |
| `ExampleUnitTest`（模板 `2 + 2`） | 1 | 0 / 0 |
| 合计 | **17** | **0 / 0** |

因此“16 项测试”对应 16 项业务测试；磁盘 XML 另有 1 项 Capacitor 模板测试，总计 17。XML 位于 `android/app/build/test-results/testDebugUnitTest/`。这些历史结果不冒充本轮新增测试的执行结果。

### 2.2 本轮新增测试

新增 11 项纯 Kotlin/JUnit 测试，不依赖 Android 设备：

- `CueImportBoundaryTest.kt`：BOM 与命令大小写、`INDEX 00` 预间隙、超过 99 分钟、75 帧换算、秒/帧越界、重复音轨编号、超大时间字段，共 5 项。
- `LibraryFlowRegressionTest.kt`：损坏 CUE 与普通 WAV 混合目录、有效 CUE 镜像/bonus WAV、无扩展名/DSD MIME、交错来源索引、专辑倒序删除、封面与空列表，共 6 项。

执行命令：

```bash
cd /root/workspace/node-ts-starter/android
./gradlew testDebugUnitTest
```

**执行状态：已验证。** lead 代跑返回 exit 0；QA 随后逐个读取本轮 XML 核对：2026-11-28T11:39:07～11:39:08（UTC），共 **28 tests / 0 failures / 0 errors / 0 skipped**。其中新增 `CueImportBoundaryTest` 为 5/5，`LibraryFlowRegressionTest` 为 6/6，既有业务测试 16/16，模板测试 1/1。QA delegated 会话的 bash/terminal 因 `workspace-write` 无可用沙箱后端而被拒绝且禁止提权，因此执行人是 lead，不伪报为 QA 本机执行。

初版回归设计在原 Boolean API 上暴露 P1-01。审计后 lead 将主源码准入参数改为“每个文件是否已成功匹配 CUE 镜像”，QA 同步更新既有与新增测试，避免相同输入出现矛盾预期。最终全绿 XML 位于 `android/app/build/test-results/testDebugUnitTest/TEST-com.dsh.musicplayer.CueImportBoundaryTest.xml` 和 `TEST-com.dsh.musicplayer.LibraryFlowRegressionTest.xml`，同目录其余 5 个测试类 XML 也已刷新。

## 3. P0

本轮没有已证实或高置信度静态可复现的 P0。若后续设备矩阵出现启动崩溃、导入导致原文件破坏、持久化库整体损坏或所有支持格式不可播放，应立即升级为 P0 并停止发布。

## 4. P1

### P1-01（基线问题，已修复并通过 JVM 回归）：任意 CUE 都会屏蔽同目录全部 WAV

- **标记：基线问题为静态推断；修复后的策略与回归测试已验证（纯 JVM，28/28）。真实 SAF 端到端路径尚未设备复现。**
- **复现路径：** 在 1.6 修复前基线中，新建目录，放入可播放的 `ordinary.wav` 与内容损坏的 `broken.cue` → 音乐库 → 导入 → 选择专辑文件夹。另一个路径是有效 CUE 目录中同时放一张 CUE 未引用的独立 WAV。基线中两种情况下 WAV 都不会进入普通专辑；前者还可能只显示 CUE 导入失败，整个目录没有内容。
- **基线精确位置（修复前）：**
  - `android/app/src/main/java/com/dsh/musicplayer/CueImporter.kt:41-45`：只按扩展名收集 `cueFiles`，尚未知道 CUE 是否有效。
  - `CueImporter.kt:45-82`：解析失败仅累计 `failures`。
  - `CueImporter.kt:84-90`：把 `hasCue = cueFiles.isNotEmpty()` 传给所有音频的过滤策略。
  - `android/app/src/main/java/com/dsh/musicplayer/DirectoryImportPolicy.kt:5-9`：只要 `hasCue` 为真就拒绝全部 WAV/WAVE，而不是只拒绝已成功匹配的镜像。
  - `CueImporter.kt:92-96`：专辑与普通音频都为空时抛出失败。
- **根因：** “存在 CUE 文件”被错误等同于“每个 WAV 都是某个有效 CUE 的镜像”；过滤发生在 CUE 解析/匹配之后，却没有使用匹配结果。
- **建议修复：** 先完成所有 CUE 的解析与 WAV 匹配，收集 `referencedWaveUris`，只排除这些 URI；损坏 CUE 的候选 WAV、未被引用的普通 WAV 应按普通目录音频导入。多 CUE 冲突或名称不确定时明确报告，不猜测。
- **回归测试：** `LibraryFlowRegressionTest.损坏 CUE 不应吞掉同目录普通 WAV` 与 `有效 CUE 只排除已匹配镜像并保留 bonus WAV` 分别保护普通 WAV 放行和已匹配镜像排除；既有 `DirectoryImportPolicyTest` 已同步为逐文件的 `isMatchedCueImage` 契约。
- **修复状态：** lead 已在主源码落地按成功匹配 URI 集合过滤的实现（`CueImporter.kt:84-90`、`DirectoryImportPolicy.kt:5-9`）；完整 `testDebugUnitTest` 已全绿。策略级验收通过，SAF 集成验收仍待执行。
- **验收标准：**
  1. `ordinary.wav + broken.cue` 能导入 WAV，同时显示 broken.cue 的失败原因。
  2. `valid.cue + image.wav + bonus.wav` 只把 image.wav 用于 CUE 分轨，bonus.wav 进入普通专辑且不重复。
  3. 多个有效 CUE 各自引用不同 WAV 时，仅排除各自成功匹配的镜像。
  4. 新增及既有 `testDebugUnitTest` 全绿，并补一条 Android SAF 集成测试验证真实 URI 维度。

### P1-02：没有 MediaSession 后台播放服务，进程回收即失去播放能力（已公开的首发范围缺口）

- **标记：静态推断；未做锁屏、后台和进程回收设备实测。**
- **复现路径：** 播放本地歌曲或电台 → 锁屏/切至其他高负载应用 → 系统回收 App 进程。播放引擎只属于 ViewModel，没有独立前台媒体服务承载；重新进入也不会恢复播放队列和位置。
- **精确位置：**
  - `android/app/src/main/java/com/dsh/musicplayer/MusicViewModel.kt:91-104`：ExoPlayer 在 ViewModel 内创建。
  - `MusicViewModel.kt:556-560`：ViewModel 清理时直接释放播放器。
  - `android/app/src/main/AndroidManifest.xml:6-39`：application 只声明 Activity 与 FileProvider，没有 MediaSessionService。
  - `README.md:20`：明确写出尚未迁移 MediaSession 后台播放服务。
- **建议修复：** 若首发承诺后台播放，采用 MediaSessionService + MediaSession + MediaController，按音频/直播形态配置持久化通知、音频焦点和播放恢复；若明确只做预览版，应在商店与界面中限制承诺，不把它描述成已完成能力。
- **验收标准：** 在 Android 8/10/13/15 的代表设备上，锁屏与后台连续播放 30 分钟；通知可暂停/上下首；音频焦点、来电与耳机断开行为正确；进程回收后的恢复策略与产品定义一致；无重复播放器实例，释放服务后无通知残留。

## 5. P2

### P2-01：唯一 WAV 的旧文件名回退可能无提示绑定错误音频

- **标记：现有 JVM 测试已验证“唯一 WAV 不匹配也回退”的策略；错误绑定场景为静态推断。**
- **复现路径：** CUE 写的是 `FILE "expected.wav" WAVE`，目录里只有名称完全不同的 `unrelated.wav` → 导入文件夹。当前会选中 unrelated.wav，不显示“名称不匹配”提示；用户可能直到播放才发现专辑音频错误。
- **精确位置：**
  - `android/app/src/main/java/com/dsh/musicplayer/CueFileMatcher.kt:8-12`：名称匹配失败后使用 `waveFiles.singleOrNull()`。
  - `android/app/src/main/java/com/dsh/musicplayer/CueImporter.kt:49-59`：只要唯一 WAV 非空就不会进入“找不到引用 WAV”的错误分支。
  - `android/app/src/test/java/com/dsh/musicplayer/CueFileMatcherTest.kt:21-28`：现有测试固定了这一兼容策略。
- **建议修复：** 保留改名兼容时，向用户展示“CUE 文件名不匹配，已使用目录唯一 WAV”的明确确认/警告；更稳妥的是校验时长或允许用户手动选择，不应无声绑定。
- **验收标准：** 名称精确/规范化匹配仍自动导入；唯一但不匹配时必须出现可识别的风险提示或确认；缺失 WAV 不得静默使用其他专辑音频；相应 JVM 与 UI 测试覆盖接受和取消两个路径。

### P2-02：修改并重导正在播放的 CUE，UI 曲目与播放器裁剪队列可能不同步

- **标记：静态推断。**
- **复现路径：** 导入 CUE 并播放第 2 轨 → 在目录外修改该 CUE 的曲名、时间轴或曲目顺序 → 返回 App 重导同一目录 → 展开专辑或等待自动切轨。内存中的专辑记录被替换，但正在播放的 MediaItem 队列没有重建，后续按播放器索引读取新专辑信息，可能出现旧音频/裁剪与新曲名错配。
- **精确位置：**
  - `android/app/src/main/java/com/dsh/musicplayer/MusicViewModel.kt:247-253`：重导只替换 `_cueAlbums` 并保存。
  - `MusicViewModel.kt:305-309`：只有显式 `playAlbumTrack` 才建立 CUE MediaItem 队列。
  - `MusicViewModel.kt:659-665`：切轨时用当前播放器索引查询已经更新的专辑记录。
- **建议修复：** 重导当前 CUE 时停止并提示，或按稳定轨道身份重建队列，同时保留合理的播放位置和 playWhenReady；无法确认同轨时不得沿用旧索引。
- **验收标准：** 修改曲名、起点、顺序并分别重导当前/非当前专辑；当前专辑的标题、音频区间和下一轨始终一致，非当前专辑播放不受影响，崩溃测试无异常。

### P2-03：“清除”最近异常只删摘要，历史崩溃文件仍保留

- **标记：静态代码事实；未通过设备文件管理器复核。**
- **复现路径：** 触发一次未捕获异常 → 重进 App → 第三页“异常诊断” → “清除”。界面变为暂无异常，但 `crash-reports/crash-*.txt` 历史文件仍留在应用私有目录，直到后续崩溃按数量淘汰或用户清除 App 数据。
- **精确位置：**
  - `android/app/src/main/java/com/dsh/musicplayer/CrashReporter.kt:27-34`：历史文件与 `last_crash.txt` 分开保存，最多保留 5 份。
  - `CrashReporter.kt:59-65`：`clearLatest` 只删除 `last_crash.txt`。
  - `android/app/src/main/java/com/dsh/musicplayer/TwoPageMusicApp.kt:589-600`：UI 只提供无进一步说明的“清除”按钮。
- **建议修复：** 若按钮语义是清除诊断数据，应同时删除 crash-reports 目录内报告；若只清摘要，改成“清除最近摘要”并说明历史保留策略。复制日志前继续由用户主动触发。
- **验收标准：** 清除后可见报告与实际持久化数据符合按钮说明；保留策略有明确文案；文件删除失败不会导致播放器崩溃；新增 JVM/Android 测试覆盖摘要与历史两个存储位置。

## 6. 已审计但未发现新缺陷的路径

以下为静态审查结论，不是设备实测通过声明：

- **普通文件/目录索引：** `playlistEntries` 保存原始 `sourceIndex`，专辑也保存原始 indexes，避免过滤后把列表位置误当播放器位置；新增交错索引用例保护该契约。
- **删除：** 当前曲删除有替代曲索引，删除当前专辑先停止，倒序删除避免位移；`MusicViewModel.kt:317-333`、`399-438`。仍需设备测试覆盖播放中删除、暂停中删除和随机播放模式。
- **三页导航：** `TwoPageMusicApp.kt:98-159` 固定 3 页，播放/音乐库/电台入口和返回按钮存在；本轮没有 Compose 手势或无障碍实测，不能据此宣称导航已设备验收。
- **CUE 持久化：** `LibraryStore.kt:97-150` 会校验分轨起点、终点与顺序并跳过损坏记录；没有在本轮修改该主源码。
- **异常兜底：** `CrashReporter.kt:19-48` 在写报告后委托原异常处理器；native 崩溃与系统强杀不在其覆盖范围，README 已说明。

## 7. 发布前必须补的执行验证

1. ~~P1-01 的 JVM 回归门禁~~：**已完成，28/28 全绿**；后续主源码改动必须继续运行完整 `testDebugUnitTest`。
2. 真机验证 SAF：普通目录、有效/损坏/多 CUE、唯一/多个 WAV、改名、封面、无权限和撤销授权、重启后读取。
3. 播放矩阵：MP3/WAV/FLAC/M4A/OGG，本地/CUE/电台切换，暂停、上下首、三种循环/随机、seek 边界、播放中删除与重导。
4. 生命周期：旋转/配置变化、锁屏、后台、进程回收、音频焦点、耳机拔出；按首发范围验收 P1-02。
5. 三页手势与长列表：快速滑动、垂直/横向手势冲突、删除确认、空列表、大量条目、TalkBack 与小屏。
6. 崩溃路径：Java/Kotlin 未捕获异常的写入/委托、最近 5 份淘汰、复制/清除；native 崩溃仍用 logcat 单独验收。

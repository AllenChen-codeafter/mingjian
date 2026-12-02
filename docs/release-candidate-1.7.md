# 鸣涧 Android 1.7 发布候选交付说明

- 版本：`versionCode 8` / `versionName 1.7`
- Debug 包名：`com.dsh.musicplayer.native`，版本显示 `1.7-native`
- Release 包名：`com.dsh.musicplayer`
- 状态：**可验证的原生发布候选，不是已签名、已获准上架的正式商用版**

## 三人团队与交付

- **Lead / 集成与发布工程**：修复高优先级问题、MediaSession 服务化、R8/签名入口、备份与品牌资源、最终构建和产物核验。
- **QA 工程师**：首轮功能/边界审计，新增 11 项回归测试；第二轮 MediaSession、状态恢复、电台队列、日志清除和发布工程复审。
- **产品与发布审核**：首发范围、隐私/权限、后台播放、签名/升级、许可证/SBOM、商店材料和人工放行门槛。

详细报告：`docs/qa-commercial-readiness.md`、`docs/qa-media-session-review.md`、`docs/commercial-release-plan.md`。

## 本候选完成的主要改进

1. 三页 Compose 导航、统一普通/CUE 专辑、目录封面、播放列表与专辑索引保护。
2. 只排除成功匹配 CUE 的 WAV；损坏 CUE 邻近 WAV 与未引用 bonus WAV 不再被吞掉。
3. 当前 CUE 重导时停止旧裁剪队列并提示重新选择，避免新曲名使用旧时间轴。
4. `PlaybackHost` + `PlaybackService` + `MediaController`：共享播放器、MediaSession、媒体通知、锁屏/系统控制、音频焦点和唤醒锁。
5. Activity 重建恢复本地/CUE/电台来源、曲目、播放模式与进度；系统 seek/repeat/shuffle 同步 UI。
6. 电台使用真实 Player 队列，应用和系统上下台一致；删除非当前收藏会同步移除队列项。
7. 异常诊断清除摘要和全部历史报告，删除失败会提示；MediaController 连接失败不再静默。
8. Release 启用 R8 和资源压缩，保留行号并生成 mapping；四个签名环境变量只配置一部分会直接失败。
9. 移除未用的宽路径 FileProvider 声明；关闭备份，并为云备份和设备迁移分别配置排除规则。
10. 使用用户提供的黑色圆角方形渐变 `m` Logo，生成各密度、adaptive、monochrome 和 512px 商店素材。

## 自动化验证与产物

最终验证命令：

```bash
./gradlew testDebugUnitTest compileDebugAndroidTestJavaWithJavac \
  lintDebug assembleDebug assembleRelease bundleRelease
```

- JVM 测试：**28/28 通过，0 failure / 0 error / 0 skipped**。
- AndroidTest：完成 Java 编译；**没有在连接设备上执行 connectedAndroidTest**。
- Debug APK：经 apksigner 验证，使用 Android Debug 证书，仅供测试。
- Release APK/AAB：R8 构建产物，**均未签名**，不能直接作为正式上架包。
- mapping：`android/app/build/outputs/mapping/release/mapping.txt`，必须随正式构建安全归档，不公开分发。

产物：

- `android/app/build/outputs/apk/debug/app-debug.apk`
- `android/app/build/outputs/apk/release/app-release-unsigned.apk`
- `android/app/build/outputs/bundle/release/app-release.aab`

最终 Lint 摘要、SHA-256 和最新构建任务编号见文末“Lead 最终核验附录”。

## 品牌与文档

- 用户 Logo 原图：`docs/branding/mingjian-logo-source.webp`
- 512px PNG：`docs/branding/mingjian-icon-512.png`
- 可复现资源脚本：`scripts/generate_android_icons.py`
- 隐私政策草稿：`docs/privacy-policy-draft.md`，发布主体、联系方式、日期和 HTTP 决策仍待填写。
- 第三方审查底稿：`docs/third-party-notices.md`，不是最终完整 SBOM/NOTICE。
- Release 依赖报告：`docs/release-runtime-dependencies-1.7.txt`。

## 尚未关闭的发布门槛

### 外部/P1 放行门槛

1. 由发布主体提供并保管生产上传密钥，生成正式签名 AAB/APK，核验证书链、哈希和旧版升级路径。
2. 在 Android 8/10/13/14/15 真机执行 SAF、播放、锁屏、后台、任务移除、通知权限、音频焦点、耳机、CUE 和电台矩阵。
3. 对正式 R8 包做启动、导入、本地/CUE/电台播放与 MediaSession 冒烟，并用对应 mapping 验证异常还原。
4. 决定正式 applicationId 与旧 Web 版升级/并存策略；决定电台是否仅保留 HTTPS。当前仍允许用户手动 HTTP 电台，不能宣称所有连接加密。
5. 完成最终 AAB 的依赖/SBOM、完整许可证/NOTICE、发布主体隐私政策、数据安全表单、图标权利和商店材料复核。

### 已知 P2 范围项

- 进程被系统回收后的队列/位置自动恢复未实现；同进程 Activity 重建恢复不等于进程恢复。
- 新增/置顶收藏不会重排正在播放的电台快照队列，下次建队生效。
- 旧 Capacitor/Web 资源和未用模板资源仍需决定移除或保留，并完成对应许可与维护审查。
- MediaSessionService 按 Media3 设计导出供系统控制器连接，Lint 仍提示 exported service；需真机验证控制器访问策略，不能用隐藏警告代替审查。

**只有上述适用门槛均有真实证据并由发布主体复核后，才能把“候选版”改为“可发布正式版”。**

## Lead 最终核验附录

- 最终组合任务：`bash-3dd1a24d57834575`，**BUILD SUCCESSFUL**，包含测试、AndroidTest 编译、Lint、Debug APK、R8 Release APK 和 AAB。
- 单元测试 XML 汇总：**28 tests / 0 failures / 0 errors / 0 skipped**。
- Lint：**0 errors / 13 warnings**；警告含 MediaSessionService 导出策略及旧模板/未用资源，未被隐瞒或写成全部清零。
- Release 合并权限：INTERNET、FOREGROUND_SERVICE、FOREGROUND_SERVICE_MEDIA_PLAYBACK、POST_NOTIFICATIONS、WAKE_LOCK、ACCESS_NETWORK_STATE，以及 AndroidX 自动生成的应用私有 DYNAMIC_RECEIVER 权限。
- Debug：`com.dsh.musicplayer.native`，versionCode 8，versionName `1.7-native`，Debug 签名验证通过。
- Release：`com.dsh.musicplayer`，versionCode 8，versionName `1.7`；APK/AAB 签名条目均为空，明确为 unsigned。
- `mapping.txt` 已生成，约 41 MB；正式发布须另行安全归档和验证反混淆。

最终 SHA-256：

```text
db45883126547f7cc9c0a9af413bd9f357710e91615f5d9d274262b181a1d6e6  app-debug.apk
c9ec79640c1a14ceb2189508adbb6d12a0af189096978f14902a8476cb4f8123  app-release-unsigned.apk
c4727f284422ae29a4be932607e770406bb2f9fcec0aee3c95d132ff383abcd8  app-release.aab
```

本附录只证明自动化构建与静态产物核验，不替代真机、生产证书、升级、法律或商店放行。

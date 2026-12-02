# 鸣涧 1.7 第三方组件与许可审查表

> 状态：发布审查底稿，不是最终 SBOM 或完整法律合规结论。最终清单必须针对实际签名 AAB、Release runtimeClasspath、AAR 内 NOTICE 和打包资源复核。

## 原生直接运行时依赖

| 组件 | 版本 | 许可证 | 用途 |
| --- | --- | --- | --- |
| AndroidX AppCompat | 1.7.0 | Apache-2.0 | 主题与兼容组件 |
| AndroidX CoordinatorLayout | 1.2.0 | Apache-2.0 | 旧版布局兼容 |
| AndroidX Core SplashScreen | 1.0.1 | Apache-2.0 | 遗留主题依赖，后续应移除未用部分 |
| AndroidX Activity Compose | 1.9.3 | Apache-2.0 | Compose Activity |
| AndroidX Lifecycle Runtime/ViewModel Compose | 2.8.7 | Apache-2.0 | 生命周期状态 |
| Jetpack Compose BOM（UI/Material 3/Icons 等） | 2024.12.01 | Apache-2.0 | 原生界面 |
| Media3 ExoPlayer/Common/Session | 1.5.1 | Apache-2.0 | 播放、MediaSession、媒体通知 |
| Coil Compose | 2.7.0 | Apache-2.0 | 本地封面加载 |
| Kotlin / Compose 编译器运行时 | 2.0.21 | Apache-2.0 | Kotlin 与 Compose 运行时 |
| Capacitor Android | 7.6.11 | MIT（2017-present Drifty Co.） | 遗留原生模块；当前入口不加载 WebView |

上述版本来自 `android/app/build.gradle`、`android/variables.gradle` 和 `@capacitor/android/package.json`。Gradle 传递依赖（例如 OkHttp、Gson、Guava、Kotlin 协程等）不能仅凭这张直接依赖表省略，必须结合最终 Release 依赖报告审查。

## 许可证入口

- Apache License 2.0：<https://www.apache.org/licenses/LICENSE-2.0>
- Media3：<https://github.com/androidx/media3>
- AndroidX：<https://android.googlesource.com/platform/frameworks/support/>
- Coil：<https://github.com/coil-kt/coil>
- Kotlin：<https://github.com/JetBrains/kotlin>
- Capacitor：<https://github.com/ionic-team/capacitor>

Capacitor Android 的 MIT 文本声明：

```text
MIT License
Copyright (c) 2017-present Drifty Co.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 发布前必须完成

1. 保存 `:app:dependencies --configuration releaseRuntimeClasspath` 的最终报告并逐项核对传递依赖。
2. 检查最终 AAB 实际包含的类、原生库、Web assets、字体与 NOTICE；R8 未打包组件与仍在包内组件应分别记录。
3. 按每个组件要求收集完整 Apache-2.0/MIT 文本和组件 NOTICE，在应用内“开源许可”页面或随发行包提供可访问副本。
4. 确认旧 Capacitor/Cordova/Web 资源是移除还是保留；两种方案都要完成对应许可和攻击面审查。
5. 发布主体确认 Logo、截图、演示音乐、封面和电台内容的权利来源。用户提供 Logo 的授权范围仍由发布主体负责确认。

在此清单和最终 AAB 核对完成前，不得宣称“全部开源许可与 SBOM 已完成”。

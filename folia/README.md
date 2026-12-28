# 音璃中的 Folia 歌词舞台

[上游固定版本](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27) 的 19 种内建歌词样式由 chthollyphile 及贡献者按 AGPLv3 授权。`upstream.json` 记录每份上游文件的 Git blob ID。构建会逐个核对。2026-12-24 至 28 日，音璃增加了 `tools/` 下的网页入口、媒体时钟和打包适配，另根据 [静止样式](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/still/VisualizerStill.tsx) 编写 `FoliaStill.kt`。这些移植代码按 AGPLv3 提供，完整条款见本目录的 `LICENSE`。

音璃原有 Android 代码适用根目录的 GPLv3。两份许可的第 13 条允许组合，网络交互的特别要求适用于组合整体。通过网络向用户提供修改版的远程交互时，应依条款向这些用户显著提供免费取得对应源码的途径。发布 APK 时须提供对应源码、构建说明和许可，保留版权声明。`NOTICE.txt` 含第三方归属。公开分发时还需核对所用依赖的对应源代码，例如工程中已有的 SuperLyric API 4.0 预编译库。

[浏览 19 种样式、背景与字幕的固定源码链接](SOURCES.md)

## 运行方式

绘光和商籁使用上游的编译器与 PixiJS 运行时，雾笺使用 WebGL。其余网页样式直接加载各自的 React 渲染组件。`build.mjs` 展开群唱图片资源的 Vite 导入，将播放器、设置、音频分析、图标、外部笔画服务等接口接到 `adapter.ts`。没有音频输入，智能踩点关闭，不调用 Folia 的曲库、网络服务、主题编辑器、视频层或插件。网页舞台可选自动、封面流光、几何、莫奈、诺曼网点、诺曼字符画、潜流、空和纯色。静止、雾笺、町景、隐喻和调谐保留独立场景。网页与原生静止样式共享跟随封面、琥珀、冰蓝和暮紫四档配色。莫奈在窄屏也显示肖像，缺图时收起。封面由当前曲目已有的位图缩至最长边 384 像素，作为本地 JPEG 传给页面。网页与原生列表共用翻译、音译开关。横屏时，渲染器就绪后独占播放区域，分栏或全屏歌词模式下保留原生列表。静止默认走 Android 原生三行视图，网页实现保留供独立预览对照。

雾笺的 `data/nebbia-strokes.json` 原样保留 Folia Rear 0.6.5 随附的 AnimCJK 笔顺表。2026-12-25，音璃在 `tools/pack.py` 中将其无损转换为带修改说明的 `nebbia-strokes.bin`，数据继续按 Arphic Public License 提供。`tools/strokeIndex.ts` 按码点查找字符，最多缓存 128 个字的笔画。来源版本和 Arphic Public License 在 `data/licenses/nebbia-strokes/`，上游生成工具在 [笔顺生成脚本](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/dev/nebbia/nebbiaStrokesPlugin.mjs)。调谐使用基于 Fusion Pixel Font 的点阵字形，授权见 `public/licenses/tune/`。群唱内置图片的说明见 [群唱目录](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/cappella) 下 avatar 和 emo 的 README。

2026-12-25，音璃改为向限定来源的网页发送 JSON 消息。`tools/build.mjs` 让雾笺的雨滴图、群唱的图片和调谐的点阵字库以独立文件加载。这些改动只作用于构建输出。

## 封面与配色

在「歌词与舞台 → 舞台配色」选择 **跟随封面**，并开启「液态玻璃 → 封面动态取色」。两项默认都开启。舞台从当前歌曲的封面提取底色、主歌词色、副字幕色和高亮色。黑白封面保持中性，缺图先用默认配色，封面到达后再更新。想看区别，打开「预览 Folia 舞台」，点「换封面」在暖色、冷色和无图之间切换。静止样式无需资源包。

「舞台背景」控制画面内容，「舞台配色」控制颜色。手选琥珀、冰蓝或暮紫可锁定主题色。封面流光、莫奈、诺曼和潜流仍会使用图片本身，选择「纯色」可以只看底色。町景、雾笺、隐喻和调谐保留各自的场景。莫奈在窄屏显示专辑图，音译和翻译可分别开关，横屏底部字幕会避开浮动控制条。

[冷暖封面渲染对照](../docs/images/yinli-stage1.png) · [歌词与舞台设置](../docs/images/yinli-stage1-settings.png)

## 构建与分发

使用 Node.js 24、npm 和 Python 3。在项目根目录运行下列命令。第一步只取清单中缺少的文件。固定提交的原始文件不可达时尝试 GitHub 的 blob 接口，可能受访问频率限制。脚本会拒绝与清单不符的已有文件。

从完整源码包解压时，可把第一步换成 `python3 folia/tools/upstream.py --check`。已有同一提交的本地副本时，可改用 `python3 folia/tools/upstream.py --from-dir /path/to/folia-major`。离线构建还需要预先缓存 npm、Gradle 和 Android 工具链依赖。

```sh
python3 folia/tools/upstream.py
(cd folia/tools && npm ci)
python3 folia/tools/pack.py
bash build.sh
python3 tests/check-folia.py build/Yinli.apk
```

前端脚本先核对固定上游文件并生成 `build/folia/runtime`，再把白名单内的网页、字体、笔顺和图像写入 `build/folia/Yinli-Folia-<摘要前缀>.zip`。`FoliaPackSpec.kt` 同步记录文件名、精确大小、条目数和 SHA-256。Android 日常编译使用已提交的规格文件，无需安装 npm 依赖。重新打包后应在同一次构建中生成 APK，避免压缩工具版本差异导致摘要不匹配。

`build/folia/Yinli-source.zip` 包含构建所需的 Android 工程、固定上游源码、许可、预编译接口和依赖锁文件。仅修改 Android 代码、说明或测试后，可用 `python3 folia/tools/pack.py --source-only` 更新源码压缩包，再运行 `python3 tests/check-folia.py build/Yinli.apk` 核对。网页代码、字体、图片或笔顺数据变化时需执行上面的完整构建。Android 使用 JDK 17 与 Android SDK 37，签名参数见根目录的 `build.sh`。APK 保留 `assets/legal/` 下的许可及归属信息。公开发布时，主仓相同版本下应同时提供对应源码和规格文件指向的资源包。2.4 正式版的 `stageTag` 为 `v2.4`，与主仓发布标签一致。

音璃 2.4 使用 `Yinli-Folia-8fc58e18434d6fbd.zip`。设置中的链接指向上游文件，音璃的完整对应源码随同一批附件分发。

## 储存与回退

正式版的下载由所在应用的主进程执行。QQ 音乐播放页只在 QQ 私有 `files/yinli/folia/` 中写入。预览页有独立副本。下载不附带歌曲或账号参数。每次启动进程首次使用前核对完整 ZIP 的长度、摘要、名称、条目数和解压大小上限。验证后通过同目录原子替换就绪文件，按需从 ZIP 读单个条目，不将资源解压到磁盘。不同摘要使用独立文件名，旧版模块可继续使用原来的包。当前版本不执行未匹配的旧包。

播放页只允许固定的 `https://yinli-stage.invalid/` 本地 GET 请求，禁用 WebView 的网络、文件和内容访问。浏览全词、省电模式、空间不足及错误时保留原生列表。导入与删除入口在「⋯ → Folia 资源包」，预览中的入口在底部。开发版缺包时直接显示「导入 Folia 资源包」。源码和授权入口在音璃「歌词与舞台」。

## 本机导入

没有发布附件或无法访问 GitHub 时，可使用本次构建的 `build/folia/Yinli-Folia-*.zip`。QQ 音乐播放页点「⋯ → Folia 资源包」，音璃预览点底部「资源包」。以弹窗显示的路径和文件名为准。文件管理器无法访问应用专属目录时，可在已授权 ADB 的开发机上运行对应的一条命令。下列命令使用 2.4 的文件名。

```sh
# QQ 音乐播放页
adb push build/folia/Yinli-Folia-8fc58e18434d6fbd.zip /sdcard/Android/data/com.tencent.qqmusic/files/

# 音璃预览
adb push build/folia/Yinli-Folia-8fc58e18434d6fbd.zip /sdcard/Android/data/io.github.whitemoon319.yinli/files/
```

在相应应用中点「校验并导入」。只会读取该应用专属目录中与规格文件同名的普通文件。传输到私有目录后再次检查大小、完整 SHA-256 和 ZIP 条目，失败时保留原有有效缓存。这个流程不需要额外的存储权限，WebView 不读取共享存储。成功后可以删除推送的文件。

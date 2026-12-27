# 音璃中的 Folia 歌词舞台

[上游固定版本](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27) 的 19 种内建歌词样式由 chthollyphile 及贡献者按 AGPLv3 授权。`upstream.json` 记录每份上游文件的 Git blob ID。构建会逐个核对。2026-12-24 至 25 日，音璃增加了 `tools/` 下的网页入口、媒体时钟和打包适配，另根据 `src/components/visualizer/still/VisualizerStill.tsx` 编写 `FoliaStill.kt`。这些移植代码按 AGPLv3 提供，完整条款见本目录的 `LICENSE`。

音璃原有 Android 代码适用根目录的 GPLv3。两份许可的第 13 条允许组合，网络交互的特别要求适用于组合整体。通过网络向用户提供修改版的远程交互时，应依条款向这些用户显著提供免费取得对应源码的途径。发布 APK 时须提供对应源码、构建说明和许可，保留版权声明。`NOTICE.txt` 含第三方归属。公开分发时还需核对所用依赖的对应源代码，例如工程中已有的 SuperLyric API 4.0 预编译库。

## 运行方式

绘光和商籁使用上游的编译器与 PixiJS 运行时，雾笺使用 WebGL。其余网页样式直接加载各自的 React 渲染组件。`build.mjs` 展开群唱图片资源的 Vite 导入，将播放器、设置、音频分析、图标、外部笔画服务等接口接到 `adapter.ts`。没有音频输入，智能踩点关闭，不调用 Folia 的曲库、网络服务、主题编辑器、视频层或插件。共享背景使用纯色，莫奈隐藏缺少图片的肖像框。竖屏全词、翻译和定位使用 Android 原生列表。横屏时，渲染器就绪后独占播放区域，分栏或全屏歌词模式下保留原生列表。静止默认走 Android 原生三行视图，网页实现保留供独立预览对照。

雾笺的 `data/nebbia-strokes.json` 原样保留 Folia Rear 0.6.5 随附的 AnimCJK 笔顺表。2026-12-25，音璃在 `tools/pack.py` 中将其无损转换为带修改说明的 `nebbia-strokes.bin`，数据继续按 Arphic Public License 提供。`tools/strokeIndex.ts` 按码点查找字符，最多缓存 128 个字的笔画。来源版本和 Arphic Public License 在 `data/licenses/nebbia-strokes/`，上游生成工具在 `dev/nebbia/`。调谐使用基于 Fusion Pixel Font 的点阵字形，授权见 `public/licenses/tune/`。群唱内置图片的说明见 `src/components/visualizer/cappella/` 下 avatar 和 emo 的 README。

2026-12-25，音璃改为向限定来源的网页发送 JSON 消息。`tools/build.mjs` 让雾笺的雨滴图、群唱的图片和调谐的点阵字库以独立文件加载。这些改动只作用于构建输出。

## 构建与分发

使用 Node.js 24、npm 和 Python 3，在项目根目录运行以下命令。

```sh
(cd folia/tools && npm ci)
python3 folia/tools/pack.py
bash build.sh
python3 tests/check-folia.py build/Yinli.apk
```

前端脚本先核对固定上游文件并生成 `build/folia/runtime`，再把白名单内的网页、字体、笔顺和图像写入 `build/folia/Yinli-Folia-<摘要前缀>.zip`。`FoliaPackSpec.kt` 同步记录文件名、精确大小、条目数和 SHA-256。Android 日常编译使用已提交的规格文件，无需安装 npm 依赖。重新打包后应在同一次构建中生成 APK，避免压缩工具版本差异导致摘要不匹配。

`build/folia/Yinli-source.zip` 包含构建所需的 Android 工程、固定上游源码、许可、预编译接口和依赖锁文件。仅修改 Android 代码、说明或测试后，可用 `python3 folia/tools/pack.py --source-only` 更新源码压缩包，再运行 `python3 tests/check-folia.py build/Yinli.apk` 核对。网页代码、字体、图片或笔顺数据变化时需执行上面的完整构建。Android 使用 JDK 17 与 Android SDK 37，签名参数见根目录的 `build.sh`。APK 保留 `assets/legal/` 下的许可及归属信息。公开发布时，主仓相同版本下应同时提供对应源码和规格文件指向的资源包。2.3 的下载前缀在 `StagePack.kt` 中指定。发布时将源码包命名为 `Yinli-2.3-source.zip`，保留带摘要的舞台包原名。本地构建不会发布附件。

`2.4-dev` 的听歌卡仅修改 Android 端。网页舞台继续使用 2.3 的资源包，设置中的线上源码入口仍指向 2.3。要查看含听歌卡的对应源码，请使用开发分支或按上文生成的本地 `build/folia/Yinli-source.zip`。

## 储存与回退

用户确认下载后，由所在应用的主进程执行 HTTPS 请求，QQ 音乐播放页只在 QQ 私有 `files/yinli/folia/` 中写入。预览页有独立副本。下载不附带歌曲或账号参数。每次启动进程首次使用前核对完整 ZIP 的长度、摘要、名称、条目数和解压大小上限。验证后通过同目录原子替换就绪文件，按需从 ZIP 读单个条目，不将资源解压到磁盘。不同摘要使用独立文件名，旧版模块可继续使用原来的包。当前版本不执行未匹配的旧包。

播放页只允许固定的 `https://yinli-stage.invalid/` 本地 GET 请求，禁用 WebView 的网络、文件和内容访问。浏览全词、省电模式、空间不足及错误时保留原生列表。下载、导入与删除入口在「⋯ → Folia 资源包」，预览中的入口在底部。源码和授权入口在音璃「播放页与歌词」。

## 本机导入

没有发布附件或无法访问 GitHub 时，可使用本次构建的 `build/folia/Yinli-Folia-*.zip`。在需要使用舞台的应用中打开「Folia 资源包 → 本机导入」，以弹窗显示的路径和文件名为准。文件管理器无法访问应用专属目录时，可在已授权 ADB 的开发机上运行对应的一条命令。下面使用 2.3 的文件名。

```sh
# QQ 音乐播放页
adb push build/folia/Yinli-Folia-ac20ca4e470fb503.zip /sdcard/Android/data/com.tencent.qqmusic/files/

# 音璃预览
adb push build/folia/Yinli-Folia-ac20ca4e470fb503.zip /sdcard/Android/data/io.github.whitemoon319.yinli/files/
```

在相应应用中点「校验并导入」。只会读取该应用专属目录中与规格文件同名的普通文件。传输到私有目录后再次检查大小、完整 SHA-256 和 ZIP 条目，失败时保留原有有效缓存。这个流程不需要额外的存储权限，WebView 不读取共享存储。成功后可以删除推送的文件。

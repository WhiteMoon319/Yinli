# 音璃中的 Folia 歌词舞台

[上游固定版本](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27) 的 19 种内建歌词样式由 chthollyphile 及贡献者按 AGPLv3 授权。`upstream.json` 记录每份上游文件的 Git blob ID。构建会逐个核对。2026-12-24 至 25 日，音璃增加了 `tools/` 下的网页入口、媒体时钟和打包适配，另根据 `src/components/visualizer/still/VisualizerStill.tsx` 编写 `FoliaStill.kt`。这些移植代码按 AGPLv3 提供，完整条款见本目录的 `LICENSE`。

音璃原有 Android 代码适用根目录的 GPLv3。两份许可的第 13 条允许组合，网络交互的特别要求适用于组合整体。通过网络向用户提供修改版的远程交互时，应依条款向这些用户显著提供免费取得对应源码的途径。发布 APK 时须提供对应源码、构建说明和许可，保留版权声明。`NOTICE.txt` 含第三方归属。公开分发时还需核对所用依赖的对应源代码，例如工程中已有的 SuperLyric API 4.0 预编译库。

## 运行方式

绘光和商籁使用上游的编译器与 PixiJS 运行时，雾笺使用 WebGL。其余网页样式直接加载各自的 React 渲染组件。`build.mjs` 展开群唱图片资源的 Vite 导入，将播放器、设置、音频分析、图标、外部笔画服务等接口接到 `adapter.ts`。没有音频输入，智能踩点关闭，不调用 Folia 的曲库、网络服务、主题编辑器、视频层或插件。共享背景使用纯色，莫奈隐藏缺少图片的肖像框。竖屏全词、翻译和定位使用 Android 原生列表。静止默认走 Android 原生三行视图，网页实现保留供独立预览对照。

雾笺的 `data/nebbia-strokes.json` 原样保留 Folia Rear 0.6.5 随附的 AnimCJK 笔顺表。2026-12-25，音璃在 `tools/pack.py` 中将其无损转换为带修改说明的 `nebbia-strokes.bin`，数据继续按 Arphic Public License 提供。`tools/strokeIndex.ts` 按码点查找字符，最多缓存 128 个字的笔画。来源版本和 Arphic Public License 在 `data/licenses/nebbia-strokes/`，上游生成工具在 `dev/nebbia/`。调谐使用基于 Fusion Pixel Font 的点阵字形，授权见 `public/licenses/tune/`。群唱内置图片的说明见 `src/components/visualizer/cappella/` 下 avatar 和 emo 的 README。

2026-12-25，音璃改为向限定来源的网页发送 JSON 消息。`tools/build.mjs` 让雾笺的雨滴图、群唱的图片和调谐的点阵字库以独立文件加载。这些改动只作用于构建输出。

## 从导出包重新构建

从「播放页与歌词 → 导出 Folia 舞台源码与许可」保存并解压源码包。使用 Node.js 24、npm 和 Python 3，在 `folia/tools` 下运行 `npm ci` 和 `python3 pack.py`。脚本会重新生成 `src/main/assets/folia`。项目仓库已带这些文件，日常 Android 编译无需 npm。使用 JDK 17 和 Android SDK 37，在含 `AndroidManifest.xml` 的根目录运行 `bash build.sh`，签名环境变量见脚本开头。导出包包含 Android 项目源码、构建脚本、所用预编译接口库和前端依赖锁文件，不包含私钥、Gradle 缓存或 npm 缓存。工程主页见 https://github.com/WhiteMoon319/Yinli 。

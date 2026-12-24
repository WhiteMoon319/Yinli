# 音璃 · QQ音乐增强

音璃（原名「QQ音乐本地歌词」）是一个面向 QQ 音乐 20.7.5.8 / 21.0.7.8 的 LSPosed 模块，基于 **libxposed API 102**。它为 QQ 音乐加上液态玻璃导航与迷你播放器、独立的竖屏播放页和逐字歌词，同时提供多音源补词、封面增强、界面精简、SuperLyric 歌词同步等功能。

包名 `io.github.whitemoon319.yinli`（自 2.0-beta17 起从 `io.github.qqmusiclrc` 迁移，旧包名不能直接覆盖，需先卸载旧版或并存安装），签名与旧版一致。

2.1 版适配 QQ 音乐 **21.0.7.8**：类与方法继续在运行时扫描宿主 dex 定位；播放页控制栏、进度条、收起按钮、封面，以及首页顶栏/分类标签/「我的」净化、队列玻璃面板改为运行时遍历 View 树按类型、层级、文本与几何关系发现，不再依赖混淆后的资源 ID。2.1.1 修复发现扫描只按旧 `playEnv` 锚点进入播放接口提取，导致 21.0.7.8 的播放环境/循环次数接口未被扫描、循环次数读取失效的问题。2.1.2 修复 2.1 迁移到运行时视图发现后，播放页「更多操作」与收藏按钮未纳入发现而点按无效的问题：更多按钮取播放控制栏正上方等距图标行的最右项，收藏按钮取右侧中部同尺寸图标，均按视图树结构与几何关系查找。2.1.3 清理桌面内边距里残留的硬编码资源 ID，发现缓存改为原子写入，修正进程判定失败时的兜底，并补充设置 Provider 断连重试与日志写入校验。

## 下载与版本

- [下载最新正式版](https://github.com/WhiteMoon319/Yinli/releases/latest) · Android 13 及以上。安装后在 LSPosed 中启用音璃，作用域只勾选 QQ 音乐。
- 本分支对应 **音璃 2.2（versionCode 32）**。[查看 2.2 更新说明和文件校验值](docs/releases/2.2.md)。安装时请确认下载页的版本号，2.1.3 尚无下文的双语歌词、歌词导入、卡片、备份和 Folia 舞台等功能。
- `Yinli-2.2.apk` 的 SHA-256 为 `9e90555ecfecdd1c480963c1a0380ed9cabfa620730d496cdc430a18bec39e52`。
- 升级前请保留手动歌词和自定义封面的原始文件。Android 可能拒绝降级，卸载会删除音璃的私有数据。已使用 2.2 的用户可在「音源与缓存」导出备份。

## 功能

### 液态玻璃界面

- **玻璃底栏**：读取 QQ 音乐真实的底部标签、顺序和选中态，用玻璃胶囊绘制悬浮导航。支持拖动、点击原标签、双击回顶。玻璃位于原生控件下方，只接收导航胶囊内的触摸。
- **迷你播放器**：按 `MinibarRootLayout` 实际高度展开，小封面和进度圆角跟随宿主；上滑打开音璃播放页。
- **滚动玻璃顶栏**：首页和「我的」的搜索栏在页面顶部时融入内容，滚动后渐入磨砂背景；搜索框与背景图按控件类型和层级查找。
- **悬浮播放队列**：运行时遍历队列面板结构，隐藏占宽分隔条并透明化全宽底板；RecyclerView 新行在挂载时同步处理，快速滑动不闪黑底。
- **封面动态取色**、模糊、折射、透明度、圆角、单项宽度、边距等均可调。

### 音璃播放页与歌词

- 在 QQ 音乐普通歌曲的全屏播放页，轻点封面或左滑进入歌词页；向右滑、点左上角或小封面返回；右上角「⋯」可调用原生更多操作或临时切回原生播放页。
- 顶部保留封面、标题、歌手，底部为进度与播放控制。长按歌名编辑当前歌曲，收藏图标跟随 QQ 音乐收藏记录。
- 主歌词按词的时间与排版宽度逐字高亮。翻译和音译在下方换行，主句保持在同一高度。长按一句可复制、翻译或分享。
- 在「播放页与歌词 → 歌词样式与动画」设置默认样式。想临时试用时，打开歌词页右上角「⋯ → 歌词样式」，选择只对当前播放页生效。重建播放页后恢复默认样式。
- **经典**保留原来的逐字高亮。**聚光**用金色光晕和星芒照亮正在唱的字。**雨窗**在雾面玻璃上逐字显出墨迹。**海报**放大首字，用错落的小字和线框承接后半句。
- 三种动效只在当前句内展开，保留前后歌词、翻译和音译。适合重排的中日韩短句会按可用空间放大。长句、混排、复杂文字和空间不足时沿用常规换行与高亮。
- 歌词页右上角「⋯ → 浏览全部歌词」可暂停自动跟随。上下翻阅或沿右侧滚动条快速定位，点任意一句跳转，点「回到当前」只恢复跟随，不改变播放进度。
- 聚光、雨窗和海报共用「逐字上浮」开关。原生样式动效强度默认为 75%，调到 0 或开启省电模式可停用额外动态效果。逐字高亮和弹簧滚动仍由各自的开关控制。
- 上下拖动时，白色短线标出选中句。点底部「跳至」或直接点歌词即可定位。只浏览不点击，松手约 2.4 秒后会自动回到播放位置。
- 长按循环图标或模式文字可调用 QQ 音乐原生的单曲限次设置，并显示「循环 N 次 · 第 X 遍」。
- 支持双语歌词：音源提供翻译/音译时显示在主歌词下方，可在「播放页与歌词」分别开关「显示翻译歌词」「显示音译歌词」。
- 长按歌词菜单新增「生成歌词卡片」：封面、歌名与当前歌词生成竖版分享图，保存到相册 `Pictures/Yinli` 并调用系统分享。

### Folia 歌词舞台

进入「播放页与歌词 → 预览 Folia 舞台」，横滑顶部选样式，点下方歌词跳转。预览使用静默示例。想在 QQ 音乐使用时，启用音璃播放页并设置默认样式，或从歌词页右上角临时切换。

播放页优先从音璃安装包读取舞台资源，无需让设置页常驻。需要同步新设置时，如果系统限制后台启动，可先打开一次音璃，再回到 QQ 音乐。

- 支持上游固定版本的 19 种内建歌词样式，包括绘光、雾笺、商籁、流光、心象、云阶、浮名、倾诉、回环、擒纵、镜台、莫奈、凝彩、花火、群唱、町景、隐喻、调谐和静止。
- 上方是动画，下方是原生逐字歌词、翻译和音译。选择「浏览全部歌词」会收起舞台，点「回到当前」恢复。初次加载期间可先看全词。省电模式、可用高度不足或加载失败时保留原生列表。
- 静止使用 Android 三行视图。其他模式按需加载本地网页渲染器，切换时复用页面和同一首歌的时间轴。雾笺按字解码笔顺，群唱图片和调谐字库按需读取。系统严重发热时网页动画会降低帧率上限。展开全词后舞台暂停，停留超过 12 秒会释放网页，返回时重新加载。网页样式需要较新的 Android System WebView，部分模式还需要 WebGL。未接入音频分析、智能踩点和外部主题服务。与 Folia Rear 的构图、字体和笔画可能有差别。
- 在同一设置页可导出舞台源码、Android 工程和许可。[构建和授权说明](folia/README.md) 列出了移植范围及依赖。

[查看 19 种样式的手机截图](docs/images/folia-memory.png) · [查看主进程和网页渲染进程的内存对照](docs/technical-notes.md#内存优化与设备对照)

![绘光、町景、花火和全词浏览](docs/images/folia-android.png)

上图从左到右为绘光、町景、花火和全词浏览。截图来自设备上的 Android 独立预览，使用静默示例和虚拟显示。

### 音源、缓存与 SuperLyric

- 优先使用手动匹配；自动匹配按顺序尝试同名文件、内嵌歌词、QQ 原生歌词，缺词时查缓存并联网补全。来源支持网易云、酷狗、酷我、LRCLIB；网易云同时读取翻译/音译，酷狗优先获取 KRC 真逐字并回退 LRC。
- 同名 `.lrc` 支持 UTF-8 / UTF-16 / GB18030；内嵌歌词支持 FLAC、Ogg Vorbis Comment、MP3 ID3v2 与 MP4/M4A。
- 没有真逐字歌词时，可按行级时间估算逐字时序。
- 开启「SuperLyric 同步」后，通过内置 SuperLyric API 4.0 把歌词发布给 SuperLyric。

### 封面与精简

- 仅当 QQ 音乐没有封面 URL 时，才从本地音频内嵌封面或网易云补齐；在线歌曲保持原有封面。
- 首页 minibar 小封面额外处理了 Bitmap 缓存，绕开 `file://` 加载限制。
- 「导航与精简」可隐藏会员推广、直播、商城、搜索推荐词、红点、气泡与挂件，并精简「我的」中的部分推荐模块。
- 开启「会员推广和签到」或「精简我的页面」后，账号区域由音璃自行重建：保留原头像、角标、昵称和主页入口四个控件及其数据绑定，放进自建的 `AccountPanel`；QQ 音乐原来的会员底图、头像框和营销容器隐藏但保留在视图树中（避免 21 版 ViewHolder 懒查找子视图时出现空指针）。关闭开关或热重载时恢复原状。
- 底部标签和首页分类可按需重排；启动页面可在下次冷启动时切换。

## 截图

| 首页与顶栏（左 beta6，右 beta8） | 播放页 |
| --- | --- |
| ![首页与顶栏](docs/images/headers-beta8.png) | ![播放页](docs/images/player.png) |

![设置](docs/images/settings.png)

## 安装与使用

1. 安装后在 LSPosed 中启用音璃，只勾选 QQ 音乐。已启用的设备沿用原来的作用域。
2. 在 QQ 音乐播放一首歌，打开桌面的「音璃 · QQ音乐增强」或 LSPosed 中的模块设置。
3. 进入「播放页与歌词」开启「音璃播放页」。再从 QQ 音乐打开普通歌曲的全屏播放页即可使用。
4. 玻璃底栏和迷你播放器默认开启；播放页、玻璃顶栏、队列玻璃、沉浸模式、精简功能和双击收藏默认关闭。界面问题可在「性能与诊断」重置开关，单曲编辑仍会保留。

| 设置页 | 用法和范围 |
| --- | --- |
| 液态玻璃 | 单独控制导航、迷你播放器、滚动顶栏和播放队列，可调模糊、折射、透明度、圆角、单项宽度与边距。开启动态取色后，封面色用于底板、选中项、进度与音璃播放页。沉浸模式隐藏底部系统导航。 |
| 导航与精简 | 底部标签和首页分类来自 QQ 音乐已加载的条目，可重排。可选择隐藏会员推广、签到、直播、商城、推荐词、红点和气泡，精简「我的」中的部分推荐模块。 |
| 播放页与歌词 | 竖屏普通音乐播放页提供大封面、背景渐变、玻璃控制区、音频参数和可排序的播放按钮。歌词支持逐字高亮、非当前行模糊、弹簧滚动、拖动浏览和点行定位；歌词字号与行距可调，音源带翻译/音译时可双语显示并分别开关。 |
| 手势 | 玻璃底栏双击当前标签尝试回顶，迷你播放器上滑打开播放页。音璃播放页中可按住封面后左右拖动定位，也可直接拖动进度条。支持长按播放设置 QQ 音乐定时关闭、双击封面收藏、长按歌词复制、翻译或调出系统分享面板。双击收藏需要单独开启，会操作真实账号。 |
| 当前歌曲 | 编辑歌名、歌手、专辑和自定义图片，修改只保存在模块内，音频原件保持原样。支持搜索绑定、从文件选择器导入 LRC/YRC/KRC 或粘贴剪贴板歌词、还原、±30 秒时间修正。可导出 LRC、YRC 或明文 QRC。 |
| 音源与缓存 | 优先使用手动匹配，再查同名文件、内嵌歌词、QQ 原生歌词，缺词时查缓存并按照选择的来源补全。可关闭自动联网、逐字估算、SuperLyric 和持久缓存。支持用 ZIP 备份配置、手动歌词与自定义封面。恢复时合并配置，覆盖同名项。压缩包上限 24 MB，解压后上限 64 MB。 |
| 性能与诊断 | 省电模式降低背景采样和进度刷新频率，停用重力高光、呼吸效果及歌词模糊。可查看主进程和播放服务的适配记录，并导出完整日志（版本、设备、dex 发现结果、功能开关、事件、歌词事件、主进程与播放服务运行日志），不含文件路径；还可从 GitHub Releases 检查更新。 |

## 构建

工程根目录即本仓库，需要 JDK 17 与 Android SDK（compileSdk 37、Build Tools 36.0.0）。

```bash
bash build.sh
```

脚本会运行 `./gradlew assembleRelease`，追加 `META-INF/xposed` 元数据并签名，产物为 `build/Yinli.apk`。release 默认启用 R8 压缩与资源压缩。APK 内包含离线 Folia 资源及可导出的对应源码包。

签名默认读取本机 `/opt/android-sdk/keystore/debug.keystore`，可通过 `KS_FILE`、`KS_PASS`、`KS_ALIAS`、`KEY_PASS` 覆盖。普通环境若没有 `apksign`，脚本会改用 `zipalign` + `apksigner`。本机离线环境可用 `GRADLE_BIN` 指定本地 Gradle。

- `proguard-rules.pro` 保留 LSPosed 入口 `ModuleMain`、Manifest 组件和 SuperLyric API。`isShrinkResources` 已开启。
- 构建版本、包名与入口见 `build.gradle.kts`、`AndroidManifest.xml` 和 `meta/META-INF/xposed/`。
- 本次构建生成的 R8 分区映射位于 `build/outputs/mapping/release/mapping.prt`。排查崩溃时请使用对应版本的映射文件。

## 项目结构

- `java/io/github/whitemoon319/yinli/` — Hook 与歌词核心
  - `ModuleMain.java` — libxposed 入口，含 `onHotReloading` / `onHotReloaded` 热重载
  - `HookInstaller.java` — 安装各项 hook
  - `QqDiscovery.java` / `TargetDiscovery.java` / `DexScan.java` / `Targets.java` — 运行时扫描宿主 APK 的 dex，按结构规则发现混淆后的类与方法，失败时回退到 20.7.5.8 的硬编码值
  - `LyricInjector.java` / `FakeQrc.java` / `LyricResolver.java` / `EmbeddedLyrics.java` / `NeteaseClient.java` — 歌词注入、补全与格式处理
  - `SuperLyricBridge.java` — 发布到 SuperLyric
  - `CoverInjector.java` / `MinibarCoverInjector.java` / `EmbeddedCover.java` — 封面注入
  - `Songs.java` / `Utils.java` — 宿主字段读取与日志等工具
- `src/main/kotlin/io/github/whitemoon319/yinli/` — 模块界面与设置
  - `SettingsActivity.kt` / `Records.kt` — Miuix 设置页、记录存储与 Provider 同步
  - `Yinli.kt` / `Library.kt` — 歌曲状态、封面取色、音源、缓存与导出
  - `HostUi.kt` / `GestureNavigation.kt` / `DesktopHeader.kt` / `Decorations.kt` — 界面生命周期、手势区、顶栏、「我的」净化与账号区重建
  - `PlayerPanel.kt` / `PlayerSheet.kt` / `LyricsCanvas.kt` / `WordTimeline.kt` — 竖屏播放器、菜单与歌词渲染
- `src/main/kotlin/io/github/whitemoon319/yinli/glass/` — 液态玻璃界面（Compose，基于 Miuix）
- `libs/SuperLyricApi-4.0.jar`、`provided/libxposed-api-102.jar` — 随仓库提供的依赖
- `meta/META-INF/xposed/` — `module.prop`、`java_init.list`、`scope.list`（`autoHotReload=true`、`staticScope=true`）
- `docs/technical-notes.md` — Hook 点、运行时 dex 发现规则、歌词/封面注入等技术记录

## 数据与兼容性

- 默认启用联网补词，会把歌名、歌手等查询信息发给所选来源；可在音源优先级中调整或移除来源。
- 手动匹配和图片保存在音璃自己的私有目录；QQ 音乐进程通过校验调用包与 UID 的 Provider 同步配置。自动缓存有容量限制，清理自动缓存会保留手动绑定与自定义封面。
- 歌词翻译优先打开系统翻译应用；需要调用网页时会先询问，只传选中行。分享由用户在系统面板选择目标。
- 测试目标为 QQ 音乐 20.7.5.8 与 21.0.7.8（2.1 起支持 21）。界面依赖宿主运行时视图结构（控件类型、文本、页面层级与几何关系），并非资源 ID；推广卡片、动态页面、特殊播放模式、不同皮肤和横屏表现仍可能随版本变化；原生弹窗、搜索和播放服务仍由 QQ 音乐管理。TV/车机等非标准环境未验证。

## 已知限制

- 真逐字依赖平台曲库（yrc / QRC / KRC），多数歌曲仍使用行级时间或估算逐字。
- 混淆名自动发现依赖锚点字符串和结构规则；QQ 音乐大版本更新后可能回退到旧硬编码，导致对应 hook 失效，可在 `QqDiscovery.ALGO_VERSION` 与 `TargetDiscovery` 中更新规则。
- 视图层结构发现依赖控件类型、文本与页面层级（例如标签项、用户名、Hippy 容器等语义类名和布局关系），不依赖资源 ID；若宿主改名或重排这些结构，需要同步调整 `HostViews` / `Decorations`。
- 歌词同步受 SuperLyric 的标题/时长一致性约束。
- R8 开启后，release 包内的类名已混淆；排查堆栈需要对应版本的 R8 映射。

## 致谢与许可

- 视图注入思路参考 [QFun](https://github.com/oneQAQone/QFun)；底栏与折射代码基于 [miuix-liquid-glass-nav](https://github.com/zoulin3/miuix-liquid-glass-nav) 和 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0），源码中保留了来源说明。
- 歌词动效参考 [Apple Music-like Lyrics](https://github.com/Steve-xmh/applemusic-like-lyrics)、[Gramophone](https://github.com/FoedusProgramme/Gramophone) 和 [InnerTune](https://github.com/z-huang/InnerTune)，未将其源码或依赖打入安装包。
- 音璃原有代码适用 [GPLv3](LICENSE)。内置的 [SuperLyricApi 4.0](https://github.com/HChenX/SuperLyricApi/tree/4.0) 另有授权，详见[依赖许可及来源](docs/licenses/README.md)。
- 引入的 [Folia](https://github.com/chthollyphile/folia-major) 代码、网页适配和原生 `FoliaStill.kt` 适用 [AGPLv3](folia/LICENSE)。两份许可的第 13 条允许组合，AGPLv3 的网络交互特别要求适用于组合整体。第三方素材和依赖另见 [归属说明](folia/NOTICE.txt)。
- 界面使用 [Miuix](https://github.com/compose-miuix-ui/miuix)（Apache-2.0）与 AndroidX / Kotlin 组件。

# 技术记录与实现细节

本文汇总 Hook 点、运行时 dex 发现规则、歌词/封面注入、SuperLyric 桥接与早期实测记录。当前版本的安装与功能说明见根目录 [README](../README.md)。

## mini2

**封面来源。** QQ 音乐的紧凑和展开迷你播放器都可能显示黑胶装饰。它们包含不透明的像素，能通过 mini1 的空图检查。读取宿主图片时同时检查唱片中心、对角高光、暗纹和四角。用户指定的本地封面不做唱片判定。正常的 200 像素封面、深色图片和圆形图片仍可显示。

`ArtworkSource` 区分界面预览、匹配当前歌曲的媒体会话图片和按歌曲读取的封面。前两者允许后续补图。读取原图时若播放器和迷你播放器持有不同的歌曲对象，先比较歌曲标识，再尝试以迷你播放器持有的对象查询原缓存。异步结果在写入前重新检查歌曲、来源和手动封面设置。封面和背景配色同时更新。宿主没有可用图片时保留占位显示。

**收藏状态。** `PlayerPanel` 原来分别从播放进度回调和歌曲收藏查询更新红心。暂停恢复时，过期的媒体会话按钮名称可能覆盖歌曲查询。现在把两者放在同一轮读取里，`FavoriteState` 优先接受当前歌曲的查询结果，包括已取消收藏。确认前可以使用会话信息，切歌后清空上一首的判断。播放页和歌词页两个红心使用同一状态。点击时若最新查询与界面状态相反，先刷新，避免错误反转。读取状态不发出收藏操作。

验证在 Android 独立进程中进行，模拟歌曲对象和暂停会话，并从本地 QQ 音乐安装包读取两种唱片图作输入。回归未操作用户收藏或控制真实播放。其他皮肤、实际图片来源和账号同步时序仍需实机复查。

## mini1

**无标签栏的迷你播放器。** `MinibarAlignment` 在原生 `MinibarRootLayout` 内比较进度框和歌曲行的中心，将位移换算到封面所在父布局。封面、进度框和点击层一起移动，底板对齐窗口实际可用下沿。长按展开、恢复标签栏或退出时撤销调整。无法唯一定位时保留原生图层之间的相对位置。

**独立歌单窗口。** `FragmentActivityWithMinibar` 可以晚于页面创建底部控件。`GlassNavOverlay.Detail` 等待同级页面、底部容器及迷你播放器就绪，在原生控件下添加玻璃，保留宿主点击和动画。详情页不接管首页的标签选择。原生底栏移除时释放局部会话，重建后可以重新挂载。关闭「迷你播放器玻璃」时跳过挂载。

**播放页封面。** `PlayerCoverFrame` 在第一次测量中确定正方形图像尺寸。更新歌词等同曲信息时保留有效封面与配色，换曲或主动清除时失效。每次打开或恢复播放页，若仍缺图，`ArtworkRetry` 随播放进度读取安排最多五次缓存补读，最早在 0、400、1200、2800、6000 毫秒尝试。匹配当前歌曲的媒体元数据发生变化时可另行补图。透明占位图不阻止读取备用图片。若宿主一直没有提供有效图片，则保留占位显示。

测试用合成控件模拟 QQ 音乐 21.0.7.8 的紧凑布局，在 Android 独立进程检查渲染和点击。宿主歌曲缓存的实际到达时间、歌单皮肤与窗口切换仍需装入 QQ 音乐验证。

## 音璃 2.2 构建核验

本次构建为 `2.2`（32），APK 记录的源码提交为 `31c6b970207c5ebbbdca4f644899d44d678b8ed2`。[文件校验值和更新说明](releases/2.2.md)对应这一构建。启动日志中的模块版本改为从 `BuildConfig.VERSION_NAME` 读取，QQ 音乐版本单独记录。

- 与从主仓取得的 2.1.3 正式版 APK 对照，包名、签名证书、权限列表、最低 SDK 33、目标 SDK 35 和 LSPosed 元数据一致。作用域仅含 `com.tencent.qqmusic`。APK 使用 v3 签名并通过对齐检查。
- 在 Android 17 手机上使用系统包管理器读取候选 APK。确认版本、签名、权限与预览页的非导出状态。`AssetManager` 可直接打开 148 个舞台文件，读取的源码包与独立 ZIP 逐字节一致。从源码包解压后离线安装锁定依赖并重建，全部 149 个舞台文件与 APK 一致，其中包括 `source.zip`。
- 已从 2.1.3（31）内存测试版覆盖安装到 2.2（32）。实装 APK 的 SHA-256 与候选一致。QQ 音乐主进程未重启，LSPosed 记录了热重载和重新挂钩。
- 用本次 release 编译后的类重新打包，在设备独立进程执行 10 项测试，全部通过。新增的 `--stage-apk` 在禁止调用 `ContentResolver` 的包装上下文中，逐字节核对了已安装 APK 的 148 个舞台文件。测试仍使用独立进程的系统身份，无法证明 QQ 音乐有相同的包可见性。下文各项预览与性能数据仍归属原测试构建。
- QQ 音乐 21.0.7.8 宿主回归：小米系统拒绝唤起音璃 `SettingsProvider` 时，旧候选出现 `fallback bootstrap`。改为优先从音璃 APK 加载舞台资源后，用户在真机上复测，反馈舞台已正常启动。本次未取得用户复测时同一进程的 `assets=apk`、`ready` 和系统拒绝日志，未据此认定全部样式或所有后台限制场景均通过。

## Folia 歌词舞台

### 2.4-dev · stage1

[样式与背景源码索引](../folia/SOURCES.md) 指向上游固定提交。资源包 `Yinli-Folia-8fc58e18434d6fbd.zip` 含 162 项，其中 134 个 JavaScript 模块、26 个图片及字体文件、入口页和雾笺笔顺表各一份。构建工具合并几何背景的 CSS，并将莫奈绘图线程打进本地模块。播放器保持 WebView 网络、文件和内容访问关闭。封面在后台按比例缩小并编码，原图仍由播放器持有。切歌或封面后到时核对曲目标识和位图，换样式可复用同一首歌的时间轴。

自动背景在有封面的莫奈使用绘画背景，其余共享背景样式使用封面流光。需要图片的效果缺图时退到流光。可选的 WebGL 背景丢失上下文时尝试回退，主渲染器失败则使用全词。绘光、商籁和雾笺按主行时间调度字幕，暂停定位立即重算。莫奈沿用内嵌歌词栏，其余适用样式使用上游字幕层。静止与原生列表共用去重后的副歌词。

舞台有两项独立设置。「舞台背景」决定绘制方式，「舞台配色」选择跟随封面或固定主题。自动配色还读取「液态玻璃 → 封面动态取色」。配置关闭、封面无效或尚未提供时，自动配色回到默认值。跟随封面时，原生静止视图和网页使用同一套颜色。封面流光和莫奈仍直接使用缩图，诺曼将缩图处理为网点或字符画，潜流另从图片提取渐变色。固定主题保留这些图像内容。需要固定底色时可在共享背景的样式上同时选择「纯色」。

`FoliaInput.palette` 在工作线程把位图采样到 24 × 24 像素，跳过透明区域。按 12 个色相区间累计面积，饱和度和亮度参与加权。彩色像素不足可见区域的十二分之一时保留灰阶。将主色转换为暗底、明亮主字、副字和高亮色，切换网页样式时复用同一首歌的取色结果。静止视图收到迟到的封面时只刷新颜色。网页取色和字幕始终在本机处理，预览使用两张合成图，不读取 QQ 音乐的歌曲。

静默样例中，蓝色封面得到 `#0c263b`，暖色封面得到 `#3c1d1a`。这两个样例的三种前景色与纯底色对比度均达到 4.5∶1。动态图片和独立场景的实际对比度随画面变化。云阶的逐字分组和浮名的相机在暂停定位后按当前时间重绘。群唱缩小短屏留白并停用气泡上会裁字的扫光，花火为短屏字幕留出位置。

[舞台设置](images/yinli-stage1-settings.png) · [资源包导入](../folia/README.md#本机导入)

![静默合成时间轴的浏览器对照](images/yinli-stage1.png)

下文涉及旧版内存、设备耗时和启动性能的数据只代表当时版本。

Folia Rear 0.6.5 的 `assets/engine/engine-manifest.json` 列出 15 个模式。音璃按 Folia 上游 `54040f9` 的 [样式清单](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/types/visualizerModes.ts) 提供 19 种。新增的 `cappella`、`machi`、`metaphor`、`tune` 对应群唱、町景、隐喻、调谐。`folia-classic` 映射到上游 `classic`，保留原来的 `classic` 为音璃经典列表。播放器、音乐检索、音频分析、主题编辑和插件系统不在此次移植范围内。

`PlayerPanel` 将相同的已偏移歌词和进度传给 `LyricsCanvas` 与 `FoliaPane`。竖屏时舞台最多占可用高度约 56%，短屏会进一步缩小。横屏全屏舞台就绪后暂停绘制下层原生歌词。`FoliaStill` 直接用原生控件排上句、当前句和下句，在换句时更新。其他舞台首次启用才创建 WebView，按样式动态导入 JS。`FoliaInput` 在后台转换秒级时间，逐字时间缺失时用整句；超过 1200 行、单行 600 字或词、总计 60000 字时保留列表。播放时用 `performance.now()` 在时钟校准之间插值。匀速播放每秒校准一次，位置偏差超过 100 毫秒、倍速改变或暂停时立即校准。暂停后点句跳转会更新画面，位置不变时舞台就绪后停止轮询。退出歌词页、暂停页面或卸载面板时销毁 WebView。

WebView 不注册原生 JS 对象，禁用网络、文件和内容访问。`yinli-stage.invalid` 为内部虚拟来源，只允许对固定文件名和散列命名的本地素材发出 GET 请求。`StagePack` 对所在进程私有目录内的独立 ZIP 核对大小、摘要、条目名和解压上限。预览和 QQ 进程各自读取已校验的资源，APK 内仅保留授权和归属。加载期间保留列表。浏览器渲染进程退出、启动失败或超过 30 秒未就绪时退回全词。独立预览使用同一个容器和合成时间轴，无法代替 QQ 音乐进程中的实播验证。

网页渲染器与原生静止模式的授权和对应源码说明见 [folia/README.md](../folia/README.md)。`python3 tests/check-folia.py build/Yinli.apk` 检查上游清单、JS 依赖、源码归档、独立资源包和 APK 内许可。

### 切换样式与功耗控制

- 同一首歌在已就绪的网页样式之间切换时，保留 WebView、已导入的模块和解析好的歌词，重新创建当前样式的渲染器。同一时刻只运行一个舞台。歌单切换时检查歌曲标识和歌词对象，重新传入时间轴。加载途中再次切换会放弃未就绪的页面，防止异步任务覆盖新舞台。一个页面最多加载 5 种样式、复用 12 次，超过任一限制就重建。切到原生样式时立即销毁网页。
- Folia 样式共用相同的 Android 文字布局。切换时保留 `StaticLayout`、模糊缓存和浏览位置。列表随播放更新的间隔约为 32 毫秒，换句的弹簧动画和手势仍由 Android 单独驱动。
- 全曲浏览时隐藏 WebView，调用当前实例的 `onPause()`，停止给网页发送时钟。停留超过 12 秒释放 WebView，短时返回则按当前进度恢复。浏览时列表只在操作或换句等状态变化时重绘，进度更新间隔约为 100 毫秒。
- 使用上游 `frameRateLimiter.ts`，在动态导入渲染器前安装帧调度器。正常时网页动画的回调上限为每秒 60 次，系统热状态达到 `SEVERE` 时为 30 次。播放时约每 5 秒检查一次热状态。此上限仅作用于舞台页面的 `requestAnimationFrame` 回调，无法控制宿主和所有 GPU 操作，也不代表实际帧率。

### 性能版实测

同一台 Android 17 手机，同一静默示例，预览舞台为 800 × 813 像素。先安装原版 `1949d050…` 连跑两轮，再安装优化版 `d12434b6…` 连跑两轮。每轮打开绘光，依次切换到商籁、绘光、商籁、绘光。记录 `YinliStage` 从收到样式变更到发现舞台就绪的时间。两版均处于系统热状态 3，优化版网页动画回调上限为每秒 30 次。

| 构建与轮次 | 打开绘光（毫秒） | 四次切换耗时（毫秒） | 切完后应用进程 PSS（KiB） |
| --- | ---: | --- | ---: |
| 原版 1 | 2264 | 1780、953、479、781 | 164450 |
| 原版 2 | 991 | 1319、1974、1282、1559 | 168495 |
| 优化版 1 | 1620 | 452、379、296、404 | 153518 |
| 优化版 2 | 937 | 277、315、181、564 | 158524 |

八次切换的就绪耗时中位数从 1300.5 毫秒降至 347 毫秒，两轮切完后应用进程 PSS 的均值从 162.6 MiB 降至 152.4 MiB。这个日志指标含状态轮询间隔，优化版在上游 Pixi 已提交首帧后直接报告就绪，原版还会重复绘制和额外等待两帧。该值不能代表从触摸到屏幕显示的准确延迟。较早的一轮原版预跑为 313、321、347、447 毫秒，中位数 334 毫秒。后台负载、缓存和温控差异大，样本不足以推算固定加速比。

优化版另测雾笺 → 流光 → 雾笺，重新切回雾笺用时 217 毫秒。进入全词浏览超过 12 秒，日志确认网页释放，应用进程 PSS 从 150320 KiB 变为 132094 KiB，返回后 964 毫秒再次就绪。原生静止三行布局已复核，未再出现前一版的裁字。上述内存数字未计独立网页渲染进程。未通过 QQ 音乐实播测量平均帧率或电池消耗。

### 内存优化与设备对照

雾笺的笔顺表有 11,048 个字、126,463 笔和 416,330 个坐标点。旧版会把整份 JSON 解析成嵌套数组，切走后网页还持有这些数组。现在用 1,892,055 字节的二进制表保存原始笔顺和坐标，按码点二分查找，最多缓存 128 个字的已解码笔画。上游渲染器仍管理自己的字形。原始 JSON、转换脚本、修改说明和许可随 `source.zip` 提供。

群唱的头像和表情、雾笺雨滴和调谐点阵字库拆为 25 张 PNG 和一份 FPX。网页按需从同一离线来源读取。构建检查逐份比对上游文件，未降采样。Android 端用 `JSONStringer` 直接写逐字时间轴，通过指定目标来源的 `postWebMessage` 发送 JSON。同曲换样式仍只传样式名。测试包从 25,772,293 字节缩至 21,706,966 字节。

以下均为 Android 17 手机的独立静默预览。WebView 159.0.8154.107，虚拟显示 800 × 1664、320 dpi，舞台 800 × 813。系统热状态为 3，网页动画回调上限每秒 30 次。先测 `d12434b6…`，再测中间试验包，随后测内存优化版 `43c9feb2…`。表中只比较旧版和内存优化版。在 `dumpsys activity processes io.github.whitemoon319.yinli` 中按应用标识核对主进程及其隔离渲染进程，分别读取 `dumpsys meminfo <PID>` 的 `TOTAL PSS`。单位为 MiB，取各自有效轮次的中位数，变化量从未取整的数据计算。详见[逐轮读数](folia-memory.csv)和[测试步骤](../tests/README.md)。

| 采样点 | 主进程旧版 | 主进程新版 | 网页进程旧版 | 网页进程新版 | 网页进程变化 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 原生静止 | 53.6 | 52.2 | 未启动 | 未启动 | — |
| 首次打开雾笺 | 123.1 | 118.0 | 118.0 | 70.1 | -48.0 |
| 雾笺切到流光 | 134.5 | 127.5 | 122.3 | 88.3 | -34.0 |
| 流光切回雾笺 | 135.4 | 132.1 | 126.8 | 92.8 | -34.0 |
| 刚展开全词 | 129.6 | 127.7 | 124.9 | 92.5 | -32.4 |
| 全词超过 12 秒 | 123.8 | 119.5 | 124.4 | 91.3 | -33.1 |
| 全词返回雾笺 | 134.8 | 133.0 | 175.8 | 102.1 | -73.7 |
| 退出雾笺 2 秒 | 114.7 | 110.9 | 70.7 | 66.5 | -4.3 |
| 首次打开绘光 | 129.3 | 124.5 | 93.4 | 92.9 | -0.5 |
| 切到商籁 | 118.6 | 113.3 | 108.7 | 105.2 | -3.4 |
| 绘光和商籁切换四次后 | 130.5 | 126.6 | 130.9 | 124.7 | -6.2 |
| 绘光切到流光 | 136.2 | 129.3 | 137.0 | 132.7 | -4.3 |
| 退出流光 2 秒 | 111.9 | 109.1 | 137.9 | 133.2 | -4.7 |
| 群唱 2 秒 | 112.1 | 109.7 | 89.5 | 68.5 | -21.0 |
| 群唱 5 秒 | 117.2 | 110.9 | 99.8 | 76.1 | -23.6 |
| 退出群唱 1.5 秒 | 94.8 | 88.0 | 99.1 | 76.6 | -22.5 |
| 调谐 2 秒 | 111.1 | 108.4 | 76.4 | 66.9 | -9.5 |
| 调谐 5 秒 | 112.1 | 111.4 | 79.2 | 68.4 | -10.8 |
| 退出调谐 1.5 秒 | 92.6 | 89.8 | 79.4 | 68.1 | -11.3 |

每版各三轮。新版第三轮退出群唱后没有查到进程记录，第一轮退出调谐后的渲染进程采样超时。这两个退出采样点分别按两轮有效值计算，调谐退出后的主进程仍有三轮。未取得的值留空。全词停留超过 12 秒后，主进程中的 `WebViews` 计数已经归零。新版第三轮退出雾笺 10 秒和 30 秒后，渲染进程分别仍有 63.5 和 62.0 MiB。Chromium 进程及缓存可在页面销毁后保留，音璃不会终止可能被宿主其他网页共用的进程。

[19 个样式和全词浏览的真机截图](images/folia-memory.png)来自 `43c9feb2…` 的同一次验证，按选择栏顺序排列。截图时间点随首帧耗时而变，仅用于确认画面和素材能正常显示。绘光和商籁使用的 Pixi 渲染代码与基线相同。中间试验包 `a887344b…` 在每次销毁 Pixi 应用时清空共享资源，四次切换后网页 PSS 中位数为 130.5 MiB，和旧版的 130.9 MiB 接近，未保留该改动。

装回 `43c9feb2…` 后复查了雾笺。暂停期间相隔约 1.3 秒的两张截图完全相同。依次点选另外两行，舞台和列表都更新了，底部按钮仍显示「继续」。恢复播放、短时全词浏览和返回均已出图。另一次全词浏览超过 12 秒，日志确认释放网页，返回后 668 毫秒再次就绪。

#### 就绪时间和测试限制

样式就绪时间含轮询间隔。表中均为毫秒。绘光和商籁互切统计三轮共 12 次，其余各三次。

| 采样点 | 旧版中位数 | 内存优化版中位数 |
| --- | ---: | ---: |
| 首次进入雾笺 | 632 | 1247 |
| 流光切回雾笺 | 191 | 161 |
| 长时间全词浏览后返回雾笺 | 428 | 520 |
| 首次进入绘光 | 1090 | 935 |
| 绘光和商籁互切 | 237.5 | 403.5 |
| 绘光切到流光 | 916 | 2731 |
| 首次进入群唱 | 2670 | 2680 |
| 首次进入调谐 | 935 | 4224 |

调谐首轮对照的差距较大，又按旧、新、新、旧、旧、新的顺序交替复测，分别得到 2970、1066、1458 毫秒和 1819、826、3814 毫秒。两版中位数为 1458 和 1819 毫秒。此轮调谐在就绪约 5 秒后网页 PSS 的中位数从 65.9 降至 61.6 MiB，主进程从 101.1 变为 102.2 MiB。后台负载和热限频使样本波动明显。仅几 MiB 的变化不宜解释为稳定收益。这些读数也无法估计 QQ 音乐实播时的内存增量。

另用试验包 `43ae93c3…` 在调谐启动时并行导入 React 组件、配置与 Pixi。相同热状态下与 `43c9feb2…` 交替各跑五次。原加载顺序为 1884、6419、3378、4805、3503 毫秒，并行导入为 4082、6063、5010、5076、5010 毫秒。中位数从 3503 变为 5010 毫秒，没有观察到缩短等待的效果。已撤回试验，保留 `43c9feb2…` 的按需加载方式。

#### 逐字时间轴编码

在独立 `app_process` 中用前后两版 `FoliaInput.encode` 测量，每行包含 50 个字和 50 个独立时间点。每个样本启动新进程，先编码两行预热。记录 `Debug.getRuntimeStat("art.gc.bytes-allocated")` 前后差值以及 `/proc/self/status` 中 `VmHWM` 的增量。各规模按旧、新、新、旧、旧、新交替执行并取中位数。累计分配量反映编码产生的 Java 堆分配，峰值增量包含进程内其他活动。两项都不包含 WebView，不能当作持续播放的 PSS 降幅。

| 合成输入 | Java 堆累计分配旧版 → 新版 | 进程 RSS 高水位增量旧版 → 新版 | 编码用时旧版 → 新版 |
| --- | ---: | ---: | ---: |
| 100 行，5,000 字 | 3.62 → 2.07 MiB | 2.61 → 1.62 MiB | 34 → 48 毫秒 |
| 1,200 行，60,000 字 | 47.46 → 28.93 MiB | 39.48 → 19.62 MiB | 766 → 310 毫秒 |

### 设备测试记录

Android 17，WebView 159，预览页使用 800 × 1664 虚拟显示和 800 × 813 舞台。安装包 `5c749a67…` 用静默示例覆盖了所有 19 个模式和展开全词。绘光、町景与花火的[截图](images/folia-android.png)来自这一轮。相同的渲染代码按需加载，首次进入和进程内重开使用的缓存不同。一次观察中，绘光 3607 ms、町景 5855 ms、商籁 1663 ms 后收到就绪回调。此时间包括网页与模式初始化，不衡量稳定帧率。

同一预览进程先后启动原生静止和网页静止，应用进程的 `dumpsys meminfo` 总 PSS 分别为 68056 KiB 和 121045 KiB，未计入独立的 WebView 渲染进程。测试有热限频与其他后台负载，先后顺序固定，不能用来估算 QQ 音乐内的常驻增量或耗电。此轮原生静止出现裁字，后续构建改为先计算字号再测量控件。最终安装包哈希以本机工作区 README 为准。QQ 音乐内的实播、双语长句与不同机型均需另外验证。

## 液态玻璃底栏

- LSPosed 作用域为 `com.tencent.qqmusic`，界面挂载在主进程的 `AppStarterActivity`、`FragmentActivityWithMinibar`、`NewPlayerActivity` 和普通播放队列。
- 读取真实标签的标题、顺序和选中项。首页、视频、刷歌、星光和我的分别用房子、播放框、声波、星芒、人物轮廓表示。点击和拖动均交给原生标签处理，选中态跟随宿主。
- 导航宽度跟随标签数量，默认按每项 76dp 和两侧各 4dp 计算，最多占用左右各留 18dp 后的可用宽度。两项为 160dp，三项为 236dp，四项为 312dp。播放器的宽度保持不变。
- 迷你播放器和导航分别决定显隐。二级页面收起导航，保留 QQ 音乐原本提供的播放器。玻璃位于原生控件下方，只接收导航胶囊内开始的触摸。
- 弹出长按菜单或小窗抢焦点时，玻璃随原生控件一起保留。页面是否可见由宿主视图和页面状态决定。完整播放页默认使用 QQ 音乐原界面。
- 主页面去掉原有底栏的固定外边距。适配的歌曲列表可在玻璃下方滚动，滚到末尾时留出底部控件所需的空间。选中不同布局或特殊皮肤时，效果可能有差异。
- 迷你播放器按 `MinibarRootLayout` 的实际高度展开。小封面和 `MinibarRectProgressView` 的圆角共用一套尺寸，跟随原生进度，关闭动态取色时保留原色。
- `glassStyle` 缺省或未知时使用 `liquid`，`hyperos4` 使用 Miuix 的 `GlassNavigationBar` 和 `glassPanel`。Liquid Glass 在 `drawBackdrop` 中叠加饱和度、模糊与圆角透镜。选中胶囊合成标签和页面两层，按压时加入色散、内阴影及速度形变。迷你播放器与队列使用较弱的深度折射。
- 滚动顶栏与队列使用页面底部的局部快照作为背景。队列按面板尺寸以 1/2 线性采样源页面（无 Compose 玻璃时的回退底板改为 1/8 粗采样、双线性放大并叠加半透明主题色），优先取对话框所属 Activity 的 `decorView`，仅在该 Activity 无法解析时回退到最近的活动页面；首个 `OnPreDraw` 投递立即采样，面板尺寸或位置变化后重新采样。自定义首页可见时跳过采样，无快照或采样失败时回退为主题纯色。采样只保存在进程内，独立 Surface 的视频画面可能无法进入背景。
- 玻璃可见时由宿主帧驱动 `PageSampler`：按约 1/4 分辨率采样，并按采样开销在 80/110/160 毫秒（省电 260 毫秒）内节流；同时最多排一个采样任务，内容相同时复用已显示的图像。`QueueSampleScheduler` 将队列的源窗口重绘、面板位置或尺寸变化和失败重试合并到一个主线程回调。首帧立即采样，后续源窗口重绘按上次实际采样时间间隔 200 毫秒（省电 400 毫秒）合并。面板移动或尺寸变化可把任务提前到 80 毫秒后（省电 200 毫秒）。采样失败时最多额外重试两次，关闭时取消回调。
- `FrostCanvas` 采样时，底栏 `TouchGate` 跳过玻璃子视图的绘制，保留底栏的可见性，避免采样引起源窗口再次重绘。
- `PageSampler` 在窗口隐藏时停止待执行的采样并释放缓存位图；队列在面板 detach 时关闭 Compose 层并清空快照引用。Liquid Glass 沿用 `motion`、`glassColor`、`blur`、`lens` 和 `opacity`。底栏与迷你播放器共享倾斜传感器，省电模式或无采样时使用静态高光。
- 模块使用独立的 Compose 生命周期。热重载时旧实例移除监听器和视图，再还原宿主控件。
- 视图注入思路参考 [QFun](https://github.com/oneQAQone/QFun)。滚动顶栏与队列采样参考 [miuix-liquid-glass-nav](https://github.com/zoulin3/miuix-liquid-glass-nav) 中的模板和 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)，保留源码中的来源与许可说明。

## Hook 点（名字由运行时 discovery 得到，下列为 20.7.5.8 实际值）

- `load.model.a.a()`（歌词 loader 回调，内部 `x()` 做状态分发）
  - 状态 ≠ 5（2=LOAD_EMPTY 等）：手动绑定 → 本地 lrc → 内嵌 → 缓存与多音源补全；找到就写 `load.model.a.g` + 调 `G(70)`
- `load.helper.c.b(task, index, …)`（index 0 = 主歌词解析入口）
  - 手动或本地歌词优先，捕获 QQ 原始结果并按单曲设置修正时间，原结果为空时从所选音源补全
- 仅处理当前歌曲 loader `manager.h$n`（`load.model.e` 预取 / `h$o` 搜索跳过）
- 行级解析：`helper.c.d(text, false, false)`；QRC 明文：`helper.c.g(xml, isQrc=true, needDecrypt=false, …, adjustTime)`

## 自动适配 QQ 音乐更新（运行时 dex 发现）

首次启动或缓存失效时自动扫描宿主 APK 的
`classes*.dex`（自研 `DexScan` 极简 DEX 解析，无第三方依赖），用**锚点字符串 + 签名 / 访问标志 / 结构**
重新定位下列目标。

| 目标 | 发现规则 |
|---|---|
| loader 基类 | 代码里出现锚点 `LyricLoad#Loader` 的**顶层抽象类**（有 SongInfo 字段 / 实现单方法 ()V 接口） |
| task 类 | 锚点 `LyricLoad#LoadObject` → 顶层类，含 SongInfo 字段 + 无参 `()I` 方法 |
| helper 类 | 锚点 `LyricLoad#ParseHelper` → 顶层类，含 `(String,ZZ)k` 与 `(String,ZZZZ)k` 静态方法 |
| 回调方法 | loader 实现的单抽象 `()V` 接口方法的同名实现（`a()`） |
| setState / state 字段 | loader 中代码含 `[setState] state=` 的方法（`G(int)`）及其 `iput` 的 int 字段（`f`） |
| notify 方法 | loader 中无参 void、读 state 字段并调用抽象 `I(I)V` 的方法（`C()`） |
| main 字段 | helper.b 调用次数最多的 loader 方法里，首个 `helper.c.b` 调用后 `iput-object` 的 k 类型字段（`g`） |
| player loader | 锚点 `LyricLoad#CurrentLoadManager` → manager 类；其字段类型为本 dex 内继承 loader 基类的内部类（`h$n`） |
| 微云占位方法 | player loader 内声明的无参 void 方法（调用 `LrcParser`/`QRCDesDecrypt` 优先；`N()`） |
| SongInfo getters | task 构造器 `<init>(SongInfo)` 里对 SongInfo 的调用顺序：String 依次 title/artist/album/path，long 依次 id/duration；失败时改用媒体会话锚点 `UCAR_TITLE` / `UCAR_ARTIST` / `TOTAL_DURATION` / `MEDIA_ID` / `ALBUM` 前最近的 SongInfo 调用 |
| 封面入口 | 锚点 `*music/photo_new`（子串）所在的 `$inner` 构建类 → 其 outer 类（`albumpic.b`）里所有 `(SongInfo,int)String` 方法（e/i/o）；同 dex 里调用 outer/inner 的 `(SongInfo,int)String` 方法（`albumpic.c#a/#c`）；锚点 `AlbumImageLoader` 类的 `(SongInfo,int)String`（`image.b#l`） |
| 首页 minibar 封面 helper | 锚点 `MinibarImageLoaderHelper` → 顶层类中静态 `(SongInfo)V` 且代码含 `getSongPic` 日志的方法（`minibar.n1#x`） |
| 主页导航 | `MainDeskNavigateContainer` 锚点、`LinearLayout` 父类、`getItem(int)` 与 `setSelectedItem(int)` 确定 `deskNavClass` 和 `deskNavSelectMethod` |
| 底部播放控制器 | `BottomPlayController` 锚点 + `ClipBottomConstraintLayout` 与 `BottomPlayControllerStyle` 类型字段；再找同时具备 `(Z)V` iput-boolean setter 与 `()Z` iget-boolean getter 的实例布尔字段，得出控制器类、setter 方法和字段名（不写死 `k0`/`o`） |
| 播放环境与循环次数接口 | 在每个含锚点的 dex 上尝试提取；接口同时声明无参 `getPlaySong()->SongInfo`、`getPlayMode()->int` 与 `getOneShotMultiRepeatCount/RemainCount()->int`（21.0.7.8 中接口名/方法名已变化，不再依赖旧 `playEnv` 精确字符串锚点）。环境入口取返回该接口的静态无参方法，优先日志含 `playEnv()` 且不含 `IfConnected` 的实现。 |
| 播放服务接口 | 接口同时声明无参 `getCurrTime/getDuration()->long` 与 `getPlaySpeed()->float`；取其静态字段的持有类与字段名。 |
| lyric k / 行列字段 | k 类 = helper.b 返回类型（不再写死包名）；k 的 lines 字段 / type 字段按名字优先 `e`/`a` 否则按类型（List/int）；行对象的逐字列表优先 `g`，改名时按元素结构（带 String + 两个 long）兜底 |

- **缓存**：结果写入 `/data/user/0/com.tencent.qqmusic/files/yinli_targets.txt`，key =
  `versionCode + lastUpdateTime + ALGO_VERSION`；同版本后续进程/热重载直接 cache hit，不再扫 dex。
- **2.1.1**：播放接口提取不再要求某 dex 精确包含旧 `playEnv` 锚点，只要该 dex 有任一锚点就尝试提取；环境入口按返回接口与 `playEnv()`/`IfConnected` 日志优先级选择。`ALGO_VERSION=7` 强制重新扫描旧缓存。
- **2.1.3**：发现缓存改为临时文件原子替换；设置 Provider 读取失败时按 4s→8s→…→30s 退避重试；进程判定无法确认时按非主进程处理。
- **回退**：任一部分发现失败/缓存校验失败 → 该部分使用 20.7.5.8 硬编码值（模块不至于完全失效）。
- **实测**：设备首次发现主进程 636ms、`:QQPlayerService` 746ms（仅解压 scans 到 classes19/20 两个 dex）；
  之后热重载日志 `discovery: cache hit (...)`。
- **改名校验**：用 JVM 离线测试把 `classes19.dex` 的类描述符原地改成
  `model.a→model.z`、`model.d→model.w`、`helper.c→helper.v`、`manager.h→manager.m`、`manager.h$n→manager.m$t`，
  扫描结果正确给出新类名与全部成员（core=true）。
- **不变假设**：`SongInfo` 类名（`com.tencent.qqmusicplayerprocess.songinfo.SongInfo`）与各锚点日志字符串保持稳定；
  底栏还依赖 `getSelectedItem`、条目方法 `g/i`、控制器布尔字段的 `(Z)V`/`()Z` 结构和页面结构。QQ 音乐变更这些入口后需重新核对。

## 视图层运行时结构发现（2.1 / QQ 音乐 21.0.7.8）

21.0.7.8 重排了混淆资源 ID，新增的 ViewHolder 也会延迟按 ID 查找子视图；因此播放页、首页/我的页面和队列不再按 `R.id` 名称定位：

- **播放页**（`HostViews.kt`）：以全屏 `TouchEventAwareFrameLayout` 为页面根（与音璃 `PlayerPanel` 是兄弟节点），在底部寻找横向排列的 5 个可点击叶子控件；中间按钮明显大于两侧（播放键）且位于下半屏，即识别为 循环/上一首/播放/下一首/队列。进度条取最宽的可见 `SeekBar`；收起按钮取左上角小可点击控件；封面取最大近方形可见图片。播放键/进度条/模式/原生根都不再回退旧资源 ID。
- **首页/我的净化**（`Decorations.kt`）：分类标签按 `*TabView*` 容器筛选标题文本；顶栏按 `TranslationListenableRelativeLayout` 找到 `*SearchInputAnimationView` 的可点击祖先，按全宽 `ImageView` 找背景图；账号卡由 `LightTextView` 向上找到 `RecyclerView` 直接子项，以头像 `AsyncEffectImageView` 与用户名几何关系确定头像、昵称、箭头并重建 `AccountPanel`。
- **账号卡重建**：把保留的头像/角标/昵称/箭头移入 `AccountPanel`，其余原生子视图隐藏但**保留在视图树中**，让宿主 ViewHolder 的延迟 `findView` 仍能返回非空；不摘除子视图。
- **队列玻璃**（`QueueStyle`）：仅在父容器为 `FrameLayout` 或 `CoordinatorLayout` 时，把 `QueueGlassOverlay` 作为面板的兄弟层插入，按面板的尺寸、位置和变换同步 ComposeView，清空原生底板并把面板 elevation 归零；其他父容器保守回退为 `Frost` 采样背景。首帧和几何变化时用 `Frost` 采样源页面，采样层只作为 backdrop 源，材质按 Miuix `GlassDialog` 配方绘制。打开时及每帧 `OnPreDrawListener` 遍历面板，按几何结构隐藏全宽无子控件的细条（原生分隔/阴影）、清除全宽底板背景；给 `RecyclerView` 安装子视图挂载监听，翻页/回收绑定的新行在附加时同步清底板，避免快速滚动闪黑底。
- **播放页收藏与更多**（2.1.2）：`PlayerPanel` 的「更多操作」与收藏按钮不再缺失入口，改为从原生播放页根遍历可点击叶子并按尺寸/形状筛选图标：`更多` 取播放控制栏正上方那一排等距图标的最右项，`收藏` 取右侧中部、位于该行上方的同尺寸图标；不依赖资源 ID 或混淆类名。2.1.3 起两者共用一次图标扫描，并清理 `DesktopInsets` 残留的旧版资源 ID 与未使用的 `HostUi.hostId/child`，桌面父容器改按父子结构判断。
- **边缘手势/顶栏/迷你播放器**：`GestureNavigation` 以 `TouchEventAwareFrameLayout` 和 `ClipBottomConstraintLayout` 定位；`DesktopHeader`/`NativeBottom` 以类名与层级关系定位，不写死混淆 ID。

## 横滑时保留推荐页 · home7

`ListeningSlot.find` 首次识别时依然要求分页对齐。确认后，`Slot` 记住分类容器的直接子页，通过子页横坐标和容器滚动量判断位移。`HomeFeed` 在容器、列表和提示头仍对应同一页时保留面板。绘制前也会检查平移变化和原列表被重新设为可见的情况。滑离时暂停更新检查，拒绝未对齐页面上的操作，滑回后重新核对布局和数据。

`HomeRendering.owns` 确保一个窗口只有一份首页。`active` 和 `panel` 另行判断推荐页是否仍在分类窗口内，避免乐馆继续使用屏外首页的玻璃背景。测试还覆盖了滑动期间更新歌曲、完整滑出后关闭模块、仅用 `translationX` 移动页面以及中途撤销。

### 听屿的相关设计

对照 [听屿源码版本 8a62efb](https://github.com/huleixin/folia-rear-lyrics/tree/8a62efbca7538dd1f2ec30e9d071d4694e9c0264) 复核了页面、绘制和计时行为。音璃沿用 QQ 的分页和播放进程，未引入听屿源码或新的系统作用域。

| 听屿的做法 | 音璃中的对应处理 |
| --- | --- |
| [保留页面并校验操作](https://github.com/huleixin/folia-rear-lyrics/blob/8a62efbca7538dd1f2ec30e9d071d4694e9c0264/tingyu-android/android/app/src/main/java/io/github/huleixin/tingyu/chrome/NativePageRetention.kt) | 保留首页和设置页滚动位置。确认与选择回调核对页面、导航次数、前台状态和当前歌曲。 |
| [等待目标画面](https://github.com/huleixin/folia-rear-lyrics/blob/8a62efbca7538dd1f2ec30e9d071d4694e9c0264/tingyu-android/android/app/src/main/java/io/github/huleixin/tingyu/chrome/StageSettingsHandoff.kt) | WebView 报告就绪后，等待当前页面的可视状态回调，再核对渲染代次、样式和歌词对象，随后交接。 |
| [歌词投影](https://github.com/huleixin/folia-rear-lyrics/blob/8a62efbca7538dd1f2ec30e9d071d4694e9c0264/tingyu-android/android/app/src/main/java/io/github/huleixin/tingyu/lyrics/LyricsProjection.kt) | 列表、静止与网页共用非空行排序、相对词时间和副歌词去重。切歌与退出取消旧任务。 |
| [连续字形进度](https://github.com/huleixin/folia-rear-lyrics/blob/8a62efbca7538dd1f2ec30e9d071d4694e9c0264/tingyu-android/android/app/src/main/java/io/github/huleixin/tingyu/minimal/MinimalLyricTiming.kt) | 原生列表使用 ICU 字形簇边界和实际宽度。无逐字时间时，估算进度还受模拟逐字、动效及省电设置约束。 |
| [字幕避让](https://github.com/huleixin/folia-rear-lyrics/blob/8a62efbca7538dd1f2ec30e9d071d4694e9c0264/tingyu-android/android/app/src/main/java/io/github/huleixin/tingyu/chrome/StageSubtitleLayout.kt) | 读取横屏浮动控制条的实际上沿与底部安全距离，底部字幕在 240 毫秒内移位。控制条移到上半屏后恢复安全距离。 |

## 设置与分区更新 · home6

`YinliUi` 为宿主 View 与设置页 Compose 提供两套配色、外边距和圆角。设置页沿用系统深浅色，宿主界面沿用 QQ 皮肤与已有动态取色设置。`SettingsScreen` 组织山水卡片和三组入口，用 `rememberSaveableStateHolder` 按页面保存滚动状态。`SettingsPage` 用枚举名保存目的页，兼容旧中文页名。由「导航与精简」进入「音璃首页」时，返回键先回上一级。

`SettingsActivity` 管理生命周期、配置监听和提交。只有设置首页和当前歌曲页在前台定期请求曲目信息。`SettingsDocuments` 按固定顺序注册五个文件选择合约，保留封面与歌词导入目标。`SettingsControls` 提供开关、数值与排序控件。具体页面分布在 `SettingsAppearance`、`SettingsPlayback`、`SettingsSong` 和 `SettingsData`，维护操作集中在 `SettingsMaintenance`。

`Yinli.reload` 首次连接后，若仅有 `homePanel`、`homeSections`、`homeShortcuts`、`homeSongCount`、`homeShelfCount` 发生变化，由 `HostUi.applyHomeOptions` 在主线程通知已有首页。宽度、主题、字号、问候语、分区顺序与入口一致时，`HomePanel.bind` 只替换发生变化的分区。其他配置继续走原有更新流程。

`HomeUpdates` 在读取内容时记录已绑定的文本和列表子项。歌名和歌单标题在过滤空值之前登记，避免同一个文本控件清空再填入时漏刷。面板可见且未暂停、未等待加载时，`HomeFeed` 先短间隔复查，随后约每 850 毫秒比对一次，省电模式约 1800 毫秒。最多观察 128 个文本控件，每个列表块最多对照 64 个子项。发现文本或列表变化后再读取分区。封面单独比对图片和位图版本。暂停、移除和关闭时取消检查。

原列表或嵌套列表报告待处理更新时，先让原列表以 `INVISIBLE` 重新排版。若整页数据暂缺或已启用的推荐歌曲全部消失，最多保留旧画面约 1.2 秒，期间阻止过期点击。仍不满足接管条件时交还 QQ。单个条目暂缺时其余条目仍可显示。

## 音璃首页的显示与恢复

`homePanel` 默认关闭，独立于旧 `homeCard` 和 `listeningHome` 设置。每个桌面 Activity 最多创建一个 `HomeFeed`。关闭时注销布局、滚动、绘制监听并取消待执行的更新。离开原桌面或关闭时会放开 QQ 控件和封面引用。返回同一列表时，`HomePanel.onLayout` 在首次布局结束前恢复纵向位置。若歌单标题和顺序都相同，同时恢复横向位置。释放面板后只保留坐标和歌单标题，不保留歌单视图或封面。

1. `HostNavigation.selected` 用 `getSelectedItem()` 的返回对象和各可见标签的 `getItem(tag)` 做身份比对。21.0.7.8 在首次切页前可能没有选中标记，回到首页后两个按钮又会同时保留选中标记。容器能提供选择对象时以该对象为准，找不到唯一项就保留 QQ 页面。缺少接口时只接受唯一的原生选中标记。取色也排除真正选中的标签。
2. `HomeFeed` 在导航回调之后做有限次复查，覆盖标签确认、滑动结束、只改平移属性和适配器就绪的时间差。稳定后只检查已记录的内容。只在用户请求「完整推荐」后保留原列表浏览状态。切页时宿主恢复列表可见性会触发重新判断。浏览原列表时再点玻璃底栏当前的「首页」，会让前台列表回顶并尝试重新接管。暂停和销毁会取消待执行的复查。
3. `ListeningSlot` 只接受可见分页、列表顶部、刷新头收起、带唯一 `MusicHallPersonalMultiPlatBar` 标记的空头部。父容器必须是普通 `FrameLayout`，不能测量隐藏子项或启用布局过渡。`HomeFeed` 先隐藏原列表，随后在同一容器加入一个 `HomePanel`。退出时先移除面板，再恢复原列表。原列表启动传统 `Animation` 时，即使已设为 `GONE` 也可能被 Android 绘制。绘制前检查动画和直接兄弟视图，发现冲突就先隐藏音璃。原生临时页覆盖时暂停音璃的绘制和点击。
4. `HomeSource` 读取已绑定的 QQ 控件。新版每日推荐用图像控件与同级文字轮播共同识别，避免误选视频封面或单独的播放按钮。快捷入口和歌单优先使用已加载的「我的」内容。若个人页未创建，只有用户点了对应入口才打开「我的」，在前台核对目标。下一次触摸、失焦、超时或暂停会终止待执行的操作。横排按个人、推荐、最近听的歌单依次选择。排除节目、播客和广告分区，也过滤带来源与时长的节目行。封面和文字分别更新。
5. `HomeFeed.hold()` 用于直达播放页和桌面 Activity 暂停。保留面板、滚动位置和当前窗口的取样保护，取消入口点击、封面复查、页面扫描和滚动监听。保留绘制前检查，避免宿主在转场中恢复同一列表可见性。直达播放页的 `HostShell` 将桌面整体设为 `GONE`。恢复活动后重新核对原容器。尺寸或适配器发生变化时，给原列表最长约 1.2 秒的 `INVISIBLE` 布局时间，验证后再设为 `GONE`。主动浏览完整推荐、离开原桌面、关闭功能或销毁时，会交还原列表。

推荐页在屏幕内时，`HomeRendering` 以窗口为键，弱引用当前面板和分页信息。`PageSampler` 在排队和执行时清理旧位图，`Frost` 跳过该窗口。开启玻璃时，`HomePanel.dispatchDraw` 将子视图录入同一份 `RenderNode`。节点记录滚动后的可见区域，`GlassNavOverlay` 根据面板和玻璃容器的窗口坐标计算相对位置。`GlassBarScreen` 先填充页面底色，再把节点交给两块玻璃共用的背景层。无可用图像时回退实色。`DesktopInsets` 不改音璃面板的底部留白，在跳过重复的列表遍历前检查底部同层遮挡，退出时恢复原裁切范围。

`PlayerBars` 随 `PlayerPanel` 的横屏布局生效，使用当前窗口的 `WindowInsetsController` 隐藏状态栏和导航栏，并启用边缘滑动临时显示。重新获得焦点时再请求隐藏。竖屏、暂停或移除时恢复之前可见的系统栏和原交互方式，保留「沉浸式底部」设置。分屏与画中画不接管系统栏。

`HomeFeed` 在窗口第一次能确认「首页 → 推荐」的 `OnPreDraw` 中检查布局。主线程的 `onNavChanged` 会先记录候选底栏的弱引用，`homeNav` 仍要验证窗口归属、实际选中模型和桌面状态。只有成功插入新面板的那次绘制会被取消，下一次布局后即可提交画面。首帧前没有读到开关、导航模型不明或推荐区尚无法定位时，保持 QQ 原样。

内容未齐时，`HomeFeed` 仅在首次接管时使用最长约 1.2 秒的加载状态。此时 `INVISIBLE` 允许原列表继续测量和排版，音璃只显示问候、完整推荐和静态占位。收到数据后改为 `GONE`，图片独立刷新。超时、关闭或切页时，只有列表还保持音璃设置的状态才恢复可见。`HomePanelArt` 按卡片尺寸生成山水路径，缺图时根据标题选择配色。收到原图后不改变宿主的回调或绘制范围。

[使用方法与已知限制](home.md) · [离屏测试](../tests/README.md#音璃首页)

## 自动匹配与当前歌曲

- `FakeQrc.timedText` 只解析副歌词时间戳和文字。`Timing.lines` 将 `tlyric` 和 `romalrc` 的每一句分配给最近的主句，容差为 1200 ms。多个候选争用一行时保留时间差最小的一条。`Timing.shiftText` 同步平移时间戳。
- `LyricsCanvas` 以主歌词文字块的中心作为滚动目标，副歌词只参与行高计算。隐藏与原文重复的副歌词。拖动时用二分查找定位选中行，点击行或底部时间按钮才调用宿主定位。普通拖动松手 2400 ms 后恢复跟随。「浏览全部歌词」会保留阅读位置，可以从右侧拖到首句或末句。点「回到当前」退出浏览，不调用宿主定位。
- 原生的聚光、雨窗和海报参考 [Folia 的多模式设计](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer) 中绘光、雾笺和商籁的视觉方向。`LyricScene` 使用 Android Canvas 绘制灯光、雨滴和排版装饰，这三种样式不启动 WebView。`PlayerPanel` 传入封面色，在歌词页菜单临时切换样式。`lyricStyle` 保存默认值 `classic`、`spot`、`rain` 或 `poster`，未知值回退经典。切换会重排文字、清空模糊缓存并保留播放时间。
- 竖屏适配参考了 [Folia 官方画面](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27#展示)，并在本机 Folia 衍生版渲染器中用合成时间轴比对 420 × 650 竖向画面。这三种原生动效只放大当前句，上一句和下一句保留在同一列表里。`LyricFocus` 根据主句长度、布局宽高和副歌词高度安排中日韩短句。主句过长、字形需要连写或窗口过小时改用 `StaticLayout`。换句期间同步调整相邻行的位置，点按和长按使用实际绘制位置。
- 展示列表移除了原来的 3000 行和每行 800 字截断。读取文件和解析时间轴时的体积限制仍生效。测试覆盖 3021 行输入、首尾定位、浏览时播放进度变化和退出浏览。
- `WordTimeline` 依据词起止时间计算上浮曲线。跨行的词仅保留高亮。舞台装饰跟随已有播放时钟，拖动浏览暂时隐藏。`lyricMotion` 控制强度，`lyricLift` 控制逐字上浮。强度为 0、开启省电模式或系统关闭动画时停用新增的位移和粒子效果，保留样式排版和原有歌词跟随逻辑。
- 本地导入：当前歌曲页支持系统文件选择器导入 LRC/YRC/KRC 文本（自动识别 UTF-8/UTF-16/GB18030 编码并校验时间轴）或粘贴剪贴板歌词，写入 `manual` 记录。输入和转换后文档分别限制为 420000 字节。仅含 YRC 的旧记录也会生成行级回退。长按歌词「生成歌词卡片」在后台绘制 PNG 并通过 MediaStore 保存/分享。
- KRC 真逐字：酷狗匹配时优先调用 `krcs.kugou.com/download?fmt=krc`，Base64 解码后按 4 字节 `krc1` 头 + 16 字节循环 XOR 解密（必要时 zlib 解压），把 `[start,dur]<offset,dur,0>字` 行转成 YRC 与 LRC；失败时回退普通 LRC。本地导入也支持 `.krc` 文件。
- 歌词字号和行距分别读取 `lyricSize` 和 `lyricGap`。「性能与诊断」可从 GitHub Releases API 检查更新。
- `Backup` 使用 ZIP 备份 `options.json` 和有绑定的 `manual/`、`cover/` 文件。压缩包最多 24 MB，展开内容最多 64 MB，绑定文件最多 2048 个。导入在私有临时目录核对路径、大小、CRC、配置引用与内容，再合并设置并刷新绑定时间。遇到可捕获的文件或配置写入失败会尝试回滚。进程被强制终止时无法保证多文件回滚。
- `tests/LyricsSmoke.java` 使用合成文本、独立配置和临时目录，在 Android 软件画布上验证字号、拖动、点击、时间轴和备份恢复。运行方法见 [测试说明](../tests/README.md)。

`LyricInjector.loadedDocument` 读取现有播放加载器的主歌词，先检查歌曲标识。`Yinli.completeLyrics` 在初次识别、播放页打开或歌词页进入时补查，必要时向已勾选的来源发起后台匹配。后台结果按曲目标识写入，换歌后不更新其他歌曲的界面。原生歌词的时间修正只处理本次显示或导出，缓存保留原始时间。

封面页与歌词页共用 `PlayerPanel`。`LyricsCanvas` 用 `StaticLayout` 做换行，按播放时间定位当前行，再根据词级时间和排版宽度移动渐变。收藏状态读取当前歌曲的 `SongInfo`，调用 QQ 音乐自身的查询逻辑，实际收藏操作仍通过原生控件执行。进入页面和换歌时重新查询，播放页暂停后停止刷新。

### 动画实现与参考

`WordTimeline.kt` 将每行各词的时间换算为排版后的累计像素距离。`LyricsCanvas.kt` 用每条物理行的位置和文字方向来移动渐变，播放时间由服务校准，帧间采用单调插值。播放页停止显示时取消刷新。实现沿用音璃的 Android Canvas 和 StaticLayout，以下项目用于研究动效思路，未将它们的源码或依赖打进安装包。

| 项目 | 查阅内容 |
| --- | --- |
| [Apple Music-like Lyrics](https://github.com/Steve-xmh/applemusic-like-lyrics/blob/9db9236818464ce83f696ee9c5ff0e5395cb744a/packages/core/src/lyric-player/dom/animation/mask/animator-web.ts) | 词级渐变和间隙处理，以及[按句间隔调节弹簧](https://github.com/Steve-xmh/applemusic-like-lyrics/blob/9db9236818464ce83f696ee9c5ff0e5395cb744a/packages/core/src/lyric-player/base/spring.ts) |
| [Gramophone](https://github.com/FoedusProgramme/Gramophone/blob/b6f2bdfdfe12ccfef84a966661f8b76efe60b934/app/src/main/java/org/akanework/gramophone/ui/components/NewLyricsView.kt) | Android 文字排版、换行、高亮范围与邻行过渡 |
| [InnerTune](https://github.com/z-huang/InnerTune/blob/bfba5ecb16795cfc93ecce73d94ca583bcec917c/app/src/main/java/com/zionhuang/music/ui/component/Lyrics.kt) | 手动滚动与当前行跟随 |

## 网易云接口（2026-12 实测）

- 搜索：`GET https://music.163.com/api/v1/search/get?s=…&type=1&limit=10&offset=0`
  （旧 `/api/search/get`、`/api/cloudsearch/pc`、weapi、eapi 均被 -462 风控）
- 行级：`GET https://music.163.com/api/song/lyric?id=…&lv=1&kv=1&tv=-1&rv=1`
- 逐字：`POST https://interface3.music.163.com/api/song/lyric/v1`（`…&yv=0…`）→ `yrc.lyric`

## 逐字（真 yrc / QRC）

- yrc：`[行起点,行时长](字起点,字时长,flag)字…`（marker 在前）
- QQ `qrc.b.f()` 的 QRC 明文是「**文字在前**」：`[行起点,行时长]字(字起点,字时长)字(…)…`
  → yrc→QRC 需重排，再包 `QrcInfos/…/Lyric_1 LyricContent="…"` 调 `helper.c.g` → type=20 的 k（`t.g` 字列表）
- SuperLyric：yrc → `Line(text,start,end,List<Word>,…)`

## 本地增强 LRC

`LyricResolver.localOnly` 读取同名文件或音频标签后，将文本交给 `EnhancedLrc.parse`。手动导入的 LRC 复用相同解析。普通 LRC 原样保留。带有 `<mm:ss.xxx>` 时间标记的行使用绝对字时间，分别生成供逐字显示的 YRC 和去除标记的逐行 LRC。播放器和 QQ 歌词注入共用解析结果。手动绑定仍优先于自动查找。

行首至首个标记之间有正文时，行起点作为第一个字的起点。若首个标记直接出现在行首，保留它的毫秒精度。行末没有结束标记时，末字延续到下一不同起点或曲末，缺少可用边界时使用 500 ms。反向时间戳使该行退回逐行正文。重复的行时间戳会平移整行字时间，文件偏移和用户偏移各应用一次。

## QQ 音乐原生逐行歌词

`helper.c.b` 返回主歌词后，`LyricInjector.captureOriginal` 先把原始文档交给音璃。开启「优先逐字歌词」和「逐行歌词估算逐字」时，只有类型为 10 或 11、整份文档均无字时间的歌词会进入估算。手动绑定和本地歌词继续优先，翻译与音译走 QQ 原来的解析流程。

QQ 音乐 20.7.5.8 和 21.0.7.8 的 `LrcParser` 都会把末行时长填为 `999999` 毫秒。估算使用行起点和曲长，单曲偏移应用一次。QQ 的 QRC 解析器返回结果后，逐行核对正文、行边界、字数和各字起止时间。核对成功后把新文档交给 QQ，并按同步开关发送给 SuperLyric。读取已加载歌词时，按新文档的弱引用找回原稿，防止把估算结果当作真实逐字保存。解析失败仍沿用已有的逐行与单曲偏移处理。

## 假逐字（没有 yrc 的歌）

- `FakeQrc` 先用当前行起点和下一处更晚的时间戳确定整行时长。同刻的多行共用结束时间，带时间戳的空行只标记停唱。没有空行标记时，两句之间的间奏也会算入上一行。
- 末行没有结束标记时，若歌曲剩余时长在 8 秒以内，就用歌曲结束时间。曲长未知或剩余时间更长时，按每单位权重 330 毫秒估算，限制在 0.5～8 秒。
- 汉字和假名按字分，拉丁文字和数字按词分，组合附加符号与 ZWJ 表情序列保持完整。汉字和假名的基础权重为 1，助词乘 0.72，小假名乘 0.55，拉丁词按估算音节乘 1.45，标点为 0.05～0.18，空格为 0.03，句尾发声词再乘 1.25。
- 按累计权重计算毫秒边界，最后一个词结束于行尾。整行毫秒数少于词元数时合并成一次整句高亮，避免重叠或越界。
- 解析后 k 为 type=20，`t.g` 有字级时序；SuperLyric 从 `t.g` / yrc 生成 `Word` 发布
- 实测《潮间带》：`fake 逐字 QRC parsed: lines=45`（521 字）→ `inject OK (type=20)` →
  `SuperLyric publish OK, words=true`；截图可见「演唱：徵羽摩柯」逐字变绿
- 局限：按估算音节和权重的近似动画（非真实唱腔）；有真 yrc 时优先真 yrc

## SuperLyric 桥接

遇到 `REJECTED_TRACK_MISMATCH` 时，主进程会在约 950 毫秒后核对当前歌曲。曲目标识仍匹配且同步开关开启时，通过 SuperLyric API 再试一次。若已换歌则跳过。下面的成功记录来自早期版本。

- SuperLyric 对 QQ 音乐只有 `QQIdentitySource`（`QQAnchors` 读 SongInfo 身份）+
  `QQNativeFetchSource`/`QQApiSource`（自己走 QQ 接口取词），不读宿主 k 歌词；且模块类加载器隔离
- 本模块内置 SuperLyricApi 4.0 直接 `SuperLyric.publisher().publish(Lyric)`
  （`ServiceManager` → `super_lyric.v4`；同包 com.tencent.qqmusic 自动登记 publisher；
  `PublishGuard` 校验 title 与系统 MediaSession title 一致、时长差 ≤2s）
- 实测：`SuperLyric publish(inject): OK, lines=45, words=true`；`receiver().latest()` 可见
  `title=潮间带, lines=45, publisher=com.tencent.qqmusic`（摘要活动 publisher 以系统判定为准）

## 热重载与早期版本的实测记录

下文保留各功能开发时的技术记录和曲目样例。当前版本的操作说明见文档开头。

- `module.prop`: `autoHotReload=true`；`ModuleMain` 实现 `onHotReloading`（返回 true）与 `onHotReloaded`
  （旧 HookHandle 全部 unhook → `ActivityThread.currentApplication().getClassLoader()` →
  `LyricInjector.resetForHotReload()` → `HookInstaller.install()`）
- 实测 QQ 音乐运行中（PID 12539 不变）`pm install -r`：
  ```
  onHotReloading: accept hot reload, process=com.tencent.qqmusic
  onHotReloaded: unhooked 2 old handles ... pkg=com.tencent.qqmusic
  LyricInjector init OK, qrc=true → hooks installed
  ```
  主进程 + `:QQPlayerService` 均热重载；切回《潮间带》`fake 逐字→inject OK→SuperLyric publish OK` 正常
- 首次装载支持热重载的版本需要重启一次 QQ 音乐（上一代还是 autoHotReload=false）

## 微云网盘占位词（“音乐来自微云音乐网盘”）

- 现象：QQ 音乐里从**微云音乐网盘**播放的歌，歌词区显示“音乐来自微云音乐网盘”——这是
  `manager.h$n.N()` 的写死占位词，`V()` 命中 `songInfo.n6() && musicdisk.module.f.u().K(songInfo)` 后直接
  `N(); C(); return;`，两个原有 hook 都不会被调用
- 处理：hook `manager.h$n.N()` → 尝试本地 `.lrc`/内嵌 → 网易云；成功则写 `g` + `f=70` 跳过占位
  （主线程需要联网时：先让占位显示，后台拿到词后检查 loader 还被当前播放持有 `f==70`，
  替换 `g` 并 `C()` → `I(70)` → `u0` 刷新 UI），并 `SuperLyric publish(cloud-net)`
- 实测（QQ 音乐运行中热重载后）：
  ```
  netease hit: id=3419557853 … yrc=0
  fake 逐字 QRC parsed: lines=45
  cloud inject OK: 潮间带 (type=20, lines=45)
  SuperLyric publish(cloud-net): OK, lines=45, words=true, title=潮间带
  SuperLyric latest(+0.8s): title=潮间带, lines=45, index=1, publisher=com.tencent.qqmusic
  ```
  超级岛显示当前歌词行（“的桨 破烂的帆 载满一身 无用的勇敢”）

## 封面注入

- 触发点：QQ 取封面 URL 的入口 `albumpic.c.a(SongInfo,int)` / `albumpic.b.e` / `albumpic.b.i` /
  `business.image.b.l(SongInfo,int)`；**仅当原 URL 为空**才注入（在线歌原 URL 如
  `https://y.gtimg.cn/music/photo_new/T002R800x800M000….jpg` 原样保留）
- 封面来源：
  1. 本地音频内嵌封面：FLAC `PICTURE` 块 / MP3 `APIC` / MP4 `covr` / 同目录同名或 cover/folder/album 图片
     → 写到 `<app cache>/yinli_cover/c_<hash>.jpg|png` → 返回 `file://…` URL
  2. 网易云封面：`/api/song/detail?ids=[id]` → `songs[0].album.picUrl`（随搜词结果缓存）
- 实测《潮间带》（原 URL 空）：
  ```
  cover albumpic.b.e: orig empty -> file:///data/user/0/com.tencent.qqmusic/cache/yinli_cover/c_f5cf1016.jpg song=潮间带
  cover albumpic.c.a: orig=file:///.../c_f5cf1016.jpg
  cover image.b.l:   orig=file:///.../c_f5cf1016.jpg
  ```
  在线歌《俟时流光》orig 非空保持原样；logcat 无加载报错；锁屏媒体卡封面已变成曲绘

## 首页 minibar 小封面（注入 Bitmap，绕开 file:// 限制）

- 现象：播放页/锁屏封面正常，但**首页底部 minibar 小封面**仍是默认灰底音符占位图
- 原因：minibar 不走 URL 图片加载，而是 `MinibarImageLoaderHelper`（`ui.minibar.n1`）用 Bitmap LRU 缓存
  分发给监听者；它用 Tencent ImageLoader 加载 `albumpic.c.a` 返回的 `file://…` 会失败并把该歌记入
  “无封面”缓存 → 一直显示默认 `a.t()` 占位图
- 处理：hook 它的 getSongPic 入口 `n1#x(SongInfo)`（主进程才装；`:QQPlayerService` 里该类会触发
  `usercustom.k` 的 `AssertionError: should not call in other process`，必须跳过）：
  1. 若 `CoverInjector` 给的是 `file://`（本地内嵌/同目录封面），直接 `BitmapFactory.decodeFile` 解码；
  2. 清空“无封面”缓存 `c`（MinibarPicLruList）；
  3. 反射调用它的私有 `n(SongInfo,Bitmap,String)` 把 `(url,bitmap)` 放进 LRU 缓存 `b`；
  4. 放行原方法 → 原缓存命中逻辑把真封面通过监听者发给 minibar
- 反射只按结构定位（单例字段 / `(SongInfo,Bitmap,String)V` / List 型缓存），且 `init` 阶段只取反射元数据
  不读静态字段，避免提前触发宿主类初始化；热重载后延迟 1.5s 调用 public `w(SongInfo)` 刷新当前歌曲
- 实测：《潮间带》日志 `minibar cover preload OK: 潮间带 1200x1200 (c_f5cf1016.jpg)`，
  首页底部 minibar 显示曲绘；服务进程日志 `skip minibar cover hook in non-main process`，无崩溃

## 匹配防误配

- 歌名精确 + 时长差 ≤3s → 100；≤6s 且歌手匹配 → 80；否则 0（拒绝）；无时长信息时按歌手/歌名
- 实测：本地《雪人》（信弦同人 304.5s）搜到范晓萱/王力宏等 282~298s → 全部 0 分拒绝不配错
- 《潮间带》251.5s 与网易云 3419557853 一致 → 100 分

## 已知限制

- 真逐字依赖平台曲库（yrc/QRC/KRC）；《潮间带》《雪人》都没真逐字
  （网易云 App 自己下载的 LrcDownload/3419557853 里 `yrc=""`、`yrcVersion=0`、`karaokeLyric=""`）
  → 《潮间带》走假逐字；《雪人》无正确词（除非本地 lrc/内嵌）
- 混淆名自动发现：升级 QQ 音乐后首次启动需扫描 APK 的 dex（约 0.6~0.8s/进程，一次），随后走缓存；
  若新版改了锚点字符串或新增逻辑（不在上述结构规则内），可能回退旧硬编码导致对应 hook 失效，
  可 bump `QqDiscovery.ALGO_VERSION` 并调整 `TargetDiscovery` 规则
- 逐字仍是 QRC/假逐字（无真 yrc 时）；SuperLyric 同步受 PublishGuard 的标题/时长一致性约束

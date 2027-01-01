<div align="center">
  <img src="docs/images/yinli.svg" width="88" height="88" alt="音璃图标">
  <h1>音璃 · QQ 音乐增强</h1>
  <p>在 QQ 音乐里看逐字歌词、用横屏播放页，按自己的习惯调整首页和导航。</p>
  <p><strong>LSPosed 模块</strong> · Android 13 及以上 · libxposed API 102</p>
  <p>
    <a href="https://github.com/WhiteMoon319/Yinli/releases/download/v2.9/Yinli-2.9.apk"><strong>下载音璃 2.9 APK</strong></a> ·
    <a href="https://github.com/Xposed-Modules-Repo/io.github.whitemoon319.yinli/releases/latest">LSPosed 模块仓</a> ·
    <a href="CHANGELOG.md">更新日志</a> ·
    <a href="docs/usage.md">使用指南</a> ·
    <a href="docs/releasing.md">发版指南</a> ·
    <a href="https://github.com/WhiteMoon319/Yinli/actions/workflows/build-release.yml">Actions 工作流</a>
  </p>
</div>

## 快速开始

1. 安装音璃，在 LSPosed 中启用模块，**作用域只勾选 QQ 音乐**（`com.tencent.qqmusic`）。
2. 播放结束后完整重启 QQ 音乐。首次启动或 QQ 音乐升级后，音璃会扫描安装包并缓存适配结果。
3. 进入 **QQ 音乐 → 设置 → 音璃设置 → 播放页**，开启「音璃播放页」。播放一首普通单曲，轻点迷你播放器的歌名，再点封面查看歌词。

如果只想在 QQ 原生界面使用歌词补全，可以跳过第 3 步。使用歌词和界面功能无需登录网易云音乐，也无需导入扩展脚本。

![音璃的绘光、町景、花火和全词浏览界面](docs/images/folia-android.png)

*图为 Android 独立预览，使用静默示例。* [查看设置界面](docs/images/yinli-2.5-settings.png) · [查看首页与导航](docs/home.md) · [查看 19 种舞台样式](docs/images/folia-memory.png)

## 常用设置

| 想做什么 | 从哪里开始 |
| --- | --- |
| [绑定歌词、调整时间或更换封面](docs/usage.md#逐字歌词) | 在桌面打开音璃应用，点顶部「当前歌曲」。歌词提前 0.5 秒时，将「时间偏移」设为 `+500 ms` |
| [只使用真实逐字时间](docs/usage.md#选择歌词来源) | 音璃应用 → 音源与缓存，开启「优先逐字歌词」，关闭「逐行歌词估算逐字」。支持内嵌、同名文件和手动导入的增强 LRC |
| [横屏、全屏或调整播放按钮](docs/usage.md#播放页与手势) | QQ 音乐 → 设置 → 音璃设置 → 播放页。横屏时点封面展开歌词，按返回键恢复分栏 |
| [切换 Folia 舞台](docs/usage.md#folia-舞台) | 在「歌词与舞台」预览样式。网页样式需在 QQ 播放页「⋯ → Folia 资源包」另行下载或导入 |
| [自定义推荐页和玻璃底栏](docs/usage.md#首页与导航) | 在「音璃首页」开启实验首页，点「完整推荐」返回原列表。导航样式和显示项目分别在「液态玻璃」「导航与精简」调整 |
| [跨设备播放网易云收藏](docs/catalog-search.md#网易云跨设备) | 在两端分别登录，等 QQ 同步「我喜欢」后点按单曲。旧收藏按提示选择版本。进度接续和收藏索引在「音源与缓存 → 网易云跨设备」 |
| [备份设置、手动歌词和封面](docs/usage.md#备份与恢复) | 音璃应用 → 备份与恢复。恢复时可选择保留已有的歌曲绑定，请单独保存扩展脚本和来源清单 |

## 两种可选的音源功能

**给正在播放的歌曲换源**　打开音璃应用的「音源与缓存 → 扩展音源」，启用后导入可信的 LX Music 或 MusicFree 脚本。在音璃播放页点歌名旁的「换源」，选择匹配版本；QQ 原生播放页在音璃播放页关闭或回退时也会显示独立换源入口。换源保留当前队列位置，切歌后释放。音璃不附带音源脚本。[导入、订阅和换源指南](docs/ext-sources.md)

**在 QQ 音乐里搜索网易云单曲**　进入 QQ 音乐的「设置 → 音璃设置 → 音源与缓存」，打开「网易云单曲混排」。需要点播时再开启「QQ 内播放」，在这里扫码登录。先从普通歌单播放一首歌，再点带网易云标记的搜索结果。[点播、收藏和登录指南](docs/catalog-search.md)

> 扩展音源、自动替换、网易云混排和点播默认关闭。扩展脚本在导入校验时就可能联网，搜索和播放可能向第三方发送歌曲信息。启用扩展后，带链接的来源默认会检查更新，流式失败可能下载完整文件。联网补词默认开启，可在「音源与缓存」单独关闭。请只使用有权访问的内容，平台的会员、试听与地区限制仍然生效。

## 兼容范围

| 功能 | QQ 音乐 20.7.5.8 | QQ 音乐 21.0.7.8 |
| --- | --- | --- |
| 界面和歌词 | 适配目标 | 适配目标 |
| 网易云单曲混排 | 依赖运行时识别 | 依赖运行时识别 |
| 网易云在线点播和收藏 | 未开放 | 仅限已核验的安装包，同版本其他渠道包可能不兼容 |
| 扩展音源换源 | 已离线定位数据源，未验证实播 | [贡献者真机验证记录](https://github.com/WhiteMoon319/Yinli/pull/4#issuecomment-8214814239) |

QQ 音乐更新后，部分入口可能发生变化。若找不到设置或功能失效，先在音璃应用的「性能与诊断」查看主进程和播放服务的适配记录。[常见问题](docs/usage.md#常见问题) · [适配原理](docs/technical-notes.md)

## 下载与升级

**稳定版 2.9（41）** · [更新日志](CHANGELOG.md) · [全部附件](https://github.com/WhiteMoon319/Yinli/releases/tag/v2.9) · [配套源码](https://github.com/WhiteMoon319/Yinli/releases/download/v2.9/Yinli-2.9-source.zip) · [SHA-256 校验清单](https://github.com/WhiteMoon319/Yinli/releases/download/v2.9/SHA256SUMS.txt)

- 同签名的 2.4、2.5、2.5.1、2.6、2.6.1、2.7 和 2.8 可直接覆盖升级。升级后打开一次音璃，再完整重启 QQ 音乐即可，无需清空队列或缓存。若旧版检查更新弹窗看不到按钮，可直接[下载 APK](https://github.com/WhiteMoon319/Yinli/releases/download/v2.9/Yinli-2.9.apk)。
- 现用包名为 `io.github.whitemoon319.yinli`。早期 `io.github.qqmusiclrc` 无法覆盖升级，请先备份并避免同时启用两个模块。
- [Folia 舞台包](https://github.com/WhiteMoon319/Yinli/releases/download/v2.9/Yinli-Folia-8fc58e18434d6fbd.zip) 沿用 2.4 的同名 ZIP，已导入的无需重下。预览页和 QQ 播放页各自保存资源。[本机导入步骤](folia/README.md#本机导入)

## 反馈与贡献

先[搜索已有反馈](https://github.com/WhiteMoon319/Yinli/issues?q=is%3Aissue)。提交时请移除账号、二维码、Cookie、令牌、私人订阅链接和个人路径，日志只保留问题发生前后的必要片段。

[问题反馈](https://github.com/WhiteMoon319/Yinli/issues/new?template=01-bug.yml) · [QQ 音乐版本适配](https://github.com/WhiteMoon319/Yinli/issues/new?template=02-compatibility.yml) · [功能建议](https://github.com/WhiteMoon319/Yinli/issues/new?template=03-feature.yml)

欢迎直接提交 PR。[贡献指南](CONTRIBUTING.md) 包含构建步骤、项目结构和验证建议。也可以从[回归测试](tests/README.md)或[完善使用指南](docs/usage.md)开始。

## 致谢与许可

- 开发分支的更新弹窗使用 [commonmark-java 0.24.0](https://github.com/commonmark/commonmark-java) 解析 Markdown。[BSD 2-Clause 许可](docs/licenses/commonmark-BSD-2-Clause.txt)随构建产物分发。

感谢 [@z1298808165](https://github.com/z1298808165) 在 [PR #4](https://github.com/WhiteMoon319/Yinli/pull/4) 中实现 LX Music 与 MusicFree 扩展音源、播放页换源和订阅管理，并在真机上验证了切歌、进度跳转和首块读取失败后的回退。感谢 [@liwiprs](https://github.com/liwiprs) 在 [Issue #3](https://github.com/WhiteMoon319/Yinli/issues/3) 中用截图帮我们定位内嵌歌词显示时间戳的问题。

- 感谢 huleixin 和[听屿](https://github.com/huleixin/folia-rear-lyrics)贡献者。音璃使用和改编了听屿的曲目分组、登录、取源与音质选择代码。详见[对应版本和源码](docs/catalog-search.md#来源和许可)及 [AGPLv3](folia/LICENSE)。
- 音璃原有代码适用 [GPLv3](LICENSE)。内置的 [SuperLyricApi 4.0](https://github.com/HChenX/SuperLyricApi/tree/4.0) 另有授权，详见[依赖许可及来源](docs/licenses/README.md)。
- 引入的 [Folia](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27) 代码、网页适配和原生 `FoliaStill.kt` 适用 [AGPLv3](folia/LICENSE)。GPLv3 和 AGPLv3 的第 13 条允许组合，AGPLv3 的网络交互特别要求适用于组合整体。第三方素材和依赖另见 [归属说明](folia/NOTICE.txt)。
- [扩展音源依赖与许可](tools/ext-runtime/THIRD_PARTY_NOTICES.md)涵盖 LX Music 搜索模块、QuickJS 和随包分发的 JavaScript 依赖。

<details>
<summary>界面与歌词动效参考</summary>

- 视图注入思路参考 [QFun](https://github.com/oneQAQone/QFun)。底栏移植自 [SukiSU Nova](docs/licenses/README.md#liquid-glass) 的 Liquid Glass 实现，迷你播放器与队列复用透镜效果。HyperOS 4 材质使用 Miuix 的 `GlassNavigationBar` 和 `glassPanel`。滚动顶栏与队列回退采样基于 [miuix-liquid-glass-nav](https://github.com/zoulin3/miuix-liquid-glass-nav) 和 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0），源码中保留了来源说明。
- 歌词动效参考 [Apple Music-like Lyrics](https://github.com/Steve-xmh/applemusic-like-lyrics)、[Gramophone](https://github.com/FoedusProgramme/Gramophone) 和 [InnerTune](https://github.com/z-huang/InnerTune)，未将其源码或依赖打入安装包。
- 界面使用 [Miuix](https://github.com/compose-miuix-ui/miuix)（Apache-2.0）与 AndroidX / Kotlin 组件。

</details>

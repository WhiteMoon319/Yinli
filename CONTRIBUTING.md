# 参与音璃开发

[返回首页](README.md) · [已有反馈](https://github.com/WhiteMoon319/Yinli/issues) · [提交前检查](.github/pull_request_template.md)

欢迎直接提交修复、功能或文档改进。还没有实现时，也可以先用 [Issue 表单](https://github.com/WhiteMoon319/Yinli/issues/new/choose) 说明使用场景。一个 PR 尽量聚焦一个问题，便于单独验证和回退。

## 本地构建

使用 JDK 17、Android SDK 37 和 Build Tools 36.0.0。在仓库根目录配置 `ANDROID_HOME` 或本机 `local.properties`，然后运行以下命令。

```sh
./gradlew testDebugUnitTest assembleDebug
```

调试 APK 位于 `build/outputs/apk/debug/`。需要在 LSPosed 中验证模块时，请使用项目的打包脚本，确保 Xposed 元数据已写入 APK。

```sh
bash build.sh
```

`build.sh` 执行 `assembleRelease`，添加 `META-INF/xposed`，再对齐并签名，输出 `build/Yinli.apk`。脚本优先调用 `apksign`，否则使用 `zipalign` 和 `apksigner`。使用本地测试密钥时，按[脚本](build.sh)配置 `KS_FILE`、`KS_PASS`、`KS_ALIAS` 和 `KEY_PASS`，并检查本机 SDK 工具路径。不同签名无法直接覆盖官方版。请勿提交密钥、本机配置、私人音源脚本或构建产物。

仓库包含预构建的扩展脚本。修改 JavaScript 时请按[扩展运行时构建说明](tools/ext-runtime/README.md)同步源码、产物和许可。Folia 网页舞台使用[独立构建流程](folia/README.md#构建与分发)。

正式版的版本号、签名校验、双仓发布和中断恢复见[发版指南](docs/releasing.md)。 正式签名环境当前在手机工作区；GitHub 发布由预览工作流和隔离的发布环境处理。

## 选择验证方式

| 改动 | 建议验证 |
| --- | --- |
| 适配 QQ 音乐 | 按接口、签名和调用关系在运行时定位。核对缺失、多个候选和缓存失效时的回退。分别记录离线扫描和真机结果 |
| 歌词与播放页 | 用合成歌词覆盖时间偏移、逐字和逐行回退。界面改动可附深浅色、横竖屏或大字号对照 |
| 队列与扩展音源 | 用独立测试数据核对切歌、取消、超时和回滚。说明开关默认值、网络请求、缓存和账号影响 |
| 文档 | 核对页面路径、版本与链接。区分已发布功能和开发分支改动 |

本机有两版 QQ 音乐安装包时，可以在仓库根目录进行离线扫描。将路径换成本地文件，安装包无需提交。

```sh
bash tests/check-playback.sh /path/to/21.0.7.8.apk /path/to/20.7.5.8.apk
```

[设备隔离测试](tests/README.md)使用独立进程与测试数据。[外部音频实验](tests/external-audio/README.md)单独构建。离线定位成功只表示找到了入口，不能据此扩大点播或收藏的适配范围。请保留现有权限检查，并尊重平台的播放授权。

## 提交 PR

- 以 `main` 为基础，按作用域拆分提交。示例为 `fix(lyrics): 保留增强 LRC 的首字时间`、`test(lyrics): 覆盖行首时间舍入`、`docs(player): 补充横屏操作说明`。
- 在 PR 描述中说明改动前后的行为、验证方法和未覆盖的场景。相关讨论可用 `Refs #编号` 引用，确认合并即可解决时再用 `Closes #编号`。
- 引入或移植第三方代码时，保留作者、上游版本、链接及许可。日志和附件请移除账号、授权信息、二维码、订阅地址和个人路径。

## 项目结构

- `java/io/github/whitemoon319/yinli/` — Hook 与歌词核心
  - `ModuleMain.java` — libxposed 入口，含 `onHotReloading` / `onHotReloaded` 热重载
  - `HookInstaller.java` — 安装各项 hook
  - `CatalogDiscovery.java` — 识别设置、单曲搜索、文件工厂、歌曲模型、队列和收藏入口。新入口没有旧版混淆名兜底
  - `QqDiscovery.java` / `TargetDiscovery.java` / `DexScan.java` / `Targets.java` — 运行时扫描宿主 APK 的 dex，按结构规则发现混淆后的类与方法，部分旧入口保留 20.7.5.8 的兼容值
  - `LyricInjector.java` / `FakeQrc.java` / `LyricResolver.java` / `EmbeddedLyrics.java` / `NeteaseClient.java` — 歌词注入、补全与格式处理
  - `SuperLyricBridge.java` — 发布到 SuperLyric
  - `CoverInjector.java` / `MinibarCoverInjector.java` / `EmbeddedCover.java` — 封面注入
  - `Songs.java` / `Utils.java` — 宿主字段读取与日志等工具
- `src/main/kotlin/io/github/whitemoon319/yinli/` — 模块界面与设置
  - `HostSettings.kt` / `HostScreen.kt` — QQ 内设置入口、全屏导航、选项保存和页面布局
  - `CloudLogin.kt` / `CloudSession.kt` / `CloudApi.kt` / `CloudEapi.kt` — 扫码授权、会话、取源与账号验证
  - `CloudSearch.kt` / `CatalogSearch.kt` / `SearchRows.kt` / `SearchLane.kt` — 单曲搜索、分组与列表复用
  - `CatalogPlayer.kt` / `CatalogQueue.kt` / `CatalogFavorite.kt` / `CloudStream.kt` — 点播、队列、收藏和分段读取
  - `SettingsActivity.kt` / `SettingsPage.kt` / `SettingsScreen.kt` — 设置生命周期、路由与页面分组
  - `SettingsDocuments.kt` / `Records.kt` — 文件选择、记录存储与 Provider 同步
  - `Yinli.kt` / `Library.kt` — 歌曲状态、封面取色、音源、缓存与导出
  - `HostUi.kt` / `GestureNavigation.kt` / `DesktopHeader.kt` / `Decorations.kt` — 界面生命周期、手势区、顶栏、「我的」净化与账号区重建
  - `HostShell.kt` / `HostTransport.kt` / `Playback.kt` / `FloatingTransport.kt` — QQ 窗口、会话、服务读取与全屏播放控制
  - `PlayerPanel.kt` / `PlayerLayout.kt` / `PlayerSheet.kt` / `LyricsCanvas.kt` / `WordTimeline.kt` — 横竖屏播放器、菜单与歌词渲染
  - `EnhancedLrc.kt` — 内嵌及本地增强 LRC 的字级时间与逐行回退
  - `ExtSettings.kt` / `HostExtSettings.kt` / `ExtPicker.kt` — 扩展音源管理与换源界面
  - `ExtRuntime.kt` / `ExtStore.kt` / `ExtUpdater.kt` — 脚本运行、存储和订阅更新
  - `ExtOverride.kt` / `ExtRemoteSession.kt` — 换源确认、回滚和流式读取
  - `StagePack.kt` / `FoliaPane.kt` — 资源包校验、离线请求和舞台生命周期
- `src/main/kotlin/io/github/whitemoon319/yinli/glass/` — 液态玻璃界面（Compose，基于 Miuix）
- `libs/SuperLyricApi-4.0.jar`、`provided/libxposed-api-102.jar` — 随仓库提供的依赖
- `meta/META-INF/xposed/` — `module.prop`、`java_init.list`、`scope.list`（`autoHotReload=true`、`staticScope=true`）
- `docs/technical-notes.md` — Hook 点、运行时 dex 发现规则、歌词/封面注入等技术记录
- `tools/ext-runtime/` 和 `assets/ext/` — 扩展运行时的构建源码、许可与打包后的 JavaScript

Release 开启 R8 和资源压缩。`proguard-rules.pro` 保留模块入口、Manifest 组件、SuperLyric API 和 QuickJS 所需的类。定位崩溃时使用相应构建的 `build/outputs/mapping/release/mapping.prt`。

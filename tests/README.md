# 歌词和备份回归测试

在项目根目录完成 release 编译后运行 `bash tests/build-smoke.sh`。脚本使用 Gradle 缓存中的 Kotlin 标准库、Android SDK 37 和 Build Tools 36.0.0。可通过 `ANDROID_HOME`、`ANDROID_JAR` 和 `KOTLIN_JAR` 指定本机路径。

将 `build/lyrics-smoke.jar` 复制到 Android 测试设备上的独立临时目录。下列命令在具有标准 Android 环境变量的设备 shell 中运行，假定已把该目录设为当前目录。测试会在这里新建测试用的 `manual/` 和预览图，请使用空目录，避开实际应用数据。

```sh
chmod 444 lyrics-smoke.jar
CLASSPATH="$PWD/lyrics-smoke.jar" app_process /system/bin io.github.whitemoon319.yinli.LyricsSmoke "$PWD"
```

程序检查双语匹配、时间偏移、YRC 行级回退、读取上限、无效 ZIP、写入失败回滚、合并恢复，以及 16、24、38 三档字号下的点行、拖动、时间按钮和首行上方空白区域。另有四种歌词样式的切换、点击定位、逐字推进、相同时间帧复现、默认样式读取、省电与动效强度为零时的静态渲染测试。全曲浏览测试在 3021 行数据中检查首尾跳转、浏览期间的播放位置变化，以及不跳转直接恢复跟随。Folia 测试检查 19 种样式的输入、相对时间、整句回退、字符转义和超限处理。成功时打印九行 `PASS` 并返回 0。测试进程用自己的 `Yinli` 配置替身，无需启动 QQ 音乐。软件画布截图不包含硬件模糊效果，也无法代替宿主进度条和系统分享面板的交互验证。

在命令末尾追加 `--preview` 可用合成时间轴和示例文字输出三种舞台样式的并排预览。程序会写入 `style-preview.png` 和 `frames/` 下的 130 张 WebP 图片，帧间隔为 40 毫秒。测试不访问曲库或音频。

## Folia 集成测试

在项目根目录运行 `python3 tests/check-folia.py build/Yinli.apk`。省略安装包路径时只校验工程内的样式清单、模块依赖和源码。该脚本不判断画面。使用设置中的静默预览逐个检查首帧、换句、暂停、点句跳转、全词与返回。`FoliaPreview` 不对外部应用开放。对比静止模式时，预览页的 `mode=still` 默认为原生实现，额外带 `webStill=true` 可加载上游网页实现。测量 WebView 的进程开销应将应用与其独立渲染进程分开记录。

### 性能回归

`node tests/folia-performance.mjs` 使用 Node.js 24 直接加载打包后的入口。测试通过模拟 120 Hz 时钟检查 60、30、60 三个帧率上限和取消回调，用测试组件检查样式切换时歌词引用、旧渲染器销毁、暂停、定位和重置。它不测 GPU 帧率。

设备上可用同一条静默时间轴在绘光和商籁之间连续切换四次，记录 `YinliStage` 日志中各次 `ready` 所需时间和 `reuse`。单独记录首次打开，避免混入切换时间。再切到全词，先立即返回，随后重复一次并停留 12 秒以上，检查恢复时是否按新进度加载。对比需要注明热状态、测量顺序、WebView 版本以及是否计入独立渲染进程。

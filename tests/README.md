# 歌词和备份回归测试

在项目根目录完成 release 编译后运行 `bash tests/build-smoke.sh`。脚本使用 Gradle 缓存中的 Kotlin 标准库、Android SDK 37 和 Build Tools 36.0.0。可通过 `ANDROID_HOME`、`ANDROID_JAR` 和 `KOTLIN_JAR` 指定本机路径。

将 `build/lyrics-smoke.jar` 复制到 Android 测试设备上的独立临时目录。下列命令在具有标准 Android 环境变量的设备 shell 中运行，假定已把该目录设为当前目录。测试会在这里新建测试用的 `manual/` 和预览图，请使用空目录，避开实际应用数据。

```sh
chmod 444 lyrics-smoke.jar
CLASSPATH="$PWD/lyrics-smoke.jar" app_process /system/bin io.github.whitemoon319.yinli.LyricsSmoke "$PWD"
```

程序检查双语匹配、时间偏移、YRC 行级回退、读取上限、无效 ZIP、写入失败回滚、合并恢复，以及 16、24、38 三档字号下的点行、拖动、时间按钮和首行上方空白区域。另有四种歌词样式的切换、点击定位、逐字推进、相同时间帧复现、默认样式读取、省电与动效强度为零时的静态渲染测试。全曲浏览测试在 3021 行数据中检查首尾跳转、浏览期间的播放位置变化，以及不跳转直接恢复跟随。成功时打印八行 `PASS` 并返回 0。测试进程用自己的 `Yinli` 配置替身，无需启动 QQ 音乐。软件画布截图不包含硬件模糊效果，也无法代替宿主进度条和系统分享面板的交互验证。

在命令末尾追加 `--preview` 可用合成时间轴和示例文字输出三种舞台样式的并排预览。程序会写入 `style-preview.png` 和 `frames/` 下的 130 张 WebP 图片，帧间隔为 40 毫秒。测试不访问曲库或音频。

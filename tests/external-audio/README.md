# 外部音频与本地曲目实验

只用于 QQ 音乐 21.0.7.8 的指定 arm64 安装包。`device.sh` 校验 APK 的 SHA-256，实验进程限定为 Android shell（UID 2000）。测试目录在 release 源集之外，不修改 QQ 应用、真实队列或用户的音乐库。

## 复现

在工程根目录使用 JDK 17、Android SDK、Gradle 缓存中的 D8 或指定 `D8_JAR`，并准备 Python 3.11+、`libmp3lame.so.0` 和 `flac` 命令。SDK 平台 JAR 可通过 `ANDROID_JAR` 指定。

```sh
bash tests/external-audio/build.sh
adb push build/external-audio /data/local/tmp/yinli-lab
adb shell sh /data/local/tmp/yinli-lab/device.sh > build/external-audio.log
python3 tests/external-audio/check.py build/external-audio.log
```

设备上先选一个未使用的上传目录。多个 adb 版本对已有目录的复制行为不同。也可以把构建目录复制到本机测试终端可读的临时位置，使用 `sh device.sh`。本次在设备本机从已授权的 root 终端启动脚本，只有环境准备和临时文件清理需要此入口，加载 QQ 代码以前已经切到 shell 身份。直接从 adb shell 启动的路径未单独验证。

脚本支持仅运行部分用例，例如 `sh device.sh write read` 或 `sh device.sh http.long.mp3`。`write` 必须和 `read`、`chain`、`fallback` 处于同一次脚本调用里。每个用例在新的进程中运行，临时交换目录随调用结束清理。`check.py` 只接受完整套件的日志。建议空闲时运行，测试会短时创建静音音轨。

## 覆盖范围

- `decode` 和 `bytes` 用随机测试信号分别走文件和 `IDataSource.readAt`，输出只用于摘要校验。两种输入的同格式 PCM 应完全一致。FLAC 额外与生成信号的摘要比较。
- `write` 和 `chain` 使用安装包的 `SongInfo`、`MusicPlayList` 和 Android Parcel。进程间通过临时文件传递序列化字节。存储配置使用 `stubs/e.java` 的只读默认值，应用环境和歌曲插件列表用最小替身。第二个进程从还原后的列表读取路径，按脚本指定顺序播放静音片段。这里没有调用真实 Binder 队列、数据库或媒体会话。
- `feed` 和 `http` 用真实 `CommonPlayer` 分别测试文件支持的自定义数据源、仅在 127.0.0.1 上开放的临时 HTTP 测试源。每个请求仅能读取当前静音文件，服务器不向外发请求。长音频用例检查暂停期间未自行恢复，定位到 150 秒并再次开始时收到正确回调，且未读取完整文件。
- `fallback` 只模拟准备播放前出现的 HTTP 503。确认曲目标识、已允许的临时文件和实际路径一致后，使用本地路径起播。登录失效、无权播放、仅试听、状态未知、越曲、缺失副本均不能触发这条路径。测试只用自行生成的数据，不涉及平台真实授权或音频缓存。

## 限制

反射名称来自本机版本，只在隔离实验使用。正式接入前仍要验证播放服务能否接收外部条目、保留来源映射、按预期切歌和恢复，且不能把用户的搜索、收藏或媒体库写入错误的平台。`getCurrentPosition()` 在暂停拖动后可能仍返回旧值，恢复播放后再观察目标位置。专辑 ID 为零时，常规专辑名可能为空，测试另外核对 ID3 的值。

## 2.5-dev-probe2 队列适配测试

开发包在音璃播放页「⋯ → 外部音频测试」提供手动入口。入口只读。暂停普通曲目后单独点「插入 30 秒静音曲」才会请求更改正在使用的 QQ 队列。避开电台、随机播放、投放和超大队列。操作前请记住原曲位置，测试项目可能留在最近播放中。

1. 在顺序播放或列表循环下检查队列。出现「插入已核实」后，从原生下一首或完整队列选中测试曲，观察计时、MiniBar、锁屏通知和耳机控制。静音曲结束后 QQ 可能继续播放原队列，请注意音量。
2. 切回原曲并暂停，再次打开测试入口，可以移除唯一匹配的测试曲。若提供「恢复原曲进度」，点按后核对原曲时间。书签仅保留在当前 QQ 主进程中。恢复原曲进度和移除测试曲是独立操作。
3. 如果读回结果不明确，请先打开完整队列检查。音璃不会自动重试或重写列表。实验文件占用 QQ 私有缓存约 470 KiB，后续测试复用，清除应用缓存可能使测试条目失效。

回归测试分为两部分。运行 `bash tests/build-smoke.sh` 生成 `build/lyrics-smoke.jar`。常规 `LyricsSmoke` 已包含 `QueueProbeSmoke`，覆盖暂停、列表重排、并发变化、焦点、重复点击、同 ID 冲突、IPC 结果不明和样本内容校验。再按上文生成 `build/external-audio/`，把 `lyrics-smoke.jar` 放在其父目录，运行 `sh device.sh service-model`。后者使用安装包的播放接口、SongInfo、ExtraInfo、MusicPlayList 和 Parcel，队列操作只发送给测试进程创建的接口替身。它不连接正在运行的 QQ 音乐，不验证真实服务的回调和音频输出。

在相同目录运行 `sh device.sh service-alias`，会在一次性目录中模拟 Android 应用缓存路径别名。用例验证静音文件写入、规范路径插入、别名路径读回与移除。`QueueProbeSmoke` 另验证指向已有文件及缺失文件的符号链接均被拒绝。

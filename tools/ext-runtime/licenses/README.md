# 随包第三方许可文本

本目录保存随 APK 分发的扩展运行时第三方声明与完整许可文本，供离线查阅，并由
`build.gradle.kts` 的 `extRuntimeNotices` 任务复制到 APK 的
`assets/legal/ext-runtime/`。

- `npm-bundled-LICENSES.txt`：`assets/ext/libs.js` 中打包的全部 npm 依赖
  （含传递依赖）的版本、许可标识和完整许可文本；由
  `node collect-licenses.mjs` 根据 `package-lock.json` 与锁定的
  `node_modules` 生成。`pako` 的 Zlib 部分与缺少独立文件 `boolbase`
  的 ISC 文本也收录在内。
- `LX-Music-Apache-2.0.txt`：`lyswhut/lx-music-desktop` 搜索 SDK 的
  Apache License 2.0 全文（与 `lx-sdk/LICENSE` 相同）；改编说明见
  `lx-sdk/SOURCE.md`。
- `NeteaseCloudMusicApi-MIT.txt`：`lx-sdk/wy/crypto.js` 所源自的
  Binaryify/NeteaseCloudMusicApi 的 MIT 许可。
- `QuickJS-MIT.txt`：QuickJS 引擎许可；Android 封装
  `wang.harlon.quickjs:wrapper-android` 及 OkHttp/Okio 使用 Apache-2.0
  （全文见 `LX-Music-Apache-2.0.txt`）。

总览与各组件用途见上一级的 `THIRD_PARTY_NOTICES.md`。重新生成 npm 许可文本：

```powershell
cd tools/ext-runtime
npm ci --ignore-scripts
node collect-licenses.mjs
```

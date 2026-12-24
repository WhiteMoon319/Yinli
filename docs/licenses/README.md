# SuperLyricApi 4.0 来源与授权

音璃在 `libs/SuperLyricApi-4.0.jar` 中使用 HChenX 的 API 库。主应用 SuperLyric 和 API 库分别维护。API 库的版本信息如下。

- [上游 4.0 对应提交](https://github.com/HChenX/SuperLyricApi/tree/eb8d91dbf7dcda6225338dbe9064149315e32e6a) 与[同版本源代码及构建脚本](SuperLyricApi-4.0-source.zip)。归档的 SHA-256 为 `0e06270f86dab726ee8d3addb122293cee5b618d00c17c1765612e1aa07f570a`。
- `api/src/main` 下的 38 个 Java、Kotlin 和 AIDL 文件头声明 LGPL 第 3 版或更高版本。参见 [LGPLv3](LGPL-3.txt) 和 [GPLv3](../../LICENSE)。该标签的[根许可文件](SuperLyricApi-4.0-LICENSE.txt) 则为 LGPL 第 2.1 版。这里原样保留两处说明，公开再分发前应向上游核实声明差异和具体适用条款。
- 本地 JAR 与 `com.github.HChenX:SuperLyricApi:4.0` AAR 中的 `classes.jar` 对比，74 个类文件的版本标记从 65 改为 61，其他类文件字节和其余条目内容一致。该改动在本轮开发前已存在。当前 JAR 的 SHA-256 为 `1dc4caac1710e12b4e00d1185c2f3b994b12eeed92b014fbc88389151b7e6fc6`。
- 如需重建或替换该库，在解压后的上游目录以 JDK 21、Android SDK 37 运行 `bash gradlew :api:assembleRelease`。取产物 AAR 中的 `classes.jar`，按音璃构建工具支持的 JDK 版本编译或适配，替换 `libs/SuperLyricApi-4.0.jar`，再在音璃工程运行 `bash build.sh` 并使用自己的密钥签名。仅修改类文件的版本标记不能保证任意新版本的 Java 字节码兼容。

APK 内的舞台导出包包含音璃编译使用的 API JAR。本目录另外提供 API 上游源码和两份许可文本，分发时应同时提供。

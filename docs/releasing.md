# 音璃发版指南

[GitHub Actions](https://github.com/WhiteMoon319/Yinli/actions/workflows/build-release.yml) · [更新日志](../CHANGELOG.md) · [本地构建](../CONTRIBUTING.md#本地构建)

音璃主模块和 SuperLyricX 插件独立发布。本流程只处理 `WhiteMoon319/Yinli` 和 `Xposed-Modules-Repo/io.github.whitemoon319.yinli`。普通分支推送和 PR 不会发版。

## 准备版本

1. 在 `build.gradle.kts` 更新 `versionName` 和 `versionCode`。沿用音璃的版本码序列，两个值都要高于上一稳定版。当前支持 `2.7` 或 `2.6.1` 这样的正式版本号。
2. 发布说明依次优先读取 `docs/releases/<版本号>.md`、`CHANGELOG.md` 中匹配的版本章节（支持 `## 2.6.1`、`## [2.6.1]` 或带标题后缀）。若尚无该版本章节，会读取唯一的 `## 未发布`/`## [Unreleased]` 章节作为本次说明；其中没有非空内容就停止发布，不会拿旧版内容凑数。发布后请将未发布内容归档为对应版本章节。相对文件链接会自动转为该版本的 GitHub 链接。
3. 核对 README 下载入口、兼容范围和致谢。提交后推送到 `main`，确认工作树干净。正式发布会核对主仓的提交和版本标签。

## 在本机一条命令发布

已配置正式签名环境并通过 GitHub CLI 登录两个仓库的维护者，可以在项目根目录执行以下命令。`--publish` 会实际公开两个 Release，无需预先打标签或手动上传附件。

```bash
# 默认仅构建、签名和检查，产物在 build/distribution/
bash tools/release.sh

# 确认要发版时执行这一条即可
bash tools/release.sh --publish

# 上传中断时复用上一次完整的签名产物，不重复构建
bash tools/release.sh --resume
```

请先配置 [build.sh](../build.sh) 的 SDK、签名工具和本机密钥。脚本依赖 Bash、Python 3.10+、Git、curl、zip、JDK 17、Android SDK 37 与 Build Tools 36.0.0。`gh` 用于访问 GitHub。签名按证书 SHA-256 校验，临时测试密钥生成的 APK 无法发布。请勿把证书私钥、密码或访问令牌放入 Git。

## 在 GitHub Actions 中运行

打开 **Actions → Yinli release → Run workflow**，选择 `main`。预演与 `sign-only` 都不需要 `tag`。正式发布要先推送对应版本标签，并确保标签与远端 `main` 指向同一个提交。手动运行可用于重跑当前版，不能重写历史版本。

| 模式 | 行为 |
| --- | --- |
| `preview` | 默认。运行测试、构建未签名 APK、打包源码与舞台、生成校验清单和发布说明。仅留存 Actions 产物，不改 Release |
| `sign-only` | 使用 `release` 环境的正式凭据签名并核对证书，保存 5 天有效的 `signed-preview-*` Actions 产物；不创建标签或 Release |
| `both` | 通过签名校验后发布主仓和模块仓。需要正式签名凭据和模块仓写入权限 |
| `main-only` | 只发主仓。仍需正式签名凭据 |

推送 `v*` 标签时，模式由仓库变量 `YINLI_TAG_RELEASE` 选择，未设置或设为 `preview` 时只构建，不发布。配置并验证好云端签名后，可改为 `both` 自动发布到两仓，或设为 `main-only` 只发布主仓。当前主仓设置为 `both`，推送与 `main` 同提交的正式版本标签会触发双仓发布。平常推送代码、PR 与手动默认模式仍是 `preview`，不会发布。

```bash
git tag v2.6.1 main
git push origin refs/tags/v2.6.1
```

### 云端签名配置

工作流把构建和签名放在不同的 runner 上。构建任务只读，不接触正式签名材料。发布任务使用 `release` 环境，建议限制为 `main` 和受信任的版本标签。可在环境中配置下列 Secrets。只在本地签名发版时无需配置这些值。

| 名称 | 用途 |
| --- | --- |
| `KEYSTORE_BASE64` | 音璃正式签名库的 Base64 内容 |
| `KEYSTORE_PASSWORD` | 签名库密码 |
| `KEY_ALIAS` | 音璃签名条目的别名 |
| `KEY_PASSWORD` | 对应私钥的密码 |
| `MODULE_TOKEN` | 双仓模式专用。当前已配置发布凭据；建议后续轮换为只授予模块仓 Contents 读写权限的 fine-grained token。主仓用当前任务的 `GITHUB_TOKEN` |

签名库仅在签名步骤临时写入 runner 的临时目录。不要在 Issue、日志、命令行参数或聊天中粘贴私钥和密码。不同项目的签名即使使用相同的 Secret 名称也不能互换。

## 产物与失败恢复

- 主仓标签为 `v<版本号>`，附件包含 `Yinli-<版本号>.apk`、对应的 `-source.zip`、`Yinli-Folia-<摘要>.zip`、`SHA256SUMS.txt`。应用的检查更新依赖这一 APK 文件名。
- 模块仓标签为 `<版本码>-<版本号>`，指向其发布时的 `main`，附件只有同一份签名 APK。两仓发布说明使用同一正文和 APK 摘要。工作流不重写模块仓的 README 和作用域。
- 源码包只纳入当前 Git 提交的文件及 `folia/upstream.json` 锁定的上游文件。缺失的上游文件优先从 2.6 配套源码中按 Git 对象 ID 校验和恢复。舞台包按 `StagePack.kt` 的 `stageTag` 获取，并与 `FoliaPackSpec.kt` 的名称、大小及 SHA-256 核对。`YINLI_FOLIA_DIR` 可指向存放舞台包和 `Yinli-2.6-source.zip` 的离线目录。
- GitHub Actions 会按 `folia/upstream.json` 和 `FoliaPackSpec.kt` 的内容哈希缓存 Folia vendor、2.6 源码归档和舞台 ZIP。相同锁定内容可直接复用，内容更新时会重新获取，并继续按 blob、大小和 SHA-256 校验。Actions 缓存被平台淘汰后会重新下载。
- 预演的 `unsigned-*` 产物仅供检查，不能直接安装。R8 的 `mapping.prt` 作为单独的 Actions 产物保存 30 天，发布时请归档需要长期保留的映射。
- 双仓先检查标签与已有发布，再上传两个草稿并逐项核对 GitHub 返回的大小和 SHA-256。两份草稿都通过后依次公开。GitHub 无法跨仓原子发布，第二仓失败时，第一仓可能已经公开。
- 本机请保留 `build/distribution/` 并使用 `--resume`。相同附件会跳过，缺少的会补传。若同名文件内容、提交或发布说明不同，流程会停止并保留已有附件。云端重新构建的字节可能不同，冲突时先核对原产物和草稿，勿强制改写已公开标签。

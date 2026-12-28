# 歌词舞台源码索引

[Project Folia · 54040f94](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27) 由 chthollyphile 及贡献者提供，适用 [AGPLv3](LICENSE)。下表的名称直接打开本次构建所用的上游文件。查阅音璃改动可打开 [网页入口](tools/stage.ts)、[样式适配](tools/styles.ts)、[背景适配](tools/backgrounds.ts)、[打包适配](tools/build.mjs) 和 [Android 容器](../src/main/kotlin/io/github/whitemoon319/yinli/FoliaPane.kt)。

## 19 种歌词样式

| 上游入口 | 画面 | 目录 |
| --- | --- | --- |
| [绘光](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/lumiere/createLumierePixiRuntime.ts) | 光场与字阵 | [lumiere](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/lumiere) |
| [雾笺](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/nebbia/createNebbiaRuntime.ts) | 雨窗书写 | [nebbia](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/nebbia) |
| [商籁](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/sonnet/createSonnetPixiRuntime.ts) | 海报与运镜 | [sonnet](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/sonnet) |
| [流光](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/classic/Visualizer.tsx) | 居中逐字点亮 | [classic](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/classic) |
| [心象](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/cadenza/VisualizerCadenza.tsx) | 笔触与光晕 | [cadenza](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/cadenza) |
| [云阶](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/partita/VisualizerPartita.tsx) | 阶梯错落 | [partita](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/partita) |
| [浮名](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/fume/VisualizerFume.tsx) | 大字与余影 | [fume](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/fume) |
| [倾诉](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/tilt/VisualizerTilt.tsx) | 斜向排版 | [tilt](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/tilt) |
| [回环](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/claddagh/VisualizerCladdagh.tsx) | 环形排字 | [claddagh](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/claddagh) |
| [擒纵](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/pendolo/VisualizerPendolo.tsx) | 摆轮与文字 | [pendolo](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/pendolo) |
| [镜台](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/diorama/VisualizerDiorama.tsx) | 立体字景 | [diorama](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/diorama) |
| [莫奈](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/monet/VisualizerMonet.tsx) | 画幅与歌词 | [monet](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/monet) |
| [凝彩](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/tempera/VisualizerTempera.tsx) | 色块与镜头 | [tempera](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/tempera) |
| [花火](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/hanabi/VisualizerHanabi.tsx) | 烟花与字阵 | [hanabi](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/hanabi) |
| [隐喻](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/metaphor/VisualizerMetaphor.tsx) | 油墨与半调 | [metaphor](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/metaphor) |
| [町景](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/machi/VisualizerMachi.tsx) | 三维街角 | [machi](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/machi) |
| [调谐](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/tune/VisualizerTune.tsx) | 像素与字符画 | [tune](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/tune) |
| [群唱](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/cappella/VisualizerCappella.tsx) | 对话气泡 | [cappella](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/cappella) |
| [静止](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/still/VisualizerStill.tsx) | 轻量静态排版 | [still](https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/still) |

## 背景与字幕

| 上游入口 | 在音璃中的用途 |
| --- | --- |
| [封面流光](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/common/FluidBackground.tsx) | 封面柔化与缺图回退 |
| [几何](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/common/GeometricBackground.tsx) | 几何图形与漂浮粒子 |
| [莫奈](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/monet/MonetBackgroundLayer.tsx) | 绘制封面背景 |
| [绘图线程](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/monet/monetBackground.worker.ts) | 在本地处理缩图 |
| [莫奈肖像](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/monet/MonetPortraitImage.tsx) | 独立显示封面 |
| [诺曼](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/nomand/NomandBackgroundLayer.tsx) | 网点效果 |
| [字符画](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/nomand/NomandAsciiLayer.tsx) | 按封面生成字符画 |
| [潜流](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/latent/LatentBackground.tsx) | 渐变与抖动纹理 |
| [空](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/backgrounds/sora/SoraBackground.tsx) | 粒子场 |
| [底部字幕](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/VisualizerSubtitleOverlay.tsx) | 翻译和音译 |
| [莫奈歌词栏](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/monet/MonetLyricsRail.tsx) | 行内副字幕 |
| [文字高亮](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/GlowWord.tsx) | 首帧按当前位置初始化 |
| [云阶分组](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/partita/PartitaChunk.tsx) | 暂停定位后的分组显示 |
| [浮名相机](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/fume/fumeCameraStep.ts) | 暂停时直接对准当前文字 |
| [浮名画布](https://github.com/chthollyphile/folia-major/blob/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer/fume/useFumeCanvasStage.ts) | 暂停拖动后重绘一帧 |

## 本地构建

[清单](upstream.json) 固定了 629 份文件的 Git blob ID。Git 工作树仅跟踪音璃的适配、依赖锁、清单、授权及笔顺数据。还原到 `folia/vendor/` 的 625 份上游输入由 Git 忽略，4 份字体许可随 Android 工程保留。对应源码 ZIP 包含清单中的全部文件，可离线核验。详见 [构建与分发](README.md#构建与分发)。

听屿的页面保留、绘制确认、字幕布局和计时实现见 [技术记录中的固定链接](../docs/technical-notes.md#听屿的相关设计)。

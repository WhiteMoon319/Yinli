# Third-party notices — ext-runtime

This file lists third-party components used by the bundled extension runtime
(`assets/ext/libs.js`, `assets/ext/lxsearch.js`) and the Android integration.
The MIT/BSD/Apache texts remain available in the corresponding packages under
`Yinli/tools/ext-runtime/node_modules/` and in the respective upstream
repositories. The full npm dependency graph (with integrity hashes) is pinned
in `package-lock.json`.

## Bundled into `assets/ext/libs.js` (npm, build-time deps only)

| Package | Version | License |
| --- | --- | --- |
| buffer | 6.0.3 | MIT |
| cheerio | 1.0.0-rc.12 | MIT |
| crypto-js | 4.2.0 | MIT |
| dayjs | 1.11.13 | MIT |
| he | 1.2.0 | MIT |
| pako | 2.1.0 | MIT AND Zlib |
| qs | 6.14.0 | BSD-3-Clause |
| big-integer | 1.6.52 | Unlicense |

Cheerio's own transitive dependencies bundled into libs.js include parse5,
parse5-htmlparser2-tree-adapter, htmlparser2, domhandler, domutils,
dom-serializer, cheerio-select, css-select, css-what, entities, nth-check,
boolbase and tslib (MIT / BSD-2-Clause / ISC / 0BSD as declared by each
package). Their LICENSE files are present in node_modules after `npm install`.
`esbuild` (MIT) is a devDependency used only to produce the bundle; it is not
shipped.

The small hand-written shims in `src/` (axios-compatible layer, Node-style
crypto/url/querystring/zlib/string_decoder/process shims) are part of Yinli and
are provided under the project's own license.

## Bundled into `assets/ext/lxsearch.js`

* **LX Music Desktop search SDK** — Copyright lyswhut and contributors;
  Apache License 2.0. Source commit
  `84b463818107c13933505d937519f3554225f537`; see `lx-sdk/SOURCE.md` and
  `lx-sdk/LICENSE`. Adapted files are marked in SOURCE.md as required by
  Apache-2.0 §4(b).
* `wy/crypto.js` derives from Binaryify/NeteaseCloudMusicApi (MIT) as
  distributed inside the LX repository; attribution retained in the file.

## Android runtime dependencies

| Component | Version | License | Use |
| --- | --- | --- | --- |
| `wang.harlon.quickjs:wrapper-android` | 3.2.3 | Apache-2.0 | JNI wrapper for QuickJS; includes the JS engine native library |
| QuickJS engine (inside the wrapper) | wrapper-bundled | MIT | JavaScript engine by Fabrice Bellard and contributors |
| OkHttp (`com.squareup.okhttp3:okhttp`) | 4.12.0 | Apache-2.0 | HTTP bridge (already a Yinli dependency) |
| Okio | 3.6.0 | Apache-2.0 | OkHttp I/O (already a Yinli dependency) |

The QuickJS wrapper AAR is licensed under Apache-2.0; the Apache-2.0 text is
the same license text included at `lx-sdk/LICENSE`. QuickJS itself is MIT
(upstream `quickjs` repository). No source from the QuickJS wrapper is vendored
in this repository; it is consumed as a Gradle dependency and kept by the R8
rules added to `proguard-rules.pro`.

## Not included

The runtime deliberately does **not** bundle lodash, moment, request, needle,
undici, Node stream/http polyfills, or any UI/playback component of LX Music.

# Yinli extension-source runtime (QuickJS)

This directory contains the tooling and sources for Yinli's bundled extension
runtime. The runtime lets the app execute community **LX Music** and
**MusicFree** source scripts inside QuickJS, while Kotlin owns networking,
crypto, sandboxing and the `ExtAdapter` contract used by the catalog/playback
layers.

## Files produced into the APK

| Asset | Built from | Approx. size | Purpose |
| --- | --- | --- | --- |
| `assets/ext/runtime.js` | maintained by hand (this repo) | 53 KiB | CommonJS loader, MusicFree + LX harness, timers, async HTTP bridge, global shims |
| `assets/ext/libs.js` | `src/` via esbuild | 668 KiB | `__yinliLibs` bundle: Buffer, cheerio, crypto-js, he, qs, big-integer, dayjs, pako + small node-style shims |
| `assets/ext/lxsearch.js` | `lx-sdk/` via esbuild | 12 KiB | LX Music official search SDK (kw/kg/tx/wy/mg) adapted to the harness HTTP/`Buffer`/`crypto` |

`runtime.js` is the source of truth and is intentionally kept readable; only
`libs.js` and `lxsearch.js` are generated. `build.mjs` also enforces size budgets
(2.5 MiB / 300 KiB); `runtime.js` is ~53 KiB against the 400 KiB guidance.

Kotlin side (`src/main/kotlin/io/github/whitemoon319/yinli/`):

* `ExtRuntime.kt` – `internal object ExtRuntime` with
  `inspect(script, kind?)`, `open(ctx, source, script)`, `closeSource(id)`,
  `close()`; one `ExtSession` per source (dedicated daemon thread +
  `QuickJSContext`); native HTTP (OkHttp), crypto (javax.crypto), asset loading,
  logging, and the shared adapter base class.
* `ExtMusicFree.kt` – `MusicFreeAdapter : ExtJsAdapter`.
* `ExtLx.kt` – `LxAdapter : ExtJsAdapter`.

## Build

Requirements: Node 24 + npm, network access to the npm registry. Run from this
directory:

```powershell
cd Yinli/tools/ext-runtime
npm ci                # or: npm install
npm run build         # both bundles
node build.mjs --libs # only assets/ext/libs.js
node build.mjs --lx   # only assets/ext/lxsearch.js
```

The generated files land in `Yinli/assets/ext/`. `node_modules/` is not needed
at runtime and is ignored by git.

## Test

```powershell
cd Yinli/tools/ext-runtime
npm test                    # deterministic mock HTTP fixtures, 132 checks
node test-harness.mjs --live # additionally hit the real search endpoints
```

`test-harness.mjs` loads the real built assets into a Node `vm` context and
emulates the Kotlin side (`__yinli_entry`, `__yinli_http`, `__yinli_timer`,
`__yinli_crypto`, `__yinli_complete`). See `TEST-NOTES.md` for results, the
Node-vs-QuickJS gap, and known limitations.

## QuickJS session model (ExtRuntime.kt)

* `inspect()` creates a throwaway session (`kind = auto | lx | mf`) and waits up
  to 4 s; `open()` creates (or replaces) the session registered under
  `source.id` and waits up to 4 s for `inited` / module exports.
* Each session owns one thread and one QuickJS context; **every** context call
  happens on that worker. The JS bridge functions are installed before assets
  are evaluated:
  * `__yinli_complete(reqId, ok, payloadJson)` — releases the waiter latch.
  * `__yinli_http(reqId, specJson)` — submits to a shared 6-thread HTTP pool;
    the result is delivered back to the worker, which evaluates
    `globalThis.__yinliHttpDone(reqId, json)` (payload passed via a scratch
    global, avoiding JS-string quoting of multi-MB responses).
  * `__yinli_timer(id, ms)` / `__yinli_clearTimer(id)` — one shared scheduled
    executor; fires `globalThis.__yinliTimerDone(id)` on the worker.
  * `__yinli_crypto(specJson)` — synchronous md5/sha1/sha256/sha512,
    AES-CBC/ECB (PKCS7 or no padding), RSA public encrypt (NoPadding with
    zero left-padding, or PKCS#1 v1.5), randomBytes. Inputs are capped at 1 MiB
    (16 KiB for RSA) and decoded bytes are length-checked.
  * `__yinli_log(level, tag, message)` — rate-limited (20 lines / 10 s),
    deduplicated (same line within 30 s), URL/query/credential redacted and
    truncated to 240 chars; never writes script text.
* `__yinli_entry(kind, reqId, payloadJson)` is the only Kotlin→JS entry. The
  payload JSON string is placed in a scratch global so no huge string literal is
  built. Kinds: `init`, `search`, `resolve`.
* Assets are loaded from the module APK (`ExtRuntime` class location →
  `ZipFile("assets/ext/<name>")`), then `ctx.assets`, then
  `createPackageContext("io.github.whitemoon319.yinli")`, then the classloader.
  Successful reads are cached process-wide in memory. `inspect()` has no
  `Context`; the APK path is used (app process and QQ process both load the
  module classes from the module APK).
* Context limits: 32 MiB heap, 1 MiB stack, stack traces disabled. A script
  stuck in a synchronous infinite loop cannot be interrupted (QuickJS wrapper
  has no interrupt API); it leaks that source's daemon thread only.
* Timeouts: caller waits on a `CountDownLatch`; on timeout the waiter is
  removed and late completion is ignored. Pending calls are released with
  `closed` when `close()` is called. `close()` is non-blocking, idempotent, and
  safe while another thread is inside `search`/`resolve`; `adapter.close()` is
  enough (no need to also call `closeSource(id)`).
* Adapters serialize calls with a `ReentrantLock` (search and resolve share it);
  the lock is not taken by `close()`.

## Native HTTP (`ExtHttp` in ExtRuntime.kt)

* Independent `OkHttpClient` (no cookies jar, 8 s connect / 15 s read+write /
  30 s call cap, redirects per `spec.redirect`, default on). Per-request
  `timeoutMs` clamped to 0.3–30 s via `Call.timeout`.
* Only `http`/`https`; methods GET/POST/PUT/DELETE/HEAD/OPTIONS/PATCH.
* Request headers: at most 48; names token-checked; forbidden headers dropped
  (`Host`, `Content-Length`, `Connection`, `Upgrade`, `Proxy-*`,
  `Transfer-Encoding`, `Keep-Alive`, `TE`, `Trailer`); value ≤ 8 KiB, total
  ≤ 64 KiB. Request body ≤ 8 MiB (string UTF-8 or base64).
* Response body capped at **6 MiB** (streamed with early abort); larger
  responses return `ok=false, error="too_large"` and keep status/headers.
* Response JSON: `{ok,status,statusText,headers(lowercase),body,base64,url,error}`.
  `ok` means a transport-level response was obtained (4xx/5xx still have
  `ok=true`; axios/lx validate status afterwards). Transport errors use short
  categories: `timeout`, `network`, `invalid`, `too_large`, `busy`, `cleartext`.
* **Cleartext fallback:** if an `http://` URL on port 80 (or default port) fails
  with a cleartext-policy `IOException`/`UnknownServiceException`, one retry is
  made against the same host/path over `https://` on port 443. Other ports are
  never upgraded. Failures keep the `cleartext` category and log only
  `ext http cleartext fallback ok=true|false` (no URL).
* Text responses are decoded as UTF-8; binary (`arraybuffer`) requests get
  base64. Charset detection (e.g. GBK pages) is not implemented.

## JS harness (`runtime.js`)

**Globals:** `Buffer` (npm buffer), `console`→`__yinli_log`, `setTimeout` /
`setInterval` / `clearTimeout` / `clearInterval` / `setImmediate`,
`queueMicrotask`, `TextEncoder` / `TextDecoder` (polyfilled when missing),
`URL` / `URLSearchParams` (uses native if present, otherwise the bundled WHATWG
subset), `atob` / `btoa`, minimal `process` (`platform:'android'`, empty
`env`/`version`), `global`, `self`, `performance.now`.
`env = { os:'android', appVersion:'Yinli', getUserVariables() }` is installed
for MusicFree (and during auto inspection). `globalThis.lx` is installed for LX
and for auto inspection.

**`require(name)`** resolves only from `__yinliLibs` (plus `node:` aliases):
`axios`, `cheerio`, `crypto-js`, `he`, `qs`, `big-integer`, `dayjs`, `pako`,
`buffer`, `crypto`, `url`, `querystring`, `zlib`, `string_decoder`. Modules such
as `events`, `stream`, `fs`, `path`, `http` are **not** provided. Relative
`require('./x')` is not supported (sources are single-file). Missing modules
throw `Cannot find module '…'`.

**CommonJS:** scripts are wrapped as
`(function(module,exports,require,__filename,__dirname){…})` and executed with
`this = module.exports`. `module.exports`, `exports.*`, and TS-style
`exports.default` (with or without `__esModule`) are supported. Auto
inspection evaluates as CommonJS via scratch globals so both export styles are
captured. `require('buffer')`, `require('crypto')`, etc. use cached module
objects; `axios` is a callable function with a `.default` alias.

**axios layer (`src/axios-shim.mjs`, bundled into libs.js):**
`axios(config|url, config)`, `.get/post/put/patch/delete/head/options`,
`.create()`, mutable `.defaults` (headers grouped under `common` and methods),
`.defaults.params`, `.defaults.baseURL`, `.interceptors.request/response.use`
(fulfilled/rejected, ordered like axios), `.all/.spread/.isAxiosError/.isCancel`
and a minimal `CancelToken.source`. Supports `params` serialization
(null skipped, arrays as `key[]`, nested objects as `key[child]`), `data`
(objects→JSON, strings, URLSearchParams, Buffer/Uint8Array/ArrayBuffer →
base64), `timeout`, `responseType` `json`/`text`/`arraybuffer`/`buffer`,
`validateStatus`, `baseURL`, and `maxRedirects: 0` to disable redirects.
Non-2xx (per `validateStatus`) throws an `Error` with `response`, `config`,
`isAxiosError` and `code`. `response.data` is JSON-parsed when possible (like
axios), otherwise text. Not supported: upload/download progress, auth helper,
`transformRequest/Response`, `FormData`, streaming, proxies, and real
cancellation of in-flight HTTP.

**MusicFree:**
* `search(keyword, page, 'music')` (bound to the plugin object) may return
  `{data,isEnd}` or an array. Items are normalized to `key,title,artists,
  album,ms,platform,raw,qualitys`: title required; `artists` split on
  `/、,，;&；|`; `qualitys` = keys of `qualities`; `raw` = original song JSON
  (skipped if > 256 KiB).
* Duration: `interval` first (`"mm:ss"` or numeric seconds), then `_interval`
  (seconds), then `duration` (≤36000 treated as seconds, otherwise ms). Unclear
  or missing → 0.
* `key` = `String(item.id)` when present, otherwise `mf:` + stable FNV-1a hash
  of title+artists.
* `getMediaSource(song, quality)` is called with `this = plugin`; results may
  be a string, `{url,headers,userAgent}`, or `{data:{url}}`. A non-empty
  http(s) URL wins; empty/invalid URLs continue to the next quality. Up to 4
  quality attempts. Returned headers are trimmed to 16 entries / 1 KiB values /
  8 KiB total, forbidden hop-by-hop headers dropped; `userAgent` is merged as
  `User-Agent` unless a UA header already exists (case-insensitive). The
  Kotlin adapter computes the quality order: `ExtQuality.musicFree()` filtered
  by the candidate's declared qualities (if any), max 4.

**LX Music (`globalThis.lx`):**
* `EVENT_NAMES`, `on/send`, `version`, `env:'desktop'`, `currentScriptInfo`
  (header fields + rawScript), `utils.buffer.from/bufToString`,
  `utils.crypto.{md5,aesEncrypt,aesDecrypt,rsaEncrypt,randomBytes}`,
  `utils.zlib.{inflate,deflate}` (Promise<Buffer>), and
  `request(url, options, callback)`.
* `lx.request` builds JSON for object `body`, urlencoded for `form`, base64
  for Buffer bodies; headers get a default UA; `redirect` is **false** and
  `Location` is passed through for the source to handle; callback is
  `(err, resp, raw)` with `resp = {statusCode,statusMessage,headers,raw,body
  (parsed JSON when possible),bytes}`; returns a cancel function (no callback
  after cancel).
* Init requires `lx.send(EVENT_NAMES.inited, {status:true,sources})`;
  `status:false` or a script throw/timeout reports an error. `sources` keys
  become `meta.platforms` (except `local`), and per-platform `qualitys` /
  `actions` are passed to the Kotlin adapter in the init payload.
* Search: `LxAdapter` passes its declared platform list; the harness runs the
  bundled SDK concurrently with a per-call budget (`timeoutMs - 350 ms`,
  0.7–12 s) and merges results in the priority order `tx,wy,kw,kg,mg`. Each
  platform result is isolated; an error only becomes the page `error` when
  **all** platforms failed. Limit is capped at 30/platform; merged list capped
  at 150. Key = `platform + ':' + songmid/hash/rid/songId/copyrightId/id`
  (fallback FNV hash). `raw` = official musicInfo JSON. Qualitys come from
  `_types` keys / `types[].type`, falling back to the declared platform
  qualities. `end` is false if any platform returned `list.length >= limit` or
  `allPage > page`.
* Resolve: only declared, non-`local` platforms; quality order is
  `ExtQuality.lx()` ∩ (candidate qualities, else platform declared qualities),
  or the full `ExtQuality.lx()` sequence when no quality info exists at all.
  The source's registered `request` handler is called as
  `handler({source, action:'musicUrl', info:{type, musicInfo}})` (awaited,
  multiple registered handlers tried in order). String and `{url}`/`{data.url}`
  results are accepted; non-http(s)/empty URLs continue to the next quality
  (and next handler); the returned `ExtResolved` headers are always empty.

## LX search SDK (`lx-sdk/`)

Copied/adapted from
[`lyswhut/lx-music-desktop`](https://github.com/lyswhut/lx-music-desktop)
`src/renderer/utils/musicSdk/` at commit
`84b463818107c13933505d937519f3554225f537` (Apache-2.0; LICENSE included).
See `lx-sdk/SOURCE.md` for the file mapping and the exact adaptations. In
short: imports are rewired to local shims, HTTP goes through
`__yinliRequestRaw`/`globalThis.require`, `decodeName` uses `he`, Node
`crypto`/`Buffer` are resolved from the harness, and the **tx** and **wy**
search implementations were replaced with public endpoints that work today
(`c.y.qq.com/soso/fcgi-bin/client_search_cp` and
`music.163.com/api/v1/search/get`); kw/kg/mg remain the official SDK code with
the kw/kg endpoint URLs upgraded from `http://` to `https://` (both verified
live; avoids cleartext-policy failures in QQ's process).

`assets/ext/lxsearch.js` installs
`globalThis.__yinliLxSearch = { platforms:['kw','kg','tx','wy','mg'],
search(platform, keyword, page, limit) }`, returning
`{list,total,allPage,page,limit}` with official musicInfo objects in `list`.

## Limitations / risks

See `TEST-NOTES.md` §Known limitations. The most important ones:

* QuickJS cannot interrupt a dead-loop script; the source thread leaks until
  process death and its queued calls time out.
* 32 MiB per-context heap is shared by libraries + script + response data; a
  very large response can hit the limit before the 6 MiB HTTP cap.
* Node-only tests cannot validate JNI argument bridging, the APK asset path,
  QuickJS date/regex edge cases, Android `Crypto` providers, or OkHttp cleartext
  behavior. Those require a device run.
* Only the library subset above is available; scripts needing `lodash`,
  `node:fs`, DOM, `window`, WebSocket, `FormData`, etc. will fail.
* User variables currently resolve to declaration defaults; per-source saved
  values (`extVars.<sourceId>`) are P2 and not wired.
* The public tx/wy search endpoints are not the official LX signed/eapi
  endpoints and may change independently.

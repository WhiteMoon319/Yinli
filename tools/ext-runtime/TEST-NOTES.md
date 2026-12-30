# ext-runtime test notes

Tested on Windows with **Node v24.15.0 / npm 11.3.0** on 2026-12-29.
Android/QuickJS device tests were **not** part of this run (see "Not verified
on device").

## Build commands and sizes

```powershell
cd Yinli/tools/ext-runtime
npm install --no-audit --no-fund   # node_modules is build-time only
node build.mjs                     # builds libs.js + lxsearch.js
```

`node build.mjs` output (budgets are enforced by the script):

| asset | size | budget |
| --- | --- | --- |
| `assets/ext/libs.js` | 668.5 KiB (684,494 B) | 2.5 MiB |
| `assets/ext/lxsearch.js` | 12.0 KiB (12,273 B) | 300 KiB |
| `assets/ext/runtime.js` (hand-written, not built) | 53.2 KiB (54,472 B) | 400 KiB guidance |

`node --check` passes on all three files. `libs.js` output includes no
unresolved `fs`/`path`/`stream` imports (esbuild browser build; `node:buffer`
aliased to the npm `buffer`; only tiny hand-written shims for url/querystring/
zlib/string_decoder/process/crypto are bundled). No lodash or unused large
libraries are pulled in beyond cheerio's own dependencies.

## Node mock harness

```powershell
node test-harness.mjs
```

Result: **132 passed, 0 failed** (deterministic mock HTTP; no network needed
except RSA key generation, which is local). The harness loads the real built
`libs.js`, `runtime.js`, `lxsearch.js` into a Node `vm` context and emulates
the Kotlin bridges (`__yinli_entry`, `__yinli_http`, `__yinli_timer`,
`__yinli_crypto`, `__yinli_complete`) using Node crypto/timers.

Coverage:

* **Library surface (23 checks)** – Buffer/atob/btoa, TextEncoder/TextDecoder,
  URL + URLSearchParams (relative resolution), process shim, cheerio, he, qs,
  big-integer, dayjs, pako, zlib, crypto-js, Node-style crypto SHA-256/
  randomBytes/AES-CBC/AES-ECB/RSA_NO_PADDING (left-pad path), setTimeout bridge,
  Promise microtask, queueMicrotask.
* **MusicFree real sample `research/mf-gd.js` (14 checks)** – auto inspect
  (`kind=mf`, name GD音乐台, actions, platforms), open, axios GET with params,
  2 search results, field normalization (id/artists/album/qualitys/raw), resolve
  returning the mock URL and quality `320k`.
* **MusicFree synthetic plugin (29 checks)** – all bundled libraries inside a
  plugin (`require` of every module), CommonJS, async/await, `env` +
  `getUserVariables` defaults, he+cheerio, artist splitting, duration rules
  (`interval` wins; `260` s → 260000; `245000` stays ms), stable fallback key
  for missing id, qualitys keys, `isEnd:false`, axios params
  serialization (`tags[]=a`), custom header, resolve fallback where `flac`
  throws then `320k` succeeds, header/userAgent merge rules (existing
  `user-agent` kept; extra userAgent ignored), string URL result.
* **TS `exports.default` plugin, auto detection, `{data:{url}}` (7 checks)** –
  TS compiled export style, auto-detect, ampersand artist split, duration
  200 s / 3600000 ms, resolve `{data:{url}}`.
* **LX official search SDK via `lxsearch.js` (21 checks)** – all five
  platforms (kw/kg/tx/wy/mg) against per-platform mock fixtures; musicInfo
  fields (`name/singer/albumName/songmid/interval/source`), `types`, total/
  allPage; unsupported platform rejects.
* **LX custom plugin (22 checks)** – auto inspect, `sources` parsing (excludes
  `local`), qualities/actions, search merge via mock kw endpoint, candidate
  key/artists/ms/qualitys, resolve fallback `flac`→`320k`, songmid passed from
  parsed musicInfo, `lx.utils.crypto.md5`, AES-ECB encrypt+decrypt,
  `lx.utils.zlib.deflate/inflate`, `lx.utils.buffer.bufToString`,
  `lx.request` POST body object→JSON + headers, `lx.utils.buffer.from`,
  response `raw`/JSON `body`, 302 passthrough (`statusCode=302`,
  `headers.location`, request `redirect=false`), resolve 128k string result,
  error for undeclared platform, empty headers.
* **LX real sample `research/lx-allinone.js` (10 checks)** – auto inspect,
  declares 5 platforms, actions/qualities, open, merged 5-platform search with
  mock endpoints (items 5, keys, priority order `tx,wy,kw,kg,mg`, raw is
  musicInfo JSON, qualitys non-empty). *Resolve with allinone was not tested
  offline*: it fans out to many third-party providers and validators; the
  custom LX plugin covers handler/quality plumbing instead.
* **Inspect error handling (5 checks)** – synchronous throw, missing stack,
  `status:false` message, syntax error, unknown script (module that does not
  export a plugin nor initialise LX) – all short errors (≤160 chars, no stack).
* **LX init timer (2 checks)** – script that never sends `inited` → JS-side
  timeout error after ≈3.8 s.

Detailed mock fixtures used for LX search (all matching the parser expectations
of the bundled SDK):

* kw: `search.kuwo.cn/r.s` → `TOTAL/SHOW/abslist` with `MUSICRID`, `N_MINFO`,
  `SONGNAME`, `ARTIST`, `ALBUM`, `DURATION` (songmid 94236).
* kg: `songsearch.kugou.com/song_search_v2` → `error_code:0`, `data.lists[]`
  with `Audioid`, `FileHash`, sizes, `Singers`, `OriSongName`, `Duration`.
* tx: `c.y.qq.com/soso/fcgi-bin/client_search_cp` → `code:0`,
  `data.song.list[]` (`songmid`, `songid`, `songname`, `singer[].name`,
  `albumname`, `albummid`, `interval`).
* wy: `music.163.com/api/v1/search/get` → `code:200`, `result.songs[]` with
  `artists[].name`, `album.name`, `duration` ms.
* mg: `jadeite.migu.cn/music_search/v3/search/searchAll` → `code:"000000"`,
  `songResultData.resultList[[...]]`.

## Live network smoke (`node test-harness.mjs --live`)

Result: **137 passed, 0 failed** (the five LX live checks pass; `mf-gd` live
status is informational and does not affect the count).

Live SDK results via `research/test-lxsearch.mjs "借口 周杰伦"` (at run time):

| platform | results | total | first result | elapsed |
| --- | --- | --- | --- | --- |
| kw | 8 | 6187 | 借口 / 周杰伦 / 七里香 / 04:20 / 94236 | 107 ms |
| kg | 8 | 399 | 借口 / 周杰伦 / 七里香 / 04:20 / 177171 / hash C516… | 139 ms |
| tx | 8 | 600 | 借口 / 周杰伦 / 七里香 / 04:20 / 002XWgfo0IKPOH | 772 ms |
| wy | 8 | 73 | 借口(原唱：周杰伦) / 纪钧瀚 / … / 04:05 / 2637446113 | 191 ms |
| mg | 12 | 58 | 借口 / 周杰伦 / 七里香 / 04:17 / 1115764335 | 149 ms |

Notes:

* tx and wy were switched away from the upstream signed/eapi endpoints because
  those returned `code 2001` (tx) and `code 400 "搜索结果空"` (wy) at
  verification time. The replacement endpoints above are public and were
  verified working. wy's ranking currently favours covers for this query; that
  is the API's relevance, not a parser issue.
* kw/kg/mg still use the upstream LX SDK code and were verified live. kw and kg
  endpoints were upgraded from `http://` to `https://` (both endpoints support
  HTTPS; re-verified) to avoid Android cleartext-policy problems in the QQ
  host process. Timings vary between runs; tx was the slowest in the latest
  check (~1.9 s).
* `mf-gd` live: init succeeds; its upstream `music-api.gdstudio.xyz` took
  ~15–16 s for a search from this machine while the plugin itself sets a 10 s
  axios timeout, so the live search returned `ok=true, data=[]` (plugin caught
  the timeout). The deterministic mock tests (14 checks) verify its search and
  resolve path. This is recorded as a public-network flakiness observation, not
  a harness failure.
* Live tests hit third-party services; re-runs may differ (rate limits, DNS,
  TLS, geo). They are best-effort and not part of `npm test`.

## Node vs QuickJS (what these tests do/do not prove)

The harness runs V8 through Node's `vm`, not QuickJS. Differences:

* **Not tested here:** QuickJS JNI argument conversion (`JSCallFunction`
  varargs, numeric types), QuickJS memory/stack limits (32 MiB / 1 MiB),
  event-loop/job draining after each `evaluate` (the wrapper drains pending
  jobs after calls; Node's native Promise loop behaves differently), QuickJS
  regex/Unicode edge cases, QuickJS `Date`/`Intl` behaviour, Android
  `javax.crypto` provider quirks (RSA NoPadding exact-length, AES padding), APK
  asset reading via `ZipFile`/`ctx.assets`, OkHttp headers/redirect/cleartext
  behavior, and the actual 6 MiB response limit path.
* `URL`/`URLSearchParams` and `TextEncoder`/`TextDecoder`: Node vm contexts have
  no browser globals, so the bundled polyfills are exercised; QuickJS likely
  also lacks them (polyfill will be used), but a native implementation, if one
  exists in the wrapper's QuickJS version, would take precedence at runtime.
* Node native crypto was used to implement the host-side `__yinli_crypto` mock;
  it approximates but does not prove Android `javax.crypto` results. RSA test
  used a locally generated 1024-bit key and verified the left-padding path.
* Syntax: bundles target `es2020`; QuickJS in wrapper-android 3.2.3 was not
  directly executed in this task (lead's Gradle build/device tests cover it).
* Timers/Promises: Node real timers were used to drive `__yinli_timer`; QuickJS
  timers go through the same harness JS code and Kotlin scheduled executor.

## Known limitations (runtime)

* **Uninterruptible scripts.** A synchronous infinite loop in a plugin can't be
  stopped (no QuickJS interrupt API). That source's worker stays busy; its calls
  time out and the thread leaks (bounded by 32 sources / runtime restarts).
* **32 MiB heap.** Thin for a large library + script + a 6 MiB response
  (JSON + JS strings + parsed objects). Exceeding it surfaces as a QuickJS
  error/OOM, not a friendly message.
* **HTTP.** UTF-8 decoding only (no charset sniffing); no cookies jar/system
  proxy control; redirect following is all-or-nothing (OkHttp default max 20
  redirects); request body cap 8 MiB; response cap 6 MiB; `cleartext` fallback
  only for `http://host` default port 80 → `https://host:443`, and only when the
  error looks like a network-security cleartext denial. Header values are
  stringified by the JS shims; `set-cookie` joins multiple values with `\n`.
* **Logging.** JS `console.*` is rate-limited/deduped and best-effort redacts
  URLs, common credential header patterns, and the current query title/keyword
  registered by the adapter; arbitrary plugin-generated secrets cannot be
  reliably scrubbed. Native logs contain no URL/query/headers/script.
* **JS module set.** Only the bundled modules are require-able. No `events`,
  `stream`, `fs`, `path`, `http`, `lodash`, DOM/`window`, WebSocket, `FormData`,
  or dynamic import; no relative modules. Some MusicFree plugins will fail at
  require time with a short "Cannot find module" error.
* **axios.** No progress events, cancellation of in-flight requests,
  `transformRequest/Response`, `auth`, `FormData`, proxy, or streaming. GET
  params serialization uses `key[]` for arrays and bracket notation for nested
  objects. `responseType:'json'` silently falls back to text on parse errors.
  `maxRedirects:0` disables redirects; other values are treated as "follow".
* **LX.** `local` sources are ignored. `lx.request` does not follow redirects
  (by design; allinone-style sources handle 3xx themselves) and returns a
  cancel function that suppresses the callback but cannot abort the native
  request. `lx.utils` covers buffer/crypto(md5/aes/rsa/randomBytes)/zlib; other
  LX utility APIs (if any) are not provided. Handler results with custom headers
  are ignored (ExtResolved headers empty). Search reads the requested page from
  each platform (page 1 in the common case) and merges; `for`-loop platform
  fan-out is concurrent (`Promise.all` over per-platform timeouts) and each
  platform is bounded by the per-call budget; the merged candidate order is
  still `tx,wy,kw,kg,mg`. Platform total counts from the SDK are not exposed to
  Kotlin.
* **MusicFree.** Only `search` (type music) and `getMediaSource` are used;
  lyrics/album/artist/playlist APIs are ignored (P2). `supportedSearchType` is
  not enforced beyond meta. Quality fallback is capped at 4 attempts and the
  Kotlin adapter uses the declared `qualities` intersection (if a song declares
  qualities but none intersect the requested quality order, resolve returns
  null without trying). `getMediaSource` may return URL forms as documented;
  other shapes are treated as empty. Headers: 16 max, value 1 KiB, total 8 KiB.
* **User variables.** Only declaration defaults (or `{}`) are available;
  per-source configured values (`extVars.<sourceId>`) are not wired yet.
* **Inspect auto detection** prefers actual LX `inited`; if a script both
  exports a valid MusicFree module and looks like LX (regex `globalThis.lx`,
  `\blx\b`, `EVENT_NAMES`, `currentScriptInfo`), it is evaluated in raw global
  mode and waits for LX `inited`; such an ambiguous script may be misdetected.
  A MusicFree plugin with no `module.exports`/exports is reported with a short
  error. The explicit `kind` parameter avoids ambiguity.
* **IDs/keys.** MusicFree fallback key is FNV-1a(title+artists); LX key is
  `platform:` + first of songmid/hash/rid/songId/copyrightId/id. Deduplication
  is per-page only. Raw JSON >256 KiB per item is skipped to bound memory/ticket
  size.
* **Startup cost.** Each source context parses libs.js (~668 KiB) separately;
  open/inspect includes this parse time in the 4 s budget. On slow devices this
  could approach the limit (not measured on device).
* **32 MiB / 1 MiB limits and timeouts** may be tuned after device profiling;
  values are constants in ExtRuntime.kt.

## Not verified on device

Because this task intentionally did not run Gradle/device:
* Actual compile of `ExtRuntime.kt`/`ExtMusicFree.kt`/`ExtLx.kt` with the
  project's Kotlin/Android toolchain (lead runs `assembleRelease`).
* `QuickJSLoader.init()` and native library loading in app and QQ processes.
* Asset reads via module APK `ZipFile` in the QQ process / app process and the
  `createPackageContext` / `ctx.assets` fallbacks.
* Real OkHttp bridge behavior (header lowercasing, redirects, 6 MiB cap,
  cleartext fallback from QQ's process policy).
* Wrapper pending-job draining for async/await + HTTP callback chaining.
* JNI `JSCallFunction` numeric/string argument types and large strings.
* Android `javax.crypto` outputs vs Node mock (AES/RSA).
* Concurrency/timeout/close semantics under real QuickJS threads; stuck-loop
  thread leak behavior.
* The full Kotlin `ExtRuntime.open/inspect` flow in the LSPosed QQ process
  (including `protectionDomain` APK location).

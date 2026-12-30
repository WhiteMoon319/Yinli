# LX Music search SDK — source and modifications

Files in this directory are adapted from the open-source LX Music Desktop
project:

* Repository: <https://github.com/lyswhut/lx-music-desktop>
* Upstream commit: `84b463818107c13933505d937519f3554225f537` (master, fetched 2026-12-29)
* License: **Apache License 2.0** — the upstream `LICENSE` is included as
  `lx-sdk/LICENSE`. The adapted files retain that license.
* Upstream directory: `src/renderer/utils/musicSdk/` and
  `src/renderer/utils/{index.ts,request.js}`.

The Yinli build only bundles the search (musicSearch) subset needed by
`assets/ext/lxsearch.js`; it does not include playback, lyric, song-list or app
UI modules.

## File mapping

| Yinli file | Upstream source | Status |
| --- | --- | --- |
| `kw/musicSearch.js` | `src/renderer/utils/musicSdk/kw/musicSearch.js` | copied; import paths adapted |
| `kg/musicSearch.js` | `.../kg/musicSearch.js` | copied; import paths adapted |
| `mg/musicSearch.js` | `.../mg/musicSearch.js` | copied; import paths adapted |
| `kw/util.js` | `.../kw/util.js` (only `formatSinger`) | minimal extraction |
| `index.js` | `src/common/utils/common.ts` (`formatPlayTime`, `sizeFormate`), `src/renderer/utils/index.ts` (`decodeName`) | helper subset rewritten for QuickJS |
| `utils.js` | `src/renderer/utils/musicSdk/utils.js` | adapted: `crypto` resolved from harness; `decodeName` from `index.js` |
| `request.js` | `src/renderer/utils/request.js` + musicSdk `options.js` | rewritten minimal `httpFetch` over `globalThis.__yinliRequestRaw`; no needle/proxy/bHh |
| `tx/sign.js` | `.../tx/utils/{index,crypto}.js` | kept for reference/other callers; the current `tx/musicSearch.js` no longer uses it |
| `tx/musicSearch.js` | `.../tx/musicSearch.js` | **replaced** search implementation (see below); musicInfo shape preserved |
| `wy/api.js` | `.../wy/utils/index.js` | adapted import paths |
| `wy/crypto.js` | `.../wy/utils/crypto.js` (originally Binaryify/NeteaseCloudMusicApi) | adapted: Node `crypto` resolved lazily from harness |
| `wy/musicSearch.js` | `.../wy/musicSearch.js` | **replaced** search implementation (see below); musicInfo shape preserved |
| `entry.js` | new | exposes `globalThis.__yinliLxSearch.search` |

## Modifications

1. **Module imports** point to the flat local files (`../request.js`,
   `../index.js`, `../utils.js`, `./sign.js`, `./api.js`) instead of app-relative
   aliases; nothing imports `@renderer/*`, `window`, `document`, `localStorage`
   or Electron modules.
2. **HTTP** uses the Yinli harness bridge. `request.js` builds the same
   `{body, statusCode, statusMessage, headers}` result object as the upstream
   `httpFetch` promise; default user agent and 8 s timeout are local choices.
   Proxy, retry/cancel mechanics and `bHh` header obfuscation are omitted.
3. **Node built-ins**: `crypto` is resolved at call time through
   `globalThis.require('crypto')` (Yinli's harness crypto shim); `Buffer` comes
   from the harness/global. No bundler polyfill is needed for lxsearch.js.
4. **HTML entity decoding**: `decodeName` uses the bundled `he` library
   (`globalThis.__yinliLibs.he`) instead of `window.DOMParser`.
5. **tx search replacement** (2026-12-29): the upstream signed
   `u.y.qq.com/cgi-bin/musics.fcg` endpoint returned `code 2001` during live
   verification. `tx/musicSearch.js` now uses
   `https://c.y.qq.com/soso/fcgi-bin/client_search_cp?p=&n=&w=&format=json`
   (public web search) and maps `data.song.list[]` fields
   (`songmid`/`strMediaMid`, `songid`, `songname`, `singer[].name`,
   `albumname`, `albummid`, `interval`) to the LX musicInfo shape. Display-only
   quality types are `128k/320k/flac` because the endpoint does not expose
   file sizes. `tx/sign.js` is retained but unused by default.
6. **wy search replacement** (2026-12-29): the upstream eapi endpoint returned
   `code 400 "搜索结果空"`. `wy/musicSearch.js` now uses
   `https://music.163.com/api/v1/search/get?s=&type=1&limit=&offset=`
   (the same endpoint Yinli's built-in `CatalogSearch` uses) and maps
   `result.songs[]` (`id`, `name`, `artists[].name`, `album.name/picUrl`,
   `duration` in ms) to the LX musicInfo shape (`_types:{}`; the adapter falls
   back to platform-declared qualities).
7. **Limits**: entry clamps `limit` to 1..50 and `page` to ≥1; the LX adapter
   uses at most 30 per platform. Request-level per-platform timeouts are
   enforced by the harness, not by this SDK.
8. **New entry point** `entry.js` bundles the five `musicSearch` modules and
   exposes `globalThis.__yinliLxSearch = { platforms, search(platform, keyword,
   page, limit) }`.
9. **HTTPS upgrade for kw/kg**: their endpoints accept HTTPS, so the copied
   URLs use `https://` instead of upstream `http://` to avoid Android cleartext
   policy problems in the QQ host process.

## Notes

* `kw/musicSearch.js`, `kg/musicSearch.js`, `mg/musicSearch.js` keep the
  upstream parsing logic (with the import/HTTP adaptations above) and were
  verified against the live services; mock fixtures cover all five platforms.
* `wy/crypto.js` retains the upstream attribution to
  Binaryify/NeteaseCloudMusicApi; it is only needed if `wy/api.js` or
  `wy/musicSearch` is switched back to the eapi path.
* Because the replacement tx/wy endpoints are public web endpoints (not the
  official signed/eapi APIs), they may change or rate-limit independently of
  Yinli. Failures are isolated per platform by the harness.

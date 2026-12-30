// Entry bundled to assets/ext/lxsearch.js. Exposes the official LX Music search
// SDK for kw/kg/tx/wy/mg through globalThis.__yinliLxSearch.
//
// API:
//   __yinliLxSearch.search(platform, keyword, page, limit)
//     -> Promise<{ list, total, allPage, page, limit }>
// `list` items are the unmodified official musicInfo objects.

import kw from './kw/musicSearch.js'
import kg from './kg/musicSearch.js'
import tx from './tx/musicSearch.js'
import wy from './wy/musicSearch.js'
import mg from './mg/musicSearch.js'

export const PLATFORMS = ['kw', 'kg', 'tx', 'wy', 'mg']
const SOURCES = { kw, kg, tx, wy, mg }

async function search(platform, keyword, page = 1, limit = 20) {
  const id = String(platform || '').toLowerCase()
  const sdk = SOURCES[id]
  if (!sdk || typeof sdk.search !== 'function') throw new Error('unsupported platform: ' + platform)
  const p = Math.max(1, Math.trunc(Number(page) || 1))
  const l = Math.max(1, Math.min(50, Math.trunc(Number(limit) || 20)))
  const result = await sdk.search(String(keyword ?? ''), p, l)
  if (!result || !Array.isArray(result.list)) throw new Error('invalid search result')
  return {
    list: result.list,
    total: Number(result.total) || 0,
    allPage: Number(result.allPage) || 1,
    page: p,
    limit: l,
  }
}

globalThis.__yinliLxSearch = {
  platforms: PLATFORMS.slice(),
  search,
}

// NetEase Cloud Music search for the Yinli LX search bundle.
// Upstream lx-music-desktop uses the eapi endpoint (which now answers 400
// "搜索结果空" for these queries); the public /api/v1/search/get endpoint is
// used instead, matching Yinli's built-in CatalogSearch. Output shape follows
// the official LX musicInfo fields.
import { httpFetch } from '../request.js'
import { formatPlayTime } from '../index.js'
import { formatSingerName } from '../utils.js'

function displayTypes() {
  return ['128k', '320k', 'flac'].map((type) => ({ type, size: '' }))
}

export default {
  limit: 30,
  total: 0,
  page: 0,
  allPage: 1,

  musicSearch(str, page, limit) {
    const offset = Math.max(0, (page - 1) * limit)
    const url = `https://music.163.com/api/v1/search/get?s=${encodeURIComponent(str)}&type=1&limit=${limit}&offset=${offset}`
    return httpFetch(url, {
      method: 'get',
      headers: {
        'User-Agent': 'Mozilla/5.0',
        Referer: 'https://music.163.com/',
      },
    }).promise.then(({ body }) => body)
  },

  handleResult(rawList) {
    if (!Array.isArray(rawList)) return []
    const list = []
    for (const item of rawList) {
      if (!item || typeof item !== 'object') continue
      const name = String(item.name || '').trim()
      if (!name) continue
      const artists = Array.isArray(item.artists) ? item.artists : (Array.isArray(item.ar) ? item.ar : [])
      const album = item.album || item.al || {}
      const duration = Number(item.duration || item.dt || 0)
      list.push({
        source: 'wy',
        name,
        singer: formatSingerName(artists, 'name'),
        albumName: String(album.name || ''),
        albumId: album.id !== undefined && album.id !== null ? album.id : '',
        songmid: item.id,
        img: album.picUrl || '',
        interval: formatPlayTime(duration / 1000),
        _interval: duration > 0 ? Math.round(duration / 1000) : 0,
        types: displayTypes(),
        _types: {},
        typeUrl: {},
      })
    }
    return list
  },

  search(str, page = 1, limit, retryNum = 0) {
    if (++retryNum > 3) return Promise.reject(new Error('try max num'))
    if (limit == null) limit = this.limit
    return this.musicSearch(str, page, limit).then((result) => {
      if (!result || result.code !== 200) return this.search(str, page, limit, retryNum)
      const info = result.result || result.data || {}
      const list = this.handleResult(info.songs || [])
      this.total = Number(info.songCount || info.total || 0) || 0
      this.page = page
      this.allPage = Math.max(1, Math.ceil(this.total / limit))
      return { list, allPage: this.allPage, limit, total: this.total, source: 'wy' }
    })
  },
}

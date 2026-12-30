// QQ Music search for the Yinli LX search bundle.
// The upstream lx-music-desktop tx implementation signs requests to
// u.y.qq.com/cgi-bin/musics.fcg; that signed endpoint currently answers with
// code 2001, so we use the public client_search_cp endpoint instead. The output
// keeps the official LX musicInfo shape (source/name/singer/.../%types).
import { httpFetch } from '../request.js'
import { formatPlayTime } from '../index.js'
import { formatSingerName } from '../utils.js'

function displayTypes() {
  const types = []
  const _types = {}
  for (const type of ['128k', '320k', 'flac']) {
    types.push({ type, size: '' })
    _types[type] = { size: '' }
  }
  return { types, _types }
}

export default {
  limit: 30,
  total: 0,
  page: 0,
  allPage: 1,

  musicSearch(str, page, limit) {
    const url = `https://c.y.qq.com/soso/fcgi-bin/client_search_cp?p=${page}&n=${limit}&w=${encodeURIComponent(str)}&format=json`
    return httpFetch(url, {
      method: 'get',
      headers: {
        'User-Agent': 'Mozilla/5.0',
        Referer: 'https://y.qq.com/',
      },
    }).promise.then(({ body }) => body)
  },

  handleResult(rawList) {
    if (!Array.isArray(rawList)) return []
    const list = []
    for (const item of rawList) {
      if (!item || typeof item !== 'object') continue
      const name = String(item.songname || item.name || '').trim()
      if (!name) continue
      const albumMid = item.albummid || item.albumMid || ''
      const mediaMid = item.songmid || item.strMediaMid || ''
      const songId = item.songid || item.songId || ''
      const interval = Number(item.interval) || 0
      const { types, _types } = displayTypes()
      list.push({
        source: 'tx',
        name,
        singer: formatSingerName(item.singer || item.singerList || [], 'name'),
        albumName: String(item.albumname || item.albumName || ''),
        albumId: albumMid,
        albumMid,
        interval: formatPlayTime(interval),
        _interval: interval,
        songmid: mediaMid,
        songId,
        strMediaMid: item.strMediaMid || mediaMid,
        img: albumMid ? `https://y.gtimg.cn/music/photo_new/T002R500x500M000${albumMid}.jpg` : '',
        types,
        _types,
        typeUrl: {},
      })
    }
    return list
  },

  search(str, page = 1, limit, retryNum = 0) {
    if (++retryNum > 3) return Promise.reject(new Error('try max num'))
    if (limit == null) limit = this.limit
    return this.musicSearch(str, page, limit).then((result) => {
      if (!result || result.code !== 0) return this.search(str, page, limit, retryNum)
      const data = result.data || {}
      const song = data.song || {}
      const list = this.handleResult(song.list || [])
      this.total = Number(song.totalnum || song.total || data.totalnum || 0) || 0
      this.page = page
      this.allPage = Math.max(1, Math.ceil(this.total / limit))
      return { list, allPage: this.allPage, limit, total: this.total, source: 'tx' }
    })
  },
}

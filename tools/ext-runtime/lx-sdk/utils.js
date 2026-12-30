// Adapted from lx-music-desktop src/renderer/utils/musicSdk/utils.js.
import { decodeName } from './index.js'

export const toMD5 = (str) => globalThis.require('crypto').createHash('md5').update(str).digest('hex')

/** Join an array of singer objects (or a string) into LX's display form. */
export const formatSingerName = (singers, nameKey = 'name', join = '、') => {
  if (Array.isArray(singers)) {
    const names = []
    singers.forEach((item) => {
      const name = item && item[nameKey]
      if (!name) return
      names.push(name)
    })
    return decodeName(names.join(join))
  }
  return decodeName(String(singers ?? ''))
}

export default { toMD5, formatSingerName }

// Helpers used by the adapted LX search SDK. formatPlayTime/sizeFormate are
// copied from lx-music-desktop src/common/utils/common.ts (Apache-2.0).
// decodeName no longer needs DOMParser; it uses the bundled `he` library.

const numFix = (n) => (n < 10 ? '0' + n : String(n))

export const formatPlayTime = (time) => {
  const seconds = Number(time) || 0
  const m = Math.trunc(seconds / 60)
  const s = Math.trunc(seconds % 60)
  return m === 0 && s === 0 ? '--/--' : numFix(m) + ':' + numFix(s)
}

export const formatPlayTime2 = (time) => {
  const seconds = Number(time) || 0
  const m = Math.trunc(seconds / 60)
  const s = Math.trunc(seconds % 60)
  return numFix(m) + ':' + numFix(s)
}

export const sizeFormate = (size) => {
  if (!size) return '0 B'
  const units = ['B', 'KiB', 'MiB', 'GiB', 'TiB']
  const number = Math.floor(Math.log(size) / Math.log(1024))
  return (size / Math.pow(1024, Math.floor(number))).toFixed(2) + ' ' + units[number]
}

export const decodeName = (str = '') => {
  if (!str) return ''
  const libs = globalThis.__yinliLibs
  if (libs && libs.he && typeof libs.he.decode === 'function') return libs.he.decode(String(str))
  return String(str)
    .replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'").replace(/&nbsp;/g, ' ')
}

export default { formatPlayTime, formatPlayTime2, sizeFormate, decodeName }

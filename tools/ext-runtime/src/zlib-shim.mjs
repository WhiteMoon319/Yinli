// Small Node-style zlib facade backed by pako. The callbacks are a convenience
// for older LX helpers; no real streaming is attempted.

import pako from 'pako'
import { Buffer } from 'buffer'

function toBuffer(data) {
  if (Buffer.isBuffer(data)) return data
  if (typeof data === 'string') return Buffer.from(data)
  if (data instanceof Uint8Array) return Buffer.from(data)
  if (data instanceof ArrayBuffer) return Buffer.from(new Uint8Array(data))
  return Buffer.from(data)
}

function makeSync(fn) {
  return (data, options) => {
    try {
      return Buffer.from(fn(toBuffer(data), options || {}))
    } catch (e) {
      const err = e instanceof Error ? e : new Error(String(e))
      throw err
    }
  }
}

export const deflateSync = makeSync((data, opts) => pako.deflate(data, opts))
export const inflateSync = makeSync((data, opts) => pako.inflate(data, opts))
export const deflateRawSync = makeSync((data, opts) => pako.deflateRaw(data, opts))
export const inflateRawSync = makeSync((data, opts) => pako.inflateRaw(data, opts))
export const gzipSync = makeSync((data, opts) => pako.gzip(data, opts))
export const gunzipSync = makeSync((data, opts) => pako.ungzip(data, opts))

function makeAsync(syncFn) {
  const asyncFn = (data, options, callback) => {
    if (typeof options === 'function') { callback = options; options = undefined }
    if (typeof callback !== 'function') return syncFn(data, options)
    let result
    try { result = syncFn(data, options) } catch (e) {
      Promise.resolve().then(() => callback(e))
      return undefined
    }
    Promise.resolve().then(() => callback(null, result))
    return undefined
  }
  return asyncFn
}

export const deflate = makeAsync(deflateSync)
export const inflate = makeAsync(inflateSync)
export const deflateRaw = makeAsync(deflateRawSync)
export const inflateRaw = makeAsync(inflateRawSync)
export const gzip = makeAsync(gzipSync)
export const gunzip = makeAsync(gunzipSync)

export const constants = {
  Z_NO_FLUSH: 0, Z_PARTIAL_FLUSH: 1, Z_SYNC_FLUSH: 2, Z_FULL_FLUSH: 3, Z_FINISH: 4, Z_BLOCK: 5,
  Z_OK: 0, Z_STREAM_END: 1, Z_NEED_DICT: 2, Z_ERRNO: -1, Z_STREAM_ERROR: -2, Z_DATA_ERROR: -3,
  Z_MEM_ERROR: -4, Z_BUF_ERROR: -5, Z_VERSION_ERROR: -6,
  Z_NO_COMPRESSION: 0, Z_BEST_SPEED: 1, Z_BEST_COMPRESSION: 9, Z_DEFAULT_COMPRESSION: -1,
}

export default {
  deflateSync, inflateSync, deflateRawSync, inflateRawSync, gzipSync, gunzipSync,
  deflate, inflate, deflateRaw, inflateRaw, gzip, gunzip, constants,
}
